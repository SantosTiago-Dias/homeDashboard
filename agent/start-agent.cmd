@echo off
rem Starts the agent in the background. Double-click this file, or put a shortcut to it in shell:startup.
start "" powershell -NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File "%~dp0agent.ps1"
