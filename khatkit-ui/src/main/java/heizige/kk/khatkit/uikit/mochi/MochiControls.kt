package heizige.kk.khatkit.uikit.mochi

import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.MochiSlider
import ui.feice.mochi.basic.MochiTextFieldDefaults
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.utils.MochiHapticProfile
import androidx.compose.ui.draw.clip
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import ui.feice.mochi.effect.content.mochiAnimateHeight
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import ui.feice.mochi.basic.MochiButton as MochiRealButton
import ui.feice.mochi.basic.MochiButtonColors
import ui.feice.mochi.basic.MochiButtonDefaults as RealButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle as MochiRealButtonStyle
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiDialogDefaults
import ui.feice.mochi.basic.MochiIconButton as MochiRealIconButton
import ui.feice.mochi.effect.elastic.mochiPressDeform
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.width
import ui.feice.mochi.list.MochiListChevron
import ui.feice.mochi.list.MochiListDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import kotlin.math.roundToInt
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.stringResource
import heizige.kk.khatkit.uikit.R
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import ui.feice.mochi.basic.Text
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.anim.MochiTransition
import ui.feice.mochi.basic.MochiCheckbox
import ui.feice.mochi.utils.rememberMochiHaptics
import androidx.compose.ui.draw.alpha

/**
 * P4b：Kedge 按钮/标签/表单族的 Mochi 版。
 *
 * 与 P4a 同策略：参数名沿用旧 Kedge 组件，调用点只改名字；Miuix/MD3 专有参数
 * （miuixColors/shapes 等）只收不用；按钮配色只接受 MochiButtonColors。
 *
 * 兼容旧表单的选择语义：
 *  - [KkSwitch]：开关，保持「即时生效」语义；
 *  - [Md3Checkbox] / [Md3RadioButton]：名称保留以兼容调用点，外观委托 MochiCheckbox；
 *    外层分别保留复选/单选语义与至少 44dp 的点击范围，不把选择改成开关。
 */

enum class MochiButtonVariant { Primary, Secondary }
enum class MochiIconButtonVariant { Standard, Tonal, Filled }
enum class MochiStatusLevel { Neutral, Info, Success, Warning, Error }

object MochiButtonDefaults {
    val ContentPadding = ui.feice.mochi.basic.MochiButtonDefaults.ContentPadding
}

/** 旧页面槽里还有 Material Text / Icon。必须在按钮内部读取实际前景色（含禁用态）。 */
@Composable
internal fun ButtonContent(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        androidx.compose.material3.LocalContentColor provides ui.feice.mochi.theme.LocalContentColor.current,
        androidx.compose.material3.LocalTextStyle provides ui.feice.mochi.theme.LocalTextStyle.current,
        content = content,
    )
}

@Composable
fun MochiButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    variant: MochiButtonVariant = MochiButtonVariant.Primary,
    /** 旧 Miuix 配色：只收不用。 */
    miuixColors: Any? = null,
    contentPadding: PaddingValues = MochiButtonDefaults.ContentPadding,
    interactionSource: Any? = null,
    shapes: Any? = null,
    colors: MochiButtonColors? = null,
    miuixCornerRadius: Dp = 24.dp,
    content: @Composable RowScope.() -> Unit,
) {
    // INT2①：直接走 Mochi 真按钮 —— 按压缩放 1.08、跟手位移、pressedContainer 高光、glow 与触觉都由库内实现，
    // 这里只保留旧调用面（variant/contentPadding）。
    val style = if (variant == MochiButtonVariant.Primary) MochiRealButtonStyle.Filled else MochiRealButtonStyle.Tonal
    MochiRealButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        style = style,
        colors = colors ?: RealButtonDefaults.colors(style),
        contentPadding = contentPadding,
    ) { ButtonContent { content() } }
}

/** 只在自定义对话框的操作槽中指定角色，正文里的文字按钮仍使用 Text。 */
val LocalKkDialogActionRole = androidx.compose.runtime.staticCompositionLocalOf<MochiDialogActionRole?> { null }

