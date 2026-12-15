-- ============================================================
--  Al-Khiwani Office — unified invoice / payment notification text
--  Apply after 20261213000000_resolve_login_phone.sql
-- ============================================================

create or replace function public.notify_invoice_change()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  v_remaining numeric;
begin
  v_remaining := greatest(coalesce(new.total_amount, 0) - coalesce(new.paid_amount, 0), 0);

  if tg_op = 'INSERT' then
    insert into public.notifications (user_id, title, body, kind, data)
    values (
      new.client_id,
      'فاتورة جديدة من المكتب',
      'تم قيد مبلغ ' || new.total_amount::text || ' عليكم' ||
        case when coalesce(new.paid_amount, 0) > 0
             then ' وتم قيد مبلغ ' || new.paid_amount::text || ' لكم في حسابكم'
             else '' end ||
        ' والمتبقي عندكم ' || v_remaining::text,
      'invoice',
      jsonb_build_object('invoice_id', new.id, 'total', new.total_amount, 'paid', new.paid_amount, 'remaining', v_remaining)
    );
  elsif tg_op = 'UPDATE' then
    if new.total_amount is distinct from old.total_amount
       or new.paid_amount is distinct from old.paid_amount
       or new.status is distinct from old.status then
      insert into public.notifications (user_id, title, body, kind, data)
      values (
        new.client_id,
        'تحديث على فاتورتك',
        'تم تحديث الفاتورة رقم ' || new.invoice_number || ': تم قيد مبلغ ' || new.total_amount::text || ' عليكم' ||
          case when coalesce(new.paid_amount, 0) > 0
               then ' وتم قيد مبلغ ' || new.paid_amount::text || ' لكم في حسابكم'
               else '' end ||
          ' والمتبقي عندكم ' || v_remaining::text,
        'invoice',
        jsonb_build_object('invoice_id', new.id, 'total', new.total_amount, 'paid', new.paid_amount, 'remaining', v_remaining)
      );
    end if;
  end if;
  return new;
end;
$$;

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
    'تم قيد دفعة جديدة',
    'تم قيد مبلغ ' || p_amount::text || ' لكم في حسابكم والمتبقي عندكم ' || v_remaining::text,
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

notify pgrst, 'reload schema';
