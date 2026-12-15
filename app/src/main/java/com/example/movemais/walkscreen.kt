package com.example.movemais

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale

private val PtBr: Locale = Locale.forLanguageTag("pt-BR")

enum class WalkState { IDLE, WALKING, PAUSED }

/** Meta escolhida antes de começar a caminhada. */
enum class WalkGoal(val label: String, val km: Double? = null, val minutes: Int? = null) {
    FREE("Livre"),
    TWENTY_MIN("20 minutos", minutes = 20),
    THIRTY_MIN("30 minutos", minutes = 30),
    TWO_KM("2 km", km = 2.0),
    FIVE_KM("5 km", km = 5.0)
}

data class WalkSummary(
    val seconds: Int,
    val distanceKm: Double,
    val calories: Int
)

@Composable
fun WalkScreen(
    onBack: () -> Unit = {},
    onFinish: (WalkSummary) -> Unit = {}
) {
    var state by remember { mutableStateOf(WalkState.IDLE) }
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    var goal by remember { mutableStateOf(WalkGoal.FREE) }
    var showStopDialog by remember { mutableStateOf(false) }

    // Cronômetro: roda enquanto o estado for WALKING
    LaunchedEffect(state) {
        while (state == WalkState.WALKING) {
            delay(1000)
            elapsedSeconds++
        }
    }

    // TODO: substituir pela distância real vinda do GPS (FusedLocationProvider).
    // Aqui simulamos um ritmo constante de 11'00"/km.
    val distanceKm = elapsedSeconds / 660.0
    val calories = (distanceKm * 50).toInt()

    val progress: Float? = when {
        goal.km != null -> (distanceKm / goal.km!!).toFloat().coerceIn(0f, 1f)
        goal.minutes != null -> (elapsedSeconds / (goal.minutes!! * 60f)).coerceIn(0f, 1f)
        else -> null
    }

    Scaffold(
        containerColor = Background,
        bottomBar = {
            WalkControls(
                state = state,
                onStart = { state = WalkState.WALKING },
                onPause = { state = WalkState.PAUSED },
                onResume = { state = WalkState.WALKING },
                onStop = { showStopDialog = true }
            )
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
                elapsedSeconds = elapsedSeconds,
                onBack = onBack
            )

            if (state == WalkState.IDLE) {
                WalkGoalSelector(
                    selected = goal,
                    onSelect = { goal = it },
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
            } else if (progress != null) {
                WalkGoalProgressCard(
                    goal = goal,
                    progress = progress,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
            }

            WalkLiveStatsCard(
                distanceKm = distanceKm,
                elapsedSeconds = elapsedSeconds,
                calories = calories,
                modifier = Modifier.padding(horizontal = 20.dp)
            )

            WalkMapPlaceholder(
                state = state,
                modifier = Modifier.padding(horizontal = 20.dp)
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
                    onFinish(WalkSummary(elapsedSeconds, distanceKm, calories))
                    state = WalkState.IDLE
                    elapsedSeconds = 0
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

@Composable
private fun WalkHeader(
    state: WalkState,
    elapsedSeconds: Int,
    onBack: () -> Unit
) {
    val statusText = when (state) {
        WalkState.IDLE -> "Pronto para caminhar"
        WalkState.WALKING -> "Caminhando"
        WalkState.PAUSED -> "Pausado"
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
                // Espaço para manter o título centralizado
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
                                    WalkState.WALKING -> PinkStrong
                                    WalkState.PAUSED -> BlueStrong
                                    WalkState.IDLE -> TextGray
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
        }
    }
}

@Composable
private fun WalkGoalSelector(
    selected: WalkGoal,
    onSelect: (WalkGoal) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier) {
        Text("Meta da caminhada", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextBlack)
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            WalkGoal.entries.forEach { goal ->
                val isSelected = goal == selected
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isSelected) PinkStrong else Surface)
                        .clickable { onSelect(goal) }
                        .semantics {
                            contentDescription = "Meta ${goal.label}" +
                                    if (isSelected) ", selecionada" else ""
                        }
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        goal.label,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isSelected) Color.White else TextBlack
                    )
                }
            }
        }
    }
}

@Composable
private fun WalkGoalProgressCard(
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
                if (progress >= 1f) "Meta alcançada! Parabéns!" else "Continue, você está indo bem!",
                fontSize = 14.sp,
                color = TextGray
            )
        }
    }
}

@Composable
private fun WalkLiveStatsCard(
    distanceKm: Double,
    elapsedSeconds: Int,
    calories: Int,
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
                WalkStat(Icons.Filled.Speed, formatPace(elapsedSeconds, distanceKm), "Ritmo (min/km)")
                WalkStat(Icons.Filled.LocalFireDepartment, "$calories", "Calorias")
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
private fun WalkMapPlaceholder(state: WalkState, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .height(200.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Surface),
        border = BorderStroke(1.dp, PinkSoft),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        // TODO: trocar por Google Maps Compose (GoogleMap) desenhando o percurso.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(SoftGradient),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Surface),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Map,
                        contentDescription = null,
                        tint = PinkStrong,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text("Mapa do percurso", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextBlack)
                Text(
                    if (state == WalkState.IDLE) "Seu trajeto aparece aqui ao iniciar"
                    else "Acompanhando sua localização",
                    fontSize = 14.sp,
                    color = TextBlack
                )
            }
        }
    }
}

@Composable
private fun WalkControls(
    state: WalkState,
    onStart: () -> Unit,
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
            WalkState.IDLE -> GradientButton(
                text = "Iniciar caminhada",
                icon = Icons.Filled.PlayArrow,
                onClick = onStart,
                modifier = Modifier.fillMaxWidth()
            )

            WalkState.WALKING -> GradientButton(
                text = "Pausar",
                icon = Icons.Filled.Pause,
                onClick = onPause,
                modifier = Modifier.fillMaxWidth()
            )

            WalkState.PAUSED -> Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlineActionButton(
                    text = "Finalizar",
                    icon = Icons.Filled.Stop,
                    onClick = onStop,
                    modifier = Modifier.weight(1f)
                )
                GradientButton(
                    text = "Retomar",
                    icon = Icons.Filled.PlayArrow,
                    onClick = onResume,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun GradientButton(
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
private fun OutlineActionButton(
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

private fun formatPace(elapsedSeconds: Int, distanceKm: Double): String {
    if (distanceKm < 0.01) return "--'--\""
    val secPerKm = (elapsedSeconds / distanceKm).toInt()
    return String.format(PtBr, "%d'%02d\"", secPerKm / 60, secPerKm % 60)
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun WalkScreenPreview() {
    MaterialTheme { WalkScreen() }
}