-- Workaround: make picker references enforceable also under concurrent changes.
alter table account_entity alter col_email set not null,
  add check(col_email ~ '^[^@[:space:]]+@[^@[:space:]]+[.][^@[:space:]]+$');
create unique index email_unique on account_entity(lower(col_email));
alter table team_entity alter col_name set not null, add check(btrim(col_name)<>'');
alter table access_role_entity alter col_name set not null, add check(btrim(col_name)<>'');
alter table membership_entity
  add person bigint generated always as (col_account_id::bigint) stored not null references account_entity,
  add team bigint generated always as (col_team_id::bigint) stored not null references team_entity,
  add unique(person,team);
alter table entitlement_entity
  add role bigint generated always as (col_access_role_id::bigint) stored not null references access_role_entity,
  alter col_permission set not null, add unique(role,col_permission);
alter table assignment_entity
  add person bigint generated always as (col_account_id::bigint) stored references account_entity,
  add team bigint generated always as (col_team_id::bigint) stored references team_entity,
  add role bigint generated always as (col_access_role_id::bigint) stored not null references access_role_entity,
  add check(num_nonnulls(col_account_id,col_team_id)=1),
  alter col_scope set not null,
  add check(col_scope='*' or col_scope ~ '^[a-z][a-z0-9_-]*:[a-z0-9_-]+$'),
  add unique nulls not distinct(person,team,role,col_scope);

create table identity(person bigint primary key references account_entity, subject text unique,
  active boolean not null default true);
create function status_account() returns trigger language plpgsql as $$
begin
  if tg_op='INSERT' then
    insert into identity(person) values(new.id);
    return new;
  elsif tg_op='DELETE' then
    update identity set active=false where person=old.id and active;
    return null;
  elsif old.col_email<>new.col_email then
    raise exception 'Email cannot change';
  end if;
  return new;
end $$;
create trigger on_creation after insert on account_entity for each row execute function status_account();
create trigger preserve_account before delete or update on account_entity for each row execute function status_account();

create view grants as
select i.person,i.subject,a.id as assignment,a.role,a.team,a.col_scope as scope,f.col_permission as permission
from identity i join assignment_entity a on a.person=i.person or exists
(select from membership_entity m where m.person=i.person and m.team=a.team)
join entitlement_entity f on f.role=a.role where i.active;

create table permission_catalog(context text, bit_index integer, permission text unique not null,
  active boolean not null, primary key(context,bit_index));
insert into permission_catalog values
 ('access',0,'access.administer',true),('sales',0,'orders.view',true),
 ('sales',1,'orders.legacy',false),('sales',2,'orders.cancel',true),('warehouse',0,'stock.view',true);
create function known_permission() returns trigger language plpgsql as $$
begin
  if not exists(select from permission_catalog where permission=new.col_permission and active) then
    raise exception 'Choose an active permission from the catalog';
  end if;
  return new;
end $$;
create trigger validate_permission before insert or update on entitlement_entity
  for each row execute function known_permission();
