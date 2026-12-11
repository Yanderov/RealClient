#!/usr/bin/env python3
"""Vesence MCP server (stdio, newline-delimited JSON-RPC).

Tools let an MCP client build the project, launch the dev client with the in-game
TestBridge (vesence.testbridge.TestBridgeServer on 127.0.0.1:28765), and drive
functional tests over it: toggle every module, run every dot-command help,
take screenshots, read logs.

Launch client: JAVA_TOOL_OPTIONS=-Dvesence.testbridge=28765 gradlew runClient
"""
import json
import os
import subprocess
import sys
import time
import urllib.parse
import urllib.request

SRC = r"C:\Users\Yanderov\Desktop\oi\src"
BRIDGE = "http://127.0.0.1:28765"
JAVA_HOME = r"C:\Program Files\Eclipse Adoptium\jdk-21.0.12.101-hotspot"

client_proc = None


def run_gradle(args, timeout=900):
    env = dict(os.environ)
    env["JAVA_HOME"] = JAVA_HOME
    p = subprocess.run(
        [os.path.join(SRC, "gradlew.bat")] + args,
        cwd=SRC, env=env, capture_output=True, text=True, timeout=timeout,
    )
    tail = (p.stdout or "")[-3000:] + (p.stderr or "")[-1000:]
    return f"exit={p.returncode}\n{tail}"


def bridge_get(path, timeout=30):
    with urllib.request.urlopen(BRIDGE + path, timeout=timeout) as r:
        return r.read().decode("utf-8", "replace")


def tool_launch_client(a):
    global client_proc
    if client_proc is not None and client_proc.poll() is None:
        return f"already running pid={client_proc.pid}"
    env = dict(os.environ)
    env["JAVA_HOME"] = JAVA_HOME
    env["JAVA_TOOL_OPTIONS"] = "-Dvesence.testbridge=28765"
    args = [os.path.join(SRC, "gradlew.bat"), "runClient", "--console=plain"]
    world = a.get("quickplay_world") or ""
    if world:
        args.append(f'--args=--quickPlaySingleplayer "{world}"')
    log = open(os.path.join(SRC, "run", "mcp-client.log"), "wb")
    client_proc = subprocess.Popen(args, cwd=SRC, env=env, stdout=log, stderr=subprocess.STDOUT)
    return f"launched pid={client_proc.pid} quickplay={world or 'none'}"


def tool_stop_client(a):
    global client_proc
    if client_proc is None:
        return "not running"
    subprocess.run(["taskkill", "/PID", str(client_proc.pid), "/T", "/F"],
                   capture_output=True)
    client_proc = None
    return "stopped"


def tool_bridge_wait(a):
    seconds = int(a.get("seconds", 180))
    deadline = time.time() + seconds
    while time.time() < deadline:
        try:
            if bridge_get("/ping", timeout=3).strip() == "ok":
                return "bridge up"
        except Exception:
            pass
        time.sleep(2)
    return "bridge timeout"


def tool_test_all_modules(a):
    text = bridge_get("/modules")
    modules = []
    for line in text.splitlines():
        parts = line.split("|")
        if len(parts) >= 3:
            modules.append((parts[0], parts[1] == "true"))
    failures = []
    for name, was_enabled in modules:
        try:
            if not was_enabled:
                r = bridge_get("/toggle?" + urllib.parse.urlencode({"name": name, "on": "true"}))
                if r.startswith("error"):
                    failures.append(f"{name}: enable -> {r}")
                time.sleep(0.12)
                r = bridge_get("/toggle?" + urllib.parse.urlencode({"name": name, "on": "false"}))
                if r.startswith("error"):
                    failures.append(f"{name}: disable -> {r}")
            else:
                r = bridge_get("/toggle?" + urllib.parse.urlencode({"name": name, "on": "false"}))
                if r.startswith("error"):
                    failures.append(f"{name}: disable -> {r}")
                time.sleep(0.12)
                r = bridge_get("/toggle?" + urllib.parse.urlencode({"name": name, "on": "true"}))
                if r.startswith("error"):
                    failures.append(f"{name}: re-enable -> {r}")
        except Exception as e:
            failures.append(f"{name}: exception {e}")
    report = [f"modules tested: {len(modules)}", f"failures: {len(failures)}"]
    report.extend(failures)
    return "\n".join(report)


