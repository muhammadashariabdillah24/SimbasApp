-- Initial SimbasApp HRIS schema (profiles, attendances, leaves, payslips, functions, triggers, RLS, and storage)

create schema if not exists private;
revoke all on schema private from public;
grant usage on schema private to authenticated;

-- 1. Profiles
create table if not exists public.profiles (
    id uuid primary key references auth.users(id) on delete cascade,
    employee_code text unique,
    name text not null,
    email text not null unique,
    department text not null default 'Umum',
    role text not null default 'EMPLOYEE' check (role = any (array['EMPLOYEE'::text, 'MANAGER'::text, 'HR'::text])),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

alter table public.profiles enable row level security;

revoke all on public.profiles from anon;
grant select on public.profiles to authenticated;

create or replace function private.is_manager_or_hr()
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
    select (select auth.uid()) is not null and exists (
        select 1
        from public.profiles p
        where p.id = (select auth.uid())
          and upper(p.role) in ('MANAGER', 'HR')
    );
$$;

revoke all on function private.is_manager_or_hr() from public;
grant execute on function private.is_manager_or_hr() to authenticated;

drop policy if exists "profiles_select_own_or_manager" on public.profiles;
create policy "profiles_select_own_or_manager"
on public.profiles
for select
to authenticated
using (
    (select auth.uid()) = id
    or (select private.is_manager_or_hr())
);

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

    return new;
end;
$$;

revoke all on function private.handle_new_user() from public;

drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created
after insert on auth.users
for each row execute function private.handle_new_user();

-- 2. Attendances
create table if not exists public.attendances (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null default auth.uid() references public.profiles(id) on delete cascade,
    date date not null default ((now() at time zone 'Asia/Jakarta')::date),
    clock_in text,
    clock_out text,
    clock_in_at timestamptz,
    clock_out_at timestamptz,
    status text not null default 'ON_TIME' check (status = any (array['ON_TIME'::text, 'LATE'::text, 'ABSENT'::text])),
    latitude double precision,
    longitude double precision,
    clock_out_latitude double precision,
    clock_out_longitude double precision,
    location_name text,
    photo_url text,
    clock_out_photo_url text,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    constraint attendances_user_date_unique unique (user_id, date)
);

create index if not exists idx_attendances_user_date
    on public.attendances (user_id, date desc);

alter table public.attendances enable row level security;

revoke all on public.attendances from anon;
grant select, insert, update on public.attendances to authenticated;

drop policy if exists "attendances_select_own_or_manager" on public.attendances;
create policy "attendances_select_own_or_manager"
on public.attendances
for select
to authenticated
using (
    (select auth.uid()) = user_id
    or (select private.is_manager_or_hr())
);

drop policy if exists "attendances_insert_own" on public.attendances;
create policy "attendances_insert_own"
on public.attendances
for insert
to authenticated
with check ((select auth.uid()) = user_id);

drop policy if exists "attendances_update_own" on public.attendances;
create policy "attendances_update_own"
on public.attendances
for update
to authenticated
using ((select auth.uid()) = user_id)
with check ((select auth.uid()) = user_id);

create or replace function public.submit_attendance(
    p_type text,
    p_latitude double precision,
    p_longitude double precision,
    p_location_name text default null,
    p_photo_url text default null
)
returns public.attendances
language plpgsql
security invoker
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_now_wib timestamp := (now() at time zone 'Asia/Jakarta');
    v_today date := v_now_wib::date;
    v_time_str text := to_char(v_now_wib, 'HH24:MI');
    v_status text;
    v_existing public.attendances;
    v_result public.attendances;
begin
    if v_uid is null then
        raise exception 'Sesi pengguna tidak valid. Silakan login kembali.';
    end if;

    if p_type not in ('CLOCK_IN', 'CLOCK_OUT') then
        raise exception 'Tipe absensi tidak valid: %', p_type;
    end if;

    select * into v_existing
    from public.attendances a
    where a.user_id = v_uid
      and a.date = v_today;

    if p_type = 'CLOCK_IN' then
        if v_existing.id is not null and v_existing.clock_in is not null then
            raise exception 'Anda sudah melakukan absen masuk hari ini pada pukul %.', v_existing.clock_in;
        end if;

        if v_now_wib::time <= time '09:00:00' then
            v_status := 'ON_TIME';
        else
            v_status := 'LATE';
        end if;

        insert into public.attendances (
            user_id, date, clock_in, clock_in_at, status,
            latitude, longitude, location_name, photo_url
        )
        values (
            v_uid, v_today, v_time_str, now(), v_status,
            p_latitude, p_longitude, p_location_name, p_photo_url
        )
        returning * into v_result;

        return v_result;
    else
        if v_existing.id is null or v_existing.clock_in is null then
            raise exception 'Anda belum melakukan absen masuk hari ini.';
        end if;

        if v_existing.clock_out is not null then
            raise exception 'Anda sudah melakukan absen pulang hari ini pada pukul %.', v_existing.clock_out;
        end if;

        update public.attendances
        set clock_out = v_time_str,
            clock_out_at = now(),
            clock_out_latitude = p_latitude,
            clock_out_longitude = p_longitude,
            clock_out_photo_url = p_photo_url,
            updated_at = now()
        where id = v_existing.id
        returning * into v_result;

        return v_result;
    end if;
end;
$$;

revoke all on function public.submit_attendance(text, double precision, double precision, text, text) from public;
grant execute on function public.submit_attendance(text, double precision, double precision, text, text) to authenticated;

-- 3. Leaves
create table if not exists public.leaves (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null default auth.uid() references public.profiles(id) on delete cascade,
    employee_name text not null default '',
    department text not null default '',
    leave_type text not null check (leave_type = any (array['SAKIT'::text, 'CUTI_TAHUNAN'::text, 'IZIN_PRIBADI'::text])),
    start_date date not null,
    end_date date not null,
    reason text not null,
    attachment_url text,
    status text not null default 'PENDING' check (status = any (array['PENDING'::text, 'APPROVED'::text, 'REJECTED'::text])),
    rejection_note text,
    reviewed_by uuid references public.profiles(id),
    reviewed_at timestamptz,
    created_at timestamptz not null default now(),
    constraint chk_leaves_dates check (end_date >= start_date)
);

create index if not exists idx_leaves_reviewed_by
    on public.leaves (reviewed_by);

create index if not exists idx_leaves_status_created
    on public.leaves (status, created_at desc);

create index if not exists idx_leaves_user_created
    on public.leaves (user_id, created_at desc);

alter table public.leaves enable row level security;

revoke all on public.leaves from anon;
grant select, insert, update on public.leaves to authenticated;

drop policy if exists "leaves_insert_own_pending" on public.leaves;
create policy "leaves_insert_own_pending"
on public.leaves
for insert
to authenticated
with check (
    (select auth.uid()) = user_id
    and status = 'PENDING'::text
    and reviewed_by is null
    and reviewed_at is null
);

drop policy if exists "leaves_select_own_or_manager" on public.leaves;
create policy "leaves_select_own_or_manager"
on public.leaves
for select
to authenticated
using (
    (select auth.uid()) = user_id
    or (select private.is_manager_or_hr())
);

drop policy if exists "leaves_update_manager_decision" on public.leaves;
create policy "leaves_update_manager_decision"
on public.leaves
for update
to authenticated
using ((select private.is_manager_or_hr()))
with check (
    (select private.is_manager_or_hr())
    and status = any (array['APPROVED'::text, 'REJECTED'::text])
);

create or replace function public.populate_leave_employee_info()
returns trigger
language plpgsql
set search_path = ''
as $$
declare
    v_name text;
    v_dept text;
begin
    select p.name, p.department
    into v_name, v_dept
    from public.profiles p
    where p.id = new.user_id;

    if v_name is not null then
        new.employee_name := v_name;
        new.department := v_dept;
    end if;

    return new;
end;
$$;

drop trigger if exists trg_leaves_populate_employee on public.leaves;
create trigger trg_leaves_populate_employee
before insert on public.leaves
for each row execute function public.populate_leave_employee_info();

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
    v_result public.leaves;
begin
    if v_uid is null then
        raise exception 'Sesi pengguna tidak valid.';
    end if;

    if not (select private.is_manager_or_hr()) then
        raise exception 'Anda tidak memiliki hak akses untuk menyetujui atau menolak izin.';
    end if;

    if p_status not in ('APPROVED', 'REJECTED') then
        raise exception 'Status keputusan tidak valid: %', p_status;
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
        raise exception 'Pengajuan izin tidak ditemukan atau sudah diproses sebelumnya.';
    end if;

    return v_result;
end;
$$;

revoke all on function public.decide_leave(uuid, text, text) from public;
grant execute on function public.decide_leave(uuid, text, text) to authenticated;

-- 4. Payslips
create table if not exists public.payslips (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references public.profiles(id) on delete cascade,
    period_label text not null,
    payment_date date not null,
    employee_name text not null,
    employee_id text not null,
    department text not null,
    base_salary bigint not null default 0,
    allowances bigint not null default 0,
    overtime_pay bigint not null default 0,
    deductions bigint not null default 0,
    tax_pph21 bigint not null default 0,
    net_salary bigint not null default 0,
    pdf_url text not null default '',
    created_at timestamptz not null default now()
);

create index if not exists idx_payslips_user_payment
    on public.payslips (user_id, payment_date desc);

alter table public.payslips enable row level security;

revoke all on public.payslips from anon;
grant select on public.payslips to authenticated;

drop policy if exists "payslips_select_own" on public.payslips;
create policy "payslips_select_own"
on public.payslips
for select
to authenticated
using ((select auth.uid()) = user_id);

-- 5. Storage buckets & policies (attendance-photos & leave-attachments)
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values
    ('attendance-photos', 'attendance-photos', true, 5242880, array['image/jpeg', 'image/png', 'image/webp']),
    ('leave-attachments', 'leave-attachments', true, 5242880, array['image/jpeg', 'image/png', 'image/webp', 'application/pdf'])
on conflict (id) do nothing;

drop policy if exists "simbas_storage_select" on storage.objects;
create policy "simbas_storage_select"
on storage.objects
for select
to public
using (bucket_id = any (array['attendance-photos'::text, 'leave-attachments'::text]));

drop policy if exists "simbas_storage_insert_own" on storage.objects;
create policy "simbas_storage_insert_own"
on storage.objects
for insert
to authenticated
with check (
    bucket_id = any (array['attendance-photos'::text, 'leave-attachments'::text])
    and (storage.foldername(name))[1] = (select auth.uid()::text)
);

drop policy if exists "simbas_storage_update_own" on storage.objects;
create policy "simbas_storage_update_own"
on storage.objects
for update
to authenticated
using (
    bucket_id = any (array['attendance-photos'::text, 'leave-attachments'::text])
    and (storage.foldername(name))[1] = (select auth.uid()::text)
)
with check (
    bucket_id = any (array['attendance-photos'::text, 'leave-attachments'::text])
    and (storage.foldername(name))[1] = (select auth.uid()::text)
);

drop policy if exists "simbas_storage_delete_own" on storage.objects;
create policy "simbas_storage_delete_own"
on storage.objects
for delete
to authenticated
using (
    bucket_id = any (array['attendance-photos'::text, 'leave-attachments'::text])
    and (storage.foldername(name))[1] = (select auth.uid()::text)
);
