package com.example.movemais

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import kotlinx.coroutines.delay
import java.util.Locale

private val PtBr: Locale = Locale.forLanguageTag("pt-BR")

/** Porto Alegre: posição inicial do mapa até o GPS responder. */
private val DefaultMapPosition = LatLng(-30.0346, -51.2177)

/** Metas da caminhada (menores e mais "leves" que as da corrida). */

private fun Context.hasLocationPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

/**
 * Tela da CAMINHADA em andamento.
 *
 * Diferenças em relação à tela de corrida:
 * - mostra passos estimados e velocidade média (km/h), além do ritmo;
 * - mostra a intensidade da caminhada (leve / moderada / intensa);
 * - calorias calculadas por MET (dependem da velocidade);
 * - filtros de GPS ajustados para velocidades baixas (limite de 4 m/s);
 * - auto-pausa de verdade: pausa ao ficar parado e retoma ao voltar a andar;
 * - mapa com zoom mais próximo.
 *
 * Reaproveita RunState e RunSummary definidos na RunScreen.kt.
 *
 * @param weightKg peso do usuário (calorias).
 * @param strideMeters tamanho médio do passo, para estimar passos (padrão 0,75 m).
 */
@Composable
fun WalkActiveScreen(
    goal: WalkGoal = WalkGoal.FREE,
    weightKg: Double = 70.0,
    strideMeters: Double = 0.75,
    onBack: () -> Unit = {},
    onFinish: (RunSummary) -> Unit = {}
) {
    val context = LocalContext.current
    val view = LocalView.current

    var state by remember { mutableStateOf(RunState.RUNNING) }
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    var showStopDialog by remember { mutableStateOf(false) }

    var voiceOn by remember { mutableStateOf(true) }
    var autoPauseOn by remember { mutableStateOf(true) }
    var autoPaused by remember { mutableStateOf(false) }
    var slowSince by remember { mutableStateOf<Long?>(null) }
    var locked by remember { mutableStateOf(false) }

    // Parciais por km
    var splits by remember { mutableStateOf(listOf<Int>()) }
    var lastSplitSeconds by remember { mutableIntStateOf(0) }

    // ---------------- GPS ----------------
    var hasPermission by remember { mutableStateOf(context.hasLocationPermission()) }
    var distanceMeters by remember { mutableDoubleStateOf(0.0) }
    var elevationGain by remember { mutableDoubleStateOf(0.0) }
    var currentPosition by remember { mutableStateOf<LatLng?>(null) }
    val route = remember { mutableStateListOf<LatLng>() }
    var lastLocation by remember { mutableStateOf<Location?>(null) }
    var lastAltitude by remember { mutableStateOf<Double?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        hasPermission = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    }

    val requestPermission = {
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    // Ao abrir a tela, solicita o acesso ao GPS
    LaunchedEffect(Unit) {
        if (!hasPermission) requestPermission()
    }

    // Se o usuário voltar das configurações com a permissão liberada, atualiza
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) hasPermission = context.hasLocationPermission()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Mantém a tela acesa durante a caminhada
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    // Ao pausar, descarta o último ponto para não somar o deslocamento da pausa
    LaunchedEffect(state) {
        if (state != RunState.RUNNING) {
            lastLocation = null
            lastAltitude = null
        }
    }

    // Atualizações de localização
    DisposableEffect(hasPermission) {
        if (!hasPermission) return@DisposableEffect onDispose { }

        val client = LocationServices.getFusedLocationProviderClient(context)
        // Sem distância mínima: a auto-pausa precisa de leituras mesmo com o usuário parado
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 2000L)
            .setMinUpdateIntervalMillis(1000L)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                for (loc in result.locations) {
                    val point = LatLng(loc.latitude, loc.longitude)
                    currentPosition = point

                    // Ignora leituras muito imprecisas
                    if (loc.hasAccuracy() && loc.accuracy > 30f) continue

                    // ---- Auto-pausa (caminhada: parado < 0,5 m/s por 6 s) ----
                    if (autoPauseOn) {
                        val speed = if (loc.hasSpeed()) loc.speed else 1f
                        val now = SystemClock.elapsedRealtime()
                        if (state == RunState.RUNNING) {
                            if (speed < 0.5f) {
                                val since = slowSince ?: now.also { slowSince = it }
                                if (now - since >= 6_000L) {
                                    state = RunState.PAUSED
                                    autoPaused = true
                                    slowSince = null
                                }
                            } else {
                                slowSince = null
                            }
                        } else if (state == RunState.PAUSED && autoPaused && speed >= 0.9f) {
                            state = RunState.RUNNING
                            autoPaused = false
                        }
                    }

                    if (state != RunState.RUNNING) continue

                    val last = lastLocation
                    if (last == null) {
                        lastLocation = loc
                        if (loc.hasAltitude()) lastAltitude = loc.altitude
                        route.add(point)
                        continue
                    }

                    val d = last.distanceTo(loc) // metros
                    val dtSec = (loc.elapsedRealtimeNanos - last.elapsedRealtimeNanos) / 1e9
                    // Caminhada: passos menores e limite de ~14 km/h para descartar saltos
                    if (d < 2f) continue
                    if (dtSec > 0 && d / dtSec > 4.0) continue

                    distanceMeters += d
                    route.add(point)
                    lastLocation = loc

                    // Ganho de elevação (tolerância de 1 m)
                    if (loc.hasAltitude()) {
                        val prev = lastAltitude
                        if (prev == null) {
                            lastAltitude = loc.altitude
                        } else {
                            val delta = loc.altitude - prev
                            if (delta >= 1.0) {
                                elevationGain += delta
                                lastAltitude = loc.altitude
                            } else if (delta <= -1.0) {
                                lastAltitude = loc.altitude
                            }
                        }
                    }
                }
            }
        }

        @SuppressLint("MissingPermission")
        try {
            client.requestLocationUpdates(request, callback, Looper.getMainLooper())
        } catch (_: SecurityException) {
            hasPermission = false
        }

        onDispose { client.removeLocationUpdates(callback) }
    }

    // Cronômetro: roda enquanto o estado for RUNNING
    LaunchedEffect(state) {
        while (state == RunState.RUNNING) {
            delay(1000)
            elapsedSeconds++
        }
    }

    val distanceKm = distanceMeters / 1000.0
    val hours = elapsedSeconds / 3600.0
    val avgSpeedKmh = if (hours > 0 && distanceKm > 0.01) distanceKm / hours else 0.0
    // Calorias por MET (depende da velocidade média): kcal = MET × peso × horas
    val calories = (walkingMet(avgSpeedKmh) * weightKg * hours).toInt()
    val steps = if (strideMeters > 0) (distanceMeters / strideMeters).toInt() else 0
    val elevation = elevationGain.toInt()
    val intensity = walkIntensity(avgSpeedKmh)

    val goalKm = goal.km
    val goalMinutes = goal.minutes
    val progress: Float? = when {
        goalKm != null -> (distanceKm / goalKm).toFloat().coerceIn(0f, 1f)
        goalMinutes != null -> (elapsedSeconds / (goalMinutes * 60f)).coerceIn(0f, 1f)
        else -> null
    }

    // Registra uma parcial a cada km completo
    val completedKm = distanceKm.toInt()
    LaunchedEffect(completedKm) {
        if (completedKm > splits.size) {
            splits = splits + (elapsedSeconds - lastSplitSeconds)
            lastSplitSeconds = elapsedSeconds
            // TODO: se voiceOn, anunciar a parcial com TextToSpeech.
        }
    }

    BackHandler(enabled = !locked) { showStopDialog = true }

    Scaffold(
        containerColor = Background,
        bottomBar = {
            if (locked) {
                WalkUnlockBar(onUnlock = { locked = false })
            } else {
                WalkControls(
                    state = state,
                    onPause = { autoPaused = false; state = RunState.PAUSED },
                    onResume = { autoPaused = false; slowSince = null; state = RunState.RUNNING },
                    onStop = { showStopDialog = true }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            WalkHeader(
                state = state,
                autoPaused = autoPaused,
                elapsedSeconds = elapsedSeconds,
                intensity = intensity,
                onBack = { if (!locked) showStopDialog = true }
            )

            if (progress != null) {
                WalkGoalCard(
                    goal = goal,
                    progress = progress,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
            }

            WalkMapCard(
                state = state,
                hasPermission = hasPermission,
                route = route,
                currentPosition = currentPosition,
                onRequestPermission = { requestPermission() },
                onOpenSettings = {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null)
                        )
                    )
                },
                modifier = Modifier.padding(horizontal = 20.dp)
            )

            WalkStatsCard(
                distanceKm = distanceKm,
                elapsedSeconds = elapsedSeconds,
                calories = calories,
                steps = steps,
                elevation = elevation,
                avgSpeedKmh = avgSpeedKmh,
                modifier = Modifier.padding(horizontal = 20.dp)
            )

            WalkSplitsCard(
                splits = splits,
                modifier = Modifier.padding(horizontal = 20.dp)
            )

            WalkToggles(
                voiceOn = voiceOn,
                onVoice = { voiceOn = !voiceOn },
                autoPauseOn = autoPauseOn,
                onAutoPause = {
                    autoPauseOn = !autoPauseOn
                    slowSince = null
                    // Se desligou a auto-pausa enquanto ela mantinha a pausa, retoma
                    if (!autoPauseOn && autoPaused) {
                        autoPaused = false
                        state = RunState.RUNNING
                    }
                },
                onLock = { locked = true }
            )

            Spacer(Modifier.height(8.dp))
        }
    }

    if (showStopDialog) {
        AlertDialog(
            onDismissRequest = { showStopDialog = false },
            title = { Text("Finalizar caminhada?", color = TextBlack, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Você caminhou ${formatKm(distanceKm)} km em ${formatTime(elapsedSeconds)}.",
                    color = TextGray
                )
            },
            containerColor = Surface,
            confirmButton = {
                TextButton(onClick = {
                    showStopDialog = false
                    onFinish(RunSummary(elapsedSeconds, distanceKm, calories))
                }) {
                    Text("Finalizar", color = PinkStrong, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showStopDialog = false }) {
                    Text("Continuar", color = TextBlack)
                }
            }
        )
    }
}

