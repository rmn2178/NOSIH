//! Source code normalization: comment stripping, whitespace collapsing,
//! identifier alpha-normalization, and SHA-256 exact file hashing.

use sha2::{Digest, Sha256};

/// Keywords preserved verbatim during identifier normalization across
/// Rust, Solidity, TypeScript/JavaScript, Python, Go, and C-family languages.
const KEYWORDS: &[&str] = &[
    "fn", "let", "mut", "pub", "struct", "enum", "impl", "trait", "for", "while", "loop", "if",
    "else", "match", "return", "async", "await", "use", "mod", "const", "static", "type", "where",
    "move", "ref", "self", "Self", "super", "crate", "in", "as", "break", "continue", "true",
    "false", "function", "contract", "interface", "library", "mapping", "event", "emit", "require",
    "revert", "modifier", "memory", "storage", "calldata", "uint256", "address", "bytes32", "bool",
    "view", "pure", "payable", "external", "internal", "private", "public", "returns", "class",
    "def", "import", "from", "export", "default", "var", "new", "try", "catch", "throw", "switch",
    "case", "null", "undefined", "void", "int", "float", "double", "string", "package", "func",
    "defer", "go", "select", "chan", "range",
];

/// Compute lowercase hex SHA-256 hash of raw file bytes.
pub fn sha256_hex(bytes: &[u8]) -> String {
    let mut hasher = Sha256::new();
    hasher.update(bytes);
    hex::encode(hasher.finalize())
}

/// Strip line comments (`//`, `#`) and block comments (`/* ... */`), preserving string literals.
pub fn strip_comments(source: &str) -> String {
    let chars: Vec<char> = source.chars().collect();
    let len = chars.len();
    let mut out = String::with_capacity(source.len());
    let mut i = 0;

    while i < len {
        let c = chars[i];

        // Preserve double-quoted strings
        if c == '"' {
            out.push(c);
            i += 1;
            while i < len {
                let sc = chars[i];
                out.push(sc);
                i += 1;
                if sc == '\\' && i < len {
                    out.push(chars[i]);
                    i += 1;
                } else if sc == '"' {
                    break;
                }
            }
            continue;
        }

        // Preserve single-quoted strings/chars
        if c == '\'' {
            out.push(c);
            i += 1;
            while i < len {
                let sc = chars[i];
                out.push(sc);
                i += 1;
                if sc == '\\' && i < len {
                    out.push(chars[i]);
                    i += 1;
                } else if sc == '\'' {
                    break;
                }
            }
            continue;
        }

        // Line comment: //
        if c == '/' && i + 1 < len && chars[i + 1] == '/' {
            i += 2;
            while i < len && chars[i] != '\n' {
                i += 1;
            }
            out.push(' ');
            continue;
        }

        // Block comment: /* ... */
        if c == '/' && i + 1 < len && chars[i + 1] == '*' {
            i += 2;
            while i + 1 < len && !(chars[i] == '*' && chars[i + 1] == '/') {
                i += 1;
            }
            i = (i + 2).min(len);
            out.push(' ');
            continue;
        }

        // Hash line comment (Python / Shell / TOML), skipping Rust attributes `#[` and `#![`
        if c == '#' && !(i + 1 < len && (chars[i + 1] == '[' || chars[i + 1] == '!')) {
            i += 1;
            while i < len && chars[i] != '\n' {
                i += 1;
            }
            out.push(' ');
            continue;
        }

        out.push(c);
        i += 1;
    }

    out
}

/// Tokenize and normalize source code into a canonical token stream:
/// - Strips comments and collapses whitespace
/// - Replaces non-keyword identifiers with `ID`
/// - Replaces numeric literals with `NUM`
/// - Replaces string literals with `STR`
/// - Preserves language keywords and structural punctuation
pub fn normalize_tokens(source: &str) -> Vec<String> {
    let stripped = strip_comments(source);
    let chars: Vec<char> = stripped.chars().collect();
    let len = chars.len();
    let mut tokens = Vec::new();
    let mut i = 0;

    while i < len {
        let c = chars[i];

        if c.is_whitespace() {
            i += 1;
            continue;
        }

        // String literals -> STR
        if c == '"' || c == '\'' {
            let quote = c;
            i += 1;
            while i < len {
                if chars[i] == '\\' && i + 1 < len {
                    i += 2;
                } else if chars[i] == quote {
                    i += 1;
                    break;
                } else {
                    i += 1;
                }
            }
            tokens.push("STR".to_string());
            continue;
        }

        // Identifiers or keywords
        if c.is_ascii_alphabetic() || c == '_' {
            let start = i;
            while i < len && (chars[i].is_ascii_alphanumeric() || chars[i] == '_') {
                i += 1;
            }
            let ident: String = chars[start..i].iter().collect();
            if KEYWORDS.contains(&ident.as_str()) {
                tokens.push(ident);
            } else {
                tokens.push("ID".to_string());
            }
            continue;
        }

        // Numbers -> NUM
        if c.is_ascii_digit() {
            while i < len
                && (chars[i].is_ascii_alphanumeric() || chars[i] == '_' || chars[i] == '.')
            {
                i += 1;
            }
            tokens.push("NUM".to_string());
            continue;
        }

        // Multi-char operators
        if i + 1 < len {
            let two: String = [c, chars[i + 1]].iter().collect();
            if matches!(
                two.as_str(),
                "==" | "!=" | "<=" | ">=" | "&&" | "||" | "->" | "=>" | "::" | "+=" | "-="
            ) {
                tokens.push(two);
                i += 2;
                continue;
            }
        }

        // Single punctuation/operator
        tokens.push(c.to_string());
        i += 1;
    }

    tokens
}

/// Produce a single compact normalized string suitable for character/token k-gram Winnowing.
pub fn normalize_source(source: &str) -> String {
    normalize_tokens(source).join(" ")
}

/// Extract rough function/method signatures or count function-like declarations in source code.
pub fn count_functions(source: &str) -> usize {
    let stripped = strip_comments(source);
    let mut count = 0usize;
    for line in stripped.lines() {
        let t = line.trim();
        if t.starts_with("fn ")
            || t.starts_with("pub fn ")
            || t.starts_with("pub async fn ")
            || t.starts_with("async fn ")
            || t.starts_with("function ")
            || t.starts_with("async function ")
            || t.starts_with("def ")
            || t.starts_with("func ")
            || t.contains(" fn ")
        {
            count += 1;
        }
    }
    count
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_strip_comments_and_normalize() {
        let a = "fn compute_credit(amount: u64) -> u64 { /* c */ return amount * 2; }";
        let b = "fn calc_share(val: u64) -> u64 { // renamed\n return val * 2; }";
        assert_eq!(normalize_source(a), normalize_source(b));
    }
}
