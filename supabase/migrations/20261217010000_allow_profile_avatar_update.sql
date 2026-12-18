-- Allow authenticated users to update only their own avatar_url and updated_at
revoke update on public.profiles from authenticated;
grant update (avatar_url, updated_at) on public.profiles to authenticated;

drop policy if exists "profiles_update_own_avatar" on public.profiles;
create policy "profiles_update_own_avatar"
on public.profiles
for update
to authenticated
using ((select auth.uid()) = id)
with check ((select auth.uid()) = id);