/** MET aproximado da caminhada conforme a velocidade média (km/h). */
private fun walkingMet(kmh: Double): Double = when {
    kmh < 3.2 -> 2.0
    kmh < 4.8 -> 2.8
    kmh < 5.6 -> 3.5
    kmh < 6.4 -> 4.3
    kmh < 7.2 -> 5.0
    else -> 7.0
}

private fun walkIntensity(kmh: Double): String = when {
    kmh <= 0.0 -> "Aguardando movimento"
    kmh < 3.5 -> "Intensidade leve"
    kmh < 5.5 -> "Intensidade moderada"
    else -> "Passo acelerado"
}

@Composable
private fun WalkHeader(
    state: RunState,
    autoPaused: Boolean,
    elapsedSeconds: Int,
    intensity: String,
    onBack: () -> Unit
) {
    val statusText = when (state) {
        RunState.IDLE -> "Pronto para caminhar"
        RunState.RUNNING -> "Caminhando"
        RunState.PAUSED -> if (autoPaused) "Pausa automática" else "Pausado"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
            .background(SoftGradient)
            .padding(horizontal = 20.dp)
            .padding(top = 48.dp, bottom = 28.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .background(Surface, CircleShape)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Voltar",
                        tint = TextBlack
                    )
                }
                Text(
                    "Caminhada",
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextBlack
                )
                Spacer(Modifier.size(48.dp))
            }

            Spacer(Modifier.height(24.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Surface)
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(
                                when (state) {
                                    RunState.RUNNING -> PinkStrong
                                    RunState.PAUSED -> BlueStrong
                                    RunState.IDLE -> TextGray
                                }
                            )
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(statusText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextBlack)
                }
            }

            Spacer(Modifier.height(12.dp))

            Text(
                formatTime(elapsedSeconds),
                modifier = Modifier.semantics {
                    contentDescription = "Tempo de caminhada: ${formatTime(elapsedSeconds)}"
                },
                fontSize = 64.sp,
                fontWeight = FontWeight.Bold,
                color = TextBlack
            )
            Text("Tempo", fontSize = 16.sp, color = TextBlack)
            Spacer(Modifier.height(4.dp))
            Text(intensity, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextBlack)
        }
    }
}

