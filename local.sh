#!/bin/bash
set -eu
umask 077
if ! test -f ../local.env; then
  for k in SPRING_DATASOURCE_PASSWORD PROVISION_PASSWORD GATEWAY_SECRET MODUX_AUTH_SECRET SYNC_SECRET TEST_PASSWORD; do
    echo "$k=$(openssl rand -hex 32)"
  done >../local.env
fi
set -a
source ../local.env
set +a
export SERVER_ADDRESS=127.0.0.1 SPRING_DATASOURCE_URL=jdbc:postgresql://127.0.0.1:18544/${DATABASE:-access}
docker compose up -d
export MODUX_PUBLIC_URL=http://127.0.0.1:18542
python3 realm.py >../initial.sub
export GATEWAY_SUBJECT=$(cat ../gateway.sub)
export SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_AUDIENCES=control
