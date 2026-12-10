-- Ejecutar después de 005_catalogo_culturismo.sql.
begin;
alter table public.usuarios add column height_cm numeric check(height_cm between 50 and 250);
alter table public.usuarios add column supervision_enabled boolean not null default false;
alter table public.metas add column onboarding_complete boolean not null default false;
alter table public.metas add column onboarding_request_id uuid unique;
alter table public.indicadores add column measure_key text;
create unique index indicador_corporal_unico on public.indicadores(meta_id,measure_key) where measure_key is not null;
alter table public.medidas_atleta add column measure_key text;
update public.medidas_atleta set measure_key=case label
  when 'Peso corporal' then 'weight' when 'Pecho' then 'chest' when 'Brazo' then 'arm'
  when 'Cintura' then 'waist' when 'Muslo' then 'thigh' when 'Pantorrilla' then 'calf' end;
alter table public.medidas_atleta add constraint medida_corporal_valida
  check(measure_key in ('weight','chest','arm','waist','thigh','calf'));
create unique index medida_atleta_corporal_unica on public.medidas_atleta(athlete_id,measure_key);
alter table public.metas drop constraint metas_type_check;
alter table public.metas add constraint metas_type_check
  check(type in ('BAJAR_PESO','GANAR_MASA','DEFINIR','RECOMPOSICION','MEJORAR_FUERZA','MANTENER_HABITOS'));
-- Una medida inicial que ya coincide con la referencia es válida.
do $$ declare c record; begin
  for c in select conname from pg_constraint where conrelid='public.indicadores'::regclass
    and contype='c' and pg_get_constraintdef(oid) like '%target <> initial%' loop
    execute format('alter table public.indicadores drop constraint %I',c.conname);
  end loop;
  -- La unicidad de la meta activa se conserva. El historial puede compartir el día de transición.
  for c in select conname from pg_constraint where conrelid='public.metas'::regclass and contype='x' loop
    execute format('alter table public.metas drop constraint %I',c.conname);
  end loop;
end $$;

create or replace function public.es_entrenador_de(p_client uuid) returns boolean
language sql stable security definer set search_path=public as $$
  select exists(select 1 from usuarios c join usuarios t on t.id=c.trainer_id
    where c.id=p_client and c.supervision_enabled and t.id=auth.uid() and t.role='entrenador')
$$;
create or replace function public.puede_ver_cliente(p_client uuid) returns boolean
language sql stable security definer set search_path=public as $$
  select p_client=auth.uid() or es_entrenador_de(p_client)
$$;
create or replace function public.puede_ver_usuario(p_id uuid) returns boolean
language sql stable security definer set search_path=public as $$
  select p_id=auth.uid() or es_entrenador_de(p_id)
    or exists(select 1 from usuarios where id=auth.uid() and trainer_id=p_id)
$$;
-- El entrenador consulta medidas básicas, sin declaraciones privadas de hábitos.
do $$ declare t text; begin
  foreach t in array array['ejercicios','alimentos','suenos','sustancias'] loop
    execute format('drop policy lectura on public.%I',t);
    execute format('create policy lectura on public.%I for select to authenticated using(exists(select 1 from public.metas m where m.id=meta_id and m.client_id=auth.uid()))',t);
  end loop;
end $$;
revoke insert,update on public.metas from authenticated;
revoke insert,update,delete on public.indicadores from authenticated;
revoke execute on function public.activar_meta(jsonb,jsonb) from authenticated;

create or replace function public.validar_meta() returns trigger
language plpgsql security definer set search_path=public as $$
begin
  if auth.uid() is null or new.client_id is distinct from auth.uid()
     or not exists(select 1 from usuarios where id=new.client_id and role='cliente') then
    raise exception 'Solo el cliente administra su meta';
  end if;
  if tg_op='UPDATE' then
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
create or replace function public.validar_indicador() returns trigger
language plpgsql security definer set search_path=public as $$
declare mid uuid; begin
  mid=case when tg_op='DELETE' then old.meta_id else new.meta_id end;
  if not exists(select 1 from metas where id=mid and client_id=auth.uid() and status in ('propuesta','activa')) then
    raise exception 'Indicador ajeno o meta cerrada';
  end if;
  if tg_op='DELETE' then return old; end if;
  if tg_op='UPDATE' and (new.id<>old.id or new.meta_id<>old.meta_id) then raise exception 'Identidad inválida'; end if;
  return new;
end $$;

create function public.validar_referencia_configurada() returns trigger
language plpgsql security definer set search_path=public as $$
begin
  if exists(select 1 from metas where id=old.meta_id and onboarding_complete)
     and (new.athlete_id<>old.athlete_id or new.bindings is distinct from old.bindings) then
    raise exception 'La referencia ya está definida para este seguimiento';
  end if;
  return new;
end $$;
create trigger referencia_configurada before update on public.referencias_atleta
  for each row execute function public.validar_referencia_configurada();
