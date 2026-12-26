select set_config('app.actor','migration:provisioning',true);
alter table identity add external_ref uuid not null default gen_random_uuid(),
  add pending boolean not null default true,
  add attempts integer not null default 0,
  add attempted timestamptz,
  add retry_at timestamptz default now(),
  add outcome text;
update identity set pending=false,outcome='Already linked' where subject is not null;
create function queue_disable() returns trigger language plpgsql as $$
begin
  new.pending=true;
  new.retry_at=now();
  new.attempts=0;
  new.outcome='Deactivation requested';
  return new;
end $$;
create trigger disable before update of active on identity for each row
  when (old.active and not new.active) execute function queue_disable();
