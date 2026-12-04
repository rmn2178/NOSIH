//! Resilient `.env` block parser supporting quotes, multiline values, comments, and structured diagnostics.

use serde::{Deserialize, Serialize};
use std::collections::BTreeMap;

/// Severity level for `.env` parse diagnostics.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum ParseSeverity {
    Warning,
    Error,
}

/// Line-level diagnostic emitted while parsing a `.env` blob.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct ParseDiagnostic {
    pub line: usize,
    pub severity: ParseSeverity,
    pub message: String,
}

/// Result of parsing a `.env` configuration blob.
#[derive(Debug, Clone, Default, PartialEq, Eq, Serialize, Deserialize)]
pub struct ParsedEnv {
    pub entries: BTreeMap<String, String>,
    pub key_order: Vec<String>,
    pub diagnostics: Vec<ParseDiagnostic>,
}

/// Parses a `.env` text blob supporting comments, `export KEY=VAL`, single/double quotes,
/// multiline PEM blocks (`-----BEGIN...-----END`), blank lines, duplicate key warnings,
/// and line-level parse diagnostics.
pub fn parse_env_blob(raw: &str) -> ParsedEnv {
    let raw = raw.strip_prefix('\u{feff}').unwrap_or(raw);
    let lines: Vec<&str> = raw.split('\n').map(|l| l.strip_suffix('\r').unwrap_or(l)).collect();
    let mut result = ParsedEnv::default();
    let mut idx = 0usize;

    while idx < lines.len() {
        let line_no = idx + 1;
        let trimmed = lines[idx].trim();

        if trimmed.is_empty() || trimmed.starts_with('#') {
            idx += 1;
            continue;
        }

        let stripped = if let Some(rest) = trimmed.strip_prefix("export") {
            if rest.starts_with(char::is_whitespace) {
                rest.trim_start()
            } else {
                trimmed
            }
        } else {
            trimmed
        };

        let Some(eq_pos) = stripped.find('=') else {
            result.diagnostics.push(ParseDiagnostic {
                line: line_no,
                severity: ParseSeverity::Error,
                message: "Expected `KEY=VALUE` assignment (missing `=`)".to_string(),
            });
            idx += 1;
            continue;
        };

        let key = stripped[..eq_pos].trim();
        let val_after_eq = &stripped[eq_pos + 1..];
        let had_leading_ws = val_after_eq.starts_with(char::is_whitespace);
        let val_raw = val_after_eq.trim_start();

        if !is_valid_env_key(key) {
            result.diagnostics.push(ParseDiagnostic {
                line: line_no,
                severity: ParseSeverity::Error,
                message: format!("Invalid environment variable name `{}`", key),
            });
            idx += 1;
            continue;
        }

        let (value, next_idx) = if let Some(after_quote) = val_raw.strip_prefix('"') {
            parse_double_quoted(after_quote, &lines, idx, line_no, &mut result.diagnostics)
        } else if let Some(after_quote) = val_raw.strip_prefix('\'') {
            parse_single_quoted(after_quote, &lines, idx, line_no, &mut result.diagnostics)
        } else if val_raw.starts_with("-----BEGIN ") {
            parse_unquoted_pem(val_raw, &lines, idx, line_no, &mut result.diagnostics)
        } else if had_leading_ws && val_raw.starts_with('#') {
            (String::new(), idx + 1)
        } else {
            (strip_inline_comment(val_raw).trim_end().to_string(), idx + 1)
        };

        if result.entries.contains_key(key) {
            result.diagnostics.push(ParseDiagnostic {
                line: line_no,
                severity: ParseSeverity::Warning,
                message: format!("Duplicate key `{}` (later value overrides earlier one)", key),
            });
        } else {
            result.key_order.push(key.to_string());
        }

        result.entries.insert(key.to_string(), value);
        idx = next_idx;
    }

    result
}

fn is_valid_env_key(key: &str) -> bool {
    let mut chars = key.chars();
    match chars.next() {
        Some(c) if c.is_ascii_alphabetic() || c == '_' => {}
        _ => return false,
    }
    chars.all(|c| c.is_ascii_alphanumeric() || c == '_')
}

fn strip_inline_comment(val: &str) -> &str {
    let mut prev_ws = false;
    for (byte_idx, ch) in val.char_indices() {
        if ch == '#' && prev_ws {
            return &val[..byte_idx];
        }
        prev_ws = ch.is_whitespace();
    }
    val
}

