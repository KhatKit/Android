use cli_adapters::*;
#[path = "history/aider.rs"]
mod archive_reader;
adapter!(handle);
pub fn handle(e: &Value) -> Value {
    if e["type"] == "catalog" {
        return catalog(e, |line| {
            line.strip_prefix("- ")
                .filter(|id| id.contains('/'))
                .map(|id| vec![json!({"id":id.trim()})])
                .unwrap_or_default()
        });
    }
    history!(e, archive_reader::History);
    if e["type"] == "profile" {
        return from_str(include_str!("terminal/aider.json")).unwrap();
    }
    if e["type"] != "frame" {
        return json!({});
    }
    let line = e["cursor"].as_str().unwrap_or("").trim();
    let ready = e["input"] == ""
        || matches!(
            line,
            ">" | "ask>" | "architect>" | "code>" | "help>" | "diff>" | "whole>"
        );
    json!({"ready":ready,"output":e["above"]})
}

#[test]
fn prompt_is_not_an_approval() {
    assert_eq!(
        handle(&json!({"type":"frame","cursor":"ask>"}))["ready"],
        true
    );
    let out = handle(&json!({"type":"frame","cursor":"Run? (Y/n)","above":"Tokens: 10\nhello"}));
    assert_eq!(out["ready"], false);
    assert_eq!(out["output"], "Tokens: 10\nhello");
}
