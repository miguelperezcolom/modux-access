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
