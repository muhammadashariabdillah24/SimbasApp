-- Team attendance dashboard RPC for HR and MANAGER
-- Aggregates all profiles with their attendance or approved leave for a given Asia/Jakarta date.

create index if not exists idx_attendances_date
    on public.attendances (date);

create index if not exists idx_leaves_user_status_dates
    on public.leaves (user_id, status, start_date, end_date);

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
security definer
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
            when l.id is not null then 'ON_LEAVE'
            else 'NOT_CLOCKED_IN'
        end as team_status,
        a.location_name,
        l.leave_type
    from public.profiles p
    left join public.attendances a
        on a.user_id = p.id
       and a.date = v_target_date
    left join lateral (
        select lv.id, lv.leave_type
        from public.leaves lv
        where lv.user_id = p.id
          and lv.status = 'APPROVED'
          and v_target_date between lv.start_date and lv.end_date
        order by lv.created_at desc
        limit 1
    ) l on true
    order by p.department asc, p.name asc;
end;
$$;

revoke all on function public.get_team_attendance(date) from public;
grant execute on function public.get_team_attendance(date) to authenticated;