@Composable
private fun WalkGoalCard(
    goal: WalkGoal,
    progress: Float,
    modifier: Modifier = Modifier
) {
    val percent = (progress * 100).toInt()
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Surface),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Meta: ${goal.label}", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextBlack)
                Text("$percent%", fontSize = 16.sp, color = TextBlack)
            }
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFFE9E4F0))
                    .semantics { contentDescription = "Progresso da meta: $percent por cento" }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(6.dp))
                        .background(StrongGradient)
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                if (progress >= 1f) "Meta alcançada! Parabéns!" else "Um passo de cada vez, você está indo bem!",
                fontSize = 14.sp,
                color = TextGray
            )
        }
    }
}

@Composable
private fun WalkStatsCard(
    distanceKm: Double,
    elapsedSeconds: Int,
    calories: Int,
    steps: Int,
    elevation: Int,
    avgSpeedKmh: Double,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Surface),
        elevation = CardDefaults.cardElevation(4.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("Seus números", fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = TextBlack)
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                WalkStat(Icons.Filled.Route, formatKm(distanceKm), "Distância (km)")
                // TODO: trocar a estimativa por Sensor.TYPE_STEP_COUNTER (exige ACTIVITY_RECOGNITION).
                WalkStat(Icons.AutoMirrored.Filled.DirectionsRun, "$steps", "Passos (estim.)")
                WalkStat(Icons.Filled.LocalFireDepartment, "$calories", "Calorias")
            }
            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                WalkStat(Icons.Filled.Speed, formatPace(elapsedSeconds, distanceKm), "Ritmo (min/km)")
                WalkStat(Icons.Filled.Timeline, formatSpeed(avgSpeedKmh), "Veloc. (km/h)")
                WalkStat(Icons.Filled.Terrain, "$elevation", "Elevação (m)")
            }
        }
    }
}

