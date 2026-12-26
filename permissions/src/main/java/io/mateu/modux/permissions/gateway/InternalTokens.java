package io.mateu.modux.permissions.gateway;

import java.time.*;
import java.util.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;

/**
 * Writes the internal token: who (the provider's subject), for which service, for how long and with
 * which permissions. Nothing else of the provider's token goes in.
 */
public final class InternalTokens {
    /** The grants do not fit in a header: nobody gets part of them. */
    public static final class TooLarge extends RuntimeException {
        TooLarge(int size, int limit) { super("The internal token takes " + size + " characters, over the limit of " + limit); }
    }

    private final JwtEncoder encoder;
    private final String issuer;
    private final Duration lifetime;
    private final int maxLength;

    public InternalTokens(SigningKeys keys, String issuer, Duration lifetime, int maxLength) {
        if (issuer == null || issuer.isBlank()) throw new IllegalArgumentException("Internal tokens need an issuer");
        if (lifetime.compareTo(Duration.ofMinutes(5)) > 0 || lifetime.isNegative() || lifetime.isZero())
            throw new IllegalArgumentException("An internal token lives five minutes at most");
        this.encoder = keys.encoder();
        this.issuer = issuer;
        this.lifetime = lifetime;
        this.maxLength = maxLength;
    }

    /**
     * @param name how the screens call the person, or null: nothing is decided by it
     * @param contexts the contexts this service answers for: the others stay out of its token; empty for all
     * @param notAfter when the caller's own token expires, or null for a browser session
     */
    public String issue(String subject, String name, String audience, Collection<String> contexts, Map<String, Object> perm, Instant notAfter) {
        var now = Instant.now();
        var expires = now.plus(lifetime);
        if (notAfter != null && notAfter.isBefore(expires)) expires = notAfter;
        if (!expires.isAfter(now)) throw new IllegalArgumentException("The caller's token has expired");
        var mine = new TreeMap<>(perm);
        if (!contexts.isEmpty()) mine.keySet().retainAll(contexts);
        var builder = JwtClaimsSet.builder().issuer(issuer).subject(subject).audience(List.of(audience))
            .issuedAt(now).expiresAt(expires).id(UUID.randomUUID().toString()).claim("perm", mine);
        if (name != null) builder.claim("name", name);
        var claims = builder.build();
        var token = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).type("JWT").build(), claims)).getTokenValue();
        if (token.length() > maxLength) throw new TooLarge(token.length(), maxLength);
        return token;
    }
}
