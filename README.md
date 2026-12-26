# Modux Access

A local reference application for managing permissions independently of Keycloak. The **Control** service hosts the **Access** bounded context and a generated Mateu administration UI. PostgreSQL stores direct and team assignments, provisioning work and change history.

[Read the field report](REPORT.md) · [Browse the model](.modux) · [Spring integration](integrations) · [Python and FastAPI](integrations/python) · [Open the permission inspector](https://modux-permission-decoder.netlify.app/) · [Offline version](decoder.html)

![Explain the permission retained through a team](screenshots/new-retained.png)

## Run locally

Use Java 21, Maven 3.9.9, Docker Compose v2, Bash, Python 3, OpenSSL and shasum. Run commands from this repository. The example uses only loopback addresses. Keep ports 18542–18545 free.

```bash
git clone https://github.com/miguelperezcolom/modux.git ../modux-generator
git -C ../modux-generator checkout --detach 3591e22374fd5857f339e3c4b49408215ee19317
MODUX_SOURCE="$PWD/../modux-generator" ./build.sh
./run.sh
```

The build installs the pinned generator and plugin when MODUX_SOURCE is supplied. Subsequent builds can use ./build.sh alone. Maven writes to .local/maven and reads the regular cache as a secondary source. Generation runs twice and checks the custom tree after each pass. The model and custom sources are committed. Generated modules appear under system/control.

After the service starts, initialize the empty database from a second terminal.

```bash
./bootstrap.sh
```

Sign in at [Administration](http://127.0.0.1:18542/oauth2/authorization/modux) as **admin@example.test**, using TEST_PASSWORD from the locally generated .local/settings.env. Reader **reader@example.test** has the same fixture password and no access. Treat that file and the volumes as private. Keep them together across restarts. The bootstrap command requires local database operator access, binds the provisioned subject and seals initialization. Running it again fails. A last-admin lockout requires an audited database recovery.

Mail goes to [local Mailpit](http://127.0.0.1:18545). Keycloak runs in development mode. Never expose this development stack or use real identities. Stop Java with Ctrl+C. Stop this stack with `docker compose --env-file .local/settings.env stop`.

## Try the model

1. In **Accounts**, create a fictional user with a unique email. In **Identity status**, submit their email to check delivery. Keycloak handles password setup.
2. Create an Afternoon team and a Supervisor role. In **Memberships**, add the user to Afternoon. In **Catalog**, leave Id blank and click Catalog.
3. In **Role permissions**, assign `orders.cancel` to Supervisor. Use **Assignments** to grant Supervisor twice in `store:palma`, once to the account and once to Afternoon. Use exactly one recipient per assignment. A scope of `*` applies everywhere.
4. In **Explain**, enter the email. Leave Scope blank for all paths. Copy an assignment number into Exclude assignment to preview removal. Delete the corresponding row in **Assignments**, then clear the exclusion and run Explain again. **History** searches the 25 most recent matching changes.
5. The Accounts **Delete** action disables the user and preserves the row. Check **Identity status** for the authoritative state. Removing an account from a team or removing an assignment takes effect on the next local lookup.

## Portable permission previews

[PermissionPreview](system/control/control-custom/src/main/java/es/astra/custom/PermissionPreview.java) takes ordered grant paths for one account, an optional scope and an optional assignment to exclude. It returns a status and the remaining paths, preserving multiple ways to obtain the same permission. A blank scope shows an overview. Excluding an assignment outside the visible paths returns `NOT_APPLICABLE`. The Spring adapter still loads the paths and renders the existing English response.

The [eight JSON examples](system/control/control-custom/src/test/resources/explain.json) are independent of Java. Each example references named fixtures in input order and expects a status and ordered fixture names. Use them to check a new implementation. The service test suite runs them on every build.

## Spring Cloud Gateway and downstream services

Build the [Spring library](integrations/pom.xml) with the project. Its JAR is under integrations/target. See the [executable integration test](integrations/src/test/java/es/astra/permissions/PermissionFilterTest.java). The integration is a route filter and a method-security bean. Supply your gateway's verified principal, service-token provider and signing key. Keep the signer exclusively at the gateway.

```java
var filter = new PermissionFilter(
    WebClient.create("http://127.0.0.1:18542"),
    permissionReaderTokenSupplier, signer,
    "https://gateway.example.test", "orders");
return routes.routes().route("orders", route -> route.path("/orders/**")
    .filters(filters -> filters.filter(filter))
    .uri("https://orders.example.test")).build();
```

Use a Spring Cloud Gateway WebFlux route behind OAuth resource-server authentication. Validate the incoming issuer, audience and expiry. The supplier returns a Mono of a client-credentials access token for permission-reader, audience control. The local realm token endpoint is http://127.0.0.1:18543/realms/astra/protocol/openid-connect/token. The reader identity can only fetch `GET /v1/permissions/{subject}`. Administrators can also inspect that endpoint.

The route filter replaces the outgoing bearer token. It includes subject, issuer, audience, timestamps, token ID and `perm`. It omits IdP authorities and limits expiry to the earlier of the external expiry and five minutes. Missing identity yields 401. A lookup failure yields 503. Set up a downstream resource server that verifies the internal public key, issuer, audience and expiry. Enable method security and register the bean in that service.

```java
@Bean PermissionCheck permissions() { return new PermissionCheck(); }

@PreAuthorize("@permissions.has(authentication, 'sales', 'orders.cancel', #store)")
public void cancel(String store) { /* enforce that the order belongs to this store */ }
```

**Where lookups happen.** The gateway requests permissions for each routed request. After JWT authentication, `PermissionCheck.has` reads the token's `perm` claim and an in-memory catalog loaded from the packaged `permissions.json`. This check makes no HTTP or JDBC calls. A token already issued retains its permission snapshot until expiry. The preview has no role in this decision.

Compile with `-parameters`. Derive the target store from trusted order data. The check unions the matching scope with global grants. Unknown names, retired positions and malformed bitsets grant nothing. Bit 0 is the least significant bit of the first byte. Bytes are base64url without padding. In sales v2, `BA` sets bit 2 and `BQ` sets bits 0 and 2. Bit 1 is retired forever.

For the live test, grant the initialized administrator Supervisor in store:palma with orders.cancel. Keep the app running. The test uses a mock incoming exchange, the live client-credentials flow and permissions endpoint, an ephemeral signer and an actual Spring method-security proxy.

```bash
set -a
source .local/settings.env
set +a
LIVE_SUBJECT=$(cat .local/initial.sub) mvn -Dmaven.repo.local="$PWD/.local/maven" \
  -Dmaven.repo.local.tail="$HOME/.m2/repository" -f integrations test
```

## Inspect a token

[Open the permission inspector](https://modux-permission-decoder.netlify.app/) and select **Try example** to explore the sample permissions. Use only a test JWT on the hosted page. For offline use, download [decoder.html](decoder.html) and open it from disk.

The inspector processes tokens in the browser. Supply a trusted RSA public JWK to verify RS256 locally. The inspector compares catalog versions, flags expiry, and identifies retired and unknown bits. The page does not send the token to a server or save it in persistent storage. A signature check alone cannot establish that a token is entitled to call a given service.

![Offline permission inspector](screenshots/decoder.png)
