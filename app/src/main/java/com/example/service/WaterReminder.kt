package com.example.service

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.data.AppRepository
import com.example.ui.theme.*
import java.util.Calendar

/** Daytime drink-water reminder (8 AM to 9 PM). */
class WaterReminder : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val prefs = AppRepository.getDeviceProtectedPrefs(context)
        if (!prefs.getBoolean(KEY_ON, false)) return
        if (Calendar.getInstance().get(Calendar.HOUR_OF_DAY) in START_HOUR..END_HOUR) notifyUser(context)
        scheduleNext(context)
    }

    private fun notifyUser(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Water Reminder", NotificationManager.IMPORTANCE_HIGH)
            )
        }
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("পানি খাওয়ার সময়")
            .setContentText("এক গ্লাস পানি খান।")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(ID, notification)
        } catch (_: SecurityException) {
            // notification permission removed
        }
    }

    companion object {
        private const val KEY_ON = "water_reminder_on"
        private const val KEY_MINUTES = "water_reminder_minutes"
        private const val KEY_NEXT = "water_reminder_next"
        private const val CHANNEL = "water_reminder"
        private const val ID = 4201
        private const val START_HOUR = 8
        private const val END_HOUR = 21

        private fun alarmIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context, ID, Intent(context, WaterReminder::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        private fun setAlarm(context: Context, time: Long) {
            context.getSystemService(AlarmManager::class.java)
                .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, alarmIntent(context))
        }

        private fun scheduleNext(context: Context) {
            val prefs = AppRepository.getDeviceProtectedPrefs(context)
            val next = Calendar.getInstance()
            next.add(Calendar.MINUTE, prefs.getInt(KEY_MINUTES, 120))
            val hour = next.get(Calendar.HOUR_OF_DAY)
            val tooLate = hour > END_HOUR || (hour == END_HOUR && next.get(Calendar.MINUTE) > 0)
            if (hour < START_HOUR || tooLate) {
                if (tooLate) next.add(Calendar.DAY_OF_YEAR, 1)
                next.set(Calendar.HOUR_OF_DAY, START_HOUR)
                next.set(Calendar.MINUTE, 0)
            }
            prefs.edit().putLong(KEY_NEXT, next.timeInMillis).apply()
            setAlarm(context, next.timeInMillis)
        }

        /** Restores the alarm after reboot or update without restarting the countdown. */
        fun ensure(context: Context) {
            val prefs = AppRepository.getDeviceProtectedPrefs(context)
            if (!prefs.getBoolean(KEY_ON, false)) return
            val next = prefs.getLong(KEY_NEXT, 0L)
            if (next > 0L) setAlarm(context, next) else scheduleNext(context)
        }

        @Composable
        fun SwitchRow() {
            val context = LocalContext.current
            val prefs = remember { AppRepository.getDeviceProtectedPrefs(context) }
            var on by remember { mutableStateOf(prefs.getBoolean(KEY_ON, false)) }
            var minutes by remember { mutableStateOf(prefs.getInt(KEY_MINUTES, 120)) }

            fun setOn(value: Boolean) {
                on = value
                prefs.edit().putBoolean(KEY_ON, value).apply()
                if (value) scheduleNext(context)
                else context.getSystemService(AlarmManager::class.java).cancel(alarmIntent(context))
            }

            val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                if (granted) setOn(true)
                else Toast.makeText(context, "Notification permission needed", Toast.LENGTH_SHORT).show()
            }

            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 16.dp),
                color = CardDark,
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f).clickable {
                            minutes = when (minutes) { 120 -> 60; 60 -> 90; else -> 120 }
                            prefs.edit().putInt(KEY_MINUTES, minutes).apply()
                            if (on) scheduleNext(context)
                        }
                    ) {
                        Text("Water Reminder", color = Color.White, fontSize = 15.sp)
                        val label = when (minutes) { 60 -> "1 hour"; 90 -> "1.5 hours"; else -> "2 hours" }
                        Text("Every $label, 8 AM - 9 PM (tap to change)", color = TextSecondary, fontSize = 12.sp)
                    }
                    Switch(
                        checked = on,
                        onCheckedChange = { value ->
                            if (value && Build.VERSION.SDK_INT >= 33 &&
                                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                            ) {
                                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                setOn(value)
                            }
                        }
                    )
                }
            }
        }
    }
}
