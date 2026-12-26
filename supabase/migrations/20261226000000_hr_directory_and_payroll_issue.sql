-- HR Employee Directory & Payroll Issuance support:
-- 1) Add base_salary and default_allowances to public.profiles
-- 2) Allow HR to view and issue payslips via RLS + RPCs
-- 3) Add hr_update_employee_profile, get_hr_payroll_preview, and issue_payslip RPCs

alter table public.profiles
    add column if not exists base_salary bigint not null default 0,
    add column if not exists default_allowances bigint not null default 0;

do $$
begin
    if not exists (
        select 1 from pg_constraint
        where conname = 'profiles_base_salary_check'
          and conrelid = 'public.profiles'::regclass
    ) then
        alter table public.profiles
            add constraint profiles_base_salary_check
            check (base_salary >= 0);
    end if;

    if not exists (
        select 1 from pg_constraint
        where conname = 'profiles_default_allowances_check'
          and conrelid = 'public.profiles'::regclass
    ) then
        alter table public.profiles
            add constraint profiles_default_allowances_check
            check (default_allowances >= 0);
    end if;
end $$;

create index if not exists idx_payslips_payment_date
    on public.payslips (payment_date desc);

do $$
begin
    if to_regclass('public.overtimes') is not null then
        create index if not exists idx_overtimes_user_approved_date
            on public.overtimes (user_id, overtime_date)
            where status = 'APPROVED';
    end if;

    if to_regclass('public.reimbursements') is not null then
        create index if not exists idx_reimbursements_user_approved_date
            on public.reimbursements (user_id, expense_date)
            where status = 'APPROVED';
    end if;
end $$;

-- HR role helper
create or replace function private.is_hr()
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
          and upper(p.role) = 'HR'
    );
$$;

revoke all on function private.is_hr() from public, anon;
grant execute on function private.is_hr() to authenticated;

-- Update payslips grants & RLS so HR can view all issued payslips and insert/update payslips
grant select, insert, update on public.payslips to authenticated;

drop policy if exists "payslips_select_own" on public.payslips;
drop policy if exists "payslips_select_own_or_hr" on public.payslips;
create policy "payslips_select_own_or_hr"
on public.payslips
for select
to authenticated
using (
    (select auth.uid()) = user_id
    or (select private.is_hr())
);

drop policy if exists "payslips_insert_hr" on public.payslips;
create policy "payslips_insert_hr"
on public.payslips
for insert
to authenticated
with check ((select private.is_hr()));

drop policy if exists "payslips_update_hr" on public.payslips;
create policy "payslips_update_hr"
on public.payslips
for update
to authenticated
using ((select private.is_hr()))
with check ((select private.is_hr()));

-- Guarded profile update helper for HR (keeps column-restricted REST updates on profiles intact)
create or replace function private.hr_update_employee_profile_impl(
    p_target_user_id uuid,
    p_employee_code text,
    p_name text,
    p_department text,
    p_role text,
    p_base_salary bigint,
    p_default_allowances bigint
)
returns public.profiles
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_code text := nullif(trim(coalesce(p_employee_code, '')), '');
    v_name text := trim(coalesce(p_name, ''));
    v_dept text := trim(coalesce(p_department, ''));
    v_role text := upper(trim(coalesce(p_role, '')));
    v_updated public.profiles;
