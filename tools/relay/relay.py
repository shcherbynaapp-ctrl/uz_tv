"""Спільна логіка ретранслятора: які канали роздаються і за якими адресами.

Використовується і tools/streams/build.py (додає адреси ретранслятора в плейлист),
і tools/relay/gen_nginx.py (генерує конфігурацію nginx на сервері в Узбекистані).
"""
import os
import re
import urllib.parse

HERE = os.path.dirname(os.path.abspath(__file__))


def load(path=os.path.join(HERE, "channels.txt")):
    """Повертає (base або None, [id каналів])."""
    base, ids = None, []
    with open(path, encoding="utf-8") as f:
        for line in f:
            line = line.split("#", 1)[0].strip()
            if not line:
                continue
            if line.startswith("base="):
                base = line[5:].strip().rstrip("/") or None
            else:
                ids.append(line)
    return base, ids


def slug(cid):
    return re.sub(r"[^A-Za-z0-9]+", "-", cid.split("@")[0]).strip("-").lower()


def split(url):
    """https://host/a/b/playlist.m3u8 -> ("https://host/a/b/", "playlist.m3u8")."""
    p = urllib.parse.urlsplit(url)
    d, _, name = p.path.rpartition("/")
    return f"{p.scheme}://{p.netloc}{d}/", name + (("?" + p.query) if p.query else "")


def relay_url(base, cid, upstream):
    return f"{base}/ch/{slug(cid)}/{split(upstream)[1]}"
