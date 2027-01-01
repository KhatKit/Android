package heizige.kk.khatkit.app.feature.settings.data

import androidx.annotation.StringRes
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen

internal data class SettingDestination(
    val screen: Screen,
    @StringRes val title: Int,
    val icon: String,
    @StringRes val description: Int? = null,
    @StringRes val keywords: Int? = null,
)

internal data class SettingNavigationGroup(
    @StringRes val title: Int,
    val entries: List<SettingDestination>,
)

/** Shared by navigation and search, so a regrouping cannot leave search paths behind. */
internal val settingNavigationGroups = listOf(
    SettingNavigationGroup(R.string.setting_group_models, listOf(
        SettingDestination(Screen.SettingProvider, R.string.setting_page_providers, "server", keywords = R.string.setting_page_providers_keywords),
        SettingDestination(Screen.SettingModels, R.string.setting_page_default_model, "message-circle", keywords = R.string.setting_page_default_model_keywords),
        SettingDestination(Screen.SettingSearch, R.string.setting_page_search_service, "search", keywords = R.string.setting_page_search_service_keywords),
        SettingDestination(Screen.SettingSpeech(), R.string.setting_page_tts_service, "mic", keywords = R.string.setting_page_tts_service_keywords),
    )),
    SettingNavigationGroup(R.string.setting_group_assistants, listOf(
        SettingDestination(Screen.Assistant, R.string.setting_page_assistant, "users", keywords = R.string.setting_page_assistant_keywords),
        SettingDestination(Screen.Extensions, R.string.setting_page_extensions, "puzzle", keywords = R.string.ai_extensions_migration_keywords),
        SettingDestination(Screen.Skills, R.string.skills_page_title, "book-open"),
        SettingDestination(Screen.SettingMcp, R.string.setting_mcp_client_title, "plug", R.string.setting_mcp_client_description, R.string.setting_page_mcp_keywords),
        SettingDestination(Screen.SettingMemory, R.string.setting_page_memory, "brain", keywords = R.string.setting_page_memory_keywords),
    )),
    SettingNavigationGroup(R.string.setting_group_tasks, listOf(
        SettingDestination(Screen.CardRuns, R.string.card_runs_title, "list-checks"),
        SettingDestination(Screen.DownloadCenter, R.string.download_center_title, "download"),
        SettingDestination(Screen.SettingTriggers, R.string.setting_triggers_title, "workflow"),
        SettingDestination(Screen.Workspaces, R.string.workspace_page_title, "folder"),
    )),
    SettingNavigationGroup(R.string.setting_group_interface, listOf(
        SettingDestination(Screen.SettingPreferencesUI, R.string.setting_page_preferences_ui, "palette", keywords = R.string.setting_page_preferences_ui_keywords),
        SettingDestination(Screen.SettingPreferencesGeneral, R.string.setting_page_preferences_general, "keyboard", keywords = R.string.setting_page_preferences_general_keywords),
        SettingDestination(Screen.SettingPreferencesNotification, R.string.setting_page_preferences_notification, "bell", keywords = R.string.setting_page_preferences_notification_keywords),
    )),
    SettingNavigationGroup(R.string.setting_group_data, listOf(
        SettingDestination(Screen.Backup, R.string.setting_page_data_backup, "database", keywords = R.string.setting_page_data_backup_keywords),
        SettingDestination(Screen.SettingFiles, R.string.setting_page_chat_storage, "files", keywords = R.string.setting_page_chat_storage_keywords),
        SettingDestination(Screen.Stats, R.string.setting_page_stats, "chart-column", keywords = R.string.setting_page_stats_keywords),
        SettingDestination(Screen.SettingAbout, R.string.setting_page_about, "info", keywords = R.string.setting_page_about_keywords),
        SettingDestination(Screen.SettingDonate, R.string.setting_page_donate, "heart", keywords = R.string.setting_page_donate_keywords),
    )),
    SettingNavigationGroup(R.string.setting_group_advanced, listOf(
        SettingDestination(Screen.SettingPreferencesNetwork, R.string.setting_page_preferences_network, "network", keywords = R.string.setting_page_preferences_network_keywords),
        SettingDestination(Screen.SettingPermissions, R.string.setting_page_permissions, "shield", keywords = R.string.setting_page_permissions_keywords),
        SettingDestination(Screen.SettingWeb, R.string.setting_mcp_server_title, "radio", R.string.setting_mcp_server_description, R.string.setting_page_web_server_keywords),
        SettingDestination(Screen.TraceAudit, R.string.setting_page_trace_audit, "scan-eye", keywords = R.string.setting_page_trace_audit_keywords),
        SettingDestination(Screen.Log, R.string.setting_page_request_logs, "logs", keywords = R.string.setting_page_request_logs_keywords),
    )),
)

/** 搜索可以直达子页；父级用于生成和实际导航一致的路径，不改变设置首页的分组。 */
internal val settingSubpages = mapOf(
    Screen.SettingPreferencesUI to listOf(
        SettingDestination(Screen.SettingPreferencesTheme, R.string.setting_page_themes, "palette", R.string.setting_page_themes_desc),
        SettingDestination(Screen.SettingThemeNavBar, R.string.setting_preferences_navigation_title, "compass", R.string.setting_preferences_navigation_desc),
        SettingDestination(Screen.SettingPreferencesUIMessage, R.string.setting_page_preferences_ui_message, "message-circle", R.string.setting_page_preferences_ui_message_desc),
        SettingDestination(Screen.SettingPreferencesUIFont, R.string.setting_page_preferences_ui_font, "type", R.string.setting_page_preferences_ui_font_desc),
        SettingDestination(Screen.SettingPreferencesUICode, R.string.setting_page_preferences_ui_code, "code", R.string.setting_page_preferences_ui_code_desc),
    ),
    Screen.SettingPreferencesTheme to listOf(
        SettingDestination(Screen.SettingThemeColors, R.string.setting_theme_colors, "swatch-book", R.string.setting_theme_colors_desc),
        SettingDestination(Screen.SettingThemeMaterials, R.string.setting_theme_materials, "layers", R.string.setting_theme_materials_desc),
        SettingDestination(Screen.SettingThemeListCards, R.string.setting_theme_list_cards, "list", R.string.setting_theme_list_cards_desc),
    ),
)
