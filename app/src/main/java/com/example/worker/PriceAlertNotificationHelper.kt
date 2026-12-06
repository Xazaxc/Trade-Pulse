package com.example.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

/**
 * Manages the Android NotificationChannel and safely posts background market alert notifications
 * (respecting Android 13+ POST_NOTIFICATIONS runtime permission).
 */
object PriceAlertNotificationHelper {

    const val CHANNEL_ID = "tradepulse_market_alerts"
    private const val CHANNEL_NAME = "Market Price & Technical Alerts"
    private const val CHANNEL_DESC = "Notifications for Support/Resistance breakouts, RSI overbought/oversold zones, and volume surges."

    const val EXTRA_TARGET_TV_SYMBOL = "extra_target_tv_symbol"
    const val EXTRA_TARGET_SYMBOL = "extra_target_symbol"
    const val EXTRA_SIGNAL_ACTION = "extra_signal_action"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = CHANNEL_DESC
                    enableVibration(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun buildOpenAssetIntent(
        context: Context,
        notificationId: Int,
        targetTvSymbol: String? = null,
        targetSymbol: String? = null,
        signalAction: String? = null
    ): Intent {
        val cleanTv = targetTvSymbol?.trim()?.takeIf { it.isNotBlank() }
        val cleanSym = targetSymbol?.trim()?.takeIf { it.isNotBlank() }
        val cleanAction = signalAction?.trim()?.takeIf { it.isNotBlank() }
        return Intent(context, MainActivity::class.java).apply {
            action = cleanTv?.let { "com.example.OPEN_ASSET_${it.uppercase()}" }
                ?: "com.example.OPEN_ALERT_$notificationId"
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            cleanTv?.let { putExtra(EXTRA_TARGET_TV_SYMBOL, it) }
            cleanSym?.let { putExtra(EXTRA_TARGET_SYMBOL, it) }
            cleanAction?.let { putExtra(EXTRA_SIGNAL_ACTION, it) }
        }
    }

    fun postMarketAlertNotification(
        context: Context,
        notificationId: Int,
        title: String,
        body: String,
        targetTvSymbol: String? = null,
        targetSymbol: String? = null,
        signalAction: String? = null
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannel(context)

        val openIntent = buildOpenAssetIntent(
            context = context,
            notificationId = notificationId,
            targetTvSymbol = targetTvSymbol,
            targetSymbol = targetSymbol,
            signalAction = signalAction
        )
        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pendingIntent = PendingIntent.getActivity(context, notificationId, openIntent, pendingFlags)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            true
        }.getOrDefault(false)
    }
}
