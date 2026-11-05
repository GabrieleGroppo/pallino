#!/usr/bin/env python3
"""Drives Pallino on one device through adb, always by reading the current screen first.

Which device: $DEVICE, or the only one adb sees. Every command prints little, so a long check stays cheap to read.

  device.py dump                             texts and descriptions on screen, with their centers
  device.py fields                           the text fields, with what is in them
  device.py tap TEXT [--exact] [--nth N] [--wait S]   tap what contains TEXT (or is it, with --exact)
  device.py tapxy X Y
  device.py field N                          tap the Nth text field on screen; a field by name is safer:
                                             `tap "New project" --exact` (the last one may be another's)
  device.py type TEXT                        type into the field with the focus; spaces and & are taken care of
  device.py clear                            empty the field with the focus (fails if it can't: then close and reopen)
  device.py key KEYCODE                      KEYCODE_BACK hides the keyboard, or leaves the page if it is hidden
  device.py swipeto TEXT [up|down]           scroll until TEXT is on screen (above the keyboard, if it is open)
  device.py wait TEXT SECONDS [--gone]       wait for TEXT to appear or go, and print how long it took
  device.py has TEXT                         yes or no
  device.py shot PATH                        screenshot to PATH
  device.py crashes                          the app's crashes and ANRs still in the log
"""
import os
import re
import subprocess
import sys
import time
from xml.etree import ElementTree

ADB = os.path.expanduser("~/Android/Sdk/platform-tools/adb")
PACKAGE = "it.gabrielegroppo.pallino"
_device = None


def device():
    global _device
    if _device is None:
        _device = os.environ.get("DEVICE")
    if _device is None:
        lines = subprocess.run([ADB, "devices"], capture_output=True).stdout.decode().splitlines()[1:]
        found = [line.split()[0] for line in lines if line.strip().endswith("device")]
        if len(found) != 1:
            sys.exit(f"set DEVICE: adb sees {found or 'no device'}")
        _device = found[0]
    return _device


def adb(*args, check=True):
    return subprocess.run([ADB, "-s", device(), *args], capture_output=True, check=check)


def nodes():
    for _ in range(4):
        out = adb("exec-out", "uiautomator", "dump", "/dev/tty", check=False).stdout.decode("utf-8", "replace")
        start, end = out.find("<?xml"), out.rfind("</hierarchy>")
        if start >= 0 and end > 0:
            found = []
            for n in ElementTree.fromstring(out[start:end + len("</hierarchy>")]).iter("node"):
                m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get("bounds", ""))
                if m:
                    x1, y1, x2, y2 = map(int, m.groups())
                    found.append({"text": n.get("text", ""), "desc": n.get("content-desc", ""), "x": (x1 + x2) // 2, "y": (y1 + y2) // 2,
                                  "checked": n.get("checked"), "class": n.get("class", "").split(".")[-1], "focused": n.get("focused")})
            return found
        time.sleep(0.5)
    sys.exit("could not read the screen: is another UiAutomation client using this device? Ask before going on.")


def labelled(ns):
    return [n for n in ns if n["text"] or n["desc"]]


def fields(ns):
    return [n for n in ns if n["class"] == "EditText"]


def match(ns, wanted, exact=False):
    w = wanted.lower()
    if exact:
        return [n for n in ns if n["text"].lower() == w or n["desc"].lower() == w]
    return [n for n in ns if w in n["text"].lower() or w in n["desc"].lower()]


def keyboard_open():
    return b"mInputShown=true" in adb("shell", "dumpsys", "input_method", check=False).stdout


