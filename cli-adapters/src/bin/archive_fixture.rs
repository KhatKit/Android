//! JVM test bridge to the same handlers compiled into the five WASM artifacts.
#[path = "../../examples/aider.rs"]
mod aider;
#[path = "../../examples/claude.rs"]
mod claude;
#[path = "../../examples/codex.rs"]
mod codex;
#[path = "../../examples/gemini.rs"]
mod gemini;
#[path = "../../examples/opencode.rs"]
mod opencode;

use std::io::{self, BufRead};

fn main() {
    let handle = match std::env::args().nth(1).unwrap().as_str() {
        "aider" => aider::handle,
        "claude" => claude::handle,
        "codex" => codex::handle,
        "gemini" => gemini::handle,
        "opencode" => opencode::handle,
        _ => panic!("unknown CLI"),
    };
    for line in io::stdin().lock().lines() {
        let event = serde_json::from_str(&line.unwrap()).unwrap();
        println!("{}", handle(&event));
    }
}
