package es.astra.custom;

import es.astra.access.application.usecases.explain.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public record DefaultExplainSteps(JdbcTemplate db) implements ExplainSteps {
    record Path(long number, String permission, String role, String team, String scope) {
        boolean applies(String target) {
            return target == null || target.isBlank() || scope.equals("*") || scope.equals(target);
        }
        public String toString() {
            return permission+" in "+scope+" via "+role+(team==null?" directly":" through "+team)+" (#"+number+")";
        }
    }

    static String describe(List<Path> paths, String scope, String excluded) {
        var visible = paths.stream().filter(p -> p.applies(scope)).toList();
        if (excluded!=null && !excluded.isBlank() && visible.stream().noneMatch(p->(""+p.number()).equals(excluded)))
            return "That assignment does not apply here.";
        String prefix = excluded==null || excluded.isBlank() ? "Effective permissions" : "Remaining without #"+excluded;
        return prefix+" — "+visible.stream().filter(p -> !(""+p.number()).equals(excluded))
            .map(Path::toString).reduce((a,b)->a+" · "+b).orElse("none");
    }

    public ExplainResult view(ExplainCommand command) {
        var paths=db.query("""
            select g.assignment,g.context||':'||g.permission,r.col_name,t.col_name,g.scope from grants g
            join account_entity a on a.id=g.person join access_role_entity r on r.id=g.role
            left join team_entity t on t.id=g.team
            where lower(a.col_email)=lower(?) order by g.assignment,g.permission
            """,(rs,n)->new Path(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5)),command.email());
        return new ExplainResult(describe(paths,command.scope(),command.excludeAssignment()));
    }
}
