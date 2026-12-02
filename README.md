# GAJA · Reserva de espacios deportivos

Aplicación móvil Android para solicitar y consultar la reserva de espacios deportivos (canchas, gimnasios y recintos). Desarrollada en Kotlin con Jetpack Compose como proyecto de la asignatura **Desarrollo de Aplicaciones Móviles (DSY1105)**.

**Link Trello**
https://trello.com/invite/b/6aa1ceeb2a571c1c37ebe421/ATTI0431bfec356275823e26300420aa7227A4B89F4A/gaja

**Equipo 3**

| Integrante | Módulo |
|---|---|
| Josefa Gaete | Acceso, sesión y roles; Mis reservas |
| Angella Caiozzi | Inicio, espacios y ubicación; seguridad |
| Gabriel Alcalá | Formulario de reserva y reservas |
| Almendra Vera | Base de datos, componentes reutilizables, administrador y pruebas |

## Cómo está armado

La app Android se conecta a tres microservicios Spring Boot (repositorio **GAJA-microservicios**), desplegados en Render. Cada servicio tiene su propio esquema en Supabase (PostgreSQL).

| Servicio | Qué hace | URL |
|---|---|---|
| `usuarios-service` | Perfiles, login, estados del perfil, recuperación de contraseña, soporte, sesiones y registro de acciones | https://gaja-usuarios.onrender.com |
| `espacios-service` | Espacios, categorías y bloqueos de agenda | https://gaja-espacios.onrender.com |
| `reservas-service` | Reservas, alertas, incidencias, reportes y reglas de reserva | https://gaja-reservas.onrender.com |

En el teléfono solo se guarda la sesión (en almacenamiento cifrado), la foto de perfil y el modo claro u oscuro.

> Render apaga los servicios cuando no hay uso: la primera petición después de un rato puede tardar en responder. La app muestra un estado de carga mientras espera.

## Funcionalidades

**Acceso**
- Inicio de sesión con correo y contraseña. No se elige rol: cada cuenta entra con el rol que tiene registrado y una cuenta Administrador abre el panel de administración.
- Crear perfil desde el login: queda pendiente hasta que el administrador lo aprueba.
- Un perfil pendiente, rechazado, desactivado o bloqueado no entra y el mensaje explica por qué.
- Recuperar acceso: se envía un código por correo, de un solo uso y con vencimiento, y luego se restablece la contraseña.

**Cadete, Oficial, Oficial de semana e Institución externa**
- Inicio con buscador, categorías, carrusel de espacios y "Cerca de mí" (permiso de ubicación).
- Búsqueda con filtros por nombre, categoría y disponibilidad.
- Calendario por espacio con horas libres, reservadas, bloqueadas y pasadas.
- Reserva con hora de inicio y de término (08:00 a 23:00, horas completas), validada en la app y en el servicio.
- Mis reservas con el detalle de cada estado: cancelar con el plazo que fije el administrador y quitar de la lista las ya finalizadas.
- Alertas dentro de la app por cada cambio en una reserva, y correo por aprobación, rechazo, recordatorio y nueva solicitud.
- Calendario con disponibilidad real: libre, ocupado, bloqueado y "Tu reserva". El del usuario y la agenda del administrador muestran lo mismo.
- Perfil: foto, datos personales, cambiar contraseña (pide la actual), notificaciones con preferencias guardadas, historial y estadísticas de uso, ayuda y soporte con seguimiento de la solicitud, y modo oscuro.
- Nueva solicitud de ayuda y seguimiento: el usuario ve la respuesta del administrador.
- Estados vacío, de carga y de error en todas las pantallas, incluida la espera por el arranque en frío de Render y la pantalla sin conexión.

**Administrador**
- Inicio con resumen, Agenda (bloqueos), Reservas (aprobar o rechazar con motivo) y Perfiles (aprobar, rechazar, desactivar, activar y crear usuarios).
- Al bloquear un horario que ya tiene reservas, la app lista las reservas afectadas, las marca y avisa a sus dueños. Si dos solicitudes piden el mismo horario, el servicio detecta el conflicto.
- Menú Más: Espacios y categorías, Alertas, Incidencias, Reportes diarios, semanales, mensuales y anuales por usuario y por espacio, con los horarios de mayor demanda y descarga en PDF, Soporte y contacto, Registro de sesiones y acciones, Notificaciones y Reglas de reserva (días de anticipación y plazo de cancelación; por defecto 7 días y 2 horas).

