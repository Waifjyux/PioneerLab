# Deploying PioneerLab

PioneerLab runs as a Docker container behind [Caddy](https://caddyserver.com) (HTTPS certificates are fetched and
renewed automatically). A small vServer with 4 GB RAM is enough for a few hundred visitors at the same time.

## What you need

- a vServer with Linux (e.g. Debian / Ubuntu), 4 GB RAM, ports 80 and 443 open
- a domain (or subdomain) whose A / AAAA record points to the server
- Docker with the compose plugin: `curl -fsSL https://get.docker.com | sh`

## First start

```bash
git clone https://github.com/Waifjyux/PioneerLab.git
cd PioneerLab
cp .env.example .env
nano .env                 # DOMAIN=..., legal data (see below)
docker compose up -d --build
```

The first build takes a few minutes (Maven and the frontend). Then open `https://<your domain>`.
Logs: `docker compose logs -f pioneerlab`.

## Game pictures

The settings menu (gear in the top bar) can show the official Satisfactory item icons and building pictures instead
of PioneerLab's drawn icons. These pictures are game assets (© Coffee Stain Studios) and are not in the repo: the
Docker build downloads them with `scripts/fetch-official-icons.sh` (from the SatisfactoryTools repo on GitHub). If
the download fails the build still works and only the drawn icons are offered. For local development run
`sh scripts/fetch-official-icons.sh` once.

## Search engines and link previews

The page carries a description, Open Graph tags (preview picture `social-preview.png` when the link is posted on
Reddit / Discord / ...), structured data and a short text for crawlers without JavaScript, plus `robots.txt`,
`sitemap.xml` and `llms.txt` (a summary for AI assistants). The address comes from `DOMAIN` in `.env`;
`robots.txt`, `sitemap.xml` and `llms.txt` contain `pioneer-lab.net` – change them if you host it under another domain.

After the first start: add the domain to the [Google Search Console](https://search.google.com/search-console)
(and Bing Webmaster Tools), verify it with a DNS TXT record and submit `https://<your domain>/sitemap.xml`.

## Legal notice and privacy policy

The privacy policy (`/privacy`) is always there and describes what PioneerLab does: no tracking, no third party
content, the world only lives in the server's memory for 10 minutes after the visitor leaves, access log 7 days.
Fill in `LEGAL_HOSTER` in `.env` (your hosting company).

The legal notice (`/legal-notice`, Impressum) only shows your data when `LEGAL_NAME` is set. A purely private,
non-commercial site without ads arguably needs none in Germany (§ 5 DDG: "geschäftsmäßig") – that is not legal
advice, decide yourself. Without a name it says "private, non-commercial fan project".

## Updates and maintenance

```bash
./update.sh                                    # update right now
./update.sh "2026-12-01 03:00" "Update to 0.2"   # announce it
```

With a time, visitors see a yellow "!" with a countdown in the top bar from 2 hours before (and a warning 15 minutes
before) telling them to copy their world. The new version is built right away while the old one keeps running and
is switched on at that time. The worlds of visitors are only kept in memory, so they are gone after the switch.
"Plan together" sessions are not lost: they are json files in `data/sessions/` (written every minute and when the app
stops, deleted after 180 days = half a year without a visit). The app runs as uid 10001, `update.sh` gives that folder to it; on a
manual setup run `mkdir -p data/sessions && chown -R 10001:10001 data/sessions` once.

To only announce something without the script: write the time (server time zone) and a message into
`data/maintenance.txt`. At that time the application stops (Docker starts it again). Delete the file to cancel.

## Protection built in

- Caddy: requests larger than 4 MB are refused.
- App: at most 20 requests per second per IP (bursts up to 60), so a single script can not keep the server busy.
- App: limits per world (60 factories, 500 machine boxes, 2000 belts ...), broken or edited saves are refused.
- App: new visitors get a "busy, try again in a few minutes" page when the memory is nearly full.

Settings (environment variables in `docker-compose.yml`): `PIONEERLAB_GUARD_REQUESTSPERSECOND`,
`PIONEERLAB_GUARD_MAXREQUESTKB`, `PIONEERLAB_MAINTENANCE_WARNHOURS`, memory with `mem_limit` / `JAVA_OPTS`.
