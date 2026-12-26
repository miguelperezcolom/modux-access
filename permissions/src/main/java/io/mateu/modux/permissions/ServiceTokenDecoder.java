package io.mateu.modux.permissions;

import java.util.Set;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;

/**
 * Accepts the provider's token of a service, never of a person: issued by it, meant for this audience, and
 * obtained by one of these clients with its own secret ({@code client_credentials}).
 */
public final class ServiceTokenDecoder {
    private ServiceTokenDecoder() {}

    public static JwtDecoder of(String jwkSetUri, String issuer, String audience, Set<String> clients) {
        var decoder = NimbusJwtDecoder.withJwkSetUri(jwkSetUri).jwsAlgorithm(SignatureAlgorithm.RS256).build();
        decoder.setJwtValidator(validator(issuer, audience, clients));
        return decoder;
    }

    public static OAuth2TokenValidator<Jwt> validator(String issuer, String audience, Set<String> clients) {
        return new DelegatingOAuth2TokenValidator<>(InternalTokenDecoder.validator(issuer, audience), jwt -> {
            // Keycloak names the client in azp, and says client_id only when the client itself signed in
            var client = jwt.getClaimAsString("client_id");
            return client != null && clients.contains(client) && client.equals(jwt.getClaimAsString("azp"))
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Not a service allowed here", null));
        });
    }
}
