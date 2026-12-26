package es.astra.custom;

import es.astra.access.application.usecases.identitystatus.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public record DefaultIdentityStatusSteps(JdbcTemplate db) implements IdentityStatusSteps {
    static String status(boolean active, boolean pending) {
        return (active?"Active locally":"Disabled locally, no permissions")
            +(pending?" · pending in Keycloak":" · Keycloak confirmed");
    }

    public IdentityStatusResult view(IdentityStatusCommand command) {
        String email=command.email()==null?"":command.email().trim();
        var rows=db.query("""
            select col_email,active,pending,attempted,outcome,discrepancy from identity
            join account_entity on id=person where ?='' or lower(col_email)=lower(?)
            order by pending desc,person desc limit 50
            """,(r,n)->r.getString(1)+" — "+(r.getString(6)==null || r.getBoolean(3)?status(r.getBoolean(2),r.getBoolean(3)):r.getString(6)+" · review required")
                +" · synchronizer · "+(r.getTimestamp(4)==null?"no attempts yet":r.getTimestamp(4).toInstant())
                +" · "+java.util.Objects.toString(r.getString(5),"queued"),email,email);
        return new IdentityStatusResult(rows.isEmpty()?"No account":String.join(" ◆ ",rows));
    }
}
