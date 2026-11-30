# Ретранслятор Efir UZ

Сервер з IP в Узбекистані, який бере **дозволені правовласником** канали і роздає їх глядачам за кордоном.
Канали без письмового дозволу сюди не додаються.

## Що потрібно

- VPS в Узбекистані (Ubuntu 22.04+, 1–2 ядра, 1–2 ГБ RAM), бажано з безлімітним трафіком.
- Домен або піддомен, наприклад `tv.example.uz`, підключений до Cloudflare (режим проксі, помаранчева хмарка).
  Cloudflare кешує сегменти і бере на себе основний трафік.

## Встановлення (один раз)

```sh
sudo apt update && sudo apt install -y docker.io docker-compose-v2 python3 git
git clone https://github.com/shcherbynaapp-ctrl/uz_tv.git && cd uz_tv/tools/relay
python3 gen_nginx.py > nginx.conf
sudo docker compose up -d
curl http://localhost/health        # має відповісти ok
```

Оновлення списку каналів щогодини:

```sh
(crontab -l 2>/dev/null; echo "7 * * * * cd $PWD && ./update.sh >> update.log 2>&1") | crontab -
```

## Як додати канал

1. У `tools/relay/channels.txt` впишіть `base=https://tv.example.uz` (один раз) і id каналу, на який є дозвіл.
2. Після коміту нічна збірка плейлиста додасть адресу ретранслятора першою для цього каналу,
   а сервер підхопить канал протягом години (`update.sh`).

Перевірка: `https://tv.example.uz/ch/yoshlar-uz/playlist.m3u8` має віддавати плейлист з-за кордону.

## Скільки це коштує

Без CDN кожен глядач тягне 2–4 Мбіт/с з VPS. Через Cloudflare VPS віддає кожен сегмент один раз на точку присутності,
тож навантаження на сервер мале, а глядачів може бути багато.