@Composable
fun MochiTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    interactionSource: Any? = null,
    shapes: Any? = null,
    colors: MochiButtonColors? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val role = LocalKkDialogActionRole.current
    val style = when (role) {
        null -> MochiRealButtonStyle.Text
        MochiDialogActionRole.Primary -> MochiRealButtonStyle.ProminentGlass
        else -> MochiRealButtonStyle.Tonal
    }
    val base = RealButtonDefaults.colors(style)
    val palette = colors ?: if (role == null) base else {
        val dialog = MochiDialogDefaults.colors()
        base.copy(
            container = if (role == MochiDialogActionRole.Primary) dialog.primary else dialog.button,
            content = when (role) {
                MochiDialogActionRole.Primary -> dialog.onPrimary
                MochiDialogActionRole.Destructive -> dialog.destructive
                else -> dialog.buttonContent
            },
        )
    }
    MochiRealButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        style = style,
        colors = palette,
        contentPadding = contentPadding,
    ) { ButtonContent { content() } }
}

/**
 * 顶栏里的图标按钮是否按「栏按钮」画（有底色 + 玻璃/模糊，和设置页左上返回同一套）。
 * 由顶栏组件（MochiTitleBar 的各处包装）下发，页面不用自己判断。
 */
val LocalKkBarIconButton = androidx.compose.runtime.staticCompositionLocalOf { false }

/** 顶栏按钮槽的包装：里面用 [MochiIconButton] 会按栏按钮（圆底 + 栏玻璃/模糊 + 栏颜色）画。 */
@Composable
fun KkBarIconScope(content: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(LocalKkBarIconButton provides true, content = content)
}

/**
 * 栏按钮的配色：**故意不是** [MochiButtonDefaults.barColors] 的那个值 — 库里的 barGlass 只在
 * 配色等于默认值时画玻璃。栏按钮画成玻璃时，面色跟着栏背后滚过去的内容变（快速滑动时
 * 返回键的圆底会暗一档再回来，实测圆盘均值 225 → 213，约 0.7s），看起来像「闪一下变色」。
 *
 * 这里把 container 的 alpha 压到 0.995：视觉上和不透明一样，但不再等于默认值，于是按钮走纯色胶囊 ——
 * 和 Mochi 实例（demo 的目录页/聊天页）同一种样子，也不再随背后内容变色。
 */
@Composable
fun kkSolidBarColors(): ui.feice.mochi.basic.MochiButtonColors =
    ui.feice.mochi.basic.MochiButtonDefaults.barColors()
        .let { it.copy(container = it.container.copy(alpha = 0.995f)) }

/** 栏按钮用根主题的材质和配色。 */
@Composable
fun kkBarButtonColors(): ui.feice.mochi.basic.MochiButtonColors =
    if (LocalKkGlassButtons.current) {
        ui.feice.mochi.basic.MochiButtonDefaults.barColors()
    } else {
        kkSolidBarColors()
    }

@Composable
fun MochiIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    variant: MochiIconButtonVariant = MochiIconButtonVariant.Standard,
    shapes: Any? = null,
    colors: MochiButtonColors? = null,
    content: @Composable () -> Unit,
) {
    // 顶栏上下文：和 MochiBackButton 同一枚栏按钮（圆底 + 栏的配色）
    if (LocalKkBarIconButton.current) {
        MochiBarIconButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            colors = colors ?: kkBarButtonColors(),
            content = { ButtonContent(content) },
        )
        return
    }
    // 正文内嵌按钮用实色，浮动栏材质由上面的栏按钮承接。
    val style = when (variant) {
        MochiIconButtonVariant.Standard -> MochiRealButtonStyle.Text
        MochiIconButtonVariant.Tonal -> MochiRealButtonStyle.Tonal
        MochiIconButtonVariant.Filled -> MochiRealButtonStyle.Filled
    }
    MochiRealIconButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        style = style,
        colors = colors ?: RealButtonDefaults.colors(style),
    ) { ButtonContent(content) }
}

@Composable
private fun MochiFieldFrame(
    shape: Shape,
    enabled: Boolean,
    isError: Boolean,
    label: String?,
    supportingText: String?,
    content: @Composable () -> Unit,
) {
    val scheme = MochiTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth()) {
        label?.let {
            Text(text = it, color = scheme.onSurfaceVariant, style = MochiTheme.textStyles.footnote)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(scheme.surfaceContainer, shape)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) { content() }
        supportingText?.let {
            Text(
                text = it,
                color = if (isError) scheme.error else scheme.onSurfaceVariant,
                style = MochiTheme.textStyles.footnote,
            )
        }
    }
}

