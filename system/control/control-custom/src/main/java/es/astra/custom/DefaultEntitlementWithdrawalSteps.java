package es.astra.custom;

import es.astra.access.application.usecases.entitlementwithdrawal.*;
import org.springframework.stereotype.Component;

@Component
record DefaultEntitlementWithdrawalSteps(Withdrawal withdrawal) implements EntitlementWithdrawalSteps {
    @Override
    public EntitlementWithdrawalResult preview(EntitlementWithdrawalCommand command) {
        return new EntitlementWithdrawalResult(withdrawal.preview("exists(select from entitlement_entity e where e.id=? and e.role=g.role and e.col_permission=g.context||':'||g.permission)", command.id()));
    }
}
