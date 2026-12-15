package com.example.movemais

import android.location.Location
import android.os.SystemClock
import com.google.android.gms.maps.model.LatLng
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Foto imutável do estado da corrida, observada pela tela. */
data class RunData(
    val active: Boolean = false,
    val state: RunState = RunState.IDLE,
    /** true quando a pausa foi feita pela auto-pausa (e não pelo botão). */
    val autoPaused: Boolean = false,
    val autoPauseEnabled: Boolean = false,
    val elapsedSeconds: Int = 0,
    val distanceMeters: Double = 0.0,
    val elevationGain: Double = 0.0,
    val currentPosition: LatLng? = null,
    val route: List<LatLng> = emptyList(),
    val splits: List<Int> = emptyList()
)

/**
 * Guarda todo o estado da corrida FORA da tela, para ela continuar viva
 * mesmo com a tela apagada ou o app em segundo plano.
 *
 * Quem alimenta: RunTrackingService (GPS + relógio).
 * Quem observa/controla: RunActiveScreen.
 */
object RunTracker {

    // Filtros de GPS
    private const val MAX_ACCURACY_M = 30f      // ignora leituras piores que 30 m
    private const val MIN_STEP_M = 3f           // ignora micro-oscilações
    private const val MAX_SPEED_MS = 12.0       // ignora saltos > ~43 km/h

    // Auto-pausa
    private const val PAUSE_SPEED_MS = 0.8f     // abaixo disso = parado
    private const val RESUME_SPEED_MS = 1.2f    // acima disso = voltou a se mover
    private const val PAUSE_AFTER_MS = 5_000L   // tempo parado até pausar

    private val _data = MutableStateFlow(RunData())
    val data: StateFlow<RunData> = _data.asStateFlow()

    private var active = false
    private var state = RunState.IDLE
    private var autoPaused = false
    private var autoPauseEnabled = false

    // Cronômetro baseado em elapsedRealtime (não "atrasa" com a tela apagada)
    private var accumulatedMs = 0L
    private var segmentStart: Long? = null

    private var distanceMeters = 0.0
    private var elevationGain = 0.0
    private var currentPosition: LatLng? = null
    private val route = ArrayList<LatLng>()
    private var routeSnapshot: List<LatLng> = emptyList()
    private val splits = ArrayList<Int>()
    private var lastSplitSeconds = 0

    private var lastLocation: Location? = null   // último ponto contabilizado
    private var lastAltitude: Double? = null
    private var prevRaw: Location? = null        // última leitura (para estimar velocidade)
    private var slowSince: Long? = null

    // ---------------------------------------------------------------- controle

    /** Inicia a corrida (não faz nada se já houver uma ativa). */
    @Synchronized
    fun start() {
        if (active) return
        resetValues()
        active = true
        state = RunState.RUNNING
        segmentStart = SystemClock.elapsedRealtime()
        publish()
    }

    @Synchronized
    fun pause() {
        pauseInternal(auto = false)
        publish()
    }

    @Synchronized
    fun resume() {
        resumeInternal()
        publish()
    }

    @Synchronized
    fun setAutoPause(enabled: Boolean) {
        autoPauseEnabled = enabled
        slowSince = null
        // Se desligou a auto-pausa enquanto estava pausado por ela, retoma
        if (!enabled && state == RunState.PAUSED && autoPaused) resumeInternal()
        publish()
    }

    /** Encerra e zera tudo. */
    @Synchronized
    fun finish() {
        resetValues()
        active = false
        state = RunState.IDLE
        publish()
    }

    /** Atualiza o cronômetro publicado (chamado a cada segundo). */
    @Synchronized
    fun tick() {
        if (active) publish()
    }

    // ---------------------------------------------------------------- GPS

    @Synchronized
    fun onLocation(loc: Location) {
        if (!active) return

        currentPosition = LatLng(loc.latitude, loc.longitude)
        val prev = prevRaw
        prevRaw = loc

        if (loc.hasAccuracy() && loc.accuracy > MAX_ACCURACY_M) {
            publish()
            return
        }

        if (autoPauseEnabled) {
            handleAutoPause(speedOf(loc, prev), SystemClock.elapsedRealtime())
        }

        if (state == RunState.RUNNING) accumulate(loc)
        publish()
    }

