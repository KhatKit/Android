pub use serde_json::{json, Value};

// No imports. State (including unresolved requests) belongs to one host session.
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

pub fn frame(event: &Value, markers: &str, skip: &[&str]) -> Value {
    let cursor = event["cursor"].as_str().unwrap_or("").trim_start();
    let ready = event["input"] == "" && cursor.starts_with(|ch| markers.contains(ch));
    let lines = event["above"]
        .as_str()
        .unwrap_or("")
        .lines()
        .filter(|line| {
            !skip
                .iter()
                .any(|prefix| line.trim_start().starts_with(prefix))
        })
        .collect::<Vec<_>>();
    json!({"output": lines.join("\n"), "ready":ready})
}

pub fn approval(msg: &Value, description: &Value, yes: Value, no: Value) -> Value {
    json!({"approval":{"id":msg["id"],"description":description,
        "allow":{"jsonrpc":"2.0","id":msg["id"],"result":yes},
        "deny":{"jsonrpc":"2.0","id":msg["id"],"result":no}}})
}
