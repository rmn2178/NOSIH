//! Pure-std RFC 8259 JSON parser and serializer (zero external crates).

use std::fmt;

/// A parsed JSON value preserving object key insertion order and exact integer distinction.
#[derive(Debug, Clone, PartialEq)]
pub enum JsonValue {
    Null,
    Bool(bool),
    Int(i64),
    Float(f64),
    Str(String),
    Array(Vec<JsonValue>),
    Object(Vec<(String, JsonValue)>),
}

/// Error returned when JSON parsing fails.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct JsonError {
    pub message: String,
    pub line: usize,
    pub col: usize,
}

impl fmt::Display for JsonError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        write!(
            f,
            "JSON error at line {}, col {}: {}",
            self.line, self.col, self.message
        )
    }
}

impl std::error::Error for JsonError {}

impl JsonValue {
    pub fn as_bool(&self) -> Option<bool> {
        match *self {
            JsonValue::Bool(b) => Some(b),
            _ => None,
        }
    }

    pub fn as_i64(&self) -> Option<i64> {
        match *self {
            JsonValue::Int(n) => Some(n),
            _ => None,
        }
    }

    pub fn as_f64(&self) -> Option<f64> {
        match *self {
            JsonValue::Int(n) => Some(n as f64),
            JsonValue::Float(f) => Some(f),
            _ => None,
        }
    }

    pub fn as_str(&self) -> Option<&str> {
        match self {
            JsonValue::Str(s) => Some(s.as_str()),
            _ => None,
        }
    }

    pub fn as_array(&self) -> Option<&[JsonValue]> {
        match self {
            JsonValue::Array(arr) => Some(arr.as_slice()),
            _ => None,
        }
    }

    pub fn as_object(&self) -> Option<&[(String, JsonValue)]> {
        match self {
            JsonValue::Object(entries) => Some(entries.as_slice()),
            _ => None,
        }
    }

    pub fn is_null(&self) -> bool {
        matches!(self, JsonValue::Null)
    }

    pub fn get(&self, key: &str) -> Option<&JsonValue> {
        let entries = self.as_object()?;
        // In RFC 8259 when duplicate keys occur, the last key wins; search from back.
        for (k, v) in entries.iter().rev() {
            if k == key {
                return Some(v);
            }
        }
        None
    }

    pub fn get_str(&self, key: &str) -> Option<&str> {
        self.get(key).and_then(|v| v.as_str())
    }

    pub fn get_i64(&self, key: &str) -> Option<i64> {
        self.get(key).and_then(|v| v.as_i64())
    }

    pub fn get_bool(&self, key: &str) -> Option<bool> {
        self.get(key).and_then(|v| v.as_bool())
    }

    pub fn get_array(&self, key: &str) -> Option<&[JsonValue]> {
        self.get(key).and_then(|v| v.as_array())
    }

    pub fn get_object(&self, key: &str) -> Option<&[(String, JsonValue)]> {
        self.get(key).and_then(|v| v.as_object())
    }

    /// Serialize to compact single-line JSON (UTF-8 preserved).
    pub fn to_json_compact(&self) -> String {
        let mut out = String::new();
        self.write_json(&mut out, None, 0);
        out
    }

    /// Serialize to indented JSON with `indent` spaces per level (UTF-8 preserved).
    pub fn to_json_pretty(&self, indent: usize) -> String {
        let mut out = String::new();
        self.write_json(&mut out, Some(indent), 0);
        out
    }

