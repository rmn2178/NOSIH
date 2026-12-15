package com.nosih.engine

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/** Checks whether a permission is declared in the app's merged AndroidManifest. */
internal object ManifestPermissions {
    fun hasDeclared(context: Context, permission: String): Boolean {
        val pm = context.packageManager ?: return false
        val pkg = context.packageName ?: return false
        val info = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS)
            }
        }.getOrNull()
        return info?.requestedPermissions?.contains(permission) == true
    }
}
