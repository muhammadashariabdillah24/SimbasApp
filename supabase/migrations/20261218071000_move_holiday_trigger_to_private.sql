-- Move holiday sync trigger function from public to private so no SECURITY DEFINER function is exposed in public

drop trigger if exists trg_holidays_sync_leave_balances on public.holidays;
drop function if exists public.trg_holidays_sync_leave_balances_fn();

create or replace function private.trg_holidays_sync_leave_balances_fn()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
    rec record;
    v_years integer[];
begin
    v_years := array[]::integer[];
    if tg_op in ('INSERT', 'UPDATE') then
        v_years := array_append(v_years, extract(year from new.holiday_date)::integer);
    end if;
    if tg_op in ('UPDATE', 'DELETE') then
        v_years := array_append(v_years, extract(year from old.holiday_date)::integer);
    end if;

    for rec in
        select distinct p.id as user_id, y.yr
        from public.profiles p
        cross join unnest(v_years) as y(yr)
    loop
        perform private.sync_leave_balance(rec.user_id, rec.yr);
    end loop;

    return null;
end;
$$;

revoke all on function private.trg_holidays_sync_leave_balances_fn() from public, anon, authenticated;

create trigger trg_holidays_sync_leave_balances
after insert or update or delete on public.holidays
for each row execute function private.trg_holidays_sync_leave_balances_fn();
