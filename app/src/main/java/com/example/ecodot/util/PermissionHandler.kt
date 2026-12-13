package com.example.ecodot.util

import android.Manifest
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun RequestNotificationPermission() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val permissionState = rememberPermissionState(Manifest.permission.POST_NOTIFICATIONS)
        var hasRequestedPermission by rememberSaveable { mutableStateOf(false) }

        val context = androidx.compose.ui.platform.LocalContext.current
        LaunchedEffect(permissionState.status.isGranted) {
            if (permissionState.status.isGranted) {
                com.example.ecodot.notifications.EcoDotNotificationScheduler.syncAll(context)
            }
        }

        LaunchedEffect(Unit) {
            if (!hasRequestedPermission) {
                hasRequestedPermission = true
                if (!permissionState.status.isGranted) {
                    permissionState.launchPermissionRequest()
                }
            }
        }
    }
}
