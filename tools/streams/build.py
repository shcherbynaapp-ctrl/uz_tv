#!/usr/bin/env python3
"""Збирає додаткові потоки узбецьких каналів з публічних плейлистів і перевіряє їх.

Що робить:
  1. Завантажує плейлисти зі sources.txt і каталог каналів iptv-org/database.
  2. Прив'язує кожен потік до каналу каталогу (за tvg-id, а якщо його нема, то за назвою),
     щоб у додатку потоки злилися з каналами iptv-org як резервні.
  3. Відкидає канали з exclude.txt (платні пакети).
  4. Перевіряє кожен потік: плейлист, варіант якості і перший відеосегмент.
  5. Пише:
       playlists/uz-extra.m3u  потоки, яких немає в iptv-org (додаток бере їх як резерв)
       playlists/uz-all.m3u    усі робочі потоки узбецьких каналів одним файлом
       playlists/report.json   результат перевірки кожного потоку
       playlists/README.md     коротка зведена таблиця

Запуск: python3 tools/streams/build.py [--no-check] [--out playlists]
Лише стандартна бібліотека Python 3.9+.
"""
import argparse
import concurrent.futures as cf
import csv
import io
import json
import os
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from collections import defaultdict

HERE = os.path.dirname(os.path.abspath(__file__))
RAW = "https://raw.githubusercontent.com"
DB = RAW + "/iptv-org/database/master/data"
DEFAULT_UA = ("Mozilla/5.0 (Linux; Android 12; Android TV) AppleWebKit/537.36 "
              "(KHTML, like Gecko) Chrome/120.0 Safari/537.36")
ATTR = re.compile(r'([\w-]+)="([^"]*)"')
COUNTRY = "UZ"


def fetch(url, timeout=60):
    req = urllib.request.Request(url, headers={"User-Agent": "efir-uz-playlist-builder"})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.read().decode("utf-8", "replace")


def read_list(name):
    with open(os.path.join(HERE, name), encoding="utf-8") as f:
        return [l.strip() for l in f if l.strip() and not l.startswith("#")]


def norm(name):
    n = name.lower()
    n = re.sub(r"\[[^\]]*\]|\([^)]*\)", " ", n)
    n = re.sub(r"\b(hd|fhd|uhd|sd|4k|tv|тв|channel|канал|телеканал|telekanali|kanali|uzbekistan|узбекистан|uz)\b", " ", n)
    return re.sub(r"[\W_]", "", n)


def parse_m3u(text):
    info = ua = ref = None
    for raw in text.splitlines():
        l = raw.strip()
        if l.upper().startswith("#EXTINF"):
            info, ua, ref = l, None, None
        elif l.lower().startswith("#extvlcopt:http-user-agent="):
            ua = l.split("=", 1)[1].strip() or None
        elif l.lower().startswith("#extvlcopt:http-referrer="):
            ref = l.split("=", 1)[1].strip() or None
        elif not l or l.startswith("#"):
            continue
        else:
            if info and l.startswith(("http://", "https://")):
                q = info.rfind('"')
                head = info[: q + 1] if q >= 0 else info.split(",")[0]
                title = (info[q + 1:] if q >= 0 else info).split(",", 1)[-1].strip()
                a = {k.lower(): v for k, v in ATTR.findall(head)}
                yield dict(attrs=a, title=title, url=l,
                           ua=ua or a.get("http-user-agent"), ref=ref or a.get("http-referrer"))
            info = ua = ref = None


def load_catalog():
    channels, byname = {}, {}
    for r in csv.DictReader(io.StringIO(fetch(DB + "/channels.csv"))):
        if r["country"] != COUNTRY:
            continue
        channels[r["id"]] = r
        for n in [r["name"]] + [a for a in r["alt_names"].split(";") if a]:
            k = norm(n)
            if len(k) >= 3:
                byname.setdefault(k, r["id"])
    logos = {}
    for r in csv.DictReader(io.StringIO(fetch(DB + "/logos.csv"))):
        if r["channel"] in channels and r["channel"] not in logos and not r["feed"]:
            logos[r["channel"]] = r["url"]
    return channels, byname, logos


