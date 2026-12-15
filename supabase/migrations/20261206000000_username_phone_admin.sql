-- ============================================================
--  Al-Khiwani Office — username/phone accounts + admin approval
--  Project: tkppgneehnkxtbofonhd
--  Apply after 20261205000000_init.sql
-- ============================================================

-- ------------------------------------------------------------
-- User status + profile columns
-- ------------------------------------------------------------
do $$ begin
  create type public.user_status as enum ('pending', 'approved', 'rejected');
exception when duplicate_object then null; end $$;

alter table public.profiles add column if not exists username text;
alter table public.profiles add column if not exists status public.user_status;
alter table public.profiles add column if not exists decided_by uuid references public.profiles (id) on delete set null;
alter table public.profiles add column if not exists decided_at timestamptz;
alter table public.profiles add column if not exists rejection_reason text;

-- Accounts created before this migration are trusted.
update public.profiles set status = 'approved' where status is null;

-- Give existing accounts a username derived from their e-mail.
update public.profiles
set username = coalesce(
  nullif(lower(regexp_replace(split_part(coalesce(email, ''), '@', 1), '[^a-zA-Z0-9_]', '', 'g')), ''),
  'user_' || left(replace(id::text, '-', ''), 8)
)
where username is null;

alter table public.profiles alter column status set default 'pending';
alter table public.profiles alter column status set not null;

create unique index if not exists profiles_username_key
  on public.profiles (lower(username)) where username is not null;

create unique index if not exists profiles_phone_unique
  on public.profiles (phone) where phone is not null;

-- ------------------------------------------------------------
-- Access helpers (staff must be approved)
-- ------------------------------------------------------------
create or replace function public.is_approved()
returns boolean
language sql
stable
security definer
set search_path = public
as $$
  select coalesce(
    (select status = 'approved' from public.profiles where id = auth.uid()),
    false
  );
$$;

create or replace function public.is_admin()
returns boolean
language sql
stable
security definer
set search_path = public
as $$
  select coalesce(
    (select role = 'admin' and status = 'approved' from public.profiles where id = auth.uid()),
    false
  );
$$;

create or replace function public.is_staff()
returns boolean
language sql
stable
security definer
set search_path = public
as $$
  select coalesce(
    (select role in ('lawyer', 'assistant', 'admin') and status = 'approved'
       from public.profiles where id = auth.uid()),
    false
  );
$$;

create or replace function public.can_access_document(p_document_id uuid)
returns boolean
language sql
stable
security definer
set search_path = public
as $$
  select exists (
    select 1
    from public.documents d
    where d.id = p_document_id
      and (
        (d.owner_id = auth.uid() and public.is_approved())
        or public.is_staff()
        or (d.case_id is not null and exists (
          select 1 from public.cases c
          where c.id = d.case_id and c.client_id = auth.uid() and public.is_approved()
        ))
      )
  );
$$;

-- ------------------------------------------------------------
-- Profile creation trigger
-- ------------------------------------------------------------
create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  v_username text := nullif(btrim(new.raw_user_meta_data ->> 'username'), '');
  v_phone    text := nullif(btrim(new.raw_user_meta_data ->> 'phone'), '');
  v_name     text := nullif(btrim(new.raw_user_meta_data ->> 'full_name'), '');
begin
  insert into public.profiles (id, full_name, email, phone, username, status)
  values (
    new.id,
    coalesce(v_name, v_username, ''),
    new.email,
    v_phone,
    v_username,
    'pending'
  )
  on conflict (id) do nothing;
  return new;
end;
$$;

drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created
  after insert on auth.users
  for each row execute function public.handle_new_user();

-- ------------------------------------------------------------
-- Registration (username + phone + password, no e-mail needed)
-- ------------------------------------------------------------
create or replace function public.register_user(
  p_username text,
  p_phone    text,
  p_password text
)
returns jsonb
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
  v_username text := btrim(coalesce(p_username, ''));
  v_phone    text := regexp_replace(btrim(coalesce(p_phone, '')), '[^0-9+]', '', 'g');
  v_email    text;
  v_id       uuid := gen_random_uuid();
