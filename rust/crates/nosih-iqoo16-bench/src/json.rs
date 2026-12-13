//! Zero-dependency RFC-8259 JSON parser and streaming JSON/JSONL serializer.
//! Compatible with `rustc 1.63.0` (Rust 2021, pure `std`).

use std::collections::BTreeMap;
use std::fmt;
use std::io::{self, Write};

#[derive(Debug, Clone, PartialEq)]
pub enum JsonValue {
    Null,
    Bool(bool),
    Number(f64),
    String(String),
    Array(Vec<JsonValue>),
    Object(BTreeMap<String, JsonValue>),
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct JsonError {
    pub message: String,
    pub offset: usize,
    pub line: usize,
    pub col: usize,
}

impl fmt::Display for JsonError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        write!(
            f,
            "JSON parse error at line {}, col {} (byte {}): {}",
            self.line, self.col, self.offset, self.message
        )
    }
}

impl std::error::Error for JsonError {}

impl JsonValue {
    pub fn is_null(&self) -> bool {
        matches!(self, JsonValue::Null)
    }

    pub fn as_bool(&self) -> Option<bool> {
        match self {
            JsonValue::Bool(b) => Some(*b),
            _ => None,
        }
    }

    pub fn as_f64(&self) -> Option<f64> {
        match self {
            JsonValue::Number(n) => Some(*n),
            _ => None,
        }
    }

    pub fn as_i64(&self) -> Option<i64> {
        match self {
            JsonValue::Number(n) if n.is_finite() => Some(*n as i64),
            _ => None,
        }
    }

    pub fn as_u64(&self) -> Option<u64> {
        match self {
            JsonValue::Number(n) if n.is_finite() && *n >= 0.0 => Some(*n as u64),
            _ => None,
        }
    }

    pub fn as_str(&self) -> Option<&str> {
        match self {
            JsonValue::String(s) => Some(s.as_str()),
            _ => None,
        }
    }

    pub fn as_array(&self) -> Option<&[JsonValue]> {
        match self {
            JsonValue::Array(a) => Some(a.as_slice()),
            _ => None,
        }
    }

    pub fn as_object(&self) -> Option<&BTreeMap<String, JsonValue>> {
        match self {
            JsonValue::Object(o) => Some(o),
            _ => None,
        }
    }

    pub fn get(&self, key: &str) -> Option<&JsonValue> {
        match self {
            JsonValue::Object(o) => o.get(key),
            _ => None,
        }
    }

    pub fn to_json_string(&self) -> String {
        let mut buf = Vec::with_capacity(128);
        let _ = self.write_json(&mut buf);
        String::from_utf8(buf).unwrap_or_default()
    }

    pub fn write_json<W: Write>(&self, w: &mut W) -> io::Result<()> {
        match self {
            JsonValue::Null => w.write_all(b"null"),
            JsonValue::Bool(true) => w.write_all(b"true"),
            JsonValue::Bool(false) => w.write_all(b"false"),
            JsonValue::Number(n) => {
                if !n.is_finite() {
                    w.write_all(b"null")
                } else if n.fract() == 0.0 && *n >= (i64::MIN as f64) && *n <= (i64::MAX as f64) {
                    write!(w, "{}", *n as i64)
                } else {
                    write!(w, "{}", n)
                }
            }
            JsonValue::String(s) => write_escaped_str(w, s),
            JsonValue::Array(arr) => {
                w.write_all(b"[")?;
                for (i, item) in arr.iter().enumerate() {
                    if i > 0 {
                        w.write_all(b",")?;
                    }
                    item.write_json(w)?;
                }
                w.write_all(b"]")
            }
            JsonValue::Object(map) => {
                w.write_all(b"{")?;
                for (i, (k, v)) in map.iter().enumerate() {
                    if i > 0 {
                        w.write_all(b",")?;
                    }
                    write_escaped_str(w, k)?;
                    w.write_all(b":")?;
                    v.write_json(w)?;
                }
                w.write_all(b"}")
            }
        }
    }
}

