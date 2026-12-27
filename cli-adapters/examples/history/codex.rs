use cli_adapters::{archive::*, *};
use std::collections::VecDeque;

#[derive(Default)]
pub struct History {
    metadata: bool,
    last: Option<(String, String)>,
}

impl Decoder for History {
    fn begin(&mut self, e: &Value, out: &mut VecDeque<Value>) {
        let name = e["name"]
            .as_str()
            .unwrap_or("")
            .trim_start_matches("rollout-");
        let dated = name.get(..20).is_some_and(|s| {
            s.bytes().zip(b"0000-00-00T00-00-00-").all(|(a, b)| {
                if *b == b'0' {
                    a.is_ascii_digit()
                } else {
                    a == *b
                }
            })
        });
        out.push_back(json!({"id":if dated { &name[20..] } else {name}}));
    }
    fn row(&mut self, line: &Value, out: &mut VecDeque<Value>) {
        let r = parse(line);
        let p = &r["payload"];
        let source = r["type"].as_str().unwrap_or("");
        let m = match source {
            "session_meta" if !self.metadata => {
                self.metadata = true;
                if ["subagent", "internal"]
                    .iter()
                    .any(|k| p["source"] == *k || p["source"].get(*k).is_some())
                    || ["subagent", "guardian_review", "memory_consolidation"]
                        .iter()
                        .any(|k| p["thread_source"] == *k || p["threadSource"] == *k)
                {
                    out.push_back(json!({"exclude":true}));
                } else if p["id"].is_string() {
                    out.push_back(json!({"id":p["id"]}));
                }
                return;
            }
            "response_item" if p["type"] == "message" => p,
            "event_msg" if p["type"] == "item_completed" => &p["item"],
            "event_msg" => p,
            _ => return,
        };
        let user = match m["type"].as_str().unwrap_or("") {
            "user_message" | "UserMessage" => true,
            "agent_message" | "AgentMessage" => false,
            "message" if m["role"] == "user" => true,
            "message" if m["role"] == "assistant" => false,
            _ => return,
        };
        if !user && !m["phase"].is_null() && m["phase"] != "final_answer" {
            return;
        }
        let text = body(m.get("content").unwrap_or(&m["message"]), user);
        let mut text = text.as_str();
        if user && text.starts_with(['#', '<']) {
            for marker in ["\n## My request for Codex:\n", "\n## My request:\n"] {
                text = text.rsplit(marker).next().unwrap_or("").trim();
            }
        }
        if text.is_empty() {
            return;
        }
        if user {
            if self
                .last
                .take()
                .is_some_and(|(s, t)| s != source && t == text)
            {
                return;
            }
            self.last = Some((source.to_string(), text.to_string()));
            out.push_back(json!({"ask":text}));
        } else {
            self.last = None;
            out.push_back(json!({"answer":text}));
        }
    }
}
