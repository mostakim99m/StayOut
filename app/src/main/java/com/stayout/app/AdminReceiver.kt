package com.stayout.app

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent

/** Device admin = uninstall protection + "turn screen off" when a lock starts. */
class AdminReceiver : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        "Turning this off removes StayOut's uninstall protection."
}

object Admin {
    fun component(c: Context) = ComponentName(c, AdminReceiver::class.java)

    private fun dpm(c: Context) = c.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager

    fun isActive(c: Context): Boolean = dpm(c).isAdminActive(component(c))

    fun requestIntent(c: Context): Intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
        .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, component(c))
        .putExtra(
            DevicePolicyManager.EXTRA_ADD_EXPLANATION,
            "Stops StayOut from being uninstalled, and lets it turn the screen off when a lock starts."
        )

    fun lockNow(c: Context) {
        try {
            if (isActive(c)) dpm(c).lockNow()
        } catch (e: SecurityException) {
            // not allowed; ignore
        }
    }
}
