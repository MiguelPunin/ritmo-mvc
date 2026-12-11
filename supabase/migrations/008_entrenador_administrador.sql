-- Recupera el entrenador como administrador de seguimiento después de 007.
-- Las cuentas y los registros existentes se conservan. Los roles se asignan desde SQL, nunca desde el navegador.
begin;
alter table public.usuarios drop constraint usuarios_role_check;
alter table public.usuarios add constraint usuarios_role_check check(role in ('cliente','entrenador'));
alter table public.metas add column review_status text not null default 'pendiente'
  check(review_status in ('pendiente','aprobada','ajustes'));
alter table public.metas add column observation text not null default '' check(length(observation)<=2000);
alter table public.metas add column observation_author uuid references public.usuarios(id);
alter table public.metas add column observation_at timestamptz;

create or replace function public.validar_usuario() returns trigger
language plpgsql set search_path=public as $$
begin
  if new.role not in ('cliente','entrenador') then raise exception 'Perfil no disponible'; end if;
  if not exists(select 1 from pg_timezone_names where name=new.timezone) then raise exception 'Zona horaria inválida'; end if;
  if tg_op='UPDATE' and (new.role is distinct from old.role or new.timezone is distinct from old.timezone)
    and exists(select 1 from metas where client_id=old.id) then
    raise exception 'No cambies el perfil ni la zona horaria de un usuario con historial';
  end if;
  return new;
end $$;

create function public.es_administrador() returns boolean
language sql stable security definer set search_path=public as $$
  select exists(select 1 from public.usuarios where id=auth.uid() and role='entrenador')
$$;
create or replace function public.puede_ver_cliente(p_client uuid) returns boolean
language sql stable security definer set search_path=public as $$
  select p_client=auth.uid() or (public.es_administrador() and exists(select 1 from usuarios where id=p_client and role='cliente'))
$$;
create or replace function public.puede_ver_usuario(p_id uuid) returns boolean
language sql stable security definer set search_path=public as $$
  select p_id=auth.uid() or (public.es_administrador() and exists(select 1 from usuarios where id=p_id and role='cliente'))
$$;

create or replace function public.validar_meta() returns trigger
language plpgsql security definer set search_path=public as $$
begin
  if tg_op='UPDATE' and public.es_administrador() then
    if old.status<>'activa' then raise exception 'Solo se revisan metas activas'; end if;
    if (to_jsonb(new)-array['review_status','observation','observation_author','observation_at'])
       is distinct from (to_jsonb(old)-array['review_status','observation','observation_author','observation_at']) then
      raise exception 'El entrenador solo puede revisar la meta';
    end if;
    if new.review_status not in ('aprobada','ajustes') or (new.review_status='ajustes' and length(trim(new.observation))=0) then
      raise exception 'Indica una revisión válida y el motivo de los ajustes';
    end if;
    new.observation_author=auth.uid(); new.observation_at=now();
    return new;
  end if;
  if auth.uid() is null or new.client_id is distinct from auth.uid()
     or not exists(select 1 from usuarios where id=new.client_id and role='cliente') then
    raise exception 'Solo el cliente administra su meta';
  end if;
  if tg_op='INSERT' then
    if new.review_status<>'pendiente' or new.observation<>'' or new.observation_author is not null or new.observation_at is not null then
      raise exception 'La revisión corresponde al entrenador';
    end if;
  else
    if (new.review_status,new.observation,new.observation_author,new.observation_at)
       is distinct from (old.review_status,old.observation,old.observation_author,old.observation_at) then
      raise exception 'La revisión corresponde al entrenador';
    end if;
    if old.status in ('cerrada','cancelada') then raise exception 'El historial es de solo lectura'; end if;
    if new.id<>old.id or new.client_id<>old.client_id then raise exception 'Identidad de meta inválida'; end if;
    if old.onboarding_complete and (not new.onboarding_complete or new.type<>old.type) then
      raise exception 'La configuración inicial ya está completa';
    end if;
  end if;
  if new.onboarding_complete then
    if not exists(select 1 from referencias_atleta where meta_id=new.id)
       or (select count(*) from indicadores where meta_id=new.id and measure_key is not null)<>6 then
      raise exception 'Completa las seis medidas y el atleta de referencia';
    end if;
  end if;
  return new;
end $$;

create function public.revisar_meta(p_meta_id uuid,p_status text,p_observation text) returns void
language plpgsql security definer set search_path=public as $$
begin
  if not public.es_administrador() then raise exception 'Solo el entrenador administrador revisa metas'; end if;
  if p_status is null or p_status not in ('aprobada','ajustes') or p_observation is null
     or length(p_observation)>2000 or (p_status='ajustes' and length(trim(p_observation))=0) then
    raise exception 'Revisión inválida';
  end if;
  update public.metas set review_status=p_status,observation=trim(p_observation)
    where id=p_meta_id and status='activa';
  if not found then raise exception 'Meta activa no encontrada'; end if;
end $$;
revoke all on function public.es_administrador(),public.revisar_meta(uuid,text,text) from public,anon;
grant execute on function public.es_administrador(),public.revisar_meta(uuid,text,text) to authenticated;
notify pgrst,'reload schema';
commit;
