-- Annual leave quota / balance management (default 12 days per year per user)
-- Automatically tracks used_days in public.leave_balances and validates CUTI_TAHUNAN quota on submit & approval.

create table if not exists public.leave_balances (
    user_id uuid not null references public.profiles(id) on delete cascade,
    year integer not null check (year between 2020 and 2100),
    annual_quota integer not null default 12 check (annual_quota >= 0 and annual_quota <= 60),
    used_days integer not null default 0 check (used_days >= 0),
    updated_at timestamptz not null default now(),
    primary key (user_id, year)
);

alter table public.leave_balances enable row level security;

revoke all on public.leave_balances from anon;
revoke all on public.leave_balances from authenticated;
grant select on public.leave_balances to authenticated;

drop policy if exists "leave_balances_select_own_or_manager" on public.leave_balances;
create policy "leave_balances_select_own_or_manager"
on public.leave_balances
for select
to authenticated
using (
    (select auth.uid()) = user_id
    or (select private.is_manager_or_hr())
);

-- Helper to count how many days of [p_start, p_end] fall within calendar year p_year
create or replace function private.count_days_in_year(
    p_start date,
    p_end date,
    p_year integer
)
returns integer
language sql
immutable
set search_path = ''
as $$
    select case
        when p_end < make_date(p_year, 1, 1) or p_start > make_date(p_year, 12, 31) then 0
        else (least(p_end, make_date(p_year, 12, 31)) - greatest(p_start, make_date(p_year, 1, 1)) + 1)::integer
    end;
$$;

revoke all on function private.count_days_in_year(date, date, integer) from public, anon;
grant execute on function private.count_days_in_year(date, date, integer) to authenticated;

-- Recomputes and persists used_days from APPROVED CUTI_TAHUNAN leaves for (user_id, year)
create or replace function private.sync_leave_balance(
    p_user_id uuid,
    p_year integer
)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_used integer := 0;
begin
    select coalesce(sum(private.count_days_in_year(l.start_date, l.end_date, p_year)), 0)::integer
    into v_used
    from public.leaves l
    where l.user_id = p_user_id
      and l.leave_type = 'CUTI_TAHUNAN'
      and l.status = 'APPROVED'
      and l.start_date <= make_date(p_year, 12, 31)
      and l.end_date >= make_date(p_year, 1, 1);

    insert into public.leave_balances (user_id, year, annual_quota, used_days, updated_at)
    values (p_user_id, p_year, 12, v_used, now())
    on conflict (user_id, year) do update
        set used_days = excluded.used_days,
            updated_at = now();
end;
$$;

revoke all on function private.sync_leave_balance(uuid, integer) from public, anon;

-- Ensure new users automatically get a leave_balances row for the current Asia/Jakarta year
create or replace function private.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_role text;
    v_name text;
    v_dept text;
    v_emp_code text;
    v_year integer := extract(year from (now() at time zone 'Asia/Jakarta'))::integer;
begin
    v_role := upper(coalesce(new.raw_app_meta_data->>'role', 'EMPLOYEE'));
    if v_role not in ('EMPLOYEE', 'MANAGER', 'HR') then
        v_role := 'EMPLOYEE';
    end if;

    v_name := coalesce(
        nullif(trim(new.raw_app_meta_data->>'name'), ''),
        nullif(trim(new.raw_user_meta_data->>'name'), ''),
        split_part(coalesce(new.email, ''), '@', 1)
    );
    v_dept := coalesce(
        nullif(trim(new.raw_app_meta_data->>'department'), ''),
        nullif(trim(new.raw_user_meta_data->>'department'), ''),
        'Umum'
    );
    v_emp_code := nullif(trim(new.raw_app_meta_data->>'employee_code'), '');

    insert into public.profiles (id, employee_code, name, email, department, role)
    values (new.id, v_emp_code, v_name, coalesce(new.email, ''), v_dept, v_role)
    on conflict (id) do nothing;

    insert into public.leave_balances (user_id, year, annual_quota, used_days)
    values (new.id, v_year, 12, 0)
    on conflict (user_id, year) do nothing;

    insert into public.user_settings (user_id)
    values (new.id)
    on conflict (user_id) do nothing;

    return new;
end;
$$;

