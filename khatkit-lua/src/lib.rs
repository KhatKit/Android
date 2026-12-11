// Share the bridge callback contract without linking the built-in JS/WASM engines.
#[path = "../../khatkit-core/src/host.rs"]
#[allow(dead_code)]
mod host;
mod json_util;
mod lua_engine;

use host::Host;
use jni::objects::{JClass, JObject, JString};
use jni::sys::{jint, jlong, jstring};
use jni::JNIEnv;
use lua_engine::LuaEngine;
use std::panic::{catch_unwind, AssertUnwindSafe};
use std::sync::Arc;

#[no_mangle]
pub extern "system" fn Java_heizige_kk_khatkit_engine_LuaNative_nativeApiVersion(
    _env: JNIEnv,
    _class: JClass,
) -> jint {
    1
}

#[no_mangle]
pub extern "system" fn Java_heizige_kk_khatkit_engine_LuaNative_nativeCreate(
    env: JNIEnv,
    _class: JClass,
    dispatcher: JObject,
) -> jlong {
    let Ok(jvm) = env.get_java_vm() else { return 0 };
    let Ok(global) = env.new_global_ref(dispatcher) else {
        return 0;
    };
    match LuaEngine::new(Arc::new(Host::new(jvm, global))) {
        Ok(engine) => Box::into_raw(Box::new(engine)) as jlong,
        Err(_) => 0,
    }
}

#[no_mangle]
pub extern "system" fn Java_heizige_kk_khatkit_engine_LuaNative_nativeDefine(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    bridge: JString,
    methods: JString,
) {
    if handle == 0 {
        return;
    }
    let engine = unsafe { &*(handle as *const LuaEngine) };
    let bridge: String = env.get_string(&bridge).map(Into::into).unwrap_or_default();
    let methods: String = env.get_string(&methods).map(Into::into).unwrap_or_default();
    let methods = methods
        .split(',')
        .filter(|s| !s.is_empty())
        .map(str::to_string)
        .collect::<Vec<_>>();
    let _ = engine.define(&bridge, &methods);
}

#[no_mangle]
pub extern "system" fn Java_heizige_kk_khatkit_engine_LuaNative_nativeDefineModule(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    name: JString,
    source: JString,
) {
    if handle == 0 {
        return;
    }
    let engine = unsafe { &*(handle as *const LuaEngine) };
    let name: String = env.get_string(&name).map(Into::into).unwrap_or_default();
    let source: String = env.get_string(&source).map(Into::into).unwrap_or_default();
    let _ = engine.define_module(&name, &source);
}

#[no_mangle]
pub extern "system" fn Java_heizige_kk_khatkit_engine_LuaNative_nativeEval(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    script: JString,
    args: JString,
) -> jstring {
    if handle == 0 {
        return std::ptr::null_mut();
    }
    let engine = unsafe { &*(handle as *const LuaEngine) };
    let script: String = env.get_string(&script).map(Into::into).unwrap_or_default();
    let args: String = env.get_string(&args).map(Into::into).unwrap_or_default();
    let outcome = catch_unwind(AssertUnwindSafe(|| engine.eval(&script, &args)));
    let json = match outcome {
        Ok(Ok(value)) => value,
        Ok(Err(error)) => serde_json::json!({"__error": error.to_string()}).to_string(),
        Err(_) => serde_json::json!({"__error": "native panic"}).to_string(),
    };
    env.new_string(json)
        .map(|value| value.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_heizige_kk_khatkit_engine_LuaNative_nativeClose(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) {
    if handle != 0 {
        unsafe {
            drop(Box::from_raw(handle as *mut LuaEngine));
        }
    }
}
