-- Company & National Holidays Calendar (public.holidays)
-- 1) Stores national holidays and collective leave (cuti bersama)
-- 2) Excludes holiday dates from annual leave quota usage (CUTI_TAHUNAN)
-- 3) Suppresses attendance reminder notifications on holidays and approved leave days

create table if not exists public.holidays (
    id uuid primary key default gen_random_uuid(),
    holiday_date date not null unique,
    name text not null,
    is_collective_leave boolean not null default false,
    created_by uuid references public.profiles(id),
    created_at timestamptz not null default now()
);

create index if not exists idx_holidays_created_by
    on public.holidays (created_by);

alter table public.holidays enable row level security;

revoke all on public.holidays from anon;
revoke all on public.holidays from authenticated;
grant select, insert, update, delete on public.holidays to authenticated;

drop policy if exists "holidays_select_authenticated" on public.holidays;
create policy "holidays_select_authenticated"
on public.holidays
for select
to authenticated
using ((select auth.uid()) is not null);

drop policy if exists "holidays_insert_manager_hr" on public.holidays;
create policy "holidays_insert_manager_hr"
on public.holidays
for insert
to authenticated
with check ((select private.is_manager_or_hr()));

drop policy if exists "holidays_update_manager_hr" on public.holidays;
create policy "holidays_update_manager_hr"
on public.holidays
for update
to authenticated
using ((select private.is_manager_or_hr()))
with check ((select private.is_manager_or_hr()));

drop policy if exists "holidays_delete_manager_hr" on public.holidays;
create policy "holidays_delete_manager_hr"
on public.holidays
for delete
to authenticated
using ((select private.is_manager_or_hr()));

-- Seed Indonesian national holidays & collective leave for late 2026 & 2027
insert into public.holidays (holiday_date, name, is_collective_leave)
values
    ('2026-12-25', 'Hari Raya Natal', false),
    ('2026-12-26', 'Cuti Bersama Hari Raya Natal', true),
    ('2027-01-01', 'Tahun Baru 2027 Masehi', false),
    ('2027-02-06', 'Tahun Baru Imlek 2578 Kongzili', false),
    ('2027-03-08', 'Hari Suci Nyepi Tahun Baru Saka 1949', false),
    ('2027-03-10', 'Hari Raya Idul Fitri 1448 Hijriah', false),
    ('2027-03-11', 'Hari Raya Idul Fitri 1448 Hijriah', false),
    ('2027-05-01', 'Hari Buruh Internasional', false),
    ('2027-08-17', 'Hari Kemerdekaan Republik Indonesia', false),
    ('2027-12-25', 'Hari Raya Natal', false)
on conflict (holiday_date) do nothing;

-- Counts days in [p_start, p_end] within p_year excluding dates registered in public.holidays
create or replace function private.count_days_in_year(
    p_start date,
    p_end date,
    p_year integer
)
returns integer
language sql
stable
security definer
set search_path = ''
as $$
    with bounds as (
        select
            greatest(p_start, make_date(p_year, 1, 1)) as s,
            least(p_end, make_date(p_year, 12, 31)) as e
    )
    select case
        when (select e < s from bounds) then 0
        else (
            select count(*)::integer
            from generate_series((select s from bounds), (select e from bounds), interval '1 day') as d(day_ts)
            where not exists (
                select 1
                from public.holidays h
                where h.holiday_date = d.day_ts::date
            )
        )
    end;
$$;

revoke all on function private.count_days_in_year(date, date, integer) from public, anon;
grant execute on function private.count_days_in_year(date, date, integer) to authenticated;

-- Re-sync leave balances whenever holidays change
create or replace function public.trg_holidays_sync_leave_balances_fn()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
    rec record;
    v_years integer[];
begin
    v_years := array[]::integer[];
    if tg_op in ('INSERT', 'UPDATE') then
        v_years := array_append(v_years, extract(year from new.holiday_date)::integer);
    end if;
    if tg_op in ('UPDATE', 'DELETE') then
        v_years := array_append(v_years, extract(year from old.holiday_date)::integer);
    end if;

    for rec in
        select distinct p.id as user_id, y.yr
        from public.profiles p
        cross join unnest(v_years) as y(yr)
    loop
        perform private.sync_leave_balance(rec.user_id, rec.yr);
    end loop;

    return null;
end;
$$;

revoke all on function public.trg_holidays_sync_leave_balances_fn() from public, anon;

drop trigger if exists trg_holidays_sync_leave_balances on public.holidays;
create trigger trg_holidays_sync_leave_balances
after insert or update or delete on public.holidays
for each row execute function public.trg_holidays_sync_leave_balances_fn();

-- Server-side check for AttendanceReminderWorker:
-- Returns false if user disabled reminders, today is a company/national holiday, or user is on approved leave today.
create or replace function public.should_show_attendance_reminder()
returns boolean
language plpgsql
stable
security invoker
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_today date := (now() at time zone 'Asia/Jakarta')::date;
    v_reminder_enabled boolean := true;
    v_is_holiday boolean := false;
    v_on_leave boolean := false;
begin
    if v_uid is null then
        return false;
    end if;

    select coalesce(us.reminder_enabled, true)
    into v_reminder_enabled
    from public.user_settings us
    where us.user_id = v_uid;

    if not coalesce(v_reminder_enabled, true) then
        return false;
    end if;

    select exists (
        select 1
        from public.holidays h
        where h.holiday_date = v_today
    ) into v_is_holiday;

    if v_is_holiday then
        return false;
    end if;

    select exists (
        select 1
        from public.leaves l
        where l.user_id = v_uid
          and l.status = 'APPROVED'
          and v_today between l.start_date and l.end_date
    ) into v_on_leave;

    if v_on_leave then
        return false;
    end if;

    return true;
end;
$$;

revoke all on function public.should_show_attendance_reminder() from public, anon;
grant execute on function public.should_show_attendance_reminder() to authenticated;

-- Re-sync existing leave_balances with seeded holidays
do $$
declare
    rec record;
    v_current_year integer := extract(year from (now() at time zone 'Asia/Jakarta'))::integer;
begin
    for rec in select id from public.profiles loop
        perform private.sync_leave_balance(rec.id, v_current_year);
    end loop;

    for rec in
        select distinct
            l.user_id,
            gs.y as yr
        from public.leaves l
        cross join lateral generate_series(
            extract(year from l.start_date)::integer,
            extract(year from l.end_date)::integer
        ) as gs(y)
        where l.leave_type = 'CUTI_TAHUNAN'
    loop
        perform private.sync_leave_balance(rec.user_id, rec.yr);
    end loop;
end $$;
