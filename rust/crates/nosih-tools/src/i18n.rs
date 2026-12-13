//! Multi-threaded Android i18n XML validator (port of `tools/i18n/translations.py check`).
//!
//! Validates all `strings*.xml` files across all locales using `std::thread::scope`:
//! - Well-formed XML (strict tag stack, attributes, entities, comments, CDATA, `<resources>` root)
//! - No stray non-whitespace text directly under `<resources>`
//! - Duplicate resource keys, `<plurals>` quantity checks (`other` required), non-empty collections
//! - Missing / extra translatable keys relative to default `values/`
//! - `string-array` item count parity
//! - Format-specifier count parity (`%s`, `%d`, `%1$s`, etc., ignoring `%%` and `%n`)
//! - Stale pre-rebrand leak checks (`OpenPhoneUse`, `com.phoneuse`)

use std::collections::{BTreeMap, BTreeSet};
use std::fs;
use std::path::{Path, PathBuf};
use std::thread;
use std::time::Instant;

use crate::json::{JsonObjectBuilder, JsonValue};

const QUANTITIES: [&str; 6] = ["zero", "one", "two", "few", "many", "other"];
const DEFAULT_STALE_BRANDS: [&str; 2] = ["openphoneuse", "com.phoneuse"];

#[derive(Debug, Clone, PartialEq, Eq, PartialOrd, Ord)]
pub struct ResourceKey {
    pub kind: String,
    pub name: String,
}

#[derive(Debug, Clone)]
pub struct Resource {
    pub source: String,
    pub translatable: bool,
    pub items: BTreeMap<String, String>,
}

pub type Catalog = BTreeMap<ResourceKey, Resource>;

#[derive(Debug, Clone)]
pub struct ModuleReport {
    pub module_path: String,
    pub languages: usize,
    pub xml_files: usize,
    pub translatable_resources: usize,
    pub total_base_resources: usize,
    pub missing_keys: usize,
    pub extra_keys: usize,
    pub placeholder_mismatches: usize,
    pub brand_leaks: usize,
    pub xml_errors: usize,
    pub issues: Vec<String>,
}

#[derive(Debug, Clone)]
pub struct I18nReport {
    pub ok: bool,
    pub modules: Vec<ModuleReport>,
    pub total_languages: usize,
    pub total_xml_files: usize,
    pub total_translatable_resources: usize,
    pub total_issues: usize,
    pub elapsed_ms: u128,
}

impl I18nReport {
    pub fn to_json(&self) -> JsonValue {
        let modules_json: Vec<JsonValue> = self
            .modules
            .iter()
            .map(|m| {
                let issues_json = m
                    .issues
                    .iter()
                    .map(|s| JsonValue::Str(s.clone()))
                    .collect();
                JsonObjectBuilder::new()
                    .str_field("resDir", &m.module_path)
                    .int_field("languages", m.languages as i64)
                    .int_field("xmlFiles", m.xml_files as i64)
                    .int_field("translatableResources", m.translatable_resources as i64)
                    .int_field("totalBaseResources", m.total_base_resources as i64)
                    .int_field("missingKeys", m.missing_keys as i64)
                    .int_field("extraKeys", m.extra_keys as i64)
                    .int_field("placeholderMismatches", m.placeholder_mismatches as i64)
                    .int_field("brandLeaks", m.brand_leaks as i64)
                    .int_field("xmlErrors", m.xml_errors as i64)
                    .field("issues", JsonValue::Array(issues_json))
                    .build()
            })
            .collect();

        JsonObjectBuilder::new()
            .bool_field("ok", self.ok)
            .int_field("totalXmlFiles", self.total_xml_files as i64)
            .int_field(
                "totalTranslatableResources",
                self.total_translatable_resources as i64,
            )
            .int_field("totalIssues", self.total_issues as i64)
            .int_field("elapsedMs", self.elapsed_ms as i64)
            .field("modules", JsonValue::Array(modules_json))
            .build()
    }
}

/// Check if a directory name matches Android's language values pattern:
/// `values-(?:[a-z]{2,3}(?:-r[A-Z]{2})?|b\+[A-Za-z0-9]+(?:\+[A-Za-z0-9]+)*)`
pub fn is_language_directory(name: &str) -> bool {
    let rest = match name.strip_prefix("values-") {
        Some(r) => r,
        None => return false,
    };
    if let Some(bcp) = rest.strip_prefix("b+") {
        if bcp.is_empty() {
            return false;
        }
        return bcp
            .split('+')
            .all(|seg| !seg.is_empty() && seg.bytes().all(|b| b.is_ascii_alphanumeric()));
    }
    if let Some((lang, region)) = rest.split_once("-r") {
        let lang_ok =
            (2..=3).contains(&lang.len()) && lang.bytes().all(|b| b.is_ascii_lowercase());
        let reg_ok = region.len() == 2 && region.bytes().all(|b| b.is_ascii_uppercase());
        lang_ok && reg_ok
    } else {
        (2..=3).contains(&rest.len()) && rest.bytes().all(|b| b.is_ascii_lowercase())
    }
}