pub fn write_escaped_str<W: Write>(w: &mut W, s: &str) -> io::Result<()> {
    w.write_all(b"\"")?;
    for ch in s.chars() {
        match ch {
            '"' => w.write_all(b"\\\"")?,
            '\\' => w.write_all(b"\\\\")?,
            '\x08' => w.write_all(b"\\b")?,
            '\x0c' => w.write_all(b"\\f")?,
            '\n' => w.write_all(b"\\n")?,
            '\r' => w.write_all(b"\\r")?,
            '\t' => w.write_all(b"\\t")?,
            c if (c as u32) < 0x20 => write!(w, "\\u{:04x}", c as u32)?,
            c => {
                let mut tmp = [0u8; 4];
                w.write_all(c.encode_utf8(&mut tmp).as_bytes())?;
            }
        }
    }
    w.write_all(b"\"")
}

pub fn escape_json_str(s: &str) -> String {
    let mut out = Vec::with_capacity(s.len() + 2);
    let _ = write_escaped_str(&mut out, s);
    String::from_utf8(out).unwrap_or_default()
}

pub fn parse(input: &str) -> Result<JsonValue, JsonError> {
    let mut parser = Parser::new(input);
    let value = parser.parse_value(0)?;
    parser.skip_ws();
    if parser.pos < parser.bytes.len() {
        return Err(parser.error("trailing characters after JSON value"));
    }
    Ok(value)
}

const MAX_DEPTH: usize = 128;

struct Parser<'a> {
    src: &'a str,
    bytes: &'a [u8],
    pos: usize,
    line: usize,
    col: usize,
}

impl<'a> Parser<'a> {
    fn new(src: &'a str) -> Self {
        Self {
            src,
            bytes: src.as_bytes(),
            pos: 0,
            line: 1,
            col: 1,
        }
    }

    fn error(&self, msg: &str) -> JsonError {
        JsonError {
            message: msg.to_string(),
            offset: self.pos,
            line: self.line,
            col: self.col,
        }
    }

    fn peek(&self) -> Option<u8> {
        self.bytes.get(self.pos).copied()
    }

