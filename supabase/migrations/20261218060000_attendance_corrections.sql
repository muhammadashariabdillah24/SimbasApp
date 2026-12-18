-- Attendance correction requests & approval workflow
-- Allows employees to submit clock-in/clock-out correction requests with optional proof attachment,
-- cancel PENDING requests, and lets HR/MANAGER approve/reject them (automatically updating public.attendances).

create table if not exists public.attendance_corrections (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null default auth.uid() references public.profiles(id) on delete cascade,
    employee_name text not null default '',
    department text not null default '',
    target_date date not null,
    correction_type text not null check (correction_type = any (array['CLOCK_IN'::text, 'CLOCK_OUT'::text, 'BOTH'::text])),
    requested_clock_in text check (requested_clock_in is null or requested_clock_in ~ '^([01][0-9]|2[0-3]):[0-5][0-9]$'),
    requested_clock_out text check (requested_clock_out is null or requested_clock_out ~ '^([01][0-9]|2[0-3]):[0-5][0-9]$'),
    reason text not null,
    attachment_url text,
    status text not null default 'PENDING' check (status = any (array['PENDING'::text, 'APPROVED'::text, 'REJECTED'::text, 'CANCELLED'::text])),
    rejection_note text,
    reviewed_by uuid references public.profiles(id),
    reviewed_at timestamptz,
    created_at timestamptz not null default now(),
    constraint chk_correction_times_by_type check (
        (correction_type = 'CLOCK_IN' and requested_clock_in is not null and requested_clock_out is null)
        or (correction_type = 'CLOCK_OUT' and requested_clock_out is not null and requested_clock_in is null)
        or (correction_type = 'BOTH' and requested_clock_in is not null and requested_clock_out is not null)
    )
);

create index if not exists idx_attendance_corrections_user_created
    on public.attendance_corrections (user_id, created_at desc);

create index if not exists idx_attendance_corrections_status_created
    on public.attendance_corrections (status, created_at desc);

create index if not exists idx_attendance_corrections_reviewed_by
    on public.attendance_corrections (reviewed_by);

alter table public.attendance_corrections enable row level security;

revoke all on public.attendance_corrections from anon;
revoke all on public.attendance_corrections from authenticated;
grant select, insert, update on public.attendance_corrections to authenticated;

drop policy if exists "attendance_corrections_select_own_or_approver" on public.attendance_corrections;
create policy "attendance_corrections_select_own_or_approver"
on public.attendance_corrections
for select
to authenticated
using (
    (select auth.uid()) = user_id
    or (select private.can_approve_leave(user_id))
);

drop policy if exists "attendance_corrections_insert_own_pending" on public.attendance_corrections;
create policy "attendance_corrections_insert_own_pending"
on public.attendance_corrections
for insert
to authenticated
with check (
    (select auth.uid()) = user_id
    and status = 'PENDING'::text
    and reviewed_by is null
    and reviewed_at is null
);

drop policy if exists "attendance_corrections_update_decision_or_own_cancel" on public.attendance_corrections;
create policy "attendance_corrections_update_decision_or_own_cancel"
on public.attendance_corrections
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

-- Populate employee_name & department and validate business rules on insert
create or replace function public.prepare_and_validate_attendance_correction()
returns trigger
language plpgsql
security invoker
set search_path = ''
as $$
declare
    v_today date := (now() at time zone 'Asia/Jakarta')::date;
    v_name text;
    v_dept text;
    v_existing_clock_in text;
    v_has_pending boolean;
begin
    if new.target_date > v_today then
        raise exception 'Tanggal koreksi absen tidak boleh melebihi hari ini.';
    end if;

    if length(trim(coalesce(new.reason, ''))) = 0 then
        raise exception 'Alasan koreksi absen tidak boleh kosong.';
    end if;

    select exists (
        select 1
        from public.attendance_corrections ac
        where ac.user_id = new.user_id
          and ac.target_date = new.target_date
          and ac.status = 'PENDING'
    ) into v_has_pending;

    if v_has_pending then
        raise exception 'Anda sudah memiliki pengajuan koreksi absen berstatus menunggu untuk tanggal tersebut.';
    end if;

    if new.correction_type = 'CLOCK_OUT' then
        select a.clock_in
        into v_existing_clock_in
        from public.attendances a
        where a.user_id = new.user_id
          and a.date = new.target_date;

        if v_existing_clock_in is null then
            raise exception 'Catatan absen masuk belum ada pada tanggal tersebut. Pilih jenis koreksi Masuk & Pulang.';
        end if;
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

