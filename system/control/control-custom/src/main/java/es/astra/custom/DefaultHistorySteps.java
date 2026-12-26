package es.astra.custom;

import es.astra.access.application.usecases.history.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public record DefaultHistorySteps(JdbcTemplate db) implements HistorySteps {
    public HistoryResult view(HistoryCommand command) {
        var entries=db.queryForList("""
            select to_char(happened at time zone 'UTC','YYYY-MM-DD HH24:MI:SS')||' UTC · '||
              actor||' · '||action||' '||source||' '||coalesce(previous::text,'')||
              ' → '||coalesce(current_value::text,'') from journal j
            where strpos(lower(j::text),lower(coalesce(?,'')))>0 order by seq desc limit 25
            """,String.class,command.search());
        return new HistoryResult(entries.isEmpty()?"No changes":String.join("  ◆  ",entries));
    }
}
