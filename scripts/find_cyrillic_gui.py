#!/usr/bin/env python3
"""Find Cyrillic text that can reach the GUI.

Usage:
  python scripts/find_cyrillic_gui.py            # all hits, grouped
  python scripts/find_cyrillic_gui.py --gui-only # only GUI-visible hits
Exit code 1 when GUI hits found (CI-friendly).

GUI hits = string literals in setting/module constructors, display names,
notifications and screen/HUD texts. Comments are ignored.
Server-protocol matchers (contains/startsWith/equals on server chat/lore)
and the freeze-watchdog log file are reported separately, not as GUI.
"""
import pathlib, re, sys

ROOT = pathlib.Path("main/java")
STR = re.compile(r'"((?:[^"\\]|\\.)*)"')
CYR = re.compile(r"[А-Яа-яЁё]")
LOG_FILES = {"FreezeWatchdog.java"}
SERVER_HINTS = ("contains(", "startsWith(", "equalsIgnoreCase(", "matches(", "indexOf(", "Pattern.compile")

def strip_comment(line: str) -> str:
    # remove trailing // comment and /* */ spans (keeps code strings)
    out, in_str, i = [], False, 0
    while i < len(line):
        c = line[i]
        if in_str:
            out.append(c)
            if c == "\\" and i + 1 < len(line):
                out.append(line[i + 1]); i += 2; continue
            if c == '"':
                in_str = False
            i += 1; continue
        if c == '"':
            in_str = True; out.append(c); i += 1; continue
        if c == "/" and i + 1 < len(line) and line[i + 1] == "/":
            break
        out.append(c); i += 1
    s = "".join(out)
    s = re.sub(r"/\*.*?\*/", "", s)
    return s

def decode_escapes(s: str) -> str:
    return re.sub(r"\\u([0-9a-fA-F]{4})", lambda m: chr(int(m.group(1), 16)), s)

def classify(code: str, file_name: str) -> str:
    if file_name in LOG_FILES:
        return "LOG"
    if any(h in code for h in SERVER_HINTS):
        return "SERVER"
    if "Setting(" in code or "Settings(" in code or ".description(" in code or "@IModule" in code or "displayName =" in code or "super(" in code and "Category." in code:
        return "GUI"
    if "Notifications." in code or "Text.literal" in code or "addMessage" in code:
        return "GUI"
    return "OTHER"

def main():
    try:
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    except Exception:
        pass
    gui_only = "--gui-only" in sys.argv
    gui = other = 0
    for p in sorted(ROOT.rglob("*.java")):
        in_block_comment = False
        for i, raw in enumerate(p.read_text(encoding="utf-8", errors="replace").splitlines(), 1):
            line = raw
            if in_block_comment:
                if "*/" in line:
                    in_block_comment = False
                    line = line.split("*/", 1)[1]
                else:
                    continue
            if "/*" in line and "*/" not in line:
                in_block_comment = True
            code = strip_comment(line)
            if not CYR.search(code) and "\\u04" not in code.lower():
                continue
            for m in STR.finditer(code):
                if not CYR.search(decode_escapes(m.group(1))):
                    continue
                kind = classify(code, p.name)
                if kind == "GUI":
                    gui += 1
                    print(f"{p}:{i} [GUI] {code.strip()[:240]}")
                else:
                    other += 1
                    if not gui_only:
                        print(f"{p}:{i} [{kind}] {code.strip()[:200]}")
    print(f"GUI={gui} SERVER/LOG/OTHER={other}")
    sys.exit(1 if gui else 0)

if __name__ == "__main__":
    main()
