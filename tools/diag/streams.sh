#!/usr/bin/env bash
# Тимчасова діагностика потоків cinerama.uz.
for u in https://stream8.cinerama.uz/1002/tracks-v1a1/playlist.m3u8 https://stream8.cinerama.uz/1205/tracks-v1a1/mono.m3u8; do
  echo "=== $u"
  curl -sS -m 15 -A "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36" -D - "$u" -o /tmp/p.m3u8; head -c 1500 /tmp/p.m3u8; echo
  first=$(grep -v '^#' /tmp/p.m3u8 | grep . | head -1); last=$(grep -v '^#' /tmp/p.m3u8 | grep . | tail -1)
  base=$(dirname "$u")
  for s in "$first" "$last"; do
    case "$s" in http*) su="$s";; /*) su="https://stream8.cinerama.uz$s";; *) su="$base/$s";; esac
    echo "--- seg $su"; curl -sS -m 15 -o /dev/null -w '%{http_code} %{size_download} %{content_type} %{time_total}\n' "$su"
  done
done
echo | openssl s_client -connect stream8.cinerama.uz:443 -servername stream8.cinerama.uz -showcerts 2>/dev/null | grep -E 's:|i:|Verify'
