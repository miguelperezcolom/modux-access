-- Permissions belong to a context, and each context publishes its own: two may use the same name.
select set_config('app.actor','migration:contexts',true);
alter table permission_catalog drop constraint permission_catalog_permission_key, add unique(context,permission);
create table catalog_version(context text primary key, version integer not null check(version>0),
  published timestamptz not null default now());
insert into catalog_version(context,version) values('access',1),('sales',2),('warehouse',1);
create trigger audit_row after insert or update or delete on permission_catalog
  for each row execute function record_change();

-- A role names a permission with its context: sales:orders.cancel
create or replace function known_permission() returns trigger language plpgsql as $$
begin
  if not exists(select from permission_catalog where context||':'||permission=new.col_permission and active) then
    raise exception 'Choose an active permission from the catalog';
  end if;
  return new;
end $$;
update entitlement_entity f set col_permission=c.context||':'||c.permission
  from permission_catalog c where c.permission=f.col_permission;

drop view grants;
create view grants as
select i.person,i.subject,a.id as assignment,a.role,a.team,a.col_scope as scope,c.context,c.permission
from identity i join assignment_entity a on a.person=i.person or exists
(select from membership_entity m where m.person=i.person and m.team=a.team)
join entitlement_entity f on f.role=a.role
join permission_catalog c on c.context||':'||c.permission=f.col_permission
where i.active and c.active;

-- Who could administer could also look: the two are separate from now on.
insert into permission_catalog values('access',1,'access.view',true);
insert into entitlement_entity(id,col_access_role_id,col_permission)
  select nextval('entitlement_sequence'),col_access_role_id,'access:access.view'
  from entitlement_entity where col_permission='access:access.administer';
update catalog_version set version=2 where context='access';

-- Several workers: whoever takes a task has it for a while.
create table provisioning_lease(person bigint primary key references account_entity, until timestamptz not null);

-- Once somebody administers, somebody always does.
create table if not exists initial_admin(singleton boolean primary key check(singleton), subject text not null);
create function keep_an_administrator() returns trigger language plpgsql as $$
begin
  if not exists(select from initial_admin) then return null; end if;
  perform pg_advisory_xact_lock(hashtext('administrators')); -- two leaving at once see each other
  if not exists(select from grants where context='access' and permission='access.administer' and scope='*') then
    raise exception 'Nobody would be left to administer access';
  end if;
  return null;
end $$;
create trigger somebody_administers after update or delete on assignment_entity for each statement execute function keep_an_administrator();
create trigger somebody_administers after update or delete on entitlement_entity for each statement execute function keep_an_administrator();
create trigger somebody_administers after delete on membership_entity for each statement execute function keep_an_administrator();
create trigger somebody_administers after update of active on identity for each statement execute function keep_an_administrator();
