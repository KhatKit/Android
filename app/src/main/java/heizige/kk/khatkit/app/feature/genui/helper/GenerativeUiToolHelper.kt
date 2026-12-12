package heizige.kk.khatkit.app.feature.genui.helper

import android.content.Context
import androidx.annotation.Keep
import heizige.kk.khatkit.ai.core.InputSchema
import heizige.kk.khatkit.ai.core.Tool
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.feature.genui.data.*
import heizige.kk.khatkit.bridge.UiBridge
import heizige.kk.khatkit.engine.EngineResult
import heizige.kk.khatkit.engine.WasmScriptEngine
import heizige.kk.khatkit.ui.HeadlessUiBridge
import heizige.kk.khatkit.ui.UiColors
import heizige.kk.khatkit.ui.UiIcons
import heizige.kk.khatkit.ui.UiNode
import heizige.kk.khatkit.ui.UiNodeParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*

fun buildGenerativeUiTool(context: Context): Tool = Tool(
    name = GENERATIVE_UI_TOOL_NAME,
    description = """
        Render an interactive Mochi UI inline in this chat. Use the existing flat node DSL.
        Example: {"title":"Choose","tree":{"kind":"Column","spacing":8,"children":[
        {"kind":"Text","text":"Pick a plan","style":"body"},
        {"kind":"Button","label":"Plan A","action":"a"}]},"actions":{"a":{"message":"I choose plan A"}}}.
        Optional top-level backgroundColor sets the rounded UI surface: ${UiColors.roles}, #RRGGBB or #AARRGGBB.
        Omit it for the theme background. Prefer theme roles for light/dark adaptation.
        A click sends a user message with the action id and all current field values, and continues the conversation.
        Editing fields only changes their values. There are no local expressions, computed fields, event handlers or scripts.
        For calculators, collect inputs with fields and a Button; calculate from the returned values after the user clicks.
        Never promise instant recalculation on typing or dragging. Only claim the UI was created after success=true.
        On success=false, read diagnostic, fix the arguments and call this tool again.
        actions is optional; each entry only supports {"message":"user message"}. Omitted entries send the action id.
        Supported kinds: ${UiNodeParser.components - setOf("FilePicker", "DirPicker")}.
        Containers: Column/Row(spacing), Box, Card(title), Section(required title), Group; use children arrays.
        Text(text,style=title|subtitle|body|label|code,tone=default|muted|primary|error,bold,weight,counter);
        Markdown(text); Button(label,action,tone=primary|default|danger,disabled,icon);
        ListRow(label,value,caption,icon,action,chevron,selected,disabled,tone=primary|warning|danger).
        Fields require a unique id and accept label,hint,required,value:
        TextField(placeholder,multiline,lines<=12), NumberField/Slider(min,max,step),
        Switch/Checkbox(boolean value), Select/RadioGroup(options:string[]),
        Selector/ChipRow/Dropdown(options:string[],action); ChipRow supports multiple=true with value:string[].
        Stepper(id,value,min,max,step,action);
        CounterButton(id,action,count). Image requires an https src; Badge(text,tone=default|primary|success|warning|error);
        ProgressBar(ratio 0..1,label); Spacer(height,width); Divider; Icon(name);
        IconButton(icon,action,contentDescription). Optional icons must use exactly one of: ${UiIcons.names.joinToString(", ")}.
        Do not use Lucide/Ionicons names or invent icons such as calculator, receipt, users or dollar-sign. Omit icons if unsure.
        Example tip form: {"title":"Split a bill","tree":{"kind":"Column","spacing":8,"children":[
        {"kind":"NumberField","id":"bill","label":"Bill","value":268,"min":0,"step":0.01},
        {"kind":"Slider","id":"tip","label":"Tip (%)","value":18,"min":0,"max":30,"step":1},
        {"kind":"Select","id":"people","label":"People","options":["1","2","3","4"],"value":"3"},
        {"kind":"Button","label":"Calculate","action":"calculate"}]},
        "actions":{"calculate":{"message":"Calculate the tip, total and amount per person from these values"}}}.
        Canvas(commands,viewBoxWidth=100,viewBoxHeight=100,height=200,backgroundColor,contentDescription) draws data only.
        It uniformly fits and centers the logical viewBox; height is 1..420dp, each viewBox dimension is 1..10000.
        commands: at most 256 objects with op and these operands:
        line(x1,y1,x2,y2); rect(x,y,width,height); circle(cx,cy,radius);
        path(segments); text(x,y,text,fontSize=12). Each accepts color (theme role/#RRGGBB/#AARRGGBB).
        Shapes accept style=fill|stroke (default fill); line/shapes accept strokeWidth=1 (.1..100 logical units).
        Path segments use op: moveTo/lineTo(x,y), quadraticTo(x1,y1,x,y), cubicTo(x1,y1,x2,y2,x,y), close.
        Start with moveTo; 1..256 segments/path, <=2048 total/Canvas. Coordinates -10000..10000,
        dimensions/radius 0..10000, fontSize 1..100 logical units, text <=512 chars. No children on Canvas.
        Example drawing: {"kind":"Canvas","height":200,"contentDescription":"Blue circle",
        "commands":[{"op":"circle","cx":50,"cy":50,"radius":30,"color":"#3366FF"}]}.
        Maximum depth 32, nodes 512, spec 128 KiB, title 200 characters, spacing/width/height 0..64 except Canvas.height.
        Unknown kinds and properties are forbidden. No modifier, local file access, HTML, scripts, custom control colors,
        Text/Icon.size, or scrollable Column. Use theme styles and tones. Non-container nodes cannot have children.
        The normalized result is persisted; do not repeat its raw JSON in your reply.
    """.trimIndent(),
    systemPrompt = { _, _ ->
        "Use render_generative_ui when the user needs an interactive form, selection, checklist, structured result, diagram or drawing in chat."
    },
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("title", buildJsonObject { put("type", "string"); put("maxLength", 200) })
                put("backgroundColor", buildJsonObject {
                    put("type", "string")
                    put("description", "Optional rounded surface color: a theme role, #RRGGBB or #AARRGGBB; omitted follows the theme.")
                    put("maxLength", 32)
                })
                put("tree", buildJsonObject {
                    put("type", "object")
                    put("description", "Flat node DSL, e.g. {kind:Column,children:[{kind:Button,label:Choose,action:choose}]}.")
                })
                put("actions", buildJsonObject {
                    put("type", "object")
                    put("description", "Action id -> {message:string}. Optional; otherwise the action id is sent.")
                })
            },
            required = listOf("tree"),
        )
    },
    execute = { args ->
        val result = withContext(Dispatchers.IO) {
            try {
                executeGenerativeUi(context, parseGenerativeUiSpec(args))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                buildJsonObject {
                    put("success", false)
                    put("error", if (e is GenerativeUiRuntimeException) "WASM_UNAVAILABLE" else "INVALID_GENERATIVE_UI")
                    put("message", context.getString(R.string.genui_error))
                    // Protocol diagnostics let the model repair the spec; UI shows the localized message.
                    put("diagnostic", e.message.orEmpty().take(500))
                }
            } catch (e: LinkageError) {
                buildJsonObject {
                    put("success", false)
                    put("error", "WASM_UNAVAILABLE")
                    put("message", context.getString(R.string.genui_error))
                }
            }
        }
        listOf(UIMessagePart.Text(result.toString()))
    },
)

