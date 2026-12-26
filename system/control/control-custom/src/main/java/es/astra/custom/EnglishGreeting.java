package es.astra.custom;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

// Workaround for Home.widgets' hardcoded greeting in the Mateu JSON.
@Component
class EnglishGreeting extends OncePerRequestFilter {
    protected boolean shouldNotFilterAsyncDispatch() { return false; }
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !isAsyncDispatch(request) || !request.getRequestURI().startsWith("/mateu/v3/sync");
    }
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        var wrapper = new ContentCachingResponseWrapper(res);
        chain.doFilter(req,wrapper);
        String raw = new String(wrapper.getContentAsByteArray(),StandardCharsets.UTF_8);
        String translated = raw.replace("\"text\":\"Hola, ", "\"text\":\"Hello, ");
        if (!translated.equals(raw)) {
            wrapper.resetBuffer();
            wrapper.getOutputStream().write(translated.getBytes(StandardCharsets.UTF_8));
        }
        wrapper.copyBodyToResponse();
    }
}
