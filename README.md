# Ritmo · Seguimiento corporal

Proyecto de Ingeniería Web de Miguel Andrés Punin.

Ritmo usa React con Vite, Spring Boot y Supabase PostgreSQL. El cliente configura su objetivo, estatura, peso, atleta de referencia y cinco medidas corporales. Al terminar obtiene la comparación y sus indicadores de progreso.

## Ejecutar en desarrollo

Requisitos: Node.js 22.13 o superior y JDK 17 o superior. El repositorio incluye Maven Wrapper.

En PowerShell, desde la carpeta del proyecto, inicia el backend:

```powershell
.\mvnw.cmd spring-boot:run
```

En otra terminal, desde la misma carpeta:

```powershell
npm.cmd ci
npm.cmd run dev
```

Abre [localhost:3000](http://localhost:3000). Vite se conecta con Spring Boot en el puerto 8080. En Linux o macOS usa `./mvnw`. Si falta Java en la terminal, configura `JAVA_HOME` con la carpeta de un JDK instalado.

## Base de datos

Para actualizar la base, ejecuta primero [006_onboarding_automatico.sql](supabase/migrations/006_onboarding_automatico.sql) si aún falta y después [007_retirar_entrenador_y_sustancias.sql](supabase/migrations/007_retirar_entrenador_y_sustancias.sql), una sola vez. La migración 007 elimina los registros de sustancias y los perfiles de entrenador de public; conserva los datos de los clientes. Si todavía faltan las migraciones de atletas, aplica primero [004](supabase/migrations/004_atletas_referencia.sql) y [005](supabase/migrations/005_catalogo_culturismo.sql).

Después aplica `008_entrenador_administrador.sql`, que recupera el rol `entrenador` como administrador de seguimiento. Puede consultar los clientes, sus metas y medidas, aprobar metas activas y solicitar ajustes con una observación. Los hábitos diarios siguen siendo privados. La revisión no bloquea el registro del cliente.

En una base nueva, ejecuta las migraciones 001 a 008 en orden. Crea las cuentas en Authentication y sus perfiles en `public.usuarios` con el mismo UUID. Usa `cliente` para clientes y asigna `entrenador` únicamente desde una sesión administrativa de la base. El panel se abre automáticamente según el rol al iniciar sesión; no hay contraseña predeterminada ni autoasignación de permisos.

Para conectar tu base de datos, crea `.env.local` junto a `pom.xml`:

```dotenv
SUPABASE_URL=https://TU_PROYECTO.supabase.co
SUPABASE_PUBLISHABLE_KEY=TU_CLAVE_PUBLICA
```

Obtén la URL y la clave pública de tu proyecto desde Supabase y configura las cuentas en Authentication. Las credenciales de las cuentas de prueba se comparten por separado; no se publican contraseñas en el repositorio. Reinicia Spring Boot después de cambiar las variables.

## Flujo del cliente

1. Selecciona bajar de peso, subir masa muscular o recomposición corporal.
2. Ingresa su estatura en cm y peso en kg.
3. Elige un atleta.
4. Ingresa pecho, brazo, cintura, muslo y pantorrilla en cm.
5. El sistema activa el seguimiento y guarda seis indicadores, seis mediciones iniciales y la referencia elegida en una sola transacción.

Las metas anteriores conservan sus registros. Una propuesta o meta activa anterior puede completar el nuevo onboarding. Una solicitud repetida con el mismo identificador devuelve la misma meta y conserva una única configuración.

El cliente puede registrar nuevas medidas desde Registro diario. Una medición para el mismo indicador y fecha actualiza el registro de ese día. Ejercicio, alimentación y sueño están disponibles como registros complementarios.

## Comparación y proyección

El catálogo contiene Arnold Schwarzenegger, Chris Bumstead, Ronnie Coleman, David Laid y Jeff Seid. Sus valores provienen de la tabla del autor del proyecto, son aproximados y se muestran con esa procedencia.

[AthleteComparison.java](src/main/java/ec/ritmo/AthleteComparison.java) calcula en Spring Boot la diferencia entre la medida del atleta y la última medición del cliente. Las unidades y la zona corporal se relacionan automáticamente por identificadores.

[BodyProgress.java](src/main/java/ec/ritmo/BodyProgress.java) calcula el avance por zona:

```text
brecha inicial = |referencia − medida inicial|
brecha actual = |referencia − última medida|
progreso = (1 − brecha actual / brecha inicial) × 100
```

El porcentaje se limita entre 0 y 100. Si la medida inicial ya coincide, esa zona empieza en 100 %. El progreso general es el promedio de las seis zonas, con el mismo peso para cada una.

La proyección requiere mediciones de fechas distintas. Se calcula la reducción diaria de la brecha entre registros consecutivos. El rango de días usa los ritmos positivos mínimo y máximo observados y supone que esos ritmos se mantienen. Si la última medición se aleja o no cambia, se muestra esa condición y la proyección queda pendiente. Con un único intervalo, ambos extremos del rango coinciden.

Por ejemplo, una referencia de brazo de 56 cm, inicial de 50 cm y medición de 51 cm siete días después da una brecha de 5 cm, un progreso de 16,67 % y una proyección de 35 días al mismo ritmo.

## Código y rutas

- [app/onboarding.tsx](app/onboarding.tsx) contiene los pasos iniciales en React.
- [app/body-dashboard.tsx](app/body-dashboard.tsx) muestra los resultados calculados por Java.
- [RitmoController.java](src/main/java/ec/ritmo/RitmoController.java) recibe las solicitudes.
- [OnboardingService.java](src/main/java/ec/ritmo/OnboardingService.java) valida los datos y solicita la transacción de configuración.
- [Commands.java](src/main/java/ec/ritmo/Commands.java) valida los registros diarios antes de guardarlos.
- `GET /api/onboarding` devuelve el catálogo.
- `POST /api/onboarding` configura el seguimiento.
- `GET /api/metas/{metaId}/athlete` devuelve la comparación.

## Verificación y producción

```powershell
npm.cmd run check
npm.cmd run build
.\mvnw.cmd clean package
java -jar target/ritmo-mvc-1.0.0.jar
```

El JAR sirve la interfaz y la API en [localhost:8080](http://localhost:8080). También se incluye un Dockerfile. Las variables de Supabase deben configurarse en el servidor del despliegue.

Las pruebas de Java se ejecutan con `.\mvnw.cmd test`. Para probar una instancia local en modo demostración, ejecuta `npm run test:flujo -- http://localhost:8080`.

[Video de la entrega anterior](https://youtu.be/nrtwgpJnF4k). El video corresponde a una versión anterior del proyecto.

## Seguimiento del avance

El [tablero de Jira](https://migueland2208.atlassian.net/jira/software/projects/RITMO/boards/1) reúne las funciones implementadas, la preparación de la entrega y las mejoras pendientes del Progreso 2. Las actividades se registraron al organizar esta revisión; no representan un historial previo de trabajo en Jira.
