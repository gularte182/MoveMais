package com.example.movemais

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private enum class ActivityType(val label: String) {
    RUNNING("Corrida"),
    WALKING("Caminhada"),
    CYCLING("Ciclismo")
}

private enum class ActivityLevel(val label: String) {
    BEGINNER("Iniciante"),
    INTERMEDIATE("Intermediário"),
    ADVANCED("Experiente")
}

private data class Tip(val title: String, val text: String)

/** Dicas básicas por atividade e nível. Edite à vontade. */
private val TipsByActivity: Map<ActivityType, Map<ActivityLevel, List<Tip>>> = mapOf(
    ActivityType.RUNNING to mapOf(
        ActivityLevel.BEGINNER to listOf(
            Tip("Alterne corrida e caminhada", "Comece com 1 minuto correndo e 2 minutos caminhando, por 20 a 30 minutos."),
            Tip("Ritmo de conversa", "Corra devagar o bastante para conseguir falar frases curtas sem ficar ofegante."),
            Tip("Descanse entre os treinos", "Faça 2 a 3 treinos por semana, com pelo menos um dia de descanso entre eles."),
            Tip("Aqueça antes", "Caminhe por uns 5 minutos antes de começar e use um tênis adequado para corrida.")
        ),
        ActivityLevel.INTERMEDIATE to listOf(
            Tip("Treino longo semanal", "Faça um treino mais longo por semana e aumente a distância aos poucos, em até 10% por semana."),
            Tip("Inclua intervalados", "Uma vez por semana, alterne trechos mais rápidos com trechos leves de recuperação."),
            Tip("Fortaleça o corpo", "Agachamento, prancha e exercícios para o core, 2 vezes por semana, ajudam a prevenir lesões."),
            Tip("Cuide da hidratação", "Beba água ao longo do dia e se alimente bem antes e depois dos treinos mais longos.")
        ),
        ActivityLevel.ADVANCED to listOf(
            Tip("Planeje seus ciclos", "Alterne semanas de carga com semanas mais leves para o corpo se adaptar."),
            Tip("Regra 80/20", "Mantenha cerca de 80% dos treinos em ritmo leve e 20% em ritmos mais intensos."),
            Tip("Treinos de limiar", "Corridas contínuas em ritmo forte, mas controlado, melhoram sua resistência."),
            Tip("Priorize a recuperação", "Durma bem, faça mobilidade e esteja atento a sinais de cansaço excessivo.")
        )
    ),
    ActivityType.WALKING to mapOf(
        ActivityLevel.BEGINNER to listOf(
            Tip("Comece pouco a pouco", "Caminhe 15 a 20 minutos em ritmo confortável e aumente uns 5 minutos por semana."),
            Tip("Cuide da postura", "Mantenha a cabeça erguida, ombros relaxados e olhe para frente."),
            Tip("Use calçado confortável", "Um tênis macio e que não aperte evita bolhas e dores nos pés."),
            Tip("Escolha locais planos", "Prefira ruas e parques planos e bem iluminados no começo.")
        ),
        ActivityLevel.INTERMEDIATE to listOf(
            Tip("Aumente a frequência", "Caminhe de 4 a 5 vezes por semana, por 30 a 45 minutos."),
            Tip("Acelere o passo", "Alterne alguns minutos em passo mais rápido com trechos em ritmo normal."),
            Tip("Busque subidas leves", "Ruas com leve inclinação aumentam o esforço sem exigir mais velocidade."),
            Tip("Balance os braços", "Dobre os cotovelos e balance os braços para ajudar no ritmo.")
        ),
        ActivityLevel.ADVANCED to listOf(
            Tip("Caminhadas longas", "Faça percursos de 1 hora ou mais, inclusive em trilhas, com boa hidratação."),
            Tip("Treino intervalado", "Alterne subidas em passo forte com descidas para recuperar."),
            Tip("Use mochila leve", "Se quiser mais desafio, adicione peso aos poucos e sem exagerar."),
            Tip("Varie os terrenos", "Alternar piso de asfalto, terra e grama trabalha mais a estabilidade.")
        )
    ),
    ActivityType.CYCLING to mapOf(
        ActivityLevel.BEGINNER to listOf(
            Tip("Segurança em primeiro lugar", "Use capacete, luzes e roupas visíveis. Respeite a sinalização."),
            Tip("Ajuste o selim", "Com o pedal embaixo, o joelho deve ficar levemente dobrado."),
            Tip("Comece no plano", "Faça trajetos planos de uns 30 minutos antes de encarar subidas."),
            Tip("Use marchas leves", "Pedale com pouca resistência e movimento contínuo para poupar os joelhos.")
        ),
        ActivityLevel.INTERMEDIATE to listOf(
            Tip("Pedale por mais tempo", "Evolua para saídas de 60 a 80 minutos em ritmo constante."),
            Tip("Controle a cadência", "Procure manter um pedalar mais rápido e leve, em vez de empurrar marchas pesadas."),
            Tip("Hidrate-se no trajeto", "Beba água em pequenos goles a cada 15 a 20 minutos."),
            Tip("Leve o básico", "Câmara de ar reserva, bomba e ferramentas simples evitam imprevistos.")
        ),
        ActivityLevel.ADVANCED to listOf(
            Tip("Treine por zonas", "Use frequência cardíaca ou potência para organizar treinos leves, moderados e fortes."),
            Tip("Intervalos em subida", "Repita subidas com recuperação na descida para ganhar força."),
            Tip("Alimente-se em saídas longas", "Em pedais acima de 90 minutos, leve carboidratos de fácil consumo."),
            Tip("Revise a bike", "Corrente, freios e pneus em dia mantêm você seguro e eficiente.")
        )
    )
)