-- Validate annual leave quota when inserting a new CUTI_TAHUNAN request
create or replace function public.validate_leave_quota_before_insert()
returns trigger
language plpgsql
security invoker
set search_path = ''
as $$
declare
    v_year integer;
    v_quota integer;
    v_used integer;
    v_pending integer;
    v_requested integer;
    v_available integer;
begin
    if new.end_date < new.start_date then
        raise exception 'Tanggal selesai harus sama atau setelah tanggal mulai.';
    end if;

    if new.leave_type <> 'CUTI_TAHUNAN' then
        return new;
    end if;

    for v_year in
        select generate_series(
            extract(year from new.start_date)::integer,
            extract(year from new.end_date)::integer
        )
    loop
        v_requested := private.count_days_in_year(new.start_date, new.end_date, v_year);
        if v_requested <= 0 then
            continue;
        end if;

        select coalesce(lb.annual_quota, 12)
        into v_quota
        from public.leave_balances lb
        where lb.user_id = new.user_id
          and lb.year = v_year;
        v_quota := coalesce(v_quota, 12);

        select
            coalesce(sum(case when l.status = 'APPROVED' then private.count_days_in_year(l.start_date, l.end_date, v_year) else 0 end), 0)::integer,
            coalesce(sum(case when l.status = 'PENDING' then private.count_days_in_year(l.start_date, l.end_date, v_year) else 0 end), 0)::integer
        into v_used, v_pending
        from public.leaves l
        where l.user_id = new.user_id
          and l.leave_type = 'CUTI_TAHUNAN'
          and l.status in ('APPROVED', 'PENDING')
          and l.start_date <= make_date(v_year, 12, 31)
          and l.end_date >= make_date(v_year, 1, 1);

        v_available := greatest(v_quota - v_used - v_pending, 0);
        if v_requested > v_available then
            raise exception 'Sisa kuota cuti tahunan tidak mencukupi untuk tahun % (tersedia % hari, diajukan % hari).', v_year, v_available, v_requested;
        end if;
    end loop;

    return new;
end;
$$;

drop trigger if exists trg_leaves_validate_quota on public.leaves;
create trigger trg_leaves_validate_quota
before insert on public.leaves
for each row execute function public.validate_leave_quota_before_insert();

-- Trigger to keep public.leave_balances synced whenever leaves are inserted/updated/deleted
create or replace function public.trg_sync_leave_balance_fn()
returns trigger
language plpgsql
security invoker
set search_path = ''
as $$
declare
    v_year integer;
begin
    if tg_op in ('INSERT', 'UPDATE') and new.leave_type = 'CUTI_TAHUNAN' then
        for v_year in
            select generate_series(
                extract(year from new.start_date)::integer,
                extract(year from new.end_date)::integer
            )
        loop
            perform private.sync_leave_balance(new.user_id, v_year);
        end loop;
    end if;

    if tg_op in ('UPDATE', 'DELETE') and old.leave_type = 'CUTI_TAHUNAN' then
        for v_year in
            select generate_series(
                extract(year from old.start_date)::integer,
                extract(year from old.end_date)::integer
            )
        loop
            perform private.sync_leave_balance(old.user_id, v_year);
        end loop;
    end if;

    return null;
end;
$$;

drop trigger if exists trg_leaves_sync_balance on public.leaves;
create trigger trg_leaves_sync_balance
after insert or update or delete on public.leaves
for each row execute function public.trg_sync_leave_balance_fn();

-- Update decide_leave() to validate remaining annual quota before approving CUTI_TAHUNAN
create or replace function public.decide_leave(
    p_leave_id uuid,
    p_status text,
    p_note text default null
)
returns public.leaves
language plpgsql
security invoker
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_leave public.leaves;
    v_result public.leaves;
    v_year integer;
    v_quota integer;
    v_used integer;
    v_requested integer;
    v_remaining integer;