**Modo claro y oscuro**
- Un interruptor en Perfil (usuarios) y en Más (administrador). Se aplica al instante y se recuerda al cerrar la app. Detalle en `docs/GExtra5_Modo_Oscuro.md`.

**Recursos nativos**
- Ubicación y galería de fotos.

## Seguridad

La seguridad vive en los microservicios; la app solo guarda el token y lo envía en cada petición.

- **Contraseñas:** se guardan con BCrypt, nunca en texto plano.
- **Sesión con JWT:** el login entrega un token que expira a las 12 horas (`JWT_EXPIRATION_HOURS`). Se puede renovar (`/api/usuarios/renovar`) y "Cerrar sesión" lo invalida en los tres servicios.
- **Roles:** cada servicio valida el token antes de responder. Los endpoints marcados como *Admin* en la tabla de abajo responden 403 a cualquier otro rol, y un usuario solo puede leer y modificar lo suyo.
- **Bloqueo de cuenta:** tras 5 intentos fallidos la cuenta se bloquea 15 minutos (`LOGIN_MAX_INTENTOS` y `LOGIN_BLOQUEO_MINUTOS`).
- **Estados del perfil:** solo un perfil aprobado puede iniciar sesión.
- **Recuperación de contraseña:** código de 8 caracteres, guardado solo como hash, que vence a los 30 minutos y sirve una vez.
- **Registro de acciones:** inicios de sesión (correctos, fallidos y bloqueados), cierres de sesión y acciones críticas (crear, aprobar, rechazar, desactivar y eliminar perfiles, y cambios de contraseña). El administrador lo ve en "Registro de sesiones".
- **Validación de entradas:** los datos inválidos devuelven 400 con un mensaje claro y sin detalles internos.
- **Secretos:** las claves de Supabase, del token y del correo se entregan por variables de entorno en Render; no están en el repositorio ni en su historial (las claves anteriores se rotaron).
- **Conexión:** los servicios responden solo por HTTPS y aceptan peticiones únicamente de los orígenes permitidos (CORS acotado).
- **App Android:** la sesión se guarda en almacenamiento cifrado, la app no permite tráfico http (se quitó la dirección local), los registros del sistema no incluyen datos sensibles y el APK de release usa R8 (ofuscación y reducción de código).

Las pruebas de seguridad están en los servicios (`SeguridadApiTest`, `SeguridadAvanzadaApiTest`, `AbusoApiTest`, `ErroresApiTest`). Cubren a un cadete llamando rutas de administrador, tokens ajenos o vencidos, IDs de otro usuario y entradas con inyección; todos los casos responden 401, 403 o 400. El resultado está en `docs/Informe_de_Seguridad.md`.

## Endpoints

Todos usan el prefijo `https://<servicio>.onrender.com`. *Público* no necesita token, *Token* necesita sesión iniciada y *Admin* exige rol Administrador.

### usuarios-service

| Método | Ruta | Acceso |
|---|---|---|
| POST | `/api/usuarios/login` | Público |
| POST | `/api/usuarios/registro` | Público |
| POST | `/api/usuarios/recuperar` | Público |
| POST | `/api/usuarios/restablecer` | Público |
| POST | `/api/usuarios/logout` | Token |
| POST | `/api/usuarios/renovar` | Token |
| GET | `/api/usuarios/por-correo` | Token |
| GET | `/api/usuarios/{id}` | Token |
| PUT | `/api/usuarios/{id}` | Token |
| PATCH | `/api/usuarios/{id}/preferencias` | Token |
| PATCH | `/api/usuarios/{id}/password` | Token |
| GET | `/api/usuarios/{id}/sesiones` | Token |
| GET | `/api/sesion/vigente` | Token |
| POST | `/api/soporte` | Token |
| GET | `/api/soporte/mias` | Token |
| POST | `/api/usuarios` | Admin |
| GET | `/api/usuarios` | Admin |
| PATCH | `/api/usuarios/{id}/aprobar` | Admin |
| PATCH | `/api/usuarios/{id}/rechazar` | Admin |
| PATCH | `/api/usuarios/{id}/desactivar` | Admin |
| PATCH | `/api/usuarios/{id}/activar` | Admin |
| DELETE | `/api/usuarios/{id}` | Admin |
| GET | `/api/soporte` | Admin |
| PATCH | `/api/soporte/{id}/respuesta` | Admin |
| PATCH | `/api/soporte/{id}/resolver` | Admin |
| GET | `/api/auditoria` | Admin |

