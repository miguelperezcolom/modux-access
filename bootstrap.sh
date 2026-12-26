#!/bin/bash
# Run from this directory once, after Flyway. No network bootstrap endpoint.
set -eu
subject=$(cat .local/initial.sub)
[[ $subject =~ ^[0-9a-f-]{36}$ ]] || exit 1
docker exec -i astra-access-db-1 psql -U user_app -d "${DATABASE:-access}" -v ON_ERROR_STOP=1 -v sub="$subject" <<'SQL'
begin;
lock table account_entity,access_role_entity,assignment_entity in access exclusive mode;
create table if not exists initial_admin(singleton boolean primary key check(singleton), subject text not null);
do $$
begin
  if exists(select from initial_admin) or exists(select from account_entity)
      or exists(select from access_role_entity) or exists(select from assignment_entity) then
    raise exception 'Initialization is closed';
  end if;
end $$;
insert into initial_admin values(true,:'sub');
select set_config('app.actor','operator:bootstrap/'||:'sub',true);
insert into account_entity values(nextval('account_sequence'),'admin@example.test') returning id as person \gset
update identity set subject=:'sub',pending=false,outcome='Bootstrap identity' where person=:person;
insert into access_role_entity values(nextval('accessrole_sequence'),'Administrator') returning id as role \gset
insert into entitlement_entity values(nextval('entitlement_sequence'),:'role','access.administer');
insert into assignment_entity values(nextval('assignment_sequence'),:'role',:'person',null,'*');
commit;
SQL
