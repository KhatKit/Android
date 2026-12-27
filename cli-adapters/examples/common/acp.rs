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
        Some(1) if session.is_null() => {
            return write(rpc(
                2,
                "session/new",
                json!({"cwd":"/workspace","mcpServers":[]}),
            ))
        }
        Some(1) if r["agentCapabilities"]["loadSession"] == true => {
            return write(rpc(
                2,
                "session/load",
                json!({"cwd":"/workspace","mcpServers":[],"sessionId":session}),
            ))
        }
        Some(1) => return json!({"error":true}),
        Some(2) => {
            return json!({"session":if session.is_null(){&r["sessionId"]}else{session},"ready":true,
            "models":r["models"]["availableModels"].as_array().into_iter().flatten()
                .filter_map(|m|m["modelId"].as_str()).collect::<Vec<_>>()})
        }
        Some(3) => return json!({"done":true}),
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
            "tool_call" => json!({"tool":u["title"]}),
            "tool_call_update" => json!({"tool":u["status"]}),
            _ => json!({}),
        },
        _ => json!({}),
    }
}