    fn write_json(&self, out: &mut String, indent: Option<usize>, depth: usize) {
        match self {
            JsonValue::Null => out.push_str("null"),
            JsonValue::Bool(true) => out.push_str("true"),
            JsonValue::Bool(false) => out.push_str("false"),
            JsonValue::Int(n) => out.push_str(&n.to_string()),
            JsonValue::Float(f) => {
                if f.is_finite() {
                    let s = format!("{}", f);
                    out.push_str(&s);
                    if !s.contains('.') && !s.contains('e') && !s.contains('E') {
                        out.push_str(".0");
                    }
                } else {
                    out.push_str("null");
                }
            }
            JsonValue::Str(s) => write_escaped_str(out, s),
            JsonValue::Array(items) => {
                if items.is_empty() {
                    out.push_str("[]");
                    return;
                }
                out.push('[');
                for (idx, item) in items.iter().enumerate() {
                    if idx > 0 {
                        out.push(',');
                    }
                    if let Some(step) = indent {
                        out.push('\n');
                        push_spaces(out, (depth + 1) * step);
                    }
                    item.write_json(out, indent, depth + 1);
                }
                if let Some(step) = indent {
                    out.push('\n');
                    push_spaces(out, depth * step);
                }
                out.push(']');
            }
            JsonValue::Object(entries) => {
                if entries.is_empty() {
                    out.push_str("{}");
                    return;
                }
                out.push('{');
                for (idx, (k, v)) in entries.iter().enumerate() {
                    if idx > 0 {
                        out.push(',');
                    }
                    if let Some(step) = indent {
                        out.push('\n');
                        push_spaces(out, (depth + 1) * step);
                    }
                    write_escaped_str(out, k);
                    if indent.is_some() {
                        out.push_str(": ");
                    } else {
                        out.push(':');
                    }
                    v.write_json(out, indent, depth + 1);
                }
                if let Some(step) = indent {
                    out.push('\n');
                    push_spaces(out, depth * step);
                }
                out.push('}');
            }
        }
    }
}

/// Helper builder for JSON objects.
pub struct JsonObjectBuilder {
    entries: Vec<(String, JsonValue)>,
}

impl JsonObjectBuilder {
    pub fn new() -> Self {
        Self {
            entries: Vec::new(),
        }
    }

    pub fn field<K: Into<String>>(mut self, key: K, val: JsonValue) -> Self {
        self.entries.push((key.into(), val));
        self
    }

    pub fn str_field<K: Into<String>, V: Into<String>>(self, key: K, val: V) -> Self {
        self.field(key, JsonValue::Str(val.into()))
    }

    pub fn bool_field<K: Into<String>>(self, key: K, val: bool) -> Self {
        self.field(key, JsonValue::Bool(val))
    }

    pub fn int_field<K: Into<String>>(self, key: K, val: i64) -> Self {
        self.field(key, JsonValue::Int(val))
    }

    pub fn opt_str_field<K: Into<String>>(self, key: K, val: Option<String>) -> Self {
        match val {
            Some(s) => self.field(key, JsonValue::Str(s)),
            None => self.field(key, JsonValue::Null),
        }
    }

    pub fn opt_bool_field<K: Into<String>>(self, key: K, val: Option<bool>) -> Self {
        match val {
            Some(b) => self.field(key, JsonValue::Bool(b)),
            None => self.field(key, JsonValue::Null),
        }
    }

    pub fn opt_int_field<K: Into<String>>(self, key: K, val: Option<i64>) -> Self {
        match val {
            Some(n) => self.field(key, JsonValue::Int(n)),
            None => self.field(key, JsonValue::Null),
        }
    }

    pub fn build(self) -> JsonValue {
        JsonValue::Object(self.entries)
    }
}

impl Default for JsonObjectBuilder {
    fn default() -> Self {
        Self::new()
    }
}

fn push_spaces(out: &mut String, count: usize) {
    for _ in 0..count {
        out.push(' ');
    }
}

fn write_escaped_str(out: &mut String, s: &str) {
    out.push('"');
    for ch in s.chars() {
        match ch {
            '"' => out.push_str("\\\""),
            '\\' => out.push_str("\\\\"),
            '\u{08}' => out.push_str("\\b"),
            '\u{0C}' => out.push_str("\\f"),
            '\n' => out.push_str("\\n"),
            '\r' => out.push_str("\\r"),
            '\t' => out.push_str("\\t"),
            c if (c as u32) < 0x20 => {
                let code = c as u32;
                out.push_str(&format!("\\u{:04x}", code));
            }
            c => out.push(c),
        }
    }
    out.push('"');
}

