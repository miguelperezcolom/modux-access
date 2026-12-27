#!/bin/bash
# Stops what run.sh started; the data stay in their volumes.
cd "$(dirname "$0")"
source ./local.sh
for name in access gateway; do [ -f ".local/$name.pid" ] && kill "$(cat ".local/$name.pid")" 2>/dev/null; rm -f ".local/$name.pid"; done
docker compose stop