begin
    if v_uid is null then
        raise exception 'Sesi pengguna tidak valid.';
    end if;

    if not (select private.is_hr()) then
        raise exception 'Hanya HR yang dapat mengubah data karyawan.';
    end if;

    if p_target_user_id is null then
        raise exception 'ID karyawan tidak valid.';
    end if;

    if v_name = '' then
        raise exception 'Nama karyawan tidak boleh kosong.';
    end if;

    if v_dept = '' then
        raise exception 'Departemen karyawan tidak boleh kosong.';
    end if;

    if v_role not in ('EMPLOYEE', 'MANAGER', 'HR') then
        raise exception 'Hak akses (role) tidak valid: %', p_role;
    end if;

    if p_target_user_id = v_uid and v_role <> 'HR' then
        raise exception 'Anda tidak dapat menurunkan hak akses HR milik sendiri.';
    end if;

    if coalesce(p_base_salary, -1) < 0 or coalesce(p_default_allowances, -1) < 0 then
        raise exception 'Gaji pokok dan tunjangan tetap tidak boleh bernilai negatif.';
    end if;

    if v_code is not null and exists (
        select 1
        from public.profiles p
        where p.employee_code = v_code
          and p.id <> p_target_user_id
    ) then
        raise exception 'Kode/NIK karyawan "%" sudah digunakan karyawan lain.', v_code;
    end if;

    update public.profiles
    set employee_code = v_code,
        name = v_name,
        department = v_dept,
        role = v_role,
        base_salary = p_base_salary,
        default_allowances = p_default_allowances,
        updated_at = now()
    where id = p_target_user_id
    returning * into v_updated;

    if v_updated.id is null then
        raise exception 'Profil karyawan tidak ditemukan.';
    end if;

    return v_updated;
end;
$$;

revoke all on function private.hr_update_employee_profile_impl(uuid, text, text, text, text, bigint, bigint) from public, anon;
grant execute on function private.hr_update_employee_profile_impl(uuid, text, text, text, text, bigint, bigint) to authenticated;

create or replace function public.hr_update_employee_profile(
    p_target_user_id uuid,
    p_employee_code text,
    p_name text,
    p_department text,
    p_role text,
    p_base_salary bigint,
    p_default_allowances bigint
)
returns public.profiles
language plpgsql
security invoker
set search_path = ''
as $$
begin
    return private.hr_update_employee_profile_impl(
        p_target_user_id,
        p_employee_code,
        p_name,
        p_department,
        p_role,
        p_base_salary,
        p_default_allowances
    );
end;
$$;

revoke all on function public.hr_update_employee_profile(uuid, text, text, text, text, bigint, bigint) from public, anon;
grant execute on function public.hr_update_employee_profile(uuid, text, text, text, text, bigint, bigint) to authenticated;

-- Preview payroll components for a given employee & month (YYYY-MM)
create or replace function public.get_hr_payroll_preview(
    p_user_id uuid,
    p_year_month text
)
returns table (
    user_id uuid,
    employee_name text,
    employee_code text,
    department text,
    base_salary bigint,
    default_allowances bigint,
    approved_overtime_pay bigint,
    approved_overtime_count integer,
    approved_reimbursement_total bigint,
    approved_reimbursement_count integer
)
language plpgsql
stable
security invoker
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_month_start date;
    v_month_end date;
    v_profile public.profiles;
    v_ot_pay bigint := 0;
    v_ot_count integer := 0;
    v_reimb_total bigint := 0;
    v_reimb_count integer := 0;
begin
    if v_uid is null then
        raise exception 'Sesi pengguna tidak valid.';
    end if;

    if not (select private.is_hr()) then
        raise exception 'Hanya HR yang dapat melihat pratinjau penggajian karyawan.';
    end if;

    if p_year_month is null or p_year_month !~ '^[0-9]{4}-(0[1-9]|1[0-2])$' then
        raise exception 'Format bulan tidak valid (gunakan YYYY-MM).';
    end if;

    select * into v_profile
    from public.profiles p
    where p.id = p_user_id;

    if v_profile.id is null then
        raise exception 'Data karyawan tidak ditemukan.';
    end if;

    v_month_start := to_date(p_year_month || '-01', 'YYYY-MM-DD');
    v_month_end := (v_month_start + interval '1 month')::date;

    select
        coalesce(sum(o.estimated_pay), 0)::bigint,
        count(*)::integer
    into v_ot_pay, v_ot_count
    from public.overtimes o
    where o.user_id = p_user_id
      and o.status = 'APPROVED'
      and o.overtime_date >= v_month_start
      and o.overtime_date < v_month_end;

    select
        coalesce(sum(r.amount), 0)::bigint,
        count(*)::integer
    into v_reimb_total, v_reimb_count
    from public.reimbursements r
    where r.user_id = p_user_id
      and r.status = 'APPROVED'
      and r.expense_date >= v_month_start
      and r.expense_date < v_month_end;

    return query
    select
        v_profile.id,
        v_profile.name,
        coalesce(v_profile.employee_code, ''),
        v_profile.department,
        v_profile.base_salary,
        v_profile.default_allowances,
        v_ot_pay,
        v_ot_count,
        v_reimb_total,
        v_reimb_count;
