use cli_adapters::*;
adapter!(handle);
fn handle(e: &Value) -> Value {
    if e["type"] != "frame" {
        return json!({});
    }
    let line = e["cursor"].as_str().unwrap_or("").trim();
    let ready = matches!(
        line,
        ">" | "ask>" | "architect>" | "code>" | "help>" | "diff>" | "whole>"
    );
    let mut hidden = false;
    let mut output = Vec::new();
    for row in e["above"].as_str().unwrap_or("").lines() {
        let text = row.trim();
        if text.starts_with("► ") {
            hidden = text.contains("THINKING");
            continue;
        }
        if hidden
            || [
                "Tokens:",
                "Cost:",
                "Applied edit to ",
                "Repo-map:",
                "Git repo:",
                "Aider v",
                "Model: ",
            ]
            .iter()
            .any(|prefix| text.starts_with(prefix))
        {
            continue;
        }
        output.push(row);
    }
    json!({"ready":ready,"output":output.join("\n")})
}

#[test]
fn prompt_is_not_an_approval() {
    assert_eq!(
        handle(&json!({"type":"frame","cursor":"ask>"}))["ready"],
        true
    );
    let out = handle(&json!({"type":"frame","cursor":"Run? (Y/n)","above":"Tokens: 10\nhello"}));
    assert_eq!(out["ready"], false);
    assert_eq!(out["output"], "hello");
}
