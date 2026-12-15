-- ============================================================
--  Al-Khiwani Office — staff accounts with per-window permissions
--  Apply after 20261211000000_case_defendant.sql
-- ============================================================

-- ------------------------------------------------------------
-- 1) Permissions column + helper
-- ------------------------------------------------------------
alter table public.profiles
  add column if not exists permissions jsonb not null default '{}'::jsonb;

create or replace function public.has_permission(p_key text)
returns boolean
language sql
stable
security definer
set search_path = public
as $$
  select coalesce((
    select status = 'approved' and (
      role = 'admin'
      or coalesce((permissions ->> 'admin')::boolean, false)
      or coalesce((permissions ->> p_key)::boolean, false)
    )
    from public.profiles
    where id = auth.uid()
  ), false);
$$;

grant execute on function public.has_permission(text) to authenticated;

-- A fully trusted assistant behaves like the administrator everywhere.
create or replace function public.is_admin()
returns boolean
language sql
stable
security definer
set search_path = public
as $$
  select coalesce((
    select status = 'approved' and (
      role = 'admin'
      or coalesce((permissions ->> 'admin')::boolean, false)
    )
    from public.profiles
    where id = auth.uid()
  ), false);
$$;

-- ------------------------------------------------------------
-- 2) Window-level write policies
-- ------------------------------------------------------------
drop policy if exists cases_admin_write on public.cases;
create policy cases_admin_write on public.cases
  for all to authenticated
  using (public.has_permission('cases'))
  with check (public.has_permission('cases'));

drop policy if exists hearings_admin_write on public.hearings;
create policy hearings_admin_write on public.hearings
  for all to authenticated
  using (public.has_permission('cases'))
  with check (public.has_permission('cases'));

drop policy if exists invoices_admin_write on public.invoices;
create policy invoices_admin_write on public.invoices
  for all to authenticated
  using (public.has_permission('finance'))
  with check (public.has_permission('finance'));

drop policy if exists payments_admin_write on public.payments;
create policy payments_admin_write on public.payments
  for all to authenticated
  using (public.has_permission('finance'))
  with check (public.has_permission('finance'));

drop policy if exists archive_records_admin on public.archive_records;
create policy archive_records_admin on public.archive_records
  for all to authenticated
  using (public.has_permission('archive'))
  with check (public.has_permission('archive'));

drop policy if exists consultations_admin_update on public.consultations;
create policy consultations_admin_update on public.consultations
  for update to authenticated
  using (public.has_permission('consultations'))
  with check (public.has_permission('consultations'));

drop policy if exists app_settings_admin on public.app_settings;
create policy app_settings_admin on public.app_settings
  for all to authenticated
  using (public.has_permission('settings'))
  with check (public.has_permission('settings'));

-- ------------------------------------------------------------
-- 3) Key RPCs honour the matching permission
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
  if not public.has_permission('finance') then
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

create or replace function public.reply_consultation(
  p_consultation_id uuid,
  p_reply           text
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_consultation public.consultations;
  v_admin_name   text;
begin
  if not public.has_permission('consultations') then
    raise exception 'NOT_ADMIN' using errcode = 'P0001';
  end if;
  if p_reply is null or btrim(p_reply) = '' then
    raise exception 'REPLY_REQUIRED' using errcode = 'P0001';
  end if;

  select * into v_consultation
    from public.consultations
   where id = p_consultation_id
   for update;

  if v_consultation is null then
    raise exception 'CONSULTATION_NOT_FOUND' using errcode = 'P0001';
  end if;

  select coalesce(nullif(btrim(full_name), ''), 'مدير النظام')
    into v_admin_name
    from public.profiles
   where id = auth.uid();

  update public.consultations
     set reply = btrim(p_reply),
         replied_at = now(),
         replied_by = auth.uid(),
         status = case when status = 'requested' then 'confirmed'::public.consultation_status else status end,
         updated_at = now()
   where id = p_consultation_id;

  insert into public.notifications (user_id, title, body, kind, data)
  values (
    v_consultation.client_id,
    'رد جديد على استشارتك',
    coalesce(v_admin_name, 'مدير النظام') || ' رد على استشارتك: ' || v_consultation.subject,
    'consultation_reply',
    jsonb_build_object(
      'consultation_id', p_consultation_id,
      'subject', v_consultation.subject,
      'reply', btrim(p_reply)
    )
  );

  insert into public.activity_log (actor_id, action, entity_type, entity_id, details)
  values (auth.uid(), 'consultation_replied', 'consultation', p_consultation_id, '{}'::jsonb);

  return jsonb_build_object('ok', true, 'consultation_id', p_consultation_id);
end;
$$;

revoke all on function public.reply_consultation(uuid, text) from public, anon;
grant execute on function public.reply_consultation(uuid, text) to authenticated;

-- ------------------------------------------------------------
-- 4) Administrator creates assistant / lawyer accounts
-- ------------------------------------------------------------
create or replace function public.admin_create_staff(
  p_full_name text,
  p_username  text,
  p_phone     text,
  p_password  text,
  p_role      text default 'assistant'
)
returns jsonb
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
  v_result jsonb;
  v_id uuid;
  v_role public.user_role;
begin
  if not public.is_admin() then
    raise exception 'NOT_ADMIN' using errcode = 'P0001';
  end if;

  v_role := case when p_role in ('assistant', 'lawyer') then p_role::public.user_role else 'assistant'::public.user_role end;

  v_result := public.register_user(p_username, p_phone, p_password);
  v_id := (v_result ->> 'user_id')::uuid;

  update public.profiles
     set full_name = coalesce(nullif(btrim(p_full_name), ''), p_username),
         role = v_role,
         status = 'approved'
   where id = v_id;

  insert into public.activity_log (actor_id, action, entity_type, entity_id, details)
  values (auth.uid(), 'staff_created', 'profile', v_id, jsonb_build_object('role', v_role));

  return jsonb_build_object('ok', true, 'user_id', v_id);
end;
$$;

revoke all on function public.admin_create_staff(text, text, text, text, text) from public, anon;
grant execute on function public.admin_create_staff(text, text, text, text, text) to authenticated;

-- ------------------------------------------------------------
-- 5) Administrator grants or revokes window permissions
-- ------------------------------------------------------------
create or replace function public.admin_set_permissions(
  p_target      uuid,
  p_permissions jsonb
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
  if not exists (select 1 from public.profiles where id = p_target) then
    raise exception 'USER_NOT_FOUND' using errcode = 'P0001';
  end if;

  update public.profiles
     set permissions = coalesce(p_permissions, '{}'::jsonb),
         updated_at = now()
   where id = p_target;

  insert into public.activity_log (actor_id, action, entity_type, entity_id, details)
  values (auth.uid(), 'permissions_updated', 'profile', p_target, coalesce(p_permissions, '{}'::jsonb));

  return jsonb_build_object('ok', true, 'permissions', coalesce(p_permissions, '{}'::jsonb));
end;
$$;

revoke all on function public.admin_set_permissions(uuid, jsonb) from public, anon;
grant execute on function public.admin_set_permissions(uuid, jsonb) to authenticated;

notify pgrst, 'reload schema';
