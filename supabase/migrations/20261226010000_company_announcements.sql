-- Company Announcements (Pengumuman Perusahaan) on Home & HR/Manager management

create table if not exists public.announcements (
    id uuid primary key default gen_random_uuid(),
    title text not null check (length(trim(title)) between 3 and 140),
    content text not null check (length(trim(content)) >= 5),
    category text not null default 'UMUM' check (category = any (array['UMUM'::text, 'PENTING'::text, 'HR_KEBIJAKAN'::text, 'ACARA'::text])),
    is_pinned boolean not null default false,
    is_active boolean not null default true,
    created_by uuid not null default auth.uid() references public.profiles(id) on delete cascade,
    author_name text not null default '',
    author_role text not null default '',
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create index if not exists idx_announcements_active_pinned_created
    on public.announcements (is_active, is_pinned desc, created_at desc);

create index if not exists idx_announcements_created_by
    on public.announcements (created_by);

alter table public.announcements enable row level security;

revoke all on public.announcements from anon;
revoke all on public.announcements from authenticated;
grant select, insert, update, delete on public.announcements to authenticated;

drop policy if exists "announcements_select_authenticated" on public.announcements;
create policy "announcements_select_authenticated"
on public.announcements
for select
to authenticated
using (
    (is_active = true and (select auth.uid()) is not null)
    or (select private.is_manager_or_hr())
);

drop policy if exists "announcements_insert_manager_hr" on public.announcements;
create policy "announcements_insert_manager_hr"
on public.announcements
for insert
to authenticated
with check (
    (select private.is_manager_or_hr())
    and (select auth.uid()) = created_by
);

drop policy if exists "announcements_update_manager_hr" on public.announcements;
create policy "announcements_update_manager_hr"
on public.announcements
for update
to authenticated
using ((select private.is_manager_or_hr()))
with check ((select private.is_manager_or_hr()));

drop policy if exists "announcements_delete_manager_hr" on public.announcements;
create policy "announcements_delete_manager_hr"
on public.announcements
for delete
to authenticated
using ((select private.is_manager_or_hr()));

create or replace function public.prepare_announcement()
returns trigger
language plpgsql
security invoker
set search_path = ''
as $$
declare
    v_name text;
    v_role text;
begin
    new.title := trim(coalesce(new.title, ''));
    new.content := trim(coalesce(new.content, ''));

    if length(new.title) < 3 or length(new.title) > 140 then
        raise exception 'Judul pengumuman harus antara 3 hingga 140 karakter.';
    end if;

    if length(new.content) < 5 then
        raise exception 'Isi pengumuman minimal 5 karakter.';
    end if;

    if tg_op = 'INSERT' then
        select p.name, p.role
        into v_name, v_role
        from public.profiles p
        where p.id = new.created_by;

        if v_name is not null then
            new.author_name := v_name;
            new.author_role := v_role;
        end if;
        new.updated_at := now();
    else
        if new.created_by <> old.created_by then
            raise exception 'Pembuat pengumuman tidak dapat diubah.';
        end if;
        new.author_name := old.author_name;
        new.author_role := old.author_role;
        new.created_at := old.created_at;
        new.updated_at := now();
    end if;

    return new;
end;
$$;

drop trigger if exists trg_announcements_prepare on public.announcements;
create trigger trg_announcements_prepare
before insert or update on public.announcements
for each row execute function public.prepare_announcement();

-- Seed initial announcements when table is empty
do $$
declare
    v_author record;
begin
    if not exists (select 1 from public.announcements) then
        select p.id, p.name, p.role
        into v_author
        from public.profiles p
        order by case upper(p.role) when 'HR' then 1 when 'MANAGER' then 2 else 3 end, p.created_at asc
        limit 1;

        if v_author.id is not null then
            insert into public.announcements (
                title, content, category, is_pinned, is_active, created_by, author_name, author_role
            )
            values
            (
                'Pengingat Ketepatan Absensi & Koreksi Harian',
                'Pastikan melakukan Absen Masuk dan Absen Pulang tepat waktu sesuai jadwal kerja kantor. Apabila terdapat kendala GPS atau lupa absen, segera ajukan Koreksi Absen melalui menu Beranda.',
                'PENTING',
                true,
                true,
                v_author.id,
                v_author.name,
                v_author.role
            ),
            (
                'Pengajuan Lembur & Reimbursement Terhubung Payroll',
                'Seluruh pengajuan lembur dan klaim reimbursement yang berstatus APPROVED pada bulan berjalan otomatis dihitung ke dalam pratinjau slip gaji oleh tim HR.',
                'HR_KEBIJAKAN',
                false,
                true,
                v_author.id,
                v_author.name,
                v_author.role
            );
        end if;
    end if;
end $$;
