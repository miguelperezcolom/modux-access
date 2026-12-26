create table journal (
  seq bigint generated always as identity primary key,
  happened timestamptz not null default clock_timestamp(),
  actor text not null, action text not null, source text not null,
  previous jsonb, current_value jsonb
);
create function record_change() returns trigger language plpgsql as $$
begin
  if tg_op='UPDATE' and old is not distinct from new then return null; end if;
  insert into journal(actor,action,source,previous,current_value)
    values(nullif(current_setting('app.actor',true),''),tg_op,tg_table_name,to_jsonb(old),to_jsonb(new));
  return null;
end $$;
do $$
declare entity text;
begin
  foreach entity in array array['account_entity','team_entity','access_role_entity',
      'membership_entity','entitlement_entity','assignment_entity','identity'] loop
    execute format('create trigger audit_row after insert or update or delete on %I
      for each row execute function record_change()',entity);
  end loop;
end $$;
