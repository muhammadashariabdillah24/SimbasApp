-- Overtime & Reimbursement requests workflow + payroll integration (overtime_pay & allowances on public.payslips)

-- 1. Configurable overtime hourly rate in public.office_settings
alter table public.office_settings
    add column if not exists overtime_hourly_rate bigint not null default 50000;

do $$
begin
    if not exists (
        select 1 from pg_constraint
        where conname = 'office_settings_overtime_hourly_rate_check'
          and conrelid = 'public.office_settings'::regclass
    ) then
        alter table public.office_settings
            add constraint office_settings_overtime_hourly_rate_check
            check (overtime_hourly_rate >= 0);
    end if;
end $$;

-- 2. Storage bucket for overtime & reimbursement attachments
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values (
    'claim-attachments',
    'claim-attachments',
    true,
    5242880,
    array['image/jpeg', 'image/png', 'image/webp', 'application/pdf']
)
on conflict (id) do nothing;

drop policy if exists "simbas_claim_storage_select" on storage.objects;
create policy "simbas_claim_storage_select"
on storage.objects
for select
to public
using (bucket_id = 'claim-attachments'::text);

drop policy if exists "simbas_claim_storage_insert_own" on storage.objects;
create policy "simbas_claim_storage_insert_own"
on storage.objects
for insert
to authenticated
with check (
    bucket_id = 'claim-attachments'::text
    and (storage.foldername(name))[1] = (select auth.uid()::text)
);

drop policy if exists "simbas_claim_storage_update_own" on storage.objects;
create policy "simbas_claim_storage_update_own"
on storage.objects
for update
to authenticated
using (
    bucket_id = 'claim-attachments'::text
    and (storage.foldername(name))[1] = (select auth.uid()::text)
)
with check (
    bucket_id = 'claim-attachments'::text
    and (storage.foldername(name))[1] = (select auth.uid()::text)
);

drop policy if exists "simbas_claim_storage_delete_own" on storage.objects;
create policy "simbas_claim_storage_delete_own"
on storage.objects
for delete
to authenticated
using (
    bucket_id = 'claim-attachments'::text
    and (storage.foldername(name))[1] = (select auth.uid()::text)
);

-- 3. Overtimes table
create table if not exists public.overtimes (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null default auth.uid() references public.profiles(id) on delete cascade,
    employee_name text not null default '',
    department text not null default '',
    overtime_date date not null,
    start_time text not null check (start_time ~ '^([01][0-9]|2[0-3]):[0-5][0-9]$'),
    end_time text not null check (end_time ~ '^([01][0-9]|2[0-3]):[0-5][0-9]$'),
    duration_minutes integer not null default 60 check (duration_minutes > 0 and duration_minutes <= 720),
    hourly_rate bigint not null default 50000 check (hourly_rate >= 0),
    estimated_pay bigint not null default 0 check (estimated_pay >= 0),
    reason text not null,
    attachment_url text,
    status text not null default 'PENDING' check (status = any (array['PENDING'::text, 'APPROVED'::text, 'REJECTED'::text, 'CANCELLED'::text])),
    rejection_note text,
    reviewed_by uuid references public.profiles(id),
    reviewed_at timestamptz,
    created_at timestamptz not null default now()
);

create index if not exists idx_overtimes_user_created
    on public.overtimes (user_id, created_at desc);

create index if not exists idx_overtimes_status_created
    on public.overtimes (status, created_at desc);

create index if not exists idx_overtimes_reviewed_by
    on public.overtimes (reviewed_by);

alter table public.overtimes enable row level security;

revoke all on public.overtimes from anon;
revoke all on public.overtimes from authenticated;
grant select, insert, update on public.overtimes to authenticated;

drop policy if exists "overtimes_select_own_or_approver" on public.overtimes;
create policy "overtimes_select_own_or_approver"
on public.overtimes
for select
to authenticated
using (
    (select auth.uid()) = user_id
    or (select private.can_approve_leave(user_id))
);

