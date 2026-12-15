package com.example.movemais

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private val PtBr: Locale = Locale.forLanguageTag("pt-BR")

/** Dados básicos do usuário. Troque pelos dados reais (banco/API) depois. */
data class UserProfile(
    val name: String = "Maria Silva",
    val level: String = "Iniciante",
    val age: Int = 28,
    val weightKg: Double = 65.0,
    val heightCm: Int = 168,
    val goal: String = "Ficar em forma",
    val totalActivities: Int = 12,
    val totalKm: Double = 48.5,
    val totalHours: Double = 6.2,
    val weeklyGoalKm: Double = 15.0,
    val weeklyKm: Double = 9.0
)

/**
 * Tela de Perfil simples, no estilo dos apps de exercício:
 * avatar, totais, meta da semana, dados pessoais e atalhos.
 * Fica dentro da navegação inferior, por isso não tem Scaffold próprio.
 */
@Composable
fun ProfileScreen(
    profile: UserProfile = UserProfile(),
    onEditProfile: () -> Unit = {},
    onNotifications: () -> Unit = {},
    onGoals: () -> Unit = {},
    onPrivacy: () -> Unit = {},
    onLogout: () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        ProfileHeader(profile)

        ProfileTotalsCard(
            profile = profile,
            modifier = Modifier.padding(horizontal = 20.dp)
        )

        WeeklyGoalCard(
            weeklyKm = profile.weeklyKm,
            goalKm = profile.weeklyGoalKm,
            modifier = Modifier.padding(horizontal = 20.dp)
        )

        PersonalDataCard(
            profile = profile,
            modifier = Modifier.padding(horizontal = 20.dp)
        )

        Card(
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Surface),
            elevation = CardDefaults.cardElevation(4.dp)
        ) {
            Column {
                ProfileOption(Icons.Filled.Edit, "Editar perfil", onEditProfile)
                ProfileOption(Icons.Filled.Notifications, "Notificações", onNotifications)
                ProfileOption(Icons.Filled.Flag, "Metas", onGoals)
                ProfileOption(Icons.Filled.Lock, "Privacidade", onPrivacy)
                ProfileOption(
                    icon = Icons.AutoMirrored.Filled.Logout,
                    label = "Sair",
                    onClick = onLogout,
                    highlight = true
                )
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ProfileHeader(profile: UserProfile) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
            .background(SoftGradient)
            .padding(horizontal = 20.dp)
            .padding(top = 48.dp, bottom = 28.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .clip(CircleShape)
                    .background(StrongGradient)
                    .semantics { contentDescription = "Foto de perfil" },
                contentAlignment = Alignment.Center
            ) {
                // TODO: trocar a inicial pela foto do usuário (Coil / AsyncImage).
                Text(
                    profile.name.firstOrNull()?.uppercase() ?: "?",
                    color = Color.White,
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                profile.name,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = TextBlack,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Surface)
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(
                    "Nível: ${profile.level}",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextBlack
                )
            }
        }
    }
}

@Composable
private fun ProfileTotalsCard(profile: UserProfile, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Surface),
        elevation = CardDefaults.cardElevation(4.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("Seus totais", fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = TextBlack)
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TotalStat(Icons.Filled.EmojiEvents, "${profile.totalActivities}", "Atividades")
                TotalStat(Icons.Filled.Route, String.format(PtBr, "%.1f", profile.totalKm), "Km total")
                TotalStat(Icons.Filled.Timer, String.format(PtBr, "%.1f", profile.totalHours), "Horas")
            }
        }
    }
}

@Composable
private fun TotalStat(icon: ImageVector, value: String, label: String) {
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
private fun WeeklyGoalCard(weeklyKm: Double, goalKm: Double, modifier: Modifier = Modifier) {
    val progress = if (goalKm > 0) (weeklyKm / goalKm).toFloat().coerceIn(0f, 1f) else 0f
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
                Text("Meta da semana", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextBlack)
                Text("$percent%", fontSize = 16.sp, color = TextBlack)
            }
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFFE9E4F0))
                    .semantics { contentDescription = "Meta da semana: $percent por cento" }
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
                String.format(PtBr, "%.1f de %.1f km", weeklyKm, goalKm),
                fontSize = 14.sp,
                color = TextGray
            )
        }
    }
}

@Composable
private fun PersonalDataCard(profile: UserProfile, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Surface),
        elevation = CardDefaults.cardElevation(4.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("Dados pessoais", fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = TextBlack)
            Spacer(Modifier.height(12.dp))
            DataRow("Idade", "${profile.age} anos")
            DataRow("Peso", String.format(PtBr, "%.1f kg", profile.weightKg))
            DataRow("Altura", "${profile.heightCm} cm")
            DataRow("Objetivo", profile.goal)
        }
    }
}

@Composable
private fun DataRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .semantics(mergeDescendants = true) { contentDescription = "$label: $value" },
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 16.sp, color = TextGray)
        Text(value, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = TextBlack)
    }
}

@Composable
private fun ProfileOption(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    highlight: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = PinkStrong)
        Spacer(Modifier.width(14.dp))
        Text(
            label,
            modifier = Modifier.weight(1f),
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (highlight) PinkStrong else TextBlack
        )
        if (!highlight) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = TextGray
            )
        }
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun ProfileScreenPreview() {
    MaterialTheme { ProfileScreen() }
}