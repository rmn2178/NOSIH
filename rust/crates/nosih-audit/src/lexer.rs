use std::collections::HashSet;

#[inline]
fn is_ident_start(b: u8) -> bool {
    b.is_ascii_alphabetic() || b == b'_'
}

#[inline]
fn is_ident_cont(b: u8) -> bool {
    b.is_ascii_alphanumeric() || b == b'_'
}

#[inline]
fn utf8_char_len(first_byte: u8) -> usize {
    if first_byte < 0x80 {
        1
    } else if first_byte < 0xE0 {
        2
    } else if first_byte < 0xF0 {
        3
    } else {
        4
    }
}

/// Strips `//` and `/* ... */` (nested for Kotlin) comments while preserving string/char literals
/// and line count. Byte-level implementation is 100% UTF-8 safe since all delimiters are ASCII.
pub fn strip_comments_preserving_strings(s: &str, is_kt: bool) -> String {
    let bytes = s.as_bytes();
    let n = bytes.len();
    let mut out = Vec::with_capacity(n);
    let mut i = 0;

    while i < n {
        if i + 1 < n && bytes[i] == b'/' && bytes[i + 1] == b'/' {
            while i < n && bytes[i] != b'\n' {
                i += 1;
            }
            continue;
        }
        if i + 1 < n && bytes[i] == b'/' && bytes[i + 1] == b'*' {
            let mut depth = 1usize;
            i += 2;
            while i < n && depth > 0 {
                if bytes[i] == b'\n' {
                    out.push(b'\n');
                    i += 1;
                } else if is_kt && i + 1 < n && bytes[i] == b'/' && bytes[i + 1] == b'*' {
                    depth += 1;
                    i += 2;
                } else if i + 1 < n && bytes[i] == b'*' && bytes[i + 1] == b'/' {
                    depth -= 1;
                    i += 2;
                } else {
                    i += 1;
                }
            }
            continue;
        }
        if is_kt && i + 2 < n && bytes[i] == b'"' && bytes[i + 1] == b'"' && bytes[i + 2] == b'"' {
            out.extend_from_slice(b"\"\"\"");
            i += 3;
            while i < n {
                if i + 2 < n && bytes[i] == b'"' && bytes[i + 1] == b'"' && bytes[i + 2] == b'"' {
                    out.extend_from_slice(b"\"\"\"");
                    i += 3;
                    break;
                }
                out.push(bytes[i]);
                i += 1;
            }
            continue;
        }
        if bytes[i] == b'"' {
            out.push(b'"');
            i += 1;
            while i < n {
                if bytes[i] == b'\\' {
                    out.push(b'\\');
                    i += 1;
                    if i < n {
                        let clen = utf8_char_len(bytes[i]).min(n - i);
                        out.extend_from_slice(&bytes[i..i + clen]);
                        i += clen;
                    }
                    continue;
                }
                out.push(bytes[i]);
                if bytes[i] == b'"' {
                    i += 1;
                    break;
                }
                i += 1;
            }
            continue;
        }
        if bytes[i] == b'\'' {
            out.push(b'\'');
            i += 1;
            while i < n {
                if bytes[i] == b'\\' {
                    out.push(b'\\');
                    i += 1;
                    if i < n {
                        let clen = utf8_char_len(bytes[i]).min(n - i);
                        out.extend_from_slice(&bytes[i..i + clen]);
                        i += clen;
                    }
                    continue;
                }
                out.push(bytes[i]);
                if bytes[i] == b'\'' {
                    i += 1;
                    break;
                }
                i += 1;
            }
            continue;
        }
        out.push(bytes[i]);
        i += 1;
    }

    String::from_utf8(out).unwrap_or_else(|e| String::from_utf8_lossy(e.as_bytes()).into_owned())
}

