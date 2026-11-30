#!/usr/bin/env bash
# Оновлює список каналів з GitHub, перегенеровує nginx.conf і перезавантажує nginx без розриву.
# Ставиться в cron раз на годину (див. README.md).
set -e
cd "$(dirname "$0")"
curl -fsSL https://raw.githubusercontent.com/shcherbynaapp-ctrl/uz_tv/HEAD/tools/relay/channels.txt -o channels.txt.new && mv channels.txt.new channels.txt
python3 gen_nginx.py > nginx.conf.new
if ! cmp -s nginx.conf.new nginx.conf; then
  mv nginx.conf.new nginx.conf
  docker compose exec -T relay nginx -t && docker compose exec -T relay nginx -s reload
else
  rm nginx.conf.new
fi