/// Count Java/Android `Formatter` substitution placeholders in `text`,
/// matching `tools/i18n/translations.py`'s `FORMAT_ARGUMENT` regex:
/// `%%|%(?![%n])(?:\d+\$)?[-#+ 0,(<]*\d*(?:\.\d+)?(?:[tT])?[bBhHsScCdoxXeEfFgGaA]`
pub fn placeholder_count(text: &str) -> usize {
    let bytes = text.as_bytes();
    let len = bytes.len();
    let mut i = 0;
    let mut count = 0;
    while i < len {
        if bytes[i] != b'%' {
            i += 1;
            continue;
        }
        if i + 1 >= len {
            break;
        }
        let next = bytes[i + 1];
        if next == b'%' {
            // Escaped literal percent; skip both bytes.
            i += 2;
            continue;
        }
        if next == b'n' {
            // Line separator %n is not an argument substitution.
            i += 1;
            continue;
        }
        if let Some(end) = match_format_arg(bytes, i + 1) {
            count += 1;
            i = end;
        } else {
            i += 1;
        }
    }
    count
}

fn match_format_arg(bytes: &[u8], start: usize) -> Option<usize> {
    let len = bytes.len();
    let mut i = start;

    // Optional argument index: \d+\$
    let arg_start = i;
    while i < len && bytes[i].is_ascii_digit() {
        i += 1;
    }
    if i > arg_start && i < len && bytes[i] == b'$' {
        i += 1;
    } else {
        i = arg_start;
    }

    // Optional flags: [-#+ 0,(<]*
    while i < len
        && matches!(
            bytes[i],
            b'-' | b'#' | b'+' | b' ' | b'0' | b',' | b'(' | b'<'
        )
    {
        i += 1;
    }

    // Optional width: \d*
    while i < len && bytes[i].is_ascii_digit() {
        i += 1;
    }

    // Optional precision: \.\d+
    if i < len && bytes[i] == b'.' {
        let p_start = i + 1;
        let mut j = p_start;
        while j < len && bytes[j].is_ascii_digit() {
            j += 1;
        }
        if j > p_start {
            i = j;
        } else {
            return None;
        }
    }

    // Optional date/time prefix [tT]
    if i < len && (bytes[i] == b't' || bytes[i] == b'T') {
        i += 1;
    }

    // Required conversion char: [bBhHsScCdoxXeEfFgGaA]
    if i < len
        && matches!(
            bytes[i],
            b'b' | b'B'
                | b'h'
                | b'H'
                | b's'
                | b'S'
                | b'c'
                | b'C'
                | b'd'
                | b'o'
                | b'x'
                | b'X'
                | b'e'
                | b'E'
                | b'f'
                | b'F'
                | b'g'
                | b'G'
                | b'a'
                | b'A'
        )
    {
        Some(i + 1)
    } else {
        None
    }
}

/// Pure-std strict XML AST for Android string resource files (and manifests).
#[derive(Debug, Clone)]
pub struct XmlElement {
    pub tag: String,
    pub attrs: Vec<(String, String)>,
    pub children: Vec<XmlNode>,
}

#[derive(Debug, Clone)]
pub enum XmlNode {
    Element(XmlElement),
    Text(String),
    Comment(String),
}

impl XmlElement {
    pub fn attr(&self, name: &str) -> Option<&str> {
        for (k, v) in &self.attrs {
            if k == name {
                return Some(v.as_str());
            }
        }
        None
    }

    /// Reconstruct inner XML/text content for placeholder counting & brand checking.
    pub fn inner_content(&self) -> String {
        let mut out = String::new();
        for child in &self.children {
            match child {
                XmlNode::Text(t) => out.push_str(t),
                XmlNode::Element(el) => {
                    out.push('<');
                    out.push_str(&el.tag);
                    for (k, v) in &el.attrs {
                        out.push(' ');
                        out.push_str(k);
                        out.push_str("=\"");
                        out.push_str(v);
                        out.push('"');
                    }
                    if el.children.is_empty() {
                        out.push_str("/>");
                    } else {
                        out.push('>');
                        out.push_str(&el.inner_content());
                        out.push_str("</");
                        out.push_str(&el.tag);
                        out.push('>');
                    }
                }
                XmlNode::Comment(_) => {}
            }
        }
        out
    }
}

