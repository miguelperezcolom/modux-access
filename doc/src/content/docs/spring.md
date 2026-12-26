---
title: Gateway and method permissions
description: Where the gateway looks up grants and where Spring checks a permission.
---

## At the gateway

The [route filter](https://github.com/miguelperezcolom/modux-access/blob/main/integrations/src/main/java/es/astra/permissions/PermissionFilter.java) requires an authenticated external JWT. The gateway uses its service identity to request `GET /v1/permissions/{subject}` for each routed request. It replaces the bearer token with an internal JWT containing the [permission claim](/claim/). A missing identity results in 401. A lookup failure results in 503.

The internal token expires at the earlier of the external expiry and five minutes from issuance. A token already issued retains its permission snapshot until expiry. The gateway keeps the signing key. See the [route configuration](https://github.com/miguelperezcolom/modux-access#spring-cloud-gateway-and-downstream-services) for the required collaborators.

## In the downstream service

Configure the resource server to validate the internal signature, issuer, audience and expiry. Enable Spring method security, register the permission bean and compile with `-parameters`.

```java
@Bean
PermissionCheck permissions() {
    return new PermissionCheck();
}
```

Apply the check to a method on a Spring-managed service called through its proxy.

```java
@PreAuthorize("@permissions.has(authentication, 'sales', 'orders.cancel', #store)")
public void cancel(String store) {
    // Execute the operation for the resolved store.
}
```

Resolve the store from trusted order data and keep the operation bound to that same store. For an order in Palma, the scope is `store:palma`.

[PermissionCheck.has](https://github.com/miguelperezcolom/modux-access/blob/main/integrations/src/main/java/es/astra/permissions/PermissionCheck.java) reads the authenticated JWT and the in-memory catalog loaded from the packaged JSON. It checks the global grant or the matching store grant. The permission check itself makes **no HTTP or JDBC calls**. Loading the order and authenticating the JWT are separate operations.
