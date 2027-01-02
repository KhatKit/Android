package heizige.kk.khatkit.app.core.data.ai.tools

/** Self-contained wasm1 project: no registry dependencies, system access or host imports. */
internal object MoonBitTemplate {
    const val manifest = """{"runtime":"wasm","abi_version":1,"capabilities":[],"limits":{"memory_mb":32,"timeout_ms":1000,"output_bytes":262144}}"""
    val files = mapOf(
        "manifest.json" to manifest,
        "moon.mod" to """
            name = "local/text_stats"
            version = "0.1.0"
            preferred_target = "wasm"
        """.trimIndent(),
        "card/moon.pkg" to """
            import {
              "moonbitlang/core/json" @json,
              "moonbitlang/core/encoding/utf8" @utf8,
            }
            options(
              link: {
                "wasm": {
                  "exports": ["kk_alloc", "kk_free", "kk_init", "kk_handle", "kk_shutdown", "kk_last_error"],
                  "export-memory-name": "memory",
                  "heap-start-address": 65536,
                },
              },
            )
        """.trimIndent(),
        "card/stats.mbt" to """
            pub fn count(text : String) -> Int {
              text.iter().count()
            }

            fn run(event : Json) -> Json {
              match event {
                { "payload": { "text": String(text), .. }, .. } =>
                  Json::object({ "count": Json(count(text)) })
                _ => Json::object({ "__error": Json::string("Expected input.text") })
              }
            }
        """.trimIndent(),
        "card/stats_wbtest.mbt" to """
            test "unicode scalar values" {
              assert_eq(count("中文🌱"), 3)
            }
            test "empty" {
              assert_eq(count(""), 0)
            }
        """.trimIndent(),
        "card/abi.mbt" to """
            // ABI v1: keep each Bytes alive until the host or handler releases it.
            fn address(bytes : Bytes) -> Int = "%identity"
            let buffers : Map[Int, Bytes] = Map([])

            fn register(bytes : Bytes) -> Int {
              let ptr = address(bytes)
              buffers[ptr] = bytes
              ptr
            }

            pub fn kk_alloc(size : Int) -> Int {
              if size < 0 { return 0 }
              let data = FixedArray::make(if size == 0 { 1 } else { size }, b'\x00')
              register(FixedArray::unsafe_reinterpret_as_bytes(data))
            }

            pub fn kk_free(ptr : Int, _len : Int) -> Unit {
              buffers.remove(ptr)
            }

            pub fn kk_init(ptr : Int, len : Int) -> Int {
              kk_free(ptr, len)
              0
            }

            pub fn kk_handle(ptr : Int, len : Int) -> Int64 {
              let input = buffers[ptr]
              kk_free(ptr, len)
              let event = try! @json.parse(@utf8.decode_lossy(input[:]))
              let result = @utf8.encode(run(event).stringify())
              (register(result).to_int64() << 32) | result.length().to_int64()
            }

            pub fn kk_shutdown() -> Int { 0 }
            pub fn kk_last_error() -> Int64 { 0L }
        """.trimIndent(),
    )
}
