package io.mateu.modux.permissions;

import java.util.*;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * The scopes the caller may reach for what is being done right now: those of the permission of the
 * running operation ({@link RequiresPermission}), or outside one, those of the permission that reads
 * the rows. A thread with no caller reaches none.
 */
public final class PermissionScope {
    private static final ThreadLocal<Deque<List<String>>> RUNNING = ThreadLocal.withInitial(ArrayDeque::new);
    private final PermissionCheck permissions;

    public PermissionScope(PermissionCheck permissions) { this.permissions = permissions; }

    static void enter(List<String> keys) { RUNNING.get().push(keys); }

    static void leave() {
        var stack = RUNNING.get();
        stack.pop();
        if (stack.isEmpty()) RUNNING.remove();
    }

    /** The scopes in reach, {@code *} for all of them. */
    public Set<String> reach(String... toRead) {
        var who = SecurityContextHolder.getContext().getAuthentication();
        var running = RUNNING.get().peek();
        if (running == null) RUNNING.remove();
        var scopes = new TreeSet<String>();
        for (var key : running != null ? running : List.of(toRead)) scopes.addAll(permissions.scopes(who, key));
        return scopes;
    }
}
