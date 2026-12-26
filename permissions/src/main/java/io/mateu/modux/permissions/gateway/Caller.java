package io.mateu.modux.permissions.gateway;

import java.security.Principal;
import java.time.Instant;
import java.util.Optional;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** Who the gateway verified: the subject of a bearer token it validated, or of the OIDC session it opened. Never a name or an email. */
record Caller(String subject, Instant notAfter) {
    static Optional<Caller> of(Principal principal) {
        if (!(principal instanceof Authentication who) || !who.isAuthenticated()) return Optional.empty();
        Caller caller = null;
        if (who instanceof JwtAuthenticationToken jwt && jwt.getToken().getExpiresAt() != null)
            caller = new Caller(jwt.getToken().getSubject(), jwt.getToken().getExpiresAt());
        else if (who.getPrincipal() instanceof OidcUser user) caller = new Caller(user.getSubject(), null);
        return Optional.ofNullable(caller).filter(c -> c.subject() != null && c.subject().matches("[a-zA-Z0-9._-]{1,255}"));
    }
}
