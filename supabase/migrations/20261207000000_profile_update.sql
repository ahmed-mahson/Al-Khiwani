-- Profile self-update (username/phone/full_name)
create or replace function public.update_my_profile(
  p_full_name text default null,
  p_username  text default null,
  p_phone     text default null
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
  v_username text := nullif(btrim(coalesce(p_username,'')),'');
  v_phone text := nullif(regexp_replace(btrim(coalesce(p_phone,'')), '[^0-9+]', '', 'g'),'');
  v_name text := nullif(btrim(coalesce(p_full_name,'')),'');
begin
  if v_uid is null then
    raise exception 'NOT_AUTHENTICATED' using errcode='P0001';
  end if;
  if v_username is not null then
    if length(v_username) < 3 or length(v_username) > 40 then
      raise exception 'USERNAME_INVALID' using errcode='P0001';
    end if;
    if v_username ~ '^[0-9+ ]+$' then
      raise exception 'USERNAME_NUMERIC' using errcode='P0001';
    end if;
    if exists (select 1 from public.profiles where id <> v_uid and username is not null and lower(username)=lower(v_username)) then
      raise exception 'USERNAME_TAKEN' using errcode='P0001';
    end if;
  end if;
  if v_phone is not null then
    if v_phone !~ '^\+?[0-9]{7,15}$' then
      raise exception 'PHONE_INVALID' using errcode='P0001';
    end if;
    if exists (select 1 from public.profiles where id <> v_uid and phone = v_phone) then
      raise exception 'PHONE_TAKEN' using errcode='P0001';
    end if;
  end if;

  update public.profiles
     set full_name = coalesce(v_name, full_name),
         username  = coalesce(v_username, username),
         phone     = coalesce(v_phone, phone),
         updated_at = now()
   where id = v_uid;

  return jsonb_build_object('ok', true);
exception when unique_violation then
  raise exception 'IDENTIFIER_TAKEN' using errcode='P0001';
end;
$$;

revoke all on function public.update_my_profile(text,text,text) from public, anon;
grant execute on function public.update_my_profile(text,text,text) to authenticated;