    fn bump(&mut self) -> Option<u8> {
        let b = self.bytes.get(self.pos).copied()?;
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
            match b {
                b' ' | b'\t' | b'\r' | b'\n' => {
                    self.bump();
                }
                _ => break,
            }
        }
    }

    fn parse_value(&mut self, depth: usize) -> Result<JsonValue, JsonError> {
        if depth > MAX_DEPTH {
            return Err(self.error("maximum JSON nesting depth exceeded"));
        }
        self.skip_ws();
        match self.peek() {
            Some(b'{') => self.parse_object(depth + 1),
            Some(b'[') => self.parse_array(depth + 1),
            Some(b'"') => self.parse_string().map(JsonValue::String),
            Some(b't') => self.parse_literal(b"true", JsonValue::Bool(true)),
            Some(b'f') => self.parse_literal(b"false", JsonValue::Bool(false)),
            Some(b'n') => self.parse_literal(b"null", JsonValue::Null),
            Some(b'-') | Some(b'0'..=b'9') => self.parse_number(),
            Some(_) => Err(self.error("unexpected token")),
            None => Err(self.error("unexpected end of input")),
        }
    }

    fn parse_literal(&mut self, expected: &[u8], val: JsonValue) -> Result<JsonValue, JsonError> {
        for &eb in expected {
            match self.bump() {
                Some(b) if b == eb => {}
                _ => return Err(self.error("invalid literal")),
            }
        }
        Ok(val)
    }

    fn parse_object(&mut self, depth: usize) -> Result<JsonValue, JsonError> {
        self.bump(); // '{'
        self.skip_ws();
        let mut map = BTreeMap::new();
        if self.peek() == Some(b'}') {
            self.bump();
            return Ok(JsonValue::Object(map));
        }
        loop {
            self.skip_ws();
            if self.peek() != Some(b'"') {
                return Err(self.error("expected string key in object"));
            }
            let key = self.parse_string()?;
            self.skip_ws();
            if self.bump() != Some(b':') {
                return Err(self.error("expected ':' after object key"));
            }
            let val = self.parse_value(depth)?;
            map.insert(key, val);
            self.skip_ws();
            match self.peek() {
                Some(b',') => {
                    self.bump();
                }
                Some(b'}') => {
                    self.bump();
                    break;
                }
                _ => return Err(self.error("expected ',' or '}' in object")),
            }
        }
        Ok(JsonValue::Object(map))
    }

    fn parse_array(&mut self, depth: usize) -> Result<JsonValue, JsonError> {
        self.bump(); // '['
        self.skip_ws();
        let mut items = Vec::new();
        if self.peek() == Some(b']') {
            self.bump();
            return Ok(JsonValue::Array(items));
        }
        loop {
            let val = self.parse_value(depth)?;
            items.push(val);
            self.skip_ws();
            match self.peek() {
                Some(b',') => {
                    self.bump();
                }
                Some(b']') => {
                    self.bump();
                    break;
                }
                _ => return Err(self.error("expected ',' or ']' in array")),
            }
        }
        Ok(JsonValue::Array(items))
    }

    fn parse_string(&mut self) -> Result<String, JsonError> {
        if self.bump() != Some(b'"') {
            return Err(self.error("expected '\"'"));
        }
        let mut out = String::new();
        while self.pos < self.bytes.len() {
            let b = self.bytes[self.pos];
            if b == b'"' {
                self.bump();
                return Ok(out);
            }
            if b == b'\\' {
                self.bump();
                let esc = match self.bump() {
                    Some(c) => c,
                    None => return Err(self.error("unterminated escape sequence")),
                };
                match esc {
                    b'"' => out.push('"'),
                    b'\\' => out.push('\\'),
                    b'/' => out.push('/'),
                    b'b' => out.push('\x08'),
                    b'f' => out.push('\x0c'),
                    b'n' => out.push('\n'),
                    b'r' => out.push('\r'),
                    b't' => out.push('\t'),
                    b'u' => {
                        let code = self.parse_hex4()?;
                        if (0xD800..=0xDBFF).contains(&code) {
                            // High surrogate; must be followed by \uXXXX low surrogate
                            if self.bump() != Some(b'\\') || self.bump() != Some(b'u') {
                                return Err(self.error("expected low surrogate after high surrogate"));
                            }
                            let low = self.parse_hex4()?;
                            if !(0xDC00..=0xDFFF).contains(&low) {
                                return Err(self.error("invalid low surrogate"));
                            }
                            let cp = 0x10000
                                + (((code as u32 - 0xD800) << 10) | (low as u32 - 0xDC00));
                            match char::from_u32(cp) {
                                Some(ch) => out.push(ch),
                                None => return Err(self.error("invalid unicode scalar value")),
                            }
                        } else if (0xDC00..=0xDFFF).contains(&code) {
                            return Err(self.error("unexpected lone low surrogate"));
                        } else {
                            match char::from_u32(code as u32) {
                                Some(ch) => out.push(ch),
                                None => return Err(self.error("invalid unicode escape")),
                            }
                        }
                    }
                    _ => return Err(self.error("invalid escape character")),
                }
            } else if b < 0x20 {
                return Err(self.error("unescaped control character in string"));
            } else {
                // Copy full UTF-8 char safely
                let ch = match self.src[self.pos..].chars().next() {
                    Some(c) => c,
                    None => return Err(self.error("invalid UTF-8 in string")),
                };
                let len = ch.len_utf8();
                self.pos += len;
                self.col += 1;
                out.push(ch);
            }
        }
        Err(self.error("unterminated string"))
    }

    fn parse_hex4(&mut self) -> Result<u16, JsonError> {
        let mut val: u16 = 0;
        for _ in 0..4 {
            let b = match self.bump() {
                Some(c) => c,
                None => return Err(self.error("incomplete \\uXXXX escape")),
            };
            let digit = match b {
                b'0'..=b'9' => (b - b'0') as u16,
                b'a'..=b'f' => (b - b'a' + 10) as u16,
                b'A'..=b'F' => (b - b'A' + 10) as u16,
                _ => return Err(self.error("invalid hex digit in \\uXXXX escape")),
            };
            val = (val << 4) | digit;
        }
        Ok(val)
    }

    fn parse_number(&mut self) -> Result<JsonValue, JsonError> {
        let start = self.pos;
        if self.peek() == Some(b'-') {
            self.bump();
        }
        match self.peek() {
            Some(b'0') => {
                self.bump();
            }
            Some(b'1'..=b'9') => {
                self.bump();
                while let Some(b'0'..=b'9') = self.peek() {
                    self.bump();
                }
            }
            _ => return Err(self.error("invalid number")),
        }
        if self.peek() == Some(b'.') {
            self.bump();
            match self.peek() {
                Some(b'0'..=b'9') => {
                    while let Some(b'0'..=b'9') = self.peek() {
                        self.bump();
                    }
                }
                _ => return Err(self.error("expected digits after decimal point")),
            }
        }
        if matches!(self.peek(), Some(b'e') | Some(b'E')) {
            self.bump();
            if matches!(self.peek(), Some(b'+') | Some(b'-')) {
                self.bump();
            }
            match self.peek() {
                Some(b'0'..=b'9') => {
                    while let Some(b'0'..=b'9') = self.peek() {
                        self.bump();
                    }
                }
                _ => return Err(self.error("expected digits in exponent")),
            }
        }
        let slice = &self.src[start..self.pos];
        match slice.parse::<f64>() {
            Ok(n) if n.is_finite() => Ok(JsonValue::Number(n)),
            _ => Err(self.error("failed to parse finite number")),
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_complex_nested_json_and_escapes() {
        let raw = r#"{
            "soc": "SM8975",
            "bw_gbps": 102.4,
            "negative": -42.5e-1,
            "active": true,
            "none": null,
            "arr": [1, "line1\nline2", "\u0041", "\uD83D\uDE80"],
            "nested": {"k": "v"}
        }"#;
        let v = parse(raw).expect("valid JSON");
        assert_eq!(v.get("soc").and_then(JsonValue::as_str), Some("SM8975"));
        assert!((v.get("bw_gbps").and_then(JsonValue::as_f64).unwrap() - 102.4).abs() < 1e-9);
        assert!((v.get("negative").and_then(JsonValue::as_f64).unwrap() + 4.25).abs() < 1e-9);
        assert_eq!(v.get("active").and_then(JsonValue::as_bool), Some(true));
        assert!(v.get("none").map(JsonValue::is_null).unwrap_or(false));
        let arr = v.get("arr").and_then(JsonValue::as_array).unwrap();
        assert_eq!(arr[1].as_str(), Some("line1\nline2"));
        assert_eq!(arr[2].as_str(), Some("A"));
        assert_eq!(arr[3].as_str(), Some("🚀"));
    }

    #[test]
    fn rejects_invalid_json() {
        assert!(parse("{bad}").is_err());
        assert!(parse("[1, 2,]").is_err());
        assert!(parse("123 trailing").is_err());
        assert!(parse("\"unterminated").is_err());
    }

    #[test]
    fn round_trips_serialized_json() {
        let mut obj = BTreeMap::new();
        obj.insert("msg".to_string(), JsonValue::String("a\"b\\c\nd".to_string()));
        obj.insert("n".to_string(), JsonValue::Number(42.0));
        obj.insert("f".to_string(), JsonValue::Number(3.25));
        let orig = JsonValue::Object(obj);
        let serialized = orig.to_json_string();
        let reparsed = parse(&serialized).expect("round-trip parse");
        assert_eq!(orig, reparsed);
    }
}
