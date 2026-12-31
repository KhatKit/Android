use cli_adapters::*;

pub fn handle(e: &Value) -> Value {
    let session = &e["session"];
    let msg = &e["line"];
    let p = &msg["params"];
    let u = &p["update"];
    let r = &msg["result"];
    match e["type"].as_str().unwrap_or("") {
        "start" => {
            return write(rpc(
                1,
                "initialize",
                json!({"protocolVersion":1,"clientCapabilities":{}}),
            ))
        }
        "send" => {
            return write(rpc(
                3,
                "session/prompt",
                json!({"sessionId":session,"prompt":[{"type":"text","text":e["text"]}]}),
            ))
        }
        "cancel" => {
            return write(
                json!({"jsonrpc":"2.0","method":"session/cancel","params":{"sessionId":session}}),
            )
        }
        "model" => {
            return write(rpc(
                4,
                "session/set_model",
                json!({"sessionId":session,"modelId":e["model"]}),
            ))
        }
        _ => {}
    }
    if !msg["error"].is_null() {
        return json!({"error":true});
    }
    match msg["id"].as_i64().filter(|_| msg["method"].is_null()) {
        Some(1) => {
            let caps = &r["agentCapabilities"];
            let open = if session.is_null() {
                rpc(
                    2,
                    "session/new",
                    json!({"cwd":"/workspace","mcpServers":[]}),
                )
            } else if caps["loadSession"] == true {
                rpc(
                    2,
                    "session/load",
                    json!({"cwd":"/workspace","mcpServers":[],"sessionId":session}),
                )
            } else {
                return json!({"error":true});
            };
            return json!({"write":[open],"mcpHttp":caps["mcpCapabilities"]["http"]==true});
        }
        Some(2) => {
            return json!({"session":if session.is_null(){&r["sessionId"]}else{session},"ready":true,
            "models":r["models"]["availableModels"].as_array().into_iter().flatten()
                .filter_map(|m|m["modelId"].as_str()).collect::<Vec<_>>()})
        }
        Some(3) => {
            return json!({"done":true,"status":if r["stopReason"]=="cancelled" {"interrupted"} else {"completed"}})
        }
        _ => {}
    }
    if p["sessionId"] != *session {
        return json!({});
    }
    match msg["method"].as_str().unwrap_or("") {
        "session/request_permission" => {
            let option = p["options"]
                .as_array()
                .into_iter()
                .flatten()
                .find(|o| o["kind"] == "allow_once");
            let deny = json!({"outcome":{"outcome":"cancelled"}});
            if let Some(id) = option.and_then(|o| o["optionId"].as_str()) {
                approval(
                    msg,
                    &p["toolCall"],
                    json!({"outcome":{"outcome":"selected","optionId":id}}),
                    deny,
                )
            } else {
                json!({"error":true})
            }
        }
        "session/update" => match u["sessionUpdate"].as_str().unwrap_or("") {
            "agent_message_chunk" => json!({"delta":u["content"]["text"]}),
            "tool_call" | "tool_call_update" => {
                let done = matches!(u["status"].as_str(), Some("completed" | "failed"));
                json!({"tool":if done {Value::from("")} else {u["title"].clone()},
                    "event":{"id":u["toolCallId"],"kind":u["kind"].as_str().unwrap_or("tool"),
                    "detail":u,"finished":done}})
            }
            "plan" => json!({"plan":u["entries"].as_array().into_iter().flatten().map(|step|
                json!({"step":step["content"],"status":if step["status"]=="in_progress" {
                    Value::from("inProgress")} else {step["status"].clone()}})).collect::<Vec<_>>()}),
            "available_commands_update" => json!({"commands":u["availableCommands"]}),
            _ => json!({}),
        },
        _ => json!({}),
    }
}

#[test]
fn negotiates_http_without_passing_credentials_through_the_adapter() {
    let mut handshake = json!({"session":"saved","line":{"id":1,"result":{"agentCapabilities":{
        "loadSession":true,"mcpCapabilities":{"http":true}}}}});
    let out = handle(&handshake);
    assert_eq!(out["mcpHttp"], true);
    assert_eq!(out["write"][0]["params"]["mcpServers"], json!([]));
    assert_eq!(out["write"][0]["method"], "session/load");
    handshake["line"]["result"]["agentCapabilities"]["loadSession"] = json!(false);
    assert_eq!(handle(&handshake)["error"], true);
}
