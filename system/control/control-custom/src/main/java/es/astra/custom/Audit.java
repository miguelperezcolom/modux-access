package es.astra.custom;

import java.util.function.Supplier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.*;

// SQL triggers share the writer's transaction. No actor, no commit.
@Component
record Audit(JdbcTemplate db) implements TransactionExecutionListener {
    private static final ThreadLocal<String> WORKER = new ThreadLocal<>();

    /** Work nobody signed in for: it is recorded under its own name. */
    static <T> T as(String actor, Supplier<T> work) {
        WORKER.set(actor);
        try { return work.get(); } finally { WORKER.remove(); }
    }

    static void as(String actor, Runnable work) { as(actor, () -> { work.run(); return null; }); }

    static String actor() {
        if (WORKER.get() != null) return WORKER.get();
        var auth=SecurityContextHolder.getContext().getAuthentication();
        return auth==null || !auth.isAuthenticated() ? "" : auth.getName();
    }

    public void afterBegin(TransactionExecution transaction, Throwable failure) {
        if (failure==null && !transaction.isReadOnly())
            db.queryForObject("select set_config('app.actor',?,true)",String.class,actor());
    }
}
