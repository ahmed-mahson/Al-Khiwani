-- ============================================================
--  Al-Khiwani Office — Supabase database schema
--  Project: tkppgneehnkxtbofonhd
--  Apply with: supabase db push  OR  paste in SQL Editor
-- ============================================================

create extension if not exists pgcrypto;

-- ------------------------------------------------------------
-- Enumerations
-- ------------------------------------------------------------
do $$ begin
  create type public.user_role as enum ('client', 'lawyer', 'assistant', 'admin');
exception when duplicate_object then null; end $$;

do $$ begin
  create type public.case_type as enum ('commercial', 'civil', 'criminal', 'family', 'labor', 'administrative', 'other');
exception when duplicate_object then null; end $$;

do $$ begin
  create type public.case_status as enum ('active', 'pending', 'on_hold', 'closed', 'appealed', 'archived');
exception when duplicate_object then null; end $$;

do $$ begin
  create type public.hearing_status as enum ('scheduled', 'completed', 'postponed', 'cancelled');
exception when duplicate_object then null; end $$;

do $$ begin
  create type public.document_category as enum ('power_of_attorney', 'contract', 'memo', 'notice', 'judgment', 'evidence', 'invoice', 'other');
exception when duplicate_object then null; end $$;

do $$ begin
  create type public.consultation_mode as enum ('in_person', 'video', 'written');
exception when duplicate_object then null; end $$;

do $$ begin
  create type public.consultation_status as enum ('requested', 'confirmed', 'completed', 'cancelled');
exception when duplicate_object then null; end $$;

do $$ begin
  create type public.invoice_status as enum ('unpaid', 'partial', 'paid', 'overdue', 'cancelled');
exception when duplicate_object then null; end $$;

-- ------------------------------------------------------------
-- Profiles (extends auth.users)
-- ------------------------------------------------------------
create table if not exists public.profiles (
  id          uuid primary key references auth.users (id) on delete cascade,
  full_name   text not null default '',
  phone       text,
  email       text,
  national_id text,
  address     text,
  role        public.user_role not null default 'client',
  avatar_url  text,
  created_at  timestamptz not null default now(),
  updated_at  timestamptz not null default now()
);

-- ------------------------------------------------------------
-- Cases / parties / hearings
-- ------------------------------------------------------------
create table if not exists public.cases (
  id              uuid primary key default gen_random_uuid(),
  case_number     text not null unique,
  title           text not null,
  description     text,
  case_type       public.case_type not null default 'other',
  status          public.case_status not null default 'active',
  court           text,
  judge           text,
  client_id       uuid not null references public.profiles (id) on delete cascade,
  lead_lawyer_id  uuid references public.profiles (id) on delete set null,
  opened_at       date not null default current_date,
  closed_at       date,
  next_hearing_at timestamptz,
  progress        smallint not null default 0 check (progress between 0 and 100),
  created_by      uuid references public.profiles (id) on delete set null,
  created_at      timestamptz not null default now(),
  updated_at      timestamptz not null default now()
);

create index if not exists cases_client_idx on public.cases (client_id, created_at desc);
create index if not exists cases_status_idx on public.cases (status);
create index if not exists cases_number_idx on public.cases (case_number);

create table if not exists public.case_parties (
  id         uuid primary key default gen_random_uuid(),
  case_id    uuid not null references public.cases (id) on delete cascade,
  name       text not null,
  party_role text not null default 'other',
  phone      text,
  notes      text,
  created_at timestamptz not null default now()
);

create index if not exists case_parties_case_idx on public.case_parties (case_id);

create table if not exists public.hearings (
  id           uuid primary key default gen_random_uuid(),
  case_id      uuid not null references public.cases (id) on delete cascade,
  scheduled_at timestamptz not null,
  courtroom    text,
  judge        text,
  purpose      text,
  status       public.hearing_status not null default 'scheduled',
  outcome      text,
  next_steps   text,
  created_at   timestamptz not null default now(),
  updated_at   timestamptz not null default now()
);

create index if not exists hearings_case_idx on public.hearings (case_id, scheduled_at);
create index if not exists hearings_date_idx on public.hearings (scheduled_at);

-- ------------------------------------------------------------
-- Documents, versions, events (archiving)
-- ------------------------------------------------------------
create table if not exists public.documents (
  id             uuid primary key default gen_random_uuid(),
  case_id        uuid references public.cases (id) on delete set null,
  owner_id       uuid not null references public.profiles (id) on delete cascade,
  title          text not null,
  category       public.document_category not null default 'other',
  description    text,
  storage_path   text,
  file_name      text,
  mime_type      text,
  size_bytes     bigint not null default 0,
  sha256         text,
  version        integer not null default 1,
  is_archived    boolean not null default false,
  archived_at    timestamptz,
  archive_reason text,
  created_by     uuid references public.profiles (id) on delete set null,
  created_at     timestamptz not null default now(),
  updated_at     timestamptz not null default now()
);

