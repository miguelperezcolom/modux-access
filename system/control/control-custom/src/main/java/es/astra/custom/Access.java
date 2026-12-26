package es.astra.custom;

import org.springframework.context.annotation.*;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.authorization.AuthorizationDecision;
import java.util.List;

@Configuration
class Access {
    static String subject(Authentication a) {
        if (a instanceof JwtAuthenticationToken j) return j.getToken().getSubject();
        return a != null && a.getPrincipal() instanceof OidcUser o ? o.getSubject() : null;
    }

    // Workaround: authorize by local grants at every request, including Mateu sync.
    @Bean @Order(0)
    SecurityFilterChain local(HttpSecurity http, JdbcTemplate db) throws Exception {
        return http.securityMatcher(req -> true)
            .csrf(c -> c.ignoringRequestMatchers("/mateu/**","/*/mateu/**","/v1/**"))
            .authorizeHttpRequests(r -> r.requestMatchers("/login/**","/oauth2/**","/error").permitAll()
                .anyRequest().access((auth, ctx) -> {
                    String sub = subject(auth.get());
                    return new AuthorizationDecision(sub != null && Boolean.TRUE.equals(db.queryForObject(
                        "select exists(select from grants where subject=? and permission='access.administer' and scope='*')",
                        Boolean.class,sub)));
                }))
            .oauth2Login(l -> l.defaultSuccessUrl("/",true))
            .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(
                token -> new JwtAuthenticationToken(token,List.of()))))
            .build();
    }
}
