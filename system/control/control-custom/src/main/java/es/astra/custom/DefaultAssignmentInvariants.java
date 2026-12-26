package es.astra.custom;

import es.astra.access.domain.aggregates.assignment.AssignmentContext;
import es.astra.access.domain.aggregates.assignment.AssignmentInvariants;
import org.springframework.stereotype.Component;

/**
 * Developer-owned implementation of the {@link AssignmentInvariants} hook. Scaffolded once by
 * Modux and never overwritten — put the business rules here.
 */
@Component
public class DefaultAssignmentInvariants implements AssignmentInvariants {

    /**

     * The aggregate itself checks the invariants of the model; here go the ones it cannot say. Reject an invalid
     * state with BusinessRuleException.invalid("why") or .conflict("why") (they answer 400/409 with
     * that message); read the state via context.assignment(), and inject the
     * repositories or query services you need (a uniqueness rule reads the others).
     */
    @Override
    public void check(AssignmentContext context) {
    }
}
