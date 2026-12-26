package io.mateu.modux.permissions.gateway;

import java.time.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;

/**
 * Asks the Access service what a subject may do, as a service identity of its own (OAuth2 client
 * credentials) that can do nothing else. Any failure is a failure: it never answers with less or older grants
 * than asked for, except within {@code cacheFor}, which is zero unless configured.
 */
public class PermissionLookup {
    public record Grants(String sub, Map<String, Object> perm) {}
    private record Known(Map<String, Object> perm, Instant until) {}

    private final RestClient access;
    private final RestClient provider;
    private final String tokenUri;
    private final String clientId;
    private final String clientSecret;
    private final Duration cacheFor;
    private final Map<String, Known> known = new ConcurrentHashMap<>();
    private volatile Known serviceToken;

    public PermissionLookup(String accessUrl, String tokenUri, String clientId, String clientSecret, Duration timeout, Duration cacheFor) {
        var http = new JdkClientHttpRequestFactory(java.net.http.HttpClient.newBuilder().connectTimeout(timeout)
            .followRedirects(java.net.http.HttpClient.Redirect.NEVER).build());
        http.setReadTimeout(timeout);
        this.access = RestClient.builder().baseUrl(accessUrl).requestFactory(http).build();
        this.provider = RestClient.builder().requestFactory(http).build();
        this.tokenUri = tokenUri;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.cacheFor = cacheFor;
    }

    public Map<String, Object> of(String subject) {
        var now = Instant.now();
        if (!cacheFor.isZero()) {
            var seen = known.get(subject);
            if (seen != null && seen.until().isAfter(now)) return seen.perm();
            if (known.size() > 10_000) known.values().removeIf(k -> !k.until().isAfter(now));
        }
        var answer = access.get().uri("/v1/permissions/{sub}", subject).headers(h -> h.setBearerAuth(token()))
            .retrieve().body(Grants.class);
        if (answer == null || !subject.equals(answer.sub()) || answer.perm() == null) throw new IllegalStateException("Missing grants");
        if (!cacheFor.isZero()) known.put(subject, new Known(answer.perm(), now.plus(cacheFor)));
        return answer.perm();
    }

    private String token() {
        var current = serviceToken;
        if (current != null && current.until().isAfter(Instant.now())) return (String) current.perm().get("token");
        var form = new LinkedMultiValueMap<String, String>();
        form.add("grant_type", "client_credentials");
        var answer = provider.post().uri(tokenUri).headers(h -> h.setBasicAuth(clientId, clientSecret))
            .contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form).retrieve().body(Map.class);
        if (answer == null || !(answer.get("access_token") instanceof String token)) throw new IllegalStateException("No service token");
        long seconds = answer.get("expires_in") instanceof Number n ? n.longValue() : 30;
        serviceToken = new Known(Map.of("token", token), Instant.now().plusSeconds(Math.max(0, seconds - 15)));
        return token;
    }
}