def collect(channels, byname, excluded, bad_url):
    lower = {k.lower(): k for k in channels}
    seen, out, stats = set(), defaultdict(list), []
    for i, line in enumerate(read_list("sources.txt")):
        # Формат: <repo> <path> [| регулярний вираз для group-title]. Для загальних плейлистів
        # фільтр не дає зіставити за назвою, наприклад, чужий канал «Sport».
        line, _, gfilter = line.partition(" | ")
        repo, path = line.split(" ", 1)
        local = repo == "local"
        id_only = gfilter == "id-only"
        grx = re.compile(gfilter, re.I) if gfilter and not id_only else None
        url = f"{RAW}/{repo}/HEAD/" + urllib.parse.quote(path)
        try:
            if local:
                with open(os.path.join(HERE, path), encoding="utf-8") as lf:
                    text = lf.read()
            else:
                text = fetch(url)
        except Exception as e:  # джерело могли видалити: просто пропускаємо
            print(f"! {repo}/{path}: {e}", file=sys.stderr)
            stats.append(dict(source=f"{repo}/{path}", error=str(e)))
            continue
        total = added = 0
        for e in parse_m3u(text):
            total += 1
            tvg = e["attrs"].get("tvg-id") or ""
            tid, _, feed = tvg.partition("@")
            cid = lower.get(tid.lower())
            # За назвою зіставляємо лише записи без чужого tvg-id і без чужої країни,
            # інакше "Inter TV" з Венесуели стане українським "Інтером".
            country = e["attrs"].get("tvg-country", "").upper()
            if grx and not grx.search(e["attrs"].get("group-title", "")):
                continue
            if not cid and not tid and not id_only and country in ("", COUNTRY):
                cid = byname.get(norm(e["title"])) or byname.get(norm(e["attrs"].get("tvg-name", "")))
            if not cid or excluded(cid) or bad_url(e["url"]):
                continue
            key = re.sub(r"^https?://", "", e["url"]).rstrip("/")
            if key in seen:
                continue
            seen.add(key)
            added += 1
            qm = re.search(r"\((\d{3,4}[pi])\)", e["title"])
            out[cid].append(dict(
                url=e["url"], feed=feed, quality=qm.group(1) if qm else None,
                labels=re.findall(r"\[([^\]]+)\]", e["title"]),
                ua=e["ua"], ref=e["ref"], source=f"{repo}/{path}", iptv_org=(i == 0),
                logo=e["attrs"].get("tvg-logo") or None,
            ))
        stats.append(dict(source=f"{repo}/{path}", entries=total, new_streams=added))
        print(f"{repo}/{path}: {total} записів, нових потоків {added}", file=sys.stderr)
    return out, stats


# ---------- перевірка ----------

def _get(url, ua, ref, limit, timeout, rng=False):
    h = {"User-Agent": ua or DEFAULT_UA, "Accept": "*/*"}
    if ref:
        h["Referer"] = ref
    if rng:
        h["Range"] = f"bytes=0-{limit - 1}"
    req = urllib.request.Request(url, headers=h)
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.status, r.geturl(), r.headers.get("Content-Type", ""), r.read(limit)


def check(s, timeout=12):
    t0 = time.time()
    try:
        code, final, ctype, body = _get(s["url"], s["ua"], s["ref"], 512 * 1024, timeout)
        # cinerama.uz та подібні за межами Узбекистану перенаправляють на заглушку /blocked/.
        if "/blocked/" in final:
            return dict(ok=False, http=451, error="геоблок (заглушка /blocked/)")
        text = body[:200000].decode("utf-8", "replace")
        if "#EXTM3U" not in text[:1024]:
            if "<MPD" in text[:4096]:
                return dict(ok=True, kind="dash", ms=int((time.time() - t0) * 1000))
            ok = len(body) > 1024 and "text/html" not in ctype
            return dict(ok=ok, kind="direct", error=None if ok else "не відео",
                        ms=int((time.time() - t0) * 1000))
        height = None
        if "#EXT-X-STREAM-INF" in text:
            variants = []
            lines = text.splitlines()
            for j, l in enumerate(lines):
                if l.startswith("#EXT-X-STREAM-INF"):
                    m = re.search(r"RESOLUTION=\d+x(\d+)", l)
                    nxt = next((x.strip() for x in lines[j + 1:] if x.strip() and not x.startswith("#")), None)
                    if nxt:
                        variants.append((int(m.group(1)) if m else 0, nxt))
            if not variants:
                return dict(ok=False, error="порожній master-плейлист")
            height = max(v[0] for v in variants) or None
            # Перевіряємо найменший варіант: так швидше, і він є в усіх.
            var = urllib.parse.urljoin(final, min(variants)[1])
            code, final, ctype, body = _get(var, s["ua"], s["ref"], 256 * 1024, timeout)
            text = body.decode("utf-8", "replace")
        segs = [l.strip() for l in text.splitlines() if l.strip() and not l.startswith("#")]
        if not segs:
            return dict(ok=False, error="немає сегментів")
        seg = urllib.parse.urljoin(final, segs[-1])
        code, _, ctype, body = _get(seg, s["ua"], s["ref"], 64 * 1024, timeout, rng=True)
        ok = len(body) >= 1024
        return dict(ok=ok, kind="hls", height=height, error=None if ok else "порожній сегмент",
                    ms=int((time.time() - t0) * 1000))
    except urllib.error.HTTPError as e:
        return dict(ok=False, http=e.code, error=f"HTTP {e.code}")
    except Exception as e:
        return dict(ok=False, error=type(e).__name__ + ": " + str(e)[:120])


