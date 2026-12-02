# GAJA · Informe de seguridad

Sprint 4 · Equipo 3 · Desarrollo de Aplicaciones Móviles

## 1. Alcance

Este informe resume los controles de seguridad de la app GAJA y de sus tres microservicios (`usuarios-service`, `espacios-service` y `reservas-service`), y los resultados de las pruebas de abuso que se hicieron contra ellos. La seguridad se aplica en los servicios; la app solo guarda el token y lo envía en cada petición.

## 2. Controles aplicados

| Control | Cómo funciona | Dónde |
|---|---|---|
| Contraseñas | Se guardan con BCrypt, nunca en texto plano | `usuarios-service` |
| Sesión con JWT | El login entrega un token firmado que expira a las 12 horas (`JWT_EXPIRATION_HOURS`). El servicio no arranca si `JWT_SECRET` falta o tiene menos de 32 caracteres | Los 3 servicios |
| Cierre de sesión | "Cerrar sesión" invalida el token en los tres servicios; una sesión cerrada no se puede usar ni renovar | Los 3 servicios |
| Control por rol | Los endpoints de administrador responden 403 a cualquier otro rol | Los 3 servicios |
| Datos de otras personas | Un usuario solo ve y modifica lo suyo; el administrador puede ver todo | Los 3 servicios |
| Bloqueo de cuenta | Tras 5 intentos fallidos la cuenta se bloquea 15 minutos, incluso con la clave correcta. También aplica a correos que no existen | `usuarios-service` |
| Estado del perfil | Solo un perfil aprobado inicia sesión; pendiente, rechazado o desactivado reciben 403 con el motivo | `usuarios-service` |
| Recuperación de contraseña | Código de 8 caracteres guardado solo como hash, de un solo uso, vence a los 30 minutos y se invalida tras 5 intentos incorrectos. Máximo 3 solicitudes por hora | `usuarios-service` |
| Registro de acciones | Inicios de sesión (correctos, fallidos y bloqueados), cierres de sesión y acciones críticas, legibles solo por el administrador | `usuarios-service` |
| Validación de entradas | Largos máximos, formato de correo y rangos; las entradas inválidas devuelven 400 | Los 3 servicios |
| Errores sin detalles internos | Un error no previsto responde 500 con un mensaje genérico, sin textos de excepción, rutas ni datos de conexión | Los 3 servicios |
| Consultas a la base | Todas usan Spring Data JPA (métodos derivados); no hay SQL armado con texto del usuario ni `@Query` | Los 3 servicios |
| Secretos | Claves de Supabase, del token, del correo y la cuenta de servicio de Firebase (notificaciones push) en variables de entorno de Render; ninguna en el repositorio ni en su historial (revisado commit por commit en los dos repositorios). Los `.env.example` solo tienen valores de ejemplo | Los 3 servicios |
| CORS acotado | Cada servicio define `CorsConfig`: los orígenes web permitidos salen de la variable `CORS_ALLOWED_ORIGINS`. Sin esa variable (estado actual en Render) no se permite ningún origen web. La app Android no usa CORS | Los 3 servicios |
| App Android | Token guardado cifrado (AES-GCM con llave del Android Keystore), sin tráfico http, y sin URLs con correos en los registros del sistema | App |

## 3. Pruebas de abuso

Las pruebas son automáticas (JUnit con MockMvc) y se ejecutan con `mvn test` en la carpeta de cada servicio. La columna "Respuesta esperada" es la que el servicio debe dar; si no la da, la prueba falla.

### 3.1 Cadete llamando rutas de administrador

| Caso | Respuesta esperada | Prueba |
|---|---|---|
| Listar usuarios, aprobar, desactivar y eliminar un perfil | 403 | `SeguridadApiTest` (usuarios) |
| Leer la auditoría | 403 | `AbusoApiTest` (usuarios) |
| Crear categorías y espacios, cambiar la disponibilidad, borrar espacios, y crear o borrar bloqueos | 403 | `SeguridadApiTest` (espacios) |
| Listar todas las reservas, cambiar su estado, editar las reglas, y ver o resolver incidencias | 403 | `SeguridadApiTest` (reservas) |
| Borrar un espacio sin token | 401 | `SeguridadApiTest` (espacios) |

### 3.2 Tokens falsos, ajenos o vencidos

| Caso | Respuesta esperada | Prueba |
|---|---|---|
| Sin token | 401 | `SeguridadApiTest` (los 3 servicios) |
| Token alterado | 401 | `SeguridadApiTest` (los 3 servicios) |
| Token firmado con otra clave | 401 | `SeguridadApiTest` (los 3 servicios) |
| Token vencido | 401 | `SeguridadApiTest` (los 3 servicios) |
| Token sin firma (algoritmo `none`) | 401 | `AbusoApiTest` |
| Cambiar el rol dentro del token (de Cadete a Administrador) | 401 | `AbusoApiTest` |
| Esquemas distintos de Bearer (`Basic`, `Bearer` vacío, `Bearer null`) | 401 | `AbusoApiTest` |
| Token de una sesión ya cerrada | 401 | `SeguridadAvanzadaApiTest`, `SesionVigenteApiTest` |
| Renovar un token de una sesión cerrada, o sin token | 401 | `SeguridadAvanzadaApiTest` |
| Cuenta desactivada: pierde sus sesiones y no puede renovar | 401 | `SeguridadAvanzadaApiTest` |