begin
    if v_uid is null then
        raise exception 'Sesi pengguna tidak valid.';
    end if;

    if p_status not in ('APPROVED', 'REJECTED') then
        raise exception 'Status keputusan tidak valid: %', p_status;
    end if;

    select * into v_leave
    from public.leaves
    where id = p_leave_id;

    if v_leave.id is null then
        raise exception 'Pengajuan izin tidak ditemukan.';
    end if;

    if v_leave.status <> 'PENDING' then
        raise exception 'Pengajuan izin sudah diproses sebelumnya.';
    end if;

    if not (select private.can_approve_leave(v_leave.user_id)) then
        raise exception 'Anda tidak memiliki hak akses untuk memproses pengajuan izin ini.';
    end if;

    if p_status = 'APPROVED' and v_leave.leave_type = 'CUTI_TAHUNAN' then
        for v_year in
            select generate_series(
                extract(year from v_leave.start_date)::integer,
                extract(year from v_leave.end_date)::integer
            )
        loop
            v_requested := private.count_days_in_year(v_leave.start_date, v_leave.end_date, v_year);
            if v_requested <= 0 then
                continue;
            end if;

            select coalesce(lb.annual_quota, 12)
            into v_quota
            from public.leave_balances lb
            where lb.user_id = v_leave.user_id
              and lb.year = v_year;
            v_quota := coalesce(v_quota, 12);

            select coalesce(sum(private.count_days_in_year(l.start_date, l.end_date, v_year)), 0)::integer
            into v_used
            from public.leaves l
            where l.user_id = v_leave.user_id
              and l.leave_type = 'CUTI_TAHUNAN'
              and l.status = 'APPROVED'
              and l.id <> v_leave.id
              and l.start_date <= make_date(v_year, 12, 31)
              and l.end_date >= make_date(v_year, 1, 1);

            v_remaining := greatest(v_quota - v_used, 0);
            if v_requested > v_remaining then
                raise exception 'Sisa kuota cuti tahunan pemohon untuk tahun % tidak mencukupi (tersisa % hari, diajukan % hari).', v_year, v_remaining, v_requested;
            end if;
        end loop;
    end if;

    update public.leaves
    set status = p_status,
        rejection_note = case when p_status = 'REJECTED' then nullif(trim(p_note), '') else null end,
        reviewed_by = v_uid,
        reviewed_at = now()
    where id = p_leave_id
      and status = 'PENDING'
    returning * into v_result;

    if v_result.id is null then
        raise exception 'Pengajuan izin sudah diproses sebelumnya.';
    end if;

    return v_result;
end;
$$;

revoke all on function public.decide_leave(uuid, text, text) from public, anon;
grant execute on function public.decide_leave(uuid, text, text) to authenticated;

-- RPC to fetch leave balance for self or (if HR/MANAGER) for an applicant
create or replace function public.get_leave_balance(
    p_user_id uuid default null,
    p_year integer default null
)
returns table (
    user_id uuid,
    year integer,
    annual_quota integer,
    used_days integer,
    pending_days integer,
    remaining_days integer,
    available_days integer
)
language plpgsql
stable
security invoker
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_target_user uuid := coalesce(p_user_id, v_uid);
    v_target_year integer := coalesce(p_year, extract(year from (now() at time zone 'Asia/Jakarta'))::integer);
    v_quota integer := 12;
    v_used integer := 0;
    v_pending integer := 0;
begin
    if v_uid is null then
        raise exception 'Sesi pengguna tidak valid.';
    end if;

    if v_target_user <> v_uid and not (select private.is_manager_or_hr()) then
        raise exception 'Anda tidak memiliki hak akses untuk melihat kuota cuti pengguna lain.';
    end if;

    select coalesce(lb.annual_quota, 12)
    into v_quota
    from public.leave_balances lb
    where lb.user_id = v_target_user
      and lb.year = v_target_year;
    v_quota := coalesce(v_quota, 12);

    select
        coalesce(sum(case when l.status = 'APPROVED' then private.count_days_in_year(l.start_date, l.end_date, v_target_year) else 0 end), 0)::integer,
        coalesce(sum(case when l.status = 'PENDING' then private.count_days_in_year(l.start_date, l.end_date, v_target_year) else 0 end), 0)::integer
    into v_used, v_pending
    from public.leaves l
    where l.user_id = v_target_user
      and l.leave_type = 'CUTI_TAHUNAN'
      and l.status in ('APPROVED', 'PENDING')
      and l.start_date <= make_date(v_target_year, 12, 31)
      and l.end_date >= make_date(v_target_year, 1, 1);

    return query
    select
        v_target_user,
        v_target_year,
        v_quota,
        v_used,
        v_pending,
        greatest(v_quota - v_used, 0),
        greatest(v_quota - v_used - v_pending, 0);
end;
$$;

revoke all on function public.get_leave_balance(uuid, integer) from public, anon;
grant execute on function public.get_leave_balance(uuid, integer) to authenticated;

-- Backfill leave_balances for current year and all years spanned by existing CUTI_TAHUNAN leaves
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
