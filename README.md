# RITMO · Seguimiento corporal y hábitos

Aplicación MVC de Miguel Andrés Punin para comparar las medidas corporales de un cliente con un atleta de referencia y dar seguimiento a su evolución.

**Aplicación pública:** [ritmo-mvc.onrender.com](https://ritmo-mvc.onrender.com) · **Código:** [MiguelPunin/ritmo-mvc](https://github.com/MiguelPunin/ritmo-mvc)

## Probar la aplicación

Abre la aplicación y selecciona **Probar sin cuenta**. La demostración utiliza datos ficticios y guarda los cambios únicamente en tu sesión; no consulta ni modifica los datos reales de otros usuarios. Puedes configurar una meta, elegir un atleta, registrar medidas y consultar el progreso. Cierra sesión para salir de la demostración.

Las cuentas reales acceden con correo y contraseña. El panel se abre según el rol: cliente o entrenador administrador. No se incluyen contraseñas ni cuentas administrativas públicas.

## Funciones

### Cliente

- Configuración inicial de objetivo, estatura, atleta y seis medidas: peso, pecho, brazo, cintura, muslo y pantorrilla.
- Comparación entre la medida inicial, la última medición y la referencia del atleta.
- Porcentaje de avance y proyección según el ritmo observado.
- Registro e historial de medidas, ejercicio, alimentación y sueño.
- Consulta de la revisión y las observaciones del entrenador.

### Entrenador administrador

- Búsqueda de clientes y consulta de metas activas e históricas.
- Revisión de medidas y progreso, aprobación de metas activas y solicitud de ajustes con una observación.
- Resumen de clientes, metas activas y revisiones pendientes.
- **Clientes que superan el 80 %:** cuenta clientes únicos cuyo progreso general en una meta activa y configurada es mayor que 80. Exactamente 80 % no cuenta. Una consulta fallida muestra “No disponible”.

La revisión del entrenador es de acompañamiento: no bloquea el acceso ni los registros del cliente. Los registros diarios de ejercicio, alimentación y sueño permanecen privados del cliente.

## Arquitectura

| Parte | Tecnología y responsabilidad |
| --- | --- |
| Interfaz | React, TypeScript y Vite |
| Controlador | Spring Boot: rutas HTTP y sesión |
| Lógica de negocio | Servicios Java: validación, comparación y progreso |
| Persistencia | PostgreSQL y API REST de Supabase |
| Autenticación | Supabase Auth, con sesión en el backend |
| Publicación | Docker en Render; Spring Boot sirve la interfaz y `/api` desde el mismo dominio |

El proyecto accede a Supabase con su API REST; no usa JPA. En desarrollo, Vite reenvía `/api` al backend local.

## Ejecución local desde Visual Studio Code

Requisitos: Node.js 22.13 o superior, npm y JDK 17 o superior. El repositorio incluye Maven Wrapper.

Abre una terminal en la carpeta que contiene `package.json` y `pom.xml`:

```powershell
npm.cmd ci
```

Inicia el backend:

```powershell
.\mvnw.cmd spring-boot:run
```

En otra terminal de esa misma carpeta:

```powershell
npm.cmd run dev
```

Abre [localhost:3000](http://localhost:3000). El backend escucha en el puerto 8080. En macOS o Linux usa `npm` y `./mvnw`.

Sin configurar Supabase puedes usar la demostración. Para utilizar cuentas reales, crea `.env.local` junto a `pom.xml`:

```dotenv
SUPABASE_URL=https://TU_PROYECTO.supabase.co
SUPABASE_PUBLISHABLE_KEY=TU_CLAVE_PUBLICA
```

Reinicia el backend después de cambiar las variables. `.env.local` está excluido de Git y del contexto de Docker.

## Base de datos y permisos

Para una base nueva, ejecuta las migraciones SQL de `supabase/migrations` desde `001_ritmo.sql` hasta `008_entrenador_administrador.sql`, en orden y una sola vez. En una base existente aplica únicamente las que falten. La migración 007 retira el modelo anterior del entrenador y sustancias; la 008 restaura el entrenador como administrador de seguimiento.

Crea las cuentas en Supabase Authentication y sus perfiles en `public.usuarios` con el mismo UUID. Los roles admitidos son `cliente` y `entrenador`. El rol de entrenador se asigna desde una sesión administrativa de la base, nunca desde el navegador.

| Relación | Cardinalidad |
| --- | --- |
| Cuenta de Authentication → Perfil de usuario | Uno a uno |
| Usuario cliente → Metas | Uno a muchos |
| Meta → Indicadores y registros diarios | Uno a muchos |
| Indicador → Mediciones | Uno a muchos |
| Atleta → Medidas del atleta | Uno a muchos |
| Meta → Referencia elegida | Uno a uno |
| Atleta → Referencias elegidas por clientes | Uno a muchos |

Las políticas RLS limitan el acceso a las filas según el usuario. El entrenador autorizado consulta clientes, metas y medidas; no puede aprobar una meta desde una cuenta de cliente. La sesión utiliza cookies HttpOnly y SameSite=Lax. En Render la cookie está configurada como Secure y la aplicación usa HTTPS. Las operaciones que modifican datos validan el origen de la solicitud.

## Cálculo del CORE

```text
brecha inicial = |referencia − medida inicial|
brecha actual = |referencia − última medida|
progreso = (1 − brecha actual / brecha inicial) × 100
```

El resultado se limita a 0–100. Si la medida inicial coincide con la referencia, el resultado es 100 mientras siga coincidiendo y 0 si se aleja. El progreso general es el promedio de las seis medidas.

La proyección requiere mediciones de fechas distintas y utiliza la reducción diaria de la brecha. Si la última medición no se acerca a la referencia o la cruza, se informa esa condición en lugar de presentar una proyección como segura. Las estimaciones dependen de mantener el ritmo observado. Las referencias del catálogo son aproximadas y no constituyen objetivos médicos personalizados.

## Rutas principales

| Método | Ruta | Función |
| --- | --- | --- |
| GET | `/api/session` | Consulta la sesión |
| POST | `/api/session` | Login, demostración o cierre de sesión |
| GET | `/api/onboarding` | Catálogo de atletas para el cliente |
| POST | `/api/onboarding` | Configura el seguimiento |
| GET | `/api/metas/{metaId}/athlete` | Comparación y progreso de una meta accesible |
| PUT | `/api/metas/{metaId}/athlete` | Referencia de una meta aún no configurada |
| POST | `/api/admin` | Registros del cliente o revisión del entrenador según permisos |

El contador del 80 % reutiliza la comparación calculada por el backend; no necesita una tabla nueva.

## Verificación

```powershell
npm.cmd run check
npm.cmd run build
.\mvnw.cmd -B test
```

Para comprobar el flujo completo de demostración con el servidor activo:

```powershell
npm.cmd run test:flujo -- http://localhost:8080
```

Las pruebas cubren configuración inicial, comparación, reintentos, permisos del entrenador y separación de sesiones de demostración.

## Producción en Render

El Dockerfile compila React y Java y ejecuta un único servicio web. Render configura `PORT` y debe recibir las variables de Supabase en Environment; no se incorporan al repositorio.

Configuración utilizada: servicio Docker, plan gratuito, sin disco persistente y sin crear otra base de datos. La rama del servicio puede consultarse en Render Settings. La versión pública debe corresponder al mismo commit revisado en GitHub.

El plan gratuito puede suspender el servicio por inactividad, por lo que la primera visita puede tardar en responder. Los datos reales se guardan en Supabase; los datos de demostración se pierden al cerrar o caducar la sesión o al reiniciar el servidor.

## Organización del código

- `app/`: pantallas de cliente, entrenador y login.
- `domain/`: tipos y cálculos de la interfaz.
- `src/main/java/ec/ritmo/`: controlador y servicios Java.
- `src/test/java/ec/ritmo/`: pruebas del backend.
- `supabase/migrations/`: estructura, funciones y políticas de PostgreSQL.
- `docs/examples/`: apuntes de clase; no son migraciones ejecutables.
