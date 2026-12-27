pub use serde_json::from_str;
pub use serde_json::{json, Value};
pub mod archive;

// No imports. State (including unresolved requests) belongs to one host session.
#[cfg(not(target_arch = "wasm32"))]
#[macro_export]
macro_rules! adapter {
    ($handler:expr) => {};
}

#[cfg(target_arch = "wasm32")]
#[macro_export]
macro_rules! adapter {
    ($handler:expr) => {
        #[no_mangle]
        pub extern "C" fn kk_init(_: i32, _: i32) -> i32 {
            0
        }
        #[no_mangle]
        pub extern "C" fn kk_shutdown() -> i32 {
            0
        }
        #[no_mangle]
        pub extern "C" fn kk_last_error() -> i64 {
            0
        }
        #[no_mangle]
        pub extern "C" fn kk_alloc(len: usize) -> *mut u8 {
            Box::into_raw(vec![0u8; len].into_boxed_slice()) as *mut u8
        }
        #[no_mangle]
        pub unsafe extern "C" fn kk_free(ptr: *mut u8, len: usize) {
            drop(Box::from_raw(std::ptr::slice_from_raw_parts_mut(ptr, len)));
        }
        #[no_mangle]
        pub unsafe extern "C" fn kk_handle(ptr: *const u8, len: usize) -> i64 {
            let event: Value =
                serde_json::from_slice(std::slice::from_raw_parts(ptr, len)).unwrap();
            let out = ($handler)(&event)
                .to_string()
                .into_bytes()
                .into_boxed_slice();
            let count = out.len() as i64;
            ((Box::into_raw(out) as *mut u8 as i64) << 32) | count
        }
    };
}

pub fn rpc(id: i32, method: &str, params: Value) -> Value {
    json!({"jsonrpc":"2.0","id":id,"method":method,"params":params})
}

pub fn write(message: Value) -> Value {
    json!({"write":[message]})
}

pub fn frame(event: &Value) -> Value {
    json!({"output":event["above"],"ready":event["input"]==""})
}

pub fn catalog(event: &Value, parse: impl Fn(&str) -> Vec<Value>) -> Value {
    let models = event["lines"]
        .as_array()
        .into_iter()
        .flatten()
        .filter_map(Value::as_str)
        .flat_map(parse)
        .take(1024)
        .collect::<Vec<_>>();
    json!({"models":models})
}

pub fn projected(line: &str, require_provider: bool) -> Vec<Value> {
    let Ok(row) = from_str::<Value>(line) else {
        return vec![];
    };
    if !row["variants"].is_array()
        || require_provider
            && (!row["id"]
                .as_str()
                .is_some_and(|s| s.contains('/') && !s.starts_with('/'))
                || row["name"]
                    .as_str()
                    .is_some_and(|s| s.chars().count() > 128))
    {
        return vec![];
    }
    vec![row]
}

pub fn approval(msg: &Value, description: &Value, yes: Value, no: Value) -> Value {
    json!({"approval":{"id":msg["id"],"description":description,
        "allow":{"jsonrpc":"2.0","id":msg["id"],"result":yes},
        "deny":{"jsonrpc":"2.0","id":msg["id"],"result":no}}})
}