@Composable
private fun WalkStat(icon: ImageVector, value: String, label: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.semantics(mergeDescendants = true) {
            contentDescription = "$label: $value"
        }
    ) {
        Icon(icon, contentDescription = null, tint = PinkStrong)
        Text(value, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = TextBlack)
        Text(label, fontSize = 14.sp, color = TextGray)
    }
}

@Composable
private fun WalkSplitsCard(
    splits: List<Int>,
    modifier: Modifier = Modifier
) {
    val best = splits.minOrNull()
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Surface),
        elevation = CardDefaults.cardElevation(4.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("Parciais por km", fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = TextBlack)
            Spacer(Modifier.height(12.dp))

            if (splits.isEmpty()) {
                Text(
                    "Complete 1 km para ver suas parciais",
                    fontSize = 14.sp,
                    color = TextGray
                )
            } else {
                splits.forEachIndexed { index, seconds ->
                    val isBest = seconds == best && splits.size > 1
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                            .semantics(mergeDescendants = true) {
                                contentDescription = "Quilômetro ${index + 1}: ${formatSplit(seconds)}"
                            },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Km ${index + 1}",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextBlack
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isBest) {
                                Text("Mais rápido", fontSize = 14.sp, color = PinkStrong)
                                Spacer(Modifier.width(10.dp))
                            }
                            Text(
                                formatSplit(seconds),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isBest) PinkStrong else TextBlack
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Mapa com zoom mais próximo (caminhada) e percurso em tempo real. */
@Composable
private fun WalkMapCard(
    state: RunState,
    hasPermission: Boolean,
    route: List<LatLng>,
    currentPosition: LatLng?,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(DefaultMapPosition, 15f)
    }

    LaunchedEffect(currentPosition) {
        currentPosition?.let {
            cameraPositionState.animate(CameraUpdateFactory.newLatLngZoom(it, 18f), 600)
        }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .height(240.dp)
            .semantics { contentDescription = "Mapa do percurso" },
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Surface),
        border = BorderStroke(1.dp, PinkSoft),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Box(Modifier.fillMaxSize()) {
            GoogleMap(
                modifier = Modifier.fillMaxSize(),
                cameraPositionState = cameraPositionState,
                properties = MapProperties(isMyLocationEnabled = hasPermission),
                uiSettings = MapUiSettings(
                    zoomControlsEnabled = false,
                    myLocationButtonEnabled = false,
                    mapToolbarEnabled = false,
                    scrollGesturesEnabled = false
                )
            ) {
                if (route.size >= 2) {
                    Polyline(points = route.toList(), color = PinkStrong, width = 12f)
                }
            }

            if (!hasPermission) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Surface.copy(alpha = 0.94f))
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        Icons.Filled.LocationOn,
                        contentDescription = null,
                        tint = PinkStrong,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Precisamos do seu GPS", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextBlack)
                    Text(
                        "Permita o acesso à localização para medir distância e desenhar seu percurso.",
                        fontSize = 14.sp,
                        color = TextGray,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onRequestPermission,
                            colors = ButtonDefaults.buttonColors(containerColor = PinkStrong),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("Permitir GPS", color = Color.White, fontWeight = FontWeight.Bold) }
                        OutlinedButton(
                            onClick = onOpenSettings,
                            border = BorderStroke(1.dp, PinkStrong),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("Configurações", color = PinkStrong) }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(12.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Surface.copy(alpha = 0.92f))
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(
                        when {
                            currentPosition == null -> "Buscando sinal do GPS…"
                            state == RunState.PAUSED -> "Percurso pausado"
                            else -> "Acompanhando sua caminhada"
                        },
                        fontSize = 14.sp,
                        color = TextBlack
                    )
                }
            }
        }
    }
}

