package com.bot.telegram.constructor.runtime

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.bot.telegram.constructor.MainActivity

class BotRuntimeService : Service() {

    companion object {
        const val CHANNEL_ID = "constructor_bots_runtime"
        const val NOTIFICATION_ID = 2026

        const val ACTION_STOP_ALL = "com.bot.telegram.constructor.STOP_ALL_BOTS"
        const val ACTION_STOP = "com.bot.telegram.constructor.STOP_BOT"
        const val ACTION_PAUSE = "com.bot.telegram.constructor.PAUSE_BOT"
        const val ACTION_RESUME = "com.bot.telegram.constructor.RESUME_BOT"
        const val ACTION_UPDATE = "com.bot.telegram.constructor.UPDATE_NOTIFICATION"

        const val EXTRA_BOT_NAMES = "extra_bot_names"
        const val EXTRA_PROJECT_ID = "extra_project_id"

        fun startService(context: Context, botNames: List<String>) {
            val intent = Intent(context, BotRuntimeService::class.java).apply {
                action = ACTION_UPDATE
                putStringArrayListExtra(EXTRA_BOT_NAMES, ArrayList(botNames))
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun updateNotification(context: Context) {
            val intent = Intent(context, BotRuntimeService::class.java).apply {
                action = ACTION_UPDATE
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Exception) {}
        }

        fun stopService(context: Context) {
            val intent = Intent(context, BotRuntimeService::class.java)
            context.stopService(intent)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val initialNotif = buildNotification(emptyList())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, initialNotif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, initialNotif)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action

        when (action) {
            ACTION_STOP_ALL -> {
                val activeBots = BotProcessManager.runningBots.value.filter {
                    it.value.status == BotStatus.RUNNING || it.value.status == BotStatus.PAUSED
                }.keys.toList()
                for (id in activeBots) {
                    BotProcessManager.stopBot(this, id)
                }
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_STOP -> {
                val projectId = intent.getStringExtra(EXTRA_PROJECT_ID)
                if (projectId != null) {
                    BotProcessManager.stopBot(this, projectId)
                }
            }

            ACTION_PAUSE -> {
                val projectId = intent.getStringExtra(EXTRA_PROJECT_ID)
                if (projectId != null) {
                    BotProcessManager.pauseBot(this, projectId)
                }
            }

            ACTION_RESUME -> {
                val projectId = intent.getStringExtra(EXTRA_PROJECT_ID)
                if (projectId != null) {
                    BotProcessManager.resumeBot(this, projectId)
                }
            }
        }

        val activeBots = BotProcessManager.runningBots.value.values.filter {
            it.status == BotStatus.RUNNING || it.status == BotStatus.PAUSED || it.status == BotStatus.STARTING
        }.toList()

        if (activeBots.isEmpty()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification(activeBots)
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, notification)

        return START_STICKY
    }

    private fun buildNotification(activeBots: List<BotRuntimeState>): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val pendingOpenApp = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notifBuilder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(com.bot.telegram.constructor.R.drawable.ic_bot_robot)
            .setOngoing(true)
            .setContentIntent(pendingOpenApp)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)

        if (activeBots.isEmpty()) {
            notifBuilder.setContentTitle("Constructor: Фоновый запуск ботов")
            notifBuilder.setContentText("Служба активна...")
            return notifBuilder.build()
        }

        if (activeBots.size == 1) {
            val single = activeBots.first()
            val isPaused = single.status == BotStatus.PAUSED
            val statusLabel = if (isPaused) "Пауза" else if (single.status == BotStatus.STARTING) "Запуск..." else "RUNNING"
            val uptimeSec = if (single.startedAt > 0) ((System.currentTimeMillis() - single.startedAt) / 1000).coerceAtLeast(0) else 0
            val uptimeStr = String.format(java.util.Locale.ROOT, "%02d:%02d", uptimeSec / 60, uptimeSec % 60)

            notifBuilder.setContentTitle("Constructor: ${single.projectName} (${single.language})")
            if (isPaused) {
                notifBuilder.setContentText("Статус: $statusLabel • Время: $uptimeStr")
                notifBuilder.setUsesChronometer(false)
            } else {
                notifBuilder.setContentText("Статус: $statusLabel")
                if (single.startedAt > 0) {
                    notifBuilder.setWhen(single.startedAt)
                    notifBuilder.setShowWhen(true)
                    notifBuilder.setUsesChronometer(true)
                }
            }

            val reqBase = Math.abs(single.projectId.hashCode() % 100000)

            if (isPaused) {
                // Button 1: ▶ Resume
                val resumeIntent = Intent(this, BotRuntimeService::class.java).apply {
                    this.action = ACTION_RESUME
                    putExtra(EXTRA_PROJECT_ID, single.projectId)
                }
                val pendingResume = PendingIntent.getService(
                    this,
                    reqBase * 10 + 1,
                    resumeIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                notifBuilder.addAction(android.R.drawable.ic_media_play, "Продолжить", pendingResume)
            } else {
                // Button 1: ⏸ Pause
                val pauseIntent = Intent(this, BotRuntimeService::class.java).apply {
                    this.action = ACTION_PAUSE
                    putExtra(EXTRA_PROJECT_ID, single.projectId)
                }
                val pendingPause = PendingIntent.getService(
                    this,
                    reqBase * 10 + 2,
                    pauseIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                notifBuilder.addAction(android.R.drawable.ic_media_pause, "Пауза", pendingPause)
            }

            // Button 2: ⏹ Stop
            val stopIntent = Intent(this, BotRuntimeService::class.java).apply {
                this.action = ACTION_STOP
                putExtra(EXTRA_PROJECT_ID, single.projectId)
            }
            val pendingStop = PendingIntent.getService(
                this,
                reqBase * 10 + 3,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            notifBuilder.addAction(android.R.drawable.ic_menu_close_clear_cancel, "Остановить", pendingStop)

        } else {
            // Multiple bots running
            val runningCount = activeBots.count { it.status == BotStatus.RUNNING }
            val pausedCount = activeBots.count { it.status == BotStatus.PAUSED }
            val names = activeBots.joinToString(", ") { it.projectName }

            notifBuilder.setContentTitle("Constructor: Ботов активно (${activeBots.size})")
            notifBuilder.setContentText(if (pausedCount > 0) "Выполняется: $runningCount, Пауза: $pausedCount ($names)" else "Активны: $names")

            val stopAllIntent = Intent(this, BotRuntimeService::class.java).apply {
                this.action = ACTION_STOP_ALL
            }
            val pendingStopAll = PendingIntent.getService(
                this,
                99999,
                stopAllIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            notifBuilder.addAction(android.R.drawable.ic_menu_close_clear_cancel, "Остановить всех", pendingStopAll)
        }

        return notifBuilder.build()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Фоновый запуск Telegram-ботов",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Уведомления о работающих ботах в фоновом режиме"
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }
}