/// Parse a well-formed XML document into its root `XmlElement`.
pub fn parse_xml(input: &str) -> Result<XmlElement, String> {
    let mut parser = XmlParser::new(input);
    parser.parse_document()
}

struct XmlParser<'a> {
    src: &'a str,
    bytes: &'a [u8],
    pos: usize,
    line: usize,
}

impl<'a> XmlParser<'a> {
    fn new(input: &'a str) -> Self {
        let stripped = input.strip_prefix('\u{FEFF}').unwrap_or(input);
        Self {
            src: stripped,
            bytes: stripped.as_bytes(),
            pos: 0,
            line: 1,
        }
    }

    fn rest(&self) -> &'a str {
        &self.src[self.pos..]
    }

    fn advance(&mut self, n: usize) {
        for &b in &self.bytes[self.pos..self.pos + n] {
            if b == b'\n' {
                self.line += 1;
            }
        }
        self.pos += n;
    }

    fn skip_ws(&mut self) {
        while self.pos < self.bytes.len() {
            match self.bytes[self.pos] {
                b' ' | b'\t' | b'\r' | b'\n' => self.advance(1),
                _ => break,
            }
        }
    }

    fn parse_document(&mut self) -> Result<XmlElement, String> {
        self.skip_prolog()?;
        if self.pos >= self.bytes.len() || self.bytes[self.pos] != b'<' {
            return Err(format!("line {}: expected root XML element", self.line));
        }
        let root = self.parse_element(0)?;
        self.skip_prolog()?;
        if self.pos < self.bytes.len() {
            return Err(format!(
                "line {}: unexpected trailing content after root element",
                self.line
            ));
        }
        Ok(root)
    }

    fn skip_prolog(&mut self) -> Result<(), String> {
        loop {
            self.skip_ws();
            if self.rest().starts_with("<?") {
                self.skip_pi()?;
            } else if self.rest().starts_with("<!--") {
                let _ = self.parse_comment()?;
            } else if self.rest().starts_with("<!DOCTYPE") {
                // Skip simple DOCTYPE declaration if present
                let end = self
                    .rest()
                    .find('>')
                    .ok_or_else(|| format!("line {}: unterminated DOCTYPE", self.line))?;
                self.advance(end + 1);
            } else {
                break;
            }
        }
        Ok(())
    }

    fn skip_pi(&mut self) -> Result<(), String> {
        let end = self
            .rest()
            .find("?>")
            .ok_or_else(|| format!("line {}: unterminated processing instruction", self.line))?;
        self.advance(end + 2);
        Ok(())
    }

    fn parse_comment(&mut self) -> Result<String, String> {
        self.advance(4); // "<!--"
        let end = self
            .rest()
            .find("-->")
            .ok_or_else(|| format!("line {}: unterminated XML comment", self.line))?;
        let body = &self.rest()[..end];
        if body.contains("--") {
            return Err(format!(
                "line {}: '--' is not allowed inside XML comment",
                self.line
            ));
        }
        let text = body.to_string();
        self.advance(end + 3);
        Ok(text)
    }

    fn parse_cdata(&mut self) -> Result<String, String> {
        self.advance(9); // "<![CDATA["
        let end = self
            .rest()
            .find("]]>")
            .ok_or_else(|| format!("line {}: unterminated CDATA section", self.line))?;
        let text = self.rest()[..end].to_string();
        self.advance(end + 3);
        Ok(text)
    }

    fn parse_name(&mut self) -> Result<String, String> {
        let start = self.pos;
        while self.pos < self.bytes.len() {
            let b = self.bytes[self.pos];
            let valid = if self.pos == start {
                b.is_ascii_alphabetic() || b == b'_' || b == b':' || b >= 0x80
            } else {
                b.is_ascii_alphanumeric()
                    || b == b'_'
                    || b == b':'
                    || b == b'-'
                    || b == b'.'
                    || b >= 0x80
            };
            if valid {
                self.pos += 1;
            } else {
                break;
            }
        }
        if self.pos == start {
            return Err(format!("line {}: expected XML name", self.line));
        }
        Ok(self.src[start..self.pos].to_string())
    }

    fn parse_element(&mut self, depth: usize) -> Result<XmlElement, String> {
        const MAX_XML_DEPTH: usize = 256;
        if depth > MAX_XML_DEPTH {
            return Err(format!("line {}: maximum XML nesting depth exceeded", self.line));
        }
        if !self.rest().starts_with('<') {
            return Err(format!("line {}: expected '<'", self.line));
        }
        self.advance(1);
        let tag = self.parse_name()?;
        let mut attrs = Vec::new();
        let mut seen_attrs = BTreeSet::new();

        loop {
            let before_ws = self.pos;
            self.skip_ws();
            if self.rest().starts_with("/>") {
                self.advance(2);
                return Ok(XmlElement {
                    tag,
                    attrs,
                    children: Vec::new(),
                });
            }
            if self.rest().starts_with('>') {
                self.advance(1);
                break;
            }
            if self.pos == before_ws {
                return Err(format!(
                    "line {}: expected whitespace between attributes in <{}>",
                    self.line, tag
                ));
            }
            let attr_name = self.parse_name()?;
            if !seen_attrs.insert(attr_name.clone()) {
                return Err(format!(
                    "line {}: duplicate attribute '{}' on <{}>",
                    self.line, attr_name, tag
                ));
            }
            self.skip_ws();
            if !self.rest().starts_with('=') {
                return Err(format!(
                    "line {}: expected '=' after attribute '{}'",
                    self.line, attr_name
                ));
            }
            self.advance(1);
            self.skip_ws();
            let val = self.parse_attr_value()?;
            attrs.push((attr_name, val));
        }

        let mut children = Vec::new();
        loop {
            if self.pos >= self.bytes.len() {
                return Err(format!(
                    "line {}: unclosed element <{}>",
                    self.line, tag
                ));
            }
            if self.rest().starts_with("</") {
                self.advance(2);
                let close_tag = self.parse_name()?;
                self.skip_ws();
                if !self.rest().starts_with('>') {
                    return Err(format!(
                        "line {}: expected '>' in closing tag </{}>",
                        self.line, close_tag
                    ));
                }
                self.advance(1);
                if close_tag != tag {
                    return Err(format!(
                        "line {}: mismatched closing tag </{}> for <{}>",
                        self.line, close_tag, tag
                    ));
                }
                return Ok(XmlElement {
                    tag,
                    attrs,
                    children,
                });
            } else if self.rest().starts_with("<!--") {
                let c = self.parse_comment()?;
                children.push(XmlNode::Comment(c));
            } else if self.rest().starts_with("<![CDATA[") {
                let cdata = self.parse_cdata()?;
                children.push(XmlNode::Text(cdata));
            } else if self.rest().starts_with("<?") {
                self.skip_pi()?;
            } else if self.rest().starts_with('<') {
                let child = self.parse_element(depth + 1)?;
                children.push(XmlNode::Element(child));
            } else {
                let text = self.parse_text()?;
                if !text.is_empty() {
                    children.push(XmlNode::Text(text));
                }
            }
        }
    }

    fn parse_attr_value(&mut self) -> Result<String, String> {
        let quote = match self.bytes.get(self.pos).copied() {
            Some(b'"') => b'"',
            Some(b'\'') => b'\'',
            _ => {
                return Err(format!(
                    "line {}: expected quote around attribute value",
                    self.line
                ))
            }
        };
        self.advance(1);
        let mut out = String::new();
        while self.pos < self.bytes.len() {
            let b = self.bytes[self.pos];
            if b == quote {
                self.advance(1);
                return Ok(out);
            }
            if b == b'<' {
                return Err(format!(
                    "line {}: '<' is not allowed inside attribute value",
                    self.line
                ));
            }
            if b == b'&' {
                let decoded = self.parse_entity()?;
                out.push_str(&decoded);
            } else if b < 0x80 {
                self.advance(1);
                out.push(b as char);
            } else {
                let ch = self
                    .rest()
                    .chars()
                    .next()
                    .ok_or_else(|| format!("line {}: unexpected EOF", self.line))?;
                self.pos += ch.len_utf8();
                out.push(ch);
            }
        }
        Err(format!("line {}: unterminated attribute value", self.line))
    }

    fn parse_text(&mut self) -> Result<String, String> {
        let mut out = String::new();
        while self.pos < self.bytes.len() {
            let b = self.bytes[self.pos];
            if b == b'<' {
                break;
            }
            if b == b'&' {
                let decoded = self.parse_entity()?;
                out.push_str(&decoded);
            } else if b == b']' && self.rest().starts_with("]]>") {
                return Err(format!(
                    "line {}: ']]>' is not allowed in XML text content",
                    self.line
                ));
            } else if b < 0x80 {
                self.advance(1);
                out.push(b as char);
            } else {
                let ch = self
                    .rest()
                    .chars()
                    .next()
                    .ok_or_else(|| format!("line {}: unexpected EOF", self.line))?;
                self.pos += ch.len_utf8();
                out.push(ch);
            }
        }
        Ok(out)
    }

    fn parse_entity(&mut self) -> Result<String, String> {
        self.advance(1); // '&'
        let end = self
            .rest()
            .find(';')
            .ok_or_else(|| format!("line {}: unterminated XML entity reference", self.line))?;
        let name = &self.rest()[..end];
        if name.is_empty() || name.contains('<') || name.contains('&') || name.contains(' ') {
            return Err(format!(
                "line {}: invalid XML entity '&{};'",
                self.line, name
            ));
        }
        let decoded = match name {
            "amp" => "&".to_string(),
            "lt" => "<".to_string(),
            "gt" => ">".to_string(),
            "quot" => "\"".to_string(),
            "apos" => "'".to_string(),
            s if s.starts_with("#x") || s.starts_with("#X") => {
                let hex = &s[2..];
                let code = u32::from_str_radix(hex, 16).map_err(|_| {
                    format!("line {}: invalid hex character reference '&{};'", self.line, s)
                })?;
                let ch = char::from_u32(code).ok_or_else(|| {
                    format!("line {}: invalid unicode codepoint '&{};'", self.line, s)
                })?;
                ch.to_string()
            }
            s if s.starts_with('#') => {
                let dec = &s[1..];
                let code = dec.parse::<u32>().map_err(|_| {
                    format!(
                        "line {}: invalid decimal character reference '&{};'",
                        self.line, s
                    )
                })?;
                let ch = char::from_u32(code).ok_or_else(|| {
                    format!("line {}: invalid unicode codepoint '&{};'", self.line, s)
                })?;
                ch.to_string()
            }
            other => {
                return Err(format!(
                    "line {}: unknown XML entity '&{};'",
                    self.line, other
                ))
            }
        };
        self.advance(end + 1);
        Ok(decoded)
    }
}

