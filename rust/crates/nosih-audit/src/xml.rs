use std::collections::BTreeMap;

/// Minimal zero-dependency XML DOM element for AndroidManifest.xml verification.
#[derive(Debug, Clone)]
pub struct XmlElement {
    pub tag: String,
    pub attrs: BTreeMap<String, String>,
    pub children: Vec<XmlElement>,
}

impl XmlElement {
    pub fn find_child(&self, tag: &str) -> Option<&XmlElement> {
        self.children.iter().find(|c| c.tag == tag)
    }

    pub fn find_all_children<'a>(&'a self, tag: &'a str) -> Vec<&'a XmlElement> {
        self.children.iter().filter(|c| c.tag == tag).collect()
    }

    pub fn attr(&self, key: &str) -> Option<&str> {
        self.attrs.get(key).map(|s| s.as_str())
    }

    /// Walks this element and all descendants in pre-order.
    pub fn walk<'a, F: FnMut(&'a XmlElement)>(&'a self, f: &mut F) {
        f(self);
        for child in &self.children {
            child.walk(f);
        }
    }
}

/// Parses an XML document into its root `XmlElement`.
pub fn parse_xml(src: &str) -> Result<XmlElement, String> {
    let mut p = XmlParser {
        src,
        bytes: src.as_bytes(),
        pos: 0,
    };
    p.parse_root()
}

struct XmlParser<'a> {
    src: &'a str,
    bytes: &'a [u8],
    pos: usize,
}

impl<'a> XmlParser<'a> {
    fn skip_ws(&mut self) {
        while self.pos < self.bytes.len() && self.bytes[self.pos].is_ascii_whitespace() {
            self.pos += 1;
        }
    }

    fn starts_with(&self, lit: &[u8]) -> bool {
        self.bytes[self.pos..].starts_with(lit)
    }

    fn skip_misc(&mut self) -> Result<(), String> {
        loop {
            self.skip_ws();
            if self.starts_with(b"<!--") {
                self.pos += 4;
                if let Some(rel) = self.src[self.pos..].find("-->") {
                    self.pos += rel + 3;
                } else {
                    return Err("unterminated XML comment".to_string());
                }
            } else if self.starts_with(b"<?") {
                self.pos += 2;
                if let Some(rel) = self.src[self.pos..].find("?>") {
                    self.pos += rel + 2;
                } else {
                    return Err("unterminated XML processing instruction".to_string());
                }
            } else if self.starts_with(b"<!DOCTYPE") {
                self.pos += 9;
                if let Some(rel) = self.src[self.pos..].find('>') {
                    self.pos += rel + 1;
                } else {
                    return Err("unterminated DOCTYPE".to_string());
                }
            } else {
                break;
            }
        }
        Ok(())
    }

    fn parse_root(&mut self) -> Result<XmlElement, String> {
        // Skip optional UTF-8 BOM
        if self.bytes.starts_with(&[0xEF, 0xBB, 0xBF]) {
            self.pos += 3;
        }
        self.skip_misc()?;
        self.parse_element(0)
    }

    fn parse_name(&mut self) -> Result<String, String> {
        let start = self.pos;
        while self.pos < self.bytes.len() {
            let b = self.bytes[self.pos];
            if b.is_ascii_alphanumeric() || b == b'_' || b == b'-' || b == b':' || b == b'.' {
                self.pos += 1;
            } else {
                break;
            }
        }
        if self.pos == start {
            return Err(format!("expected XML name at byte {}", self.pos));
        }
        Ok(self.src[start..self.pos].to_string())
    }

    fn parse_attr_value(&mut self) -> Result<String, String> {
        if self.pos >= self.bytes.len() {
            return Err("unexpected EOF in attribute value".to_string());
        }
        let quote = self.bytes[self.pos];
        if quote != b'"' && quote != b'\'' {
            return Err(format!("expected quote for attribute value at byte {}", self.pos));
        }
        self.pos += 1;
        let start = self.pos;
        while self.pos < self.bytes.len() && self.bytes[self.pos] != quote {
            self.pos += 1;
        }
        if self.pos >= self.bytes.len() {
            return Err("unterminated attribute value".to_string());
        }
        let raw = &self.src[start..self.pos];
        self.pos += 1;
        Ok(unescape_xml(raw))
    }