create function public.configurar_supervision(p_enabled boolean) returns void
language plpgsql security definer set search_path=public as $$
begin
  if p_enabled is null or not exists(select 1 from usuarios where id=auth.uid() and role='cliente') then
    raise exception 'Cliente no autorizado';
  end if;
  if p_enabled and not exists(select 1 from usuarios where id=auth.uid() and trainer_id is not null) then
    raise exception 'No tienes un entrenador asignado';
  end if;
  update usuarios set supervision_enabled=p_enabled where id=auth.uid();
end $$;

create function public.completar_onboarding(p_request_id uuid,p_type text,p_height numeric,p_athlete_id uuid,p_values jsonb)
returns uuid language plpgsql security definer set search_path=public as $$
declare u usuarios; m metas; a record; v numeric; iid uuid; mid uuid; initial_date date; bindings jsonb='[]';
begin
  select * into u from usuarios where id=auth.uid() and role='cliente' for update;
  if not found then raise exception 'Cliente no autorizado'; end if;
  if p_request_id is null then raise exception 'Falta el identificador de solicitud'; end if;
  select id into mid from metas where onboarding_request_id=p_request_id and client_id=u.id;
  if found then return mid; end if;
  if p_type is null or p_type not in ('BAJAR_PESO','GANAR_MASA','RECOMPOSICION') then raise exception 'Objetivo inválido'; end if;
  if p_height is null or p_height not between 50 and 250 then raise exception 'Estatura inválida'; end if;
  if p_values is null or jsonb_typeof(p_values)<>'object' then raise exception 'Medidas inválidas'; end if;
  if not exists(select 1 from atletas where id=p_athlete_id and selectable)
    or (select count(*) from medidas_atleta where athlete_id=p_athlete_id and measure_key is not null)<>6 then
    raise exception 'El atleta debe tener seis medidas de referencia';
  end if;
  initial_date=(now() at time zone u.timezone)::date;
  select * into m from metas where client_id=u.id and status='activa' for update;
  if found and m.onboarding_complete then raise exception 'Ya tienes una meta configurada'; end if;
  if m.id is null then
    select * into m from metas where client_id=u.id and status='propuesta' for update;
  end if;
  if m.id is null then
    insert into metas(client_id,type,start_date,end_date)
      values(u.id,p_type,initial_date,initial_date+365) returning * into m;
  end if;
  if least(m.start_date,initial_date)+366<initial_date then raise exception 'El periodo de la meta anterior terminó'; end if;
  -- Conversión de una propuesta o meta anterior sin borrar sus registros.
  update metas set type=p_type,start_date=least(m.start_date,initial_date),
    end_date=least(least(m.start_date,initial_date)+366,greatest(m.end_date,initial_date+90)) where id=m.id;
  for a in select * from medidas_atleta where athlete_id=p_athlete_id and measure_key is not null loop
    if not(p_values ? a.measure_key) or jsonb_typeof(p_values->a.measure_key)<>'number' then
      raise exception 'Falta una medida numérica: %',a.label;
    end if;
    v=(p_values->>a.measure_key)::numeric;
    if (a.measure_key='weight' and v not between 20 and 500)
       or (a.measure_key<>'weight' and v not between 1 and 300) then raise exception 'Medida fuera de rango: %',a.label; end if;
    insert into indicadores(meta_id,kind,name,unit,initial,target,measure_key)
      values(m.id,a.kind,a.label,a.unit,v,a.value,a.measure_key)
      on conflict(meta_id,measure_key) where measure_key is not null
      do update set initial=excluded.initial,target=excluded.target returning id into iid;
    bindings=bindings || jsonb_build_array(jsonb_build_object('measure_id',a.id,'indicator_id',iid));
  end loop;
  insert into referencias_atleta(meta_id,athlete_id,bindings) values(m.id,p_athlete_id,bindings)
    on conflict(meta_id) do update set athlete_id=excluded.athlete_id,bindings=excluded.bindings;
  update usuarios set height_cm=p_height where id=u.id;
  update metas set status='activa',onboarding_complete=true,onboarding_request_id=p_request_id,
    reported_weight_kg=(p_values->>'weight')::numeric where id=m.id;
  for a in select * from indicadores where meta_id=m.id and measure_key is not null loop
    insert into mediciones(meta_id,indicator_id,date,value)
      values(m.id,a.id,initial_date,(p_values->>a.measure_key)::numeric);
  end loop;
  return m.id;
end $$;
create function public.validar_medicion_corporal() returns trigger
language plpgsql security definer set search_path=public as $$
declare k text; begin
  select measure_key into k from indicadores where id=new.indicator_id and meta_id=new.meta_id;
  if (k='weight' and new.value not between 20 and 500)
     or (k is not null and k<>'weight' and new.value not between 1 and 300) then
    raise exception 'Medida corporal fuera de rango';
  end if;
  return new;
end $$;
create trigger medida_corporal before insert or update on public.mediciones
  for each row execute function public.validar_medicion_corporal();
revoke all on function public.completar_onboarding(uuid,text,numeric,uuid,jsonb),public.configurar_supervision(boolean) from public,anon;
grant execute on function public.completar_onboarding(uuid,text,numeric,uuid,jsonb),public.configurar_supervision(boolean) to authenticated;
commit;
