-- Add configurable work schedule columns to public.office_settings
-- and update public.submit_attendance() to determine ON_TIME vs LATE from office_settings.

alter table public.office_settings
    add column if not exists work_start_time text not null default '09:00',
    add column if not exists work_end_time text not null default '17:00',
    add column if not exists late_tolerance_minutes integer not null default 0;

do $$
begin
    if not exists (
        select 1 from pg_constraint
        where conname = 'office_settings_work_start_time_check'
          and conrelid = 'public.office_settings'::regclass
    ) then
        alter table public.office_settings
            add constraint office_settings_work_start_time_check
            check (work_start_time ~ '^([01][0-9]|2[0-3]):[0-5][0-9]$');
    end if;

    if not exists (
        select 1 from pg_constraint
        where conname = 'office_settings_work_end_time_check'
          and conrelid = 'public.office_settings'::regclass
    ) then
        alter table public.office_settings
            add constraint office_settings_work_end_time_check
            check (work_end_time ~ '^([01][0-9]|2[0-3]):[0-5][0-9]$');
    end if;

    if not exists (
        select 1 from pg_constraint
        where conname = 'office_settings_late_tolerance_check'
          and conrelid = 'public.office_settings'::regclass
    ) then
        alter table public.office_settings
            add constraint office_settings_late_tolerance_check
            check (late_tolerance_minutes >= 0 and late_tolerance_minutes <= 180);
    end if;
end $$;

create or replace function public.touch_office_settings_updated_at()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
    new.updated_at := now();
    return new;
end;
$$;

drop trigger if exists trg_office_settings_updated_at on public.office_settings;
create trigger trg_office_settings_updated_at
before update on public.office_settings
for each row execute function public.touch_office_settings_updated_at();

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
    v_work_start time := time '09:00:00';
    v_tolerance_mins integer := 0;
    v_deadline timestamp;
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

        select
            coalesce(os.work_start_time::time, time '09:00:00'),
            coalesce(os.late_tolerance_minutes, 0)
        into v_work_start, v_tolerance_mins
        from public.office_settings os
        where os.id = 1;

        v_deadline := v_today::timestamp + v_work_start + make_interval(mins => v_tolerance_mins);

        if v_now_wib <= v_deadline then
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
