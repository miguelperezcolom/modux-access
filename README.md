# Modux Access

A local reference application for managing permissions independently of Keycloak. The **Control** service hosts the **Access** bounded context and a generated Mateu administration UI. PostgreSQL stores direct and team assignments, provisioning work and change history.

[Evidence](EVIDENCE.md) · [Read the field report](REPORT.md) · [Browse the model](.modux) · [Permissions library](permissions) · [Python and FastAPI](integrations/python) · [Open the permission inspector](https://modux-permission-decoder.netlify.app/) · [Offline version](decoder.html)

![Explain the permission retained through a team](screenshots/new-retained.png)

## Documentation

[Read the guide](doc/README.md) or explore [how scoped permissions fit in a JWT](doc/src/content/docs/claim.md). The documentation site includes an interactive store example.

## Run locally

Use Java 21, Maven 3.9, Docker Compose v2, Bash, Python 3 and OpenSSL. Run commands from this repository. The example uses only loopback addresses. Keep ports 18642–18645 and 18688 free.

```bash
MODUX_SOURCE=/path/to/modux ./build.sh   # a checkout of Modux `main`, 0d1564a1 or later
./run.sh
./bootstrap.sh admin@example.com         # once: the first administrator
```

The build installs the generator and plugin when MODUX_SOURCE is supplied; later builds can use ./build.sh alone. Maven writes to .local/maven and reads the regular cache as a secondary source. Generation runs twice and checks the custom tree after each pass. The model and custom sources are committed. Generated modules appear under system.

Sign in at [http://localhost:18688](http://localhost:18688), the gateway. The password of the fixture users is in system/.env, written by the generation. Treat system/.env, .local/settings.env and the volumes as private, and keep them together across restarts. The bootstrap command needs local access to the database, works once, and is recorded in the history. If nobody administers access any more, `./bootstrap.sh --recover <email>` gives the role back to an active account.

Everybody signs in with a password and a code from an application on their phone; the first sign-in sets it up. Keycloak imports the realm only once: a local stack made before this keeps its old sign-in until you change its flow in the console, or start again with `docker compose down -v`, which deletes its data.

Mail goes to [local Mailpit](http://localhost:18645). Keycloak runs in development mode. Never expose this development stack or use real identities. Stop everything with `./stop.sh`; the data stay in their volumes.

## Try the model

1. In **Accounts**, create a fictional user with a unique email. In **Identity status**, submit their email to check delivery. Keycloak handles password setup.
2. Create an Afternoon team and a Supervisor role. In **Memberships**, add the user to Afternoon. In **Catalog**, leave Id blank and click Catalog.
3. In **Role permissions**, assign `orders.cancel` to Supervisor. Use **Assignments** to grant Supervisor twice in `store:palma`, once to the account and once to Afternoon. Use exactly one recipient per assignment. A scope of `*` applies everywhere.
4. In **Explain**, enter the email. Leave Scope blank for all paths. Copy an assignment number into Exclude assignment to preview removal. **Withdraw** the corresponding row in **Assignments**, then clear the exclusion and run Explain again. **History** searches the 25 most recent matching changes.
5. The Accounts **Disable** action disables the user and keeps the row and its history; an account cannot be deleted. Check **Identity status** for what the provider has confirmed. **Withdraw** in Assignments, and **Remove** in Memberships and Role permissions, first show what each person would lose, what they keep and why. Removing an account from a team or removing an assignment takes effect on the next local lookup.

## Portable permission previews

[PermissionPreview](system/control/control-custom/src/main/java/es/astra/custom/PermissionPreview.java) takes ordered grant paths for one account, an optional scope and an optional assignment to exclude. It returns a status and the remaining paths, preserving multiple ways to obtain the same permission. A blank scope shows an overview. Excluding an assignment outside the visible paths returns `NOT_APPLICABLE`. The Spring adapter still loads the paths and renders the existing English response.

The [eight JSON examples](system/control/control-custom/src/test/resources/explain.json) are independent of Java. Each example references named fixtures in input order and expects a status and ordered fixture names. Use them to check a new implementation. The service test suite runs them on every build.

## Use it from another application

The [permissions library](permissions) (`io.mateu.modux:modux-permissions`) is what both sides share: the catalog, the wire format, the gateway filter and the checks. It is not on Maven Central. `./build.sh` installs it locally, and so does `mvn -f permissions install`. Each [release](https://github.com/miguelperezcolom/modux-access/releases) carries its jar.

**An application generated with Modux** declares `authorization.mode: LOCAL_PERMISSIONS` in its project and its permissions in each bounded context. Modux generates the gateway, the checks of every use case, query and screen, `permissions.json`, and `publish-permissions.sh`, which registers the catalog here. Nothing has to be written by hand.

**Any other Spring service** adds the library, packages its `permissions.json`, and validates the token of its gateway with `InternalTokenDecoder` (signature, issuer, audience and expiry). Method security then reads

```java
@RequiresPermission(value = "sales:orders.cancel", scoped = true)       // the row's scope decides
@PreAuthorize("@permissions.has(authentication, 'sales', 'orders.cancel', #store)")
```

Compile with `-parameters` and derive the store from trusted order data, never from the request. [Tests](permissions/src/test/java/io/mateu/modux/permissions). **Python** has [the same decisions](integrations/python), checked against the same cases.

**Where lookups happen.** The gateway asks for the permissions of the caller on each request (`MODUX_PERMISSIONS_CACHE` keeps them longer; 0 seconds by default) and replaces the provider's token with one of its own, valid for at most a minute, that carries `perm` and none of the provider's roles. A lookup failure is a 503, a missing identity a 401. Services decide with that claim and the packaged catalog, with no HTTP or database call. A revoked permission stops working on the next request; an internal token already issued keeps its snapshot until it expires. The preview has no role in this decision.

The check unions the matching scope with global grants. Unknown names, retired positions and malformed bitsets grant nothing. Bit 0 is the least significant bit of the first byte. Bytes are base64url without padding. In sales v2, `BA` sets bit 2 and `BQ` sets bits 0 and 2. Bit 1 is retired forever.

## Inspect a token

[Open the permission inspector](https://modux-permission-decoder.netlify.app/) and select **Try example** to explore the sample permissions. Use only a test JWT on the hosted page. For offline use, download [decoder.html](decoder.html) and open it from disk.

The inspector processes tokens in the browser. Supply a trusted RSA public JWK to verify RS256 locally. The inspector compares catalog versions, flags expiry, and identifies retired and unknown bits. The page does not send the token to a server or save it in persistent storage. A signature check alone cannot establish that a token is entitled to call a given service.

![Offline permission inspector](screenshots/decoder.png)
