FROM python:3-slim
# systemd is only here for journalctl, which reads the logs of services such as SSH.
RUN apt-get update && apt-get install -y --no-install-recommends systemd && rm -rf /var/lib/apt/lists/*
COPY agent.py /agent.py
CMD ["python", "/agent.py"]
