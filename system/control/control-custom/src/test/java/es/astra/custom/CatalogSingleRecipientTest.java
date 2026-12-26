package es.astra.custom;

import es.astra.access.domain.aggregates.assignment.Assignment;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.fail;

/*
 * Scenario (from the model) of Catalog:
 * An assignment requires exactly one recipient
 *
 * Yours: scaffolded once by Modux and never overwritten. Red until it is written, by you or by
 * `mvn modux:ai-complete`. Keep the next line, Modux finds this test by it even if you rename the class.
 * modux-scenario:uc-catalog/sc-SingleRecipient
 */
class CatalogSingleRecipientTest {

    @Test
    @DisplayName("SingleRecipient")
    void recipientUnique() {
        Assignment.of("1","2",null,"*");
        Assignment.of("1",null,"3","store:palma");
        org.junit.jupiter.api.Assertions.assertThrows(es.astra.application.BusinessRuleException.class, () -> Assignment.of("1","2","3","*"));
        org.junit.jupiter.api.Assertions.assertThrows(es.astra.application.BusinessRuleException.class, () -> Assignment.of("1",null,null,"*"));
    }
}
