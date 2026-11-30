"""Натискає на елемент інтерфейсу за текстом або content-desc (через uiautomator)."""
import re, subprocess, sys, time, xml.etree.ElementTree as ET

def dump():
    subprocess.run(["adb", "shell", "uiautomator", "dump", "/sdcard/ui.xml"], capture_output=True)
    subprocess.run(["adb", "pull", "/sdcard/ui.xml", "/tmp/ui.xml"], capture_output=True)
    return ET.parse("/tmp/ui.xml").getroot()

def find(label):
    for _ in range(3):
        try:
            root = dump()
        except Exception:
            time.sleep(2); continue
        for n in root.iter("node"):
            if n.get("text") == label or n.get("content-desc") == label:
                x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
                return (x1 + x2) // 2, (y1 + y2) // 2
        time.sleep(2)
    return None

label = sys.argv[1]
pos = find(label)
if pos is None:
    print(f"NOT FOUND: {label}")
    sys.exit(0)
subprocess.run(["adb", "shell", "input", "tap", str(pos[0]), str(pos[1])])
print(f"tapped {label} at {pos}")
