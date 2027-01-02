package heizige.kk.khatkit.app.feature.onboarding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.LocalPageRoute
import heizige.kk.khatkit.app.PageBackInterceptor
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.permission.PermissionChecklist
import heizige.kk.khatkit.app.feature.settings.ThemeColorList
import heizige.kk.khatkit.app.feature.splash.SplashGlyph
import heizige.kk.khatkit.app.feature.splash.SplashGlyph.drawSplashGlyph
import heizige.kk.khatkit.uikit.mochi.LocalKkEffectsEnabled
import heizige.kk.khatkit.uikit.mochi.Md3Checkbox
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiPageControl
import ui.feice.mochi.basic.MochiPageControlDefaults
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.content.MochiBlurCrossfade
import ui.feice.mochi.effect.content.MochiBlurText
import ui.feice.mochi.effect.content.MochiBlurTransitions
import ui.feice.mochi.effect.content.MochiBlurVisibility
import ui.feice.mochi.effect.content.mochiBlurReveal
import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiTitleBarDefaults
import ui.feice.mochi.theme.LocalMochiContentMaxWidth
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.emphasized
import ui.feice.mochi.welcome.MochiHandwrittenHello

internal enum class GreetingStep {
    Welcome, Agreement, Permissions, AiSetup, Appearance;

    fun canEnter(accepted: Boolean) = this <= Agreement || accepted
}