/**
 * 带 composable 槽位的 Mochi 输入框（[Md3OutlinedTextFieldWithSlots] / [Md3TextFieldWithSlots] 的底座）。
 *
 * 外观照库里的 MochiTextField：填充底色、不描边，单行是 48dp 胶囊、多行是圆角矩形；
 * label 放在框上方（footnote、次要色），placeholder 用次要色，supporting 在框下方，
 * 错误态只换底色（error 12%），不做 MD3 的整圈描边。
 *
 * 保留「槽位」这层 API：label / placeholder / supportingText / leading / trailing 仍是 composable，
 * 存量 100+ 个调用点不用改签名。
 */
@Composable
private fun MochiSlotField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier,
    label: (@Composable () -> Unit)?,
    placeholder: (@Composable () -> Unit)?,
    enabled: Boolean,
    readOnly: Boolean,
    isError: Boolean,
    supportingText: (@Composable () -> Unit)?,
    leadingIcon: (@Composable () -> Unit)?,
    trailingIcon: (@Composable () -> Unit)?,
    singleLine: Boolean,
    minLines: Int,
    maxLines: Int,
    keyboardOptions: KeyboardOptions,
    keyboardActions: KeyboardActions,
    visualTransformation: VisualTransformation,
    shapeOverride: Shape?,
    textStyle: TextStyle?,
) {
    val cs = MochiTheme.colorScheme
    val colors = MochiTextFieldDefaults.colors()
    val fieldShape = shapeOverride ?: if (singleLine) {
        MochiTextFieldDefaults.Shape
    } else {
        MochiRoundedRectangle(18.dp)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            // 单行/多行切换、说明行出现时高度平滑变化
            .kkAnimateContentSize()
            .graphicsLayer { alpha = if (enabled) 1f else MochiDefaults.DisabledAlpha },
    ) {
        CompositionLocalProvider(LocalKkContentSizeOwner provides true) {
            label?.let { slot ->
                CompositionLocalProvider(
                    androidx.compose.material3.LocalContentColor provides cs.onSurfaceVariant,
                ) {
                    ProvideTextStyle(MochiTheme.textStyles.footnote) {
                        Box(Modifier.padding(bottom = 6.dp)) { slot() }
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (isError) colors.errorContainer else colors.container, fieldShape)
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        top = if (singleLine) 0.dp else 12.dp,
                        bottom = if (singleLine) 0.dp else 12.dp,
                    )
                    .heightIn(min = if (singleLine) MochiTextFieldDefaults.Height else 0.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                leadingIcon?.invoke()
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier.weight(1f),
                    enabled = enabled,
                    readOnly = readOnly,
                    singleLine = singleLine,
                    minLines = minLines,
                    maxLines = maxLines,
                    cursorBrush = SolidColor(cs.primary),
                    textStyle = (textStyle ?: MochiTheme.textStyles.body).copy(color = cs.onSurface),
                    keyboardOptions = keyboardOptions,
                    keyboardActions = keyboardActions,
                    visualTransformation = visualTransformation,
                    decorationBox = { inner ->
                        Box {
                            if (value.isEmpty() && placeholder != null) {
                                CompositionLocalProvider(
                                    androidx.compose.material3.LocalContentColor provides colors.placeholder,
                                ) {
                                    ProvideTextStyle(MochiTheme.textStyles.body) { placeholder() }
                                }
                            }
                            inner()
                        }
                    },
                )
                trailingIcon?.invoke()
            }
            supportingText?.let { slot ->
                CompositionLocalProvider(
                    androidx.compose.material3.LocalContentColor provides
                        if (isError) cs.error else cs.onSurfaceVariant,
                ) {
                    ProvideTextStyle(MochiTheme.textStyles.footnote) {
                        Box(Modifier.padding(top = 6.dp, start = 4.dp)) { slot() }
                    }
                }
            }
        }
    }
}