drop trigger if exists trg_attendance_corrections_before_insert on public.attendance_corrections;
create trigger trg_attendance_corrections_before_insert
before insert on public.attendance_corrections
for each row execute function public.prepare_and_validate_attendance_correction();

-- Tamper-proof guard on updates
create or replace function public.guard_attendance_correction_update()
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
        raise exception 'Pengajuan koreksi absen sudah diproses atau dibatalkan sebelumnya.';
    end if;

    if new.user_id <> old.user_id
       or new.target_date <> old.target_date
       or new.correction_type <> old.correction_type
       or new.requested_clock_in is distinct from old.requested_clock_in
       or new.requested_clock_out is distinct from old.requested_clock_out
       or new.reason <> old.reason
       or new.attachment_url is distinct from old.attachment_url then
        raise exception 'Rincian pengajuan koreksi absen tidak dapat diubah.';
    end if;

    if new.user_id = v_uid and new.status = 'CANCELLED' then
        if new.reviewed_by is not null or new.reviewed_at is not null then
            raise exception 'Pembatalan tidak boleh mengisi kolom approval.';
        end if;
    end if;

    return new;
end;
$$;

drop trigger if exists trg_attendance_corrections_guard_update on public.attendance_corrections;
create trigger trg_attendance_corrections_guard_update
before update on public.attendance_corrections
for each row execute function public.guard_attendance_correction_update();

-- Guarded helper in private schema to apply an APPROVED correction to public.attendances
create or replace function private.apply_attendance_correction(p_correction_id uuid)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_corr public.attendance_corrections;
    v_existing public.attendances;
    v_work_start time := time '09:00:00';
    v_tolerance_mins integer := 0;
    v_deadline time;
    v_calc_status text;
    v_clock_in_at timestamptz;
    v_clock_out_at timestamptz;
begin
    select * into v_corr
    from public.attendance_corrections
    where id = p_correction_id;

    if v_corr.id is null or v_corr.status <> 'APPROVED' then
        raise exception 'Koreksi absen tidak berstatus disetujui.';
    end if;

    if not (select private.can_approve_leave(v_corr.user_id)) then
        raise exception 'Anda tidak memiliki hak akses untuk menerapkan koreksi absen ini.';
    end if;

    select * into v_existing
    from public.attendances
    where user_id = v_corr.user_id
      and date = v_corr.target_date;

    select
        coalesce(os.work_start_time::time, time '09:00:00'),
        coalesce(os.late_tolerance_minutes, 0)
    into v_work_start, v_tolerance_mins
    from public.office_settings os
    where os.id = 1;

    v_deadline := v_work_start + make_interval(mins => v_tolerance_mins);

    if v_corr.requested_clock_in is not null then
        v_clock_in_at := (v_corr.target_date::timestamp + v_corr.requested_clock_in::time) at time zone 'Asia/Jakarta';
        if v_corr.requested_clock_in::time <= v_deadline then
            v_calc_status := 'ON_TIME';
        else
            v_calc_status := 'LATE';
        end if;
    end if;

    if v_corr.requested_clock_out is not null then
        v_clock_out_at := (v_corr.target_date::timestamp + v_corr.requested_clock_out::time) at time zone 'Asia/Jakarta';
    end if;

    if v_corr.correction_type = 'CLOCK_IN' then
        insert into public.attendances (
            user_id, date, clock_in, clock_in_at, status, location_name, photo_url
        )
        values (
            v_corr.user_id,
            v_corr.target_date,
            v_corr.requested_clock_in,
            v_clock_in_at,
            v_calc_status,
            'Koreksi Absen (Disetujui)',
            v_corr.attachment_url
        )
        on conflict (user_id, date) do update
            set clock_in = excluded.clock_in,
                clock_in_at = excluded.clock_in_at,
                status = excluded.status,
                location_name = coalesce(public.attendances.location_name, excluded.location_name),
                photo_url = coalesce(public.attendances.photo_url, excluded.photo_url),
                updated_at = now();
    elsif v_corr.correction_type = 'CLOCK_OUT' then
        if v_existing.id is null or v_existing.clock_in is null then
            raise exception 'Data absen masuk untuk tanggal % tidak ditemukan.', v_corr.target_date;
        end if;

        update public.attendances
        set clock_out = v_corr.requested_clock_out,
            clock_out_at = v_clock_out_at,
            clock_out_photo_url = coalesce(clock_out_photo_url, v_corr.attachment_url),
            updated_at = now()
        where id = v_existing.id;
    else
        insert into public.attendances (
            user_id, date, clock_in, clock_in_at, clock_out, clock_out_at, status, location_name, photo_url, clock_out_photo_url
        )
        values (
            v_corr.user_id,
            v_corr.target_date,
            v_corr.requested_clock_in,
            v_clock_in_at,
            v_corr.requested_clock_out,
            v_clock_out_at,
            v_calc_status,
            'Koreksi Absen (Disetujui)',
            v_corr.attachment_url,
            v_corr.attachment_url
        )
        on conflict (user_id, date) do update
            set clock_in = excluded.clock_in,
                clock_in_at = excluded.clock_in_at,
                clock_out = excluded.clock_out,
                clock_out_at = excluded.clock_out_at,
                status = excluded.status,
                location_name = coalesce(public.attendances.location_name, excluded.location_name),
                photo_url = coalesce(public.attendances.photo_url, excluded.photo_url),
                clock_out_photo_url = coalesce(public.attendances.clock_out_photo_url, excluded.clock_out_photo_url),
                updated_at = now();
    end if;
