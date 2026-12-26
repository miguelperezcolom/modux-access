package io.mateu.modux.permissions;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class RequiresPermissionTest {
    record Order(String id, String store) {}

    /** Reads and writes as a generated repository does: the row says where it belongs. */
    static class Orders {
        private final PermissionScope scope;
        Orders(PermissionScope scope) { this.scope = scope; }

        Order row(String store) {
            var reach = scope.reach("sales:orders.view");
            if (!reach.contains("*") && !reach.contains(store)) throw new NoSuchElementException("not found");
            return new Order("1", store);
        }
    }

    static class CancelOrder {
        private final Orders orders;
        CancelOrder(Orders orders) { this.orders = orders; }

        @RequiresPermission(value = "sales:orders.cancel", scoped = true)
        public String cancel(String rowsStore) { return "cancelled in " + orders.row(rowsStore).store(); }

        @RequiresPermission("sales:orders.cancel")
        public String cancelAll() { return "all"; }

        @PreAuthorize("@permissions.has(authentication, 'sales', 'orders.cancel', #store)")
        public String byExpression(String store) { return "ok"; }
    }

    @Configuration @EnableMethodSecurity(proxyTargetClass = true)
    static class App {
        @Bean Orders orders(PermissionScope scope) { return new Orders(scope); }
        @Bean CancelOrder cancelOrder(Orders orders) { return new CancelOrder(orders); }
    }

    private final ApplicationContextRunner app = new ApplicationContextRunner().withUserConfiguration(App.class)
        .withConfiguration(AutoConfigurations.of(PermissionsAutoConfiguration.class));

    static void as(Map<String, Object> perm) {
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(Jwt.withTokenValue("t").header("alg", "RS256")
            .subject("ana").expiresAt(Instant.now().plusSeconds(60)).claim("perm", perm).claim("roles", List.of("admin")).build(), List.of()));
    }

    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void theRowsScopeDecidesNotTheScopeSomethingElseIsGrantedIn() {
        app.run(spring -> {
            var useCase = spring.getBean(CancelOrder.class);
            as(Map.of("sales", Map.of("v", 2, "store:palma", "BA", "store:ibiza", "AQ"))); // cancel in Palma, view in Ibiza
            assertEquals("cancelled in store:palma", useCase.cancel("store:palma"));
            assertThrows(NoSuchElementException.class, () -> useCase.cancel("store:ibiza"));
            assertEquals("store:ibiza", spring.getBean(Orders.class).row("store:ibiza").store()); // reading it is fine
            assertThrows(AccessDeniedException.class, useCase::cancelAll); // not everywhere
            assertEquals("ok", useCase.byExpression("store:palma"));
            assertThrows(AccessDeniedException.class, () -> useCase.byExpression("store:ibiza"));
        });
    }

    @Test void aWildcardReachesEveryScope() {
        app.run(spring -> {
            as(Map.of("sales", Map.of("v", 2, "*", "BA")));
            assertEquals("all", spring.getBean(CancelOrder.class).cancelAll());
            assertEquals("cancelled in store:ibiza", spring.getBean(CancelOrder.class).cancel("store:ibiza"));
        });
    }

    @Test void nobodyAndNothingGrantedAreRefused() {
        app.run(spring -> {
            assertThrows(AccessDeniedException.class, () -> spring.getBean(CancelOrder.class).cancel("store:palma"));
            for (var perm : List.<Map<String, Object>>of(Map.of(), Map.of("sales", Map.of("v", 2, "*", "Cg")), // retired and unknown bits
                    Map.of("sales", Map.of("*", "BA")), Map.of("sales", Map.of("v", 0, "*", "BA")), Map.of("other", Map.of("v", 2, "*", "BA")))) {
                as(perm);
                assertThrows(AccessDeniedException.class, () -> spring.getBean(CancelOrder.class).cancel("store:palma"), perm.toString());
            }
        });
    }

    @Test void anotherCatalogVersionKeepsWhatBothKnow() {
        var check = new PermissionCheck();
        for (int version : List.of(1, 2, 9)) {
            as(Map.of("sales", Map.of("v", version, "*", "DQ"))); // view, cancel and one this catalog does not know
            assertEquals(List.of("sales:orders.view", "sales:orders.view@*", "sales:orders.cancel", "sales:orders.cancel@*"), check.keys(SecurityContextHolder.getContext().getAuthentication()));
        }
    }

    @Test void theApplicationsOwnWorkRunsButATokenNeverPassesForIt() {
        app.run(spring -> {
            var system = List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_SYSTEM"));
            SecurityContextHolder.getContext().setAuthentication(
                org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated("system", null, system));
            assertEquals("cancelled in store:ibiza", spring.getBean(CancelOrder.class).cancel("store:ibiza"));
            SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                Jwt.withTokenValue("t").header("alg", "RS256").subject("system").claim("roles", List.of("SYSTEM")).build(), system));
            assertThrows(AccessDeniedException.class, () -> spring.getBean(CancelOrder.class).cancel("store:ibiza"));
        });
    }
}
