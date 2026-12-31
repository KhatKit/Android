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
                json!({"clientInfo":{"name":"khatkit","version":"2.0"},"capabilities":{"experimentalApi":true}}),
            ))
        }
        "send" | "steer" => {
            let mut input = vec![json!({"type":"text","text":e["text"]})];
            for path in e["images"].as_array().into_iter().flatten() {
                input.push(json!({"type":"localImage","path":path}));
            }
            if e["type"] == "steer" {
                if !session.is_string() || !e["turn"].is_string() {
                    return json!({});
                }
                return write(rpc(
                    6,
                    "turn/steer",
                    json!({
                        "threadId":session,"expectedTurnId":e["turn"],"input":input
                    }),
                ));
            }
            if let Some(skill) = e["skill"].as_object() {
                input.push(json!({"type":"skill","name":skill["name"],"path":skill["path"]}));
            }
            return write(rpc(
                3,
                "turn/start",
                json!({"threadId":session,"input":input,"model":e["model"],"effort":e["effort"]}),
            ));
        }
        "answer" => {
            return write(
                json!({"jsonrpc":"2.0","id":e["requestId"],"result":{"answers":e["answers"]}}),
            )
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
        match msg["id"].as_i64() {
            Some(6) => return json!({"steered":false}),
            Some(5 | 7) => return json!({}),
            _ => {}
        }
        return json!({"error":true});
    }
    match msg["id"].as_i64().filter(|_| msg["method"].is_null()) {
        Some(1) => {
            let open = if session.is_null() {
                rpc(2, "thread/start", json!({"cwd":"/workspace"}))
            } else {
                rpc(2, "thread/resume", json!({"threadId":session}))
            };
            return json!({"write":[{"jsonrpc":"2.0","method":"initialized"},open,rpc(5,"model/list",json!({})),rpc(7,"skills/list",json!({"cwds":["/workspace"]}))]});
        }
        Some(2) => return json!({"session":result["thread"]["id"],"ready":true}),
        Some(3) => return json!({"turn":result["turn"]["id"]}),
        Some(5) => {
            return json!({"models":result["data"].as_array().into_iter().flatten()
            .filter_map(|m|m["model"].as_str()).collect::<Vec<_>>(),
            "efforts":result["data"].as_array().into_iter().flatten()
                .map(|m|json!({"model":m["model"],"options":m["supportedReasoningEfforts"].as_array()
                    .into_iter().flatten().filter_map(|x| x["reasoningEffort"].as_str()).collect::<Vec<_>>()}))
                .collect::<Vec<_>>()})
        }
        Some(6) => return json!({"steered":true}),
        Some(7) => {
            return json!({"skills":result["data"].as_array().into_iter().flatten()
            .flat_map(|group|group["skills"].as_array().into_iter().flatten())
            .filter(|s|s["enabled"]==true).map(|s|json!({"name":s["name"],"path":s["path"]}))
            .take(128).collect::<Vec<_>>()})
        }
        _ => {}
    }
    if p["threadId"].is_string() && p["threadId"] != *session {
        return json!({});
    }
    let turn = if p["turnId"].is_string() {
        &p["turnId"]
    } else {
        &p["turn"]["id"]
    };
    if turn.is_string() && e["turn"].is_string() && *turn != e["turn"] {
        return json!({});
    }
    match msg["method"].as_str().unwrap_or("") {
        "item/agentMessage/delta" => json!({"delta":p["delta"]}),
        "turn/started" => json!({"turn":p["turn"]["id"]}),
        "turn/completed" => {
            json!({"done":true,"status":p["turn"]["status"],"failure":p["turn"]["error"]["message"]})
        }
        "turn/plan/updated" => json!({"plan":p["plan"]}),
        "serverRequest/resolved" => json!({"resolved":p["requestId"]}),
        "item/tool/requestUserInput" => {
            json!({"question":{"id":msg["id"],"questions":p["questions"]}})
        }
        "item/commandExecution/outputDelta"
        | "item/fileChange/outputDelta"
        | "item/mcpToolCall/progress" => {
            json!({"progress":{"id":p["itemId"],"text":p["delta"].as_str().or(p["message"].as_str())}})
        }
        "item/started" | "item/completed" => {
            let item = &p["item"];
            if !matches!(
                item["type"].as_str(),
                Some(
                    "commandExecution"
                        | "fileChange"
                        | "mcpToolCall"
                        | "dynamicToolCall"
                        | "collabAgentToolCall"
                        | "webSearch"
                        | "imageView"
                )
            ) {
                return json!({});
            }
            let done = msg["method"] == "item/completed";
            json!({"tool":if done { Value::from("") } else { item["type"].clone() },
                "event":{"id":item["id"],"kind":item["type"],"finished":done,"detail":item}})
        }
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

#[test]
fn keeps_file_changes_and_rejects_stale_turns() {
    let mut line = json!({"type":"line","session":"thread","turn":"t",
        "line":{"method":"item/completed","params":{"threadId":"thread","turnId":"t",
        "item":{"id":"c","type":"fileChange","changes":[
            {"path":"a.kt","diff":"@@ -1 +1 @@\n-before\n+after"},
            {"path":"b.kt","diff":"+added"}]}}}});
    let out = handle(&line);
    assert_eq!(out["event"]["detail"]["changes"][1]["path"], "b.kt");
    assert_eq!(out["event"]["finished"], true);
    line["turn"] = json!("new");
    assert_eq!(handle(&line), json!({}));
    line["turn"] = json!("t");
    line["session"] = json!("other");
    assert_eq!(handle(&line), json!({}));
}

#[test]
fn questions_and_steering_need_explicit_input() {
    let question = handle(
        &json!({"line":{"id":12,"method":"item/tool/requestUserInput",
        "params":{"questions":[{"id":"q","question":"choose"}]}}}),
    );
    assert!(question["write"].is_null());
    assert_eq!(question["question"]["id"], 12);
    let reply =
        handle(&json!({"type":"answer","requestId":12,"answers":{"q":{"answers":["one","two"]}}}));
    assert_eq!(
        reply["write"][0]["result"]["answers"]["q"]["answers"][1],
        "two"
    );
    let steer = handle(&json!({"type":"steer","session":"s","turn":"active","text":"revise"}));
    assert_eq!(steer["write"][0]["params"]["expectedTurnId"], "active");
    assert!(handle(&json!({"type":"steer","session":"s"}))["write"].is_null());
    let resolved =
        handle(&json!({"line":{"method":"serverRequest/resolved","params":{"requestId":12}}}));
    assert_eq!(resolved["resolved"], 12);
}
