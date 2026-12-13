const TABLE: &[u8; 64] = b"ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";

/// Encodes arbitrary bytes using standard RFC 4648 Base64 with `=` padding.
pub fn encode(input: &[u8]) -> String {
    let mut out = String::with_capacity((input.len().saturating_add(2) / 3).saturating_mul(4));
    let mut i = 0;
    while i + 3 <= input.len() {
        let n = ((input[i] as u32) << 16) | ((input[i + 1] as u32) << 8) | (input[i + 2] as u32);
        out.push(TABLE[((n >> 18) & 0x3F) as usize] as char);
        out.push(TABLE[((n >> 12) & 0x3F) as usize] as char);
        out.push(TABLE[((n >> 6) & 0x3F) as usize] as char);
        out.push(TABLE[(n & 0x3F) as usize] as char);
        i += 3;
    }
    let rem = input.len() - i;
    if rem == 1 {
        let n = (input[i] as u32) << 16;
        out.push(TABLE[((n >> 18) & 0x3F) as usize] as char);
        out.push(TABLE[((n >> 12) & 0x3F) as usize] as char);
        out.push('=');
        out.push('=');
    } else if rem == 2 {
        let n = ((input[i] as u32) << 16) | ((input[i + 1] as u32) << 8);
        out.push(TABLE[((n >> 18) & 0x3F) as usize] as char);
        out.push(TABLE[((n >> 12) & 0x3F) as usize] as char);
        out.push(TABLE[((n >> 6) & 0x3F) as usize] as char);
        out.push('=');
    }
    out
}

fn decode_val(b: u8) -> Option<u8> {
    match b {
        b'A'..=b'Z' => Some(b - b'A'),
        b'a'..=b'z' => Some(b - b'a' + 26),
        b'0'..=b'9' => Some(b - b'0' + 52),
        b'+' => Some(62),
        b'/' => Some(63),
        _ => None,
    }
}

/// Decodes standard RFC 4648 Base64 string into bytes.
pub fn decode(input: &str) -> Result<Vec<u8>, String> {
    let bytes: Vec<u8> = input
        .bytes()
        .filter(|b| !b.is_ascii_whitespace())
        .collect();
    if bytes.len() % 4 != 0 {
        return Err("invalid base64 length".to_string());
    }
    let mut out = Vec::with_capacity((bytes.len() / 4) * 3);
    let mut i = 0;
    while i < bytes.len() {
        let is_last = i + 4 == bytes.len();
        let a = decode_val(bytes[i]).ok_or_else(|| "invalid base64 char".to_string())?;
        let b = decode_val(bytes[i + 1]).ok_or_else(|| "invalid base64 char".to_string())?;
        let c_pad = bytes[i + 2] == b'=';
        let d_pad = bytes[i + 3] == b'=';
        if (c_pad || d_pad) && !is_last {
            return Err("unexpected base64 padding before end".to_string());
        }
        if c_pad && !d_pad {
            return Err("invalid base64 padding".to_string());
        }

        out.push((a << 2) | (b >> 4));
        if !c_pad {
            let c = decode_val(bytes[i + 2]).ok_or_else(|| "invalid base64 char".to_string())?;
            out.push((b << 4) | (c >> 2));
            if !d_pad {
                let d =
                    decode_val(bytes[i + 3]).ok_or_else(|| "invalid base64 char".to_string())?;
                out.push((c << 6) | d);
            }
        }
        i += 4;
    }
    Ok(out)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_base64_roundtrip() {
        for sample in ["", "f", "fo", "foo", "foob", "fooba", "foobar", "NOSIH Rahul Kumar Chennai 🚀"] {
            let enc = encode(sample.as_bytes());
            let dec = decode(&enc).unwrap();
            assert_eq!(dec, sample.as_bytes());
        }
        assert_eq!(encode(b"foobar"), "Zm9vYmFy");
        assert!(decode("A").is_err());
        assert!(decode("AA=A").is_err());
        assert!(decode("AA==AAAA").is_err());
        assert!(decode("AA!A").is_err());
    }
}
