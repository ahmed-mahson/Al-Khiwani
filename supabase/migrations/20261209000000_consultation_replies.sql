-- ============================================================
--  Al-Khiwani Office — consultation attachments and admin replies
--  Apply after 20261208000000_office_expansion.sql
-- ============================================================

-- ------------------------------------------------------------
-- 1) Consultation attachment + reply columns
-- ------------------------------------------------------------
alter table public.consultations
  add column if not exists attachment_path text,
  add column if not exists attachment_name text,
  add column if not exists attachment_mime text,
  add column if not exists attachment_size bigint not null default 0,
  add column if not exists reply         text,
  add column if not exists replied_at    timestamptz,
  add column if not exists replied_by    uuid references public.profiles (id) on delete set null;

-- ------------------------------------------------------------
-- 2) Client request: insert the consultation and notify the admin
-- ------------------------------------------------------------
create or replace function public.request_consultation(
  p_mode            text,
  p_subject         text,
  p_details         text default null,
  p_attachment_path text default null,
  p_attachment_name text default null,
  p_attachment_mime text default null,
  p_attachment_size bigint default 0
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_client   uuid := auth.uid();
  v_name     text;
  v_mode     public.consultation_mode;
  v_id       uuid;
  v_admin    record;
begin
  if v_client is null then
    raise exception 'UNAUTHENTICATED' using errcode = 'P0001';
  end if;
  if not public.is_approved() then
    raise exception 'ACCOUNT_NOT_APPROVED' using errcode = 'P0001';
  end if;

  v_mode := case
    when p_mode in ('in_person', 'video', 'written', 'phone') then p_mode::public.consultation_mode
    else 'in_person'::public.consultation_mode
  end;

  select coalesce(nullif(btrim(full_name), ''), coalesce(username, 'موكل'))
    into v_name
    from public.profiles
   where id = v_client;

  insert into public.consultations (
    client_id, mode, status, subject, details,
    attachment_path, attachment_name, attachment_mime, attachment_size
  )
  values (
    v_client, v_mode, 'requested',
    coalesce(nullif(btrim(p_subject), ''), 'استشارة'),
    nullif(btrim(coalesce(p_details, '')), ''),
    nullif(btrim(coalesce(p_attachment_path, '')), ''),
    nullif(btrim(coalesce(p_attachment_name, '')), ''),
    nullif(btrim(coalesce(p_attachment_mime, '')), ''),
    coalesce(p_attachment_size, 0)
  )
  returning id into v_id;

  for v_admin in
    select id from public.profiles
     where role = 'admin' and status = 'approved'
  loop
    insert into public.notifications (user_id, title, body, kind, data)
    values (
      v_admin.id,
      'طلب استشارة جديد',
      'أرسل الموكل ' || coalesce(v_name, 'موكل') || ' طلب استشارة: ' ||
        coalesce(nullif(btrim(p_subject), ''), 'استشارة'),
      'consultation',
      jsonb_build_object(
        'consultation_id', v_id,
        'client_id', v_client,
        'client_name', v_name,
        'has_attachment', p_attachment_path is not null
      )
    );
  end loop;

  insert into public.activity_log (actor_id, action, entity_type, entity_id, details)
  values (v_client, 'consultation_requested', 'consultation', v_id,
          jsonb_build_object('mode', v_mode, 'has_attachment', p_attachment_path is not null));

  return jsonb_build_object('ok', true, 'consultation_id', v_id);
end;
$$;

revoke all on function public.request_consultation(text, text, text, text, text, text, bigint) from public, anon;
grant execute on function public.request_consultation(text, text, text, text, text, text, bigint) to authenticated;

-- ------------------------------------------------------------
-- 3) Admin reply: store the answer and notify the client
-- ------------------------------------------------------------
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
  if not public.is_admin() then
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
-- 4) Keep the API schema cache in sync
-- ------------------------------------------------------------
notify pgrst, 'reload schema';
