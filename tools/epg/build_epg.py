#!/usr/bin/env python3
"""Збирає телепрограму узбецьких каналів з публічних XMLTV-файлів у guide.xml.gz.

1. Завантажує каталог каналів iptv-org (лише країна UZ) з назвами й альтернативними назвами.
2. Потоково читає кожне джерело з sources.txt і зіставляє його канали з каталогом:
   за xmltv id (*.uz) або за назвою, якщо в назві є ознака Узбекистану ([UZ], Uzbekistan, Ўзбекистон...)
   чи назва достатньо унікальна (див. SAFE_BY_NAME).
3. Для кожного каналу лишає джерело з найбільшою кількістю передач і пише guide.xml.gz,
   де id каналу збігається з tvg-id у плейлисті (наприклад Yoshlar.uz).

Запуск: python3 tools/epg/build_epg.py <вихідний guide.xml.gz> [--stats stats.txt]
Лише стандартна бібліотека Python 3.9+.
"""
import argparse
import csv
import gzip
import io
import os
import re
import sys
import tempfile
import time
import urllib.request
import xml.etree.ElementTree as ET
from collections import defaultdict

HERE = os.path.dirname(os.path.abspath(__file__))
CATALOG = "https://raw.githubusercontent.com/iptv-org/database/master/data/channels.csv"
UA = "Mozilla/5.0 (efir-uz-epg)"
HINT = re.compile(r"\[uz\]|\buz\b|uzbek|o['ʻ’`]?zbek|узбек|ўзбек|ozbek|\.uz\b", re.I)
# Назви, які без ознаки країни легко сплутати з чужими каналами.
AMBIGUOUS = {"sport", "navo", "milliy", "mahalla", "ftv", "my5", "kinoteatr", "toshkent", "8", "8tv",
             "luxtv", "lux", "zor", "gold", "nasaf", "vodiy", "makon", "istiqlol", "shifo", "azon"}

# Кириличні та російські варіанти назв, яких немає в каталозі.
EXTRA_NAMES = {
    "Ozbekiston.uz": ["Узбекистан", "Ўзбекистон", "O'zbekiston TV", "Uzbekistan"],
    "Ozbekiston24.uz": ["Узбекистан 24", "Ўзбекистон 24", "Uzbekistan 24"],
    "Yoshlar.uz": ["Ёшлар"],
    "Toshkent.uz": ["Тошкент", "Ташкент"],
    "Sport.uz": ["Спорт (Узбекистан)", "Sport UZ", "Uzbekistan Sport"],
    "Madaniyatvamarifat.uz": ["Маданият ва маърифат", "Madaniyat va Ma'rifat"],
    "Dunyoboylab.uz": ["Дунё бўйлаб"],
    "Bolajon.uz": ["Болажон"],
    "Navo.uz": ["Наво"],
    "Mahalla.uz": ["Маҳалла", "Махалла"],
    "OzbekistonTarixi.uz": ["Ўзбекистон тарихи"],
    "Qaraqalpaqstan.uz": ["Қарақалпақстан", "Karakalpakstan"],
    "Kinoteatr.uz": ["Кинотеатр"],
    "SevimliTV.uz": ["Севимли"],
    "ZorTV.uz": ["Zo'r TV", "Зўр ТВ"],
    "Milliy.uz": ["Миллий"],
    "FutbolTV.uz": ["Футбол ТВ"],
}


def norm(name):
    n = name.lower()
    n = re.sub(r"\[[^\]]*\]|\([^)]*\)", " ", n)
    n = re.sub(r"\b(hd|fhd|uhd|sd|4k|tv|тв|channel|канал|телеканал|telekanali|kanali|uzbekistan|узбекистан|uz)\b", " ", n)
    return re.sub(r"[\W_]", "", n)


def fetch(url, dest, timeout=120):
    req = urllib.request.Request(url, headers={"User-Agent": UA})
    with urllib.request.urlopen(req, timeout=timeout) as r, open(dest, "wb") as f:
        while True:
            b = r.read(1 << 20)
            if not b:
                break
            f.write(b)


def open_xml(path):
    f = open(path, "rb")
    head = f.read(2)
    f.seek(0)
    return gzip.GzipFile(fileobj=f) if head == b"\x1f\x8b" else f


def load_catalog():
    req = urllib.request.Request(CATALOG, headers={"User-Agent": UA})
    text = urllib.request.urlopen(req, timeout=60).read().decode("utf-8")
    ids, byname = {}, {}
    for r in csv.DictReader(io.StringIO(text)):
        if r["country"] != "UZ" or r["closed"]:
            continue
        ids[r["id"].lower()] = r["id"]
        for n in [r["name"]] + [a for a in r["alt_names"].split(";") if a] + EXTRA_NAMES.get(r["id"], []):
            k = norm(n)
            if len(k) >= 3:
                byname.setdefault(k, r["id"])
    return ids, byname