    fn parse_element(&mut self, depth: usize) -> Result<XmlElement, String> {
        const MAX_XML_DEPTH: usize = 256;
        if depth > MAX_XML_DEPTH {
            return Err("maximum XML nesting depth exceeded".to_string());
        }
        if !self.starts_with(b"<") || self.starts_with(b"</") {
            return Err(format!("expected '<' at byte {}", self.pos));
        }
        self.pos += 1;
        let tag = self.parse_name()?;
        let mut attrs = BTreeMap::new();

        loop {
            self.skip_ws();
            if self.starts_with(b"/>") {
                self.pos += 2;
                return Ok(XmlElement {
                    tag,
                    attrs,
                    children: Vec::new(),
                });
            }
            if self.starts_with(b">") {
                self.pos += 1;
                break;
            }
            if self.pos >= self.bytes.len() {
                return Err(format!("unexpected EOF inside <{}>", tag));
            }
            let attr_name = self.parse_name()?;
            self.skip_ws();
            if self.pos >= self.bytes.len() || self.bytes[self.pos] != b'=' {
                return Err(format!("expected '=' after attribute '{}' at byte {}", attr_name, self.pos));
            }
            self.pos += 1;
            self.skip_ws();
            let val = self.parse_attr_value()?;
            attrs.insert(attr_name, val);
        }

        let mut children = Vec::new();
        loop {
            // Skip text content until '<'
            while self.pos < self.bytes.len() && self.bytes[self.pos] != b'<' {
                self.pos += 1;
            }
            if self.pos >= self.bytes.len() {
                return Err(format!("unclosed tag <{}>", tag));
            }
            if self.starts_with(b"<!--") || self.starts_with(b"<?") {
                self.skip_misc()?;
                continue;
            }
            if self.starts_with(b"<![CDATA[") {
                self.pos += 9;
                if let Some(rel) = self.src[self.pos..].find("]]>") {
                    self.pos += rel + 3;
                } else {
                    return Err("unterminated CDATA".to_string());
                }
                continue;
            }
            if self.starts_with(b"</") {
                self.pos += 2;
                let close_tag = self.parse_name()?;
                self.skip_ws();
                if self.pos >= self.bytes.len() || self.bytes[self.pos] != b'>' {
                    return Err(format!("expected '>' closing </{}>", close_tag));
                }
                self.pos += 1;
                if close_tag != tag {
                    return Err(format!("mismatched closing tag </{}> for <{}>", close_tag, tag));
                }
                return Ok(XmlElement {
                    tag,
                    attrs,
                    children,
                });
            }
            let child = self.parse_element(depth + 1)?;
            children.push(child);
        }
    }
}

fn unescape_xml(s: &str) -> String {
    if !s.contains('&') {
        return s.to_string();
    }
    s.replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_parse_manifest_xml() {
        let xml = r#"<?xml version="1.0" encoding="utf-8"?>
        <manifest xmlns:android="http://schemas.android.com/apk/res/android">
            <!-- comment -->
            <application android:name=".NosihApp">
                <activity android:name=".ui.MainActivity" android:exported="true">
                    <intent-filter>
                        <action android:name="android.intent.action.MAIN" />
                        <category android:name="android.intent.category.LAUNCHER" />
                    </intent-filter>
                </activity>
            </application>
        </manifest>"#;
        let root = parse_xml(xml).unwrap();
        assert_eq!(root.tag, "manifest");
        let app = root.find_child("application").unwrap();
        assert_eq!(app.attr("android:name"), Some(".NosihApp"));
        let act = app.find_child("activity").unwrap();
        assert_eq!(act.attr("android:name"), Some(".ui.MainActivity"));
        let deep = "<a>".repeat(300) + &"</a>".repeat(300);
        assert!(parse_xml(&deep).is_err());
    }
}
