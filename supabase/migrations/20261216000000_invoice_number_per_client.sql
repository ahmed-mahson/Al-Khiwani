-- ============================================================
--  Al-Khiwani Office — invoice numbers restart at 1 for each client
--  Apply after 20261215000000_admin_client_short_password.sql
-- ============================================================

-- The old rule required the invoice number to be unique across the whole
-- office. Numbers are now sequential per client, so uniqueness is per client.
alter table public.invoices
  drop constraint if exists invoices_invoice_number_key;

create unique index if not exists invoices_client_number_uidx
  on public.invoices (client_id, invoice_number);

notify pgrst, 'reload schema';
