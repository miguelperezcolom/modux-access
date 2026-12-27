package io.mateu.modux.permissions;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Which bit is which permission, context by context: the {@code permissions.json} Modux generates.
 * {@code {"sales": {"v": 2, "bits": ["orders.view", null, "orders.cancel"]}}}: the position in the
 * list is the bit, and {@code null} is a retired one, which is never used again.
 */
public final class PermissionCatalog {

    public record Context(int version, List<String> bits) {
        public Context {
            if (version < 1) throw new IllegalArgumentException("A catalog version starts at 1");
            bits = Collections.unmodifiableList(new ArrayList<>(bits));
            var seen = new HashSet<String>();
            for (var name : bits)
                if (name != null && (!name.matches("[a-z][a-z0-9_-]*(\\.[a-z0-9_-]+)*") || !seen.add(name)))
                    throw new IllegalArgumentException("Invalid or repeated permission " + name);
        }

        /** The bit of an active permission, or -1: a retired or unknown one has none. */
        public int bitOf(String permission) {
            return permission == null ? -1 : bits.indexOf(permission);
        }
    }

    private final Map<String, Context> contexts;

    public PermissionCatalog(Map<String, Context> contexts) {
        contexts.keySet().forEach(name -> {
            if (!name.matches("[a-z][a-z0-9_-]*")) throw new IllegalArgumentException("Invalid context " + name);
        });
        this.contexts = Collections.unmodifiableMap(new TreeMap<>(contexts));
    }

    public Map<String, Context> contexts() { return contexts; }

    public Optional<Context> context(String name) { return Optional.ofNullable(name == null ? null : contexts.get(name)); }

    public static PermissionCatalog parse(JsonNode json) {
        var contexts = new TreeMap<String, Context>();
        json.properties().forEach(entry -> {
            var bits = new ArrayList<String>();
            for (var bit : entry.getValue().required("bits")) bits.add(bit.isNull() ? null : bit.asString());
            contexts.put(entry.getKey(), new Context(entry.getValue().required("v").asInt(), bits));
        });
        return new PermissionCatalog(contexts);
    }

    public static PermissionCatalog read(InputStream json) {
        try (json) {
            return parse(JsonMapper.builder().build().readTree(json));
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** The catalog packaged with the application. */
    public static PermissionCatalog ofClasspath() {
        return read(Objects.requireNonNull(PermissionCatalog.class.getResourceAsStream("/permissions.json"),
            "permissions.json is not on the classpath"));
    }

    /**
     * This catalog plus another's contexts. A context both have must agree: the newer version wins
     * only when it keeps every bit of the older one (or retires it).
     */
    public PermissionCatalog with(PermissionCatalog other) {
        var all = new TreeMap<>(contexts);
        other.contexts.forEach((name, theirs) -> all.merge(name, theirs, (a, b) -> {
            var older = a.version() <= b.version() ? a : b;
            var newer = older == a ? b : a;
            var problems = changesOfOwner(older, newer);
            if (!problems.isEmpty()) throw new IllegalArgumentException("Catalog of " + name + ": " + problems);
            return newer;
        }));
        return new PermissionCatalog(all);
    }

    /** What makes {@code after} an illegal successor of {@code before}; empty when it is a legal one. */
    public static List<String> changesOfOwner(Context before, Context after) {
        var problems = new ArrayList<String>();
        for (int bit = 0; bit < before.bits().size(); bit++) {
            var old = before.bits().get(bit);
            if (bit >= after.bits().size()) {
                problems.add("bit " + bit + " (" + (old == null ? "retired" : old) + ") is gone: retire it, do not remove it");
            } else {
                var now = after.bits().get(bit);
                if (old == null && now != null) problems.add("bit " + bit + " was retired and " + now + " takes it");
                if (old != null && now != null && !old.equals(now)) problems.add("bit " + bit + " belongs to " + old + ", not to " + now);
            }
        }
        if (after.version() < before.version()) problems.add("version goes back from " + before.version() + " to " + after.version());
        if (after.version() == before.version() && !after.bits().equals(before.bits()))
            problems.add("the permissions changed and the version is still " + after.version());
        return problems;
    }
}
