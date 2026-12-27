#!/bin/bash
# Starts Keycloak, PostgreSQL, the Access service and its gateway: http://localhost:18688
set -eu
cd "$(dirname "$0")"
source ./local.sh
docker compose up -d
until curl -sf "$MODUX_IDP_ISSUER/.well-known/openid-configuration" >/dev/null; do sleep 1; done
start() { # name jar VAR=value…
  local name=$1 jar=$2; shift 2
  [ -f ".local/$name.pid" ] && kill "$(cat ".local/$name.pid")" 2>/dev/null && sleep 1
  # each process gets its own secrets and no other
  env -i PATH="$PATH" HOME="$HOME" ${JAVA_HOME:+JAVA_HOME="$JAVA_HOME"} SERVER_ADDRESS=127.0.0.1 MODUX_IDP_ISSUER="$MODUX_IDP_ISSUER" "$@" \
    nohup java -XX:TieredStopAtLevel=1 -jar "$jar" >".local/$name.log" 2>&1 &
  echo $! >".local/$name.pid"
}
start access system/control/control-app/target/control-app-0.0.1-SNAPSHOT.jar SERVER_PORT="$ACCESS_PORT" \
  SPRING_DATASOURCE_URL="jdbc:postgresql://127.0.0.1:$DB_PORT/access" SPRING_DATASOURCE_PASSWORD="$SPRING_DATASOURCE_PASSWORD" \
  MODUX_AUTH_SECRET="$MODUX_AUTH_SECRET" MODUX_PROVISIONER_SECRET="$MODUX_PROVISIONER_SECRET" \
  MODUX_PERMISSIONS_JWKS="http://localhost:$GATEWAY_PORT/.well-known/permissions/jwks.json" MODUX_PERMISSIONS_ALSO_TRUST="${MODUX_PERMISSIONS_ALSO_TRUST:-}"
start gateway system/gateway/target/access-api-gateway-1.0.0.jar SERVER_PORT="$GATEWAY_PORT" SPRING_PROFILES_ACTIVE=local \
  MODUX_PUBLIC_URL="http://localhost:$GATEWAY_PORT" CONTROL_URL="http://localhost:$ACCESS_PORT" \
  MODUX_ACCESS_URL="http://localhost:$ACCESS_PORT" MODUX_PERMISSION_READER_SECRET="$MODUX_PERMISSION_READER_SECRET"
for name in access gateway; do
  for i in $(seq 90); do
    grep -q "Started .*Application" ".local/$name.log" && break
    kill -0 "$(cat ".local/$name.pid")" 2>/dev/null || { echo "$name stopped: see .local/$name.log"; exit 1; }
    sleep 1
  done
done
echo "Access: http://localhost:$GATEWAY_PORT (first administrator: ./bootstrap.sh admin@example.com)"
