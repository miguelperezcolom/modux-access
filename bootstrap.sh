#!/bin/bash
# bootstrap.sh <email>: makes somebody who is already in the realm the first administrator. Once, from the
# machine that holds the database; nothing on the network can do it. Everything or nothing, and it is recorded.
# bootstrap.sh --recover <email>: gives an ACTIVE account the administrator's role back, when nobody has it.
set -eu
cd "$(dirname "$0")"
source ./local.sh
mode=first; [ "${1:-}" = --recover ] && { mode=recover; shift; }
email=${1:?the email of the administrator}
[[ $email =~ ^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+$ ]] || { echo "Not an email"; exit 1; }
db() { docker compose exec -T db psql -qtA -U user_app -d access -v ON_ERROR_STOP=1 "$@"; }
operator="operator:$mode/$(id -un)"
if [ $mode = recover ]; then
  db -v email="$email" -v operator="$operator" <<'SQL'
begin;
select set_config('app.actor',:'operator',true) \g /dev/null
select set_config('app.email',:'email',true) \g /dev/null
do $$
declare who bigint; duty bigint;
begin
  if exists(select from grants where context='access' and permission='access.administer' and scope='*') then
    raise exception 'Somebody already administers access';
  end if;
  select id into who from account_entity join identity on person=id where lower(col_email)=lower(current_setting('app.email')) and active;
  if who is null then raise exception 'No active account has that email'; end if;
  insert into access_role_entity(id,col_name) values(nextval('accessrole_sequence'),'Administrator '||to_char(now(),'YYYY-MM-DD HH24:MI:SS')) returning id into duty;
  insert into entitlement_entity(id,col_access_role_id,col_permission)
    select nextval('entitlement_sequence'),duty,p from unnest(array['access:access.administer','access:access.view']) p;
  insert into assignment_entity(id,col_access_role_id,col_account_id,col_scope) values(nextval('assignment_sequence'),duty,who,'*');
end $$;
commit;
SQL
  exit
fi
admin=$(curl -sf -d client_id=admin-cli -d grant_type=password -d username=admin --data-urlencode "password=$PROVISION_PASSWORD" \
  "http://localhost:$KC_PORT/realms/master/protocol/openid-connect/token" | python3 -c 'import json,sys; print(json.load(sys.stdin)["access_token"])')
subject=$(curl -sfG -H "Authorization: Bearer $admin" --data-urlencode "email=$email" -d exact=true \
  "http://localhost:$KC_PORT/admin/realms/access/users" | python3 -c 'import json,sys; u=json.load(sys.stdin); print(u[0]["id"] if len(u)==1 and u[0]["enabled"] else "")')
[[ $subject =~ ^[0-9a-f-]{36}$ ]] || { echo "Nobody enabled in the realm has that email"; exit 1; }
db -v sub="$subject" -v email="$email" -v operator="$operator" <<'SQL'
begin;
lock table account_entity,access_role_entity,assignment_entity,initial_admin in access exclusive mode;
do $$
begin
  if exists(select from initial_admin) or exists(select from account_entity)
      or exists(select from access_role_entity) or exists(select from assignment_entity) then
    raise exception 'Initialization is closed';
  end if;
end $$;
select set_config('app.actor',:'operator',true) \g /dev/null
insert into initial_admin values(true,:'sub');
insert into account_entity(id,col_email,col_status) values(nextval('account_sequence'),:'email','ACTIVE') returning id as person \gset
update identity set subject=:'sub',pending=false,outcome='Bootstrap identity' where person=:person;
insert into access_role_entity(id,col_name) values(nextval('accessrole_sequence'),'Administrator') returning id as role \gset
insert into entitlement_entity(id,col_access_role_id,col_permission)
  select nextval('entitlement_sequence'),:'role',p from unnest(array['access:access.administer','access:access.view']) p;
insert into assignment_entity(id,col_access_role_id,col_account_id,col_scope) values(nextval('assignment_sequence'),:'role',:'person','*');
commit;
SQL
echo "$email administers access"
