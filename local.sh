#!/bin/bash
# source ./local.sh: the settings of the local stack. Secrets are made up once and stay out of git.
umask 077
root=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
mkdir -p "$root/.local"
for k in SPRING_DATASOURCE_PASSWORD PROVISION_PASSWORD; do
  grep -qs "^$k=" "$root/.local/settings.env" || echo "$k=$(openssl rand -hex 32)" >>"$root/.local/settings.env"
done
set -a
source "$root/.local/settings.env"
source "$root/system/.env" # written by modux:generate
ACCESS_PROJECT=${ACCESS_PROJECT:-modux-access}
ACCESS_PORT=${ACCESS_PORT:-18642} GATEWAY_PORT=${GATEWAY_PORT:-18688}
KC_PORT=${KC_PORT:-18643} DB_PORT=${DB_PORT:-18644} MAIL_PORT=${MAIL_PORT:-18645}
MODUX_IDP_ISSUER=http://localhost:$KC_PORT/realms/access
set +a