drop policy if exists "overtimes_insert_own_pending" on public.overtimes;
create policy "overtimes_insert_own_pending"
on public.overtimes
for insert
to authenticated
with check (
    (select auth.uid()) = user_id
    and status = 'PENDING'::text
    and reviewed_by is null
    and reviewed_at is null
);

drop policy if exists "overtimes_update_decision_or_own_cancel" on public.overtimes;
create policy "overtimes_update_decision_or_own_cancel"
on public.overtimes
for update
to authenticated
using (
    ((select auth.uid()) = user_id and status = 'PENDING'::text)
    or ((select private.can_approve_leave(user_id)) and status = 'PENDING'::text)
)
with check (
    ((select auth.uid()) = user_id and status = 'CANCELLED'::text)
    or ((select private.can_approve_leave(user_id)) and status = any (array['APPROVED'::text, 'REJECTED'::text]))
);

create or replace function public.prepare_overtime_request()
returns trigger
language plpgsql
security invoker
set search_path = ''
as $$
declare
    v_today date := (now() at time zone 'Asia/Jakarta')::date;
    v_mins integer;
    v_rate bigint := 50000;
    v_name text;
    v_dept text;
begin
    if new.overtime_date > v_today + 7 then
        raise exception 'Tanggal lembur tidak boleh lebih dari 7 hari ke depan.';
    end if;

    if length(trim(coalesce(new.reason, ''))) = 0 then
        raise exception 'Alasan / pekerjaan lembur tidak boleh kosong.';
    end if;

    v_mins := (extract(epoch from (new.end_time::time - new.start_time::time)) / 60)::integer;
    if v_mins <= 0 then
        raise exception 'Jam selesai lembur harus lebih besar dari jam mulai.';
    end if;
    if v_mins > 720 then
        raise exception 'Durasi lembur maksimal 12 jam (720 menit) per hari.';
    end if;

    select coalesce(os.overtime_hourly_rate, 50000)
    into v_rate
    from public.office_settings os
    where os.id = 1;
    v_rate := coalesce(v_rate, 50000);

    new.duration_minutes := v_mins;
    new.hourly_rate := v_rate;
    new.estimated_pay := round((v_mins::numeric / 60.0) * v_rate)::bigint;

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

drop trigger if exists trg_overtimes_before_insert on public.overtimes;
create trigger trg_overtimes_before_insert
before insert on public.overtimes
for each row execute function public.prepare_overtime_request();

create or replace function public.guard_overtime_update()
returns trigger
language plpgsql
security invoker
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
begin
    if v_uid is null then
        return new;
    end if;

    if old.status <> 'PENDING' then
        raise exception 'Pengajuan lembur sudah diproses atau dibatalkan sebelumnya.';
    end if;

    if new.user_id <> old.user_id
       or new.overtime_date <> old.overtime_date
       or new.start_time <> old.start_time
       or new.end_time <> old.end_time
       or new.duration_minutes <> old.duration_minutes
       or new.hourly_rate <> old.hourly_rate
       or new.estimated_pay <> old.estimated_pay
       or new.reason <> old.reason
       or new.attachment_url is distinct from old.attachment_url then
        raise exception 'Rincian pengajuan lembur tidak dapat diubah.';
    end if;

    if new.user_id = v_uid and new.status = 'CANCELLED' then
        if new.reviewed_by is not null or new.reviewed_at is not null then
            raise exception 'Pembatalan tidak boleh mengisi kolom approval.';
        end if;
    end if;

    return new;
end;
$$;

drop trigger if exists trg_overtimes_guard_update on public.overtimes;
create trigger trg_overtimes_guard_update
before update on public.overtimes
for each row execute function public.guard_overtime_update();

-- 4. Reimbursements table
create table if not exists public.reimbursements (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null default auth.uid() references public.profiles(id) on delete cascade,
    employee_name text not null default '',
    department text not null default '',
    expense_date date not null,
    category text not null check (category = any (array['TRANSPORT'::text, 'KONSUMSI'::text, 'KESEHATAN'::text, 'PERALATAN_KERJA'::text, 'LAINNYA'::text])),
    title text not null,
    amount bigint not null check (amount > 0),
    description text not null,
    receipt_url text,
    status text not null default 'PENDING' check (status = any (array['PENDING'::text, 'APPROVED'::text, 'REJECTED'::text, 'CANCELLED'::text])),
    rejection_note text,
    reviewed_by uuid references public.profiles(id),
    reviewed_at timestamptz,
    created_at timestamptz not null default now()
);

