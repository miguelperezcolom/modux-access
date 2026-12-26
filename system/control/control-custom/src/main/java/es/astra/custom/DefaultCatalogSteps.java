package es.astra.custom;

import es.astra.access.application.usecases.catalog.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public record DefaultCatalogSteps(Catalog catalog) implements CatalogSteps {

    /** Intent (from the model): List the permissions available to roles */
    @Override public CatalogResult view(CatalogCommand command) {
        return new CatalogResult(available(catalog.stored()));
    }

    static String available(java.util.Map<String, io.mateu.modux.permissions.PermissionCatalog.Context> contexts) {
        return contexts.entrySet().stream().flatMap(e -> e.getValue().bits().stream().filter(java.util.Objects::nonNull).map(p -> e.getKey() + ":" + p))
            .collect(Collectors.joining(" · "));
    }
}
