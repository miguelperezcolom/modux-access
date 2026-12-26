package es.astra.permissions;

import java.time.*;
import java.util.*;
import java.util.function.Supplier;
import org.springframework.cloud.gateway.filter.*;
import org.springframework.http.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.server.*;
import reactor.core.publisher.Mono;

/** Attach only to trusted internal routes, after authentication at the gateway. */
public final class PermissionFilter implements GatewayFilter {
    public record Grants(String sub,Map<String,Object> perm) {}
    private final WebClient access;
    private final Supplier<Mono<String>> serviceToken;
    private final JwtEncoder signer;
    private final String issuer;
    private final String audience;

    public PermissionFilter(WebClient access,Supplier<Mono<String>> serviceToken,JwtEncoder signer,
                            String issuer,String audience) {
        this.access=access;
        this.serviceToken=serviceToken;
        this.signer=signer;
        this.issuer=issuer;
        this.audience=audience;
    }

    @Override public Mono<Void> filter(ServerWebExchange exchange,GatewayFilterChain chain) {
        return exchange.getPrincipal().ofType(JwtAuthenticationToken.class)
            .filter(auth->auth.isAuthenticated() && auth.getToken().getSubject()!=null)
            .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.UNAUTHORIZED)))
            .flatMap(auth->issue(auth.getToken()))
            .flatMap(token->chain.filter(exchange.mutate().request(req->req.headers(headers->{
                headers.setBearerAuth(token);
                headers.remove("X-Permissions");
            })).build()));
    }

    private Mono<String> issue(Jwt external) {
        String subject=external.getSubject();
        Instant now=Instant.now(),expires=external.getExpiresAt();
        if (expires==null || !expires.isAfter(now) || !subject.matches("[a-zA-Z0-9._-]+"))
            return Mono.error(new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        Instant deadline=expires.isBefore(now.plusSeconds(300))?expires:now.plusSeconds(300);
        return Mono.defer(serviceToken).filter(s->!s.isBlank())
            .flatMap(token->access.get().uri("/v1/permissions/{sub}",subject)
                .headers(h->h.setBearerAuth(token)).retrieve().bodyToMono(Grants.class))
            .timeout(Duration.ofSeconds(4))
            .filter(g->subject.equals(g.sub()) && g.perm()!=null)
            .switchIfEmpty(Mono.error(new IllegalStateException("Missing grants")))
            .map(g->{
                var claims=JwtClaimsSet.builder().issuer(issuer).subject(subject).audience(List.of(audience))
                    .issuedAt(now).expiresAt(deadline).id(UUID.randomUUID().toString()).claim("perm",g.perm()).build();
                return signer.encode(JwtEncoderParameters.from(claims)).getTokenValue();
            })
            .onErrorMap(e->new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Cannot resolve permissions"));
    }
}
