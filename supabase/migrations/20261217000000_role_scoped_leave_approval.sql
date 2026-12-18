-- Role-scoped leave visibility & approval:
-- - HR can only approve EMPLOYEE (and MANAGER) leaves, never HR leaves or own leaves.
-- - MANAGER can only approve HR leaves, never EMPLOYEE leaves or own leaves.
-- - EMPLOYEE cannot approve any leaves.

create schema if not exists private;
revoke all on schema private from public;
grant usage on schema private to authenticated;

create or replace function private.can_approve_leave(target_user_id uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
    select (select auth.uid()) is not null
       and (select auth.uid()) <> target_user_id
       and exists (
           select 1
           from public.profiles viewer
           join public.profiles applicant on applicant.id = target_user_id
           where viewer.id = (select auth.uid())
             and (
                 (upper(viewer.role) = 'HR' and upper(applicant.role) in ('EMPLOYEE', 'MANAGER'))
                 or (upper(viewer.role) = 'MANAGER' and upper(applicant.role) = 'HR')
             )
       );
$$;

revoke all on function private.can_approve_leave(uuid) from public;
grant execute on function private.can_approve_leave(uuid) to authenticated;

drop policy if exists "leaves_select_own_or_manager" on public.leaves;
drop policy if exists "leaves_select_own_or_approver" on public.leaves;
create policy "leaves_select_own_or_approver"
on public.leaves
for select
to authenticated
using (
    (select auth.uid()) = user_id
    or (select private.can_approve_leave(user_id))
);

drop policy if exists "leaves_update_manager_decision" on public.leaves;
drop policy if exists "leaves_update_approver_decision" on public.leaves;
create policy "leaves_update_approver_decision"
on public.leaves
for update
to authenticated
using ((select private.can_approve_leave(user_id)))
with check (
    (select private.can_approve_leave(user_id))
    and status in ('APPROVED', 'REJECTED')
);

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

    if not (select private.can_approve_leave(v_leave.user_id)) then
        raise exception 'Anda tidak memiliki hak akses untuk memproses pengajuan izin ini.';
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

revoke all on function public.decide_leave(uuid, text, text) from public;
grant execute on function public.decide_leave(uuid, text, text) to authenticated;