    private fun speedOf(loc: Location, prev: Location?): Float {
        if (loc.hasSpeed()) return loc.speed
        if (prev != null) {
            val dt = (loc.elapsedRealtimeNanos - prev.elapsedRealtimeNanos) / 1e9f
            if (dt > 0f) return prev.distanceTo(loc) / dt
        }
        return 2f // sem dados: assume que está em movimento
    }

    private fun handleAutoPause(speed: Float, now: Long) {
        when (state) {
            RunState.RUNNING -> {
                if (speed < PAUSE_SPEED_MS) {
                    val since = slowSince ?: now.also { slowSince = it }
                    if (now - since >= PAUSE_AFTER_MS) pauseInternal(auto = true)
                } else {
                    slowSince = null
                }
            }
            RunState.PAUSED -> {
                if (autoPaused && speed >= RESUME_SPEED_MS) resumeInternal()
            }
            else -> Unit
        }
    }

    private fun accumulate(loc: Location) {
        val point = LatLng(loc.latitude, loc.longitude)
        val last = lastLocation

        if (last == null) {
            lastLocation = loc
            lastAltitude = if (loc.hasAltitude()) loc.altitude else null
            addPoint(point)
            return
        }

        val d = last.distanceTo(loc)
        val dt = (loc.elapsedRealtimeNanos - last.elapsedRealtimeNanos) / 1e9
        if (d < MIN_STEP_M) return
        if (dt > 0 && d / dt > MAX_SPEED_MS) return

        distanceMeters += d
        lastLocation = loc
        addPoint(point)

        // Ganho de elevação (tolerância de 1 m contra ruído do altímetro)
        if (loc.hasAltitude()) {
            val prevAlt = lastAltitude
            if (prevAlt == null) {
                lastAltitude = loc.altitude
            } else {
                val delta = loc.altitude - prevAlt
                if (delta >= 1.0) {
                    elevationGain += delta
                    lastAltitude = loc.altitude
                } else if (delta <= -1.0) {
                    lastAltitude = loc.altitude
                }
            }
        }

        // Parcial a cada km completo
        val completedKm = (distanceMeters / 1000.0).toInt()
        if (completedKm > splits.size) {
            val el = elapsedSeconds()
            splits.add(el - lastSplitSeconds)
            lastSplitSeconds = el
            // TODO: anunciar a parcial por voz (TextToSpeech) se a opção "Voz" estiver ligada.
        }
    }

    // ---------------------------------------------------------------- internos

    private fun pauseInternal(auto: Boolean) {
        if (state != RunState.RUNNING) return
        val start = segmentStart
        if (start != null) accumulatedMs += SystemClock.elapsedRealtime() - start
        segmentStart = null
        state = RunState.PAUSED
        autoPaused = auto
        // Descarta o último ponto para não somar o deslocamento feito durante a pausa
        lastLocation = null
        lastAltitude = null
        slowSince = null
    }

    private fun resumeInternal() {
        if (state != RunState.PAUSED) return
        segmentStart = SystemClock.elapsedRealtime()
        state = RunState.RUNNING
        autoPaused = false
        slowSince = null
    }

    private fun addPoint(point: LatLng) {
        route.add(point)
        routeSnapshot = route.toList()
    }

    private fun elapsedSeconds(): Int {
        val running = segmentStart?.let { SystemClock.elapsedRealtime() - it } ?: 0L
        return ((accumulatedMs + running) / 1000L).toInt()
    }

    private fun resetValues() {
        autoPaused = false
        autoPauseEnabled = false
        accumulatedMs = 0L
        segmentStart = null
        distanceMeters = 0.0
        elevationGain = 0.0
        currentPosition = null
        route.clear()
        routeSnapshot = emptyList()
        splits.clear()
        lastSplitSeconds = 0
        lastLocation = null
        lastAltitude = null
        prevRaw = null
        slowSince = null
    }

    private fun publish() {
        _data.value = RunData(
            active = active,
            state = state,
            autoPaused = autoPaused,
            autoPauseEnabled = autoPauseEnabled,
            elapsedSeconds = elapsedSeconds(),
            distanceMeters = distanceMeters,
            elevationGain = elevationGain,
            currentPosition = currentPosition,
            route = routeSnapshot,
            splits = splits.toList()
        )
    }
}