/// Parse a JSON document from a UTF-8 string slice.
pub fn parse(input: &str) -> Result<JsonValue, JsonError> {
    let mut parser = Parser::new(input);
    parser.skip_ws();
    let val = parser.parse_value(0)?;
    parser.skip_ws();
    if parser.pos < parser.bytes.len() {
        return Err(parser.err("unexpected trailing characters"));
    }
    Ok(val)
}

const MAX_DEPTH: usize = 256;

struct Parser<'a> {
    input: &'a str,
    bytes: &'a [u8],
    pos: usize,
    line: usize,
    col: usize,
}

impl<'a> Parser<'a> {
    fn new(input: &'a str) -> Self {
        // Strip optional UTF-8 BOM
        let stripped = input.strip_prefix('\u{FEFF}').unwrap_or(input);
        Self {
            input: stripped,
            bytes: stripped.as_bytes(),
            pos: 0,
            line: 1,
            col: 1,
        }
    }

    fn err(&self, msg: &str) -> JsonError {
        JsonError {
            message: msg.to_string(),
            line: self.line,
            col: self.col,
        }
    }

    fn peek(&self) -> Option<u8> {
        self.bytes.get(self.pos).copied()
    }

    fn bump_ascii(&mut self) -> Option<u8> {
        let b = *self.bytes.get(self.pos)?;
        self.pos += 1;
        if b == b'\n' {
            self.line += 1;
            self.col = 1;
        } else {
            self.col += 1;
        }
        Some(b)
    }

    fn skip_ws(&mut self) {
        while let Some(b) = self.peek() {
            if b == b' ' || b == b'\t' || b == b'\r' || b == b'\n' {
                self.bump_ascii();
            } else {
                break;
            }
        }
    }

    fn parse_value(&mut self, depth: usize) -> Result<JsonValue, JsonError> {
        if depth > MAX_DEPTH {
            return Err(self.err("maximum JSON nesting depth exceeded"));
        }
        self.skip_ws();
        let b = match self.peek() {
            Some(b) => b,
            None => return Err(self.err("unexpected end of input")),
        };
        match b {
            b'n' => self.parse_literal("null", JsonValue::Null),
            b't' => self.parse_literal("true", JsonValue::Bool(true)),
            b'f' => self.parse_literal("false", JsonValue::Bool(false)),
            b'"' => self.parse_string().map(JsonValue::Str),
            b'[' => self.parse_array(depth + 1),
            b'{' => self.parse_object(depth + 1),
            b'-' | b'0'..=b'9' => self.parse_number(),
            _ => Err(self.err(&format!("unexpected byte 0x{:02x}", b))),
        }
    }

    fn parse_literal(&mut self, lit: &str, val: JsonValue) -> Result<JsonValue, JsonError> {
        if self.input[self.pos..].starts_with(lit) {
            for _ in 0..lit.len() {
                self.bump_ascii();
            }
            Ok(val)
        } else {
            Err(self.err(&format!("expected '{}'", lit)))
        }
    }