@Composable
fun GreetingPage(onFinish: () -> Unit, onExit: () -> Unit, splashFinished: Boolean = true) {
    var step by rememberSaveable { mutableStateOf(GreetingStep.Welcome) }
    var accepted by rememberSaveable { mutableStateOf(false) }
    val agreement = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val reduceMotion = rememberKkReduceMotion()
    val animateEffects = !reduceMotion && LocalKkEffectsEnabled.current
    var firstWelcome by rememberSaveable { mutableStateOf(true) }
    val transition = if (!animateEffects) {
        MochiBlurTransitions.Replace.copy(enter = snap(), exit = snap())
    } else MochiBlurTransitions.Replace
    val back by rememberUpdatedState {
        if (step == GreetingStep.Welcome) onExit() else step = GreetingStep.entries[step.ordinal - 1]
    }
    val route = LocalPageRoute.current
    val token = remember { Any() }
    DisposableEffect(route) {
        PageBackInterceptor.push(token, route) { back(); true }
        onDispose { PageBackInterceptor.pop(token) }
    }

    fun select(target: GreetingStep) {
        if (!target.canEnter(accepted)) return
        firstWelcome = false
        step = target
    }

    Box(
        Modifier.fillMaxSize().background(MochiDefaults.groupedBackground()).systemBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier.widthIn(max = LocalMochiContentMaxWidth.current).fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.fillMaxWidth().height(MochiTitleBarDefaults.Height)
                    .padding(horizontal = MochiButtonDefaults.BarHorizontalPadding),
                contentAlignment = Alignment.CenterStart,
            ) {
                MochiBlurVisibility(step != GreetingStep.Welcome, transition = transition) {
                    MochiBackButton(onClick = back)
                }
                Box(Modifier.align(Alignment.CenterEnd)) {
                    MochiBlurVisibility(step != GreetingStep.Appearance, transition = transition) {
                        MochiBarIconButton(onClick = onExit, navId = "close", contentKey = "x") {
                            MochiLucideIcon(
                                "x",
                                contentDescription = stringResource(R.string.greeting_close),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
            MochiBlurCrossfade(step, Modifier.weight(1f).fillMaxWidth().clipToBounds(), transition) { page ->
                when (page) {
                    GreetingStep.Welcome -> Welcome(animate = animateEffects, firstWelcome = firstWelcome) {
                        WelcomeGlyph(ready = splashFinished, animate = firstWelcome && !reduceMotion)
                    }
                    GreetingStep.Agreement -> Agreement(agreement, accepted) {
                        if (step == GreetingStep.Agreement) accepted = !accepted
                    }
                    GreetingStep.Permissions -> PermissionChecklist(header = {
                        GreetingHeading(R.string.greeting_title_permissions, R.string.greeting_permissions_hint)
                    })
                    GreetingStep.AiSetup -> GreetingProviders()
                    GreetingStep.Appearance -> ThemeColorList(rememberLazyListState(), PaddingValues(0.dp)) {
                        GreetingHeading(R.string.greeting_title_settings, R.string.greeting_settings_subtitle)
                    }
                }
            }
            Box(Modifier.height(MochiPageControlDefaults.Height), contentAlignment = Alignment.Center) {
                MochiBlurVisibility(step != GreetingStep.Welcome, transition = transition) {
                    MochiPageControl(
                        pageCount = GreetingStep.entries.size,
                        position = { step.ordinal.toFloat() },
                        onPageSelect = { select(GreetingStep.entries[it]) },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            val reading = step == GreetingStep.Agreement && !accepted && agreement.canScrollForward
            val label = when {
                reading -> R.string.greeting_action_read
                step == GreetingStep.Appearance -> R.string.greeting_action_finish
                else -> R.string.greeting_action_next
            }
            MochiButton(
                onClick = {
                    when {
                        reading -> scope.launch {
                            if (animateEffects) agreement.animateScrollToItem(2) else agreement.scrollToItem(2)
                        }
                        step == GreetingStep.Appearance -> if (accepted) onFinish()
                        else -> select(GreetingStep.entries[step.ordinal + 1])
                    }
                },
                enabled = step != GreetingStep.Agreement || reading || accepted,
                modifier = Modifier.padding(horizontal = 24.dp).widthIn(min = 160.dp),
                minHeight = 54.dp,
            ) {
                MochiBlurText(stringResource(label), style = MochiTheme.textStyles.bodyLarge.emphasized())
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun WelcomeGlyph(ready: Boolean, animate: Boolean) {
    // 只复用启动字形的绘入阶段，不接后面的光标闪烁和圆环退场。
    val duration = SplashGlyph.DRAW_IN_MILLIS
    var finished by rememberSaveable { mutableStateOf(!animate) }
    val elapsed = remember { Animatable(if (finished) duration.toFloat() else 0f) }
    LaunchedEffect(ready, animate) {
        if (finished) return@LaunchedEffect
        if (!animate) {
            elapsed.snapTo(duration.toFloat())
        } else if (ready) {
            elapsed.animateTo(duration.toFloat(), tween(duration, easing = LinearEasing))
        } else return@LaunchedEffect
        finished = true
    }
    val primary = MochiTheme.colorScheme.primary
    Canvas(Modifier.size(168.dp).testTag("welcomeGlyph")) {
        drawSplashGlyph(
            center = center,
            unit = 112.dp.toPx().coerceAtMost(size.minDimension) / (2f * SplashGlyph.HALF_EXTENT),
            millis = elapsed.value,
            color = primary,
        )
    }
}

@Composable
private fun Welcome(animate: Boolean, firstWelcome: Boolean, icon: @Composable () -> Unit) {
    val lead = remember { if (firstWelcome) 700L else 0L }
    val clock = remember(animate) { Animatable(if (animate) 0f else 700f) }
    LaunchedEffect(clock) {
        if (animate) {
            delay(lead)
            clock.animateTo(700f, tween(700, easing = LinearEasing))
        }
    }
    // 与示例的两个文字槽共用时钟，绘制时读取进度，不逐帧重组。
    fun Modifier.rise(offsetMs: Int) = mochiBlurReveal({
        val remaining = 1f - ((clock.value - offsetMs) / 480f).coerceIn(0f, 1f)
        1f - remaining * remaining * remaining
    }, blur = 10.dp, rise = 22.dp)

    val scroll = rememberScrollState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize()
                .verticalScroll(scroll, flingBehavior = MochiScrollDefaults.flingBehavior())
                .heightIn(min = maxHeight)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            icon()
            Spacer(Modifier.height(20.dp))
            MochiHandwrittenHello(
                animate = animate,
                color = MochiTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth().height(96.dp),
                startDelay = lead,
            )
            Spacer(Modifier.height(18.dp))
            Text(
                stringResource(R.string.greeting_welcome_title, stringResource(R.string.app_name)),
                style = MochiTheme.textStyles.titleLarge.emphasized().copy(textAlign = TextAlign.Center),
                modifier = Modifier.rise(140),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.greeting_welcome_desc),
                style = MochiTheme.textStyles.bodyLarge.copy(textAlign = TextAlign.Center),
                color = MochiTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.rise(210),
            )
        }
    }
}

@Composable
internal fun GreetingHeading(title: Int, subtitle: Int) {
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(title),
            style = MochiTheme.textStyles.largeTitle.copy(textAlign = TextAlign.Center),
        )
        Text(
            stringResource(subtitle),
            style = MochiTheme.textStyles.bodyLarge.copy(textAlign = TextAlign.Center),
            color = MochiTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Agreement(state: LazyListState, accepted: Boolean, toggle: () -> Unit) {
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize().mochiScrollFadeMask(state),
        contentPadding = PaddingValues(horizontal = MochiDefaults.PageHorizontalPadding, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(MochiDefaults.SectionSpacing),
        flingBehavior = MochiScrollDefaults.flingBehavior(),
    ) {
        item { GreetingHeading(R.string.greeting_title_agreement, R.string.greeting_agreement_subtitle) }
        item {
            Text(
                stringResource(R.string.greeting_agreement_text),
                style = MochiTheme.textStyles.body,
                modifier = Modifier.padding(horizontal = MochiListDefaults.RowPadding),
            )
        }
        item {
            MochiListSection {
                MochiListRow(
                    title = stringResource(R.string.greeting_agreement_accept),
                    onClick = toggle,
                    role = Role.Checkbox,
                    toggleableState = ToggleableState(accepted),
                    leading = { Md3Checkbox(checked = accepted, onCheckedChange = null) },
                )
            }
        }
    }
}
