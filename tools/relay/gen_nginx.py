#!/usr/bin/env python3
"""Генерує nginx.conf ретранслятора з tools/relay/channels.txt і свіжого плейлиста.

Для кожного дозволеного каналу бере найкращий робочий потік з uz-all.m3u і робить
location /ch/<канал>/ -> каталог цього потоку на сервері мовника. Сегменти HLS у плейлистах
відносні, тож проходять через той самий location.

Запуск на сервері: python3 gen_nginx.py > nginx.conf  (див. README.md)
"""
import os
import sys
import urllib.parse
import urllib.request

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import relay  # noqa: E402

PLAYLIST = os.environ.get(
    "EFIR_PLAYLIST", "https://raw.githubusercontent.com/shcherbynaapp-ctrl/uz_tv/HEAD/playlists/uz-all.m3u")


def best_streams(skip_prefix=None):
    text = urllib.request.urlopen(PLAYLIST, timeout=60).read().decode("utf-8")
    out, cur = {}, None
    for line in text.splitlines():
        if line.startswith("#EXTINF"):
            m = line.split('tvg-id="', 1)
            cur = m[1].split('"', 1)[0].split("@")[0] if len(m) > 1 else None
        elif line and not line.startswith("#") and cur:
            if skip_prefix and line.startswith(skip_prefix):
                continue  # власна адреса ретранслятора
            out.setdefault(cur.lower(), line.strip())  # перший = найкращий (плейлист уже відсортовано)
            cur = None
    return out


def main():
    base, ids = relay.load()
    streams = best_streams(base)
    blocks = []
    for cid in ids:
        up = streams.get(cid.split("@")[0].lower())
        if not up:
            print(f"# {cid}: немає потоку в плейлисті", file=sys.stderr)
            continue
        d, _ = relay.split(up)
        host = urllib.parse.urlsplit(up).netloc
        sl = relay.slug(cid)
        # Сегменти незмінні: кешуємо на хвилину. Плейлисти оновлюються, тому лише на 2 секунди.
        blocks.append(f"""
        # {cid}
        location ~ ^/ch/{sl}/(.+\\.(ts|m4s|aac|mp4))$ {{
            proxy_pass {d}$1$is_args$args;
            proxy_set_header Host {host};
            proxy_cache_valid 200 206 60s;
            include /etc/nginx/hls-cache.conf;
        }}
        location /ch/{sl}/ {{
            proxy_pass {d};
            proxy_set_header Host {host};
            proxy_cache_valid 200 2s;
            include /etc/nginx/hls-cache.conf;
        }}""")
    print(TEMPLATE.replace("##LOCATIONS##", "".join(blocks)))


TEMPLATE = r"""
worker_processes auto;
events { worker_connections 4096; }
http {
    sendfile on;
    tcp_nopush on;
    keepalive_timeout 30;
    resolver 1.1.1.1 8.8.8.8 valid=300s ipv6=off;
    proxy_cache_path /var/cache/nginx/hls levels=1:2 keys_zone=hls:50m max_size=2g inactive=2m use_temp_path=off;
    log_format short '$remote_addr $status $request_uri $upstream_cache_status $body_bytes_sent';
    access_log /var/log/nginx/access.log short;

    server {
        listen 80;
        server_name _;
        add_header Access-Control-Allow-Origin * always;

        location = /health { return 200 "ok\n"; }
##LOCATIONS##

        location / { return 404; }
    }
}
"""

if __name__ == "__main__":
    main()