    fn parse_string(&mut self) -> Result<String, JsonError> {
        if self.bump_ascii() != Some(b'"') {
            return Err(self.err("expected '\"'"));
        }
        let mut out = String::new();
        while self.pos < self.bytes.len() {
            let b = self.bytes[self.pos];
            if b == b'"' {
                self.bump_ascii();
                return Ok(out);
            }
            if b == b'\\' {
                self.bump_ascii();
                let esc = match self.bump_ascii() {
                    Some(c) => c,
                    None => return Err(self.err("unterminated escape sequence")),
                };
                match esc {
                    b'"' => out.push('"'),
                    b'\\' => out.push('\\'),
                    b'/' => out.push('/'),
                    b'b' => out.push('\u{08}'),
                    b'f' => out.push('\u{0C}'),
                    b'n' => out.push('\n'),
                    b'r' => out.push('\r'),
                    b't' => out.push('\t'),
                    b'u' => {
                        let code = self.parse_hex4()?;
                        if (0xD800..=0xDBFF).contains(&code) {
                            // Expect low surrogate
                            if !self.input[self.pos..].starts_with("\\u") {
                                return Err(self.err("unpaired high surrogate"));
                            }
                            self.bump_ascii();
                            self.bump_ascii();
                            let low = self.parse_hex4()?;
                            if !(0xDC00..=0xDFFF).contains(&low) {
                                return Err(self.err("invalid low surrogate"));
                            }
                            let combined =
                                0x10000 + (((code as u32 - 0xD800) << 10) | (low as u32 - 0xDC00));
                            match char::from_u32(combined) {
                                Some(ch) => out.push(ch),
                                None => return Err(self.err("invalid surrogate scalar")),
                            }
                        } else if (0xDC00..=0xDFFF).contains(&code) {
                            return Err(self.err("unexpected low surrogate"));
                        } else {
                            match char::from_u32(code as u32) {
                                Some(ch) => out.push(ch),
                                None => return Err(self.err("invalid unicode scalar")),
                            }
                        }
                    }
                    _ => return Err(self.err("invalid escape character")),
                }
            } else if b < 0x20 {
                return Err(self.err("unescaped control character in string"));
            } else if b < 0x80 {
                self.bump_ascii();
                out.push(b as char);
            } else {
                // Multi-byte UTF-8 character from valid &str
                let rest = &self.input[self.pos..];
                let ch = match rest.chars().next() {
                    Some(c) => c,
                    None => return Err(self.err("unexpected end of string")),
                };
                self.pos += ch.len_utf8();
                self.col += 1;
                out.push(ch);
            }
        }
        Err(self.err("unterminated string"))
    }

    fn parse_hex4(&mut self) -> Result<u16, JsonError> {
        let mut val: u16 = 0;
        for _ in 0..4 {
            let b = match self.bump_ascii() {
                Some(b) => b,
                None => return Err(self.err("incomplete \\uXXXX escape")),
            };
            let digit = match b {
                b'0'..=b'9' => (b - b'0') as u16,
                b'a'..=b'f' => (b - b'a' + 10) as u16,
                b'A'..=b'F' => (b - b'A' + 10) as u16,
                _ => return Err(self.err("invalid hex digit in \\uXXXX escape")),
            };
            val = (val << 4) | digit;
        }
        Ok(val)
    }

    fn parse_number(&mut self) -> Result<JsonValue, JsonError> {
        let start = self.pos;
        if self.peek() == Some(b'-') {
            self.bump_ascii();
        }
        match self.peek() {
            Some(b'0') => {
                self.bump_ascii();
                if matches!(self.peek(), Some(b'0'..=b'9')) {
                    return Err(self.err("leading zeros are not allowed in JSON numbers"));
                }
            }
            Some(b'1'..=b'9') => {
                while matches!(self.peek(), Some(b'0'..=b'9')) {
                    self.bump_ascii();
                }
            }
            _ => return Err(self.err("invalid number")),
        }

        let mut is_float = false;
        if self.peek() == Some(b'.') {
            is_float = true;
            self.bump_ascii();
            if !matches!(self.peek(), Some(b'0'..=b'9')) {
                return Err(self.err("expected digit after decimal point"));
            }
            while matches!(self.peek(), Some(b'0'..=b'9')) {
                self.bump_ascii();
            }
        }
        if matches!(self.peek(), Some(b'e') | Some(b'E')) {
            is_float = true;
            self.bump_ascii();
            if matches!(self.peek(), Some(b'+') | Some(b'-')) {
                self.bump_ascii();
            }
            if !matches!(self.peek(), Some(b'0'..=b'9')) {
                return Err(self.err("expected digit in exponent"));
            }
            while matches!(self.peek(), Some(b'0'..=b'9')) {
                self.bump_ascii();
            }
        }

        let slice = &self.input[start..self.pos];
        if !is_float {
            if let Ok(n) = slice.parse::<i64>() {
                return Ok(JsonValue::Int(n));
            }
        }
        match slice.parse::<f64>() {
            Ok(f) if f.is_finite() => Ok(JsonValue::Float(f)),
            _ => Err(self.err("number out of range")),
        }
    }

