-- ============================================================
--  Al-Khiwani Office — seed the system administrator
--  Run this AFTER applying every migration in this folder.
--
--  The credentials are NOT stored in this repository. Set them
--  first in the same session, for example in the SQL editor:
--
--      select set_config('app.admin_username', 'admin', false);
--      select set_config('app.admin_password', '<password>', false);
--      select set_config('app.admin_phone',    '<phone>',    false);
--
--  Then run this script. It is idempotent: re-running it just
--  resets the administrator password and profile fields.
-- ============================================================

do $$
declare
  v_id       uuid;
  v_email    text := 'admin@alkhiwani.app';
  v_username text := coalesce(current_setting('app.admin_username', true), 'admin');
  v_password text := current_setting('app.admin_password', true);
  v_phone    text := current_setting('app.admin_phone', true);
begin
  if v_password is null or length(v_password) = 0 then
    raise exception 'Set app.admin_password first: select set_config(''app.admin_password'', ''<password>'', false);';
  end if;

  select id into v_id from auth.users where lower(email) = v_email;

  if v_id is null then
    v_id := gen_random_uuid();

    insert into auth.users (
      instance_id, id, aud, role, email, encrypted_password,
      email_confirmed_at, created_at, updated_at,
      raw_app_meta_data, raw_user_meta_data,
      confirmation_token, email_change, email_change_token_new, recovery_token
    ) values (
      '00000000-0000-0000-0000-000000000000', v_id, 'authenticated', 'authenticated',
      v_email, crypt(v_password, gen_salt('bf')),
      now(), now(), now(),
      '{"provider":"email","providers":["email"]}'::jsonb,
      '{"full_name":"المحامي.محمد الخيواني وشركاؤه"}'::jsonb,
      '', '', '', ''
    );

    insert into auth.identities (
      id, user_id, provider_id, identity_data, provider,
      last_sign_in_at, created_at, updated_at
    ) values (
      gen_random_uuid(), v_id, v_id::text,
      jsonb_build_object('sub', v_id::text, 'email', v_email),
      'email', now(), now(), now()
    );
  else
    update auth.users
       set encrypted_password = crypt(v_password, gen_salt('bf')),
           email_confirmed_at = coalesce(email_confirmed_at, now()),
           updated_at = now()
     where id = v_id;
  end if;

  update public.profiles
     set full_name = 'المحامي.محمد الخيواني وشركاؤه',
         username  = v_username,
         phone     = coalesce(v_phone, phone),
         role      = 'admin',
         status    = 'approved',
         permissions = '{
           "admin": true, "cases": true, "clients": true, "documents": true,
           "finance": true, "consultations": true, "archive": true,
           "users": true, "settings": true, "edit": true, "delete": true
         }'::jsonb,
         updated_at = now()
   where id = v_id;
end $$;