/**
 * Tela de Atividades: dicas básicas por modalidade e nível.
 * Fica dentro da navegação inferior, por isso não tem Scaffold próprio.
 */
@Composable
fun ActivitiesScreen() {
    var activity by rememberSaveable { mutableStateOf(ActivityType.RUNNING) }
    var level by rememberSaveable { mutableStateOf(ActivityLevel.BEGINNER) }
    val tips = TipsByActivity[activity]?.get(level).orEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(20.dp)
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
                Text(
                    "Atividades",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextBlack,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Dicas simples para cada nível",
                    fontSize = 16.sp,
                    color = TextBlack
                )
            }
        }

        // Escolha da atividade
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text("Atividade", fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = TextBlack)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ActivityType.values().forEach { type ->
                    SelectChip(
                        label = type.label,
                        selected = type == activity,
                        onClick = { activity = type }
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            Text("Seu nível", fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = TextBlack)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ActivityLevel.values().forEach { lvl ->
                    SelectChip(
                        label = lvl.label,
                        selected = lvl == level,
                        onClick = { level = lvl }
                    )
                }
            }
        }

        // Dicas
        Column(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "${activity.label} • ${level.label}",
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                color = TextBlack,
                modifier = Modifier.semantics { heading() }
            )
            tips.forEachIndexed { index, tip ->
                TipCard(number = index + 1, tip = tip)
            }
        }

        Text(
            "Estas são orientações gerais. Se tiver qualquer condição de saúde, converse com um profissional antes de começar.",
            fontSize = 13.sp,
            color = TextGray,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
        )

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun SelectChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) PinkStrong else Surface)
            .selectable(selected = selected, onClick = onClick, role = Role.Tab)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) Color.White else TextBlack
        )
    }
}

@Composable
private fun TipCard(number: Int, tip: Tip) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "Dica $number: ${tip.title}. ${tip.text}"
            },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Surface),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(PinkStrong),
                contentAlignment = Alignment.Center
            ) {
                Text("$number", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Text(tip.title, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextBlack)
                Spacer(Modifier.height(4.dp))
                Text(tip.text, fontSize = 15.sp, color = TextGray)
            }
        }
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun ActivitiesScreenPreview() {
    MaterialTheme { ActivitiesScreen() }
}