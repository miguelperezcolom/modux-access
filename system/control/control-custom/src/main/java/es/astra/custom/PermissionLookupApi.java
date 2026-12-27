package es.astra.custom;

import io.mateu.modux.permissions.PermissionBits;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

/** What a subject may do, for the gateways. Only a gateway's own identity gets here (SecurityConfig). */
@RestController
record PermissionLookupApi(JdbcTemplate db, Catalog catalog) {

    @GetMapping("/v1/permissions/{subject}")
    Map<String, Object> read(@PathVariable String subject) {
        var granted = new TreeMap<String, Map<String, Set<String>>>(); // context, scope, permissions
        db.query("select context,scope,permission from grants where subject=?", r -> {
            granted.computeIfAbsent(r.getString(1), c -> new TreeMap<>()).computeIfAbsent(r.getString(2), s -> new TreeSet<>()).add(r.getString(3));
        }, subject);
        var known = granted.isEmpty() ? Map.<String, io.mateu.modux.permissions.PermissionCatalog.Context>of() : catalog.stored();
        var perm = new TreeMap<String, Object>();
        granted.forEach((context, scopes) -> {
            var fields = new TreeMap<String, Object>();
            scopes.forEach((scope, names) -> {
                var value = PermissionBits.encode(known.get(context), names);
                if (!value.isEmpty()) fields.put(scope, value);
            });
            if (fields.isEmpty()) return;
            fields.put("v", known.get(context).version());
            perm.put(context, fields);
        });
        return Map.of("sub", subject, "perm", perm);
    }
}
