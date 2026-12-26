package es.astra.custom;

import es.astra.access.application.usecases.catalog.CatalogCommand;
import es.astra.access.application.usecases.catalog.CatalogResult;
import es.astra.access.application.usecases.catalog.CatalogSteps;
import org.springframework.stereotype.Component;

/**
 * Developer-owned implementation of the custom steps of the Catalog use case.
 * Scaffolded once by Modux and never overwritten.
 */
@Component
public class DefaultCatalogSteps implements CatalogSteps {

    /** Intent (from the model): List the permissions available to roles */
    @Override
    public CatalogResult view(CatalogCommand command) {
        return new CatalogResult(String.join(" · ", Catalog.available()));
    }
}
