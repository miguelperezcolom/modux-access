package io.mateu.modux.permissions.gateway;

import java.security.Principal;
import java.time.Instant;
import java.util.Optional;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Who the gateway verified: the subject of a bearer token it validated, or of the OIDC session it opened.
 * The name is for the screen to say hello with; nothing is decided by it.
 */
record Caller(String subject, String name, Instant notAfter) {
    static Optional<Caller> of(Principal principal) {
        if (!(principal instanceof Authentication who) || !who.isAuthenticated()) return Optional.empty();
        Caller caller = null;
        if (who instanceof JwtAuthenticationToken jwt && jwt.getToken().getExpiresAt() != null)
            caller = new Caller(jwt.getToken().getSubject(), name(jwt.getToken().getClaims()), jwt.getToken().getExpiresAt());
        else if (who.getPrincipal() instanceof OidcUser user) caller = new Caller(user.getSubject(), name(user.getClaims()), null);
        return Optional.ofNullable(caller).filter(c -> c.subject() != null && c.subject().matches("[a-zA-Z0-9._-]{1,255}"));
    }

    private static String name(java.util.Map<String, Object> claims) {
        var name = claims.get("name") instanceof String full && !full.isBlank() ? full : claims.get("preferred_username") instanceof String user ? user : null;
        return name == null ? null : name.substring(0, Math.min(80, name.length()));
    }
}
