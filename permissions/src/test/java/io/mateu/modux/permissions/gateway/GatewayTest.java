package io.mateu.modux.permissions.gateway;

import static org.junit.jupiter.api.Assertions.*;

import com.sun.net.httpserver.HttpServer;
import io.mateu.modux.permissions.*;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.*;
import org.springframework.http.*;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.*;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.reactive.function.client.*;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

class GatewayTest {
    private static final String ISSUER = "https://gateway.example.test";
    private static final String GRANTS = "{\"sub\":\"ana\",\"perm\":{\"sales\":{\"v\":2,\"store:palma\":\"BA\"},\"access\":{\"v\":1,\"*\":\"AQ\"}}}";

    private HttpServer server;
    private String url;
    private SigningKeys keys = SigningKeys.ephemeral();
    private final AtomicInteger status = new AtomicInteger(200), tokenRequests = new AtomicInteger();
    private final AtomicReference<String> grants = new AtomicReference<>(GRANTS), asked = new AtomicReference<>();

    @BeforeEach void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        url = "http://127.0.0.1:" + server.getAddress().getPort();
        server.createContext("/token", ex -> { tokenRequests.incrementAndGet(); answer(ex, 200, "{\"access_token\":\"service\",\"expires_in\":60}"); });
        server.createContext("/jwks", ex -> answer(ex, 200, tools.jackson.databind.json.JsonMapper.builder().build().writeValueAsString(keys.jwks())));
        server.createContext("/v1/permissions/", ex -> {
            asked.set(ex.getRequestURI().getPath() + " " + ex.getRequestHeaders().getFirst("Authorization"));
            answer(ex, status.get(), grants.get());
        });
        server.start();
    }

    private static void answer(com.sun.net.httpserver.HttpExchange ex, int status, String body) throws java.io.IOException {
        ex.getResponseHeaders().set("Content-Type", "application/json");
        var bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.sendResponseHeaders(status, bytes.length);
        try (var out = ex.getResponseBody()) { out.write(bytes); }
    }

    @AfterEach void stop() { server.stop(0); SecurityContextHolder.clearContext(); }

    private static JwtAuthenticationToken external(String subject, Instant expires) {
        return new JwtAuthenticationToken(Jwt.withTokenValue("fixture").subject(subject).header("alg", "RS256").expiresAt(expires)
            .claim("realm_access", Map.of("roles", List.of("admin"))).claim("email", "x@example.test").build(), List.of());
    }

    private InternalTokens tokens(int max) { return new InternalTokens(keys, ISSUER, Duration.ofSeconds(60), max); }

    private ServletPermissionFilter servlet(Duration cache, int max) {
        return new ServletPermissionFilter(List.of(ServletPermissionFilter.Route.of("/orders/**", "orders", List.of("sales"))),
            new PermissionLookup(url, url + "/token", "gateway", "s", Duration.ofSeconds(2), cache), tokens(max), "GATEWAY");
    }

    private record Passed(MockHttpServletResponse response, jakarta.servlet.http.HttpServletRequest inward) {
        String token() { return inward.getHeader("Authorization").substring(7); }
    }

    private Passed call(ServletPermissionFilter filter, String path) throws Exception {
        var request = new MockHttpServletRequest("GET", path);
        request.addHeader("Authorization", "Bearer from-the-client");
        request.addHeader("X-Permissions", "everything");
        request.addHeader("Cookie", "GATEWAY=secret; X-Scope=palma");
        var response = new MockHttpServletResponse();
        var inward = new AtomicReference<jakarta.servlet.http.HttpServletRequest>();
        filter.doFilter(request, response, (rq, rs) -> inward.set((jakarta.servlet.http.HttpServletRequest) rq));
        return new Passed(response, inward.get());
    }

    @Test void aServiceGetsItsOwnTokenAndNothingElseOfTheClient() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(external("ana", Instant.now().plusSeconds(300)));
        var passed = call(servlet(Duration.ZERO, 6144), "/orders/1");
        assertEquals("/v1/permissions/ana Bearer service", asked.get());
        assertNull(passed.inward().getHeader("X-Permissions"));
        assertEquals("X-Scope=palma", passed.inward().getHeader("Cookie"));
        assertEquals(1, Collections.list(passed.inward().getHeaders("Authorization")).size());
        var jwt = InternalTokenDecoder.of(url + "/jwks", ISSUER, "orders").decode(passed.token());
        assertEquals("ana", jwt.getSubject());
        assertEquals(Set.of("iss", "sub", "aud", "iat", "exp", "jti", "perm"), jwt.getClaims().keySet());
        assertEquals(Set.of("sales"), ((Map<?, ?>) jwt.getClaims().get("perm")).keySet());
        assertTrue(jwt.getExpiresAt().isBefore(Instant.now().plusSeconds(61)));
        var check = new PermissionCheck();
        var who = new JwtAuthenticationToken(jwt, List.of());
        assertTrue(check.has(who, "sales", "orders.cancel", "store:palma"));
        assertFalse(check.has(who, "sales", "orders.cancel", "store:ibiza"));
        // another service, another issuer, another key
        assertThrows(JwtException.class, () -> InternalTokenDecoder.of(url + "/jwks", ISSUER, "stock").decode(passed.token()));
        assertThrows(JwtException.class, () -> InternalTokenDecoder.of(url + "/jwks", "https://other.test", "orders").decode(passed.token()));
        keys = SigningKeys.ephemeral();
        assertThrows(JwtException.class, () -> InternalTokenDecoder.of(url + "/jwks", ISSUER, "orders").decode(passed.token()));
    }

    @Test void aBrowserSessionIsItsVerifiedSubject() throws Exception {
        var id = OidcIdToken.withTokenValue("id").subject("ana").claim("preferred_username", "root").expiresAt(Instant.now().minusSeconds(5)).issuedAt(Instant.now().minusSeconds(60)).build();
        var session = new TestingAuthenticationToken(new DefaultOidcUser(List.of(), id), null, List.of());
        SecurityContextHolder.getContext().setAuthentication(session);
        assertEquals("ana", InternalTokenDecoder.of(url + "/jwks", ISSUER, "orders").decode(call(servlet(Duration.ZERO, 6144), "/orders").token()).getSubject());
    }

    @Test void offTheRoutesAndWithoutACallerNoIdentityGoesIn() throws Exception {
        assertNull(call(servlet(Duration.ZERO, 6144), "/orders/public").inward().getHeader("Authorization"));
        SecurityContextHolder.getContext().setAuthentication(external("ana", Instant.now().plusSeconds(300)));
        assertNull(call(servlet(Duration.ZERO, 6144), "/elsewhere").inward().getHeader("Authorization"));
        assertNull(asked.get());
    }

    @Test void aFailedLookupAClaimThatDoesNotFitAndAnExpiredCallerStopAtTheDoor() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(external("ana", Instant.now().plusSeconds(300)));
        for (int failure : List.of(500, 403, 404)) {
            status.set(failure);
            var stopped = call(servlet(Duration.ZERO, 6144), "/orders");
            assertEquals(503, stopped.response().getStatus());
            assertNull(stopped.inward());
        }
        status.set(200);
        grants.set("{\"sub\":\"somebody-else\",\"perm\":{}}");
        assertEquals(503, call(servlet(Duration.ZERO, 6144), "/orders").response().getStatus());
        grants.set(GRANTS);
        assertEquals(403, call(servlet(Duration.ZERO, 300), "/orders").response().getStatus());
        SecurityContextHolder.getContext().setAuthentication(external("ana", Instant.now().minusSeconds(1)));
        assertEquals(401, call(servlet(Duration.ZERO, 6144), "/orders").response().getStatus());
    }

    @Test void aRevocationArrivesOnTheNextRequestUnlessACacheIsConfigured() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(external("ana", Instant.now().plusSeconds(300)));
        var direct = servlet(Duration.ZERO, 6144);
        var cached = servlet(Duration.ofSeconds(30), 6144);
        call(direct, "/orders");
        call(cached, "/orders");
        grants.set("{\"sub\":\"ana\",\"perm\":{}}");
        var decoder = InternalTokenDecoder.of(url + "/jwks", ISSUER, "orders");
        assertEquals(Map.of(), decoder.decode(call(direct, "/orders").token()).getClaims().get("perm"));
        assertNotEquals(Map.of(), decoder.decode(call(cached, "/orders").token()).getClaims().get("perm"));
        assertEquals(2, tokenRequests.get()); // one service token each, reused
    }

    @Test void keysRotateWithoutRefusingTheTokensInFlight() throws Exception {
        var before = tokens(6144).issue("ana", null, "orders", List.of(), Map.of(), null);
        var old = com.nimbusds.jose.jwk.JWKSet.parse(keys.jwks()).getKeys().getFirst().toRSAKey();
        keys = new SigningKeys(new com.nimbusds.jose.jwk.gen.RSAKeyGenerator(2048).generate(), List.of(old));
        assertFalse(keys.jwks().toString().contains("\"d\""));
        var decoder = InternalTokenDecoder.of(url + "/jwks", ISSUER, "orders");
        assertEquals("ana", decoder.decode(before).getSubject());
        assertEquals("ana", decoder.decode(tokens(6144).issue("ana", null, "orders", List.of(), Map.of(), null)).getSubject());
    }

    @Test void theReactiveGatewayExchangesTheSameToken() {
        var filter = new PermissionFilter(WebClient.create(url), () -> Mono.just("service"), tokens(6144), "orders", List.of("sales"));
        var exchange = MockServerWebExchange.builder(MockServerHttpRequest.get("/orders").header("X-Permissions", "all"))
            .principal(external("ana", Instant.now().plusSeconds(120))).build();
        var headers = new AtomicReference<HttpHeaders>();
        filter.filter(exchange, e -> { headers.set(e.getRequest().getHeaders()); return Mono.empty(); }).block(Duration.ofSeconds(8));
        assertNull(headers.get().getFirst("X-Permissions"));
        assertEquals("ana", InternalTokenDecoder.of(url + "/jwks", ISSUER, "orders").decode(headers.get().getFirst("Authorization").substring(7)).getSubject());
        status.set(500);
        for (boolean signedIn : List.of(false, true)) {
            var request = MockServerWebExchange.builder(MockServerHttpRequest.get("/orders"));
            if (signedIn) request.principal(external("ana", Instant.now().plusSeconds(120)));
            var error = assertThrows(ResponseStatusException.class, () -> filter.filter(request.build(), e -> { throw new AssertionError(); }).block());
            assertEquals(signedIn ? 503 : 401, error.getStatusCode().value());
        }
    }

    @Test void aServiceTrustsTheGatewaysItNamesAndNoOther() {
        var token = tokens(6144).issue("ana", "Ana", "orders", List.of(), Map.of(), null);
        var trusting = InternalTokenDecoder.of(Map.of(ISSUER, url + "/jwks", "https://other.test", url + "/none"), "orders");
        assertEquals("Ana", trusting.decode(token).getClaimAsString("name"));
        assertThrows(JwtException.class, () -> InternalTokenDecoder.of(Map.of("https://other.test", url + "/jwks"), "orders").decode(token));
        assertThrows(JwtException.class, () -> trusting.decode("nonsense"));
    }

    @Test void onlyTheServicesOwnIdentityLooksPermissionsUp() {
        var validator = ServiceTokenDecoder.validator("https://idp.test", "access", java.util.Set.of("reader"));
        var token = org.springframework.security.oauth2.jwt.Jwt.withTokenValue("t").header("alg", "RS256").issuer("https://idp.test")
            .subject("s").audience(List.of("access")).expiresAt(Instant.now().plusSeconds(60)).claim("azp", "reader");
        assertTrue(validator.validate(token.build()).hasErrors()); // a person who signed in through that client
        assertFalse(validator.validate(token.claim("client_id", "reader").build()).hasErrors());
        assertTrue(validator.validate(token.claim("client_id", "app").claim("azp", "app").build()).hasErrors());
    }
}
