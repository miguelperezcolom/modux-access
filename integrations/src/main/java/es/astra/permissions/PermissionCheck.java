package es.astra.permissions;

import java.util.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import tools.jackson.databind.json.JsonMapper;

/** Use as a bean named permissions, behind a resource server validating issuer and audience. */
public final class PermissionCheck {
    private final Map<String,Map<String,Integer>> active=new HashMap<>();

    public PermissionCheck() {
        var catalog=JsonMapper.builder().build().readTree(
            Objects.requireNonNull(getClass().getResourceAsStream("/permissions.json")));
        catalog.properties().forEach(entry->{
            var bits=entry.getValue().required("bits");
            var names=new HashMap<String,Integer>();
            for(int i=0;i<bits.size();i++) if(bits.get(i).isString()) names.put(bits.get(i).asString(),i);
            active.put(entry.getKey(),Map.copyOf(names));
        });
    }

    public boolean has(Authentication authentication,String context,String permission,String scope) {
        if (!(authentication instanceof JwtAuthenticationToken jwt) || !jwt.isAuthenticated()
            || scope==null || !scope.matches("[*]|[a-z][a-z0-9_-]*:[a-z0-9_-]+")
            || context==null || permission==null) return false;
        Integer bit=active.getOrDefault(context,Map.of()).get(permission);
        if (bit==null || !(jwt.getToken().getClaims().get("perm") instanceof Map<?,?> areas)
            || !(areas.get(context) instanceof Map<?,?> grants)
            || !(grants.get("v") instanceof Number v) || v.intValue()<1) return false;
        return contains(grants.get("*"),bit) || contains(grants.get(scope),bit);
    }

    private boolean contains(Object value,int bit) {
        if (!(value instanceof String text) || text.length()>8192) return false;
        try {
            return BitSet.valueOf(Base64.getUrlDecoder().decode(text)).get(bit);
        } catch (IllegalArgumentException ex) { return false; }
    }
}
