package es.astra.custom;

import java.util.List;

/** A read-only explanation of grant paths for one account. Never use a preview to authorize a request. */
record PermissionPreview(Status status, List<Path> paths) {
    enum Status { OK, NOT_APPLICABLE }

    record Path(long assignment, String permission, String role, String team, String scope) {
        boolean applies(String target) {
            // An unscoped preview is an overview across stores.
            return target == null || target.isBlank() || scope.equals("*") || scope.equals(target);
        }

        boolean belongsTo(String id) {
            return Long.toString(assignment).equals(id);
        }
    }

    PermissionPreview {
        paths = List.copyOf(paths);
    }

    static PermissionPreview evaluate(List<Path> paths, String scope, String excluded) {
        var visible = paths.stream().filter(path -> path.applies(scope)).toList();
        if (excluded == null || excluded.isBlank()) return new PermissionPreview(Status.OK, visible);
        if (visible.stream().noneMatch(path -> path.belongsTo(excluded))) {
            return new PermissionPreview(Status.NOT_APPLICABLE, List.of());
        }
        // One assignment may grant multiple permissions. Keep other routes to the same permission.
        return new PermissionPreview(Status.OK, visible.stream().filter(path -> !path.belongsTo(excluded)).toList());
    }
}
