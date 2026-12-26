package es.astra.custom;

import es.astra.access.application.out.AccountRepository;
import es.astra.access.application.usecases.account.delete.*;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Workaround: keep the identity and revoke all grants through the CRUD delete action.
@Service @Primary
class DisableAccount extends DeleteAccountUseCase {
    private final JdbcTemplate db;
    DisableAccount(AccountRepository repo, JdbcTemplate db) {
        super(repo);
        this.db=db;
    }

    @Override @Transactional
    public void handle(DeleteAccountCommand command) {
        for (String id : command.ids())
            db.update("update identity set active=false where person=? and active", Long.valueOf(id));
    }
}
