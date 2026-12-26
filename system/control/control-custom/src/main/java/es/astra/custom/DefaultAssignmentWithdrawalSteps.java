package es.astra.custom;

import es.astra.access.application.usecases.assignmentwithdrawal.*;
import org.springframework.stereotype.Component;

@Component
record DefaultAssignmentWithdrawalSteps(Withdrawal withdrawal) implements AssignmentWithdrawalSteps {
    @Override
    public AssignmentWithdrawalResult preview(AssignmentWithdrawalCommand command) {
        return new AssignmentWithdrawalResult(withdrawal.preview("g.assignment=?", command.id()));
    }
}
