package es.astra.custom;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.fail;

/*
 * Scenario (from the model) of IdentityStatus:
 * A pending deactivation is already effective locally
 *
 * Yours: scaffolded once by Modux and never overwritten. Red until it is written, by you or by
 * `mvn modux:ai-complete`. Keep the next line, Modux finds this test by it even if you rename the class.
 * modux-scenario:uc-identitystatus/sc-Pending
 */
class IdentityStatusPendingTest {

    @Test
    @DisplayName("Pending")
    void pending() {
        org.junit.jupiter.api.Assertions.assertEquals("Disabled locally, no permissions · pending in Keycloak",DefaultIdentityStatusSteps.status(false,true));
    }
}
