-- ============================================================
--  Al-Khiwani Office — keep client accounts in sync with the
--  office account through notifications
--  Apply after 20261209000000_consultation_replies.sql
-- ============================================================

-- ------------------------------------------------------------
-- 1) Invoices created or changed by the office notify the client
-- ------------------------------------------------------------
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
      'أضاف المكتب فاتورة رقم ' || new.invoice_number ||
        ' بمبلغ ' || new.total_amount::text ||
        ' والمبلغ المتبقي ' || v_remaining::text,
      'invoice',
      jsonb_build_object('invoice_id', new.id, 'total', new.total_amount, 'remaining', v_remaining)
    );
  elsif tg_op = 'UPDATE' then
    if new.total_amount is distinct from old.total_amount
       or new.paid_amount is distinct from old.paid_amount
       or new.status is distinct from old.status then
      insert into public.notifications (user_id, title, body, kind, data)
      values (
        new.client_id,
        'تحديث على فاتورتك',
        'تم تحديث الفاتورة رقم ' || new.invoice_number ||
          '، المدفوع ' || new.paid_amount::text ||
          ' والمبلغ المتبقي ' || v_remaining::text,
        'invoice',
        jsonb_build_object('invoice_id', new.id, 'total', new.total_amount, 'remaining', v_remaining)
      );
    end if;
  end if;
  return new;
end;
$$;

drop trigger if exists invoices_notify_client on public.invoices;
create trigger invoices_notify_client
after insert or update on public.invoices
for each row execute function public.notify_invoice_change();

-- ------------------------------------------------------------
-- 2) Documents sent by the office notify the client
-- ------------------------------------------------------------
create or replace function public.notify_document_change()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  if new.client_id is not null and coalesce(new.direction, 'to_client') = 'to_client' then
    insert into public.notifications (user_id, title, body, kind, data)
    values (
      new.client_id,
      'مستند جديد من المكتب',
      'أضاف المكتب مستندًا جديدًا: ' || new.title,
      'document',
      jsonb_build_object('document_id', new.id, 'title', new.title)
    );
  end if;
  return new;
end;
$$;

drop trigger if exists documents_notify_client on public.documents;
create trigger documents_notify_client
after insert on public.documents
for each row execute function public.notify_document_change();

-- ------------------------------------------------------------
-- 3) Keep the API schema cache in sync
-- ------------------------------------------------------------
notify pgrst, 'reload schema';
