package dev.amacomputernerd.smartledger.ui

import androidx.activity.compose.LocalActivity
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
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

private val midnight = night.copy(
    background = Color.Black, surface = Color(0xFF0C0C11),
    surfaceDim = Color.Black, surfaceBright = Color(0xFF27272F),
    surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF08080B),
    surfaceContainer = Color(0xFF111116), surfaceContainerHigh = Color(0xFF17171E),
    surfaceContainerHighest = Color(0xFF212128), surfaceVariant = Color(0xFF212128),
    outlineVariant = Color(0xFF30303A)
)

private fun ColorScheme.tinted(primary: Color, highlight: Color = primary): ColorScheme {
    val container = lerp(surface, highlight, 0.16f)
    val foreground = lerp(highlight, onSurface, 0.3f)
    return copy(
        primary = primary, surfaceTint = primary,
        primaryContainer = container, onPrimaryContainer = foreground,
        secondaryContainer = container, onSecondaryContainer = foreground
    )
}

internal enum class ThemePreset(
    val label: String,
    private val palette: ColorScheme? = null,
    val creative: Boolean = false
) {
    SYSTEM("System (default)"),
    SIMPLE_LIGHT("Simple Light", day),
    SIMPLE_DARK("Simple Dark", night),
    SIMPLE_MIDNIGHT("Simple Midnight", midnight),
    FIREFOX("Firefox", day.tinted(Color(0xFFC44800), Color(0xFFFF7900)), creative = true),
    OCEAN("Ocean", night.tinted(Color(0xFF79CAFF), Color(0xFF42A5FF)), creative = true),
    SPACE("Space", midnight.tinted(Color(0xFFCA9AFF), Color(0xFFAC67FF)), creative = true),
    FURRY("Furry", night.copy(
        background = Color(0xFF210F2C), surface = Color(0xFF351B40),
        surfaceContainer = Color(0xFF422350), surfaceContainerHigh = Color(0xFF4A2755),
        onSurfaceVariant = Color(0xFFE4C9E9), outlineVariant = Color(0xFF68446E),
        onPrimary = Color(0xFF420B38)
    ).tinted(Color(0xFFFF91CD), Color(0xFF60F1E2)), creative = true);

    fun colors(systemDark: Boolean): ColorScheme = palette ?: if (systemDark) night else day
}

@Composable
internal fun LedgerTheme(settings: LedgerSettings, content: @Composable () -> Unit) {
    val colors = settings.theme.colors(isSystemInDarkTheme())
    val dark = colors.background.luminance() < 0.5f
    val window = LocalActivity.current?.window
    SideEffect {
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }
    MaterialTheme(
        colorScheme = colors,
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
    val accent = MaterialTheme.colorScheme.primary
    Surface(
        shape = MaterialTheme.shapes.extraLarge, color = Color(0xFF202254), contentColor = Color.White,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
    ) {
        Column(
            Modifier.fillMaxWidth().drawWithCache {
                val ink = Color(0xFF151B42)
                val wash = Brush.linearGradient(listOf(ink, lerp(ink, accent, 0.42f), lerp(ink, accent, 0.68f)))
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
