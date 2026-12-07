#!/usr/bin/env python3
"""Exercise the BSD synthetic demo on a dedicated Android emulator only."""

import pathlib
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PACKAGE = "hu.macwulf.bullshitdetector.demo"
ACTIVITY = PACKAGE + "/bsd.app.MainActivity"


def adb(*args, binary=False, timeout=40):
    result = subprocess.run(["adb", *args], check=True, capture_output=True, timeout=timeout)
    return result.stdout if binary else result.stdout.decode("utf-8", "replace").strip()


def snapshot():
    adb("shell", "uiautomator", "dump", "/sdcard/bsd-smoke.xml", timeout=18)
    return list(ET.fromstring(adb("exec-out", "cat", "/sdcard/bsd-smoke.xml", binary=True)).iter("node"))


def wait_nodes(label, predicate, timeout=65):
    deadline = time.monotonic() + timeout
    texts = []
    while time.monotonic() < deadline:
        try:
            nodes = snapshot()
        except (subprocess.SubprocessError, ET.ParseError):
            time.sleep(1)
            continue
        if predicate(nodes):
            return nodes
        texts = [node.get("text") for node in nodes if node.get("text")]
        time.sleep(1)
    raise AssertionError(f"{label} not found; last visible text: {texts}")


def has(nodes, text, count=1):
    return sum(text in (node.get("text") or "") for node in nodes) >= count


def tap(text):
    nodes = wait_nodes(text, lambda nodes: any(n.get("text") == text for n in nodes))
    node = next(n for n in nodes if n.get("text") == text)
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds", "")))
    adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))


def start():
    output = adb("shell", "am", "start", "-W", "-n", ACTIVITY)
    assert "Status: ok" in output, output
    wait_nodes("demo disclosure", lambda ns: has(ns, "synthetic data only"))


def submit(value, kind):
    tap("Name or product link")
    if kind == "URL":
        tap("URL")
    tap("https://" if kind == "URL" else "Brand, product, variant")
    adb("shell", "input", "text", value)
    if re.search(r"(?:mInputShown|mIsInputViewShown)=true", adb("shell", "dumpsys", "input_method")):
        adb("shell", "input", "keyevent", "4")
    tap("Analyze product")


def main():
    apk, evidence = pathlib.Path(sys.argv[1]), pathlib.Path(sys.argv[2])
    evidence.mkdir(parents=True, exist_ok=True)
    assert adb("get-serialno").startswith("emulator-"), "Refusing to modify a physical device"
    assert adb("shell", "getprop", "sys.boot_completed") == "1"
    adb("shell", "wm", "size", "1080x2160")
    adb("shell", "wm", "density", "360")
    assert "Success" in adb("install", "-r", str(apk), timeout=80)
    assert "Success" in adb("shell", "pm", "clear", PACKAGE)
    adb("shell", "input", "keyevent", "82")
    try:
        start()
        print("PASS install, launch, visible synthetic disclosure", flush=True)
        wait_nodes("designed home", lambda ns: has(ns, "What does the product promise?") and has(ns, "Photograph a product"))
        for i, (kind, value) in enumerate((("Name", "Fixture%scereal"), ("URL", "https://example.org/fixture-product")), start=1):
            if i > 1:
                tap("Back")
            submit(value, kind)
            wait_nodes(kind + " report", lambda ns: has(ns, "Report ready") and has(ns, "3 of 3 claims reviewed") and has(ns, "Claims"))
            print(f"PASS {kind} input opens report directly, 3/3 findings", flush=True)
            if i == 1:
                # Each inspected claim uses one of the two icons, with an explicit reason.
                tap("50% more protein")
                wait_nodes("claim detail", lambda ns: has(ns, "Explanation") and has(ns, "\U0001f4a9 Misleading"))
                tap("Synthetic independent fixture")
                wait_nodes("source detail", lambda ns: has(ns, "Source details") and has(ns, "Synthetic source") and not has(ns, "https://example.org/"))
                adb("shell", "input", "keyevent", "4")
                wait_nodes("back to claim", lambda ns: has(ns, "Explanation"))
                adb("shell", "input", "keyevent", "4")
                wait_nodes("back to report", lambda ns: has(ns, "Report ready"))
                print("PASS claim and separate source detail, synthetic URL suppressed", flush=True)
        adb("shell", "am", "force-stop", PACKAGE)
        start()
        tap("History")
        wait_nodes("persistent reports", lambda ns: has(ns, "Previous checks") and has(ns, "Report ready", 2) and has(ns, "3 of 3 claims reviewed", 2))
        print("PASS two reports persisted across a process restart", flush=True)
    finally:
        try:
            (evidence / "screen.png").write_bytes(adb("exec-out", "screencap", "-p", binary=True))
            (evidence / "logcat.txt").write_text(adb("logcat", "-d", "-t", "500"), encoding="utf-8")
        except subprocess.SubprocessError:
            pass


if __name__ == "__main__":
    main()
