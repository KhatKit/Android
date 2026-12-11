package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.card.CardManifest
import heizige.kk.khatkit.card.CardStrings
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import heizige.kk.khatkit.ai.core.InputSchema

/**
 * 卡片工具描述：可能来自本地已安装（[card]），也可能只在 Hub 索引里（[entry]）。
 * 云端卡片在真正被调用时才下载/更新，之后命中本地缓存不再重复下载。
 */
internal typealias CardToolSpec = AiCardSpec

internal fun CardToolSpec.descriptionText(): String {
    val base = entry?.summary?.takeIf { it.isNotBlank() }
        ?: entry?.description?.takeIf { it.isNotBlank() }
        ?: card?.manifest?.let { CardStrings(it).description }?.takeIf { it.isNotBlank() }
        ?: name
    // 明确标注来源与安装状态：云端卡片脚本可按需下载运行，vFlow 是另一个 App 的联动卡片
    val status = when {
        card == null -> "【云端卡片·未安装，调用时自动从 Hub 下载并运行】"
        entry != null -> "【云端卡片·已安装】"
        else -> "【本地内置卡片】"
    }
    // 运行期 UI 开关也让模型知道：需要静默执行时它自己传 __khatkit_ui=headless，
    // 不用把「要不要弹层」写死进脚本。
    return "$status $base｜可选参数 __khatkit_ui：传 headless 表示本次只要结果、不要任何弹层；" +
        "interactive 或不传则按触发来源默认（AI 调用默认允许弹层补参）。"
}

internal fun CardToolSpec.supportsAi(): Boolean =
    card?.manifest?.supportsAi()
        ?: entry?.triggers?.contains(CardManifest.TRIGGER_AI)
        ?: false

internal fun CardToolSpec.inputSchema(): InputSchema? {
    // 未下载时用索引里的 schema，保证 AI 仍能正确填参
    val raw = entry?.parameters?.takeIf { it.isNotEmpty() }
        ?: card?.manifest?.parameters
        ?: return null
    val parameters = card?.manifest?.let { CardStrings(it).resolveJson(raw) as JsonObject } ?: raw
    val properties = parameters["properties"] as? JsonObject ?: return null
    val required = (parameters["required"] as? JsonArray)
        ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
    // 宿主注入的按次 UI 开关（不在 manifest 里，脚本也看不到）：见 docs/lua-card-development.md §3.5
    val merged = JsonObject(
        properties.toMutableMap().apply {
            put(
                "__khatkit_ui",
                buildJsonObject {
                    put("type", "string")
                    put(
                        "description",
                        "可选：headless = 本次只取结果、不要任何弹层；interactive 或不传按触发来源默认。",
                    )
                },
            )
        },
    )
    return InputSchema.Obj(merged, required)
}

/** 卡片 manifest 的 parameters 已是标准 JSON Schema，直接转成宿主 InputSchema。 */
fun manifestInputSchema(manifest: CardManifest): InputSchema? {
    val properties = manifest.parameters["properties"] as? JsonObject ?: return null
    val required = (manifest.parameters["required"] as? JsonArray)
        ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
    return InputSchema.Obj(properties, required)
}
