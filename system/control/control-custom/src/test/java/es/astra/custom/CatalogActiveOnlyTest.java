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
    void soloAvailable() {
        org.junit.jupiter.api.Assertions.assertFalse(Catalog.available().contains("orders.legacy"));
        org.junit.jupiter.api.Assertions.assertTrue(Catalog.available().contains("orders.cancel"));
    }
}
