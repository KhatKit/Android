package heizige.kk.khatkit.app.feature.settings

import ui.feice.mochi.basic.MochiBarIconButton

import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import androidx.compose.ui.platform.LocalResources
import android.content.Context
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import heizige.kk.khatkit.app.R
import android.os.Build
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.runtime.rememberUpdatedState
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.BuildConfig
import heizige.kk.khatkit.app.core.ui.components.ui.mochi.MochiSettingsPageScaffold
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.icons.navigation.refresh
import heizige.kk.khatkit.app.core.ui.icons.navigation.arrowForward
import heizige.kk.khatkit.app.core.ui.theme.PageMetrics
import heizige.kk.khatkit.uikit.mochi.MochiIconButton
import kotlinx.coroutines.delay
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

/**
 * 关于页图标彩蛋的落点：一个不在任何菜单里的「隐藏终端」。
 *
 * 为什么不是跳到真的工作区终端：那要一个 workspace + shell 会话，彩蛋就不该先让你去建东西；
 * 这里是一块纯 UI 的假终端，但它把版本、设备、构建这些真信息用真命令吐出来，还能输入
 * help / version / mochi / egg / clear / exit —— 有来有回，才像一个彩蛋，而不是一张静态图。
 *
 * 视觉全走主题：面板是分组卡片底色压一层 5% 主色（像一块墨绿玻璃屏，但没有硬编码色值），
 * 文字用等宽字体 + Mochi 的字阶，状态色取自 colorScheme（primary / onSurfaceVariant / error）。
 */
@Composable
fun AboutTerminalPage() {
    val navController = LocalNavController.current
    var replay by remember { mutableIntStateOf(0) }

    MochiSettingsPageScaffold(
        scrollUnderTopBar = false,
        title = stringResource(R.string.setting_terminal_title),
        actions = {
            MochiBarIconButton(
                navId = "replay",
                contentKey = refresh.name,
                onClick = { replay += 1 },
            ) {
                Icon(
                    imageVector = refresh,
                    contentDescription = stringResource(R.string.setting_terminal_replay),
                    tint = MochiTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    ) { innerPadding ->
        TerminalPanel(
            replay = replay,
            onExit = { navController.popBackStack() },
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = PageMetrics.TopContentPadding,
                    bottom = 16.dp,
                ),
        )
    }
}

/** 一行的语气：决定颜色，不决定字号 —— 终端里所有文字同一档等宽。 */
private enum class TermLevel { Prompt, Output, Dim, Success, Error }

private data class TermLine(val text: String, val level: TermLevel)

@Composable
private fun TerminalPanel(
    replay: Int,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MochiTheme.colorScheme
    val context = LocalContext.current
    val resources = LocalResources.current
    val configuration = LocalConfiguration.current
    val scroll = rememberScrollState()
    val lines = remember { mutableStateListOf<TermLine>() }
    var input by remember { mutableStateOf("") }
    var booting by remember { mutableStateOf(true) }

    val mono = MochiTheme.textStyles.footnote.copy(
        fontFamily = FontFamily.Monospace,
        lineHeight = MochiTheme.textStyles.footnote.lineHeight,
    )

    fun color(level: TermLevel) = when (level) {
        TermLevel.Prompt -> cs.primary
        TermLevel.Output -> cs.onSurface
        TermLevel.Dim -> cs.onSurfaceVariant.copy(alpha = 0.75f)
        TermLevel.Success -> cs.primary
        TermLevel.Error -> cs.error
    }

    fun echo(text: String, level: TermLevel = TermLevel.Output) {
        lines.add(TermLine(text, level))
    }

    fun run(raw: String) {
        val command = raw.trim()
        if (command.isEmpty()) return
        echo(resources.getString(R.string.setting_terminal_echo, command), TermLevel.Prompt)
        when (command.lowercase()) {
            "help", "?" -> {
                echo(resources.getString(R.string.setting_terminal_help_help))
                echo(resources.getString(R.string.setting_terminal_help_version))
                echo(resources.getString(R.string.setting_terminal_help_mochi))
                echo(resources.getString(R.string.setting_terminal_help_egg))
                echo(resources.getString(R.string.setting_terminal_help_whoami))
                echo(resources.getString(R.string.setting_terminal_help_clear))
                echo(resources.getString(R.string.setting_terminal_help_exit))
            }
            "version", "ver" -> {
                echo(resources.getString(R.string.setting_terminal_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE))
                echo(resources.getString(R.string.setting_terminal_package, BuildConfig.APPLICATION_ID))
                echo(resources.getString(R.string.setting_terminal_abis, Build.SUPPORTED_ABIS.joinToString(", ")))
            }
            "mochi" -> {
                echo(resources.getString(R.string.setting_terminal_mochi), TermLevel.Success)
                echo(resources.getString(R.string.setting_terminal_curves), TermLevel.Dim)
                echo(resources.getString(R.string.setting_terminal_project), TermLevel.Dim)
            }
            "egg" -> {
                echo(resources.getString(R.string.setting_terminal_egg), TermLevel.Success)
                echo(resources.getString(R.string.setting_terminal_egg_entry), TermLevel.Dim)
            }
            "whoami" -> echo(resources.getString(R.string.setting_terminal_whoami), TermLevel.Success)
            "sudo" -> echo(resources.getString(R.string.setting_terminal_sudo), TermLevel.Dim)
            "clear", "cls" -> lines.clear()
            "exit", "quit", "q" -> onExit()
            else -> echo(resources.getString(R.string.setting_terminal_unknown, command), TermLevel.Error)
        }
    }

    // 启动日志：一行一行打出来。replay 变了就清屏重放。
    val reduced by rememberUpdatedState(rememberKkReduceMotion())
    LaunchedEffect(replay, configuration) {
        lines.clear()
        booting = true
        input = ""
        val script = buildBootLine(context)
        for (line in script) {
            if (reduced) {
                lines.add(line)
                continue
            }
            lines.add(TermLine("", line.level))
            val typed = StringBuilder()
            for (char in line.text) {
                if (reduced) {
                    lines[lines.lastIndex] = line
                    break
                }
                typed.append(char)
                lines[lines.lastIndex] = TermLine(typed.toString(), line.level)
                delay(if (char == ' ') 2L else 7L)
            }
            if (!reduced) delay(80)
        }
        booting = false
    }

    // 打字/新命令都让画面贴着底部；用「行数 + 末行字数」当 key，每多一个字滚一次
    val tailKey = lines.size to (lines.lastOrNull()?.text?.length ?: 0)
    LaunchedEffect(tailKey) {
        scroll.scrollTo(scroll.maxValue)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(MochiTheme.shapes.extraLarge)
            // 墨绿玻璃屏：分组卡片底色上压 5% 主色，深浅色都成立，且没有硬编码色值
            .background(cs.primary.copy(alpha = 0.05f).compositeOver(MochiDefaults.groupedContainer()))
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        // 标题栏：三个装饰点 + 会话名（终端语言，但圆点大小/间距走 Mochi 的同心关系）
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(Modifier.size(9.dp).clip(MochiTheme.shapes.full).background(cs.error.copy(alpha = 0.55f)))
            Box(Modifier.size(9.dp).clip(MochiTheme.shapes.full).background(cs.tertiary.copy(alpha = 0.55f)))
            Box(Modifier.size(9.dp).clip(MochiTheme.shapes.full).background(cs.primary.copy(alpha = 0.55f)))
            Text(
                text = stringResource(R.string.setting_terminal_session),
                style = mono.copy(fontWeight = FontWeight.Medium),
                color = cs.onSurfaceVariant.copy(alpha = 0.8f),
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp)
                .height(1.dp)
                .background(cs.onSurfaceVariant.copy(alpha = 0.12f)),
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scroll, flingBehavior = MochiScrollDefaults.flingBehavior()),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            lines.forEach { line ->
                Text(
                    text = line.text,
                    style = mono,
                    color = color(line.level),
                )
            }
            if (!booting) {
                // 光标：跟着输入行走；没有输入时是一枚常亮的方块
                TerminalPrompt(
                    input = input,
                    onInputChange = { input = it },
                    onSubmit = {
                        run(input)
                        input = ""
                    },
                    mono = mono,
                )
            } else {
                if (!reduced) BlinkingCursor(color = cs.primary)
            }
        }
    }
}

