package com.example.notification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.ui.components.CustomBrandingManager
import com.example.ui.util.TerminalFormatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

data class ForegroundRadarSnapshot(
    val lastPrice: Double = 0.0,
    val price24hPercent: Double? = null,
    val change1mPercent: Double? = null,
    val futuresOnline: Boolean = false,
    val spotOnline: Boolean = false,
    val bufferSeconds: Int = 0
)

/**
 * Shared in-process bridge between TerminalViewModel and BtcRadarForegroundService.
 * Keeps the Android process in PROCESS_STATE_FOREGROUND_SERVICE so Android 12–15 Cached App Freezer
 * and Xiaomi MIUI/HyperOS never freeze the WebSocket stream or 1-second radar loop in the background.
 */
object RadarForegroundBridge {
    private val _snapshot = MutableStateFlow(ForegroundRadarSnapshot())
    val snapshot: StateFlow<ForegroundRadarSnapshot> = _snapshot.asStateFlow()

    private val _isServiceRunning = MutableStateFlow(false)
    val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

    @Volatile
    private var watchdogTickCallback: (() -> Unit)? = null

    @Volatile
    private var stoppedFromShadeCallback: (() -> Unit)? = null

    fun updateSnapshot(newSnapshot: ForegroundRadarSnapshot) {
        _snapshot.value = newSnapshot
    }

    fun setServiceRunning(running: Boolean) {
        _isServiceRunning.value = running
    }

    fun registerCallbacks(
        onWatchdogTick: () -> Unit,
        onStoppedFromShade: () -> Unit
    ) {
        watchdogTickCallback = onWatchdogTick
        stoppedFromShadeCallback = onStoppedFromShade
    }

    fun invokeWatchdogTick() {
        runCatching { watchdogTickCallback?.invoke() }
    }

    fun notifyStoppedFromShade() {
        runCatching { stoppedFromShadeCallback?.invoke() }
    }
}

class BtcRadarForegroundService : Service() {

    companion object {
        private const val FGS_CHANNEL_ID = "tsundere_btc_fgs_24x7"
        private const val FGS_CHANNEL_NAME = "Tsundere BTC · Фоновый сервис 24/7"
        private const val FGS_CHANNEL_DESC =
            "Постоянное уведомление в шторке с живой ценой BTC, удерживающее график и радар активными в фоне"
        private const val FGS_NOTIFICATION_ID = 77701
        const val ACTION_START_FOREGROUND_RADAR = "com.example.action.START_FOREGROUND_RADAR"
        const val ACTION_STOP_FOREGROUND_RADAR = "com.example.action.STOP_FOREGROUND_RADAR"

        fun start(context: Context) {
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, BtcRadarForegroundService::class.java).apply {
                action = ACTION_START_FOREGROUND_RADAR
            }
            runCatching {
                ContextCompat.startForegroundService(appCtx, intent)
            }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, BtcRadarForegroundService::class.java)
            runCatching {
                appCtx.stopService(intent)
            }
            RadarForegroundBridge.setServiceRunning(false)
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var tickerNotificationJob: Job? = null
    private var socketWatchdogJob: Job? = null

    private var cpuWakeLock: PowerManager.WakeLock? = null
    private var wifiWakeLock: WifiManager.WifiLock? = null

    override fun onCreate() {
        super.onCreate()
        ensureForegroundChannel()
        acquireBackgroundLocks()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_FOREGROUND_RADAR) {
            RadarForegroundBridge.setServiceRunning(false)
            RadarForegroundBridge.notifyStoppedFromShade()
            stopForegroundServiceCleanly()
            return START_NOT_STICKY
        }

        ensureForegroundChannel()
        acquireBackgroundLocks()