@Composable
private fun WalkToggles(
    voiceOn: Boolean,
    onVoice: () -> Unit,
    autoPauseOn: Boolean,
    onAutoPause: () -> Unit,
    onLock: () -> Unit
) {
    Row(
        modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        WalkToggleChip(
            label = "Voz",
            icon = if (voiceOn) Icons.Filled.VolumeUp else Icons.Filled.VolumeOff,
            active = voiceOn,
            onClick = onVoice
        )
        WalkToggleChip(
            label = "Auto-pausa",
            icon = Icons.Filled.Pause,
            active = autoPauseOn,
            onClick = onAutoPause
        )
        WalkToggleChip(
            label = "Bloquear",
            icon = Icons.Filled.Lock,
            active = false,
            onClick = onLock
        )
    }
}

@Composable
private fun WalkToggleChip(
    label: String,
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (active) PinkStrong else Surface)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label + if (active) ", ligado" else "" }
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (active) Color.White else PinkStrong,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                label,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (active) Color.White else TextBlack
            )
        }
    }
}

@Composable
private fun WalkControls(
    state: RunState,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Surface)
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        when (state) {
            RunState.RUNNING, RunState.IDLE -> WalkGradientButton(
                text = "Pausar",
                icon = Icons.Filled.Pause,
                onClick = onPause,
                modifier = Modifier.fillMaxWidth()
            )

            RunState.PAUSED -> Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                WalkOutlineButton(
                    text = "Finalizar",
                    icon = Icons.Filled.Stop,
                    onClick = onStop,
                    modifier = Modifier.weight(1f)
                )
                WalkGradientButton(
                    text = "Retomar",
                    icon = Icons.Filled.PlayArrow,
                    onClick = onResume,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/** Barra exibida com a tela bloqueada: é preciso SEGURAR para desbloquear. */
@Composable
private fun WalkUnlockBar(onUnlock: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Surface)
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Surface)
                .pointerInput(Unit) {
                    detectTapGestures(onLongPress = { onUnlock() })
                }
                .semantics { contentDescription = "Tela bloqueada. Segure para desbloquear" },
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 60.dp),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Surface),
                border = BorderStroke(2.dp, PinkStrong)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Lock,
                        contentDescription = null,
                        tint = PinkStrong,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Segure para desbloquear",
                        color = PinkStrong,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun WalkGradientButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .heightIn(min = 60.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(StrongGradient)
            .clickable(onClick = onClick)
            .semantics { contentDescription = text },
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(8.dp))
            Text(text, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun WalkOutlineButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 60.dp)
            .semantics { contentDescription = text },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Surface),
        border = BorderStroke(2.dp, PinkStrong)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = PinkStrong, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(8.dp))
            Text(text, color = PinkStrong, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}

private fun formatTime(totalSeconds: Int): String {
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return if (h > 0) String.format(PtBr, "%d:%02d:%02d", h, m, s)
    else String.format(PtBr, "%02d:%02d", m, s)
}

private fun formatKm(km: Double): String = String.format(PtBr, "%.2f", km)

private fun formatSpeed(kmh: Double): String = String.format(PtBr, "%.1f", kmh)

private fun formatPace(elapsedSeconds: Int, distanceKm: Double): String {
    if (distanceKm < 0.01) return "--'--\""
    val secPerKm = (elapsedSeconds / distanceKm).toInt()
    return String.format(PtBr, "%d'%02d\"", secPerKm / 60, secPerKm % 60)
}

private fun formatSplit(secondsPerKm: Int): String =
    String.format(PtBr, "%d'%02d\"", secondsPerKm / 60, secondsPerKm % 60)

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun WalkActiveScreenPreview() {
    MaterialTheme { WalkActiveScreen(goal = WalkGoal.TWO_KM) }
}
