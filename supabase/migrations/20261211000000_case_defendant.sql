-- ============================================================
--  Al-Khiwani Office — plaintiff / defendant names on cases
--  (used in the client SMS messages)
--  Apply after 20261210000000_finance_sync.sql
-- ============================================================

alter table public.cases
  add column if not exists plaintiff text,
  add column if not exists defendant text;

notify pgrst, 'reload schema';
