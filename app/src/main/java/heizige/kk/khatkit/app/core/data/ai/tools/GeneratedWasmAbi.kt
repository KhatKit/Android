package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.engine.WasmScriptEngine
import java.nio.ByteBuffer

/**
 * Extra policy for generated pure cards only. wasmi performs complete module validation;
 * check exact signatures here since the legacy loader also accepts optional exports.
 */
internal object GeneratedWasmAbi {
    private val signatures = mapOf(
        "kk_alloc" to "i:i", "kk_free" to "ii:", "kk_init" to "ii:i",
        "kk_handle" to "ii:l", "kk_shutdown" to ":i", "kk_last_error" to ":l",
    )

    fun validate(bytes: ByteArray, manifest: String) {
        require(manifest == MoonBitTemplate.manifest)
        require(bytes.size in 8..8 * 1024 * 1024)
        val wasm = ByteBuffer.wrap(bytes)
        require(wasm.long == 0x0061736d01000000L)
        val types = mutableListOf<String>()
        val functions = mutableListOf<Int>()
        val exports = mutableMapOf<String, String>()
        while (wasm.hasRemaining()) {
            val section = wasm.byte()
            val length = wasm.uint(wasm.remaining())
            val data = wasm.slice()
            data.limit(length)
            wasm.position(wasm.position() + length)
            when (section) {
                1 -> repeat(data.uint(4096)) {
                    require(data.byte() == 0x60)
                    types += data.values() + ":" + data.values()
                }
                2 -> require(data.uint(0) == 0) { "Generated pure cards cannot import host functions" }
                3 -> repeat(data.uint(65536)) { functions += data.uint(types.lastIndex) }
                7 -> repeat(data.uint(512)) {
                    val name = ByteArray(data.uint(256)).also { data.get(it) }.decodeToString()
                    val kind = data.byte()
                    val index = data.uint(65535)
                    if (name == "memory") {
                        require(kind == 2 && index == 0)
                        exports[name] = "memory"
                    } else if (name in signatures) {
                        require(kind == 0 && index in functions.indices)
                        exports[name] = types[functions[index]]
                    }
                }
                else -> continue
            }
            require(!data.hasRemaining())
        }
        require(exports == signatures + ("memory" to "memory"))
        val engine = WasmScriptEngine.create(bytes, manifest)
        try {
            require(engine.loaded)
        } finally {
            engine.close()
        }
    }

    private fun ByteBuffer.byte(): Int {
        require(hasRemaining())
        return get().toInt() and 255
    }

    private fun ByteBuffer.uint(max: Int): Int {
        var value = 0L
        for (shift in 0..28 step 7) {
            val part = byte()
            value = value or ((part and 127).toLong() shl shift)
            require(value <= max)
            if (part < 128) return value.toInt()
        }
        throw IllegalArgumentException("Invalid wasm integer")
    }

    private fun ByteBuffer.values() = buildString {
        repeat(uint(128)) { append(when (byte()) { 127 -> 'i'; 126 -> 'l'; else -> '?' }) }
    }
}
