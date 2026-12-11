package heizige.kk.khatkit.app.feature.explore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.annotation.StringRes
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.ai.tools.local.LocalToolOption
import heizige.kk.khatkit.app.core.ui.icons.automation.bolt
import heizige.kk.khatkit.app.core.ui.icons.utility.calendarMonth
import heizige.kk.khatkit.app.core.ui.icons.utility.code
import heizige.kk.khatkit.app.core.ui.icons.utility.contentPaste
import heizige.kk.khatkit.app.core.ui.icons.utility.dashboard
import heizige.kk.khatkit.app.core.ui.icons.utility.dns
import heizige.kk.khatkit.app.core.ui.icons.files.downloadForOffline
import heizige.kk.khatkit.app.core.ui.icons.utility.extension
import heizige.kk.khatkit.app.core.ui.icons.settings.memory
import heizige.kk.khatkit.app.core.ui.icons.files.package2
import heizige.kk.khatkit.app.core.ui.icons.utility.payments
import heizige.kk.khatkit.app.core.ui.icons.chat.questionAnswer
import heizige.kk.khatkit.app.core.ui.icons.ai.rocketLaunch
import heizige.kk.khatkit.app.core.ui.icons.automation.schedule
import heizige.kk.khatkit.app.core.ui.icons.utility.school
import heizige.kk.khatkit.app.core.ui.icons.automation.timer
import heizige.kk.khatkit.app.core.ui.icons.media.volumeUp
import heizige.kk.khatkit.app.core.util.plus
import heizige.kk.khatkit.hub.CardIndexEntry

internal enum class ExploreFilter {
    ALL,
    CARDS,
    SKILLS,
    MCP,
    BUNDLES,
    MODELS,
}

internal enum class CardFilter(
    @StringRes val labelRes: Int,
    val icon: @Composable () -> ImageVector,
) {
    ALL(R.string.explore_market_card_filter_all, { dashboard }),
    INSTALLED(R.string.explore_market_card_filter_installed, { downloadForOffline }),
    FREE(R.string.explore_market_card_filter_free, { payments }),
    PREFERRED(R.string.explore_market_card_filter_preferred, { rocketLaunch }),
    AI(R.string.explore_market_card_filter_ai, { bolt }),
}

/**
 * 合并后的单行筛选轨道：内容类型 + 卡片筛选原本是上下两行 chip，现在合成一行。
 *
 * 每个 chip 自带它要同时写进的两个维度：「已安装 / 免费 / 推荐 / AI 触发」属于卡片筛选，
 * 选中时顺手把内容类型收到「卡片」—— 于是「筛了卡片却还铺着工具、技能、MCP」这种
 * 半生效状态不再存在，一行里任何时刻恰好一个 chip 是选中的。
 */
internal enum class MarketChip(
    @StringRes val labelRes: Int,
    val filter: ExploreFilter,
    val cardFilter: CardFilter,
    val icon: @Composable () -> ImageVector,
) {
    ALL(R.string.explore_market_chip_all, ExploreFilter.ALL, CardFilter.ALL, { dashboard }),
    CARDS(R.string.explore_market_chip_cards, ExploreFilter.CARDS, CardFilter.ALL, { extension }),
    SKILLS(R.string.explore_market_chip_skills, ExploreFilter.SKILLS, CardFilter.ALL, { school }),
    MCP(R.string.explore_market_chip_mcp, ExploreFilter.MCP, CardFilter.ALL, { dns }),
    BUNDLES(R.string.explore_market_chip_bundles, ExploreFilter.BUNDLES, CardFilter.ALL, { package2 }),
    MODELS(R.string.explore_market_chip_models, ExploreFilter.MODELS, CardFilter.ALL, { memory }),
    INSTALLED(R.string.explore_market_chip_installed, ExploreFilter.CARDS, CardFilter.INSTALLED, { downloadForOffline }),
    FREE(R.string.explore_market_chip_free, ExploreFilter.CARDS, CardFilter.FREE, { payments }),
    PREFERRED(R.string.explore_market_chip_preferred, ExploreFilter.CARDS, CardFilter.PREFERRED, { rocketLaunch }),
    AI(R.string.explore_market_chip_ai, ExploreFilter.CARDS, CardFilter.AI, { bolt }),
}

internal data class LocalToolInfo(
    val option: LocalToolOption,
    val seed: String,
    @StringRes val titleRes: Int,
    @StringRes val descRes: Int,
    val icon: @Composable () -> ImageVector,
)

internal val localToolCatalog = listOf(
    LocalToolInfo(LocalToolOption.JavascriptEngine, "javascript_engine", R.string.explore_market_tool_javascript_engine_title, R.string.explore_market_tool_javascript_engine_desc, { code }),
    LocalToolInfo(LocalToolOption.TimeInfo, "time_info", R.string.explore_market_tool_time_info_title, R.string.explore_market_tool_time_info_desc, { schedule }),
    LocalToolInfo(LocalToolOption.Clipboard, "clipboard", R.string.explore_market_tool_clipboard_title, R.string.explore_market_tool_clipboard_desc, { contentPaste }),
    LocalToolInfo(LocalToolOption.Tts, "tts", R.string.explore_market_tool_tts_title, R.string.explore_market_tool_tts_desc, { volumeUp }),
    LocalToolInfo(LocalToolOption.AskUser, "ask_user", R.string.explore_market_tool_ask_user_title, R.string.explore_market_tool_ask_user_desc, { questionAnswer }),
    LocalToolInfo(LocalToolOption.ScreenTime, "screen_time", R.string.explore_market_tool_screen_time_title, R.string.explore_market_tool_screen_time_desc, { timer }),
    LocalToolInfo(LocalToolOption.Calendar, "calendar", R.string.explore_market_tool_calendar_title, R.string.explore_market_tool_calendar_desc, { calendarMonth }),
)

/**
 * 卡片参与搜索的**全部**文本：名称 / 摘要 / 描述 / 桥接名 / 触发方式（含本地化文案）/ 服务端标签 / 授权。
 *
 * 为什么不再只是「名称 + 摘要 + 描述」：详情弹窗里的标签是可以点的（点了搜同类卡片），
 * 而 `tool`、`ui`、`imageToolbox`、`AI 触发`、`MIT` 这些属性本来就不写进简介 ——
 * 只搜老三样会出现「点了标签，结果 0 张」。一级页、卡片市场页共用这一份口径。
 *
 * @param triggerLabels 触发方式的本地化文案（`ai` → 「AI 触发」）。索引里存的是原始值，
 *   两边都要能命中：点胶囊传的是本地化文案，用户手打的可能是 `ai`。
 * @param license 授权标识（`MIT` 等）。它来自市场信息而不是索引条目，未发布到市场时为空。
 */
internal fun CardIndexEntry.searchText(triggerLabels: Map<String, String>, license: String?): String =
    buildList {
        add(name)
        add(summary)
        add(description)
        addAll(bridges)
        triggers.forEach { trigger ->
            add(trigger)
            triggerLabels[trigger]?.let(::add)
        }
        tags?.let { tag ->
            add(tag.domain)
            add(tag.action)
            tag.scene?.let(::add)
        }
        if (!license.isNullOrBlank()) add(license)
    }.joinToString(" ")

/** 卡片命中搜索词的口径（[searchText]），一级页与卡片市场共用一份。 */
internal fun CardIndexEntry.matchesQuery(
    query: String,
    triggerLabels: Map<String, String>,
    license: String?,
): Boolean = query.isBlank() || searchText(triggerLabels, license).contains(query, ignoreCase = true)
