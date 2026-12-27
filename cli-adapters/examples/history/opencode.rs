use cli_adapters::{archive::*, *};
use std::collections::VecDeque;

#[derive(Default)]
pub struct History {
    user: Option<bool>,
    inline: String,
    parts: Vec<String>,
}

impl Decoder for History {
    fn row(&mut self, r: &Value, out: &mut VecDeque<Value>) {
        if let Some(data) = r.get("message") {
            self.finish(out);
            let m = parse(data);
            if !m.is_object()
                || m["summary"] == true
                || m["synthetic"] == true
                || m["finish"] == "tool-calls"
            {
                return;
            }
            let user = match r["role"].as_str().or_else(|| m["role"].as_str()) {
                Some("user") => true,
                Some("assistant") => false,
                _ => return,
            };
            self.user = Some(user);
            self.inline = body(m.get("content").unwrap_or(&m["text"]), user);
        } else if let Some(user) = self.user {
            let p = parse(r);
            if p["type"] == "text" {
                let text = body(&p, user);
                if !text.is_empty() {
                    self.parts.push(text);
                }
            }
        }
    }
    fn finish(&mut self, out: &mut VecDeque<Value>) {
        let Some(user) = self.user.take() else {
            return;
        };
        let text = if self.parts.is_empty() {
            std::mem::take(&mut self.inline)
        } else {
            self.parts.join("\n")
        };
        self.parts.clear();
        let text: String = text.chars().take(32768).collect();
        if !text.is_empty() {
            out.push_back(if user {
                json!({"ask":text})
            } else {
                json!({"answer":text})
            });
        }
    }
}