/// Stateful Kotlin/Java lexer checking balanced `()`, `{}`, `[]` and zero illegal raw newlines
/// inside non-triple-quoted string literals. Returns any error messages found.
pub fn check_delimiters_and_strings(path: &str, txt: &str, is_kt: bool) -> Vec<String> {
    let bytes = txt.as_bytes();
    let n = bytes.len();
    let mut stack: Vec<(u8, usize)> = Vec::with_capacity(64);
    let mut errors: Vec<String> = Vec::new();
    let mut i = 0usize;
    let mut line = 1usize;

    while i < n {
        let c = bytes[i];
        if c == b'\n' {
            line += 1;
            i += 1;
            continue;
        }
        if i + 1 < n && c == b'/' && bytes[i + 1] == b'/' {
            while i < n && bytes[i] != b'\n' {
                i += 1;
            }
            continue;
        }
        if i + 1 < n && c == b'/' && bytes[i + 1] == b'*' {
            let mut depth = 1usize;
            i += 2;
            while i < n && depth > 0 {
                if bytes[i] == b'\n' {
                    line += 1;
                    i += 1;
                } else if is_kt && i + 1 < n && bytes[i] == b'/' && bytes[i + 1] == b'*' {
                    depth += 1;
                    i += 2;
                } else if i + 1 < n && bytes[i] == b'*' && bytes[i + 1] == b'/' {
                    depth -= 1;
                    i += 2;
                } else {
                    i += 1;
                }
            }
            continue;
        }
        if is_kt && i + 2 < n && c == b'"' && bytes[i + 1] == b'"' && bytes[i + 2] == b'"' {
            i += 3;
            while i < n {
                if bytes[i] == b'\n' {
                    line += 1;
                }
                if i + 2 < n && bytes[i] == b'"' && bytes[i + 1] == b'"' && bytes[i + 2] == b'"' {
                    i += 3;
                    while i < n && bytes[i] == b'"' {
                        i += 1;
                    }
                    break;
                }
                if i + 1 < n && bytes[i] == b'$' && bytes[i + 1] == b'{' {
                    i += 2;
                    let mut expr_depth = 1usize;
                    while i < n && expr_depth > 0 {
                        if bytes[i] == b'\n' {
                            line += 1;
                            i += 1;
                        } else if bytes[i] == b'"' {
                            i += 1;
                            while i < n {
                                if bytes[i] == b'\\' {
                                    i += 1;
                                    if i < n {
                                        i += utf8_char_len(bytes[i]).min(n - i);
                                    }
                                    continue;
                                }
                                if bytes[i] == b'"' {
                                    i += 1;
                                    break;
                                }
                                i += 1;
                            }
                        } else if bytes[i] == b'{' {
                            expr_depth += 1;
                            i += 1;
                        } else if bytes[i] == b'}' {
                            expr_depth -= 1;
                            i += 1;
                        } else {
                            i += 1;
                        }
                    }
                    continue;
                }
                i += 1;
            }
            continue;
        }
        if c == b'"' {
            let start_line = line;
            i += 1;
            while i < n {
                let ch = bytes[i];
                if ch == b'\\' {
                    i += 1;
                    if i < n {
                        i += utf8_char_len(bytes[i]).min(n - i);
                    }
                    continue;
                }
                if ch == b'\n' {
                    errors.push(format!(
                        "{}:{}: Illegal raw newline inside normal string literal",
                        path, start_line
                    ));
                    line += 1;
                    i += 1;
                    break;
                }
                if ch == b'"' {
                    i += 1;
                    break;
                }
                if is_kt && i + 1 < n && ch == b'$' && bytes[i + 1] == b'{' {
                    i += 2;
                    let mut expr_depth = 1usize;
                    while i < n && expr_depth > 0 {
                        if bytes[i] == b'\n' {
                            line += 1;
                            i += 1;
                        } else if i + 2 < n
                            && bytes[i] == b'"'
                            && bytes[i + 1] == b'"'
                            && bytes[i + 2] == b'"'
                        {
                            i += 3;
                            while i < n
                                && !(i + 2 < n
                                    && bytes[i] == b'"'
                                    && bytes[i + 1] == b'"'
                                    && bytes[i + 2] == b'"')
                            {
                                if bytes[i] == b'\n' {
                                    line += 1;
                                }
                                i += 1;
                            }
                            i = (i + 3).min(n);
                        } else if bytes[i] == b'"' {
                            i += 1;
                            while i < n {
                                if bytes[i] == b'\\' {
                                    i += 1;
                                    if i < n {
                                        i += utf8_char_len(bytes[i]).min(n - i);
                                    }
                                    continue;
                                }
                                if bytes[i] == b'"' {
                                    i += 1;
                                    break;
                                }
                                i += 1;
                            }
                        } else if bytes[i] == b'\'' {
                            i += 1;
                            while i < n {
                                if bytes[i] == b'\\' {
                                    i += 1;
                                    if i < n {
                                        i += utf8_char_len(bytes[i]).min(n - i);
                                    }
                                    continue;
                                }
                                if bytes[i] == b'\'' {
                                    i += 1;
                                    break;
                                }
                                i += 1;
                            }
                        } else if bytes[i] == b'{' {
                            expr_depth += 1;
                            i += 1;
                        } else if bytes[i] == b'}' {
                            expr_depth -= 1;
                            i += 1;
                        } else {
                            i += 1;
                        }
                    }
                    continue;
                }
                i += 1;
            }
            continue;
        }
        if is_kt && c == b'`' {
            i += 1;
            while i < n && bytes[i] != b'`' && bytes[i] != b'\n' {
                i += 1;
            }
            if i < n && bytes[i] == b'`' {
                i += 1;
            }
            continue;
        }
        if c == b'\'' {
            i += 1;
            while i < n {
                if bytes[i] == b'\\' {
                    i += 1;
                    if i < n {
                        i += utf8_char_len(bytes[i]).min(n - i);
                    }
                    continue;
                }
                if bytes[i] == b'\'' {
                    i += 1;
                    break;
                }
                if bytes[i] == b'\n' {
                    line += 1;
                    i += 1;
                    break;
                }
                i += 1;
            }
            continue;
        }
        match c {
            b'(' | b'{' | b'[' => {
                stack.push((c, line));
            }
            b')' | b'}' | b']' => {
                let expected = match c {
                    b')' => b'(',
                    b'}' => b'{',
                    _ => b'[',
                };
                match stack.last() {
                    Some(&(open, _)) if open == expected => {
                        stack.pop();
                    }
                    _ => {
                        errors.push(format!("{}:{}: Unmatched closing '{}'", path, line, c as char));
                        return errors;
                    }
                }
            }
            _ => {}
        }
        i += 1;
    }

    if let Some(&(ch, ln)) = stack.last() {
        errors.push(format!(
            "{}:{}: Unclosed '{}' (stack depth {})",
            path,
            ln,
            ch as char,
            stack.len()
        ));
    }

    errors
}