### espacios-service

| Método | Ruta | Acceso |
|---|---|---|
| GET | `/api/espacios` | Token |
| GET | `/api/espacios/{id}` | Token |
| GET | `/api/espacios/{id}/bloqueos` | Token |
| GET | `/api/bloqueos` | Token |
| GET | `/api/categorias` | Token |
| POST | `/api/espacios` | Admin |
| PUT | `/api/espacios/{id}` | Admin |
| PATCH | `/api/espacios/{id}/disponibilidad` | Admin |
| DELETE | `/api/espacios/{id}` | Admin |
| POST | `/api/espacios/{id}/bloqueos` | Admin |
| DELETE | `/api/bloqueos/{id}` | Admin |
| POST | `/api/categorias` | Admin |
| PUT | `/api/categorias/{id}` | Admin |
| DELETE | `/api/categorias/{id}` | Admin |

### reservas-service

| Método | Ruta | Acceso |
|---|---|---|
| POST | `/api/reservas` | Token |
| GET | `/api/reservas/usuario` | Token |
| GET | `/api/reservas/disponibilidad` | Token |
| GET | `/api/reservas/agenda` | Token |
| GET | `/api/reservas/reglas` | Token |
| PATCH | `/api/reservas/{id}/cancelar` | Token |
| PATCH | `/api/reservas/{id}/ocultar` | Token |
| GET | `/api/alertas` | Token |
| GET | `/api/alertas/no-leidas` | Token |
| PATCH | `/api/alertas/{id}/leida` | Token |
| POST | `/api/incidencias` | Token |
| GET | `/api/incidencias/usuario` | Token |
| GET | `/api/reservas` | Admin |
| PUT | `/api/reservas/reglas` | Admin |
| PATCH | `/api/reservas/{id}/estado` | Admin |
| PATCH | `/api/reservas/{id}/afectacion-bloqueo` | Admin |
| GET | `/api/incidencias` | Admin |
| GET | `/api/incidencias/pendientes/count` | Admin |
| PATCH | `/api/incidencias/{id}/resolver` | Admin |
| GET | `/api/reportes/reservas` | Admin |

## Base de datos

Supabase (PostgreSQL) con un esquema por servicio: `usuarios`, `espacios` y `reservas`. Hibernate crea las tablas al arrancar cada servicio; solo hay que ejecutar una vez `create schema` (archivos `sql/schema.sql`). El modelo completo está en el documento de Base de datos entregado con el sprint 4.

## Tecnologías

- Kotlin y Jetpack Compose con Material Design 3
- Arquitectura MVVM con `StateFlow`, repositorios con dependencias inyectadas
- Retrofit, Gson y OkHttp para hablar con los microservicios
- Room (con KSP) y almacenamiento cifrado (Jetpack Security) para la sesión
- Android mínimo: API 24 (Android 7.0)
- Microservicios: Java, Spring Boot, Spring Data JPA y Supabase (PostgreSQL), desplegados en Render

## Estructura del proyecto

```
app/src/main/java/com/example/gaja_prueba1/
├── data/          Room y clientes Retrofit (data/remote)
├── model/         Modelos y repositorios
├── validation/    Validaciones (lógica fuera de la interfaz)
├── ui/
│   ├── components/  Componentes reutilizables (GajaButton, GajaTextField, GajaChip, GajaCard, GajaSelector)
│   ├── screen/      Pantallas (screen/admin para el administrador)
│   ├── viewmodels/  ViewModels
│   └── theme/       Colores, paleta clara y oscura, tipografía y tema
└── util/          Ubicación y almacenamiento de la foto de perfil
```

