package es.astra.custom;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.List;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

// Workaround after generated OIDC authentication. Discard external authorities.
// The custom module only sees security-core at compile time. Require a verified
// OIDC/JWT principal with a subject, never a username-only cookie.
@Component @Order(-50)
class Access extends OncePerRequestFilter {
    private final JdbcTemplate db;
    @org.springframework.beans.factory.annotation.Value("${GATEWAY_SUBJECT:}") private String gateway;
    Access(JdbcTemplate db) { this.db=db; }

    static String subject() {
        var auth=SecurityContextHolder.getContext().getAuthentication();
        if (auth==null || !auth.isAuthenticated()) return null;
        Object user=auth.getPrincipal();
        try {
            return (String)user.getClass().getMethod("getSubject").invoke(user);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String sub=subject();
        if (sub!=null && !gateway.isBlank() && gateway.equals(sub) && "GET".equals(request.getMethod())
                && request.getRequestURI().matches("/v1/permissions/[a-zA-Z0-9._-]+")) {
            chain.doFilter(request,response);
            return;
        }
        if (sub==null || !Boolean.TRUE.equals(db.queryForObject(
                "select exists(select from grants where subject=? and permission='access.administer' and scope='*')",
                Boolean.class,sub))) {
            response.setStatus(403);
            response.getWriter().write("Access denied");
            return;
        }
        var original=SecurityContextHolder.getContext();
        var local=SecurityContextHolder.createEmptyContext();
        local.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(sub,null,List.of()));
        SecurityContextHolder.setContext(local);
        try { chain.doFilter(request,response); }
        finally { SecurityContextHolder.setContext(original); }
    }
}
