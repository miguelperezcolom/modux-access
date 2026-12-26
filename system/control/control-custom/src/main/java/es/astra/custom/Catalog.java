package es.astra.custom;

import io.mateu.modux.permissions.PermissionCatalog;
import java.util.*;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;

/**
 * The permissions every context declares. Each context publishes its own, whenever it is released: publishing
 * one never touches the others. A bit keeps its owner for ever, here as in the context's permissions.lock.
 */
@RestController
class Catalog implements SmartInitializingSingleton {
    private static final tools.jackson.databind.json.JsonMapper JSON = tools.jackson.databind.json.JsonMapper.builder().build();
    private final JdbcTemplate db;
    private final TransactionTemplate tx;
    private final PermissionCatalog own;

    Catalog(JdbcTemplate db, TransactionTemplate tx, PermissionCatalog own) {
        this.db = db;
        this.tx = tx;
        this.own = own;
    }

    /** What this service itself asks for. */
    @Override public void afterSingletonsInstantiated() {
        Audit.as("system:startup", () -> own.contexts().forEach(this::publish));
    }

    @PutMapping("/v1/catalogs/{context}")
    ResponseEntity<Map<String, Object>> put(@PathVariable String context, @RequestBody String published) {
        PermissionCatalog.Context declared;
        try {
            declared = PermissionCatalog.parse(JSON.createObjectNode().set(context, JSON.readTree(published))).context(context).orElseThrow();
        } catch (IllegalArgumentException | tools.jackson.core.JacksonException e) {
            return ResponseEntity.badRequest().body(Map.of("error", String.valueOf(e.getMessage())));
        }
        var publisher = "release:" + SecurityContextHolder.getContext().getAuthentication().getName();
        var problems = Audit.as(publisher, () -> publish(context, declared));
        return problems.isEmpty() ? ResponseEntity.ok(Map.of("context", context, "v", stored().get(context).version()))
            : ResponseEntity.status(409).body(Map.of("error", String.join("; ", problems)));
    }

    /** An older release publishing late changes nothing: what is known only grows. */
    List<String> publish(String context, PermissionCatalog.Context declared) {
        return tx.execute(t -> {
            db.queryForList("select pg_advisory_xact_lock(hashtext('catalog'))");
            var before = stored().get(context);
            if (before != null && declared.version() < before.version()) return List.of();
            var problems = before == null ? List.<String>of() : PermissionCatalog.changesOfOwner(before, declared);
            if (!problems.isEmpty()) return problems;
            var known = before == null ? 0 : before.bits().size();
            for (int bit = 0; bit < declared.bits().size(); bit++) {
                var name = declared.bits().get(bit);
                if (bit >= known) db.update("insert into permission_catalog values(?,?,?,?)", context, bit, name == null ? "retired-" + bit : name, name != null);
                else if (name == null) db.update("update permission_catalog set active=false where context=? and bit_index=? and active", context, bit);
            }
            db.update("insert into catalog_version(context,version) values(?,?) on conflict(context) do update set version=excluded.version, published=now() where catalog_version.version<excluded.version",
                context, declared.version());
            return List.<String>of();
        });
    }

    Map<String, PermissionCatalog.Context> stored() {
        var bits = new TreeMap<String, List<String>>();
        db.query("select context,permission,active from permission_catalog order by context,bit_index",
            r -> { bits.computeIfAbsent(r.getString(1), c -> new ArrayList<>()).add(r.getBoolean(3) ? r.getString(2) : null); });
        var all = new TreeMap<String, PermissionCatalog.Context>();
        db.query("select context,version from catalog_version", r -> { all.put(r.getString(1), new PermissionCatalog.Context(r.getInt(2), bits.getOrDefault(r.getString(1), List.of()))); });
        return all;
    }
}
