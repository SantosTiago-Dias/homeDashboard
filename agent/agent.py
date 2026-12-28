"""Tells the dashboard which ports the running Docker containers have published. Runs once and stops."""
import http.client
import json
import os
import socket
import urllib.error
import urllib.request


class DockerConnection(http.client.HTTPConnection):
    def __init__(self):
        super().__init__("localhost", timeout=20)

    def connect(self):
        self.sock = socket.socket(socket.AF_UNIX)
        self.sock.settimeout(self.timeout)
        self.sock.connect("/var/run/docker.sock")


def running_containers():
    connection = DockerConnection()
    connection.request("GET", "/containers/json")
    response = connection.getresponse()
    body = response.read()
    if response.status != 200:
        raise SystemExit(f"Docker answered with error {response.status}: {body.decode('utf-8', 'replace')}")
    return json.loads(body)


def published_ports(containers):
    found = {}
    for container in containers:
        name = container["Names"][0].lstrip("/")
        for port in container["Ports"] or []:
            if port["Type"] != "tcp" or "PublicPort" not in port:
                continue
            entry = found.setdefault((name, port["PublicPort"]), {
                "container": name, "port": port["PublicPort"], "openToNetwork": False})
            # A port is listed once for IPv4 and once for IPv6.
            if port.get("IP") not in ("127.0.0.1", "::1"):
                entry["openToNetwork"] = True
    return [found[key] for key in sorted(found)]


def main():
    token = os.environ.get("AGENT_TOKEN")
    if not token:
        raise SystemExit("Set AGENT_TOKEN in .env first.")
    ports = published_ports(running_containers())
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


if __name__ == "__main__":
    main()
