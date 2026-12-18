-- Add avatar_url to profiles and create avatars storage bucket & policies

alter table public.profiles
    add column if not exists avatar_url text;

insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('avatars', 'avatars', true, 5242880, array['image/jpeg', 'image/png', 'image/webp'])
on conflict (id) do nothing;

drop policy if exists "simbas_avatars_select" on storage.objects;
create policy "simbas_avatars_select"
on storage.objects
for select
to public
using (bucket_id = 'avatars'::text);

drop policy if exists "simbas_avatars_insert_own" on storage.objects;
create policy "simbas_avatars_insert_own"
on storage.objects
for insert
to authenticated
with check (
    bucket_id = 'avatars'::text
    and (storage.foldername(name))[1] = (select auth.uid()::text)
);

drop policy if exists "simbas_avatars_update_own" on storage.objects;
create policy "simbas_avatars_update_own"
on storage.objects
for update
to authenticated
using (
    bucket_id = 'avatars'::text
    and (storage.foldername(name))[1] = (select auth.uid()::text)
)
with check (
    bucket_id = 'avatars'::text
    and (storage.foldername(name))[1] = (select auth.uid()::text)
);

drop policy if exists "simbas_avatars_delete_own" on storage.objects;
create policy "simbas_avatars_delete_own"
on storage.objects
for delete
to authenticated
using (
    bucket_id = 'avatars'::text
    and (storage.foldername(name))[1] = (select auth.uid()::text)
);
