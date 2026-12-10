-- Ejecutar después de 003_cancelar_meta_programada.sql.
begin;

create table public.atletas (
  id uuid primary key,
  name text not null check (length(name) between 1 and 160),
  discipline text not null,
  source text not null
);

create table public.medidas_atleta (
  id uuid primary key,
  athlete_id uuid not null references public.atletas(id),
  label text not null,
  kind text not null check (kind in ('PESO','PERIMETRO')),
  unit text not null,
  value numeric not null check (value > 0 and value < 1000),
  check ((kind='PESO' and unit='kg') or (kind='PERIMETRO' and unit='cm')),
  unique(athlete_id,label)
);

create table public.referencias_atleta (
  meta_id uuid primary key references public.metas(id) on delete cascade,
  athlete_id uuid not null references public.atletas(id),
  bindings jsonb not null check (jsonb_typeof(bindings)='array' and jsonb_array_length(bindings) between 1 and 20)
);

alter table public.atletas enable row level security;
alter table public.medidas_atleta enable row level security;
alter table public.referencias_atleta enable row level security;
create policy lectura on public.atletas for select to authenticated using (true);
create policy lectura on public.medidas_atleta for select to authenticated using (true);
create policy lectura on public.referencias_atleta for select to authenticated
  using (public.puede_ver_meta(meta_id));
revoke all on public.atletas,public.medidas_atleta,public.referencias_atleta from anon,authenticated;
grant select on public.atletas,public.medidas_atleta,public.referencias_atleta to authenticated;

create function public.seleccionar_atleta(p_meta_id uuid,p_athlete_id uuid,p_bindings jsonb)
returns void language plpgsql security definer set search_path=public as $$
declare m metas; binding jsonb; amount integer;
begin
  select * into m from metas where id=p_meta_id for update;
  if not found or auth.uid() is null or m.client_id is distinct from auth.uid() or m.status<>'activa' then
    raise exception 'Solo el cliente puede elegir una referencia para su meta activa';
  end if;
  if not exists(select 1 from atletas where id=p_athlete_id) then raise exception 'Atleta inválido'; end if;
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

-- Catálogo ficticio para demostrar el cálculo. No son medidas de personas reales.
insert into public.atletas(id,name,discipline,source) values
 ('aaaaaaaa-0000-4000-8000-000000000001','Alex Rivera','Entrenamiento de fuerza','Atleta ficticio con medidas de ejemplo'),
 ('aaaaaaaa-0000-4000-8000-000000000002','Valentina Cruz','Entrenamiento funcional','Atleta ficticio con medidas de ejemplo'),
 ('aaaaaaaa-0000-4000-8000-000000000003','Diego Torres','Calistenia','Atleta ficticio con medidas de ejemplo');

insert into public.medidas_atleta(id,athlete_id,label,kind,unit,value) values
 ('bbbbbbbb-0000-4000-8000-000000000011','aaaaaaaa-0000-4000-8000-000000000001','Peso corporal','PESO','kg',80),
 ('bbbbbbbb-0000-4000-8000-000000000012','aaaaaaaa-0000-4000-8000-000000000001','Brazo','PERIMETRO','cm',40),
 ('bbbbbbbb-0000-4000-8000-000000000013','aaaaaaaa-0000-4000-8000-000000000001','Cintura','PERIMETRO','cm',80),
 ('bbbbbbbb-0000-4000-8000-000000000014','aaaaaaaa-0000-4000-8000-000000000001','Pecho','PERIMETRO','cm',108),
 ('bbbbbbbb-0000-4000-8000-000000000021','aaaaaaaa-0000-4000-8000-000000000002','Peso corporal','PESO','kg',62),
 ('bbbbbbbb-0000-4000-8000-000000000022','aaaaaaaa-0000-4000-8000-000000000002','Brazo','PERIMETRO','cm',30),
 ('bbbbbbbb-0000-4000-8000-000000000023','aaaaaaaa-0000-4000-8000-000000000002','Cintura','PERIMETRO','cm',70),
 ('bbbbbbbb-0000-4000-8000-000000000024','aaaaaaaa-0000-4000-8000-000000000002','Pecho','PERIMETRO','cm',90),
 ('bbbbbbbb-0000-4000-8000-000000000031','aaaaaaaa-0000-4000-8000-000000000003','Peso corporal','PESO','kg',72),
 ('bbbbbbbb-0000-4000-8000-000000000032','aaaaaaaa-0000-4000-8000-000000000003','Brazo','PERIMETRO','cm',36),
 ('bbbbbbbb-0000-4000-8000-000000000033','aaaaaaaa-0000-4000-8000-000000000003','Cintura','PERIMETRO','cm',76),
 ('bbbbbbbb-0000-4000-8000-000000000034','aaaaaaaa-0000-4000-8000-000000000003','Pecho','PERIMETRO','cm',100);
commit;
