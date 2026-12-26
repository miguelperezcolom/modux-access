---
title: Run locally
description: Start the reference stack and initialize a local administrator.
---

Use JDK 21, Maven 3.9.9, Docker Compose v2, Bash, Python 3, OpenSSL and shasum. Reserve ports 18542–18545. Keep the stack on loopback with fictional accounts. The bundled Keycloak runs in development mode.

```bash
git clone https://github.com/miguelperezcolom/modux-access.git
cd modux-access
git clone https://github.com/miguelperezcolom/modux.git ../modux-generator
git -C ../modux-generator checkout --detach 3591e22374fd5857f339e3c4b49408215ee19317
MODUX_SOURCE="$PWD/../modux-generator" ./build.sh
./run.sh
```

The build installs the pinned Modux artifacts locally, generates twice, checks custom source hashes and builds Control and its Spring integration.

## Initialize an empty database

Once the service starts, open a second terminal in the repository root and run `./bootstrap.sh` **once**. This command requires local database operator access. It refuses to run again after initialization.

Open [Administration](http://127.0.0.1:18542/oauth2/authorization/modux) as `admin@example.test` using the locally generated TEST_PASSWORD from `.local/settings.env`. Keep that file private and retain it with the local volumes. Read development mail in [Mailpit](http://127.0.0.1:18545).

[Try a direct role and a team role](/assignments/). Stop Java with Ctrl+C and stop the containers with `docker compose --env-file .local/settings.env stop`.
