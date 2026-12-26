package es.astra.custom;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.fail;

/*
 * Scenario (from the model) of Explain:
 * A Palma assignment does not apply to Ibiza
 *
 * Yours: scaffolded once by Modux and never overwritten. Red until it is written, by you or by
 * `mvn modux:ai-complete`. Keep the next line, Modux finds this test by it even if you rename the class.
 * modux-scenario:uc-explain/sc-PalmaOnly
 */
class ExplainPalmaOnlyTest {

    @Test
    @DisplayName("PalmaOnly")
    void palmaOnly() {
        var a=new DefaultExplainSteps.Path(1,"orders.cancel","Supervisor",null,"store:palma");
        org.junit.jupiter.api.Assertions.assertFalse(a.applies("store:ibiza"));
        org.junit.jupiter.api.Assertions.assertTrue(a.applies("store:palma"));
        org.junit.jupiter.api.Assertions.assertTrue(new DefaultExplainSteps.Path(2,"orders.cancel","Supervisor",null,"*").applies("store:ibiza"));
    }
}
