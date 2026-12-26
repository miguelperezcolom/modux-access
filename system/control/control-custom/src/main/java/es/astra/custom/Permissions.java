package es.astra.custom;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.beans.factory.SmartInitializingSingleton;

// Workaround for the dynamic context and scope keys in the gateway contract.
@RestController
record Permissions(JdbcTemplate db) implements SmartInitializingSingleton {
    public void afterSingletonsInstantiated() {
        var stored=db.query("select context,bit_index,permission,active from permission_catalog",
            (r,n)->new Catalog.Entry(r.getString(1),r.getInt(2),r.getString(3),r.getBoolean(4)));
        if (stored.size()!=Catalog.data.size() || !stored.containsAll(Catalog.data))
            throw new IllegalStateException("Catalog conflicts with permanent bit ownership");
    }

    @GetMapping("/v1/permissions/{subject}")
    Map<String,Object> read(@PathVariable String subject) {
        Map<String,Set<String>> scopes=new TreeMap<>();
        db.query("select scope,permission from grants where subject=?", r->{
            scopes.computeIfAbsent(r.getString(1),s->new TreeSet<>()).add(r.getString(2));
        },subject);
        Map<String,Map<String,Object>> permissions=new TreeMap<>();
        Catalog.versions.forEach((context,version)->{
            var fields=new TreeMap<String,Object>();
            fields.put("v",version);
            scopes.forEach((scope,names)->{
                String value=Bits.encode(Catalog.data,context,names);
                if (!value.isEmpty()) fields.put(scope,value);
            });
            if (fields.size()>1) permissions.put(context,fields);
        });
        return Map.of("sub",subject,"perm",permissions);
    }
}