def parse_time(v):
    try:
        t = time.strptime(v[:14], "%Y%m%d%H%M%S")
        ts = time.mktime(t) - time.timezone  # як UTC
        m = re.search(r"([+-])(\d\d)(\d\d)", v[14:])
        if m:
            off = (int(m.group(2)) * 60 + int(m.group(3))) * 60
            ts -= off if m.group(1) == "+" else -off
        return ts
    except Exception:
        return None


UNMATCHED = set()


def scan(path, ids, byname, t_from, t_to):
    """Повертає ({cid: [programme elements]}, {cid: назва в джерелі})."""
    mapping, names = {}, {}
    progs = defaultdict(list)
    root = None
    for ev, el in ET.iterparse(open_xml(path), events=("start", "end")):
        if ev == "start":
            if root is None:
                root = el
            continue
        if el.tag in ("channel", "programme") and root is not None:
            # Знімаємо оброблений елемент з кореня, щоб файл на сотні мегабайт не тримати в пам'яті.
            try:
                root.remove(el)
            except ValueError:
                pass
        if el.tag == "channel":
            xid = el.get("id") or ""
            dn = [d.text or "" for d in el.findall("display-name")]
            cid = ids.get(xid.split("@")[0].lower()) if xid.lower().split("@")[0].endswith(".uz") else None
            if not cid:
                for n in dn:
                    k = norm(n)
                    c = byname.get(k)
                    if c and (HINT.search(n) or HINT.search(xid) or (k not in AMBIGUOUS and len(k) >= 6)):
                        cid = c
                        break
            if cid:
                mapping[xid] = cid
                names[cid] = dn[0] if dn else xid
            elif any(HINT.search(n) for n in dn) or HINT.search(xid):
                UNMATCHED.add(f"{xid} | {' / '.join(dn)}")
            el.clear()
        elif el.tag == "programme":
            cid = mapping.get(el.get("channel"))
            if cid:
                s, e = parse_time(el.get("start") or ""), parse_time(el.get("stop") or "")
                if s and e and e > t_from and s < t_to and (el.findtext("title") or "").strip():
                    el.set("channel", cid)
                    el.tail = None
                    progs[cid].append(el)
                    continue  # не чистимо: елемент потрібен для запису
            el.clear()
    return progs, names


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("out")
    ap.add_argument("--stats")
    args = ap.parse_args()

    ids, byname = load_catalog()
    now = time.time()
    t_from, t_to = now - 12 * 3600, now + 4 * 86400
    best = {}  # cid -> (count, source, programmes)
    report = []
    tmp = tempfile.mkdtemp()
    with open(os.path.join(HERE, "sources.txt"), encoding="utf-8") as f:
        sources = [l.strip() for l in f if l.strip() and not l.startswith("#")]
    for i, url in enumerate(sources):
        dest = os.path.join(tmp, f"src{i}")
        try:
            fetch(url, dest)
            progs, names = scan(dest, ids, byname, t_from, t_to)
        except Exception as e:
            print(f"! {url}: {e}", file=sys.stderr)
            report.append(f"{url}: помилка {type(e).__name__}: {str(e)[:100]}")
            continue
        finally:
            if os.path.exists(dest):
                os.remove(dest)
        found = {c: len(p) for c, p in progs.items() if p}
        report.append(f"{url}: каналів {len(found)}: " + ", ".join(f"{c} ({names.get(c)}, {n})" for c, n in sorted(found.items())))
        print(report[-1], file=sys.stderr)
        for cid, p in progs.items():
            if p and len(p) > best.get(cid, (0,))[0]:
                best[cid] = (len(p), url, p)

    tv = ET.Element("tv", {"generator-info-name": "efir-uz"})
    for cid in sorted(best):
        ch = ET.SubElement(tv, "channel", {"id": cid})
        ET.SubElement(ch, "display-name").text = cid.rsplit(".", 1)[0]
    total = 0
    for cid in sorted(best):
        seen = set()
        for p in sorted(best[cid][2], key=lambda e: e.get("start")):
            if p.get("start") in seen:
                continue
            seen.add(p.get("start"))
            tv.append(p)
            total += 1
    data = ET.tostring(tv, encoding="utf-8", xml_declaration=True)
    with gzip.open(args.out, "wb") as g:
        g.write(data)
    lines = [f"Оновлено: {time.strftime('%Y-%m-%d %H:%M UTC', time.gmtime())}",
             f"Каналів з програмою: {len(best)} з {len(ids)}, передач: {total}", ""]
    lines += [f"{cid}: {best[cid][0]} ({best[cid][1]})" for cid in sorted(best)]
    lines += ["", "Джерела:"] + report
    lines += ["", "Канали з ознакою Узбекистану, які не вдалося зіставити з каталогом:"] + sorted(UNMATCHED)
    if args.stats:
        with open(args.stats, "w", encoding="utf-8") as f:
            f.write("\n".join(lines) + "\n")
    print("\n".join(lines[:3]), file=sys.stderr)


if __name__ == "__main__":
    main()