begin
  if length(v_username) < 3 or length(v_username) > 40 then
    raise exception 'USERNAME_INVALID' using errcode = 'P0001';
  end if;

  -- A username must not look like a phone number (login is by username OR phone).
  if v_username ~ '^[0-9+ ]+$' then
    raise exception 'USERNAME_NUMERIC' using errcode = 'P0001';
  end if;

  if v_phone !~ '^\+?[0-9]{7,15}$' then
    raise exception 'PHONE_INVALID' using errcode = 'P0001';
  end if;

  if length(coalesce(p_password, '')) < 6 then
    raise exception 'PASSWORD_TOO_SHORT' using errcode = 'P0001';
  end if;

  if exists (
    select 1 from public.profiles
    where username is not null and lower(username) = lower(v_username)
  ) then
    raise exception 'USERNAME_TAKEN' using errcode = 'P0001';
  end if;

  if exists (select 1 from public.profiles where phone = v_phone) then
    raise exception 'PHONE_TAKEN' using errcode = 'P0001';
  end if;

  -- Internal login address; the user never sees or types it.
  v_email := 'u_' || replace(v_id::text, '-', '') || '@alkhiwani.app';

  insert into auth.users (
    instance_id, id, aud, role, email, encrypted_password, email_confirmed_at,
    confirmation_token, recovery_token, email_change_token_new, email_change,
    email_change_token_current, email_change_confirm_status, reauthentication_token,
    raw_app_meta_data, raw_user_meta_data, phone,
    created_at, updated_at
  ) values (
    '00000000-0000-0000-0000-000000000000', v_id, 'authenticated', 'authenticated',
    v_email, extensions.crypt(p_password, extensions.gen_salt('bf')), now(),
    '', '', '', '',
    '', 0, '',
    '{"provider":"email","providers":["email"]}'::jsonb,
    jsonb_build_object('full_name', v_username, 'username', v_username, 'phone', v_phone),
    v_phone,
    now(), now()
  );

  insert into auth.identities (
    provider_id, user_id, identity_data, provider,
    last_sign_in_at, created_at, updated_at
  ) values (
    v_id::text, v_id,
    jsonb_build_object(
      'sub', v_id::text,
      'email', v_email,
      'email_verified', true,
      'phone_verified', false
    ),
    'email', now(), now(), now()
  );

  return jsonb_build_object('ok', true, 'user_id', v_id, 'status', 'pending');
exception
  when unique_violation then
    raise exception 'IDENTIFIER_TAKEN' using errcode = 'P0001';
end;
$$;

-- ------------------------------------------------------------
-- Login resolution (username or phone -> internal e-mail)
-- ------------------------------------------------------------
create or replace function public.resolve_login(p_identifier text)
returns text
language sql
stable
security definer
set search_path = public
as $$
  select u.email
  from public.profiles p
  join auth.users u on u.id = p.id
  where u.deleted_at is null
    and (
      (p.username is not null and lower(p.username) = lower(btrim(p_identifier)))
      or (p.phone is not null
          and p.phone = regexp_replace(btrim(p_identifier), '[^0-9+]', '', 'g'))
    )
  order by
    case when p.username is not null
              and lower(p.username) = lower(btrim(p_identifier)) then 0 else 1 end
  limit 1;
$$;