/// Extracted top-level symbols from a cleaned Kotlin/Java/AIDL source file.
pub struct ExtractedSymbols {
    pub all_syms: HashSet<String>,
    pub public_syms: HashSet<String>,
    pub types_only: HashSet<String>,
}

/// Extracts top-level classes, interfaces, objects, typealiases, funs, vals/vars + visibility.
pub fn extract_top_level_symbols(cleaned: &str, is_kt: bool) -> ExtractedSymbols {
    let mut public_syms = HashSet::new();
    let mut all_syms = HashSet::new();
    let mut types_only = HashSet::new();
    let mut depth = 0usize;

    for raw_line in cleaned.lines() {
        let mut line = raw_line.trim();
        if depth == 0 && !line.is_empty() && !line.starts_with("package ") && !line.starts_with("import ") {
            if is_kt && line.starts_with('@') {
                line = strip_leading_kotlin_annotations(line);
                if line.is_empty() || line.starts_with('@') {
                    line = "";
                }
            }
            if !line.is_empty() {
                if is_kt {
                    if let Some((vis, name, is_type)) = parse_kotlin_top_level_decl(line) {
                        all_syms.insert(name.clone());
                        if is_type {
                            types_only.insert(name.clone());
                        }
                        if vis == "public" {
                            public_syms.insert(name);
                        }
                    }
                } else if let Some(name) = find_java_top_level_type(line) {
                    all_syms.insert(name.clone());
                    types_only.insert(name.clone());
                    if !line.contains("private ") {
                        public_syms.insert(name);
                    }
                }
            }
        }

        // Track brace depth roughly ignoring strings
        let mut in_str = false;
        let mut esc = false;
        for b in raw_line.bytes() {
            if esc {
                esc = false;
                continue;
            }
            if b == b'\\' && in_str {
                esc = true;
                continue;
            }
            if b == b'"' {
                in_str = !in_str;
                continue;
            }
            if !in_str {
                if b == b'{' {
                    depth += 1;
                } else if b == b'}' {
                    depth = depth.saturating_sub(1);
                }
            }
        }
    }

    ExtractedSymbols {
        all_syms,
        public_syms,
        types_only,
    }
}

