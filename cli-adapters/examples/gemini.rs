use cli_adapters::*;
#[path = "common/acp.rs"]
mod acp;
#[path = "history/gemini.rs"]
mod archive_reader;
adapter!(handle);
pub fn handle(e: &Value) -> Value {
    if e["type"] == "catalog" {
        return catalog(e, |line| {
            let Some((id, name)) = line.strip_suffix(')').and_then(|s| s.split_once(" (")) else {
                return vec![];
            };
            if id != "auto" && !id.starts_with("gemini-")
                || name.is_empty()
                || name.contains(['(', ')'])
            {
                return vec![];
            }
            vec![json!({"id":id,"name":name})]
        });
    }
    history!(e, archive_reader::History);
    if e["type"] == "probe" {
        return json!({"pty":true});
    }
    if e["type"] == "profile" {
        return from_str(include_str!("terminal/gemini.json")).unwrap();
    }
    if e["type"] == "frame" {
        return frame(e);
    }
    if e["line"]["error"]["code"] == -32000 {
        return json!({"login":true});
    }
    acp::handle(e)
}

#[test]
fn login_is_not_a_reply() {
    assert_eq!(
        handle(&json!({"line":{"error":{"code":-32000}}})),
        json!({"login":true})
    );
}