        val initialNotification = buildOngoingNotification(RadarForegroundBridge.snapshot.value)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    FGS_NOTIFICATION_ID,
                    initialNotification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(FGS_NOTIFICATION_ID, initialNotification)
            }
            RadarForegroundBridge.setServiceRunning(true)
        }

        startLoopsIfNeeded()
        return START_STICKY
    }

    private fun startLoopsIfNeeded() {
        if (tickerNotificationJob?.isActive != true) {
            tickerNotificationJob = serviceScope.launch {
                var lastRenderedSignature = ""
                while (isActive) {
                    delay(2_000L)
                    val snap = RadarForegroundBridge.snapshot.value
                    val signature = String.format(
                        Locale.US,
                        "%.1f_%.2f_%.2f_%b_%b_%d",
                        snap.lastPrice,
                        snap.price24hPercent ?: 0.0,
                        snap.change1mPercent ?: 0.0,
                        snap.futuresOnline,
                        snap.spotOnline,
                        snap.bufferSeconds / 10
                    )
                    if (signature != lastRenderedSignature) {
                        lastRenderedSignature = signature
                        updateNotificationInShade(snap)
                    }
                }
            }
        }

        if (socketWatchdogJob?.isActive != true) {
            socketWatchdogJob = serviceScope.launch {
                while (isActive) {
                    delay(12_000L)
                    acquireBackgroundLocks()
                    RadarForegroundBridge.invokeWatchdogTick()
                }
            }
        }
    }

    private fun updateNotificationInShade(snap: ForegroundRadarSnapshot) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching {
            manager.notify(FGS_NOTIFICATION_ID, buildOngoingNotification(snap))
        }
    }

    private fun buildOngoingNotification(snap: ForegroundRadarSnapshot): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            101,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, BtcRadarForegroundService::class.java).apply {
            action = ACTION_STOP_FOREGROUND_RADAR
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            102,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val priceStr = if (snap.lastPrice > 0.0) {
            TerminalFormatters.formatPrice(snap.lastPrice)
        } else {
            "Подключение к Bybit…"
        }
        val pct24Str = snap.price24hPercent?.let {
            " (${TerminalFormatters.formatPercentSigned(it)})"
        }.orEmpty()

        val title = if (snap.lastPrice > 0.0) {
            "Tsundere BTC • $priceStr$pct24Str"
        } else {
            "Tsundere BTC • Радар 24/7 активен"
        }

        val chg1mStr = snap.change1mPercent?.let {
            "1м: ${TerminalFormatters.formatPercentSigned(it)}"
        } ?: "1м: ждём"
        val mins = snap.bufferSeconds / 60
        val secs = snap.bufferSeconds % 60
        val bufStr = String.format(Locale.US, "Буфер %02d:%02d", mins, secs)
        val connStr = when {
            snap.futuresOnline && snap.spotOnline -> "Bybit Онлайн (Ф+С)"
            snap.futuresOnline -> "Bybit Онлайн (Ф)"
            else -> "Переподключение…"
        }
        val body = "$chg1mStr • $bufStr • $connStr • Радар 24/7"

        val iconBitmap = CustomBrandingManager.getNotificationIconBitmap(this)

        val builder = NotificationCompat.Builder(this, FGS_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openPendingIntent)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Остановить 24/7",
                stopPendingIntent
            )

        if (iconBitmap != null) {
            builder.setLargeIcon(iconBitmap)
        }

        return builder.build()
    }

    @Suppress("DEPRECATION")
    private fun acquireBackgroundLocks() {
        runCatching {
            if (cpuWakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                cpuWakeLock = pm?.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "TsundereBTC::ForegroundRadarCpuLock"
                )?.apply {
                    setReferenceCounted(false)
                }
            }
            if (cpuWakeLock?.isHeld == false) {
                cpuWakeLock?.acquire(12 * 60 * 60 * 1000L) // up to 12h continuous lock, renewed by watchdog
            }
        }
        runCatching {
            if (wifiWakeLock == null) {
                val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                val lockMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiWakeLock = wm?.createWifiLock(lockMode, "TsundereBTC::ForegroundRadarWifiLock")?.apply {
                    setReferenceCounted(false)
                }
            }
            if (wifiWakeLock?.isHeld == false) {
                wifiWakeLock?.acquire()
            }
        }
    }

    private fun releaseBackgroundLocks() {
        runCatching {
            if (cpuWakeLock?.isHeld == true) {
                cpuWakeLock?.release()
            }
        }
        runCatching {
            if (wifiWakeLock?.isHeld == true) {
                wifiWakeLock?.release()
            }
        }
    }

    private fun stopForegroundServiceCleanly() {
        tickerNotificationJob?.cancel()
        socketWatchdogJob?.cancel()
        releaseBackgroundLocks()
        runCatching {
            stopForeground(STOP_FOREGROUND_REMOVE)
        }
        stopSelf()
    }

    override fun onDestroy() {
        RadarForegroundBridge.setServiceRunning(false)
        tickerNotificationJob?.cancel()
        socketWatchdogJob?.cancel()
        releaseBackgroundLocks()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureForegroundChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                FGS_CHANNEL_ID,
                FGS_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = FGS_CHANNEL_DESC
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            }
            manager.createNotificationChannel(channel)
        }
    }
}
