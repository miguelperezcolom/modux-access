package es.astra.custom;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.fail;

/*
 * Scenario (from the model) of Catalog:
 * A retired permission cannot be assigned
 *
 * Yours: scaffolded once by Modux and never overwritten. Red until it is written, by you or by
 * `mvn modux:ai-complete`. Keep the next line, Modux finds this test by it even if you rename the class.
 * modux-scenario:uc-catalog/sc-ActiveOnly
 */
class CatalogActiveOnlyTest {

    @Test
    @DisplayName("ActiveOnly")
    void onlyActive() {
        var sales = new io.mateu.modux.permissions.PermissionCatalog.Context(2, java.util.Arrays.asList("orders.view", null, "orders.cancel"));
        org.junit.jupiter.api.Assertions.assertEquals("sales:orders.view · sales:orders.cancel",
            DefaultCatalogSteps.available(java.util.Map.of("sales", sales)));
    }
}