def main():
    args = sys.argv[1:]
    if not args:
        sys.exit(__doc__)
    cmd = args[0]
    if cmd == "dump":
        for n in labelled(nodes()):
            extra = " [checked]" if n["checked"] == "true" else ""
            print(f"({n['x']:>4},{n['y']:>4}) {n['class']:<10} {(n['text'] or n['desc'])[:90]!r}{extra}")
    elif cmd == "fields":
        for n in fields(nodes()):
            print(f"({n['x']},{n['y']}) focused={n['focused']} text={n['text'][:60]!r}")
    elif cmd == "tap":
        exact = "--exact" in args
        nth = int(args[args.index("--nth") + 1]) if "--nth" in args else 0
        end = time.monotonic() + (float(args[args.index("--wait") + 1]) if "--wait" in args else 0)
        while True:
            hits = match(nodes(), args[1], exact)
            if hits:
                break
            if time.monotonic() >= end:
                sys.exit(f"NOT ON SCREEN: {args[1]!r}\n" + "\n".join((n["text"] or n["desc"])[:60] for n in labelled(nodes())))
            time.sleep(0.5)
        hit = hits[nth]
        adb("shell", "input", "tap", str(hit["x"]), str(hit["y"]))
        print(f"tapped {(hit['text'] or hit['desc'])[:60]!r} at ({hit['x']},{hit['y']})")
    elif cmd == "tapxy":
        adb("shell", "input", "tap", args[1], args[2])
    elif cmd == "field":
        field = fields(nodes())[int(args[1])]
        adb("shell", "input", "tap", str(field["x"]), str(field["y"]))
        time.sleep(0.5)
    elif cmd == "type":
        # adb's shell reads the text first: what means something to it is escaped, and %s is a space for `input text`
        text = re.sub(r"""([&|;<>()$`\\"'*?#~!])""", r"\\\1", args[1]).replace(" ", "%s")
        adb("shell", "input", "text", text)
    elif cmd == "clear":
        for _ in range(6):
            adb("shell", "input", "keyevent", "123", *["67"] * 80)
            time.sleep(0.7)
            focused = [n for n in fields(nodes()) if n["focused"] == "true"]
            if focused and not focused[0]["text"]:
                return
        sys.exit("the field did not empty: close and reopen what holds it")
    elif cmd == "key":
        adb("shell", "input", "keyevent", args[1])
    elif cmd == "swipeto":
        direction = args[2] if len(args) > 2 else "down"
        for _ in range(12):
            if match(nodes(), args[1]):
                print(f"found {args[1]!r}")
                return
            # from under the keyboard a swipe would type
            low, high = ("1300", "500") if keyboard_open() else ("2000", "900")
            y1, y2 = (low, high) if direction == "down" else (high, low)
            adb("shell", "input", "swipe", "540", y1, "540", y2, "500")
            time.sleep(0.8)
        sys.exit(f"NOT FOUND scrolling: {args[1]!r}")
    elif cmd == "wait":
        seconds, gone = float(args[2]), "--gone" in args
        start = time.monotonic()
        while time.monotonic() - start < seconds:
            if bool(match(nodes(), args[1])) != gone:
                print(f"{'gone' if gone else 'appeared'} after {time.monotonic() - start:.1f}s: {args[1]!r}")
                return
            time.sleep(0.4)
        sys.exit(f"TIMEOUT after {seconds:.0f}s waiting for {args[1]!r} {'to go' if gone else 'to appear'}")
    elif cmd == "has":
        print("yes" if match(nodes(), args[1]) else "no")
    elif cmd == "shot":
        with open(args[1], "wb") as f:
            f.write(adb("exec-out", "screencap", "-p").stdout)
        print(args[1])
    elif cmd == "crashes":
        # a crash from its own buffer: uiautomator fills the others, and it would be gone from their last lines
        lines = []
        for buffer in (["-b", "crash"], ["-b", "main,system", "-t", "4000"]):
            lines += adb("logcat", "-d", *buffer, check=False).stdout.decode("utf-8", "replace").splitlines()
        hits = []
        for i, line in enumerate(lines):
            if "FATAL EXCEPTION" in line or f"ANR in {PACKAGE}" in line:
                block = "\n".join(lines[i:i + 8])
                if PACKAGE in block:
                    hits.append(block)
        print("\n---\n".join(hits[-3:]) if hits else "no crashes or ANRs of the app in the log")
    else:
        sys.exit(__doc__)


if __name__ == "__main__":
    main()
