package es.astra.custom;

import java.util.*;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** What people would lose without some of their grants, and what they would keep and why. It changes nothing. */
@Component
record Withdrawal(JdbcTemplate db) {
    static final int PEOPLE = 5;

    record Path(String email, String permission, String scope, String role, String team, boolean withdrawn) {
        boolean covers(Path other) {
            return permission.equals(other.permission) && (scope.equals("*") || scope.equals(other.scope));
        }
        String why() {
            return role + (team == null ? ", directly" : ", through " + team);
        }
        String what() {
            return permission + (scope.equals("*") ? " everywhere" : " in " + scope);
        }
    }

    /** {@code grants}: a condition over the grants view (g), with the id of the row as its parameter. */
    String preview(String grants, String id) {
        return describe(db.query("""
            with g as (select g.*, coalesce((%s), false) as withdrawn from grants g)
            select a.col_email,g.context||':'||g.permission,g.scope,r.col_name,t.col_name,g.withdrawn from g
            join account_entity a on a.id=g.person join access_role_entity r on r.id=g.role
            left join team_entity t on t.id=g.team
            where g.person in (select person from g where withdrawn)
            order by lower(a.col_email),g.permission,g.scope,g.assignment
            """.formatted(grants), (rs, n) -> new Path(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4),
                rs.getString(5), rs.getBoolean(6)), Long.valueOf(id)));
    }

    static String describe(List<Path> paths) {
        var people = paths.stream().collect(Collectors.groupingBy(Path::email, LinkedHashMap::new, Collectors.toList()));
        if (people.isEmpty()) return "Nobody has a permission through it today.";
        var lines = people.entrySet().stream().limit(PEOPLE).map(p -> one(p.getKey(), p.getValue())).collect(Collectors.joining(" "));
        return people.size() > PEOPLE ? lines + " And " + (people.size() - PEOPLE) + " more people have permissions through it." : lines;
    }

    private static String one(String email, List<Path> paths) {
        var lost = new TreeSet<String>();
        var kept = new TreeSet<String>();
        for (var path : paths) {
            if (!path.withdrawn()) continue;
            var others = paths.stream().filter(o -> !o.withdrawn() && o.covers(path)).map(Path::why).distinct().toList();
            if (others.isEmpty()) lost.add(path.what());
            else kept.add(path.what() + " (" + String.join("; ", others) + ")");
        }
        return email + (lost.isEmpty() ? " loses nothing." : " loses " + String.join(", ", lost) + ".")
                + (kept.isEmpty() ? "" : " Keeps " + String.join(", ", kept) + ".");
    }
}
