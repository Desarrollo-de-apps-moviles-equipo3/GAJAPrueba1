package com.example.gaja_prueba1.notifications

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

@Composable
fun PushPermissionControl() {
    val context = LocalContext.current
    if (!ReservaPush.configured(context)) return

    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        ReservaPush.enqueue(context)
    }
    OutlinedButton(onClick = {
        ReservaPush.createChannel(context)
        val activity = context as? Activity
        val alreadyAsked = context.getSharedPreferences("gaja_push_permiso", 0)
        if (Build.VERSION.SDK_INT >= 33 && !ReservaPush.canNotify(context) &&
            (!alreadyAsked.getBoolean("solicitado", false) ||
                activity?.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) == true)
        ) {
            alreadyAsked.edit().putBoolean("solicitado", true).apply()
            request.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            val intent = if (Build.VERSION.SDK_INT >= 26) {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
            }
            context.startActivity(intent)
        }
    }) {
        Text("Avisos en este celular")
    }
}