fn read_locale_directory(
    directory: &Path,
    stale_brands: &[&str],
) -> Result<(Catalog, usize, Vec<String>), String> {
    let dir_name = directory
        .file_name()
        .and_then(|n| n.to_str())
        .unwrap_or("values");

    let mut files: Vec<PathBuf> = Vec::new();
    let entries = fs::read_dir(directory)
        .map_err(|e| format!("{}: cannot read directory: {}", directory.display(), e))?;
    for entry in entries {
        let entry = entry.map_err(|e| format!("{}: {}", directory.display(), e))?;
        let path = entry.path();
        if path.is_file() {
            if let Some(fname) = path.file_name().and_then(|n| n.to_str()) {
                if fname.starts_with("strings") && fname.ends_with(".xml") {
                    files.push(path);
                }
            }
        }
    }
    files.sort();

    let mut catalog: Catalog = BTreeMap::new();
    let mut brand_leaks: Vec<String> = Vec::new();
    let file_count = files.len();

    for path in &files {
        let fname = path
            .file_name()
            .and_then(|n| n.to_str())
            .unwrap_or("strings.xml");
        let text = fs::read_to_string(path)
            .map_err(|e| format!("{}: cannot read file: {}", path.display(), e))?;
        let root = parse_xml(&text).map_err(|e| format!("{}: {}", path.display(), e))?;
        if root.tag != "resources" {
            return Err(format!(
                "{}: expected a <resources> root, got <{}>",
                path.display(),
                root.tag
            ));
        }

        for child in &root.children {
            match child {
                XmlNode::Text(t) => {
                    let trimmed = t.trim();
                    if !trimmed.is_empty() {
                        let snippet: String = trimmed.chars().take(60).collect();
                        return Err(format!(
                            "{}: stray text outside any resource: {:?}",
                            path.display(),
                            snippet
                        ));
                    }
                }
                XmlNode::Comment(_) => {}
                XmlNode::Element(el) => {
                    let kind = el.tag.as_str();
                    if kind != "string" && kind != "plurals" && kind != "string-array" {
                        continue;
                    }
                    let name = match el.attr("name") {
                        Some(n) if !n.is_empty() => n.to_string(),
                        _ => {
                            return Err(format!(
                                "{}: <{}> has no name",
                                path.display(),
                                kind
                            ))
                        }
                    };
                    let key = ResourceKey {
                        kind: kind.to_string(),
                        name: name.clone(),
                    };
                    if let Some(existing) = catalog.get(&key) {
                        return Err(format!(
                            "{}: duplicate {}/{} (first defined in {})",
                            path.display(),
                            kind,
                            name,
                            existing.source
                        ));
                    }

                    let mut items: BTreeMap<String, String> = BTreeMap::new();
                    if kind == "string" {
                        items.insert(String::new(), el.inner_content());
                    } else {
                        let mut idx = 0usize;
                        for sub in &el.children {
                            if let XmlNode::Element(item_el) = sub {
                                if item_el.tag != "item" {
                                    continue;
                                }
                                let label = if kind == "plurals" {
                                    let q = item_el.attr("quantity").unwrap_or("");
                                    if !QUANTITIES.contains(&q) {
                                        return Err(format!(
                                            "{}: {}/{} has an invalid or missing quantity '{}'",
                                            path.display(),
                                            kind,
                                            name,
                                            q
                                        ));
                                    }
                                    q.to_string()
                                } else {
                                    let l = idx.to_string();
                                    idx += 1;
                                    l
                                };
                                if items.contains_key(&label) {
                                    return Err(format!(
                                        "{}: duplicate {}/{}/{}",
                                        path.display(),
                                        kind,
                                        name,
                                        label
                                    ));
                                }
                                items.insert(label, item_el.inner_content());
                            }
                        }
                        if items.is_empty() {
                            return Err(format!(
                                "{}: {}/{} has no items",
                                path.display(),
                                kind,
                                name
                            ));
                        }
                        if kind == "plurals" && !items.contains_key("other") {
                            return Err(format!(
                                "{}: plurals/{} requires an 'other' item",
                                path.display(),
                                name
                            ));
                        }
                    }

                    // Check for stale pre-rebrand identifiers in every string item.
                    for (label, val) in &items {
                        let lower = val.to_lowercase();
                        for brand in stale_brands {
                            if lower.contains(brand) {
                                let suffix = if label.is_empty() {
                                    String::new()
                                } else {
                                    format!("/{}", label)
                                };
                                brand_leaks.push(format!(
                                    "{}: stale brand '{}' in {}/{}{}",
                                    dir_name, brand, kind, name, suffix
                                ));
                            }
                        }
                    }

                    let translatable = el.attr("translatable") != Some("false");
                    catalog.insert(
                        key,
                        Resource {
                            source: format!("{}/{}", dir_name, fname),
                            translatable,
                            items,
                        },
                    );
                }
            }
        }
    }

    Ok((catalog, file_count, brand_leaks))
}

