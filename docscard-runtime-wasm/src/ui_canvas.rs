//! Canvas command validation, kept in sync with Kotlin UiCanvasParser.
use serde_json::{Map, Value};

fn error(path: &str, why: &str) -> String {
    format!("{path}: {why}")
}
fn object<'a>(value: &'a Value, path: &str) -> Result<&'a Map<String, Value>, String> {
    value
        .as_object()
        .ok_or_else(|| error(path, "expected object"))
}
fn array<'a>(value: &'a Value, path: &str) -> Result<&'a [Value], String> {
    match value {
        Value::Array(items) => Ok(items),
        Value::Object(map) if map.is_empty() => Ok(&[]),
        _ => Err(error(path, "expected array")),
    }
}
fn number(
    map: &Map<String, Value>,
    key: &str,
    min: f64,
    max: f64,
    path: &str,
) -> Result<(), String> {
    match map.get(key).and_then(Value::as_f64) {
        Some(n) if n.is_finite() && n >= min && n <= max => Ok(()),
        _ => Err(error(
            &format!("{path}.{key}"),
            "missing or out-of-range number",
        )),
    }
}
fn optional_number(
    map: &Map<String, Value>,
    key: &str,
    min: f64,
    max: f64,
    path: &str,
) -> Result<(), String> {
    if map.contains_key(key) {
        number(map, key, min, max, path)?;
    }
    Ok(())
}
fn text(value: &Value, max: usize, path: &str) -> Result<(), String> {
    match value.as_str() {
        Some(s) if s.encode_utf16().count() <= max => Ok(()),
        _ => Err(error(path, "missing or too-long string")),
    }
}
fn color(value: &Value, path: &str) -> Result<(), String> {
    let s = value
        .as_str()
        .ok_or_else(|| error(path, "expected color string"))?;
    let roles = [
        "surface",
        "on_surface",
        "on_surface_variant",
        "surface_container",
        "surface_container_high",
        "surface_container_highest",
        "outline_variant",
        "primary",
        "on_primary",
        "primary_container",
        "on_primary_container",
        "error",
        "error_container",
        "on_error_container",
    ];
    if roles.contains(&s)
        || s.strip_prefix('#').is_some_and(|hex| {
            matches!(hex.len(), 6 | 8) && hex.bytes().all(|b| b.is_ascii_hexdigit())
        })
    {
        Ok(())
    } else {
        Err(error(path, "expected theme role, #RRGGBB or #AARRGGBB"))
    }
}
fn keys(map: &Map<String, Value>, allowed: &[&str], path: &str) -> Result<(), String> {
    for key in map.keys() {
        if !allowed.contains(&key.as_str()) {
            return Err(error(&format!("{path}.{key}"), "unknown property"));
        }
    }
    Ok(())
}