create index if not exists documents_owner_idx on public.documents (owner_id, created_at desc);
create index if not exists documents_case_idx on public.documents (case_id);
create index if not exists documents_archive_idx on public.documents (is_archived, archived_at desc);

create table if not exists public.document_versions (
  id           uuid primary key default gen_random_uuid(),
  document_id  uuid not null references public.documents (id) on delete cascade,
  version      integer not null,
  storage_path text not null,
  file_name    text,
  size_bytes   bigint not null default 0,
  sha256       text,
  uploaded_by  uuid references public.profiles (id) on delete set null,
  created_at   timestamptz not null default now(),
  unique (document_id, version)
);

create index if not exists document_versions_doc_idx on public.document_versions (document_id, version desc);

create table if not exists public.document_events (
  id          uuid primary key default gen_random_uuid(),
  document_id uuid not null references public.documents (id) on delete cascade,
  action      text not null check (action in ('uploaded', 'viewed', 'downloaded', 'archived', 'restored', 'deleted')),
  actor_id    uuid references public.profiles (id) on delete set null,
  metadata    jsonb not null default '{}'::jsonb,
  created_at  timestamptz not null default now()
);

create index if not exists document_events_doc_idx on public.document_events (document_id, created_at desc);

create table if not exists public.archive_records (
  id          uuid primary key default gen_random_uuid(),
  entity_type text not null check (entity_type in ('case', 'document', 'consultation', 'invoice')),
  entity_id   uuid not null,
  snapshot    jsonb not null,
  reason      text,
  archived_by uuid references public.profiles (id) on delete set null,
  archived_at timestamptz not null default now(),
  restored_by uuid references public.profiles (id) on delete set null,
  restored_at timestamptz
);

create index if not exists archive_records_entity_idx on public.archive_records (entity_type, entity_id);

-- ------------------------------------------------------------
-- Consultations / billing
-- ------------------------------------------------------------
create table if not exists public.consultations (
  id               uuid primary key default gen_random_uuid(),
  client_id        uuid not null references public.profiles (id) on delete cascade,
  lawyer_id        uuid references public.profiles (id) on delete set null,
  mode             public.consultation_mode not null default 'in_person',
  status           public.consultation_status not null default 'requested',
  subject          text not null,
  details          text,
  scheduled_at     timestamptz,
  duration_minutes integer not null default 30 check (duration_minutes > 0),
  fee              numeric(12, 2) not null default 0,
  location         text,
  meeting_url      text,
  created_at       timestamptz not null default now(),
  updated_at       timestamptz not null default now()
);

create index if not exists consultations_client_idx on public.consultations (client_id, scheduled_at desc);

create table if not exists public.invoices (
  id             uuid primary key default gen_random_uuid(),
  invoice_number text not null unique,
  case_id        uuid references public.cases (id) on delete set null,
  client_id      uuid not null references public.profiles (id) on delete cascade,
  issue_date     date not null default current_date,
  due_date       date,
  total_amount   numeric(12, 2) not null default 0,
  paid_amount    numeric(12, 2) not null default 0,
  status         public.invoice_status not null default 'unpaid',
  notes          text,
  created_at     timestamptz not null default now(),
  updated_at     timestamptz not null default now()
);

create index if not exists invoices_client_idx on public.invoices (client_id, issue_date desc);

create table if not exists public.payments (
  id           uuid primary key default gen_random_uuid(),
  invoice_id   uuid not null references public.invoices (id) on delete cascade,
  amount       numeric(12, 2) not null check (amount > 0),
  method       text not null default 'cash',
  reference    text,
  paid_at      timestamptz not null default now(),
  recorded_by  uuid references public.profiles (id) on delete set null,
  created_at   timestamptz not null default now()
);

create index if not exists payments_invoice_idx on public.payments (invoice_id, paid_at desc);

-- ------------------------------------------------------------
-- Notifications / audit log
-- ------------------------------------------------------------
create table if not exists public.notifications (
  id         uuid primary key default gen_random_uuid(),
  user_id    uuid not null references public.profiles (id) on delete cascade,
  title      text not null,
  body       text,
  kind       text not null default 'general',
  data       jsonb not null default '{}'::jsonb,
  is_read    boolean not null default false,
  created_at timestamptz not null default now()
);

create index if not exists notifications_user_idx on public.notifications (user_id, created_at desc);

