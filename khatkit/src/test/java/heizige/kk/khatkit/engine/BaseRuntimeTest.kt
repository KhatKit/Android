package heizige.kk.khatkit.engine

import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test

class BaseRuntimeTest {
    @Test fun baseLibraryCannotCreateALuaEngineOrFallbackToJs() {
        assumeTrue(RustEngineTest.NativeLib.available)
        assertEquals(0L, nativeCreate(RustScriptEngine.KIND_LUA, Any()))
        assertEquals(0L, nativeCreate(999, Any()))
    }
}
