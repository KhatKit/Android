use cli_adapters::{archive::*, *};
use std::collections::VecDeque;

#[derive(Default)]
pub struct History {
    last: Option<String>,
    custom: bool,
}
impl Decoder for History {
    fn row(&mut self, line: &Value, out: &mut VecDeque<Value>) {
        let r = parse(line);
        if [
            "isMeta",
            "isSidechain",
            "isCompactSummary",
            "isApiErrorMessage",
        ]
        .iter()
        .any(|k| r[*k] == true)
        {
            return;
        }
        if r["sessionId"].is_string() {
            out.push_back(json!({"id":r["sessionId"]}));
        }
        let user = match r["type"].as_str().unwrap_or("") {
            "custom-title" => {
                self.custom = true;
                out.push_back(json!({"title":r["customTitle"]}));
                return;
            }
            "ai-title" if !self.custom => {
                out.push_back(json!({"title":r["aiTitle"]}));
                return;
            }
            "user" => true,
            "assistant" => false,
            _ => return,
        };
        let m = &r["message"];
        if (!m["role"].is_null() && m["role"] != r["type"]) || m["model"] == "<synthetic>" {
            return;
        }
        let contains = |kind: &str| {
            m["content"]
                .as_array()
                .into_iter()
                .flatten()
                .any(|p| p["type"] == kind)
        };
        if user && (r.get("toolUseResult").is_some() || contains("tool_result")) {
            return;
        }
        if !user && (m["stop_reason"] == "tool_use" || contains("tool_use")) {
            out.push_back(json!({"answer":""}));
            return;
        }
        let text = body(&m["content"], user);
        if text.is_empty() {
            return;
        }
        if user {
            let id = r["uuid"].as_str().map(str::to_owned);
            if id.is_some() && self.last == id {
                return;
            }
            self.last = id;
            out.push_back(json!({"ask":text}));
        } else {
            out.push_back(json!({"answer":text}));
        }
    }
}
