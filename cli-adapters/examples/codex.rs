use cli_adapters::*;
#[path = "history/codex.rs"]
mod archive_reader;
adapter!(handle);

pub fn handle(e: &Value) -> Value {
    if e["type"] == "catalog" {
        return catalog(e, |line| projected(line, false));
    }
    history!(e, archive_reader::History);
    let session = &e["session"];
    let msg = &e["line"];
    let p = &msg["params"];
    let result = &msg["result"];
    match e["type"].as_str().unwrap_or("") {
        "profile" => return from_str(include_str!("terminal/codex.json")).unwrap(),
        "frame" => return frame(e),
        "probe" => return json!({"pty":true}),
        "start" => {
            return write(rpc(
                1,
                "initialize",
                json!({"clientInfo":{"name":"khatkit","version":"1.0"}}),
            ))
        }
        "send" => {
            let mut input = vec![json!({"type":"text","text":e["text"]})];
            for path in e["images"].as_array().into_iter().flatten() {
                input.push(json!({"type":"localImage","path":path}));
            }
            return write(rpc(
                3,
                "turn/start",
                json!({"threadId":session,"input":input,"model":e["model"]}),
            ));
        }
        "cancel" => {
            return write(rpc(
                4,
                "turn/interrupt",
                json!({"threadId":session,"turnId":e["turn"]}),
            ))
        }
        _ => {}
    }
    if !msg["error"].is_null() {
        return json!({"error":true});
    }
    match msg["id"].as_i64().filter(|_| msg["method"].is_null()) {
        Some(1) => {
            let open = if session.is_null() {
                rpc(2, "thread/start", json!({"cwd":"/workspace"}))
            } else {
                rpc(2, "thread/resume", json!({"threadId":session}))
            };
            return json!({"write":[{"jsonrpc":"2.0","method":"initialized"},open,rpc(5,"model/list",json!({}))]});
        }
        Some(2) => return json!({"session":result["thread"]["id"],"ready":true}),
        Some(3) => return json!({"turn":result["turn"]["id"]}),
        Some(5) => {
            return json!({"models":result["data"].as_array().into_iter().flatten()
            .filter_map(|m|m["model"].as_str()).collect::<Vec<_>>()})
        }
        _ => {}
    }
    if p["threadId"].is_string() && p["threadId"] != *session {
        return json!({});
    }
    match msg["method"].as_str().unwrap_or("") {
        "item/agentMessage/delta" => json!({"delta":p["delta"]}),
        "turn/started" => json!({"turn":p["turn"]["id"]}),
        "turn/completed" => json!({"done":true,"error":p["turn"]["status"]=="failed"}),
        "item/started" if p["item"]["type"] != "agentMessage" => json!({"tool":p["item"]["type"]}),
        "item/completed" => json!({"tool":""}),
        "item/commandExecution/requestApproval" | "item/fileChange/requestApproval" => approval(
            msg,
            p,
            json!({"decision":"accept"}),
            json!({"decision":"decline"}),
        ),
        _ if !msg["id"].is_null() && msg["method"].is_string() => json!({"error":true}),
        _ => json!({}),
    }
}

#[test]
fn requires_user_decision() {
    let out = handle(
        &json!({"line":{"id":3,"method":"item/commandExecution/requestApproval","params":{"command":"ls"}}}),
    );
    assert!(out["write"].is_null());
    assert_eq!(out["approval"]["deny"]["result"]["decision"], "decline");
}
