package es.astra.permissions;

import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.security.*;
import java.security.interfaces.*;
import java.nio.file.*;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.http.*;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.*;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

import static org.junit.jupiter.api.Assertions.*;

class PermissionFilterTest {
    @Configuration @EnableMethodSecurity
    static class Config {
        @Bean PermissionCheck permissions() { return new PermissionCheck(); }
        @Bean Orders orders() { return new Orders(); }
    }

    static class Orders {
        @PreAuthorize("@permissions.has(authentication, 'sales', 'orders.cancel', #store)")
        public String cancel(String store) { return "cancelled"; }
    }

    private JwtAuthenticationToken external(String subject) {
        return new JwtAuthenticationToken(Jwt.withTokenValue("fixture").subject(subject)
            .header("alg","RS256").expiresAt(Instant.now().plusSeconds(120))
            .claim("roles",List.of("ignored")).build(),List.of());
    }

    @Test void methodSecurityAndSignedClaim() throws Exception {
        var access=WebClient.builder().exchangeFunction(r->Mono.just(ClientResponse.create(HttpStatus.OK)
            .header("Content-Type","application/json")
            .body("{\"sub\":\"demo\",\"perm\":{\"sales\":{\"v\":2,\"store:palma\":\"BA\"},\"access\":{\"v\":1,\"*\":\"AQ\"}}}").build())).build();
        exercise(access,Mono.just("fixture"),"demo");
    }

    @Test void liveGateway() throws Exception {
        String subject=System.getenv("LIVE_SUBJECT");
        Assumptions.assumeTrue(subject!=null);
        var token=WebClient.create("http://127.0.0.1:18543").post()
            .uri("/realms/astra/protocol/openid-connect/token")
            .body(BodyInserters.fromFormData("grant_type","client_credentials")
                .with("client_id","permission-reader").with("client_secret",System.getenv("GATEWAY_SECRET")))
            .retrieve().bodyToMono(Map.class).map(r->r.get("access_token").toString());
        exercise(WebClient.create("http://127.0.0.1:18542"),token,subject);
    }

    private void exercise(WebClient access,Mono<String> token,String subject) throws Exception {
        var keys=KeyPairGenerator.getInstance("RSA");
        keys.initialize(2048);
        var pair=keys.generateKeyPair();
        var pub=(RSAPublicKey)pair.getPublic();
        var key=new RSAKey.Builder(pub).privateKey((RSAPrivateKey)pair.getPrivate()).keyID("test").build();
        var encoder=new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)));
        var filter=new PermissionFilter(access,()->token,encoder,"https://gateway.example.test","orders");
        var exchange=MockServerWebExchange.builder(MockServerHttpRequest.get("/orders"))
            .principal(external(subject)).build();
        var header=new AtomicReference<String>();
        filter.filter(exchange, e->{header.set(e.getRequest().getHeaders().getFirst("Authorization"));return Mono.empty();})
            .block(Duration.ofSeconds(8));
        String raw=header.get().substring(7);
        var decoder=NimbusJwtDecoder.withPublicKey(pub).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer("https://gateway.example.test"));
        var jwt=decoder.decode(raw);
        assertEquals(List.of("orders"),jwt.getAudience());
        assertEquals(subject,jwt.getSubject());
        assertFalse(jwt.hasClaim("roles"));
        assertTrue(jwt.getExpiresAt().isBefore(Instant.now().plusSeconds(121)));
        try(var spring=new AnnotationConfigApplicationContext(Config.class)) {
            var auth=new JwtAuthenticationToken(jwt,List.of());
            SecurityContextHolder.getContext().setAuthentication(auth);
            var service=spring.getBean(Orders.class);
            assertEquals("cancelled",service.cancel("store:palma"));
            assertThrows(AccessDeniedException.class,()->service.cancel("store:ibiza"));
            var check=spring.getBean(PermissionCheck.class);
            assertTrue(check.has(auth,"access","access.administer","store:ibiza"));
            assertFalse(check.has(auth,"sales","orders.legacy","store:palma"));
            assertFalse(check.has(auth,"sales","orders.future","store:palma"));
        } finally { SecurityContextHolder.clearContext(); }
        if ("demo".equals(subject)) {
            Files.writeString(Path.of("target/demo.jwt"),raw);
            Files.writeString(Path.of("target/demo.jwk"),key.toPublicJWK().toJSONString());
        }
    }

    @Test void missingIdentityOrMissingGrantsNeverReachRoute() {
        var filter=new PermissionFilter(WebClient.create(),Mono::empty,p->{throw new AssertionError();},"issuer","orders");
        for (boolean signedIn:List.of(false,true)) {
            var request=MockServerWebExchange.builder(MockServerHttpRequest.get("/orders"));
            if (signedIn) request.principal(external("demo"));
            var error=assertThrows(ResponseStatusException.class,()->filter.filter(request.build(),
                e->{throw new AssertionError();}).block());
            assertEquals(signedIn?503:401,error.getStatusCode().value());
        }
    }
}