    fn parse_array(&mut self, depth: usize) -> Result<JsonValue, JsonError> {
        self.bump_ascii(); // '['
        self.skip_ws();
        let mut items = Vec::new();
        if self.peek() == Some(b']') {
            self.bump_ascii();
            return Ok(JsonValue::Array(items));
        }
        loop {
            let val = self.parse_value(depth)?;
            items.push(val);
            self.skip_ws();
            match self.peek() {
                Some(b',') => {
                    self.bump_ascii();
                    self.skip_ws();
                }
                Some(b']') => {
                    self.bump_ascii();
                    return Ok(JsonValue::Array(items));
                }
                _ => return Err(self.err("expected ',' or ']' in array")),
            }
        }
    }

    fn parse_object(&mut self, depth: usize) -> Result<JsonValue, JsonError> {
        self.bump_ascii(); // '{'
        self.skip_ws();
        let mut entries = Vec::new();
        if self.peek() == Some(b'}') {
            self.bump_ascii();
            return Ok(JsonValue::Object(entries));
        }
        loop {
            self.skip_ws();
            if self.peek() != Some(b'"') {
                return Err(self.err("expected string key in object"));
            }
            let key = self.parse_string()?;
            self.skip_ws();
            if self.bump_ascii() != Some(b':') {
                return Err(self.err("expected ':' after object key"));
            }
            let val = self.parse_value(depth)?;
            entries.push((key, val));
            self.skip_ws();
            match self.peek() {
                Some(b',') => {
                    self.bump_ascii();
                    self.skip_ws();
                }
                Some(b'}') => {
                    self.bump_ascii();
                    return Ok(JsonValue::Object(entries));
                }
                _ => return Err(self.err("expected ',' or '}' in object")),
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_primitives_and_nested_structures() {
        let raw = r#"{"ok":true,"count":42,"pi":3.14,"empty":null,"tags":["a","b"],"utf8":"中文🚀"}"#;
        let val = parse(raw).expect("valid json");
        assert_eq!(val.get_bool("ok"), Some(true));
        assert_eq!(val.get_i64("count"), Some(42));
        assert!((val.get("pi").and_then(|v| v.as_f64()).unwrap() - 3.14).abs() < 1e-9);
        assert!(val.get("empty").unwrap().is_null());
        assert_eq!(val.get_str("utf8"), Some("中文🚀"));
        assert_eq!(val.get_array("tags").unwrap().len(), 2);
    }

    #[test]
    fn parses_unicode_surrogate_pairs() {
        let val = parse(r#""\uD83D\uDE80""#).expect("surrogate pair");
        assert_eq!(val.as_str(), Some("🚀"));
    }

    #[test]
    fn rejects_trailing_commas_and_garbage() {
        assert!(parse(r#"{"a": 1,}"#).is_err());
        assert!(parse(r#"[1, 2,]"#).is_err());
        assert!(parse(r#"{"a": 1} trailing"#).is_err());
        assert!(parse(r#"01"#).is_err());
    }

    #[test]
    fn roundtrips_pretty_and_compact() {
        let obj = JsonObjectBuilder::new()
            .bool_field("ok", true)
            .int_field("n", 7)
            .str_field("msg", "hello \"world\"\nline2")
            .build();
        let compact = obj.to_json_compact();
        let pretty = obj.to_json_pretty(2);
        assert_eq!(parse(&compact).unwrap(), obj);
        assert_eq!(parse(&pretty).unwrap(), obj);
    }
}