/// Mirrors `re.sub(r"^(?:@[A-Za-z_]\w*(?::[A-Za-z_]\w*)?(?:\([^)]*\))?\s+)+", "", line)`.
fn strip_leading_kotlin_annotations(mut s: &str) -> &str {
    loop {
        let bytes = s.as_bytes();
        if bytes.is_empty() || bytes[0] != b'@' {
            break;
        }
        let mut i = 1;
        if i >= bytes.len() || !is_ident_start(bytes[i]) {
            break;
        }
        i += 1;
        while i < bytes.len() && is_ident_cont(bytes[i]) {
            i += 1;
        }
        // Optional :target
        if i < bytes.len() && bytes[i] == b':' {
            let save = i;
            i += 1;
            if i < bytes.len() && is_ident_start(bytes[i]) {
                i += 1;
                while i < bytes.len() && is_ident_cont(bytes[i]) {
                    i += 1;
                }
            } else {
                i = save;
            }
        }
        // Optional (...)
        if i < bytes.len() && bytes[i] == b'(' {
            let mut j = i + 1;
            while j < bytes.len() && bytes[j] != b')' {
                j += 1;
            }
            if j < bytes.len() && bytes[j] == b')' {
                i = j + 1;
            } else {
                break;
            }
        }
        // Must be followed by \s+
        let ws_start = i;
        while i < bytes.len() && bytes[i].is_ascii_whitespace() {
            i += 1;
        }
        if i == ws_start {
            break;
        }
        s = &s[i..];
    }
    s
}

/// Takes a leading identifier token followed by at least one whitespace char.
fn take_word_ws(s: &str) -> Option<(&str, &str)> {
    let bytes = s.as_bytes();
    if bytes.is_empty() || !is_ident_start(bytes[0]) {
        return None;
    }
    let mut i = 1;
    while i < bytes.len() && is_ident_cont(bytes[i]) {
        i += 1;
    }
    let word = &s[..i];
    let ws_start = i;
    while i < bytes.len() && bytes[i].is_ascii_whitespace() {
        i += 1;
    }
    if i == ws_start {
        return None;
    }
    Some((word, &s[i..]))
}

/// Parses a backticked identifier `` `...` `` or standard `[A-Za-z_]\w*` at start of `s`.
fn parse_kotlin_name(s: &str) -> Option<String> {
    let bytes = s.as_bytes();
    if bytes.is_empty() {
        return None;
    }
    if bytes[0] == b'`' {
        if let Some(end) = s[1..].find('`') {
            if end > 0 {
                return Some(s[1..1 + end].to_string());
            }
        }
        return None;
    }
    if !is_ident_start(bytes[0]) {
        return None;
    }
    let mut i = 1;
    while i < bytes.len() && is_ident_cont(bytes[i]) {
        i += 1;
    }
    Some(s[..i].to_string())
}

const KT_VISIBILITY: &[&str] = &["public", "internal", "private", "protected"];
const KT_TYPE_MODS: &[&str] = &[
    "data",
    "sealed",
    "enum",
    "annotation",
    "value",
    "inline",
    "inner",
    "open",
    "abstract",
    "final",
    "expect",
    "actual",
    "external",
    "fun",
];
const KT_TYPE_KW: &[&str] = &["class", "interface", "object", "typealias"];
const KT_DECL_MODS: &[&str] = &[
    "suspend",
    "inline",
    "infix",
    "operator",
    "tailrec",
    "external",
    "const",
    "override",
    "open",
    "abstract",
    "expect",
    "actual",
    "lateinit",
];

