#!/usr/bin/env bash
# Тимчасово: як виглядає сторінка /live YouTube для HTTP-клієнта без браузера.
for ua in "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36" "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"; do
 for id in UC9OpmkDt-iR0sNAL29_zPJw UCisKdSbTsPt16yGuN4iNgrA; do
  echo "=== $id | ${ua:13:20}"
  curl -sS -m 20 -A "$ua" -H 'Accept-Language: en' -b 'SOCS=CAI; CONSENT=YES+1' -o /tmp/y.html -w '%{http_code} %{size_download} redirects=%{num_redirects} %{url_effective}\n' "https://www.youtube.com/channel/$id/live"
  grep -o '"isLiveNow":[a-z]*\|"isLive":[a-z]*\|hlsManifestUrl\|"isLiveContent":[a-z]*\|<link rel="canonical" href="[^"]*\|LIVE_STREAM_OFFLINE\|"status":"[A-Z_]*"' /tmp/y.html | sort | uniq -c | head
  grep -bo '"isLiveNow"' /tmp/y.html | head -2
 done
done