create index if not exists idx_reimbursements_user_created
    on public.reimbursements (user_id, created_at desc);

create index if not exists idx_reimbursements_status_created
    on public.reimbursements (status, created_at desc);

create index if not exists idx_reimbursements_reviewed_by
    on public.reimbursements (reviewed_by);

alter table public.reimbursements enable row level security;

revoke all on public.reimbursements from anon;
revoke all on public.reimbursements from authenticated;
grant select, insert, update on public.reimbursements to authenticated;

drop policy if exists "reimbursements_select_own_or_approver" on public.reimbursements;
create policy "reimbursements_select_own_or_approver"
on public.reimbursements
for select
to authenticated
using (
    (select auth.uid()) = user_id
    or (select private.can_approve_leave(user_id))
);

drop policy if exists "reimbursements_insert_own_pending" on public.reimbursements;
create policy "reimbursements_insert_own_pending"
on public.reimbursements
for insert
to authenticated
with check (
    (select auth.uid()) = user_id
    and status = 'PENDING'::text
    and reviewed_by is null
    and reviewed_at is null
);

drop policy if exists "reimbursements_update_decision_or_own_cancel" on public.reimbursements;
create policy "reimbursements_update_decision_or_own_cancel"
on public.reimbursements
for update
to authenticated
using (
    ((select auth.uid()) = user_id and status = 'PENDING'::text)
    or ((select private.can_approve_leave(user_id)) and status = 'PENDING'::text)
)
with check (
    ((select auth.uid()) = user_id and status = 'CANCELLED'::text)
    or ((select private.can_approve_leave(user_id)) and status = any (array['APPROVED'::text, 'REJECTED'::text]))
);

create or replace function public.prepare_reimbursement_request()
returns trigger
language plpgsql
security invoker
set search_path = ''
as $$
declare
    v_today date := (now() at time zone 'Asia/Jakarta')::date;
    v_name text;
    v_dept text;
begin
    if new.expense_date > v_today then
        raise exception 'Tanggal transaksi reimbursement tidak boleh melebihi hari ini.';
    end if;

    if length(trim(coalesce(new.title, ''))) = 0 then
        raise exception 'Judul klaim reimbursement tidak boleh kosong.';
    end if;

    if length(trim(coalesce(new.description, ''))) = 0 then
        raise exception 'Keterangan reimbursement tidak boleh kosong.';
    end if;

    if new.amount <= 0 then
        raise exception 'Nominal klaim harus lebih dari Rp 0.';
    end if;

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

drop trigger if exists trg_reimbursements_before_insert on public.reimbursements;
create trigger trg_reimbursements_before_insert
before insert on public.reimbursements
for each row execute function public.prepare_reimbursement_request();

create or replace function public.guard_reimbursement_update()
returns trigger
language plpgsql
security invoker
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
begin
    if v_uid is null then
        return new;
    end if;

    if old.status <> 'PENDING' then
        raise exception 'Pengajuan reimbursement sudah diproses atau dibatalkan sebelumnya.';
    end if;

    if new.user_id <> old.user_id
       or new.expense_date <> old.expense_date
       or new.category <> old.category
       or new.title <> old.title
       or new.amount <> old.amount
       or new.description <> old.description
       or new.receipt_url is distinct from old.receipt_url then
        raise exception 'Rincian pengajuan reimbursement tidak dapat diubah.';
    end if;

    if new.user_id = v_uid and new.status = 'CANCELLED' then
        if new.reviewed_by is not null or new.reviewed_at is not null then
            raise exception 'Pembatalan tidak boleh mengisi kolom approval.';
        end if;
    end if;

    return new;
end;
$$;