end;
$$;

revoke all on function public.get_hr_payroll_preview(uuid, text) from public, anon;
grant execute on function public.get_hr_payroll_preview(uuid, text) to authenticated;

-- Issue or update payslip for an employee & period_label
create or replace function public.issue_payslip(
    p_user_id uuid,
    p_period_label text,
    p_payment_date date,
    p_base_salary bigint,
    p_allowances bigint,
    p_overtime_pay bigint,
    p_deductions bigint,
    p_tax_pph21 bigint
)
returns public.payslips
language plpgsql
security invoker
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_period text := trim(coalesce(p_period_label, ''));
    v_profile public.profiles;
    v_net bigint;
    v_existing_id uuid;
    v_result public.payslips;
begin
    if v_uid is null then
        raise exception 'Sesi pengguna tidak valid.';
    end if;

    if not (select private.is_hr()) then
        raise exception 'Hanya HR yang dapat menerbitkan slip gaji.';
    end if;

    if p_user_id is null then
        raise exception 'Karyawan penerima slip gaji tidak valid.';
    end if;

    if v_period = '' then
        raise exception 'Label periode slip gaji tidak boleh kosong.';
    end if;

    if p_payment_date is null then
        raise exception 'Tanggal pembayaran gaji tidak boleh kosong.';
    end if;

    if coalesce(p_base_salary, -1) < 0
       or coalesce(p_allowances, -1) < 0
       or coalesce(p_overtime_pay, -1) < 0
       or coalesce(p_deductions, -1) < 0
       or coalesce(p_tax_pph21, -1) < 0 then
        raise exception 'Nominal komponen gaji tidak boleh bernilai negatif.';
    end if;

    select * into v_profile
    from public.profiles p
    where p.id = p_user_id;

    if v_profile.id is null then
        raise exception 'Profil karyawan tidak ditemukan.';
    end if;

    v_net := greatest(
        (p_base_salary + p_allowances + p_overtime_pay) - (p_deductions + p_tax_pph21),
        0
    );

    select ps.id into v_existing_id
    from public.payslips ps
    where ps.user_id = p_user_id
      and ps.period_label = v_period
    order by ps.created_at desc
    limit 1;

    if v_existing_id is not null then
        update public.payslips
        set payment_date = p_payment_date,
            employee_name = v_profile.name,
            employee_id = coalesce(nullif(trim(v_profile.employee_code), ''), v_profile.id::text),
            department = v_profile.department,
            base_salary = p_base_salary,
            allowances = p_allowances,
            overtime_pay = p_overtime_pay,
            deductions = p_deductions,
            tax_pph21 = p_tax_pph21,
            net_salary = v_net
        where id = v_existing_id
        returning * into v_result;
    else
        insert into public.payslips (
            user_id, period_label, payment_date,
            employee_name, employee_id, department,
            base_salary, allowances, overtime_pay,
            deductions, tax_pph21, net_salary
        )
        values (
            p_user_id, v_period, p_payment_date,
            v_profile.name,
            coalesce(nullif(trim(v_profile.employee_code), ''), v_profile.id::text),
            v_profile.department,
            p_base_salary, p_allowances, p_overtime_pay,
            p_deductions, p_tax_pph21, v_net
        )
        returning * into v_result;
    end if;

    return v_result;
end;
$$;

revoke all on function public.issue_payslip(uuid, text, date, bigint, bigint, bigint, bigint, bigint) from public, anon;
grant execute on function public.issue_payslip(uuid, text, date, bigint, bigint, bigint, bigint, bigint) to authenticated;
