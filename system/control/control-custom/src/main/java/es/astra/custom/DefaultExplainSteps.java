package es.astra.custom;

import es.astra.access.application.usecases.explain.*;
import es.astra.custom.PermissionPreview.Path;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public record DefaultExplainSteps(JdbcTemplate db) implements ExplainSteps {
    static String describe(List<Path> paths, String scope, String excluded) {
        var preview = PermissionPreview.evaluate(paths, scope, excluded);
        if (preview.status() == PermissionPreview.Status.NOT_APPLICABLE) {
            return "That assignment does not apply here.";
        }
        var title = excluded == null || excluded.isBlank() ? "Effective permissions" : "Remaining without #" + excluded;
        var details = preview.paths().stream().map(DefaultExplainSteps::format).collect(Collectors.joining(" · "));
        return title + " — " + (details.isEmpty() ? "none" : details);
    }

    private static String format(Path path) {
        var route = path.team() == null ? " directly" : " through " + path.team();
        return path.permission() + " in " + path.scope() + " via " + path.role() + route + " (#" + path.assignment() + ")";
    }

    @Override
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
