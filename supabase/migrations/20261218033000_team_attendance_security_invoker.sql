-- Switch public.get_team_attendance to SECURITY INVOKER and move approved-leave lookup
-- into a guarded private helper so no SECURITY DEFINER function is exposed in public.

create or replace function private.get_approved_leave_type(
    p_user_id uuid,
    p_date date
)
returns text
language sql
stable
security definer
set search_path = ''
as $$
    select lv.leave_type
    from public.leaves lv
    where (select private.is_manager_or_hr())
      and lv.user_id = p_user_id
      and lv.status = 'APPROVED'
      and p_date between lv.start_date and lv.end_date
    order by lv.created_at desc
    limit 1;
$$;

revoke all on function private.get_approved_leave_type(uuid, date) from public, anon;
grant execute on function private.get_approved_leave_type(uuid, date) to authenticated;

create or replace function public.get_team_attendance(p_date date default null)
returns table (
    user_id uuid,
    employee_code text,
    employee_name text,
    department text,
    role text,
    avatar_url text,
    attendance_id uuid,
    attendance_date date,
    clock_in text,
    clock_out text,
    team_status text,
    location_name text,
    leave_type text
)
language plpgsql
stable
security invoker
set search_path = ''
as $$
declare
    v_uid uuid := (select auth.uid());
    v_target_date date := coalesce(p_date, ((now() at time zone 'Asia/Jakarta')::date));
begin
    if v_uid is null then
        raise exception 'Sesi pengguna tidak valid.';
    end if;

    if not (select private.is_manager_or_hr()) then
        raise exception 'Hanya HR atau Manajer yang dapat mengakses dashboard kehadiran tim.';
    end if;

    return query
    select
        p.id as user_id,
        p.employee_code,
        p.name as employee_name,
        p.department,
        p.role,
        p.avatar_url,
        a.id as attendance_id,
        v_target_date as attendance_date,
        a.clock_in,
        a.clock_out,
        case
            when a.id is not null then a.status
            when l.leave_type is not null then 'ON_LEAVE'
            else 'NOT_CLOCKED_IN'
        end as team_status,
        a.location_name,
        l.leave_type
    from public.profiles p
    left join public.attendances a
        on a.user_id = p.id
       and a.date = v_target_date
    left join lateral (
        select private.get_approved_leave_type(p.id, v_target_date) as leave_type
    ) l on true
    order by p.department asc, p.name asc;
end;
$$;

revoke all on function public.get_team_attendance(date) from public, anon;
grant execute on function public.get_team_attendance(date) to authenticated;