create table if not exists public.activity_log (
  id          uuid primary key default gen_random_uuid(),
  actor_id    uuid references public.profiles (id) on delete set null,
  action      text not null,
  entity_type text,
  entity_id   uuid,
  details     jsonb not null default '{}'::jsonb,
  created_at  timestamptz not null default now()
);

create index if not exists activity_log_created_idx on public.activity_log (created_at desc);

-- ------------------------------------------------------------
-- Helper functions
-- ------------------------------------------------------------
create or replace function public.touch_updated_at()
returns trigger
language plpgsql
as $$
begin
  new.updated_at = now();
  return new;
end;
$$;

create or replace function public.is_staff()
returns boolean
language sql
stable
security definer
set search_path = public
as $$
  select coalesce(
    (select role in ('lawyer', 'assistant', 'admin') from public.profiles where id = auth.uid()),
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
        d.owner_id = auth.uid()
        or public.is_staff()
        or (d.case_id is not null and exists (
          select 1 from public.cases c
          where c.id = d.case_id and c.client_id = auth.uid()
        ))
      )
  );
$$;

-- Create a profile automatically for every new auth user.
create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  insert into public.profiles (id, full_name, email)
  values (
    new.id,
    coalesce(new.raw_user_meta_data ->> 'full_name', ''),
    new.email
  )
  on conflict (id) do nothing;
  return new;
end;
$$;

drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created
  after insert on auth.users
  for each row execute function public.handle_new_user();

-- Backfill profiles for users created before this migration was applied.
insert into public.profiles (id, full_name, email)
select
  u.id,
  coalesce(u.raw_user_meta_data ->> 'full_name', ''),
  u.email
from auth.users u
on conflict (id) do nothing;

-- ------------------------------------------------------------
-- Archive / restore functions
-- ------------------------------------------------------------
create or replace function public.archive_case(p_case_id uuid, p_reason text default null)
returns uuid
language plpgsql
security definer
set search_path = public
as $$
declare
  v_id uuid;
begin
  if not public.is_staff() then
    raise exception 'not authorized';
  end if;

  insert into public.archive_records (entity_type, entity_id, snapshot, reason, archived_by)
  select 'case', c.id, to_jsonb(c), p_reason, auth.uid()
  from public.cases c
  where c.id = p_case_id
  returning id into v_id;

  if v_id is null then
    raise exception 'case not found';
  end if;

  update public.cases
     set status = 'archived', updated_at = now()
   where id = p_case_id;

  return v_id;
end;
$$;

create or replace function public.archive_document(p_document_id uuid, p_reason text default null)
returns uuid
language plpgsql
security definer
set search_path = public
as $$
declare
  v_id uuid;
begin
  if not public.is_staff() and not exists (
    select 1 from public.documents d where d.id = p_document_id and d.owner_id = auth.uid()
  ) then
    raise exception 'not authorized';
  end if;

  insert into public.archive_records (entity_type, entity_id, snapshot, reason, archived_by)
  select 'document', d.id, to_jsonb(d), p_reason, auth.uid()
  from public.documents d
  where d.id = p_document_id
  returning id into v_id;

  if v_id is null then
    raise exception 'document not found';
  end if;

  update public.documents
     set is_archived = true, archived_at = now(), archive_reason = p_reason, updated_at = now()
   where id = p_document_id;

  return v_id;
end;
$$;

create or replace function public.restore_archive(p_archive_id uuid)
returns void
language plpgsql
security definer
set search_path = public
as $$
declare
  v record;
begin
  if not public.is_staff() then
    raise exception 'not authorized';
  end if;

  select * into v from public.archive_records where id = p_archive_id;
  if v is null then
    raise exception 'archive record not found';
  end if;

  if v.entity_type = 'case' then
    update public.cases set status = 'active', updated_at = now() where id = v.entity_id;
  elsif v.entity_type = 'document' then
    update public.documents
       set is_archived = false, archived_at = null, archive_reason = null, updated_at = now()
     where id = v.entity_id;
  end if;

  update public.archive_records
     set restored_by = auth.uid(), restored_at = now()
   where id = p_archive_id;
end;
$$;

-- ------------------------------------------------------------
-- updated_at triggers
-- ------------------------------------------------------------
do $$
declare
  t text;
begin
  foreach t in array array['profiles', 'cases', 'hearings', 'documents', 'consultations', 'invoices']
  loop
    execute format('drop trigger if exists trg_%I_updated on public.%I', t, t);
    execute format(
      'create trigger trg_%I_updated before update on public.%I for each row execute function public.touch_updated_at()',
      t, t
    );
  end loop;
end $$;

