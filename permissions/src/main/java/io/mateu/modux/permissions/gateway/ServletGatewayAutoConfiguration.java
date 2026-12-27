package io.mateu.modux.permissions.gateway;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.*;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.core.io.Resource;

/** A servlet gateway with {@code modux.permissions.gateway.access-url} exchanges tokens on its routes. */
@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty("modux.permissions.gateway.access-url")
@EnableConfigurationProperties(ServletGatewayAutoConfiguration.Settings.class)
public class ServletGatewayAutoConfiguration {

    /**
     * @param accessUrl where the Access service answers {@code /v1/permissions/{subject}}
     * @param tokenUri the provider's token endpoint, for the gateway's own service identity
     * @param issuer the {@code iss} of the internal tokens: what the services trust
     * @param signingKey the private RSA key, PKCS#8 PEM; only the {@code local} profile runs without one
     * @param publishedKeys other public keys to publish, while keys rotate
     * @param cacheFor how long a lookup may be reused: how late a revocation may arrive (zero: never)
     */
    @ConfigurationProperties("modux.permissions.gateway")
    public record Settings(String accessUrl, String tokenUri, String clientId, String clientSecret, String issuer,
                           Resource signingKey, List<Resource> publishedKeys, List<RouteSettings> routes,
                           @DefaultValue("60s") Duration tokenLifetime, @DefaultValue("4s") Duration timeout,
                           @DefaultValue("0s") Duration cacheFor, @DefaultValue("6144") int maxTokenLength) {}

    public record RouteSettings(String path, String audience, List<String> contexts) {}

    @Bean @ConditionalOnMissingBean
    SigningKeys signingKeys(Settings settings, Environment env) throws IOException {
        if (settings.signingKey() == null) {
            if (env.acceptsProfiles(Profiles.of("local")) && System.getenv("KUBERNETES_SERVICE_HOST") == null) return SigningKeys.ephemeral();
            throw new IllegalStateException("modux.permissions.gateway.signing-key is not set: the gateway signs the internal tokens"
                + " with a private RSA key (PKCS#8 PEM). Only the 'local' profile runs with one of its own.");
        }
        var others = new ArrayList<String>();
        if (settings.publishedKeys() != null) for (var key : settings.publishedKeys()) others.add(key.getContentAsString(StandardCharsets.UTF_8));
        return SigningKeys.ofPem(settings.signingKey().getContentAsString(StandardCharsets.UTF_8), others);
    }

    @Bean @ConditionalOnMissingBean
    PermissionLookup permissionLookup(Settings s) {
        for (var required : new String[][] {{"token-uri", s.tokenUri()}, {"client-id", s.clientId()}, {"client-secret", s.clientSecret()}, {"issuer", s.issuer()}})
            if (required[1] == null || required[1].isBlank()) throw new IllegalStateException("modux.permissions.gateway." + required[0] + " is not set");
        return new PermissionLookup(s.accessUrl(), s.tokenUri(), s.clientId(), s.clientSecret(), s.timeout(), s.cacheFor());
    }

    @Bean
    FilterRegistrationBean<ServletPermissionFilter> permissionFilter(Settings s, PermissionLookup lookup, SigningKeys keys, Environment env) {
        var routes = (s.routes() == null ? List.<RouteSettings>of() : s.routes()).stream()
            .map(r -> ServletPermissionFilter.Route.of(r.path(), r.audience(), r.contexts())).toList();
        var filter = new FilterRegistrationBean<>(new ServletPermissionFilter(routes, lookup,
            new InternalTokens(keys, s.issuer(), s.tokenLifetime(), s.maxTokenLength()),
            env.getProperty("server.servlet.session.cookie.name", "JSESSIONID")));
        filter.setOrder(-50); // Spring Security's is at -100
        return filter;
    }

    /** The public keys, for the services' {@code jwk-set-uri}: before the routes, which may take every path. */
    @Bean
    FilterRegistrationBean<PublicKeys> permissionPublicKeys(SigningKeys keys) {
        var filter = new FilterRegistrationBean<>(new PublicKeys(keys));
        filter.addUrlPatterns("/.well-known/permissions/jwks.json");
        filter.setOrder(-51);
        return filter;
    }

    static final class PublicKeys extends org.springframework.web.filter.OncePerRequestFilter {
        private final byte[] jwks;

        PublicKeys(SigningKeys keys) { this.jwks = tools.jackson.databind.json.JsonMapper.builder().build().writeValueAsBytes(keys.jwks()); }

        @Override protected void doFilterInternal(jakarta.servlet.http.HttpServletRequest request,
                jakarta.servlet.http.HttpServletResponse response, jakarta.servlet.FilterChain chain) throws IOException {
            response.setContentType("application/json");
            response.setHeader("Cache-Control", "max-age=300");
            response.getOutputStream().write(jwks);
        }
    }
}
