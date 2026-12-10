-- Ejecutar después de 004_atletas_referencia.sql.
begin;
alter table public.atletas add column selectable boolean not null default true;
alter table public.atletas add column height_cm numeric check (height_cm > 0 and height_cm < 300);
alter table public.atletas add column notes text not null default '';
-- Conserva las referencias previas, retirando los perfiles ficticios del selector.
update public.atletas set selectable=false where id in ('aaaaaaaa-0000-4000-8000-000000000001','aaaaaaaa-0000-4000-8000-000000000002','aaaaaaaa-0000-4000-8000-000000000003');
-- Valores elegidos de la tabla resumen proporcionada para el proyecto.
insert into public.atletas(id,name,discipline,source,height_cm,notes) values
 ('aaaaaaaa-0000-4000-8000-000000000101','Arnold Schwarzenegger','Golden Era / Clásico','Tabla de referencia proporcionada por el autor del proyecto. Medidas aproximadas, sin verificación independiente.',190,'Peso de competición de referencia: 106,5 kg.'),
 ('aaaaaaaa-0000-4000-8000-000000000102','Chris Bumstead','Classic Physique','Tabla de referencia proporcionada por el autor del proyecto. Medidas aproximadas, sin verificación independiente.',185,'Peso de competición de referencia: 105 kg.'),
 ('aaaaaaaa-0000-4000-8000-000000000103','Ronnie Coleman','Culturismo Open','Tabla de referencia proporcionada por el autor del proyecto. Medidas aproximadas, sin verificación independiente.',180,'Peso de competición de referencia: 136 kg.'),
 ('aaaaaaaa-0000-4000-8000-000000000104','David Laid','Estética / Fuerza','Tabla de referencia proporcionada por el autor del proyecto. Medidas aproximadas, sin verificación independiente.',188,'Peso habitual de referencia: 91 kg.'),
 ('aaaaaaaa-0000-4000-8000-000000000105','Jeff Seid','Men’s Physique','Tabla de referencia proporcionada por el autor del proyecto. Medidas aproximadas, sin verificación independiente.',183,'Peso de referencia de la tabla proporcionada: 94 kg.');
insert into public.medidas_atleta(id,athlete_id,label,kind,unit,value) values
 ('bbbbbbbb-0000-4000-8000-000000001011','aaaaaaaa-0000-4000-8000-000000000101','Peso corporal','PESO','kg',106.5),
 ('bbbbbbbb-0000-4000-8000-000000001012','aaaaaaaa-0000-4000-8000-000000000101','Pecho','PERIMETRO','cm',145),
 ('bbbbbbbb-0000-4000-8000-000000001013','aaaaaaaa-0000-4000-8000-000000000101','Brazo','PERIMETRO','cm',56),
 ('bbbbbbbb-0000-4000-8000-000000001014','aaaaaaaa-0000-4000-8000-000000000101','Cintura','PERIMETRO','cm',78),
 ('bbbbbbbb-0000-4000-8000-000000001015','aaaaaaaa-0000-4000-8000-000000000101','Muslo','PERIMETRO','cm',72.5),
 ('bbbbbbbb-0000-4000-8000-000000001016','aaaaaaaa-0000-4000-8000-000000000101','Pantorrilla','PERIMETRO','cm',51),
 ('bbbbbbbb-0000-4000-8000-000000001021','aaaaaaaa-0000-4000-8000-000000000102','Peso corporal','PESO','kg',105),
 ('bbbbbbbb-0000-4000-8000-000000001022','aaaaaaaa-0000-4000-8000-000000000102','Pecho','PERIMETRO','cm',130),
 ('bbbbbbbb-0000-4000-8000-000000001023','aaaaaaaa-0000-4000-8000-000000000102','Brazo','PERIMETRO','cm',52),
 ('bbbbbbbb-0000-4000-8000-000000001024','aaaaaaaa-0000-4000-8000-000000000102','Cintura','PERIMETRO','cm',76),
 ('bbbbbbbb-0000-4000-8000-000000001025','aaaaaaaa-0000-4000-8000-000000000102','Muslo','PERIMETRO','cm',76),
 ('bbbbbbbb-0000-4000-8000-000000001026','aaaaaaaa-0000-4000-8000-000000000102','Pantorrilla','PERIMETRO','cm',51),
 ('bbbbbbbb-0000-4000-8000-000000001031','aaaaaaaa-0000-4000-8000-000000000103','Peso corporal','PESO','kg',136),
 ('bbbbbbbb-0000-4000-8000-000000001032','aaaaaaaa-0000-4000-8000-000000000103','Pecho','PERIMETRO','cm',148),
 ('bbbbbbbb-0000-4000-8000-000000001033','aaaaaaaa-0000-4000-8000-000000000103','Brazo','PERIMETRO','cm',61),
 ('bbbbbbbb-0000-4000-8000-000000001034','aaaaaaaa-0000-4000-8000-000000000103','Cintura','PERIMETRO','cm',89),
 ('bbbbbbbb-0000-4000-8000-000000001035','aaaaaaaa-0000-4000-8000-000000000103','Muslo','PERIMETRO','cm',90),
 ('bbbbbbbb-0000-4000-8000-000000001036','aaaaaaaa-0000-4000-8000-000000000103','Pantorrilla','PERIMETRO','cm',56),
 ('bbbbbbbb-0000-4000-8000-000000001041','aaaaaaaa-0000-4000-8000-000000000104','Peso corporal','PESO','kg',91),
 ('bbbbbbbb-0000-4000-8000-000000001042','aaaaaaaa-0000-4000-8000-000000000104','Pecho','PERIMETRO','cm',120),
 ('bbbbbbbb-0000-4000-8000-000000001043','aaaaaaaa-0000-4000-8000-000000000104','Brazo','PERIMETRO','cm',45.5),
 ('bbbbbbbb-0000-4000-8000-000000001044','aaaaaaaa-0000-4000-8000-000000000104','Cintura','PERIMETRO','cm',76),
 ('bbbbbbbb-0000-4000-8000-000000001045','aaaaaaaa-0000-4000-8000-000000000104','Muslo','PERIMETRO','cm',63.5),
 ('bbbbbbbb-0000-4000-8000-000000001046','aaaaaaaa-0000-4000-8000-000000000104','Pantorrilla','PERIMETRO','cm',40.5),
 ('bbbbbbbb-0000-4000-8000-000000001051','aaaaaaaa-0000-4000-8000-000000000105','Peso corporal','PESO','kg',94),
 ('bbbbbbbb-0000-4000-8000-000000001052','aaaaaaaa-0000-4000-8000-000000000105','Pecho','PERIMETRO','cm',125),
 ('bbbbbbbb-0000-4000-8000-000000001053','aaaaaaaa-0000-4000-8000-000000000105','Brazo','PERIMETRO','cm',46),
 ('bbbbbbbb-0000-4000-8000-000000001054','aaaaaaaa-0000-4000-8000-000000000105','Cintura','PERIMETRO','cm',75),
 ('bbbbbbbb-0000-4000-8000-000000001055','aaaaaaaa-0000-4000-8000-000000000105','Muslo','PERIMETRO','cm',65),
 ('bbbbbbbb-0000-4000-8000-000000001056','aaaaaaaa-0000-4000-8000-000000000105','Pantorrilla','PERIMETRO','cm',42.5);
