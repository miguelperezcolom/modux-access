#!/bin/bash
set -eu
source ./local.sh
unset PROVISION_PASSWORD TEST_PASSWORD GATEWAY_SECRET
exec java -jar system/control/control-app/target/control-app-0.0.1-SNAPSHOT.jar
