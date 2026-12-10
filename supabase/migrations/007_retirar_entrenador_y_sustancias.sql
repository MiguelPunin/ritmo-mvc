-- Ejecutar después de 006_onboarding_automatico.sql.
-- Elimina los registros de sustancias y los perfiles de entrenador del esquema public.
-- Las cuentas de Authentication se conservan; los perfiles retirados ya no acceden a Ritmo.
begin;

create or replace function public.puede_ver_cliente(p_client uuid) returns boolean
language sql stable security definer set search_path=public as $$ select p_client=auth.uid() $$;
create or replace function public.puede_ver_usuario(p_id uuid) returns boolean
language sql stable security definer set search_path=public as $$ select p_id=auth.uid() $$;

drop policy if exists metas_administrar on public.metas;
drop policy if exists indicadores_insertar on public.indicadores;
drop policy if exists indicadores_editar on public.indicadores;
drop policy if exists indicadores_eliminar on public.indicadores;
drop function public.activar_meta(jsonb,jsonb);
drop function public.configurar_supervision(boolean);
drop function public.puede_configurar(uuid);
drop function public.es_entrenador_de(uuid);

create or replace function public.validar_usuario() returns trigger
language plpgsql set search_path=public as $$
begin
  if new.role<>'cliente' then raise exception 'Perfil no disponible'; end if;
  if not exists(select 1 from pg_timezone_names where name=new.timezone) then raise exception 'Zona horaria inválida'; end if;
  if tg_op='UPDATE' and (new.role is distinct from old.role or new.timezone is distinct from old.timezone)
    and exists(select 1 from metas where client_id=old.id) then
    raise exception 'No cambies el perfil ni la zona horaria de un usuario con historial';
  end if;
  return new;
end $$;

do $$ begin
  if exists(select 1 from public.metas m join public.usuarios u on u.id=m.client_id where u.role='entrenador') then
    raise exception 'Hay un perfil de entrenador con metas propias. Revisa esos datos antes de retirarlo';
  end if;
end $$;

drop table public.sustancias;
alter table public.metas drop column observation_author,drop column observation_at,drop column observation;
alter table public.usuarios drop column trainer_id,drop column supervision_enabled;
delete from public.usuarios where role='entrenador';
alter table public.usuarios drop constraint usuarios_role_check;
alter table public.usuarios add constraint usuarios_role_check check(role='cliente');
notify pgrst, 'reload schema';
commit;
