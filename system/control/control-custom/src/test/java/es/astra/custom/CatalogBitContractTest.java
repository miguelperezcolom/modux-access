package es.astra.custom;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.fail;

/*
 * Scenario (from the model) of Catalog:
 * Round trip 65 permissions without granting retired or unknown bits
 *
 * Yours: scaffolded once by Modux and never overwritten. Red until it is written, by you or by
 * `mvn modux:ai-complete`. Keep the next line, Modux finds this test by it even if you rename the class.
 * modux-scenario:uc-catalog/sc-bits
 */
class CatalogBitContractTest {

    @Test
    @DisplayName("BitContract")
    void bitContract() {
        var names = java.util.stream.IntStream.range(0, 65).mapToObj(i -> "p" + i).toList();
        var all = new io.mateu.modux.permissions.PermissionCatalog.Context(1, names);
        var encoded = io.mateu.modux.permissions.PermissionBits.encode(all, names);
        org.junit.jupiter.api.Assertions.assertEquals(65, java.util.BitSet.valueOf(java.util.Base64.getUrlDecoder().decode(encoded)).cardinality());
        var sales = new io.mateu.modux.permissions.PermissionCatalog.Context(2, java.util.Arrays.asList("orders.view", null, "orders.cancel"));
        org.junit.jupiter.api.Assertions.assertEquals("BQ", io.mateu.modux.permissions.PermissionBits.encode(sales,
            java.util.List.of("orders.view", "orders.cancel", "orders.legacy", "missing")));
    }
}
