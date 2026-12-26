package es.astra.custom;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.fail;

/*
 * Scenario (from the model) of Explain:
 * Removing the direct grant keeps the Afternoon team path
 *
 * Yours: scaffolded once by Modux and never overwritten. Red until it is written, by you or by
 * `mvn modux:ai-complete`. Keep the next line, Modux finds this test by it even if you rename the class.
 * modux-scenario:uc-explain/sc-TwoPaths
 */
class ExplainTwoPathsTest {

    @Test
    @DisplayName("TwoPaths")
    void twoPaths() {
        var a = new DefaultExplainSteps.Path(1,"orders.cancel","Supervisor",null,"store:palma");
        var b = new DefaultExplainSteps.Path(2,"orders.cancel","Supervisor","Afternoon","store:palma");
        var result=DefaultExplainSteps.describe(java.util.List.of(a,b),"store:palma","1");
        org.junit.jupiter.api.Assertions.assertTrue(result.contains("through Afternoon"));
        org.junit.jupiter.api.Assertions.assertFalse(result.contains("directly"));
    }
}
