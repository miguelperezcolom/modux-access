package es.astra.custom;

import es.astra.access.application.usecases.membershipwithdrawal.*;
import org.springframework.stereotype.Component;

@Component
record DefaultMembershipWithdrawalSteps(Withdrawal withdrawal) implements MembershipWithdrawalSteps {
    @Override
    public MembershipWithdrawalResult preview(MembershipWithdrawalCommand command) {
        return new MembershipWithdrawalResult(withdrawal.preview("exists(select from membership_entity m where m.id=? and m.person=g.person and m.team=g.team)", command.id()));
    }
}