@Composable
private fun MochiBasicField(
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    readOnly: Boolean,
    singleLine: Boolean,
    maxLines: Int,
    placeholder: String?,
    isError: Boolean,
    label: String?,
    supportingText: String?,
    leadingIcon: (@Composable () -> Unit)?,
    trailingIcon: (@Composable () -> Unit)?,
    textStyle: TextStyle?,
    shape: Shape,
) {
    val scheme = MochiTheme.colorScheme
    MochiFieldFrame(shape = shape, enabled = enabled, isError = isError, label = label, supportingText = supportingText) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            leadingIcon?.invoke()
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.weight(1f),
                enabled = enabled,
                readOnly = readOnly,
                singleLine = singleLine,
                maxLines = maxLines,
                cursorBrush = SolidColor(scheme.primary),
                textStyle = (textStyle ?: MochiTheme.textStyles.body).copy(color = scheme.onSurface),
                decorationBox = { inner ->
                    if (value.isEmpty() && placeholder != null) {
                        Text(text = placeholder, color = scheme.onSurfaceVariant, style = MochiTheme.textStyles.body)
                    }
                    inner()
                },
            )
            trailingIcon?.invoke()
        }
    }
}

@Composable
fun Md3TextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    isError: Boolean = false,
    supportingText: String? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    singleLine: Boolean = false,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    interactionSource: Any? = null,
    shape: Shape = MochiTheme.shapes.medium,
    textStyle: TextStyle? = null,
    colors: Any? = null,
) {
    MochiSlotField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        label = label?.let { { Text(it) } },
        placeholder = placeholder?.let { { Text(it) } },
        enabled = enabled,
        readOnly = readOnly,
        isError = isError,
        supportingText = supportingText?.let { { Text(it) } },
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
        shapeOverride = null,
        textStyle = textStyle,
    )
}

@Composable
fun Md3OutlinedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    isError: Boolean = false,
    supportingText: String? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    singleLine: Boolean = false,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    interactionSource: Any? = null,
    shape: Shape = MochiTheme.shapes.medium,
    textStyle: TextStyle? = null,
    colors: Any? = null,
) {
    MochiSlotField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        label = label?.let { { Text(it) } },
        placeholder = placeholder?.let { { Text(it) } },
        enabled = enabled,
        readOnly = readOnly,
        isError = isError,
        supportingText = supportingText?.let { { Text(it) } },
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
        shapeOverride = null,
        textStyle = textStyle,
    )
}

/** 开关（即时生效）。 */
@Composable
fun KkSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    // SW1：换成 Mochi 的开关 —— z 弹性、gel 形变、glow 与触觉都是组件自带的，
    // 这里不再自己震（否则会和 Mochi 内部触觉双发）。
    val effects = LocalKkEffectsEnabled.current
    MochiSwitch(
        checked = checked,
        onCheckedChange = { newValue -> onCheckedChange?.invoke(newValue) },
        modifier = modifier,
        enabled = enabled,
        gel = if (effects) 0.6f else 0f,
        hapticProfile = if (effects) MochiHapticProfile.IosLike else MochiHapticProfile.Off,
    )
}

