# Notificaciones de reservas en Android

Firebase Cloud Messaging (FCM) entrega avisos de aprobaciones, rechazos, cancelaciones, bloqueos y reservas próximas. La pantalla **Alertas** sigue mostrando el detalle. El aviso en el teléfono respeta las preferencias de **Perfil → Notificaciones** de la cuenta en este dispositivo.

## Activación

1. En el proyecto de Firebase del equipo, registra una app Android con el identificador `com.example.gaja_prueba1`. Deja su archivo `google-services.json` en `app/google-services.json`. Gradle aplica el plugin cuando encuentra el archivo. Sin él, la app se ejecuta con las alertas internas.
2. Habilita Firebase Cloud Messaging HTTP v1 en el proyecto de Firebase. En Render, configura `FIREBASE_SERVICE_ACCOUNT_JSON` en **reservas-service** con el contenido JSON de la cuenta de servicio del mismo proyecto. Usa la configuración secreta de Render. Mantén la clave privada fuera de Android, Git y los registros.
3. Despliega reservas-service con el cambio y comprueba que su base se actualice. Hibernate crea `dispositivos_push` y agrega campos de entrega a `alertas` con la configuración actual. Compila e instala Android con el archivo de Firebase.
4. En una cuenta de usuario de prueba, abre **Perfil → Notificaciones → Avisos en este celular** y permite los avisos del sistema. Para probar en emulador, usa una imagen con Google Play.

## Prueba en un celular

- Crea una solicitud con una cuenta de usuario. Deja la app en segundo plano y aprueba la solicitud desde el portal de administración en otro dispositivo. Comprueba el aviso de aprobación y que al tocarlo se abra **Alertas**. Repite con un rechazo.
- Para probar el recordatorio, usa una reserva de prueba futura a menos de 24 horas. El scheduler existente inspecciona la ventana en la zona **America/Santiago**. El siguiente ciclo registra el aviso si corresponde. El push vence al comenzar la reserva.
- Cierra sesión e inicia con otra cuenta en el mismo dispositivo. Comprueba que un evento de la primera cuenta solo llegue a sus dispositivos activos.
- Cambia los ajustes de reserva, recordatorios o cambios de espacio en **Perfil → Notificaciones** y repite el caso correspondiente.

## Entrega y alcance

Android actualiza su registro en segundo plano. El servicio de reservas vincula el token al correo autenticado mediante las rutas `PUT` y `DELETE /api/alertas/dispositivos/{vinculo}`. Los mensajes de FCM llevan el identificador de la alerta, el tipo y el vínculo del dispositivo. El motivo y los datos de la reserva se consultan en **Alertas**.

La entrega se procesa aproximadamente cada 30 segundos mientras el servicio está activo. Los fallos transitorios quedan pendientes para reintento y los tokens invalidados se descartan. Render gratuito suspende el servicio cuando está inactivo y el envío espera hasta que vuelva a ejecutarse. Android también puede retrasar la entrega y exige volver a abrir la app después de forzar su detención.

[Configurar FCM para Android](https://firebase.google.com/docs/cloud-messaging/android/get-started) · [Configurar el SDK Admin](https://firebase.google.com/docs/admin/setup) · [Suspensión en Render gratuito](https://render.com/docs/free#spinning-down-on-idle)
