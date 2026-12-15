package com.example.movemais

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Serviço em primeiro plano (tipo "location"): mantém o GPS e o cronômetro
 * funcionando com a tela apagada ou o app em segundo plano, mostrando uma
 * notificação fixa com tempo e distância.
 *
 * IMPORTANTE: só inicie depois que a permissão de localização foi concedida
 * (no Android 14+ iniciar sem ela gera SecurityException).
 */
class RunTrackingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var ticker: Job? = null
    private var client: FusedLocationProviderClient? = null
    private var callback: LocationCallback? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!hasLocationPermission()) {
            stopSelf()
            return START_NOT_STICKY
        }

        try {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, buildNotification(RunTracker.data.value), type
            )
        } catch (e: SecurityException) {
            stopSelf()
            return START_NOT_STICKY
        }

        RunTracker.start() // não faz nada se a corrida já estiver ativa
        startLocationUpdates()
        startTicker()

        // Se o sistema matar o processo, a corrida (em memória) se perde: não reinicia sozinho.
        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates() {
        if (callback != null) return

        // Sem setMinUpdateDistanceMeters: precisamos de leituras mesmo parado,
        // senão a auto-pausa nunca detectaria que o corredor parou.
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 2000L)
            .setMinUpdateIntervalMillis(1000L)
            .build()

        val cb = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                for (loc in result.locations) RunTracker.onLocation(loc)
            }
        }

        val c = LocationServices.getFusedLocationProviderClient(this)
        try {
            c.requestLocationUpdates(request, cb, Looper.getMainLooper())
            client = c
            callback = cb
        } catch (e: SecurityException) {
            stopSelf()
        }
    }

    private fun startTicker() {
        if (ticker?.isActive == true) return
        val manager = getSystemService(NotificationManager::class.java)
        ticker = scope.launch {
            while (isActive) {
                RunTracker.tick()
                manager.notify(NOTIFICATION_ID, buildNotification(RunTracker.data.value))
                delay(1000)
            }
        }
    }

    override fun onDestroy() {
        callback?.let { client?.removeLocationUpdates(it) }
        callback = null
        client = null
        scope.cancel()
        super.onDestroy()
    }

    // ------------------------------------------------------------ notificação

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Corrida em andamento",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Mostra o tempo e a distância enquanto você corre"
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(run: RunData): Notification {
        val status = when {
            run.state == RunState.PAUSED && run.autoPaused -> "Pausa automática"
            run.state == RunState.PAUSED -> "Pausado"
            else -> "Correndo"
        }
        val text = String.format(
            NotifLocale, "%s • %.2f km",
            notifTime(run.elapsedSeconds), run.distanceMeters / 1000.0
        )

        val launch = packageManager.getLaunchIntentForPackage(packageName)
        val pending = launch?.let {
            PendingIntent.getActivity(
                this, 0, it,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            // Troque por um ícone seu (monocromático) em res/drawable
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("MoveMais • $status")
            .setContentText(text)
            .setContentIntent(pending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED

    companion object {
        private const val CHANNEL_ID = "run_tracking"
        private const val NOTIFICATION_ID = 1001
        private val NotifLocale: Locale = Locale.forLanguageTag("pt-BR")

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context, Intent(context, RunTrackingService::class.java)
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, RunTrackingService::class.java))
        }

        private fun notifTime(totalSeconds: Int): String {
            val h = totalSeconds / 3600
            val m = (totalSeconds % 3600) / 60
            val s = totalSeconds % 60
            return if (h > 0) String.format(NotifLocale, "%d:%02d:%02d", h, m, s)
            else String.format(NotifLocale, "%02d:%02d", m, s)
        }
    }
}