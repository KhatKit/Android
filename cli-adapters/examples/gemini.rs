use cli_adapters::*;
#[path = "common/acp.rs"]
mod acp;
adapter!(handle);
fn handle(e: &Value) -> Value {
    if e["type"] == "probe" {
        return json!({"pty":true});
    }
    if e["type"] == "frame" {
        return frame(e, ">", &["Tips for getting started:", "Using: "]);
    }
    if e["line"]["error"]["code"] == -32000 {
        return json!({"login":true});
    }
    acp::handle(e)
}

#[test]
fn login_is_not_a_reply() {
    assert_eq!(
        handle(&json!({"line":{"error":{"code":-32000}}})),
        json!({"login":true})
    );
}
