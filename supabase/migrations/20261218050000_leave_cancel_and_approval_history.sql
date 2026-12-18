-- Allow employees to cancel their own PENDING leave requests (status -> 'CANCELLED')
-- and expose public.cancel_leave(p_leave_id) RPC with tamper-proof update guards.

alter table public.leaves
    drop constraint if exists leaves_status_check;

alter table public.leaves
    add constraint leaves_status_check
    check (status = any (array['PENDING'::text, 'APPROVED'::text, 'REJECTED'::text, 'CANCELLED'::text]));

drop policy if exists "leaves_update_own_cancel" on public.leaves;
create policy "leaves_update_own_cancel"
on public.leaves
for update
to authenticated
using (
    (select auth.uid()) = user_id
    and status = 'PENDING'::text
)
with check (
    (select auth.uid()) = user_id
    and status = 'CANCELLED'::text
);

create or replace function public.guard_leave_update()
returns trigger
language plpgsql
security invoker
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
begin
    -- Allow privileged DB sessions (e.g. migrations/postgres without JWT)
    if v_uid is null then
        return new;
    end if;

    if old.status <> 'PENDING' then
        raise exception 'Pengajuan izin sudah diproses atau dibatalkan sebelumnya.';
    end if;

    if new.user_id = v_uid and new.status = 'CANCELLED' then
        if new.user_id <> old.user_id
           or new.leave_type <> old.leave_type
           or new.start_date <> old.start_date
           or new.end_date <> old.end_date
           or new.reason <> old.reason
           or new.attachment_url is distinct from old.attachment_url
           or new.reviewed_by is not null
           or new.reviewed_at is not null then
            raise exception 'Pembatalan izin tidak boleh mengubah rincian pengajuan.';
        end if;
        return new;
    end if;

    return new;
end;
$$;

drop trigger if exists trg_leaves_guard_update on public.leaves;
create trigger trg_leaves_guard_update
before update on public.leaves
for each row execute function public.guard_leave_update();

create or replace function public.cancel_leave(p_leave_id uuid)
returns public.leaves
language plpgsql
security invoker
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_leave public.leaves;
    v_result public.leaves;
begin
    if v_uid is null then
        raise exception 'Sesi pengguna tidak valid.';
    end if;

    select * into v_leave
    from public.leaves
    where id = p_leave_id;

    if v_leave.id is null then
        raise exception 'Pengajuan izin tidak ditemukan.';
    end if;

    if v_leave.user_id <> v_uid then
        raise exception 'Anda hanya dapat membatalkan pengajuan izin milik sendiri.';
    end if;

    if v_leave.status <> 'PENDING' then
        raise exception 'Hanya pengajuan berstatus menunggu yang dapat dibatalkan.';
    end if;

    update public.leaves
    set status = 'CANCELLED'
    where id = p_leave_id
      and user_id = v_uid
      and status = 'PENDING'
    returning * into v_result;

    if v_result.id is null then
        raise exception 'Pengajuan izin gagal dibatalkan.';
    end if;

    return v_result;
end;
$$;

revoke all on function public.cancel_leave(uuid) from public, anon;
grant execute on function public.cancel_leave(uuid) to authenticated;