fn parse_kotlin_top_level_decl(line: &str) -> Option<(&'static str, String, bool)> {
    // 1. Try type declaration: class/interface/object/typealias
    {
        let mut rest = line;
        let mut vis: &'static str = "public";
        if let Some((w, r)) = take_word_ws(rest) {
            if let Some(&v) = KT_VISIBILITY.iter().find(|&&k| k == w) {
                vis = v;
                rest = r;
            }
        }
        while let Some((w, r)) = take_word_ws(rest) {
            if KT_TYPE_MODS.iter().any(|&k| k == w) {
                rest = r;
            } else {
                break;
            }
        }
        if let Some((kw, r)) = take_word_ws(rest) {
            if KT_TYPE_KW.iter().any(|&k| k == kw) {
                if let Some(name) = parse_kotlin_name(r) {
                    return Some((vis, name, true));
                }
            }
        }
    }

    // 2. Try fun/val/var declaration
    {
        let mut rest = line;
        let mut vis: &'static str = "public";
        if let Some((w, r)) = take_word_ws(rest) {
            if let Some(&v) = KT_VISIBILITY.iter().find(|&&k| k == w) {
                vis = v;
                rest = r;
            }
        }
        while let Some((w, r)) = take_word_ws(rest) {
            if KT_DECL_MODS.iter().any(|&k| k == w) {
                rest = r;
            } else {
                break;
            }
        }
        if let Some((kw, mut r)) = take_word_ws(rest) {
            if kw == "fun" || kw == "val" || kw == "var" {
                // Optional type params: <[^>]+>\s+
                if r.starts_with('<') {
                    if let Some(gt) = r.find('>') {
                        let after = &r[gt + 1..];
                        let trimmed = after.trim_start();
                        if trimmed.len() < after.len() {
                            r = trimmed;
                        }
                    }
                }
                // Optional receiver: (?:[A-Za-z_][\w.<>, ?*]*\.)? followed by (`[^`]+`|[A-Za-z_]\w*)
                let rb = r.as_bytes();
                if !rb.is_empty() && is_ident_start(rb[0]) {
                    // Find max prefix matching [\w.<>, ?*]*
                    let mut end = 1;
                    while end < rb.len() {
                        let b = rb[end];
                        if is_ident_cont(b)
                            || b == b'.'
                            || b == b'<'
                            || b == b'>'
                            || b == b','
                            || b == b' '
                            || b == b'?'
                            || b == b'*'
                        {
                            end += 1;
                        } else {
                            break;
                        }
                    }
                    // Scan backwards for '.' followed by valid kotlin name
                    let prefix = &r[..end];
                    let mut search_end = prefix.len();
                    while let Some(dot) = prefix[..search_end].rfind('.') {
                        let after_dot = &r[dot + 1..];
                        if let Some(name) = parse_kotlin_name(after_dot) {
                            return Some((vis, name, false));
                        }
                        search_end = dot;
                    }
                }
                if let Some(name) = parse_kotlin_name(r) {
                    return Some((vis, name, false));
                }
            }
        }
    }

    None
}

/// Mirrors Java `re.search(r"\b(?:class|interface|enum|@interface)\s+([A-Za-z_]\w*)", line)`.
fn find_java_top_level_type(line: &str) -> Option<String> {
    let bytes = line.as_bytes();
    let n = bytes.len();
    let mut i = 0;
    while i < n {
        let prev_is_word = i > 0 && is_ident_cont(bytes[i - 1]);
        if !prev_is_word {
            let rest = &line[i..];
            let matched_kw = if rest.starts_with("@interface") {
                Some(10)
            } else if rest.starts_with("interface") {
                Some(9)
            } else if rest.starts_with("class") {
                Some(5)
            } else if rest.starts_with("enum") {
                Some(4)
            } else {
                None
            };
            if let Some(kw_len) = matched_kw {
                let after_kw = i + kw_len;
                if after_kw < n && bytes[after_kw].is_ascii_whitespace() {
                    let mut j = after_kw;
                    while j < n && bytes[j].is_ascii_whitespace() {
                        j += 1;
                    }
                    if j < n && is_ident_start(bytes[j]) {
                        let start = j;
                        j += 1;
                        while j < n && is_ident_cont(bytes[j]) {
                            j += 1;
                        }
                        return Some(line[start..j].to_string());
                    }
                }
            }
        }
        i += 1;
    }
    None
}

