-- The status of an account is part of the model: disabling it is what revokes its grants, in the same transaction.
select set_config('app.actor','migration:account status',true);
update account_entity set col_status=case when (select active from identity where person=id) then 'ACTIVE' else 'DISABLED' end;
alter table account_entity alter col_status set not null, add check(col_status in ('ACTIVE','DISABLED'));
create or replace function status_account() returns trigger language plpgsql as $$
begin
  if tg_op='INSERT' then
    insert into identity(person,active) values(new.id,new.col_status='ACTIVE');
    return new;
  elsif tg_op='DELETE' then
    raise exception 'Accounts are disabled, never deleted';
  elsif old.col_email<>new.col_email then
    raise exception 'Email cannot change';
  elsif old.col_status='DISABLED' and new.col_status<>'DISABLED' then
    raise exception 'A disabled account stays disabled: create another one';
  elsif new.col_status='DISABLED' then
    update identity set active=false where person=new.id and active;
  end if;
  return new;
end $$;
