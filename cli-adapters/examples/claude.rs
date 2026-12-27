use cli_adapters::*;
#[path = "history/claude.rs"]
mod archive_reader;
adapter!(handle);
pub fn handle(e: &Value) -> Value {
    if e["type"] == "catalog" {
        return catalog(e, |line| {
            let Ok(msg) = from_str::<Value>(line) else {
                return vec![];
            };
            if msg["type"] != "control_response" || msg["response"]["subtype"] != "success" {
                return vec![];
            }
            msg["response"]["response"]["models"].as_array().into_iter().flatten()
            .filter(|m|m["disabled"]!=true)
            .map(|m|json!({"id":m["value"],"name":m["displayName"],"image":m["supportsImages"],
                "variants":if m["supportsEffort"]==true {&m["supportedEffortLevels"]} else {&Value::Null}})).collect()
        });
    }
    history!(e, archive_reader::History);
    let m = &e["line"];
    match e["type"].as_str().unwrap_or("") {
        "profile" => return from_str(include_str!("terminal/claude.json")).unwrap(),
        "frame" => return frame(e),
        "probe" => return json!({"pty":true}),
        "start" => return json!({"ready":true}),
        "send" => {
            return write(json!({"type":"user","message":{"role":"user","content":e["text"]}}))
        }
        "cancel" => {
            return write(
                json!({"type":"control_request","request_id":"cancel","request":{"subtype":"interrupt"}}),
            )
        }
        _ => {}
    }
    match m["type"].as_str().unwrap_or("") {
        "system" if m["subtype"] == "init" => json!({"session":m["session_id"]}),
        "stream_event" if m["event"]["delta"]["type"] == "text_delta" => {
            json!({"delta":m["event"]["delta"]["text"]})
        }
        "stream_event" if m["event"]["content_block"]["type"] == "tool_use" => {
            json!({"tool":m["event"]["content_block"]["name"]})
        }
        "result" => json!({"done":true,"error":m["is_error"]==true}),
        "control_request" if m["request"]["subtype"] == "can_use_tool" => {
            let response = |decision: Value| {
                json!({"type":"control_response","response":{"subtype":"success",
                "request_id":m["request_id"],"response":decision}})
            };
            json!({"approval":{"id":m["request_id"],"description":m["request"],
                "allow":response(json!({"behavior":"allow","updatedInput":m["request"]["input"]})),
                "deny":response(json!({"behavior":"deny","message":"Declined"}))}})
        }
        _ => json!({}),
    }
}

#[test]
fn partial_and_final_do_not_duplicate() {
    assert_eq!(
        handle(
            &json!({"line":{"type":"stream_event","event":{"delta":{"type":"text_delta","text":"hello"}}}})
        )["delta"],
        "hello"
    );
    let out = handle(&json!({"line":{"type":"result","result":"hello"}}));
    assert_eq!(out["done"], true);
    assert!(out["delta"].is_null());
}
