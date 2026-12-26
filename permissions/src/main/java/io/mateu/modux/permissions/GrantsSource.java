package io.mateu.modux.permissions;

import java.util.Map;
import java.util.Optional;
import org.springframework.security.core.Authentication;

/**
 * Where the {@code perm} map of a signed-in caller comes from. By default, the claim of the internal
 * token. The Access service, which owns the grants, answers from its own tables instead.
 */
@FunctionalInterface
public interface GrantsSource {
    Optional<Map<String, Object>> of(Authentication authentication);
}
