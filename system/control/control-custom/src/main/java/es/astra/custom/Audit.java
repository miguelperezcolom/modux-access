package es.astra.custom;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.*;

// SQL triggers share the writer's transaction. No actor, no commit.
@Component
record Audit(JdbcTemplate db)
        implements TransactionExecutionListener {

    static String actor() {
        var auth=SecurityContextHolder.getContext().getAuthentication();
        return auth==null || !auth.isAuthenticated() ? "" : auth.getName();
    }

    public void afterBegin(TransactionExecution transaction, Throwable failure) {
        if (failure==null && !transaction.isReadOnly())
            db.queryForObject("select set_config('app.actor',?,true)",String.class,actor());
    }
}
