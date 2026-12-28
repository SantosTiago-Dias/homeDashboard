"""Finds the open TCP ports of this computer and the logs of whatever uses them.

agent.py        sends the ports to the dashboard once and stops
agent.py serve  answers the dashboard when someone opens the logs of a port
"""
import hmac
import http.client
import json
import os
import re
import socket
import subprocess
import sys
import urllib.error
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

LOG_LINES = 300
# systemd itself can hold the port and start the service when someone connects. Ubuntu does this for SSH.
SOCKET_ACTIVATED = {22: "sshd"}


class DockerConnection(http.client.HTTPConnection):
    def __init__(self):
        super().__init__("localhost", timeout=20)

    def connect(self):
        self.sock = socket.socket(socket.AF_UNIX)
        self.sock.settimeout(self.timeout)
        self.sock.connect("/var/run/docker.sock")


def docker_get(path):
    connection = DockerConnection()
    try:
        connection.request("GET", path)
        response = connection.getresponse()
        body = response.read()
    finally:
        connection.close()
    if response.status != 200:
        raise RuntimeError(f"Docker answered with error {response.status}: {body.decode('utf-8', 'replace')}")
    return body


def running_containers():
    return json.loads(docker_get("/containers/json"))


def container_name(container):
    return container["Names"][0].lstrip("/")


def published_ports(containers):
    found = {}
    for container in containers:
        name = container_name(container)
        for port in container["Ports"] or []:
            if port["Type"] != "tcp" or "PublicPort" not in port:
                continue
            entry = found.setdefault((name, port["PublicPort"]), {
                "container": name, "port": port["PublicPort"], "openToNetwork": False})
            # A port is listed once for IPv4 and once for IPv6.
            if port.get("IP") not in ("127.0.0.1", "::1"):
                entry["openToNetwork"] = True
    return [found[key] for key in sorted(found)]


def is_loopback(address):
    """Addresses in /proc/net are hexadecimal, with the bytes of every group of four reversed."""
    if len(address) == 8:
        return address.endswith("7F")
    return address == "0" * 24 + "01000000" or (address.startswith("0" * 16 + "FFFF0000") and address.endswith("7F"))


def listening_ports():
    """Every TCP port the computer itself listens on: {port: {"open": bool, "inodes": set}}."""
    found = {}
    for table in ("tcp", "tcp6"):
        try:
            # Process 1 of the computer, so this is its network and not the one of this container.
            with open(f"/proc/1/net/{table}") as file:
                rows = file.readlines()[1:]
        except FileNotFoundError:
            continue  # IPv6 is switched off
        for row in rows:
            fields = row.split()
            if fields[3] != "0A":  # 0A is LISTEN
                continue
            address, port = fields[1].split(":")
            entry = found.setdefault(int(port, 16), {"open": False, "inodes": set()})
            entry["inodes"].add(fields[9])
            entry["open"] |= not is_loopback(address)
    return found


def read_proc(pid, name):
    try:
        with open(f"/proc/{pid}/{name}") as file:
            return file.read().strip()
    except OSError:
        return ""  # the process has just ended


def socket_owners():
    """Which processes hold which socket: {inode: [pid, ...]}, lowest first."""
    owners = {}
    for pid in sorted(int(name) for name in os.listdir("/proc") if name.isdigit()):
        try:
            for fd in os.scandir(f"/proc/{pid}/fd"):
                try:
                    target = os.readlink(fd.path)
                except OSError:
                    continue
                if target.startswith("socket:["):
                    owners.setdefault(target[8:-1], []).append(pid)
        except OSError:
            continue
    return owners


def describe_owner(port, inodes, owners, containers):
    """Who listens on a port of the computer: its name, and the container or systemd unit it belongs to."""
    pids = sorted({pid for inode in inodes for pid in owners.get(inode, [])})
    pid = next((p for p in pids if p != 1), None)
    if pid is None:
        return {"name": SOCKET_ACTIVATED.get(port, "systemd" if pids else "unknown"), "container": None, "unit": None}
    cgroup = read_proc(pid, "cgroup")
    # A container that uses the network of the computer publishes no ports, but still belongs to Docker.
    ids = re.findall(r"[0-9a-f]{64}", cgroup)
    for container in containers:
        if container["Id"] in ids:
            return {"name": container_name(container), "container": container["Id"], "unit": None}
    units = [u for u in re.findall(r"([^/\s]+\.service)", cgroup) if not u.startswith("user@")]
    return {"name": read_proc(pid, "comm") or "unknown", "container": None, "unit": units[-1] if units else None}


