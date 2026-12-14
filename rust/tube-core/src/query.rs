//! Search query normalisation.
//!
//! `normalize_query` produces the text sent to the API: control characters removed,
//! whitespace collapsed, trimmed, capped at `MAX_QUERY_CHARS` characters.
//! `query_key` produces a case-insensitive de-duplication / history key.

/// Maximum characters forwarded to `search.list` `q` parameter.
pub const MAX_QUERY_CHARS: usize = 200;

pub fn normalize_query(input: &str) -> String {
    let mut out = String::with_capacity(input.len().min(MAX_QUERY_CHARS * 4));
    let mut pending_space = false;
    let mut count = 0usize;
    for c in input.chars() {
        if c.is_whitespace() {
            pending_space = !out.is_empty();
            continue;
        }
        if c.is_control() || is_invisible_format(c) {
            continue;
        }
        if pending_space {
            if count + 1 >= MAX_QUERY_CHARS {
                break;
            }
            out.push(' ');
            count += 1;
            pending_space = false;
        }
        if count >= MAX_QUERY_CHARS {
            break;
        }
        out.push(c);
        count += 1;
    }
    out
}

pub fn query_key(input: &str) -> String {
    normalize_query(input).to_lowercase()
}

/// Zero-width / bidi control characters commonly used to make visually identical
/// but distinct strings.
fn is_invisible_format(c: char) -> bool {
    matches!(
        c,
        '\u{200B}'..='\u{200F}' | '\u{202A}'..='\u{202E}' | '\u{2060}'..='\u{2064}' | '\u{2066}'..='\u{2069}' | '\u{FEFF}'
    )
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn collapses_and_trims() {
        assert_eq!(normalize_query("  lo-fi \t\n  beats  "), "lo-fi beats");
        assert_eq!(normalize_query(""), "");
        assert_eq!(normalize_query("   "), "");
    }

    #[test]
    fn strips_controls_and_invisibles() {
        assert_eq!(normalize_query("ab\u{0000}c\u{200B}d\u{202E}e"), "abcde");
    }

    #[test]
    fn caps_length_on_char_boundary() {
        let long = "é".repeat(500);
        let n = normalize_query(&long);
        assert_eq!(n.chars().count(), MAX_QUERY_CHARS);
        let spaced = "a ".repeat(500);
        assert!(normalize_query(&spaced).chars().count() <= MAX_QUERY_CHARS);
        assert!(!normalize_query(&spaced).ends_with(' '));
    }

    #[test]
    fn key_is_case_insensitive() {
        assert_eq!(query_key(" Kotlin  Compose "), query_key("kotlin compose"));
        assert_eq!(query_key("Ñandú"), "ñandú");
    }
}
