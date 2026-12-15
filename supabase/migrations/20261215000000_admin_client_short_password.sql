-- ============================================================
--  Al-Khiwani Office — admin-created client accounts may use a
--  short password chosen by the administrator (public sign-up
--  keeps the 6 character minimum)
--  Apply after 20261213000000_resolve_login_phone.sql
-- ============================================================

-- Private helper with a configurable minimum password length.
create or replace function public._register_user(
  p_username     text,
  p_phone        text,
  p_password     text,
  p_min_password int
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

  if v_username ~ '^[0-9+ ]+$' then
    raise exception 'USERNAME_NUMERIC' using errcode = 'P0001';
  end if;

  if v_phone !~ '^\+?[0-9]{7,15}$' then
    raise exception 'PHONE_INVALID' using errcode = 'P0001';
  end if;

  if length(coalesce(p_password, '')) < greatest(coalesce(p_min_password, 6), 1) then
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

revoke all on function public._register_user(text, text, text, int) from public, anon, authenticated;

-- Public sign-up keeps the 6 character minimum.
create or replace function public.register_user(
  p_username text,
  p_phone    text,
  p_password text
)
returns jsonb
language sql
security definer
set search_path = public, extensions
as $$
  select public._register_user(p_username, p_phone, p_password, 6);
$$;

revoke all on function public.register_user(text, text, text) from public;
grant execute on function public.register_user(text, text, text) to anon, authenticated;

-- The administrator may pick a 4 character password for a client account.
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

  v_result := public._register_user(p_username, p_phone, p_password, 4);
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

notify pgrst, 'reload schema';
