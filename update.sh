#!/usr/bin/env bash
# Update PioneerLab on the server.
#
#   ./update.sh                                   update right now
#   ./update.sh "2026-12-01 03:00" "Update to 0.2"  announce it (countdown in the app from 2 hours before), build the
#                                                 new version now while the old one runs, switch at that time
set -euo pipefail
cd "$(dirname "$0")"

AT="${1:-}"
MESSAGE="${2:-Update}"

git pull --ff-only
# build while the old version keeps running
docker compose build pioneerlab
# Plan together sessions are json files in data/sessions, the app in the container runs as uid 10001
mkdir -p data/sessions
chown -R 10001:10001 data/sessions

if [ -n "$AT" ]; then
    mkdir -p data
    # with the time zone offset of this server (e.g. 2026-12-01T03:00+01:00), so the app in the container reads the
    # same moment whatever time zone it runs in
    printf '%s\n%s\n' "$(date -d "$AT" --iso-8601=minutes)" "$MESSAGE" > data/maintenance.txt
    target=$(date -d "$AT" +%s)
    echo "Announced: $MESSAGE at $AT, waiting ($(( (target - $(date +%s)) / 60 )) minutes) ..."
    while [ "$(date +%s)" -lt "$target" ]; do
        sleep 20
    done
fi

# switch to the new version (the visitors' worlds are only in memory: they were told to copy them)
docker compose up -d pioneerlab
rm -f data/maintenance.txt
docker image prune -f > /dev/null
echo "PioneerLab updated."
