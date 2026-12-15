-- ============================================================
--  Al-Khiwani Office — office expansion (clients, files, finance)
--  Apply after 20261207000000_profile_update.sql
-- ============================================================

-- ------------------------------------------------------------
-- 1) Admin-only application settings (Gmail / Google Drive backup)
-- ------------------------------------------------------------
create table if not exists public.app_settings (
  key        text primary key,
  value      jsonb not null default '{}'::jsonb,
  updated_by uuid references public.profiles (id) on delete set null,
  updated_at timestamptz not null default now()
);

alter table public.app_settings enable row level security;

drop policy if exists app_settings_admin on public.app_settings;
create policy app_settings_admin on public.app_settings
  for all to authenticated
  using (public.is_admin())
  with check (public.is_admin());

grant select, insert, update, delete on public.app_settings to authenticated;

-- ------------------------------------------------------------
-- 2) Clients: extra directory fields
-- ------------------------------------------------------------
alter table public.profiles add column if not exists client_code text;
alter table public.profiles add column if not exists notes text;

-- ------------------------------------------------------------
-- 3) Documents: direction, client link, uploader
-- ------------------------------------------------------------
alter table public.documents add column if not exists client_id uuid references public.profiles (id) on delete set null;
alter table public.documents add column if not exists direction text not null default 'to_client';
alter table public.documents add column if not exists uploaded_by uuid references public.profiles (id) on delete set null;

do $$ begin
  alter table public.documents
    add constraint documents_direction_chk check (direction in ('to_client', 'to_admin'));
exception when duplicate_object then null; end $$;

create index if not exists documents_client_idx
  on public.documents (client_id, created_at desc);

-- ------------------------------------------------------------
-- 4) Invoices: PDF / image attachment
-- ------------------------------------------------------------
alter table public.invoices add column if not exists attachment_path text;
alter table public.invoices add column if not exists attachment_name text;
alter table public.invoices add column if not exists attachment_mime text;
alter table public.invoices add column if not exists attachment_size bigint not null default 0;

-- ------------------------------------------------------------
-- 5) Tighten write permissions to the system administrator only
-- ------------------------------------------------------------
drop policy if exists profiles_admin_write on public.profiles;
create policy profiles_admin_write on public.profiles
  for all to authenticated
  using (public.is_admin())
  with check (public.is_admin());

drop policy if exists cases_staff_write on public.cases;
create policy cases_admin_write on public.cases
  for all to authenticated
  using (public.is_admin())
  with check (public.is_admin());

drop policy if exists case_parties_staff_write on public.case_parties;
create policy case_parties_admin_write on public.case_parties
  for all to authenticated
  using (public.is_admin())
  with check (public.is_admin());

drop policy if exists hearings_staff_write on public.hearings;
create policy hearings_admin_write on public.hearings
  for all to authenticated
  using (public.is_admin())
  with check (public.is_admin());

drop policy if exists consultations_update on public.consultations;
create policy consultations_admin_update on public.consultations
  for update to authenticated
  using (public.is_admin())
  with check (public.is_admin());

drop policy if exists invoices_staff_write on public.invoices;
drop policy if exists invoices_admin_write on public.invoices;
create policy invoices_admin_write on public.invoices
  for all to authenticated
  using (public.is_admin())
  with check (public.is_admin());

drop policy if exists payments_staff_write on public.payments;
drop policy if exists payments_admin_write on public.payments;
create policy payments_admin_write on public.payments
  for all to authenticated
  using (public.is_admin())
  with check (public.is_admin());

drop policy if exists archive_records_staff on public.archive_records;
create policy archive_records_admin on public.archive_records
  for all to authenticated
  using (public.is_admin())
  with check (public.is_admin());

drop policy if exists notifications_staff_insert on public.notifications;
create policy notifications_admin_insert on public.notifications
  for insert to authenticated
  with check (public.is_admin());

-- documents: clients may add/remove their own outgoing files only
drop policy if exists documents_update on public.documents;
create policy documents_update on public.documents
  for update to authenticated
  using (
    public.is_admin()
    or (owner_id = auth.uid() and direction = 'to_admin' and public.is_approved())
  )
  with check (
    public.is_admin()
    or (owner_id = auth.uid() and direction = 'to_admin' and public.is_approved())
  );

drop policy if exists documents_delete on public.documents;
create policy documents_delete on public.documents
  for delete to authenticated
  using (
    public.is_admin()
    or (owner_id = auth.uid() and direction = 'to_admin' and public.is_approved())
  );

-- ------------------------------------------------------------
-- 6) Admin creates an approved client account in one step
-- ------------------------------------------------------------
create or replace function public.admin_create_client(
  p_full_name text,
  p_username  text,
  p_phone     text,
  p_password  text
)
returns jsonb
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
  v_result jsonb;
  v_id uuid;
begin
  if not public.is_admin() then
    raise exception 'NOT_ADMIN' using errcode = 'P0001';
  end if;

  v_result := public.register_user(p_username, p_phone, p_password);
  v_id := (v_result ->> 'user_id')::uuid;

  update public.profiles
     set full_name = coalesce(nullif(btrim(p_full_name), ''), username, full_name),
         role = 'client',
         status = 'approved',
         decided_by = auth.uid(),
         decided_at = now()
   where id = v_id;

  insert into public.activity_log (actor_id, action, entity_type, entity_id, details)
  values (auth.uid(), 'client_created', 'profile', v_id,
          jsonb_build_object('username', p_username, 'phone', p_phone));

  return jsonb_build_object('ok', true, 'user_id', v_id);
end;
$$;

