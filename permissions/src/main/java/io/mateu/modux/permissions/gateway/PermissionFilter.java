package io.mateu.modux.permissions.gateway;

import java.time.*;
import java.util.*;
import java.util.function.Supplier;
import org.springframework.cloud.gateway.filter.*;
import org.springframework.http.*;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.server.*;
import reactor.core.publisher.Mono;

/**
 * The exchange of tokens for a reactive Spring Cloud Gateway. Attach only to trusted internal routes,
 * after authentication at the gateway. {@link ServletPermissionFilter} is the same for the servlet one.
 */
public final class PermissionFilter implements GatewayFilter {
    private final WebClient access;
    private final Supplier<Mono<String>> serviceToken;
    private final InternalTokens tokens;
    private final String audience;
    private final List<String> contexts;

    public PermissionFilter(WebClient access, Supplier<Mono<String>> serviceToken, InternalTokens tokens,
                            String audience, List<String> contexts) {
        this.access = access;
        this.serviceToken = serviceToken;
        this.tokens = tokens;
        this.audience = audience;
        this.contexts = List.copyOf(contexts);
    }

    @Override public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        return exchange.getPrincipal().flatMap(p -> Mono.justOrEmpty(Caller.of(p)))
            .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.UNAUTHORIZED)))
            .flatMap(this::issue)
            .flatMap(token -> chain.filter(exchange.mutate().request(req -> req.headers(headers -> {
                headers.setBearerAuth(token);
                headers.remove("X-Permissions");
            })).build()));
    }

    private Mono<String> issue(Caller caller) {
        if (caller.notAfter() != null && !caller.notAfter().isAfter(Instant.now()))
            return Mono.error(new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        return Mono.defer(serviceToken).filter(s -> !s.isBlank())
            .flatMap(token -> access.get().uri("/v1/permissions/{sub}", caller.subject())
                .headers(h -> h.setBearerAuth(token)).retrieve().bodyToMono(PermissionLookup.Grants.class))
            .timeout(Duration.ofSeconds(4))
            .filter(g -> caller.subject().equals(g.sub()) && g.perm() != null)
            .switchIfEmpty(Mono.error(new IllegalStateException("Missing grants")))
            .map(g -> tokens.issue(caller.subject(), caller.name(), audience, contexts, g.perm(), caller.notAfter()))
            .onErrorMap(e -> e instanceof InternalTokens.TooLarge
                ? new ResponseStatusException(HttpStatus.FORBIDDEN, "Too many scoped permissions for one request")
                : new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Cannot resolve permissions"));
    }
}