-- ------------------------------------------------------------
-- Admin decisions: approve / reject / delete
-- ------------------------------------------------------------
create or replace function public.admin_set_status(
  p_target uuid,
  p_status public.user_status
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
begin
  if not public.is_admin() then
    raise exception 'NOT_ADMIN' using errcode = 'P0001';
  end if;
  if p_target = auth.uid() then
    raise exception 'CANNOT_MODIFY_SELF' using errcode = 'P0001';
  end if;
  if p_status = 'pending' then
    raise exception 'INVALID_STATUS' using errcode = 'P0001';
  end if;

  update public.profiles
     set status = p_status,
         decided_by = auth.uid(),
         decided_at = now(),
         rejection_reason = null
   where id = p_target
     and role <> 'admin';

  if not found then
    raise exception 'USER_NOT_FOUND' using errcode = 'P0001';
  end if;

  insert into public.activity_log (actor_id, action, entity_type, entity_id, details)
  values (
    auth.uid(),
    'user_' || p_status::text,
    'profile',
    p_target,
    jsonb_build_object('status', p_status)
  );

  return jsonb_build_object('ok', true, 'status', p_status);
end;
$$;

create or replace function public.admin_delete_user(p_target uuid)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
begin
  if not public.is_admin() then
    raise exception 'NOT_ADMIN' using errcode = 'P0001';
  end if;
  if p_target = auth.uid() then
    raise exception 'CANNOT_DELETE_SELF' using errcode = 'P0001';
  end if;
  if exists (select 1 from public.profiles where id = p_target and role = 'admin') then
    raise exception 'CANNOT_DELETE_ADMIN' using errcode = 'P0001';
  end if;

  -- Never destroy a client with legal or financial records by accident.
  if exists (select 1 from public.cases where client_id = p_target)
     or exists (select 1 from public.documents where owner_id = p_target)
     or exists (select 1 from public.invoices where client_id = p_target) then
    raise exception 'USER_HAS_RECORDS' using errcode = 'P0001';
  end if;

  delete from auth.users where id = p_target;

  if not found then
    raise exception 'USER_NOT_FOUND' using errcode = 'P0001';
  end if;

  insert into public.activity_log (actor_id, action, entity_type, entity_id, details)
  values (
    auth.uid(),
    'user_deleted',
    'profile',
    p_target,
    '{}'::jsonb
  );

  return jsonb_build_object('ok', true);
end;
$$;

-- ------------------------------------------------------------
-- Row Level Security (approval-aware)
-- ------------------------------------------------------------
drop policy if exists profiles_select on public.profiles;
create policy profiles_select on public.profiles
  for select to authenticated
  using (id = auth.uid() or public.is_staff());

drop policy if exists profiles_update_self on public.profiles;
create policy profiles_update_self on public.profiles
  for update to authenticated
  using (id = auth.uid())
  with check (id = auth.uid());

drop policy if exists profiles_admin_write on public.profiles;
create policy profiles_admin_write on public.profiles
  for all to authenticated
  using (public.is_staff())
  with check (public.is_staff());

-- cases
drop policy if exists cases_select on public.cases;
create policy cases_select on public.cases
  for select to authenticated
  using (
    (client_id = auth.uid() and public.is_approved())
    or public.is_staff()
  );

drop policy if exists cases_staff_write on public.cases;
create policy cases_staff_write on public.cases
  for all to authenticated
  using (public.is_staff())
  with check (public.is_staff());

-- case parties
drop policy if exists case_parties_select on public.case_parties;
create policy case_parties_select on public.case_parties
  for select to authenticated
  using (exists (
    select 1 from public.cases c
    where c.id = case_id
      and ((c.client_id = auth.uid() and public.is_approved()) or public.is_staff())
  ));

drop policy if exists case_parties_staff_write on public.case_parties;
create policy case_parties_staff_write on public.case_parties
  for all to authenticated
  using (public.is_staff())
  with check (public.is_staff());

-- hearings
drop policy if exists hearings_select on public.hearings;
create policy hearings_select on public.hearings
  for select to authenticated
  using (exists (
    select 1 from public.cases c
    where c.id = case_id
      and ((c.client_id = auth.uid() and public.is_approved()) or public.is_staff())
  ));

drop policy if exists hearings_staff_write on public.hearings;
create policy hearings_staff_write on public.hearings
  for all to authenticated
  using (public.is_staff())
  with check (public.is_staff());

-- documents
drop policy if exists documents_select on public.documents;
create policy documents_select on public.documents
  for select to authenticated
  using (
    (owner_id = auth.uid() and public.is_approved())
    or public.is_staff()
    or (case_id is not null and exists (
      select 1 from public.cases c
      where c.id = case_id and c.client_id = auth.uid() and public.is_approved()
    ))
  );

drop policy if exists documents_insert on public.documents;
create policy documents_insert on public.documents
  for insert to authenticated
  with check (
    (owner_id = auth.uid() and public.is_approved())
    or public.is_staff()
  );

drop policy if exists documents_update on public.documents;
create policy documents_update on public.documents
  for update to authenticated
  using ((owner_id = auth.uid() and public.is_approved()) or public.is_staff())
  with check ((owner_id = auth.uid() and public.is_approved()) or public.is_staff());

drop policy if exists documents_delete on public.documents;
create policy documents_delete on public.documents
  for delete to authenticated
  using ((owner_id = auth.uid() and public.is_approved()) or public.is_staff());

-- document versions / events
drop policy if exists document_versions_select on public.document_versions;
create policy document_versions_select on public.document_versions
  for select to authenticated
  using (public.can_access_document(document_id));

drop policy if exists document_versions_write on public.document_versions;
create policy document_versions_write on public.document_versions
  for all to authenticated
  using (public.can_access_document(document_id))
  with check (public.can_access_document(document_id));

drop policy if exists document_events_select on public.document_events;
create policy document_events_select on public.document_events
  for select to authenticated
  using (public.can_access_document(document_id));

drop policy if exists document_events_insert on public.document_events;
create policy document_events_insert on public.document_events
  for insert to authenticated
  with check (public.can_access_document(document_id));

-- archive records
drop policy if exists archive_records_staff on public.archive_records;
create policy archive_records_staff on public.archive_records
  for all to authenticated
  using (public.is_staff())
  with check (public.is_staff());

-- consultations
drop policy if exists consultations_select on public.consultations;
create policy consultations_select on public.consultations
  for select to authenticated
  using (
    (client_id = auth.uid() and public.is_approved())
    or (lawyer_id = auth.uid() and public.is_approved())
    or public.is_staff()
  );

drop policy if exists consultations_insert on public.consultations;
create policy consultations_insert on public.consultations
  for insert to authenticated
  with check (
    (client_id = auth.uid() and public.is_approved())
    or public.is_staff()
  );

drop policy if exists consultations_update on public.consultations;
create policy consultations_update on public.consultations
  for update to authenticated
  using (
    public.is_staff()
    or (lawyer_id = auth.uid() and public.is_approved())
  )
  with check (
    public.is_staff()
    or (lawyer_id = auth.uid() and public.is_approved())
  );

-- invoices
drop policy if exists invoices_select on public.invoices;
create policy invoices_select on public.invoices
  for select to authenticated
  using (
    (client_id = auth.uid() and public.is_approved())
    or public.is_staff()
  );

drop policy if exists invoices_staff_write on public.invoices;
create policy invoices_staff_write on public.invoices
  for all to authenticated
  using (public.is_staff())
  with check (public.is_staff());

-- payments
drop policy if exists payments_select on public.payments;
create policy payments_select on public.payments
  for select to authenticated
  using (exists (
    select 1 from public.invoices i
    where i.id = invoice_id
      and ((i.client_id = auth.uid() and public.is_approved()) or public.is_staff())
  ));

drop policy if exists payments_staff_write on public.payments;
create policy payments_staff_write on public.payments
  for all to authenticated
  using (public.is_staff())
  with check (public.is_staff());

-- notifications
drop policy if exists notifications_select on public.notifications;
create policy notifications_select on public.notifications
  for select to authenticated
  using (user_id = auth.uid());

drop policy if exists notifications_update on public.notifications;
create policy notifications_update on public.notifications
  for update to authenticated
  using (user_id = auth.uid())
  with check (user_id = auth.uid());

drop policy if exists notifications_staff_insert on public.notifications;
create policy notifications_staff_insert on public.notifications
  for insert to authenticated
  with check (public.is_staff());

-- activity log
drop policy if exists activity_log_staff on public.activity_log;
create policy activity_log_staff on public.activity_log
  for select to authenticated
  using (public.is_staff());

drop policy if exists activity_log_insert on public.activity_log;
create policy activity_log_insert on public.activity_log
  for insert to authenticated
  with check (auth.uid() is not null);

-- ------------------------------------------------------------
-- Storage policies (approval-aware)
-- ------------------------------------------------------------
drop policy if exists alkhiwani_docs_read on storage.objects;
create policy alkhiwani_docs_read on storage.objects
  for select to authenticated
  using (
    bucket_id = 'documents'
    and (
      ((storage.foldername(name))[1] = auth.uid()::text and public.is_approved())
      or public.is_staff()
    )
  );

drop policy if exists alkhiwani_docs_insert on storage.objects;
create policy alkhiwani_docs_insert on storage.objects
  for insert to authenticated
  with check (
    bucket_id = 'documents'
    and (
      ((storage.foldername(name))[1] = auth.uid()::text and public.is_approved())
      or public.is_staff()
    )
  );

drop policy if exists alkhiwani_docs_update on storage.objects;
create policy alkhiwani_docs_update on storage.objects
  for update to authenticated
  using (
    bucket_id = 'documents'
    and (
      ((storage.foldername(name))[1] = auth.uid()::text and public.is_approved())
      or public.is_staff()
    )
  )
  with check (
    bucket_id = 'documents'
    and (
      ((storage.foldername(name))[1] = auth.uid()::text and public.is_approved())
      or public.is_staff()
    )
  );

drop policy if exists alkhiwani_docs_delete on storage.objects;
create policy alkhiwani_docs_delete on storage.objects
  for delete to authenticated
  using (
    bucket_id = 'documents'
    and (
      ((storage.foldername(name))[1] = auth.uid()::text and public.is_approved())
      or public.is_staff()
    )
  );

-- ------------------------------------------------------------
-- Grants
-- ------------------------------------------------------------
revoke all on function public.register_user(text, text, text) from public;
grant execute on function public.register_user(text, text, text) to anon, authenticated;

revoke all on function public.resolve_login(text) from public;
grant execute on function public.resolve_login(text) to anon, authenticated;

revoke all on function public.admin_set_status(uuid, public.user_status) from public, anon;
grant execute on function public.admin_set_status(uuid, public.user_status) to authenticated;

revoke all on function public.admin_delete_user(uuid) from public, anon;
grant execute on function public.admin_delete_user(uuid) to authenticated;

-- Clients may edit their own profile fields, but never their role or status.
revoke update on public.profiles from authenticated;
grant update (full_name, phone, national_id, address, avatar_url, updated_at)
  on public.profiles to authenticated;