fn dir_has_strings_xml(dir: &Path) -> bool {
    if let Ok(rd) = fs::read_dir(dir) {
        for entry in rd.flatten() {
            let p = entry.path();
            if p.is_file() {
                if let Some(name) = p.file_name().and_then(|n| n.to_str()) {
                    if name.starts_with("strings") && name.ends_with(".xml") {
                        return true;
                    }
                }
            }
        }
    }
    false
}

/// Validate a single Android `res/` directory using multi-threaded `std::thread::scope`.
pub fn check_res_dir(res_dir: &Path) -> ModuleReport {
    check_res_dir_with_brands(res_dir, &DEFAULT_STALE_BRANDS)
}

pub fn check_res_dir_with_brands(res_dir: &Path, stale_brands: &[&str]) -> ModuleReport {
    let mut issues = Vec::new();
    let values_dir = res_dir.join("values");
    if !values_dir.is_dir() {
        issues.push(format!("{}: missing values/ directory", res_dir.display()));
        return ModuleReport {
            module_path: res_dir.display().to_string(),
            languages: 0,
            xml_files: 0,
            translatable_resources: 0,
            total_base_resources: 0,
            missing_keys: 0,
            extra_keys: 0,
            placeholder_mismatches: 0,
            brand_leaks: 0,
            xml_errors: 1,
            issues,
        };
    }

    let mut locale_dirs: Vec<(String, PathBuf)> = Vec::new();
    locale_dirs.push(("values".to_string(), values_dir));

    if let Ok(rd) = fs::read_dir(res_dir) {
        let mut extra_dirs: Vec<(String, PathBuf)> = Vec::new();
        for entry in rd.flatten() {
            let path = entry.path();
            if path.is_dir() {
                if let Some(name) = path.file_name().and_then(|n| n.to_str()) {
                    if is_language_directory(name) && dir_has_strings_xml(&path) {
                        extra_dirs.push((name.to_string(), path));
                    }
                }
            }
        }
        extra_dirs.sort_by(|(a, _), (b, _)| {
            let rank = |s: &str| match s {
                "values-zh" => 0u8,
                "values-b+zh+Hant" => 1u8,
                _ => 2u8,
            };
            rank(a).cmp(&rank(b)).then_with(|| a.cmp(b))
        });
        locale_dirs.extend(extra_dirs);
    }

    // Parse all locale directories concurrently using std::thread::scope (Rust 1.63+).
    let parsed_results: Vec<(String, Result<(Catalog, usize, Vec<String>), String>)> =
        thread::scope(|scope| {
            let mut handles = Vec::with_capacity(locale_dirs.len());
            for (name, dir) in &locale_dirs {
                let handle = scope.spawn(move || {
                    let res = read_locale_directory(dir, stale_brands);
                    (name.clone(), res)
                });
                handles.push(handle);
            }
            handles
                .into_iter()
                .map(|h| h.join().expect("i18n worker thread panicked"))
                .collect()
        });

    let mut catalogs: Vec<(String, Catalog)> = Vec::new();
    let mut xml_files = 0usize;
    let mut xml_errors = 0usize;
    let mut brand_leaks = 0usize;

    for (folder, outcome) in parsed_results {
        match outcome {
            Ok((cat, count, leaks)) => {
                xml_files += count;
                brand_leaks += leaks.len();
                issues.extend(leaks);
                catalogs.push((folder, cat));
            }
            Err(err) => {
                xml_errors += 1;
                issues.push(err);
            }
        }
    }

    let base = match catalogs.iter().find(|(f, _)| f == "values") {
        Some((_, cat)) if !cat.is_empty() => cat,
        _ => {
            if xml_errors == 0 {
                xml_errors += 1;
                issues.push(format!(
                    "{}: no string resources found in values/",
                    res_dir.display()
                ));
            }
            return ModuleReport {
                module_path: res_dir.display().to_string(),
                languages: catalogs.len(),
                xml_files,
                translatable_resources: 0,
                total_base_resources: 0,
                missing_keys: 0,
                extra_keys: 0,
                placeholder_mismatches: 0,
                brand_leaks,
                xml_errors,
                issues,
            };
        }
    };

    let expected: BTreeSet<&ResourceKey> = base
        .iter()
        .filter(|(_, res)| res.translatable)
        .map(|(k, _)| k)
        .collect();

    let mut missing_keys = 0usize;
    let mut extra_keys = 0usize;
    let mut placeholder_mismatches = 0usize;

    for (folder, translated) in &catalogs {
        if folder == "values" {
            continue;
        }
        for key in &expected {
            if !translated.contains_key(*key) {
                missing_keys += 1;
                issues.push(format!("{}: missing {}/{}", folder, key.kind, key.name));
            }
        }
        for key in translated.keys() {
            if !expected.contains(key) {
                extra_keys += 1;
                issues.push(format!("{}: extra {}/{}", folder, key.kind, key.name));
            }
        }
        for key in &expected {
            let actual_res = match translated.get(*key) {
                Some(r) => r,
                None => continue,
            };
            let ref_res = &base[*key];
            if key.kind == "string-array" && ref_res.items.len() != actual_res.items.len() {
                placeholder_mismatches += 1;
                issues.push(format!(
                    "{}: item count string-array/{}: default={}, translation={}",
                    folder,
                    key.name,
                    ref_res.items.len(),
                    actual_res.items.len()
                ));
            }
            let labels: Vec<&str> = if key.kind == "plurals" {
                vec!["other"]
            } else {
                ref_res
                    .items
                    .keys()
                    .filter(|k| actual_res.items.contains_key(*k))
                    .map(|k| k.as_str())
                    .collect()
            };
            for label in labels {
                let ref_val = match ref_res.items.get(label) {
                    Some(v) => v,
                    None => continue,
                };
                let act_val = match actual_res.items.get(label) {
                    Some(v) => v,
                    None => continue,
                };
                let exp_c = placeholder_count(ref_val);
                let act_c = placeholder_count(act_val);
                if exp_c != act_c {
                    placeholder_mismatches += 1;
                    let item_suffix = if label.is_empty() {
                        String::new()
                    } else {
                        format!("/{}", label)
                    };
                    issues.push(format!(
                        "{}: placeholder count {}/{}{}: default={}, translation={}",
                        folder, key.kind, key.name, item_suffix, exp_c, act_c
                    ));
                }
            }
        }
    }

    ModuleReport {
        module_path: res_dir.display().to_string(),
        languages: catalogs.len(),
        xml_files,
        translatable_resources: expected.len(),
        total_base_resources: base.len(),
        missing_keys,
        extra_keys,
        placeholder_mismatches,
        brand_leaks,
        xml_errors,
        issues,
    }
}