fn parse_double_quoted(
    first_rest: &str,
    lines: &[&str],
    start_idx: usize,
    start_line: usize,
    diagnostics: &mut Vec<ParseDiagnostic>,
) -> (String, usize) {
    let mut out = String::new();
    let mut idx = start_idx;
    let mut current = first_rest;

    loop {
        let mut chars = current.chars();
        while let Some(ch) = chars.next() {
            match ch {
                '\\' => match chars.next() {
                    Some('n') => out.push('\n'),
                    Some('r') => out.push('\r'),
                    Some('t') => out.push('\t'),
                    Some('"') => out.push('"'),
                    Some('\\') => out.push('\\'),
                    Some(other) => {
                        out.push('\\');
                        out.push(other);
                    }
                    None => out.push('\\'),
                },
                '"' => {
                    return (out, idx + 1);
                }
                other => out.push(other),
            }
        }

        idx += 1;
        if idx >= lines.len() {
            diagnostics.push(ParseDiagnostic {
                line: start_line,
                severity: ParseSeverity::Error,
                message: "Unterminated double-quoted value".to_string(),
            });
            return (out, idx);
        }
        out.push('\n');
        current = lines[idx];
    }
}

fn parse_single_quoted(
    first_rest: &str,
    lines: &[&str],
    start_idx: usize,
    start_line: usize,
    diagnostics: &mut Vec<ParseDiagnostic>,
) -> (String, usize) {
    let mut out = String::new();
    let mut idx = start_idx;
    let mut current = first_rest;

    loop {
        if let Some(end_pos) = current.find('\'') {
            out.push_str(&current[..end_pos]);
            return (out, idx + 1);
        }

        out.push_str(current);
        idx += 1;
        if idx >= lines.len() {
            diagnostics.push(ParseDiagnostic {
                line: start_line,
                severity: ParseSeverity::Error,
                message: "Unterminated single-quoted value".to_string(),
            });
            return (out, idx);
        }
        out.push('\n');
        current = lines[idx];
    }
}

fn parse_unquoted_pem(
    first_line: &str,
    lines: &[&str],
    start_idx: usize,
    start_line: usize,
    diagnostics: &mut Vec<ParseDiagnostic>,
) -> (String, usize) {
    let mut out = String::from(first_line);
    if first_line.contains("-----END ") {
        return (out, start_idx + 1);
    }

    let mut idx = start_idx + 1;
    while idx < lines.len() {
        out.push('\n');
        out.push_str(lines[idx]);
        if lines[idx].trim().starts_with("-----END ") {
            return (out, idx + 1);
        }
        idx += 1;
    }

    diagnostics.push(ParseDiagnostic {
        line: start_line,
        severity: ParseSeverity::Error,
        message: "Unterminated PEM block (missing `-----END ...-----` line)".to_string(),
    });
    (out, idx)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_utf8_bom_stripping() {
        let raw = "\u{feff}EVM_RPC_URL=http://127.0.0.1:8545\nAPP_PORT=7878\n";
        let parsed = parse_env_blob(raw);

        assert!(parsed.diagnostics.is_empty());
        assert_eq!(
            parsed.entries.get("EVM_RPC_URL").map(String::as_str),
            Some("http://127.0.0.1:8545")
        );
        assert_eq!(
            parsed.entries.get("APP_PORT").map(String::as_str),
            Some("7878")
        );
    }

    #[test]
    fn test_multiline_pem_key_parsing() {
        let raw = "SIGNING_KEY=-----BEGIN PRIVATE KEY-----\nMIIEvQIBADANBgkqhkiG9w0BAQE\nSECONDLINEBASE64DATA==\n-----END PRIVATE KEY-----\nAFTER_KEY=ok\n";
        let parsed = parse_env_blob(raw);

        assert!(parsed.diagnostics.is_empty());
        let expected_pem = "-----BEGIN PRIVATE KEY-----\nMIIEvQIBADANBgkqhkiG9w0BAQE\nSECONDLINEBASE64DATA==\n-----END PRIVATE KEY-----";
        assert_eq!(
            parsed.entries.get("SIGNING_KEY").map(String::as_str),
            Some(expected_pem)
        );
        assert_eq!(
            parsed.entries.get("AFTER_KEY").map(String::as_str),
            Some("ok")
        );
    }

    #[test]
    fn test_empty_value_with_inline_comment() {
        let raw = "OPTIONAL_TOKEN= # intentionally left blank\nNEXT_KEY=value # trailing comment\n";
        let parsed = parse_env_blob(raw);

        assert!(parsed.diagnostics.is_empty());
        assert_eq!(
            parsed.entries.get("OPTIONAL_TOKEN").map(String::as_str),
            Some("")
        );
        assert_eq!(
            parsed.entries.get("NEXT_KEY").map(String::as_str),
            Some("value")
        );
    }

    #[test]
    fn test_duplicate_key_warning() {
        let raw = "APP_PORT=7878\nAPP_PORT=8787\n";
        let parsed = parse_env_blob(raw);

        assert_eq!(
            parsed.entries.get("APP_PORT").map(String::as_str),
            Some("8787")
        );
        assert_eq!(parsed.key_order, vec!["APP_PORT".to_string()]);
        assert_eq!(parsed.diagnostics.len(), 1);
        assert_eq!(parsed.diagnostics[0].line, 2);
        assert_eq!(parsed.diagnostics[0].severity, ParseSeverity::Warning);
        assert!(parsed.diagnostics[0].message.contains("Duplicate key"));
    }
}