pub(crate) fn validate(props: &Map<String, Value>) -> Result<(), String> {
    for key in ["viewBoxWidth", "viewBoxHeight"] {
        optional_number(props, key, 1.0, 10000.0, "Canvas")?;
    }
    optional_number(props, "height", 1.0, 420.0, "Canvas")?;
    if let Some(v) = props.get("contentDescription") {
        text(v, 1024, "Canvas.contentDescription")?;
    }
    if let Some(v) = props.get("backgroundColor") {
        color(v, "Canvas.backgroundColor")?;
    }
    let commands = array(
        props
            .get("commands")
            .ok_or_else(|| error("Canvas.commands", "required"))?,
        "Canvas.commands",
    )?;
    if commands.len() > 256 {
        return Err(error("Canvas.commands", "at most 256 commands"));
    }
    let mut total_segments = 0;
    for (index, value) in commands.iter().enumerate() {
        let path = format!("Canvas.commands[{index}]");
        let cmd = object(value, &path)?;
        let op = cmd
            .get("op")
            .and_then(Value::as_str)
            .ok_or_else(|| error(&path, "required op"))?;
        let (allowed, operands): (&[&str], &[&str]) = match op {
            "line" => (
                &["op", "x1", "y1", "x2", "y2", "color", "strokeWidth"],
                &["x1", "y1", "x2", "y2"],
            ),
            "rect" => (
                &[
                    "op",
                    "x",
                    "y",
                    "width",
                    "height",
                    "color",
                    "style",
                    "strokeWidth",
                ],
                &["x", "y", "width", "height"],
            ),
            "circle" => (
                &["op", "cx", "cy", "radius", "color", "style", "strokeWidth"],
                &["cx", "cy", "radius"],
            ),
            "path" => (&["op", "segments", "color", "style", "strokeWidth"], &[]),
            "text" => (&["op", "x", "y", "text", "fontSize", "color"], &["x", "y"]),
            _ => return Err(error(&path, "unknown command op")),
        };
        keys(cmd, allowed, &path)?;
        for key in operands {
            let min = if ["width", "height", "radius"].contains(key) {
                0.0
            } else {
                -10000.0
            };
            number(cmd, key, min, 10000.0, &path)?;
        }
        if let Some(v) = cmd.get("color") {
            color(v, &format!("{path}.color"))?;
        }
        optional_number(cmd, "strokeWidth", 0.1, 100.0, &path)?;
        if let Some(v) = cmd.get("style") {
            if !matches!(v.as_str(), Some("fill" | "stroke")) {
                return Err(error(&path, "expected fill|stroke"));
            }
        }
        if op == "text" {
            text(
                cmd.get("text")
                    .ok_or_else(|| error(&path, "text required"))?,
                512,
                &path,
            )?;
            optional_number(cmd, "fontSize", 1.0, 100.0, &path)?;
        }
        if op == "path" {
            let segments = array(
                cmd.get("segments")
                    .ok_or_else(|| error(&path, "segments required"))?,
                &path,
            )?;
            total_segments += segments.len();
            if segments.is_empty() || segments.len() > 256 || total_segments > 2048 {
                return Err(error(&path, "path segment count exceeds limits"));
            }
            for (i, value) in segments.iter().enumerate() {
                let where_ = format!("{path}.segments[{i}]");
                let segment = object(value, &where_)?;
                let op = segment
                    .get("op")
                    .and_then(Value::as_str)
                    .ok_or_else(|| error(&where_, "required op"))?;
                if i == 0 && op != "moveTo" {
                    return Err(error(&where_, "path must start with moveTo"));
                }
                let operands: &[&str] = match op {
                    "moveTo" | "lineTo" => &["x", "y"],
                    "quadraticTo" => &["x1", "y1", "x", "y"],
                    "cubicTo" => &["x1", "y1", "x2", "y2", "x", "y"],
                    "close" => &[],
                    _ => return Err(error(&where_, "unknown segment op")),
                };
                for key in segment.keys() {
                    if key != "op" && !operands.contains(&key.as_str()) {
                        return Err(error(&where_, "unknown segment property"));
                    }
                }
                for key in operands {
                    number(segment, key, -10000.0, 10000.0, &where_)?;
                }
            }
        }
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use crate::{components, normalize_tree};
    use serde_json::{json, Value};
    fn drawing(commands: Value) -> Value {
        json!({"kind":"Canvas", "commands":commands})
    }
    #[test]
    fn normalizes_all_commands_and_segments_and_roundtrips() {
        let input = json!({"kind":"Canvas","height":420,"backgroundColor":"#80ABCDEF","contentDescription":"示意图","commands":[
            {"op":"line","x1":0,"y1":1,"x2":2,"y2":3,"strokeWidth":0.1},
            {"op":"rect","x":0,"y":0,"width":10,"height":20,"style":"stroke"},
            {"op":"circle","cx":5,"cy":6,"radius":7,"color":"primary"},
            {"op":"text","x":1,"y":2,"text":"Canvas","fontSize":12},
            {"op":"path","segments":[{"op":"moveTo","x":0,"y":0},{"op":"lineTo","x":1,"y":2},
                {"op":"quadraticTo","x1":1,"y1":2,"x":3,"y":4},
                {"op":"cubicTo","x1":1,"y1":2,"x2":3,"y2":4,"x":5,"y":6},{"op":"close"}]}
        ]});
        let result = normalize_tree(&input).unwrap();
        assert_eq!(result["__ui"], "Canvas");
        assert_eq!(result["props"]["commands"], input["commands"]);
        assert_eq!(normalize_tree(&result).unwrap(), result);
        assert!(components().contains(&"Canvas"));
        assert!(normalize_tree(&drawing(json!({}))).is_ok());
    }
    #[test]
    fn rejects_missing_operands_unknown_properties_and_leaf_children() {
        let examples = json!([
            {"op":"line","x1":0,"y1":1,"x2":2,"y2":3},
            {"op":"rect","x":0,"y":0,"width":1,"height":1},
            {"op":"circle","cx":0,"cy":0,"radius":1},
            {"op":"path","segments":[{"op":"moveTo","x":0,"y":0}]},
            {"op":"text","x":0,"y":0,"text":"t"}
        ]);
        for example in examples.as_array().unwrap() {
            for key in example.as_object().unwrap().keys() {
                let mut bad = example.clone();
                bad.as_object_mut().unwrap().remove(key);
                assert!(
                    normalize_tree(&drawing(json!([bad]))).is_err(),
                    "missing {key}"
                );
            }
            let mut bad = example.clone();
            bad["script"] = json!("run()");
            assert!(normalize_tree(&drawing(json!([bad]))).is_err());
        }
        for input in [
            json!({"kind":"Canvas"}),
            json!({"kind":"Canvas","commands":[],"script":"run()"}),
            json!({"kind":"Canvas","commands":[],"children":[{"kind":"Text","text":"nested"}]}),
        ] {
            assert!(normalize_tree(&input).is_err());
        }
    }
    #[test]
    fn rejects_malformed_data_colors_sizes_and_paths() {
        for bad in [
            Value::Null,
            json!(true),
            json!("commands"),
            json!({"op":"line"}),
            json!([null]),
            json!([{"op":"circle","cx":0,"cy":0,"radius":-1}]),
            json!([{"op":"text","x":0,"y":0,"text":"x","fontSize":0}]),
            json!([{"op":"line","x1":0,"y1":0,"x2":1,"y2":1,"color":"red"}]),
            json!([{"op":"path","segments":[{"op":"lineTo","x":0,"y":0}]}]),
            json!([{"op":"path","segments":[{"op":"moveTo","x":0,"y":0},{"op":"close","x":0}]}]),
        ] {
            assert!(normalize_tree(&drawing(bad)).is_err());
        }
        for (key, bad) in [
            ("height", json!(421)),
            ("viewBoxWidth", json!(0)),
            ("backgroundColor", json!("#xyzxyz")),
            ("viewBoxHeight", json!(10001)),
            ("contentDescription", json!("x".repeat(1025))),
        ] {
            let mut input = drawing(json!([]));
            input[key] = bad;
            assert!(normalize_tree(&input).is_err());
        }
    }
    #[test]
    fn enforces_command_path_and_utf16_text_limits() {
        let line = json!({"op":"line","x1":0,"y1":0,"x2":1,"y2":1});
        assert!(normalize_tree(&drawing(json!(vec![line.clone(); 256]))).is_ok());
        assert!(normalize_tree(&drawing(json!(vec![line; 257]))).is_err());
        let path = json!({"op":"path","segments":vec![json!({"op":"moveTo","x":0,"y":0});256]});
        assert!(normalize_tree(&drawing(json!(vec![path.clone(); 8]))).is_ok());
        assert!(normalize_tree(&drawing(json!(vec![path; 9]))).is_err());
        for (value, valid) in [
            ("x".repeat(512), true),
            ("x".repeat(513), false),
            ("😀".repeat(257), false),
        ] {
            assert_eq!(
                normalize_tree(&drawing(json!([{"op":"text","x":0,"y":0,"text":value}]))).is_ok(),
                valid
            );
        }
    }
}
