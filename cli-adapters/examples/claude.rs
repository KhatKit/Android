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
        "answer" => {
            let mut updated = e["questionInput"].clone();
            let Some(answers) = e["answers"].as_object() else {
                return json!({"error":true});
            };
            let mut output = serde_json::Map::new();
            for (idx, question) in updated["questions"]
                .as_array()
                .into_iter()
                .flatten()
                .enumerate()
            {
                let Some(key) = question["question"].as_str() else {
                    return json!({"error":true});
                };
                let values = answers
                    .get(&idx.to_string())
                    .and_then(|a| a["answers"].as_array())
                    .into_iter()
                    .flatten()
                    .filter_map(Value::as_str)
                    .collect::<Vec<_>>();
                if values.is_empty() {
                    return json!({"error":true});
                }
                output.insert(key.to_string(), Value::from(values.join(", ")));
            }
            updated["answers"] = Value::Object(output);
            return write(
                json!({"type":"control_response","response":{"subtype":"success",
                "request_id":e["requestId"],"response":{"behavior":"allow","updatedInput":updated}}}),
            );
        }
        "cancel" => {
            return write(
                json!({"type":"control_request","request_id":"cancel","request":{"subtype":"interrupt"}}),
            )
        }
        _ => {}
    }
    if e["session"].is_string() && m["session_id"].is_string() && e["session"] != m["session_id"] {
        return json!({"error":true});
    }
    match m["type"].as_str().unwrap_or("") {
        "system" if m["subtype"] == "init" => {
            json!({"session":m["session_id"], "commands":m["slash_commands"]})
        }
        "stream_event"
            if m["event"]["delta"]["type"] == "text_delta" && m["parent_tool_use_id"].is_null() =>
        {
            json!({"delta":m["event"]["delta"]["text"]})
        }
        "stream_event" if m["event"]["content_block"]["type"] == "tool_use" => {
            json!({"tool":m["event"]["content_block"]["name"]})
        }
        "assistant" | "user" => {
            let mut events = vec![];
            let mut out = json!({});
            for block in m["message"]["content"].as_array().into_iter().flatten() {
                match block["type"].as_str() {
                    Some("tool_use") => {
                        events.push(json!({"id":block["id"],"kind":block["name"],"detail":{
                            "input":block["input"],"parent":m["parent_tool_use_id"]},"finished":false}));
                        if block["name"]=="TodoWrite" {
                            out["plan"] = Value::Array(block["input"]["todos"].as_array().into_iter().flatten().map(|t|
                                json!({"step":t["content"],"status":if t["status"]=="in_progress" {Value::from("inProgress")}
                                else {t["status"].clone()}})).collect());
                        }
                    }
                    Some("tool_result") => events.push(json!({"id":block["tool_use_id"],"kind":"result",
                        "detail":{"result":block["content"],"isError":block["is_error"]},"finished":true})),
                    _ => {}
                }
            }
            if !events.is_empty() {
                out["events"] = Value::Array(events);
            }
            out
        }
        "result" => {
            json!({"done":true,"status":if m["is_error"]==true {"failed"} else {"completed"},
            "finalText":m["result"]})
        }
        "control_cancel_request" => json!({"resolved":m["request_id"]}),
        "control_request"
            if m["request"]["subtype"] == "can_use_tool"
                && m["request"]["tool_name"] == "AskUserQuestion" =>
        {
            let input = &m["request"]["input"];
            let questions = input["questions"]
                .as_array()
                .into_iter()
                .flatten()
                .cloned()
                .enumerate()
                .map(|(i, mut q)| {
                    q["id"] = json!(i.to_string());
                    q["isOther"] = json!(true);
                    q
                })
                .collect::<Vec<_>>();
            json!({"question":{"id":m["request_id"],"questions":questions,"input":input}})
        }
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
fn maps_questions_and_multiple_tool_results() {
    let input = json!({"questions":[{"question":"Pick","multiSelect":true}]});
    let request = handle(
        &json!({"line":{"type":"control_request","request_id":"a","request":{
        "subtype":"can_use_tool","tool_name":"AskUserQuestion","input":input}}}),
    );
    assert!(request["write"].is_null());
    let response = handle(
        &json!({"type":"answer","requestId":"a","questionInput":input,
        "answers":{"0":{"answers":["A","B"]}}}),
    );
    assert_eq!(
        response["write"][0]["response"]["response"]["updatedInput"]["answers"]["Pick"],
        "A, B"
    );
    let events = handle(&json!({"line":{"type":"user","message":{"content":[
        {"type":"tool_result","tool_use_id":"1"},{"type":"tool_result","tool_use_id":"2"}]}}}));
    assert_eq!(events["events"][1]["id"], "2");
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