drop trigger if exists trg_reimbursements_guard_update on public.reimbursements;
create trigger trg_reimbursements_guard_update
before update on public.reimbursements
for each row execute function public.guard_reimbursement_update();

-- 5. Guarded helpers to connect APPROVED overtime & reimbursement to matching monthly payslip
create or replace function private.apply_overtime_to_payslip(
    p_user_id uuid,
    p_overtime_date date,
    p_amount bigint
)
returns void
language plpgsql
security definer
set search_path = ''
as $$
begin
    if not (select private.can_approve_leave(p_user_id)) then
        raise exception 'Tidak memiliki hak akses memperbarui slip gaji.';
    end if;

    update public.payslips
    set overtime_pay = overtime_pay + p_amount,
        net_salary = base_salary + allowances + (overtime_pay + p_amount) - deductions - tax_pph21
    where user_id = p_user_id
      and to_char(payment_date, 'YYYY-MM') = to_char(p_overtime_date, 'YYYY-MM');
end;
$$;

revoke all on function private.apply_overtime_to_payslip(uuid, date, bigint) from public, anon;
grant execute on function private.apply_overtime_to_payslip(uuid, date, bigint) to authenticated;

create or replace function private.apply_reimbursement_to_payslip(
    p_user_id uuid,
    p_expense_date date,
    p_amount bigint
)
returns void
language plpgsql
security definer
set search_path = ''
as $$
begin
    if not (select private.can_approve_leave(p_user_id)) then
        raise exception 'Tidak memiliki hak akses memperbarui slip gaji.';
    end if;

    update public.payslips
    set allowances = allowances + p_amount,
        net_salary = base_salary + (allowances + p_amount) + overtime_pay - deductions - tax_pph21
    where user_id = p_user_id
      and to_char(payment_date, 'YYYY-MM') = to_char(p_expense_date, 'YYYY-MM');
end;
$$;

revoke all on function private.apply_reimbursement_to_payslip(uuid, date, bigint) from public, anon;
grant execute on function private.apply_reimbursement_to_payslip(uuid, date, bigint) to authenticated;

-- 6. Decision & Cancel RPCs
create or replace function public.decide_overtime(
    p_overtime_id uuid,
    p_status text,
    p_note text default null
)
returns public.overtimes
language plpgsql
security invoker
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_item public.overtimes;
    v_result public.overtimes;
begin
    if v_uid is null then
        raise exception 'Sesi pengguna tidak valid.';
    end if;

    if p_status not in ('APPROVED', 'REJECTED') then
        raise exception 'Status keputusan tidak valid: %', p_status;
    end if;

    select * into v_item
    from public.overtimes
    where id = p_overtime_id;

    if v_item.id is null then
        raise exception 'Pengajuan lembur tidak ditemukan.';
    end if;

    if v_item.status <> 'PENDING' then
        raise exception 'Pengajuan lembur sudah diproses sebelumnya.';
    end if;

    if not (select private.can_approve_leave(v_item.user_id)) then
        raise exception 'Anda tidak memiliki hak akses untuk memproses pengajuan lembur ini.';
    end if;

    update public.overtimes
    set status = p_status,
        rejection_note = case when p_status = 'REJECTED' then nullif(trim(p_note), '') else null end,
        reviewed_by = v_uid,
        reviewed_at = now()
    where id = p_overtime_id
      and status = 'PENDING'
    returning * into v_result;

    if v_result.id is null then
        raise exception 'Pengajuan lembur sudah diproses sebelumnya.';
    end if;

    if p_status = 'APPROVED' then
        perform private.apply_overtime_to_payslip(v_result.user_id, v_result.overtime_date, v_result.estimated_pay);
    end if;

    return v_result;
end;
$$;

revoke all on function public.decide_overtime(uuid, text, text) from public, anon;
grant execute on function public.decide_overtime(uuid, text, text) to authenticated;

create or replace function public.cancel_overtime(p_overtime_id uuid)
returns public.overtimes
language plpgsql
security invoker
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_item public.overtimes;
    v_result public.overtimes;
