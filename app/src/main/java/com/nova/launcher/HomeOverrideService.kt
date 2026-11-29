package com.nova.launcher

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent

/**
 * Google TV ana ekranı öne geldiğinde Nova Launcher'ı açar.
 * Cihazdaki diğer "ana ekran" uygulamalarını kendisi bulur.
 */
class HomeOverrideService : AccessibilityService() {

    private var homePackages: Set<String> = emptySet()
    private val otherPackages = HashSet<String>()
    private var lastLaunch = 0L

    override fun onServiceConnected() {
        homePackages = findHomePackages()
    }

    private fun findHomePackages(): Set<String> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return packageManager.queryIntentActivities(intent, 0)
            .map { it.activityInfo.packageName }
            .filter { it != packageName }
            .toSet()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName || pkg in otherPackages) return

        if (pkg !in homePackages) {
            homePackages = findHomePackages()
            if (pkg !in homePackages) {
                otherPackages.add(pkg)
                return
            }
        }

        val now = SystemClock.elapsedRealtime()
        if (now - lastLaunch < 800) return
        lastLaunch = now

        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        )
    }

    override fun onInterrupt() {}
}
