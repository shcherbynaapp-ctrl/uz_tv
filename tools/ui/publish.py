"""Готує скріншоти перевірки для перегляду: зменшені JPG і тексти елементів екрана."""
import glob, os, re, sys
from PIL import Image

src, dst = sys.argv[1], sys.argv[2]
os.makedirs(dst, exist_ok=True)
for f in sorted(glob.glob(os.path.join(src, "*.png"))):
    name = os.path.splitext(os.path.basename(f))[0]
    try:
        im = Image.open(f)
        im.thumbnail((720, 1280))
        im.convert("RGB").save(os.path.join(dst, name + ".jpg"), quality=80)
    except Exception as e:
        print(name, e)
for f in sorted(glob.glob(os.path.join(src, "*.xml"))):
    name = os.path.splitext(os.path.basename(f))[0]
    text = open(f, encoding="utf-8", errors="replace").read()
    items = re.findall(r'(?:text|content-desc)="([^"]+)"', text)
    with open(os.path.join(dst, name + ".txt"), "w", encoding="utf-8") as out:
        out.write("\n".join(dict.fromkeys(items)) + "\n")
for f in glob.glob(os.path.join(src, "*.txt")):
    with open(f, encoding="utf-8", errors="replace") as i, open(os.path.join(dst, os.path.basename(f)), "w", encoding="utf-8") as o:
        o.write(i.read())
