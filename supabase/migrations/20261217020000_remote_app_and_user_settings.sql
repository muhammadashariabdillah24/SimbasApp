-- Remote settings tables in PostgreSQL to replace local DataStore preferences:
-- 1) public.office_settings: company-wide geofence configuration (readable by all authenticated users, writable by HR/MANAGER)
-- 2) public.user_settings: per-user notification reminder preference (owned by each user)

create table if not exists public.office_settings (
    id integer primary key default 1 check (id = 1),
    office_name text not null default 'Kantor Pusat Simbas',
    latitude double precision not null default -6.20880,
    longitude double precision not null default 106.84560,
    radius_meters real not null default 150 check (radius_meters > 0),
    geofence_enabled boolean not null default true,
    updated_by uuid references public.profiles(id),
    updated_at timestamptz not null default now()
);

create index if not exists idx_office_settings_updated_by
    on public.office_settings (updated_by);

insert into public.office_settings (id, office_name, latitude, longitude, radius_meters, geofence_enabled)
values (1, 'Kantor Pusat Simbas', -6.20880, 106.84560, 150, true)
on conflict (id) do nothing;

alter table public.office_settings enable row level security;

revoke all on public.office_settings from anon;
grant select, insert, update on public.office_settings to authenticated;

drop policy if exists "office_settings_select_authenticated" on public.office_settings;
create policy "office_settings_select_authenticated"
on public.office_settings
for select
to authenticated
using ((select auth.uid()) is not null);

drop policy if exists "office_settings_insert_manager_hr" on public.office_settings;
create policy "office_settings_insert_manager_hr"
on public.office_settings
for insert
to authenticated
with check ((select private.is_manager_or_hr()));

drop policy if exists "office_settings_update_manager_hr" on public.office_settings;
create policy "office_settings_update_manager_hr"
on public.office_settings
for update
to authenticated
using ((select private.is_manager_or_hr()))
with check ((select private.is_manager_or_hr()));

create table if not exists public.user_settings (
    user_id uuid primary key references public.profiles(id) on delete cascade,
    reminder_enabled boolean not null default true,
    updated_at timestamptz not null default now()
);

insert into public.user_settings (user_id)
select id from public.profiles
on conflict (user_id) do nothing;

alter table public.user_settings enable row level security;

revoke all on public.user_settings from anon;
grant select, insert, update on public.user_settings to authenticated;

drop policy if exists "user_settings_select_own" on public.user_settings;
create policy "user_settings_select_own"
on public.user_settings
for select
to authenticated
using ((select auth.uid()) = user_id);

drop policy if exists "user_settings_insert_own" on public.user_settings;
create policy "user_settings_insert_own"
on public.user_settings
for insert
to authenticated
with check ((select auth.uid()) = user_id);

drop policy if exists "user_settings_update_own" on public.user_settings;
create policy "user_settings_update_own"
on public.user_settings
for update
to authenticated
using ((select auth.uid()) = user_id)
with check ((select auth.uid()) = user_id);