/** 旧复选 API，外观与勾选动画由 Mochi 提供。 */
@Composable
fun Md3Checkbox(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val haptics = rememberMochiHaptics()
    Box(
        modifier
            .then(
                if (onCheckedChange == null) Modifier else Modifier
                    .sizeIn(minWidth = 44.dp, minHeight = 44.dp)
                    .toggleable(
                        value = checked,
                        enabled = enabled,
                        role = Role.Checkbox,
                        interactionSource = null,
                        indication = null,
                    ) {
                        haptics.confirm()
                        onCheckedChange(it)
                    },
            ),
        contentAlignment = Alignment.Center,
    ) {
        MochiCheckbox(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** 旧单选 API，保留 RadioButton 语义，使用 Mochi 勾选标记。 */
@Composable
fun Md3RadioButton(
    selected: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val haptics = rememberMochiHaptics()
    Box(
        modifier.then(
            if (onClick == null) Modifier else Modifier
                .sizeIn(minWidth = 44.dp, minHeight = 44.dp)
                .selectable(
                    selected = selected,
                    enabled = enabled,
                    role = Role.RadioButton,
                    interactionSource = null,
                    indication = null,
                ) {
                    if (!selected) haptics.confirm()
                    onClick()
                },
        ),
        contentAlignment = Alignment.Center,
    ) {
        MochiCheckbox(checked = selected, onCheckedChange = null, enabled = enabled)
    }
}

/** 滑杆：Mochi 圆角轨道 + 拖动/点击改值（不引 material3 Slider）。 */
@Composable
fun KkSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    // SW1：换成 Mochi 滑杆 —— 跟手、每档 tick 与松手 confirm、两端光效都由组件自带，
    // 这里不再手写 tick/confirm（会双发触觉）。
    val effects = LocalKkEffectsEnabled.current
    val sliderDescription = stringResource(R.string.khatkit_a11y_slider)
    MochiSlider(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.semantics { contentDescription = sliderDescription },
        enabled = enabled,
        valueRange = valueRange,
        steps = steps,
        onValueChangeFinished = onValueChangeFinished,
        gel = if (effects) 0.6f else 0f,
        hapticProfile = if (effects) MochiHapticProfile.IosLike else MochiHapticProfile.Off,
    )
}

/** 选项行（列表里的可点行 + 前导/标题/支持文本/尾随槽）。 */
@Composable
fun MochiOptionItem(
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    shape: Shape = MochiTheme.shapes.extraLarge,
    backgroundColor: Color = Color.Unspecified,
    leadingContent: (@Composable () -> Unit)? = null,
    overlineContent: (@Composable () -> Unit)? = null,
    titleContent: @Composable () -> Unit,
    supportingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    // UI-2：Mochi 行件的选中态（行尾对勾），默认关闭；调用点零改。
    selected: Boolean = false,
    // UI-2：行最小高，默认取 Mochi 真行件度量（MochiListDefaults.RowMinHeight = 52dp），需要更高时按页覆盖。
    minHeight: Dp = MochiListDefaults.RowMinHeight,
    // 行尾「›」：点进去是下一级页面的行才开（同 MochiListRow 的 chevron）。
    // 弹窗/选择器/开关/外链行不开。画在 trailingContent 之后，见 [KkChevron]。
    chevron: Boolean = false,
    // 行内边距：默认 Mochi 列表行度量（左右 16 / 上下 8）；嵌在别人的卡片里时可收小。
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
) {
    // 交互照 Mochi 列表行（MochiListRow）：不形变、没有水波纹和触觉，按下整行灰底高亮、松手淡出。
    // 分组卡片（KkGroupedColumn）里的行把按下强度交给组，分隔线跟着淡出；底色默认透明，透出组的底色。
    // 独立一行就是一张单行卡片，高亮裁在它自己的外形里。
    val grouped = rememberKkGroupedRow()
    val ownPress = remember { Animatable(0f) }
    val container = when {
        backgroundColor != Color.Unspecified -> backgroundColor
        grouped != null -> Color.Transparent
        else -> MochiListDefaults.colors().container
    }
    // 组内的行不自带圆角：高亮铺满整行，首尾两行的大圆角由组的外形裁出来（同 MochiListCard）
    val rowShape = if (grouped != null) RectangleShape else shape
    Row(
        modifier = modifier
            .fillMaxWidth()
            // 行内容增减（副标题出现 / 消失、行内展开说明）走 Mochi 的尺寸弹簧
            .kkAnimateContentSize()
            .kkGroupedRowPosition(grouped)
            .background(container, rowShape)
            .clip(rowShape)
            .kkRowTap(onClick, enabled = true, press = grouped?.press ?: ownPress, selected = selected)
            // UI-1：行高对齐 Mochi 列表行 56dp。40dp 头像/图标 + 上下各 8dp = 56dp；
            // 纯文字行靠 heightIn 托到 56dp（原来上下各 12dp，带 40dp 头像时是 64dp）。
            .heightIn(min = minHeight)
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CompositionLocalProvider(LocalKkContentSizeOwner provides true) {
            leadingContent?.invoke()
            Column(
                modifier = Modifier.weight(1f).kkGroupedTextStart(grouped),
                // 标题与 supporting（「记忆: 0」chip / 标签）之间给 2dp：原来是 0，chip 直接贴字基线
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                overlineContent?.invoke()
                titleContent()
                supportingContent?.invoke()
            }
            if (chevron && trailingContent != null) {
                // 行尾值/按钮与 › 之间照 Mochi 行尾的 8dp（行内其余间隔是 12dp）
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    trailingContent()
                    KkChevron()
                }
            } else {
                trailingContent?.invoke()
                if (chevron) KkChevron()
            }
            // UI-2：选中态用 Mochi 行件同款对勾（行尾、12dp 间隔、主色），不额外加底色。
            if (selected) {
                Spacer(Modifier.width(12.dp))
                Icon(
                    imageVector = rememberKkIcon("check"),
                    contentDescription = null,
                    tint = MochiTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/** 与 MochiListRow 共用行尾箭头，点击仍归整行。 */
@Composable
fun KkChevron(modifier: Modifier = Modifier) {
    MochiListChevron(modifier)
}

/** 原生列表箭头会随布局方向镜像，展开时两种方向都转向下方。 */
@Composable
fun KkDisclosureChevron(expanded: Boolean) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val angle = androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (!expanded) 0f else if (rtl) -90f else 90f,
        animationSpec = if (rememberKkReduceMotion()) snap() else MochiTransition.current.spatial,
        label = "expand_chevron",
    )
    KkChevron(Modifier.graphicsLayer { rotationZ = angle.value })
}

/** 可展开选项行：标题行 + 展开内容。 */
@Composable
fun MochiExpandableOptionItem(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = MochiTheme.shapes.extraLarge,
    backgroundColor: Color = Color.Unspecified,
    onClick: (() -> Unit)? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    overlineContent: (@Composable () -> Unit)? = null,
    titleContent: @Composable () -> Unit,
    supportingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    showChevron: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(start = 16.dp, end = 16.dp, bottom = 12.dp),
    contentBackgroundColor: Color = Color.Unspecified,
    /** 旧 Kedge 参数：展开内容是否与标题行同卡（Mochi 侧内容总在同一列内，语义保留）。 */
    wrapContent: Boolean = false,
    /** 标题行内边距，见 [MochiOptionItem.contentPadding]。 */
    rowContentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    /** 展开内容（旧 Kedge 用 expandedContent 命名）。 */
    expandedContent: (@Composable () -> Unit)? = null,
    content: (@Composable () -> Unit)? = null,
) {
    // 展开/收起照 MochiListDisclosure / MochiListCard 的做法：容器高度走 mochiAnimateHeight，
    // 不是「高度+淡入」两段式；连续点击会在过渡途中改目标高度。
    // 整块（标题行 + 展开内容）裁成同一个圆角：展开后内容的角与行按下的涟漪完全对齐；
    // 高度动画只管高度，不改变外形。
    val reduceMotion = rememberKkReduceMotion()
    val ownsHeight = !LocalKkContentSizeOwner.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .mochiAnimateHeight(shape = shape, enabled = ownsHeight && !reduceMotion),
    ) {
        CompositionLocalProvider(LocalKkContentSizeOwner provides true) {
            MochiOptionItem(
                onClick = {
                    onClick?.invoke()
                    onExpandedChange(!expanded)
                },
                shape = shape,
                backgroundColor = backgroundColor,
                leadingContent = leadingContent,
                overlineContent = overlineContent,
                titleContent = titleContent,
                supportingContent = supportingContent,
                trailingContent = if (showChevron || trailingContent != null) {
                    {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            trailingContent?.invoke()
                            if (showChevron) KkDisclosureChevron(expanded)
                        }
                    }
                } else {
                    null
                },
                contentPadding = rowContentPadding,
            )
            if (expanded) {
                Box(modifier = Modifier.padding(contentPadding)) {
                    expandedContent?.invoke()
                    content?.invoke()
                }
            }
        }
    }
}

/** 普通属性和状态共用列表标签的尺寸与字阶。 */
@Composable
fun MochiStatusTag(
    label: String,
    modifier: Modifier = Modifier,
    level: MochiStatusLevel = MochiStatusLevel.Info,
) {
    val scheme = MochiTheme.colorScheme
    val (bg, fg) = when (level) {
        MochiStatusLevel.Neutral -> scheme.surfaceContainerHighest to scheme.onSurfaceVariant
        MochiStatusLevel.Info -> scheme.secondaryContainer to scheme.onSecondaryContainer
        MochiStatusLevel.Success -> scheme.primaryContainer to scheme.onPrimaryContainer
        MochiStatusLevel.Warning -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        MochiStatusLevel.Error -> scheme.errorContainer to scheme.onErrorContainer
    }
    ui.feice.mochi.list.MochiListStatusChip(label, modifier, containerColor = bg, contentColor = fg)
}

/** 徽标底（角标/计数的容器）。 */
@Composable
fun MochiBadge(
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    contentColor: Color? = null,
    content: (@Composable RowScope.() -> Unit)? = null,
) {
    val scheme = MochiTheme.colorScheme
    Row(
        modifier = modifier
            .background(containerColor ?: scheme.error, MochiTheme.shapes.full)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides (contentColor ?: scheme.onError),
            ui.feice.mochi.theme.LocalContentColor provides (contentColor ?: scheme.onError),
            androidx.compose.material3.LocalTextStyle provides MochiTheme.textStyles.footnote,
            ui.feice.mochi.theme.LocalTextStyle provides MochiTheme.textStyles.footnote,
        ) { content?.invoke(this) }
    }
}

/** 带角标的内容（右上角叠一个 badge）。 */
@Composable
fun MochiBadgedBox(
    badge: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier) {
        content()
        Box(modifier = Modifier.align(Alignment.TopEnd)) { badge() }
    }
}
/** 带 composable 槽位的文本框（label/placeholder/supportingText 都是槽）。 */
@Composable
fun Md3OutlinedTextFieldWithSlots(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: (@Composable () -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    isError: Boolean = false,
    supportingText: (@Composable () -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    singleLine: Boolean = false,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    interactionSource: Any? = null,
    shape: Shape = MochiTheme.shapes.medium,
    textStyle: TextStyle? = null,
    colors: Any? = null,
) {
    // INT：输入框统一走 Mochi 外观（填充胶囊），槽位原样透传、调用点零改。
    MochiSlotField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        label = label,
        placeholder = placeholder,
        enabled = enabled,
        readOnly = readOnly,
        isError = isError,
        supportingText = supportingText,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
        shapeOverride = null,
        textStyle = textStyle,
    )
}

/** 由 TextFieldState 驱动的文本框（新的 foundation state API）。 */
@Composable
fun Md3TextFieldWithState(
    state: androidx.compose.foundation.text.input.TextFieldState,
    modifier: Modifier = Modifier,
    readOnly: Boolean = false,
    enabled: Boolean = true,
    lineLimits: androidx.compose.foundation.text.input.TextFieldLineLimits? = null,
    placeholder: String? = null,
    textStyle: TextStyle? = null,
    shape: Shape? = null,
    colors: Any? = null,
) {
    // state 版输入框同样走 Mochi 外观：把 state 当成受控值（text 是 snapshot state，
    // 外部 setText 后这里会跟着重组），避免再维护一条 BasicTextField(state) 的渲染分支。
    val limits = lineLimits ?: androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine
    val singleLine = limits is androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine
    // 多行时把调用方的行数上限接过来：输入框长到上限就在框内滚动，不会把对话框越撑越高
    val multiline = limits as? androidx.compose.foundation.text.input.TextFieldLineLimits.MultiLine
    MochiSlotField(
        value = state.text.toString(),
        onValueChange = { state.setTextAndPlaceCursorAtEnd(it) },
        modifier = modifier,
        label = null,
        placeholder = placeholder?.let { { Text(it) } },
        enabled = enabled,
        readOnly = readOnly,
        isError = false,
        supportingText = null,
        leadingIcon = null,
        trailingIcon = null,
        singleLine = singleLine,
        minLines = multiline?.minHeightInLines ?: 1,
        maxLines = if (singleLine) 1 else (multiline?.maxHeightInLines ?: Int.MAX_VALUE),
        keyboardOptions = KeyboardOptions.Default,
        keyboardActions = KeyboardActions.Default,
        visualTransformation = VisualTransformation.None,
        shapeOverride = shape,
        textStyle = textStyle,
    )
}

/** 带 composable 槽位的填充式文本框（旧 Kedge 的 TextFieldWithSlots）。 */
@Composable
fun Md3TextFieldWithSlots(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: (@Composable () -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    isError: Boolean = false,
    supportingText: (@Composable () -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    singleLine: Boolean = false,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    interactionSource: Any? = null,
    shape: Shape? = null,
    textStyle: TextStyle? = null,
    colors: Any? = null,
) {
    MochiSlotField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        label = label,
        placeholder = placeholder,
        enabled = enabled,
        readOnly = readOnly,
        isError = isError,
        supportingText = supportingText,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
        shapeOverride = shape,
        textStyle = textStyle,
    )
}
