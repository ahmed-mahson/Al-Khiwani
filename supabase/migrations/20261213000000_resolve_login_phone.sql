-- ============================================================
--  Al-Khiwani Office — accept a phone number in any common format
--  when resolving the login account
--  Apply after 20261212000000_staff_permissions.sql
-- ============================================================

create or replace function public.resolve_login(p_identifier text)
returns text
language sql
stable
security definer
set search_path = public
as $$
  with input as (
    select
      lower(btrim(coalesce(p_identifier, ''))) as raw,
      regexp_replace(btrim(coalesce(p_identifier, '')), '[^0-9]', '', 'g') as digits
  )
  select u.email
  from public.profiles p
  join auth.users u on u.id = p.id
  cross join input i
  where u.deleted_at is null
    and (
      (p.username is not null and lower(p.username) = i.raw)
      or (
        p.phone is not null
        and length(i.digits) >= 7
        and (
          regexp_replace(p.phone, '[^0-9]', '', 'g') = i.digits
          or regexp_replace(p.phone, '[^0-9]', '', 'g') like '%' || i.digits
          or i.digits like '%' || regexp_replace(p.phone, '[^0-9]', '', 'g')
        )
      )
    )
  order by
    case when p.username is not null and lower(p.username) = i.raw then 0 else 1 end,
    length(regexp_replace(coalesce(p.phone, ''), '[^0-9]', '', 'g'))
  limit 1;
$$;

grant execute on function public.resolve_login(text) to anon, authenticated;
