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
        var entries=new java.util.ArrayList<Catalog.Entry>();
        var permissions=new java.util.TreeSet<String>();
        for(int i=0;i<65;i++) {
            entries.add(new Catalog.Entry("sales",i,"p"+i,true));
            permissions.add("p"+i);
        }
        var encoded=Bits.encode(entries,"sales",permissions);
        org.junit.jupiter.api.Assertions.assertEquals(permissions,Bits.decode(entries,"sales",encoded));
        org.junit.jupiter.api.Assertions.assertEquals(java.util.Set.of("orders.cancel","orders.view"),
            Bits.decode(Catalog.data,"sales",encoded));
        org.junit.jupiter.api.Assertions.assertEquals("BQ",Bits.encode(Catalog.data,"sales",
            java.util.Set.of("orders.view","orders.cancel","orders.legacy","missing")));
    }
}
