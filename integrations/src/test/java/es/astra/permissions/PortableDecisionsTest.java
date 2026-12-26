package es.astra.permissions;

import java.io.ByteArrayInputStream;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;

class PortableDecisionsTest {
    private final JsonMapper json = JsonMapper.builder().build();

    private JwtAuthenticationToken authenticated(Object perm) {
        return new JwtAuthenticationToken(Jwt.withTokenValue("fixture")
            .header("typ", "JWT").subject("fixture").claim("perm", perm).build(), List.of());
    }

    @Test void decisionsAcrossScopesAndCatalogVersions() {
        var fixture = json.readTree(getClass().getResourceAsStream("/decisions.json"));
        var check = new PermissionCheck(new ByteArrayInputStream(json.writeValueAsBytes(fixture.required("catalog"))));
        var auth = authenticated(json.convertValue(fixture.required("perm"), Map.class));
        for (var row : fixture.required("decisions")) {
            String scope = row.required("scope").asString();
            var allowed = json.convertValue(row.required("allow"), List.class);
            for (var key : List.of("a","b","c","d","e","x","y","z","retired","bulk","future")) {
                assertEquals(allowed.contains(key), check.has(auth,"shop",key,scope), scope + " " + key);
            }
            assertFalse(check.has(auth,"other","a",scope));
        }
        for (var row : fixture.required("versions")) {
            var claims = new HashMap<String,Object>();
            claims.put("v", json.convertValue(row.get("v"), Object.class));
            claims.put("*","AQ");
            assertEquals(row.required("allowed").asBoolean(),
                check.has(authenticated(Map.of("shop", claims)),"shop","a","*"), row.toString());
        }
    }

    @Configuration
    @EnableMethodSecurity
    static class Config {
        @Bean PermissionCheck permissions() { return new PermissionCheck(); }
        @Bean Orders orders() { return new Orders(); }
    }

    static class Orders {
        private final List<String> cancelled = new ArrayList<>();

        @PreAuthorize(
            "@permissions.has(authentication, 'sales', 'orders.cancel', #store)")
        public void cancel(String store, String order) { cancelled.add(order); }

        public List<String> calls() { return List.copyOf(cancelled); }
    }

    @Test void decisionsGuardTheAction() {
        var fixture = json.readTree(getClass().getResourceAsStream("/orders.json"));
        try (var context = new AnnotationConfigApplicationContext(Config.class)) {
            var service = context.getBean(Orders.class);
            var expected = new ArrayList<String>();
            for (var row : fixture.required("cases")) {
                var grants = json.convertValue(row.required("grants"), Map.class);
                var auth = authenticated(Map.of("sales", grants));
                SecurityContextHolder.getContext().setAuthentication(auth);
                var order = row.required("order").asString();
                var store = fixture.required("orders").required(order).asString();
                if (row.required("status").asInt() == 200) {
                    service.cancel(store, order);
                    expected.add(order);
                } else {
                    assertEquals(403, row.required("status").asInt());
                    assertThrows(AccessDeniedException.class,
                        () -> service.cancel(store, order));
                }
                assertEquals(expected, service.calls());
            }
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