# ---------- запис ----------

def quality_of(s, res):
    h = (res or {}).get("height")
    return f"{h}p" if h else s["quality"]


def extinf(cid, ch, s, res, logo):
    tvg = cid + ("@" + s["feed"] if s["feed"] else "")
    groups = ";".join(c for c in ch["categories"].split(";") if c) or "undefined"
    labels = list(s["labels"])
    if res and not res["ok"] and res.get("http") in (401, 403, 451) and "Geo-blocked" not in labels:
        labels.append("Geo-blocked")
    title = ch["name"]
    q = quality_of(s, res)
    if q:
        title += f" ({q})"
    title += "".join(f" [{l}]" for l in labels)
    head = f'#EXTINF:-1 tvg-id="{tvg}"'
    if logo:
        head += f' tvg-logo="{logo}"'
    head += f' group-title="{groups}",{title}'
    lines = [head]
    if s["ua"]:
        lines.append(f"#EXTVLCOPT:http-user-agent={s['ua']}")
    if s["ref"]:
        lines.append(f"#EXTVLCOPT:http-referrer={s['ref']}")
    lines.append(s["url"])
    return "\n".join(lines)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", default="playlists")
    ap.add_argument("--no-check", action="store_true")
    ap.add_argument("--workers", type=int, default=48)
    args = ap.parse_args()

    channels, byname, logos = load_catalog()
    patterns = [re.compile(p) for p in read_list("exclude.txt")]
    url_patterns = [re.compile(p, re.I) for p in read_list("exclude_urls.txt")]

    def excluded(cid):
        return any(p.search(cid) for p in patterns)

    streams, stats = collect(channels, byname, excluded, lambda u: any(p.search(u) for p in url_patterns))

    # Ретранслятор в Узбекистані (tools/relay): для каналів з дозволом правовласника додаємо його адресу.
    sys.path.insert(0, os.path.join(os.path.dirname(HERE), "relay"))
    import relay
    relay_base, relay_ids = relay.load()
    relay_urls = set()
    if relay_base:
        for rid in relay_ids:
            cid = next((c for c in streams if c.lower() == rid.split("@")[0].lower()), None)
            if not cid or not streams[cid]:
                print(f"! ретранслятор: немає потоку для {rid}", file=sys.stderr)
                continue
            up = streams[cid][0]
            url = relay.relay_url(relay_base, cid, up["url"])
            relay_urls.add(url)
            streams[cid].insert(0, dict(up, url=url, labels=[], ua=None, ref=None, source="relay", iptv_org=False))
    flat = [(cid, s) for cid, lst in streams.items() for s in lst]
    print(f"Каналів: {len(streams)}, потоків: {len(flat)}", file=sys.stderr)

    results = {}
    if not args.no_check:
        with cf.ThreadPoolExecutor(args.workers) as ex:
            futs = {ex.submit(check, s): s["url"] for _, s in flat if "youtube.com/" not in s["url"]}
            for n, f in enumerate(cf.as_completed(futs), 1):
                results[futs[f]] = f.result()
                if n % 50 == 0:
                    print(f"перевірено {n}/{len(flat)}", file=sys.stderr)

    def keep(s):
        """У плейлист йде робочий потік або той, що з-за кордону відповідає 403 (ймовірно, геоблок)."""
        if args.no_check or s["url"] in relay_urls or "youtube.com/" in s["url"]:
            return True  # адресу ретранслятора лишаємо завжди: перевірка з-за кордону може не збігтися з ним у часі
        r = results.get(s["url"]) or {}
        return r.get("ok") or r.get("http") in (401, 403, 451)

    def rank(s):
        r = results.get(s["url"]) or {}
        return (not r.get("ok", True), -(r.get("height") or 0), r.get("ms") or 99999)

    os.makedirs(args.out, exist_ok=True)
    header = (f'#EXTM3U\n'
              f"# Згенеровано tools/streams/build.py {time.strftime('%Y-%m-%d %H:%M UTC', time.gmtime())}\n")
    extra, every = [header], [header]
    for cid in sorted(streams, key=lambda c: channels[c]["name"].lower()):
        ch = channels[cid]
        logo = logos.get(cid) or next((s["logo"] for s in streams[cid] if s["logo"]), None)
        for s in sorted(streams[cid], key=rank):
            if not keep(s):
                continue
            block = extinf(cid, ch, s, results.get(s["url"]), logo)
            every.append(block)
            if not s["iptv_org"]:
                extra.append(block)
    with open(os.path.join(args.out, "uz-extra.m3u"), "w", encoding="utf-8") as f:
        f.write("\n".join(extra) + "\n")
    with open(os.path.join(args.out, "uz-all.m3u"), "w", encoding="utf-8") as f:
        f.write("\n".join(every) + "\n")

    report = []
    for cid, s in flat:
        r = results.get(s["url"], {})
        report.append(dict(channel=cid, name=channels[cid]["name"], url=s["url"], source=s["source"],
                           iptv_org=s["iptv_org"], **r))
    with open(os.path.join(args.out, "report.json"), "w", encoding="utf-8") as f:
        json.dump(dict(generated=time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime()),
                       sources=stats, streams=report), f, ensure_ascii=False, indent=1)

    # Зведення.
    def tally(pred):
        ok = sum(1 for _, s in flat if pred(s) and results.get(s["url"], {}).get("ok"))
        geo = sum(1 for _, s in flat if pred(s) and results.get(s["url"], {}).get("http") in (401, 403, 451))
        chans = {c for c, s in flat if pred(s) and results.get(s["url"], {}).get("ok")}
        return sum(1 for _, s in flat if pred(s)), ok, geo, len(chans)

    iptv_chans = {c for c, s in flat if s["iptv_org"] and results.get(s["url"], {}).get("ok")}
    all_chans = {c for c, s in flat if results.get(s["url"], {}).get("ok")}
    rows = [("Лише iptv-org", *tally(lambda s: s["iptv_org"])),
            ("Додаткові джерела", *tally(lambda s: not s["iptv_org"])),
            ("Разом", *tally(lambda s: True))]
    md = ["# Плейлисти узбецьких каналів", "",
          f"Оновлено: {time.strftime('%Y-%m-%d %H:%M UTC', time.gmtime())}. "
          "Перевірка йде з серверів GitHub (США/Європа), тому потоки з геоблоком лише для Узбекистану "
          "тут відповідають 403. Вони лишаються у плейлисті з позначкою [Geo-blocked], а додаток "
          "перевіряє їх уже з телевізора в Узбекистані.", "",
          "| | Потоків | Працює | 403 (ймовірно геоблок) | Каналів з робочим потоком |",
          "|---|---|---|---|---|"]
    md += [f"| {r[0]} | {r[1]} | {r[2]} | {r[3]} | {r[4]} |" for r in rows]
    md += ["", f"Каналів, які працюють лише завдяки додатковим джерелам: {len(all_chans - iptv_chans)}.", "",
           "- `uz-extra.m3u`: потоки, яких немає в iptv-org. Додаток зливає їх з каналами iptv-org за tvg-id.",
           "- `uz-all.m3u`: усі потоки узбецьких каналів одним файлом.",
           "- `report.json`: результат перевірки кожного потоку.", "",
           "Джерела: `tools/streams/sources.txt`. Виключені канали: `tools/streams/exclude.txt`."]
    with open(os.path.join(args.out, "README.md"), "w", encoding="utf-8") as f:
        f.write("\n".join(md) + "\n")
    print("\n".join(md), file=sys.stderr)


if __name__ == "__main__":
    main()