## Cómo descargar y probar

**Instalar el APK (lo más simple)**
1. En este repositorio, abre **Releases** y descarga el APK firmado más reciente (v1.1).
2. Cópialo al celular, ábrelo y acepta instalar desde esta fuente.
3. Entra con alguno de los usuarios de prueba de abajo.

La app ya apunta a los servicios de Render, así que no hay que levantar nada en el computador. Guía paso a paso: `docs/Descargar_Instalar_y_Probar_GAJA_v1.1.docx`.

**Ejecutar desde Android Studio**
1. Abre el proyecto, espera a que Gradle sincronice y presiona **Run** con un celular conectado o un emulador.
2. Para probar contra servicios en tu computador, levanta los tres microservicios (ver el README del repositorio **GAJA-microservicios**) y cambia las URL de `ApiConfig` en `data/remote/ApiClient.kt`.

**Variables de entorno de los microservicios** (se configuran en Render o en tu equipo, nunca en el código)

| Variable | Para qué sirve |
|---|---|
| `SUPABASE_DB_URL`, `SUPABASE_DB_USER`, `SUPABASE_DB_PASSWORD` | Conexión a la base |
| `JWT_SECRET` | Clave con la que se firma el token |
| `JWT_EXPIRATION_HOURS` | Duración del token (12 por defecto) |
| `LOGIN_MAX_INTENTOS`, `LOGIN_BLOQUEO_MINUTOS` | Bloqueo de cuenta (5 intentos y 15 minutos por defecto) |
| `USUARIOS_SERVICE_URL`, `ESPACIOS_SERVICE_URL` | Direcciones entre servicios |
| `BREVO_API_KEY`, `SMTP_*` | Envío de correos |

### Usuarios de prueba

La contraseña de todos es `12345`. Cada correo entra con su propio rol.

| Correo | Rol / estado |
|---|---|
| admin@gaja.cl | Administrador |
| cadete@gaja.cl | Cadete |
| oficial@gaja.cl | Oficial |
| oficial.semana@gaja.cl | Oficial de semana |
| externo@gaja.cl | Institución externa |
| cadete.nuevo@gaja.cl, externo.nuevo@gaja.cl | Pendientes de aprobación |
| cadete.rechazado@gaja.cl | Rechazado |
| oficial.baja@gaja.cl | Desactivado |

## Pruebas

- App (ViewModels, repositorios, validaciones y paleta de colores):
  ```
  ./gradlew test
  ```
  La cobertura se mide con JaCoCo y el objetivo es 80 %.
- Microservicios (reglas de reserva, seguridad y abuso), desde la carpeta de cada servicio:
  ```
  mvn test
  ```
- Las pantallas se prueban a mano en un celular, usando una cuenta por rol.

## Documentación

La carpeta `docs/` tiene:

- **Manual de usuario** por rol, con capturas: `S4J8_Manual_de_usuario_GAJA.docx`.
- **Arquitectura** de la app y los microservicios: `Arquitectura_GAJA.docx`.
- **Base de datos:** modelo de tablas de los tres esquemas: `Base_de_datos_GAJA.docx`.
- **Informe de seguridad:** controles aplicados y resultado de las pruebas de abuso: `Informe_de_Seguridad.md`.
- **Descargar, instalar y probar** (APK v1.1, usuarios de prueba y servicios en Render): `Descargar_Instalar_y_Probar_GAJA_v1.1.docx`.
- Una guía por cada entrega: incidencias y alertas, reportes y reglas, pruebas unitarias, historial de reservas, login y horarios flexibles, y modo oscuro.

## Metodología de trabajo

- Desarrollo ágil en sprints, con entregas parciales y dailies en clases.
- Planificación y distribución de tareas en Trello.
- Control de versiones en GitHub, con commits por integrante y revisión entre compañeros.