def all_ports(containers):
    ports = published_ports(containers)
    published = {entry["port"] for entry in ports}
    owners = socket_owners()
    for port, entry in sorted(listening_ports().items()):
        # Docker listens on the published ports itself; those are already listed with their container.
        if port not in published:
            name = describe_owner(port, entry["inodes"], owners, containers)["name"]
            ports.append({"container": name, "port": port, "openToNetwork": entry["open"]})
    return ports


def container_logs(container_id):
    path = f"/containers/{container_id}"
    has_terminal = json.loads(docker_get(f"{path}/json"))["Config"]["Tty"]
    raw = docker_get(f"{path}/logs?stdout=1&stderr=1&timestamps=1&tail={LOG_LINES}")
    if not has_terminal:
        # Without a terminal, every piece starts with 8 bytes: the stream and the length.
        pieces, position = [], 0
        while position + 8 <= len(raw):
            length = int.from_bytes(raw[position + 4:position + 8], "big")
            pieces.append(raw[position + 8:position + 8 + length])
            position += 8 + length
        raw = b"".join(pieces)
    return raw.decode("utf-8", "replace")


def journal_logs(owner):
    # "+" means "or".
    matches = []
    if owner["unit"]:
        matches += [f"_SYSTEMD_UNIT={owner['unit']}", "+", f"_SYSTEMD_USER_UNIT={owner['unit']}", "+"]
    if owner["name"] == "sshd":
        matches += ["SYSLOG_IDENTIFIER=sshd-session", "+"]
    matches.append(f"SYSLOG_IDENTIFIER={owner['name']}")
    result = subprocess.run(
        ["journalctl", "--merge", "--quiet", "--no-pager", "--output=short-iso", f"--lines={LOG_LINES}", *matches],
        capture_output=True, timeout=15)
    if result.returncode != 0 and result.stderr:
        raise RuntimeError(result.stderr.decode("utf-8", "replace").strip())
    return result.stdout.decode("utf-8", "replace")


def port_logs(port):
    """The latest log lines of whatever uses the port, or None if nothing does."""
    containers = running_containers()
    for container in containers:
        if any(p["Type"] == "tcp" and p.get("PublicPort") == port for p in container["Ports"] or []):
            return {"name": container_name(container), "source": "Docker", "text": container_logs(container["Id"])}
    listener = listening_ports().get(port)
    if listener is None:
        return None
    owner = describe_owner(port, listener["inodes"], socket_owners(), containers)
    if owner["container"]:
        return {"name": owner["name"], "source": "Docker", "text": container_logs(owner["container"])}
    # Without a real name, the journal would only show lines of something else.
    text = "" if owner["name"] in ("unknown", "systemd") else journal_logs(owner)
    return {"name": owner["name"], "source": owner["unit"] or "System log", "text": text}


class LogHandler(BaseHTTPRequestHandler):
    def do_GET(self):
        if not hmac.compare_digest(self.headers.get("X-Agent-Token", "").encode(), os.environ["AGENT_TOKEN"].encode()):
            return self.answer(403, {"error": "Wrong agent token."})
        match = re.fullmatch(r"/logs/(\d{1,5})", self.path)
        if not match:
            return self.answer(404, {"error": "Not found."})
        try:
            logs = port_logs(int(match[1]))
        except Exception as error:
            print(f"Can't read the logs of port {match[1]}: {error}", flush=True)
            return self.answer(500, {"error": "Can't read the logs."})
        return self.answer(200, logs) if logs else self.answer(404, {"error": "Nothing uses this port now."})

    def answer(self, status, content):
        body = json.dumps(content).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, *args):
        pass  # one line per request says nothing useful


def report(token):
    ports = all_ports(running_containers())
    url = os.environ["REPORT_URL"]
    request = urllib.request.Request(url, json.dumps({"ports": ports}).encode(), headers={
        "Content-Type": "application/json", "X-Agent-Token": token})
    try:
        urllib.request.urlopen(request, timeout=20).close()
    except urllib.error.HTTPError as error:
        raise SystemExit(f"The dashboard at {url} answered with error {error.code}. Check AGENT_TOKEN in .env.")
    except OSError as error:
        raise SystemExit(f"Can't reach the dashboard at {url}: {error}. Check DASHBOARD_ADDRESS in .env.")
    print(f"Reported {len(ports)} ports.")


def main():
    token = os.environ.get("AGENT_TOKEN")
    if not token:
        raise SystemExit("Set AGENT_TOKEN in .env first.")
    if sys.argv[1:] == ["serve"]:
        print("Ready to read logs.", flush=True)
        ThreadingHTTPServer(("", 8090), LogHandler).serve_forever()
    else:
        report(token)


if __name__ == "__main__":
    main()
