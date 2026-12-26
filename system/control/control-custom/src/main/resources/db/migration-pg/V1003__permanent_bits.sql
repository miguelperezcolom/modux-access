create function permanent_owner() returns trigger language plpgsql as $$
begin
  if tg_op='DELETE' or old.context<>new.context or old.bit_index<>new.bit_index
    or old.permission<>new.permission or (not old.active and new.active) then
    raise exception 'Bit ownership is permanent';
  end if;
  return new;
end $$;
create trigger immutable_bits before update or delete on permission_catalog
  for each row execute function permanent_owner();
create or replace view grants as
select i.person,i.subject,a.id as assignment,a.role,a.team,a.col_scope as scope,f.col_permission as permission
from identity i join assignment_entity a on a.person=i.person or exists
(select from membership_entity m where m.person=i.person and m.team=a.team)
join entitlement_entity f on f.role=a.role join permission_catalog c on c.permission=f.col_permission
where i.active and c.active;
