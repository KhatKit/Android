package heizige.kk.khatkit.uikit

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import heizige.kk.khatkit.uikit.mochi.rememberKkIcon
import ui.feice.mochi.icons.LocalMochiIconStyle
import ui.feice.mochi.icons.MochiIconStyle

/** 保留卡片 DSL 的图标名称协议；所有图形统一由 Mochi 提供。 */
@Composable
fun rememberCardIconVector(name: String): ImageVector? = UiIconVectors.vector(name)

object UiIconVectors {
    internal val mochiNames: Map<String, String> = mapOf(
        "account_circle" to "circle-user-round",
        "add" to "plus",
        "analytics" to "chart-no-axes-combined",
        "arrow_back" to "arrow-left",
        "arrow_downward" to "arrow-down",
        "arrow_forward" to "arrow-right",
        "arrow_upward" to "arrow-up",
        "block" to "ban",
        "bolt" to "zap",
        "calendar_month" to "calendar-days",
        "cancel" to "circle-x",
        "celebration" to "party-popper",
        "check" to "check",
        "check_circle" to "circle-check",
        "close" to "x",
        "delete" to "trash",
        "edit" to "pencil",
        "email" to "mail",
        "error" to "circle-exclamation-point",
        "event" to "calendar-check",
        "expand_more" to "chevron-down",
        "favorite" to "heart",
        "favorite_border" to "heart",
        "folded_hands" to "hand-heart",
        "history" to "rotate-ccw-clock",
        "hourglass_top" to "hourglass",
        "info" to "info",
        "insights" to "chart-line",
        "link" to "link",
        "lock" to "lock-keyhole",
        "more_vert" to "ellipsis-vertical",
        "notifications" to "bell",
        "open_in_new" to "external-link",
        "paid" to "circle-dollar-sign",
        "people" to "users",
        "person" to "user-round",
        "psychology" to "brain",
        "public" to "globe",
        "refresh" to "refresh-cw",
        "remove" to "minus",
        "rocket_launch" to "rocket",
        "schedule" to "clock",
        "search" to "search",
        "settings" to "settings",
        "share" to "share-2",
        "star" to "star",
        "star_border" to "star",
        "sync" to "refresh-cw",
        "thumb_down" to "thumbs-down",
        "thumb_up" to "thumbs-up",
        "timer" to "timer",
        "trending_down" to "trending-down",
        "trending_up" to "trending-up",
        "verified" to "badge-check",
        "visibility" to "eye",
        "warning" to "triangle-exclamation-point",
        "casino" to "dice-5",
        "emoji_events" to "trophy",
        "text_fields" to "case-sensitive",
        "subject" to "text-align-start",
        "notes" to "notebook-text",
        "translate" to "languages",
        "format_list_numbered" to "list-ordered",
        "data_object" to "braces",
        "add_circle" to "circle-plus",
        "chevron_left" to "chevron-left",
        "chevron_right" to "chevron-right",
        "content_paste" to "clipboard-paste",
        "clear_history" to "list-x",
        "folder" to "folder",
        "folder_open" to "folder-open",
        "insert_drive_file" to "file",
        "key" to "key-round",
        "verified_user" to "shield-check",
        // 历史品牌名保留为协议别名，按其功能选择 Mochi 图标。
        "brand_baidu" to "search",
        "brand_xhs" to "notebook",
        "brand_kuaishou" to "video",
        "brand_weibo" to "messages-square",
        "brand_douyin" to "eighth-notes",
        "brand_bilibili" to "tv",
        "brand_pixiv" to "palette",
        "brand_github" to "git-branch",
        "brand_quark" to "cloud",
        "brand_uc" to "globe",
        "brand_xunlei" to "download",
        "brand_c139" to "cloud",
    )

    /** 仅用于宿主控件的缺省图标，不扩展卡片的协议白名单。 */
    internal val hostNames = mapOf("more" to "ellipsis", "apps" to "layout-grid", "home" to "house")

    @Composable
    fun vector(name: String): ImageVector? {
        val style = when (name) {
            "favorite", "star" -> MochiIconStyle.Filled
            "favorite_border", "star_border" -> MochiIconStyle.Outline
            else -> LocalMochiIconStyle.current
        }
        return (mochiNames[name] ?: hostNames[name])?.let { rememberKkIcon(it, style) }
    }

    val names: Set<String> get() = mochiNames.keys
}