def tool_test_commands_help(a):
    text = bridge_get("/commands")
    failures = []
    total = 0
    for line in text.splitlines():
        parts = line.split("|")
        if len(parts) < 2 or not parts[1]:
            continue
        total += 1
        alias = parts[1].split(",")[0]
        try:
            r = bridge_get("/command?" + urllib.parse.urlencode({"text": alias + " help"}), timeout=20)
        except Exception as e:
            failures.append(f"{alias}: exception {e}")
            continue
        if "handled=true" not in r:
            failures.append(f"{alias}: help not handled ({r.strip()[:120]})")
    report = [f"commands tested: {total}", f"failures: {len(failures)}"]
    report.extend(failures)
    return "\n".join(report)


def tool_read_log(a):
    pattern = a.get("pattern", "")
    limit = int(a.get("limit", 50))
    path = os.path.join(SRC, "run", "logs", "latest.log")
    if not os.path.exists(path):
        return "no log"
    lines = []
    with open(path, encoding="utf-8", errors="replace") as f:
        for line in f:
            if pattern.lower() in line.lower():
                lines.append(line.rstrip())
    return "\n".join(lines[-limit:]) or "(no matches)"


TOOLS = {
    "build_project": ("Run ./gradlew build in the client source dir", {}, lambda a: run_gradle(["build"])),
    "run_tests": ("Run ./gradlew test", {}, lambda a: run_gradle(["test"])),
    "launch_client": ("Launch dev client with test bridge; optional quickplay_world name",
                      {"quickplay_world": {"type": "string"}},
                      tool_launch_client),
    "stop_client": ("Stop the dev client launched by launch_client", {}, tool_stop_client),
    "bridge_wait": ("Wait until the in-game test bridge answers /ping", {"seconds": {"type": "integer"}}, tool_bridge_wait),
    "bridge_get": ("GET a path on the in-game test bridge, e.g. /modules /state /screenshot?name=x",
                   {"path": {"type": "string"}}, lambda a: bridge_get(a.get("path", "/state"))),
    "test_all_modules": ("Toggle every registered module on/off via bridge and report failures", {}, tool_test_all_modules),
    "test_commands_help": ("Run '<alias> help' for every registered dot-command and report unhandled ones", {}, tool_test_commands_help),
    "read_log": ("Grep run/logs/latest.log for a pattern", {"pattern": {"type": "string"}, "limit": {"type": "integer"}}, tool_read_log),
}


def handle(msg):
    method = msg.get("method", "")
    mid = msg.get("id")
    if method == "initialize":
        return {"jsonrpc": "2.0", "id": mid, "result": {
            "protocolVersion": "2024-11-05",
            "capabilities": {"tools": {}},
            "serverInfo": {"name": "vesence-mcp", "version": "1.0.0"},
        }}
    if method == "ping":
        return {"jsonrpc": "2.0", "id": mid, "result": {}}
    if method == "tools/list":
        tools = []
        for name, (desc, props, _fn) in TOOLS.items():
            tools.append({"name": name, "description": desc,
                          "inputSchema": {"type": "object", "properties": props}})
        return {"jsonrpc": "2.0", "id": mid, "result": {"tools": tools}}
    if method == "tools/call":
        params = msg.get("params", {})
        name = params.get("name", "")
        args = params.get("arguments", {}) or {}
        entry = TOOLS.get(name)
        if entry is None:
            return {"jsonrpc": "2.0", "id": mid,
                    "result": {"content": [{"type": "text", "text": f"unknown tool {name}"}], "isError": True}}
        try:
            text = entry[2](args)
            return {"jsonrpc": "2.0", "id": mid,
                    "result": {"content": [{"type": "text", "text": str(text)}]}}
        except Exception as e:
            return {"jsonrpc": "2.0", "id": mid,
                    "result": {"content": [{"type": "text", "text": f"error: {e}"}], "isError": True}}
    if mid is not None:
        return {"jsonrpc": "2.0", "id": mid, "error": {"code": -32601, "message": f"method not found: {method}"}}
    return None


def main():
    for line in sys.stdin.buffer:
        line = line.strip()
        if not line:
            continue
        try:
            msg = json.loads(line)
        except Exception:
            continue
        resp = handle(msg)
        if resp is not None:
            sys.stdout.write(json.dumps(resp) + "\n")
            sys.stdout.flush()


if __name__ == "__main__":
    main()
