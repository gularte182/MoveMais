package com.example.movemais

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class NotificationType(val icon: ImageVector) {
    ACHIEVEMENT(Icons.Filled.EmojiEvents),
    REMINDER(Icons.Filled.Notifications),
    COMMUNITY(Icons.Filled.Group),
    SYSTEM(Icons.Filled.Info)
}

data class AppNotification(
    val id: Int,
    val type: NotificationType,
    val title: String,
    val message: String,
    val time: String,
    val read: Boolean = false
)

private val SampleNotifications = listOf(
    AppNotification(1, NotificationType.ACHIEVEMENT, "Meta batida!", "Você completou sua meta de 5 km hoje. Parabéns!", "Há 10 min"),
    AppNotification(2, NotificationType.REMINDER, "Hora de se mexer", "Que tal uma caminhada leve hoje à tarde?", "Há 2 h"),
    AppNotification(3, NotificationType.COMMUNITY, "Novo desafio", "Um novo desafio de 30 dias foi aberto na comunidade.", "Ontem"),
    AppNotification(4, NotificationType.SYSTEM, "Bem-vindo ao Move+", "Complete seu perfil para receber dicas personalizadas.", "2 dias", read = true)
)

/**
 * Tela de Notificações simples: lista com indicador de não lida.
 * Toque em uma notificação para marcar como lida.
 */
@Composable
fun NotificationsScreen(
    initialNotifications: List<AppNotification> = SampleNotifications,
    onBack: () -> Unit = {}
) {
    val items = remember { initialNotifications.toMutableStateList() }
    val unreadCount = items.count { !it.read }

    BackHandler { onBack() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Cabeçalho
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
                .background(SoftGradient)
                .padding(horizontal = 20.dp)
                .padding(top = 48.dp, bottom = 28.dp)
        ) {
            Column {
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
                        "Notificações",
                        modifier = Modifier
                            .weight(1f)
                            .semantics { heading() },
                        textAlign = TextAlign.Center,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextBlack
                    )
                    Spacer(Modifier.size(48.dp))
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    if (unreadCount == 0) "Você está em dia!"
                    else if (unreadCount == 1) "1 notificação não lida"
                    else "$unreadCount notificações não lidas",
                    fontSize = 16.sp,
                    color = TextBlack,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
            }
        }

        if (items.isEmpty()) {
            Text(
                "Nenhuma notificação por enquanto.",
                fontSize = 16.sp,
                color = TextGray,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp)
            )
        } else {
            if (unreadCount > 0) {
                TextButton(
                    onClick = {
                        for (i in items.indices) items[i] = items[i].copy(read = true)
                    },
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.DoneAll, contentDescription = null, tint = PinkStrong)
                    Spacer(Modifier.width(8.dp))
                    Text("Marcar todas como lidas", color = PinkStrong, fontWeight = FontWeight.SemiBold)
                }
            }

            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items.forEachIndexed { index, item ->
                    NotificationCard(
                        item = item,
                        onClick = {
                            if (!item.read) items[index] = item.copy(read = true)
                        }
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun NotificationCard(item: AppNotification, onClick: () -> Unit) {
    val description = buildString {
        append(item.title).append(". ").append(item.message).append(". ").append(item.time)
        if (!item.read) append(". Não lida")
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "Marcar como lida", onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Surface),
        elevation = CardDefaults.cardElevation(if (item.read) 1.dp else 3.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(PinkSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(item.type.icon, contentDescription = null, tint = PinkStrong)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        item.title,
                        modifier = Modifier.weight(1f),
                        fontWeight = if (item.read) FontWeight.SemiBold else FontWeight.Bold,
                        fontSize = 17.sp,
                        color = TextBlack
                    )
                    if (!item.read) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(PinkStrong)
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(item.message, fontSize = 15.sp, color = TextGray)
                Spacer(Modifier.height(6.dp))
                Text(item.time, fontSize = 13.sp, color = TextGray)
            }
        }
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun NotificationsScreenPreview() {
    MaterialTheme { NotificationsScreen() }
}