end;
$$;

revoke all on function private.apply_attendance_correction(uuid) from public, anon;
grant execute on function private.apply_attendance_correction(uuid) to authenticated;

create or replace function public.decide_attendance_correction(
    p_correction_id uuid,
    p_status text,
    p_note text default null
)
returns public.attendance_corrections
language plpgsql
security invoker
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_corr public.attendance_corrections;
    v_result public.attendance_corrections;
begin
    if v_uid is null then
        raise exception 'Sesi pengguna tidak valid.';
    end if;

    if p_status not in ('APPROVED', 'REJECTED') then
        raise exception 'Status keputusan tidak valid: %', p_status;
    end if;

    select * into v_corr
    from public.attendance_corrections
    where id = p_correction_id;

    if v_corr.id is null then
        raise exception 'Pengajuan koreksi absen tidak ditemukan.';
    end if;

    if v_corr.status <> 'PENDING' then
        raise exception 'Pengajuan koreksi absen sudah diproses sebelumnya.';
    end if;

    if not (select private.can_approve_leave(v_corr.user_id)) then
        raise exception 'Anda tidak memiliki hak akses untuk memproses koreksi absen ini.';
    end if;

    update public.attendance_corrections
    set status = p_status,
        rejection_note = case when p_status = 'REJECTED' then nullif(trim(p_note), '') else null end,
        reviewed_by = v_uid,
        reviewed_at = now()
    where id = p_correction_id
      and status = 'PENDING'
    returning * into v_result;

    if v_result.id is null then
        raise exception 'Pengajuan koreksi absen sudah diproses sebelumnya.';
    end if;

    if p_status = 'APPROVED' then
        perform private.apply_attendance_correction(v_result.id);
    end if;

    return v_result;
end;
$$;

revoke all on function public.decide_attendance_correction(uuid, text, text) from public, anon;
grant execute on function public.decide_attendance_correction(uuid, text, text) to authenticated;

create or replace function public.cancel_attendance_correction(p_correction_id uuid)
returns public.attendance_corrections
language plpgsql
security invoker
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_corr public.attendance_corrections;
    v_result public.attendance_corrections;
begin
    if v_uid is null then
        raise exception 'Sesi pengguna tidak valid.';
    end if;

    select * into v_corr
    from public.attendance_corrections
    where id = p_correction_id;

    if v_corr.id is null then
        raise exception 'Pengajuan koreksi absen tidak ditemukan.';
    end if;

    if v_corr.user_id <> v_uid then
        raise exception 'Anda hanya dapat membatalkan koreksi absen milik sendiri.';
    end if;

    if v_corr.status <> 'PENDING' then
        raise exception 'Hanya pengajuan berstatus menunggu yang dapat dibatalkan.';
    end if;

    update public.attendance_corrections
    set status = 'CANCELLED'
    where id = p_correction_id
      and user_id = v_uid
      and status = 'PENDING'
    returning * into v_result;

    if v_result.id is null then
        raise exception 'Pengajuan koreksi absen gagal dibatalkan.';
    end if;

    return v_result;
end;
$$;

revoke all on function public.cancel_attendance_correction(uuid) from public, anon;
grant execute on function public.cancel_attendance_correction(uuid) to authenticated;
