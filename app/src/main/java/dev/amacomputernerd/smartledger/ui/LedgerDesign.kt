package dev.amacomputernerd.smartledger.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.amacomputernerd.smartledger.R
import dev.amacomputernerd.smartledger.data.Overview

private val day = lightColorScheme(
    primary = Color(0xFF4F46E5), onPrimary = Color.White,
    primaryContainer = Color(0xFFE8E7FF), onPrimaryContainer = Color(0xFF3830A3),
    secondary = Color(0xFF00775B), error = Color(0xFFB43047),
    secondaryContainer = Color(0xFFE8E7FF), onSecondaryContainer = Color(0xFF3830A3),
    background = Color(0xFFF4F5FA), surface = Color.White,
    onBackground = Color(0xFF171C35), onSurface = Color(0xFF171C35),
    onSurfaceVariant = Color(0xFF586079), outline = Color(0xFF747C96),
    outlineVariant = Color(0xFFDFE2F0), surfaceContainer = Color(0xFFF0F1F9)
)
private val night = darkColorScheme(
    primary = Color(0xFFA5B4FC), onPrimary = Color(0xFF182052),
    primaryContainer = Color(0xFF303968), onPrimaryContainer = Color(0xFFDCE2FF),
    secondary = Color(0xFF72E6C6), error = Color(0xFFFF9DAE),
    secondaryContainer = Color(0xFF303968), onSecondaryContainer = Color(0xFFDCE2FF),
    background = Color(0xFF0E1120), surface = Color(0xFF191E32),
    onBackground = Color(0xFFF2F3FF), onSurface = Color(0xFFF2F3FF),
    onSurfaceVariant = Color(0xFFB6BFD9), outline = Color(0xFF8993B1),
    outlineVariant = Color(0xFF333A55), surfaceContainer = Color(0xFF212841)
)

@OptIn(ExperimentalTextApi::class)
private val manrope = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map {
        Font(R.font.manrope, weight = it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
    }
)

private fun type(size: Int, height: Int, weight: FontWeight = FontWeight.Medium) =
    TextStyle(fontFamily = manrope, fontWeight = weight, fontSize = size.sp, lineHeight = height.sp)

private val ledgerType = Typography(
    headlineLarge = type(36, 44, FontWeight.Bold).copy(letterSpacing = (-1).sp),
    headlineMedium = type(30, 38, FontWeight.Bold).copy(letterSpacing = (-0.7).sp),
    headlineSmall = type(24, 32, FontWeight.Bold),
    titleLarge = type(21, 28, FontWeight.Bold),
    titleMedium = type(17, 24, FontWeight.Bold),
    titleSmall = type(15, 21, FontWeight.SemiBold),
    bodyLarge = type(16, 24, FontWeight.SemiBold),
    bodyMedium = type(14, 21), bodySmall = type(12, 18),
    labelLarge = type(14, 20, FontWeight.Bold), labelMedium = type(12, 16, FontWeight.Bold),
    labelSmall = type(11, 16, FontWeight.SemiBold)
)

@Composable
internal fun LedgerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) night else day,
        typography = ledgerType,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(12.dp), small = RoundedCornerShape(14.dp),
            medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(20.dp),
            extraLarge = RoundedCornerShape(26.dp)
        ),
        content = content
    )
}

@Composable
internal fun Modifier.screenEntrance(page: Any = Unit): Modifier {
    val reveal = remember(page) { Animatable(0f) }
    LaunchedEffect(page) { reveal.animateTo(1f, tween(230)) }
    return graphicsLayer {
        alpha = reveal.value
        translationY = 10.dp.toPx() * (1f - reveal.value)
    }
}

@Composable
internal fun Avatar(name: String) {
    val colors = MaterialTheme.colorScheme
    val initials = name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1) }
    Surface(shape = CircleShape, color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
        Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
            Text(initials.uppercase(), style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
internal fun BalancePanel(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge, color = Color(0xFF202254), contentColor = Color.White,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
    ) {
        Column(
            Modifier.fillMaxWidth().drawWithCache {
                val wash = Brush.linearGradient(listOf(Color(0xFF151B42), Color(0xFF373689), Color(0xFF5147C4)))
                val center = Offset(size.width * 1.03f, -size.height * 0.12f)
                val line = Stroke(1.dp.toPx())
                onDrawBehind {
                    drawRect(wash)
                    repeat(13) { i ->
                        drawCircle(Color.White.copy(alpha = 0.09f), (34 + i * 9).dp.toPx(), center, style = line)
                    }
                }
            }.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            content = content
        )
    }
}

@Composable
internal fun Summary(totals: Overview) {
    BalancePanel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Net balance", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.13f), contentColor = Color.White) {
                Text("AUD", Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium)
            }
        }
        Balance(totals.netCents, large = true, inverted = true)
        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = Color.White.copy(alpha = 0.22f))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SummaryAmount("Owed to you", totals.owedToMeCents, incoming = true)
            SummaryAmount("You owe", -totals.iOweCents, incoming = false)
        }
    }
}

@Composable
private fun SummaryAmount(label: String, cents: Long, incoming: Boolean) {
    Column(Modifier.widthIn(min = 124.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (incoming) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                null, Modifier.size(18.dp), tint = if (incoming) mint else rose)
            Text(label, style = MaterialTheme.typography.bodyMedium)
        }
        Balance(cents, inverted = true)
    }
}

private val mint = Color(0xFF91F8D7)
private val rose = Color(0xFFFFBDCB)

@Composable
internal fun Balance(cents: Long, large: Boolean = false, inverted: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val style = if (large) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.titleMedium
    Text(
        (if (cents > 0) "+" else "") + money(cents),
        color = when {
            cents > 0 -> if (inverted) mint else colors.secondary
            cents < 0 -> if (inverted) rose else colors.error
            inverted -> Color.White
            else -> colors.onSurface
        },
        style = style.copy(fontFeatureSettings = "tnum")
    )
}
