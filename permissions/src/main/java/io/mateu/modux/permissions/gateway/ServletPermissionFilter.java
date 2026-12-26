package io.mateu.modux.permissions.gateway;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.PathContainer;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

/**
 * The exchange of tokens for the servlet flavour of Spring Cloud Gateway, after its security filters.
 * On a route to a service, whatever Authorization the client sent is replaced by an internal token for that
 * service. Everywhere else it is dropped. The gateway's own session cookie never goes in.
 */
public final class ServletPermissionFilter extends OncePerRequestFilter {
    public record Route(PathPattern path, String audience, List<String> contexts) {
        public static Route of(String path, String audience, List<String> contexts) {
            return new Route(PathPatternParser.defaultInstance.parse(path), audience, contexts == null ? List.of() : List.copyOf(contexts));
        }
    }

    private static final Set<String> STRIPPED = Set.of("authorization", "x-permissions");
    private final List<Route> routes;
    private final PermissionLookup lookup;
    private final InternalTokens tokens;
    private final String sessionCookie;

    public ServletPermissionFilter(List<Route> routes, PermissionLookup lookup, InternalTokens tokens, String sessionCookie) {
        this.routes = List.copyOf(routes);
        this.lookup = lookup;
        this.tokens = tokens;
        this.sessionCookie = sessionCookie;
    }

    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var path = PathContainer.parsePath(request.getRequestURI());
        var route = routes.stream().filter(r -> r.path().matches(path)).findFirst().orElse(null);
        String token = null;
        // a request the security let through without signing in (a public endpoint) goes in without identity
        var caller = Caller.of(SecurityContextHolder.getContext().getAuthentication()).orElse(null);
        if (route != null && caller != null) {
            try {
                if (caller.notAfter() != null && !caller.notAfter().isAfter(Instant.now())) {
                    response.sendError(401);
                    return;
                }
                token = tokens.issue(caller.subject(), caller.name(), route.audience(), route.contexts(), lookup.of(caller.subject()), caller.notAfter());
            } catch (InternalTokens.TooLarge e) {
                LoggerFactory.getLogger(getClass()).error("{}: {}. Assign in * or to fewer scopes.", route.audience(), e.getMessage());
                response.sendError(403, "Too many scoped permissions for one request");
                return;
            } catch (RuntimeException e) {
                LoggerFactory.getLogger(getClass()).warn("Cannot resolve permissions: {}", // the kind of failure, never the answer
                    e instanceof org.springframework.web.client.RestClientResponseException http ? "HTTP " + http.getStatusCode().value() : e.getClass().getSimpleName());
                response.setHeader(HttpHeaders.RETRY_AFTER, "5");
                response.sendError(503, "Cannot resolve permissions");
                return;
            }
        }
        chain.doFilter(new Inward(request, token), response);
    }

    private final class Inward extends HttpServletRequestWrapper {
        private final String token;

        Inward(HttpServletRequest request, String token) {
            super(request);
            this.token = token;
        }

        @Override public String getHeader(String name) {
            var values = getHeaders(name);
            return values.hasMoreElements() ? values.nextElement() : null;
        }

        @Override public Enumeration<String> getHeaders(String name) {
            var key = name.toLowerCase(Locale.ROOT);
            if (key.equals("authorization") && token != null) return Collections.enumeration(List.of("Bearer " + token));
            if (STRIPPED.contains(key)) return Collections.emptyEnumeration();
            if (!key.equals("cookie")) return super.getHeaders(name);
            var kept = Collections.list(super.getHeaders(name)).stream().flatMap(line -> Arrays.stream(line.split(";")))
                .map(String::trim).filter(c -> !c.isEmpty() && !c.startsWith(sessionCookie + "=")).collect(Collectors.joining("; "));
            return kept.isEmpty() ? Collections.emptyEnumeration() : Collections.enumeration(List.of(kept));
        }

        @Override public Enumeration<String> getHeaderNames() {
            var names = Collections.list(super.getHeaderNames()).stream()
                .filter(n -> !STRIPPED.contains(n.toLowerCase(Locale.ROOT)) && getHeaders(n).hasMoreElements())
                .collect(Collectors.toCollection(ArrayList::new));
            if (token != null) names.add("Authorization");
            return Collections.enumeration(names);
        }
    }
}