/** 命令行：一个等宽输入框 + 行首箭头 + 发送按钮。 */
@Composable
private fun TerminalPrompt(
    input: String,
    onInputChange: (String) -> Unit,
    onSubmit: () -> Unit,
    mono: TextStyle,
) {
    val cs = MochiTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text = stringResource(R.string.setting_terminal_prompt), style = mono, color = cs.primary)
        BasicTextField(
            value = input,
            onValueChange = onInputChange,
            modifier = Modifier.weight(1f),
            textStyle = mono.copy(color = cs.onSurface),
            cursorBrush = SolidColor(cs.primary),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { onSubmit() }),
            decorationBox = { inner ->
                Box {
                    if (input.isEmpty()) {
                        Text(
                            text = stringResource(R.string.setting_terminal_hint),
                            style = mono,
                            color = cs.onSurfaceVariant.copy(alpha = 0.5f),
                        )
                    }
                    inner()
                }
            },
        )
        MochiIconButton(onClick = onSubmit, shapes = IconButtonDefaults.shapes()) {
            Icon(
                imageVector = arrowForward,
                contentDescription = stringResource(R.string.setting_terminal_execute),
                tint = if (input.isBlank()) cs.onSurfaceVariant.copy(alpha = 0.4f) else cs.primary,
            )
        }
    }
}

/** 打字时的方块光标：一秒一闪。 */
@Composable
private fun BlinkingCursor(color: Color) {
    val transition = rememberInfiniteTransition(label = "termCursor")
    val alpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(520, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "termCursorAlpha",
    )
    Text(
        text = stringResource(R.string.setting_terminal_cursor),
        color = color.copy(alpha = alpha),
        style = MochiTheme.textStyles.footnote.copy(fontFamily = FontFamily.Monospace),
    )
}

/** 启动日志脚本：设备信息是真的，其余是彩蛋话术。 */
private fun buildBootLine(context: Context): List<TermLine> = listOf(
    TermLine(context.getString(R.string.setting_terminal_boot), TermLevel.Prompt),
    TermLine(context.getString(R.string.setting_terminal_kernel), TermLevel.Dim),
    TermLine(context.getString(R.string.setting_terminal_surface, Build.MANUFACTURER, Build.MODEL), TermLevel.Dim),
    TermLine(context.getString(R.string.setting_terminal_android, Build.VERSION.RELEASE, Build.VERSION.SDK_INT), TermLevel.Dim),
    TermLine(context.getString(R.string.setting_terminal_build, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE), TermLevel.Dim),
    TermLine("", TermLevel.Output),
    TermLine(context.getString(R.string.setting_terminal_ready), TermLevel.Success),
    TermLine(context.getString(R.string.setting_terminal_boot_help), TermLevel.Output),
    TermLine("", TermLevel.Output),
)
