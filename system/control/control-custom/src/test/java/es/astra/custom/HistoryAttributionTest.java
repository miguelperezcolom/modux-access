package es.astra.custom;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.fail;

/*
 * Scenario (from the model) of History:
 * Only a verified local identity or named worker can write a change
 *
 * Yours: scaffolded once by Modux and never overwritten. Red until it is written, by you or by
 * `mvn modux:ai-complete`. Keep the next line, Modux finds this test by it even if you rename the class.
 * modux-scenario:uc-history/sc-Attribution
 */
class HistoryAttributionTest {

    @Test
    @DisplayName("Attribution")
    void attribution() {
        org.junit.jupiter.api.Assertions.assertEquals("",Audit.actor());
        var context = org.springframework.security.core.context.SecurityContextHolder.getContext();
        context.setAuthentication(org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated("subject-1",null,java.util.List.of()));
        try { org.junit.jupiter.api.Assertions.assertEquals("subject-1",Audit.actor()); }
        finally { org.springframework.security.core.context.SecurityContextHolder.clearContext(); }
    }
}
