package com.example.jizhang.ui.splash

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.jizhang.data.db.entity.RecordType
import com.example.jizhang.ui.common.appleClickable
import com.example.jizhang.ui.common.formatShare
import com.example.jizhang.ui.theme.LocalTeaColors
import kotlinx.coroutines.delay
import kotlin.math.roundToInt


@Composable
fun FluidSplashScreen(
    onEnterApp: () -> Unit,
    onNavigateToAddRecord: ((Int?) -> Unit)? = null,
    viewModel: FluidSplashViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsState()
    GardenEntrance(state, onEnterApp, onNavigateToAddRecord)
}

@Composable
internal fun GardenEntrance(
    state: FluidSplashUiState,
    onEnterApp: () -> Unit,
    onNavigateToAddRecord: ((Int?) -> Unit)? = null
) {
    val dark = LocalTeaColors.current.isDark
    val ink = if (dark) Color(0xFFF4F7F6) else Color(0xFF254B4B)
    val jade = if (dark) Color(0xFFADE7D9) else Color(0xFF286F65)
    val gold = if (dark) Color(0xFFFFD6A2) else Color(0xFF995922)
    val button = if (dark) Color(0xFFD9EBE8) else Color(0xFF386A65)
    val buttonText = if (dark) Color(0xFF244647) else Color.White
    val view = LocalView.current
    DisposableEffect(view, dark) {
        val window = (view.context as? Activity)?.window
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        val status = bars?.isAppearanceLightStatusBars
        val navigation = bars?.isAppearanceLightNavigationBars
        bars?.isAppearanceLightStatusBars = !dark
        bars?.isAppearanceLightNavigationBars = !dark
        onDispose {
            if (status != null) bars.isAppearanceLightStatusBars = status
            if (navigation != null) bars.isAppearanceLightNavigationBars = navigation
        }
    }
    var notice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(notice) {
        if (notice != null) {
            delay(2300)
            notice = null
        }
    }
    val ready = state.yearMonthDisplay.isNotBlank()
    val hasData = state.incomeCents > 0 || state.expenseCents > 0
    val income = (state.incomeRatio * 1000).roundToInt().coerceIn(0, 1000)
    fun share(isIncome: Boolean): String {
        if (!ready) return "···"
        if (!hasData) return "0%"
        val tenths = if (isIncome) income else 1000 - income
        val amount = if (isIncome) state.incomeCents else state.expenseCents
        return when {
            tenths == 0 && amount > 0 -> "<0.1%"
            tenths == 1000 && state.incomeCents > 0 && state.expenseCents > 0 -> ">99.9%"
            else -> formatShare(tenths / 10.0)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(lakeMist(dark))) {
        val compact = maxHeight < 700.dp
        val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val viewport = maxHeight
        val viewportWidth = maxWidth
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = viewport),
            horizontalAlignment = Alignment.CenterHorizontally) {
            val sceneHeight = minOf(viewport * .64f, viewport - bottomInset - if (compact) 205.dp else 256.dp)
            Box(Modifier.fillMaxWidth().height(sceneHeight.coerceAtLeast(240.dp))) {
                FluidSplashCanvas(dark, state.incomeRatio.takeIf { hasData }, Modifier.fillMaxSize()) {
                    notice = listOf("风过湖面，水波轻漾", "云开山远，轻舟自在", "山色入湖，云影随风").random()
                }
                Column(Modifier.align(Alignment.TopCenter).statusBarsPadding()
                    .padding(top = if (compact) 4.dp else viewport * .035f),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("YoDu", fontFamily = FontFamily.Serif, fontSize = if (compact) 30.sp else 40.sp,
                        fontWeight = FontWeight.Medium, color = ink)
                    Text(state.yearMonthDisplay, fontSize = 14.sp, color = ink.copy(alpha = .78f))
                }
            }
            val fontScale = LocalDensity.current.fontScale
            val stacked = viewportWidth < 326.dp * fontScale
            val small = viewportWidth < 380.dp * fontScale || compact
            val numberSize = if (small) 25.sp else 30.sp
            val rule = ink.copy(alpha = .21f)
            Spacer(Modifier.height(if (compact) 4.dp else 12.dp))
            Row(Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically) {
                listOf(true, false).forEach { incoming ->
                    if (!incoming) Spacer(Modifier.width(1.dp).height(25.dp).background(rule))
                    val title = if (incoming) "收入" else "支出"
                    val value = share(incoming)
                    val tint = if (incoming) jade else gold
                    val metric = Modifier.weight(1f).heightIn(min = 52.dp).appleClickable(role = Role.Button) {
                        if (onNavigateToAddRecord != null) {
                            onNavigateToAddRecord(if (incoming) RecordType.INCOME else RecordType.EXPENSE)
                        } else if (ready) notice = "本月" + title + "占比 " + value
                    }
                    val amount = buildAnnotatedString {
                        append(value.removeSuffix("%"))
                        if (value.endsWith('%')) withStyle(SpanStyle(fontSize = 16.sp)) { append('%') }
                    }
                    if (stacked) {
                        Column(metric, horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(title, color = tint, fontSize = 13.sp)
                            Text(amount, fontFamily = FontFamily.Serif, color = ink, fontSize = 22.sp)
                        }
                    } else {
                        Row(metric, horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(title, color = tint, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text(amount, fontFamily = FontFamily.Serif, color = ink,
                                fontSize = numberSize, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
            Spacer(Modifier.height(if (compact) 8.dp else 14.dp))
            Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally)) {
                Spacer(Modifier.width(26.dp).height(1.dp).background(rule))
                Text(notice ?: if (ready) state.quote else "", color = ink.copy(alpha = .77f),
                    fontSize = 13.sp, lineHeight = 20.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f, fill = false))
                Spacer(Modifier.width(26.dp).height(1.dp).background(rule))
            }
            Spacer(Modifier.height(if (compact) 24.dp else (viewport * .055f).coerceAtMost(58.dp)))
            Row(Modifier.clip(CircleShape).background(button).appleClickable(role = Role.Button, onClick = onEnterApp)
                .heightIn(min = 50.dp).padding(horizontal = 38.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Text("进入账本", color = buttonText, fontWeight = FontWeight.Medium, fontSize = 16.sp)
                Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(19.dp), tint = buttonText)
            }
            Spacer(Modifier.navigationBarsPadding().height(14.dp))
        }
    }
}