revoke all on function public.admin_create_client(text, text, text, text) from public, anon;
grant execute on function public.admin_create_client(text, text, text, text) to authenticated;

-- ------------------------------------------------------------
-- 7) Admin updates a client profile
-- ------------------------------------------------------------
create or replace function public.admin_update_client(
  p_target    uuid,
  p_full_name text default null,
  p_username  text default null,
  p_phone     text default null,
  p_client_code text default null,
  p_notes     text default null
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_username text := nullif(btrim(coalesce(p_username, '')), '');
  v_phone    text := nullif(regexp_replace(btrim(coalesce(p_phone, '')), '[^0-9+]', '', 'g'), '');
begin
  if not public.is_admin() then
    raise exception 'NOT_ADMIN' using errcode = 'P0001';
  end if;

  if v_username is not null and exists (
    select 1 from public.profiles where id <> p_target and lower(username) = lower(v_username)
  ) then
    raise exception 'USERNAME_TAKEN' using errcode = 'P0001';
  end if;

  if v_phone is not null and exists (
    select 1 from public.profiles where id <> p_target and phone = v_phone
  ) then
    raise exception 'PHONE_TAKEN' using errcode = 'P0001';
  end if;

  update public.profiles
     set full_name = coalesce(nullif(btrim(p_full_name), ''), full_name),
         username = coalesce(v_username, username),
         phone = coalesce(v_phone, phone),
         client_code = coalesce(nullif(btrim(p_client_code), ''), client_code),
         notes = coalesce(nullif(btrim(p_notes), ''), notes),
         updated_at = now()
   where id = p_target and role <> 'admin';

  if not found then
    raise exception 'USER_NOT_FOUND' using errcode = 'P0001';
  end if;

  return jsonb_build_object('ok', true);
exception when unique_violation then
  raise exception 'IDENTIFIER_TAKEN' using errcode = 'P0001';
end;
$$;

revoke all on function public.admin_update_client(uuid, text, text, text, text, text) from public, anon;
grant execute on function public.admin_update_client(uuid, text, text, text, text, text) to authenticated;

-- ------------------------------------------------------------
-- 8) Record a payment + notify the client (admin only)
-- ------------------------------------------------------------
create or replace function public.record_payment(
  p_invoice_id uuid,
  p_amount     numeric,
  p_method     text default 'cash',
  p_reference  text default null
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_invoice public.invoices;
  v_paid numeric(12,2);
  v_remaining numeric(12,2);
  v_status public.invoice_status;
  v_phone text;
begin
  if not public.is_admin() then
    raise exception 'NOT_ADMIN' using errcode = 'P0001';
  end if;
  if p_amount is null or p_amount <= 0 then
    raise exception 'INVALID_AMOUNT' using errcode = 'P0001';
  end if;

  select * into v_invoice from public.invoices where id = p_invoice_id for update;
  if v_invoice is null then
    raise exception 'INVOICE_NOT_FOUND' using errcode = 'P0001';
  end if;

  insert into public.payments (invoice_id, amount, method, reference, recorded_by)
  values (p_invoice_id, p_amount, coalesce(nullif(btrim(p_method), ''), 'cash'), p_reference, auth.uid());

  v_paid := coalesce(v_invoice.paid_amount, 0) + p_amount;
  if v_paid >= v_invoice.total_amount then
    v_status := 'paid';
  elsif v_paid > 0 then
    v_status := 'partial';
  else
    v_status := 'unpaid';
  end if;

  update public.invoices
     set paid_amount = v_paid,
         status = v_status,
         updated_at = now()
   where id = p_invoice_id;

  v_remaining := greatest(v_invoice.total_amount - v_paid, 0);

  insert into public.notifications (user_id, title, body, kind, data)
  values (
    v_invoice.client_id,
    'تم تسجيل دفعة جديدة',
    'تم تسجيل دفعة بمبلغ ' || p_amount::text || ' والمبلغ المتبقي ' || v_remaining::text,
    'payment',
    jsonb_build_object('invoice_id', p_invoice_id, 'amount', p_amount, 'remaining', v_remaining)
  );

  select phone into v_phone from public.profiles where id = v_invoice.client_id;

  insert into public.activity_log (actor_id, action, entity_type, entity_id, details)
  values (auth.uid(), 'payment_recorded', 'invoice', p_invoice_id,
          jsonb_build_object('amount', p_amount, 'remaining', v_remaining));

  return jsonb_build_object(
    'ok', true,
    'paid', v_paid,
    'remaining', v_remaining,
    'status', v_status,
    'client_id', v_invoice.client_id,
    'client_phone', v_phone
  );
end;
$$;

revoke all on function public.record_payment(uuid, numeric, text, text) from public, anon;
grant execute on function public.record_payment(uuid, numeric, text, text) to authenticated;

-- ------------------------------------------------------------
-- 9) Admin deletes a client only when no records block it
-- ------------------------------------------------------------
create or replace function public.admin_delete_client(p_target uuid)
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
  values (auth.uid(), 'client_deleted', 'profile', p_target, '{}'::jsonb);

  return jsonb_build_object('ok', true);
end;
$$;

revoke all on function public.admin_delete_client(uuid) from public, anon;
grant execute on function public.admin_delete_client(uuid) to authenticated;

-- ------------------------------------------------------------
-- 10) Storage: allow the administrator to write into a client folder
--     (already true via is_staff(); keep read rules unchanged)
-- ------------------------------------------------------------
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values (
  'documents', 'documents', false, 52428800,
  array['application/pdf', 'image/png', 'image/jpeg', 'application/msword',
        'application/vnd.openxmlformats-officedocument.wordprocessingml.document']
)
on conflict (id) do nothing;
