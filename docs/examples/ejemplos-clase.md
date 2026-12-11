# Ejemplos de clase

Apuntes de tablas y rutas de práctica; no forman parte de las migraciones de RITMO. Los fragmentos SQL y Java se ejecutan por separado y necesitan revisión antes de usarse.

```text
CREATE TABLE entrenamientos (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    nombre VARCHAR(100) NOT NULL,
    duracion INTEGER,
    fecha DATE DEFAULT CURRENT_DATE
);

CREATE TABLE comparacion_peso (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    peso_actual DECIMAL(5,2),
    peso_objetivo DECIMAL(5,2),
    diferencia DECIMAL(5,2)
        GENERATED ALWAYS AS (peso_objetivo - peso_actual) STORED
);

CREATE TABLE public.evaluaciones (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    meta_id UUID NOT NULL REFERENCES public.metas(id),
    comentario TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
ALTER TABLE public.evaluaciones ENABLE ROW LEVEL SECURITY;

CREATE POLICY evaluaciones_lectura
ON public.evaluaciones
FOR SELECT TO authenticated
USING (public.puede_ver_meta(meta_id));

REVOKE ALL ON public.evaluaciones FROM anon, authenticated;
GRANT SELECT ON public.evaluaciones TO authenticated;

@GetMapping("/evaluaciones")
ResponseEntity<?> evaluaciones(HttpServletRequest request) {
    var session = authenticatedSession(request);

    synchronized (session) {
        var datos = service.database(
            session,
            org.springframework.http.HttpMethod.GET,
            "/rest/v1/evaluaciones?select=*&order=created_at.desc",
            null
        );

        return response(datos);
    }
}

CREATE TABLE public.comparaciones_peso (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    meta_id UUID NOT NULL REFERENCES public.metas(id),
    fecha DATE NOT NULL DEFAULT CURRENT_DATE,

    peso_actual NUMERIC(5,2) NOT NULL
        CHECK (peso_actual BETWEEN 20 AND 500),

    peso_objetivo NUMERIC(5,2) NOT NULL
        CHECK (peso_objetivo BETWEEN 20 AND 500),

    diferencia NUMERIC(6,2)
        GENERATED ALWAYS AS
        (peso_objetivo - peso_actual) STORED
);

@GetMapping("/comparaciones-peso")
ResponseEntity<?> comparacionesPeso(HttpServletRequest request) {
    var session = authenticatedSession(request);

    synchronized (session) {
        var datos = service.database(
            session,
            org.springframework.http.HttpMethod.GET,
            "/rest/v1/comparaciones_peso?select=*&order=fecha.desc",
            null
        );

        return response(datos);
    }
}
ALTER TABLE public.comparaciones_peso
ENABLE ROW LEVEL SECURITY;

CREATE POLICY comparaciones_peso_lectura
ON public.comparaciones_peso
FOR SELECT TO authenticated
USING (public.puede_ver_meta(meta_id));

REVOKE ALL ON public.comparaciones_peso FROM anon, authenticated;
GRANT SELECT ON public.comparaciones_peso TO authenticated;
```
