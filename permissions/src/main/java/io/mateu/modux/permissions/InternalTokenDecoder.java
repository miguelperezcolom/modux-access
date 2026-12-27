package io.mateu.modux.permissions;

import java.time.Duration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;

/** Accepts the gateway's internal tokens and nothing else: its signature, its issuer, this audience, not expired. */
public final class InternalTokenDecoder {
    private InternalTokenDecoder() {}

    public static JwtDecoder of(String jwkSetUri, String issuer, String audience) {
        var decoder = NimbusJwtDecoder.withJwkSetUri(jwkSetUri).jwsAlgorithm(SignatureAlgorithm.RS256).build();
        decoder.setJwtValidator(validator(issuer, audience));
        return decoder;
    }

    /**
     * For a service several gateways enter, each signing with its own key: the Access service, mounted in
     * more than one application. A token is checked with the keys of the gateway that says it issued it.
     *
     * @param jwkSetUriByIssuer who is trusted, and where its public keys are
     */
    public static JwtDecoder of(java.util.Map<String, String> jwkSetUriByIssuer, String audience) {
        var byIssuer = new java.util.HashMap<String, JwtDecoder>();
        jwkSetUriByIssuer.forEach((issuer, uri) -> byIssuer.put(issuer, of(uri, issuer, audience)));
        return token -> {
            String issuer;
            try {
                issuer = com.nimbusds.jwt.SignedJWT.parse(token).getJWTClaimsSet().getIssuer();
            } catch (java.text.ParseException e) {
                throw new BadJwtException("Not a signed token");
            }
            var decoder = byIssuer.get(issuer);
            if (decoder == null) throw new BadJwtException("Unknown issuer");
            return decoder.decode(token);
        };
    }

    public static OAuth2TokenValidator<Jwt> validator(String issuer, String audience) {
        if (issuer == null || issuer.isBlank() || audience == null || audience.isBlank())
            throw new IllegalArgumentException("Internal tokens need a trusted issuer and an audience");
        return new DelegatingOAuth2TokenValidator<>(
            new JwtTimestampValidator(Duration.ofSeconds(10)), new JwtIssuerValidator(issuer),
            jwt -> jwt.getExpiresAt() != null && jwt.getSubject() != null && jwt.getAudience() != null
                && jwt.getAudience().contains(audience) ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Not an internal token for " + audience, null)));
    }
}
