package heizige.kk.khatkit.app.core.data.datastore

import kotlinx.serialization.Serializable
import ui.feice.mochi.theme.MochiGlassStyle
import ui.feice.mochi.theme.MochiTopBarStyle

// MochiAppearance 保留原来的序列化名称，表示配色来源。Material 和 Mochi 共用主题色。
@Serializable
enum class MochiPreset(val palette: MochiAppearance) {
    MOCHI(MochiAppearance.MOCHI), MATERIAL(MochiAppearance.MOCHI),
    IOS(MochiAppearance.IOS), NOTHING(MochiAppearance.NOTHING)
}

@Serializable
enum class MochiLayout { AUTO, PHONE, TABLET }

@Serializable
enum class MochiNavigation { AUTO, RAIL, SIDEBAR }

val MochiWidthRange = 320..1920

@Serializable
data class MochiOverrides(
    val palette: MochiAppearance? = null,
    val separate: Boolean? = null,
    val materialControls: Boolean? = null,
    val tonal: Boolean? = null,
    val pureBlack: Boolean? = null,
    val glass: Boolean? = null,
    val glassStyle: MochiGlassStyle? = null,
    val glassButtons: Boolean? = null,
    val topBar: MochiTopBarStyle? = null,
    val blur: Boolean? = null,
)