/// Run `i18n-check` against a NOSIH repository (validating `nosih-engine/src/main/res`
/// and `app/src/main/res` when present) or a specific `--res-dir`.
pub fn run_check(repo: &Path, explicit_res_dir: Option<&Path>) -> I18nReport {
    let start = Instant::now();
    let targets: Vec<PathBuf> = if let Some(dir) = explicit_res_dir {
        vec![dir.to_path_buf()]
    } else {
        let mut dirs = Vec::new();
        let engine_res = repo.join("nosih-engine").join("src").join("main").join("res");
        if engine_res.is_dir() {
            dirs.push(engine_res.clone());
        }
        let app_res = repo.join("app").join("src").join("main").join("res");
        if app_res.is_dir() && dir_has_strings_xml(&app_res.join("values")) {
            dirs.push(app_res);
        }
        if dirs.is_empty() {
            dirs.push(engine_res);
        }
        dirs
    };

    let modules: Vec<ModuleReport> = targets.iter().map(|d| check_res_dir(d)).collect();
    let total_languages = modules.iter().map(|m| m.languages).max().unwrap_or(0);
    let total_xml_files: usize = modules.iter().map(|m| m.xml_files).sum();
    let total_translatable_resources: usize =
        modules.iter().map(|m| m.translatable_resources).sum();
    let total_issues: usize = modules.iter().map(|m| m.issues.len()).sum();

    I18nReport {
        ok: total_issues == 0,
        modules,
        total_languages,
        total_xml_files,
        total_translatable_resources,
        total_issues,
        elapsed_ms: start.elapsed().as_millis(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::sync::atomic::{AtomicU64, Ordering};

    static COUNTER: AtomicU64 = AtomicU64::new(0);

    fn temp_dir(prefix: &str) -> PathBuf {
        let n = COUNTER.fetch_add(1, Ordering::Relaxed);
        let dir = std::env::temp_dir().join(format!(
            "nosih-i18n-{}-{}-{}",
            prefix,
            std::process::id(),
            n
        ));
        let _ = fs::remove_dir_all(&dir);
        fs::create_dir_all(&dir).unwrap();
        dir
    }

    #[test]
    fn language_directory_matching() {
        assert!(is_language_directory("values-zh"));
        assert!(is_language_directory("values-en-rUS"));
        assert!(is_language_directory("values-b+zh+Hant"));
        assert!(is_language_directory("values-in"));
        assert!(!is_language_directory("values"));
        assert!(!is_language_directory("values-night"));
        assert!(!is_language_directory("values-v26"));
        assert!(!is_language_directory("values-sw600dp"));
    }

    #[test]
    fn format_placeholder_counting() {
        assert_eq!(placeholder_count("Hello %s!"), 1);
        assert_eq!(placeholder_count("%1$s sent %2$d files (100%%)"), 2);
        assert_eq!(placeholder_count("100%% done %n next line"), 0);
        assert_eq!(placeholder_count("%.2f ms at %1$tH:%1$td"), 3);
        assert_eq!(placeholder_count("No placeholders here"), 0);
    }

    #[test]
    fn detects_missing_extra_placeholder_and_brand_leak() {
        let root = temp_dir("checks");
        let en = root.join("values");
        let es = root.join("values-es");
        fs::create_dir_all(&en).unwrap();
        fs::create_dir_all(&es).unwrap();

        fs::write(
            en.join("strings.xml"),
            r#"<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name" translatable="false">NOSIH</string>
    <string name="greet">Hello %1$s (%2$d)</string>
    <string name="only_en">English only</string>
    <plurals name="items">
        <item quantity="one">%d item</item>
        <item quantity="other">%d items</item>
    </plurals>
</resources>"#,
        )
        .unwrap();

        fs::write(
            es.join("strings.xml"),
            r#"<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="greet">Hola %1$s de OpenPhoneUse</string>
    <string name="extra_key">Extra</string>
    <plurals name="items">
        <item quantity="other">%d elementos</item>
    </plurals>
</resources>"#,
        )
        .unwrap();

        let report = check_res_dir(&root);
        assert_eq!(report.languages, 2);
        assert_eq!(report.xml_files, 2);
        assert_eq!(report.translatable_resources, 3);
        assert_eq!(report.missing_keys, 1);
        assert_eq!(report.extra_keys, 1);
        assert_eq!(report.placeholder_mismatches, 1);
        assert_eq!(report.brand_leaks, 1);
        assert_eq!(report.xml_errors, 0);
        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn rejects_malformed_xml_and_stray_text() {
        assert!(parse_xml("<resources><string name=\"a\">unclosed</resources>").is_err());
        assert!(parse_xml("<resources><!-- bad -- comment --></resources>").is_err());
        let deep = "<a>".repeat(300) + &"</a>".repeat(300);
        assert!(parse_xml(&deep).is_err());
        let root = temp_dir("stray");
        let en = root.join("values");
        fs::create_dir_all(&en).unwrap();
        fs::write(
            en.join("strings.xml"),
            "<resources>stray junk<string name=\"a\">ok</string></resources>",
        )
        .unwrap();
        let report = check_res_dir(&root);
        assert_eq!(report.xml_errors, 1);
        let _ = fs::remove_dir_all(&root);
    }
}
