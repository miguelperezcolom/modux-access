package io.mateu.modux.permissions;

import java.util.*;
import java.util.regex.Pattern;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * What a signed-in caller may do and where. The bean is called {@code permissions}, so a policy reads
 * {@code @PreAuthorize("@permissions.has(authentication, 'sales', 'orders.cancel', #store)")}.
 * It trusts the {@code perm} map only as far as whoever validated the token: put it behind a resource
 * server that checks signature, issuer, audience and expiry ({@link InternalTokenDecoder}).
 */
public final class PermissionCheck {
    public static final String EVERYWHERE = "*";
    private static final String EVERYWHERE_SUFFIX = "@*";
    private static final Pattern SCOPE = Pattern.compile("[*]|[a-z][a-z0-9_-]*:[a-z0-9_-]+");

    private final PermissionCatalog catalog;
    private final GrantsSource source;

    public PermissionCheck() { this(PermissionCatalog.ofClasspath(), PermissionCheck::claim); }

    public PermissionCheck(PermissionCatalog catalog, GrantsSource source) {
        this.catalog = catalog;
        this.source = source;
    }

    @SuppressWarnings("unchecked")
    static Optional<Map<String, Object>> claim(Authentication authentication) {
        return authentication instanceof JwtAuthenticationToken jwt && jwt.getToken().getClaims().get("perm") instanceof Map<?, ?> perm
            ? Optional.of((Map<String, Object>) perm) : Optional.empty();
    }

    /**
     * Work of the application itself (a schedule, a reaction to an event), which its own code starts as
     * {@code ROLE_SYSTEM}. No request gets here: a token is another kind of authentication, whatever it says.
     */
    static boolean isSystem(Authentication who) {
        return who != null && who.getClass() == org.springframework.security.authentication.UsernamePasswordAuthenticationToken.class
            && who.isAuthenticated() && who.getAuthorities().stream().anyMatch(a -> "ROLE_SYSTEM".equals(a.getAuthority()));
    }

    /** Whether the permission is granted in this scope, by itself or because it is granted everywhere. */
    public boolean has(Authentication who, String context, String permission, String scope) {
        if (scope == null || !SCOPE.matcher(scope).matches()) return false;
        var scopes = scopes(who, context, permission);
        return scopes.contains(EVERYWHERE) || scopes.contains(scope);
    }

    /** The scopes a permission is granted in ({@code *}: everywhere); empty when it is not granted. */
    public Set<String> scopes(Authentication who, String context, String permission) {
        if (who == null || !who.isAuthenticated()) return Set.of();
        int bit = catalog.context(context).map(c -> c.bitOf(permission)).orElse(-1);
        if (bit >= 0 && isSystem(who)) return Set.of(EVERYWHERE);
        if (bit < 0 || !(source.of(who).orElse(Map.of()).get(context) instanceof Map<?, ?> grants)
            || !version(grants.get("v"))) return Set.of();
        var found = new TreeSet<String>();
        grants.forEach((scope, value) -> {
            if (scope instanceof String name && SCOPE.matcher(name).matches() && PermissionBits.bits(value).get(bit)) found.add(name);
        });
        return found;
    }

    /** A positive 32-bit integer; a fraction, a text or a larger number is not a catalog version. */
    private static boolean version(Object value) {
        return value instanceof Integer i && i > 0 || value instanceof Long l && l > 0 && l <= Integer.MAX_VALUE;
    }

    /**
     * Whether a key is granted: {@code context:permission} in some scope, {@code context:permission@*}
     * everywhere. In some scope is enough to offer a screen; the rows decide the rest ({@link PermissionScope}).
     */
    public boolean grants(Authentication who, String key) {
        return key.endsWith(EVERYWHERE_SUFFIX)
            ? scopes(who, key.substring(0, key.length() - EVERYWHERE_SUFFIX.length())).contains(EVERYWHERE)
            : !scopes(who, key).isEmpty();
    }

    /** The scopes of {@code context:permission}. */
    public Set<String> scopes(Authentication who, String key) {
        int colon = key.indexOf(':');
        return colon < 1 ? Set.of() : scopes(who, key.substring(0, colon), key.substring(colon + 1));
    }

    /** Every key granted, in both forms: what a screen may offer, never what an operation may do. */
    public List<String> keys(Authentication who) {
        var all = new ArrayList<String>();
        catalog.contexts().forEach((context, c) -> c.bits().stream().filter(Objects::nonNull).forEach(p -> {
            var scopes = scopes(who, context, p);
            if (!scopes.isEmpty()) all.add(context + ":" + p);
            if (scopes.contains(EVERYWHERE)) all.add(context + ":" + p + EVERYWHERE_SUFFIX);
        }));
        return all;
    }

    /** Every scope something is granted in: what a selector may offer. */
    public Set<String> scopes(Authentication who) {
        var all = new TreeSet<String>();
        catalog.contexts().forEach((context, c) -> c.bits().stream().filter(Objects::nonNull).forEach(p -> all.addAll(scopes(who, context, p))));
        return all;
    }
}
