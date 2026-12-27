use cli_adapters::archive::Decoder;
use cli_adapters::*;
use std::collections::VecDeque;

#[derive(Default)]
pub struct History {
    prompt: String,
    answer: String,
    multiline: bool,
    fence: Option<String>,
}
impl Decoder for History {
    fn row(&mut self, r: &Value, out: &mut VecDeque<Value>) {
        let Some(line) = r["line"].as_str() else {
            return;
        };
        let trimmed = line.trim_start_matches(' ');
        let marker = trimmed
            .chars()
            .next()
            .filter(|c| matches!(c, '`' | '~'))
            .map(|c| trimmed.chars().take_while(|b| b == &c).collect::<String>())
            .filter(|s| s.len() >= 3 && line.len() - trimmed.len() <= 3);
        if let Some(active) = &self.fence {
            if marker.is_some_and(|s| s.starts_with(active) && s == line.trim()) {
                self.fence = None;
            }
        } else if marker.is_some() {
            self.fence = marker;
        } else if let Some(header) = line.strip_prefix("# aider chat started") {
            self.finish(out);
            out.push_back(json!({"segment":format!("aider-{}",r["offset"]),"stamp":header.trim().trim_start_matches("at ")}));
            return;
        } else if let Some(prompt) = line.strip_prefix("#### ") {
            if !self.multiline {
                self.finish(out);
            }
            if self.prompt.len() < 32768 {
                self.prompt
                    .push_str(prompt.strip_suffix("  ").unwrap_or(prompt));
                self.prompt.push('\n');
            }
            self.multiline = true;
            return;
        } else if line.starts_with('>') {
            self.multiline = false;
            return;
        }
        self.multiline = false;
        if !self.prompt.is_empty() && self.answer.len() < 32768 {
            self.answer.push_str(line);
            self.answer.push('\n');
        }
    }
    fn finish(&mut self, out: &mut VecDeque<Value>) {
        let q = self.prompt.trim();
        if !q.is_empty() && q != "<blank>" && !q.starts_with('/') {
            out.push_back(json!({"ask":q,"answer":self.answer.trim()}));
        }
        self.prompt.clear();
        self.answer.clear();
        self.multiline = false;
    }
}
