-- Server-side today attendance lookup using Asia/Jakarta server date
-- Ensures getTodayAttendance() matches submit_attendance() without relying on local device clock.

create or replace function public.get_today_attendance()
returns setof public.attendances
language sql
stable
security invoker
set search_path = ''
as $$
    select *
    from public.attendances
    where user_id = (select auth.uid())
      and date = ((now() at time zone 'Asia/Jakarta')::date)
    limit 1;
$$;

revoke all on function public.get_today_attendance() from public;
grant execute on function public.get_today_attendance() to authenticated;