private fun executeGenerativeUi(context: Context, spec: GenerativeUiSpec): JsonObject {
    val wasm = context.assets.open("genui/card.wasm").use { it.readBytes() }
    val manifest = context.assets.open("genui/manifest.json").bufferedReader().use { it.readText() }
    return executeGenerativeUi(wasm, manifest, spec)
}

/** Shared with the JVM integration test so it exercises the same JNI/bridge/persistence path. */
internal fun executeGenerativeUi(wasm: ByteArray, manifest: String, spec: GenerativeUiSpec): JsonObject {
    if (!WasmScriptEngine.isAvailable) throw GenerativeUiRuntimeException()
    val sink = GenerativeUiBridge()
    val engine = WasmScriptEngine.create(wasm, manifest)
    try {
        engine.define("ui", sink)
        val result = engine.eval("", mapOf("spec" to mapOf("tree" to spec.root.toGenerativeFlatJson().toGenerativeValue())))
        check(result is EngineResult.Ok && result.value["ok"] == true) { "MoonBit validation failed: $result" }
        val root = checkNotNull(sink.root) { "MoonBit did not call ui.show" }
        // Persist the bridge output, not the original input. Replay never needs a live WASM instance.
        return parseGenerativeUiSpec(spec.output().let { JsonObject(it + ("tree" to root.toGenerativeJson())) }).output()
    } finally {
        engine.close()
    }
}

private class GenerativeUiRuntimeException : IllegalStateException("WASM runtime unavailable")

/** A run-local sink: generated UI cannot open sheets or acquire another bridge. */
@Keep
internal class GenerativeUiBridge : UiBridge by HeadlessUiBridge {
    var root: UiNode? = null
        private set

    override fun show(card: Map<String, Any?>, options: Map<String, Any?>?) {
        check(root == null) { "only one tree per run" }
        root = UiNodeParser.parse(card)
    }
}
