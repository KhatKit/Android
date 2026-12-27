use cli_adapters::*;
#[path = "common/acp.rs"]
mod acp;
adapter!(handle);
fn handle(e: &Value) -> Value {
    if e["type"] == "probe" {
        return json!({"pty":true});
    }
    if e["type"] == "frame" {
        return frame(e, "┃", &["▀▀", "▄▄"]);
    }
    acp::handle(e)
}

#[test]
fn ignores_other_session() {
    let mut event = json!({"session":"one","line":{"method":"session/update","params":{
        "sessionId":"two","update":{"sessionUpdate":"agent_message_chunk","content":{"text":"你好"}}}}});
    assert_eq!(handle(&event), json!({}));
    event["session"] = json!("two");
    assert_eq!(handle(&event)["delta"], "你好");
}