-- ------------------------------------------------------------
-- Row Level Security
-- ------------------------------------------------------------
alter table public.profiles        enable row level security;
alter table public.cases           enable row level security;
alter table public.case_parties    enable row level security;
alter table public.hearings        enable row level security;
alter table public.documents       enable row level security;
alter table public.document_versions enable row level security;
alter table public.document_events enable row level security;
alter table public.archive_records enable row level security;
alter table public.consultations   enable row level security;
alter table public.invoices        enable row level security;
alter table public.payments        enable row level security;
alter table public.notifications   enable row level security;
alter table public.activity_log    enable row level security;

-- profiles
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
  using (client_id = auth.uid() or public.is_staff());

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
    where c.id = case_id and (c.client_id = auth.uid() or public.is_staff())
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
    where c.id = case_id and (c.client_id = auth.uid() or public.is_staff())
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
    owner_id = auth.uid()
    or public.is_staff()
    or (case_id is not null and exists (
      select 1 from public.cases c
      where c.id = case_id and c.client_id = auth.uid()
    ))
  );

drop policy if exists documents_insert on public.documents;
create policy documents_insert on public.documents
  for insert to authenticated
  with check (
    owner_id = auth.uid()
    or public.is_staff()
  );

drop policy if exists documents_update on public.documents;
create policy documents_update on public.documents
  for update to authenticated
  using (owner_id = auth.uid() or public.is_staff())
  with check (owner_id = auth.uid() or public.is_staff());

drop policy if exists documents_delete on public.documents;
create policy documents_delete on public.documents
  for delete to authenticated
  using (owner_id = auth.uid() or public.is_staff());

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
  using (client_id = auth.uid() or lawyer_id = auth.uid() or public.is_staff());

drop policy if exists consultations_insert on public.consultations;
create policy consultations_insert on public.consultations
  for insert to authenticated
  with check (client_id = auth.uid() or public.is_staff());

drop policy if exists consultations_update on public.consultations;
create policy consultations_update on public.consultations
  for update to authenticated
  using (public.is_staff() or lawyer_id = auth.uid())
  with check (public.is_staff() or lawyer_id = auth.uid());

-- invoices
drop policy if exists invoices_select on public.invoices;
create policy invoices_select on public.invoices
  for select to authenticated
  using (client_id = auth.uid() or public.is_staff());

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
    where i.id = invoice_id and (i.client_id = auth.uid() or public.is_staff())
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
-- Grants (RLS still applies)
-- ------------------------------------------------------------
grant usage on schema public to anon, authenticated;

grant select, insert, update, delete on all tables in schema public to authenticated;
grant select on all tables in schema public to anon;

-- Clients may edit their own profile fields, but never their role.
revoke update on public.profiles from authenticated;
grant update (full_name, phone, national_id, address, avatar_url, updated_at)
  on public.profiles to authenticated;

grant execute on all functions in schema public to authenticated;

revoke execute on function public.archive_case(uuid, text) from anon;
revoke execute on function public.archive_document(uuid, text) from anon;
revoke execute on function public.restore_archive(uuid) from anon;

-- ------------------------------------------------------------
-- Storage bucket for documents (archiving)
-- ------------------------------------------------------------
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values (
  'documents',
  'documents',
  false,
  52428800,
  array['application/pdf', 'image/png', 'image/jpeg', 'application/msword',
        'application/vnd.openxmlformats-officedocument.wordprocessingml.document']
)
on conflict (id) do nothing;

drop policy if exists alkhiwani_docs_read on storage.objects;
create policy alkhiwani_docs_read on storage.objects
  for select to authenticated
  using (
    bucket_id = 'documents'
    and ((storage.foldername(name))[1] = auth.uid()::text or public.is_staff())
  );

drop policy if exists alkhiwani_docs_insert on storage.objects;
create policy alkhiwani_docs_insert on storage.objects
  for insert to authenticated
  with check (
    bucket_id = 'documents'
    and ((storage.foldername(name))[1] = auth.uid()::text or public.is_staff())
  );

drop policy if exists alkhiwani_docs_update on storage.objects;
create policy alkhiwani_docs_update on storage.objects
  for update to authenticated
  using (
    bucket_id = 'documents'
    and ((storage.foldername(name))[1] = auth.uid()::text or public.is_staff())
  )
  with check (
    bucket_id = 'documents'
    and ((storage.foldername(name))[1] = auth.uid()::text or public.is_staff())
  );

drop policy if exists alkhiwani_docs_delete on storage.objects;
create policy alkhiwani_docs_delete on storage.objects
  for delete to authenticated
  using (
    bucket_id = 'documents'
    and ((storage.foldername(name))[1] = auth.uid()::text or public.is_staff())
  );