begin
    if v_uid is null then
        raise exception 'Sesi pengguna tidak valid.';
    end if;

    select * into v_item
    from public.overtimes
    where id = p_overtime_id;

    if v_item.id is null then
        raise exception 'Pengajuan lembur tidak ditemukan.';
    end if;

    if v_item.user_id <> v_uid then
        raise exception 'Anda hanya dapat membatalkan pengajuan lembur milik sendiri.';
    end if;

    if v_item.status <> 'PENDING' then
        raise exception 'Hanya pengajuan berstatus menunggu yang dapat dibatalkan.';
    end if;

    update public.overtimes
    set status = 'CANCELLED'
    where id = p_overtime_id
      and user_id = v_uid
      and status = 'PENDING'
    returning * into v_result;

    if v_result.id is null then
        raise exception 'Pengajuan lembur gagal dibatalkan.';
    end if;

    return v_result;
end;
$$;

revoke all on function public.cancel_overtime(uuid) from public, anon;
grant execute on function public.cancel_overtime(uuid) to authenticated;

create or replace function public.decide_reimbursement(
    p_reimbursement_id uuid,
    p_status text,
    p_note text default null
)
returns public.reimbursements
language plpgsql
security invoker
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_item public.reimbursements;
    v_result public.reimbursements;
begin
    if v_uid is null then
        raise exception 'Sesi pengguna tidak valid.';
    end if;

    if p_status not in ('APPROVED', 'REJECTED') then
        raise exception 'Status keputusan tidak valid: %', p_status;
    end if;

    select * into v_item
    from public.reimbursements
    where id = p_reimbursement_id;

    if v_item.id is null then
        raise exception 'Pengajuan reimbursement tidak ditemukan.';
    end if;

    if v_item.status <> 'PENDING' then
        raise exception 'Pengajuan reimbursement sudah diproses sebelumnya.';
    end if;

    if not (select private.can_approve_leave(v_item.user_id)) then
        raise exception 'Anda tidak memiliki hak akses untuk memproses reimbursement ini.';
    end if;

    update public.reimbursements
    set status = p_status,
        rejection_note = case when p_status = 'REJECTED' then nullif(trim(p_note), '') else null end,
        reviewed_by = v_uid,
        reviewed_at = now()
    where id = p_reimbursement_id
      and status = 'PENDING'
    returning * into v_result;

    if v_result.id is null then
        raise exception 'Pengajuan reimbursement sudah diproses sebelumnya.';
    end if;

    if p_status = 'APPROVED' then
        perform private.apply_reimbursement_to_payslip(v_result.user_id, v_result.expense_date, v_result.amount);
    end if;

    return v_result;
end;
$$;

revoke all on function public.decide_reimbursement(uuid, text, text) from public, anon;
grant execute on function public.decide_reimbursement(uuid, text, text) to authenticated;

create or replace function public.cancel_reimbursement(p_reimbursement_id uuid)
returns public.reimbursements
language plpgsql
security invoker
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_item public.reimbursements;
    v_result public.reimbursements;
begin
    if v_uid is null then
        raise exception 'Sesi pengguna tidak valid.';
    end if;

    select * into v_item
    from public.reimbursements
    where id = p_reimbursement_id;

    if v_item.id is null then
        raise exception 'Pengajuan reimbursement tidak ditemukan.';
    end if;

    if v_item.user_id <> v_uid then
        raise exception 'Anda hanya dapat membatalkan reimbursement milik sendiri.';
    end if;

    if v_item.status <> 'PENDING' then
        raise exception 'Hanya pengajuan berstatus menunggu yang dapat dibatalkan.';
    end if;

    update public.reimbursements
    set status = 'CANCELLED'
    where id = p_reimbursement_id
      and user_id = v_uid
      and status = 'PENDING'
    returning * into v_result;

    if v_result.id is null then
        raise exception 'Pengajuan reimbursement gagal dibatalkan.';
    end if;

    return v_result;
end;
$$;

revoke all on function public.cancel_reimbursement(uuid) from public, anon;
grant execute on function public.cancel_reimbursement(uuid) to authenticated;