create or replace function public.seleccionar_atleta(p_meta_id uuid,p_athlete_id uuid,p_bindings jsonb)
returns void language plpgsql security definer set search_path=public as $$
declare m metas; binding jsonb; amount integer;
begin
  select * into m from metas where id=p_meta_id for update;
  if not found or auth.uid() is null or m.client_id is distinct from auth.uid() or m.status<>'activa' then
    raise exception 'Solo el cliente puede elegir una referencia para su meta activa';
  end if;
  if not exists(select 1 from atletas where id=p_athlete_id and selectable) then raise exception 'Atleta inválido'; end if;
  if p_bindings is null or jsonb_typeof(p_bindings)<>'array' then raise exception 'Relaciones inválidas'; end if;
  amount=jsonb_array_length(p_bindings);
  if amount not between 1 and 20 then raise exception 'Relaciona de 1 a 20 medidas'; end if;
  if (select count(distinct b->>'measure_id') from jsonb_array_elements(p_bindings) b)<>amount
     or (select count(distinct b->>'indicator_id') from jsonb_array_elements(p_bindings) b)<>amount then
    raise exception 'No repitas medidas ni indicadores';
  end if;
  for binding in select * from jsonb_array_elements(p_bindings) loop
    if not exists (
      select 1 from medidas_atleta a join indicadores i on i.meta_id=p_meta_id
      where a.id=(binding->>'measure_id')::uuid and a.athlete_id=p_athlete_id
        and i.id=(binding->>'indicator_id')::uuid and i.kind=a.kind and i.unit=a.unit
    ) then raise exception 'La medida y el indicador deben corresponder al atleta y la meta con el mismo tipo y unidad'; end if;
  end loop;
  insert into referencias_atleta(meta_id,athlete_id,bindings) values(p_meta_id,p_athlete_id,p_bindings)
    on conflict(meta_id) do update set athlete_id=excluded.athlete_id,bindings=excluded.bindings;
end $$;
revoke all on function public.seleccionar_atleta(uuid,uuid,jsonb) from public,anon;
grant execute on function public.seleccionar_atleta(uuid,uuid,jsonb) to authenticated;


commit;
