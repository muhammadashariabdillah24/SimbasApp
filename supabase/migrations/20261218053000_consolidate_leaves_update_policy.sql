-- Consolidate permissive UPDATE policies on public.leaves into a single policy
-- to satisfy Supabase linter rule 0006_multiple_permissive_policies.

drop policy if exists "leaves_update_approver_decision" on public.leaves;
drop policy if exists "leaves_update_own_cancel" on public.leaves;
drop policy if exists "leaves_update_decision_or_own_cancel" on public.leaves;

create policy "leaves_update_decision_or_own_cancel"
on public.leaves
for update
to authenticated
using (
    ((select auth.uid()) = user_id and status = 'PENDING'::text)
    or ((select private.can_approve_leave(user_id)) and status = 'PENDING'::text)
)
with check (
    ((select auth.uid()) = user_id and status = 'CANCELLED'::text)
    or ((select private.can_approve_leave(user_id)) and status = any (array['APPROVED'::text, 'REJECTED'::text]))
);
