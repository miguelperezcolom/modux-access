package io.mateu.modux.permissions;

import java.util.List;

/** What the caller sees when a permission is missing. The default is Spring's AccessDeniedException. */
@FunctionalInterface
public interface PermissionDenied {
    RuntimeException because(List<String> missing);
}