/// Extracts `package <pkg>;?` from the start of a file (first ~2500 chars).
pub fn extract_package(txt: &str) -> String {
    let mut end = txt.len().min(2500);
    while end > 0 && !txt.is_char_boundary(end) {
        end -= 1;
    }
    let head = &txt[..end];
    for line in head.lines() {
        let trimmed = line.trim_start();
        if let Some(rest) = trimmed.strip_prefix("package") {
            let mut rb = rest.bytes();
            match rb.next() {
                Some(b) if b.is_ascii_whitespace() => {}
                _ => continue,
            }
            let r = rest.trim_start();
            let mut len = 0;
            for b in r.bytes() {
                if b.is_ascii_alphanumeric() || b == b'_' || b == b'.' {
                    len += 1;
                } else {
                    break;
                }
            }
            if len > 0 {
                return r[..len].to_string();
            }
        }
    }
    String::new()
}

/// Extracts all `import <fqn>` statements starting with `com.nosih.` from comment-stripped source.
pub fn extract_internal_imports(cleaned: &str) -> Vec<String> {
    let mut out = Vec::new();
    for line in cleaned.lines() {
        let trimmed = line.trim_start();
        if let Some(rest) = trimmed.strip_prefix("import") {
            let bytes = rest.as_bytes();
            if bytes.is_empty() || !bytes[0].is_ascii_whitespace() {
                continue;
            }
            let r = rest.trim_start();
            let mut len = 0;
            for b in r.bytes() {
                if b.is_ascii_alphanumeric() || b == b'_' || b == b'.' || b == b'*' {
                    len += 1;
                } else {
                    break;
                }
            }
            if len > 0 {
                let imp = &r[..len];
                if imp.starts_with("com.nosih.") {
                    out.push(imp.to_string());
                }
            }
        }
    }
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_lexer_balanced_and_illegal_newline() {
        let ok_kt = r#"
            package com.nosih.test
            /* outer /* nested */ comment */
            class Foo(val s: String = "hello ${"nested" + "${1 + 2}"}") {
                val multi = """
                    raw
                    string ${mapOf("a" to 1)}
                """
                fun `weird name`() = listOf('[', '(', '{')
            }
        "#;
        assert!(check_delimiters_and_strings("Test.kt", ok_kt, true).is_empty());

        let bad_nl = "val x = \"hello\nworld\"";
        let errs = check_delimiters_and_strings("Bad.kt", bad_nl, true);
        assert!(!errs.is_empty());
        assert!(errs[0].contains("Illegal raw newline"));

        let bad_brace = "class A { fun f() { }";
        let errs2 = check_delimiters_and_strings("Unclosed.kt", bad_brace, true);
        assert!(!errs2.is_empty());
        assert!(errs2[0].contains("Unclosed"));
    }

    #[test]
    fn test_symbol_extraction() {
        let kt = r#"
package com.nosih.demo
import com.nosih.core.Foo
@Suppress("UNCHECKED_CAST")
data class DemoModel(val x: Int) {
    fun nested() {}
}
internal object SecretHelper
fun <T> List<T>.customExt(): Int = 0
private val hidden = 1
"#;
        let cleaned = strip_comments_preserving_strings(kt, true);
        let syms = extract_top_level_symbols(&cleaned, true);
        assert!(syms.types_only.contains("DemoModel"));
        assert!(syms.public_syms.contains("DemoModel"));
        assert!(syms.types_only.contains("SecretHelper"));
        assert!(!syms.public_syms.contains("SecretHelper"));
        assert!(syms.public_syms.contains("customExt"));
        assert!(syms.all_syms.contains("hidden"));
        assert!(!syms.public_syms.contains("hidden"));
        assert!(!syms.all_syms.contains("nested"));
    }
}
