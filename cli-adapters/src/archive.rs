use crate::*;
use std::collections::VecDeque;

// One fresh decoder per file (per session for SQLite). No paths or query interface.
pub trait Decoder: Default {
    fn begin(&mut self, _event: &Value, _out: &mut VecDeque<Value>) {}
    fn row(&mut self, event: &Value, out: &mut VecDeque<Value>);
    fn finish(&mut self, _out: &mut VecDeque<Value>) {}
}

#[derive(Default)]
pub struct Stream<D> {
    decoder: D,
    pending: VecDeque<Value>,
    record: String,
}

impl<D: Decoder> Stream<D> {
    pub fn handle(&mut self, event: &Value) -> Value {
        if event["begin"] == true {
            *self = Self::default();
            self.decoder.begin(event, &mut self.pending);
        }
        if let Some(chunk) = event["chunk"].as_str() {
            self.record.push_str(chunk);
            if self.record.len() > 2 * 1024 * 1024 {
                return json!({"error":true});
            }
            if event["last"] == true {
                self.decoder.row(
                    &Value::String(std::mem::take(&mut self.record)),
                    &mut self.pending,
                );
            }
        }
        for row in event["rows"].as_array().into_iter().flatten() {
            self.decoder.row(row, &mut self.pending);
        }
        if event["finish"] == true {
            self.decoder.finish(&mut self.pending);
        }
        let mut page = Vec::new();
        let mut len = 0;
        while let Some(item) = self.pending.front() {
            len += item.to_string().len() + 1;
            if len > 768 * 1024 {
                if page.is_empty() {
                    return json!({"error":true});
                }
                break;
            }
            page.push(self.pending.pop_front().unwrap());
        }
        json!({"events":page,"more":!self.pending.is_empty()})
    }
}

// Filter before joining: a context block can precede or follow the real question.
fn injected(text: &str) -> bool {
    [
        "# AGENTS.md instructions",
        "<INSTRUCTIONS>",
        "<environment_context",
        "<permissions instructions",
        "<turn_aborted",
        "<subagent_notification",
        "<local-command-",
        "<command-",
        "<bash-",
        "<agent-message",
        "<teammate-message",
        "<task-notification",
        "<user-prompt-submit-hook",
        "<mcp-polling-update",
        "<mcp-resource-update",
        "[Request interrupted",
        "This session is being continued from a previous conversation",
    ]
    .iter()
    .any(|prefix| {
        text.get(..prefix.len())
            .is_some_and(|s| s.eq_ignore_ascii_case(prefix))
    })
}

/// Only text blocks are visible. Do not recurse through tool results or reasoning.
pub fn body(value: &Value, user: bool) -> String {
    let items = value
        .as_array()
        .map(Vec::as_slice)
        .unwrap_or(std::slice::from_ref(value));
    let mut parts = Vec::new();
    for item in items {
        if ["synthetic", "ignored", "thought"]
            .iter()
            .any(|k| item[*k] == true)
        {
            continue;
        }
        let kind = item["type"].as_str().unwrap_or("text");
        if !matches!(kind, "text" | "Text")
            && kind != if user { "input_text" } else { "output_text" }
        {
            continue;
        }
        if let Some(s) = item.as_str().or_else(|| item["text"].as_str()) {
            let text = s.trim();
            if !text.is_empty() && !(user && injected(text)) {
                parts.push(text)
            }
        }
    }
    parts.join("\n").chars().take(32768).collect()
}

pub fn parse(row: &Value) -> Value {
    from_str(row.as_str().unwrap_or("")).unwrap_or(Value::Null)
}

#[macro_export]
macro_rules! history {
    ($event:expr, $decoder:ty) => {
        if $event["type"] == "history" {
            thread_local! { static STREAM: std::cell::RefCell<$crate::archive::Stream<$decoder>> = Default::default(); }
            return STREAM.with(|s| s.borrow_mut().handle($event));
        }
    };
}