### 3.3 Datos de otro usuario

| Caso | Respuesta esperada | Prueba |
|---|---|---|
| Ver el perfil, las sesiones o el correo de otra persona | 403 | `SeguridadApiTest`, `AbusoApiTest` (usuarios) |
| Modificar los datos o la contraseña de otra persona | 403 | `AbusoApiTest` |
| Ver las reservas y alertas de otra persona | 403 | `SeguridadApiTest` (reservas) |
| Reservar o cancelar en nombre de otra persona | 403 | `SeguridadApiTest` (reservas) |
| Consultar el propio perfil | 200 | `SeguridadApiTest` (usuarios) |

### 3.4 Entradas con inyección y entradas inválidas

| Caso | Respuesta esperada | Prueba |
|---|---|---|
| Inyección SQL en el login (`' OR '1'='1`, `'--`, `DROP TABLE`) | 401 | `AbusoApiTest` |
| Inyección SQL en parámetros de consulta (correo, estado, rol, acción) | 404, 400 o lista vacía; nunca datos de más | `AbusoApiTest` |
| Registrarse eligiendo estado, id o rol Administrador | Perfil creado como PENDIENTE con id propio; rol Administrador devuelve 400 | `AbusoApiTest` |
| Campos de 10.000 caracteres (nombre, contraseña, correo) | 400 | `AbusoApiTest` |
| JSON mal formado | 400, sin detalles internos | `AbusoApiTest`, `ErroresApiTest` |
| Id que no es un número | 400, sin detalles internos | `AbusoApiTest`, `ErroresApiTest` |
| Reservas con correo inválido, motivo largo o reglas fuera de rango | 400 | `RequestValidationTest` (reservas) |
| Código de recuperación incorrecto (5 veces), reutilizado o contraseña nueva muy corta | 400 | `SeguridadAvanzadaApiTest` |

### 3.5 Fuerza bruta y límites

| Caso | Respuesta esperada | Prueba |
|---|---|---|
| 5 inicios de sesión fallidos y un sexto con la clave correcta | 429 | `SeguridadAvanzadaApiTest` |
| 5 solicitudes de código de recuperación en una hora | Responde 200 igual, pero solo se envían 3 códigos | `SeguridadAvanzadaApiTest` |

### 3.6 Otros casos que cubren las pruebas

| Caso | Respuesta esperada | Prueba |
|---|---|---|
| Ruta que no existe | 404 con el formato del servicio | `AbusoApiTest`, `ErroresApiTest` |
| Método no permitido | 405 | `AbusoApiTest` |
| Contenido que no es JSON | 415 | `AbusoApiTest` |
| Error inesperado | 500 genérico, sin contraseñas, cadenas de conexión ni nombres de excepción | `AbusoApiTest` |
| Falla del servicio de usuarios al validar una sesión desde espacios o reservas | Se aplica la política configurada (`SESION_PERMITIR_SI_FALLA`) | `SesionRemotaTest` |

Los casos de abuso de las secciones 3.1 a 3.4 responden 401, 403 o 400. Las únicas respuestas distintas son 404, 405, 415, 429 y 500, y corresponden a rutas que no existen, métodos o contenidos no admitidos, bloqueo por intentos y errores internos ocultos.

## 4. Resultado de la ejecución

Se corrió `mvn test` en cada servicio el 1 de diciembre de 2026. Los tres terminaron con `BUILD SUCCESS`.

| Servicio | Pruebas ejecutadas | Fallidas | Con error | Omitidas |
|---|---|---|---|---|
| `usuarios-service` | 91 | 0 | 0 | 0 |
| `espacios-service` | 25 | 0 | 0 | 0 |
| `reservas-service` | 74 | 0 | 0 | 0 |
| **Total** | **190** | **0** | **0** | **0** |

Las pruebas de abuso de la sección 3 forman parte de esas pruebas y todas pasaron.

## 5. Límites y pendientes

- Las pruebas de inyección SQL están en `usuarios-service`. En espacios y reservas la protección es que ninguna consulta se arma con texto del usuario; no tienen una prueba propia de inyección.
- El límite de intentos aplica al login y a la recuperación de contraseña. Los demás endpoints no tienen límite de peticiones por usuario.
- HTTPS lo entrega Render en las tres URL públicas; los servicios no manejan certificados propios. La app ya no permite tráfico http.
- El archivo de firma de la app (`gaja-release.jks`) estuvo subido al repositorio de la app entre el 25 y el 26 de noviembre y sigue en su historial, aunque ya no está en el código actual. Las contraseñas de firma nunca se subieron. Por eso el APK v1.1 se firma con un keystore nuevo, guardado fuera del repositorio, y el anterior no se usa.
- La app Android se prueba a mano en un celular real; en el código de la app hay pruebas unitarias del manejo de sesión (`AuthSessionTest`).
- El APK de release se genera sin ofuscación ni reducción de código (R8 desactivado). Con la optimización parcial de R8 la app se cerraba al abrirla en un celular real, así que se prefirió un APK estable. Activarlo con todas sus reglas queda como mejora futura.
