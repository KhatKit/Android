use cli_adapters::{archive::*, *};
use std::collections::VecDeque;

#[derive(Default)]
pub struct History {
    messages: VecDeque<(String, bool, String)>,
    sequence: usize,
}

impl History {
    fn message(&mut self, m: &Value) {
        let id = m["id"].as_str().map(str::to_owned).unwrap_or_else(|| {
            self.sequence += 1;
            format!("#{}", self.sequence)
        });
        let previous = self.messages.iter_mut().find(|(key, _, _)| key == &id);
        let user = match m["type"].as_str() {
            Some("user") => true,
            Some("gemini") => false,
            _ => {
                if let Some(old) = previous.as_ref() {
                    old.1
                } else {
                    return;
                }
            }
        };
        let Some(content) = m.get("displayContent").or_else(|| m.get("content")) else {
            return;
        };
        let text = body(content, user);
        if user && text.starts_with(['/', '?']) {
            return;
        }
        if let Some(old) = previous {
            *old = (id, user, text);
        } else {
            if self.messages.len() == 256 {
                self.messages.pop_front();
            }
            self.messages.push_back((id, user, text));
        }
    }
}

impl Decoder for History {
    fn begin(&mut self, _: &Value, out: &mut VecDeque<Value>) {
        out.push_back(json!({"id":""}));
    }
    fn row(&mut self, line: &Value, out: &mut VecDeque<Value>) {
        let r = parse(line);
        let d = r.get("$set").unwrap_or(&r);
        if d["sessionId"].is_string() {
            out.push_back(json!({"id":d["sessionId"]}));
        }
        if d["kind"] == "subagent" {
            out.push_back(json!({"exclude":true}));
        }
        if let Some(list) = d["messages"].as_array() {
            self.messages.clear();
            for m in list {
                self.message(m);
            }
        } else if d["type"].is_string() {
            self.message(d);
        }
        if let Some(patch) = r.get("$patch") {
            self.message(patch);
            for m in patch["updates"].as_array().into_iter().flatten() {
                self.message(m);
            }
            for id in patch["removeIds"].as_array().into_iter().flatten() {
                self.messages.retain(|(key, _, _)| id != key);
            }
        }
        if let Some(id) = r["$rewindTo"].as_str() {
            let pos = self
                .messages
                .iter()
                .position(|(key, _, _)| key == id)
                .unwrap_or(0);
            self.messages.truncate(pos);
        }
    }
    fn finish(&mut self, out: &mut VecDeque<Value>) {
        for (_, user, text) in self.messages.drain(..) {
            if !text.is_empty() {
                out.push_back(if user {
                    json!({"ask":text})
                } else {
                    json!({"answer":text})
                });
            }
        }
    }
}
