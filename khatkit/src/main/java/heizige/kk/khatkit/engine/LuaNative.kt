package heizige.kk.khatkit.engine

/** JNI symbols exist only in the downloaded libkhatkit_lua.so. */
internal object LuaNative {
    external fun nativeApiVersion(): Int
    external fun nativeCreate(dispatcher: Any): Long
    external fun nativeDefine(handle: Long, bridge: String, methodsCsv: String)
    external fun nativeDefineModule(handle: Long, name: String, source: String)
    external fun nativeEval(handle: Long, script: String, argsJson: String): String?
    external fun nativeClose(handle: Long)
}
