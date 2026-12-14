//! Strict YouTube reference parsing and host classification.
//!
//! Security notes:
//! * Inputs are untrusted (shared text from other apps, intents, user paste).
//! * URLs carrying userinfo (`https://youtube.com@evil.example/...`) are rejected.
//! * Host matching is label-boundary aware (`notyoutube.com` is NOT YouTube).
//! * Video IDs must be exactly 11 chars of `[A-Za-z0-9_-]`.

use crate::MAX_INPUT_CHARS;

/// Hosts (and their subdomains) that belong to YouTube / its media delivery.
/// Used by the independent-media guard: anything matching must never enter Media3.
const YOUTUBE_HOST_SUFFIXES: &[&str] = &[
    "youtube.com",
    "youtu.be",
    "youtube-nocookie.com",
    "youtubei.googleapis.com",
    "youtube.googleapis.com",
    "googlevideo.com",
    "ytimg.com",
    "ggpht.com",
    "youtubekids.com",
    "youtubeeducation.com",
];

/// Hosts from which a *watch/share link* is accepted for video-ID extraction.
const LINK_HOSTS: &[&str] = &[
    "youtube.com",
    "www.youtube.com",
    "m.youtube.com",
    "music.youtube.com",
    "youtu.be",
    "www.youtu.be",
    "youtube-nocookie.com",
    "www.youtube-nocookie.com",
];

/// Returns true when `host` is a YouTube-owned host or a subdomain of one.
pub fn is_youtube_host(host: &str) -> bool {
    let Some(h) = normalize_host(host) else {
        return false;
    };
    YOUTUBE_HOST_SUFFIXES
        .iter()
        .any(|suffix| h == *suffix || (h.len() > suffix.len() && h.ends_with(suffix) && h.as_bytes()[h.len() - suffix.len() - 1] == b'.'))
}

/// Returns true if `id` is a syntactically valid YouTube video ID.
pub fn is_valid_video_id(id: &str) -> bool {
    id.len() == 11 && id.bytes().all(|b| b.is_ascii_alphanumeric() || b == b'-' || b == b'_')
}

/// Extracts the first valid YouTube video ID from free-form shared text.
///
/// Accepts a bare 11-char ID when it is the entire (trimmed) input, or any
/// whitespace-separated `http(s)` URL on an accepted YouTube link host.
pub fn extract_video_id(input: &str) -> Option<String> {
    if input.chars().count() > MAX_INPUT_CHARS {
        return None;
    }
    let trimmed = input.trim();
    if is_valid_video_id(trimmed) {
        return Some(trimmed.to_owned());
    }
    trimmed
        .split_whitespace()
        .find_map(|token| extract_from_url(trim_punctuation(token)))
}

fn trim_punctuation(token: &str) -> &str {
    token.trim_matches(|c: char| matches!(c, '<' | '>' | '(' | ')' | '"' | '\'' | ',' | '[' | ']'))
}

fn extract_from_url(url: &str) -> Option<String> {
    let lower_prefix: String = url.chars().take(8).collect::<String>().to_ascii_lowercase();
    let rest = if lower_prefix.starts_with("https://") {
        &url[8..]
    } else if lower_prefix.starts_with("http://") {
        &url[7..]
    } else {
        return None;
    };

    // Split authority from path+query+fragment.
    let auth_end = rest.find(['/', '?', '#']).unwrap_or(rest.len());
    let authority = &rest[..auth_end];
    let tail = &rest[auth_end..];

    if authority.is_empty() || authority.contains('@') || authority.contains('\\') {
        return None;
    }
    let host_part = match authority.rfind(':') {
        Some(i) if !authority.starts_with('[') => {
            let port = &authority[i + 1..];
            if port.is_empty() || !port.bytes().all(|b| b.is_ascii_digit()) {
                return None;
            }
            &authority[..i]
        }
        _ => authority,
    };
    let host = normalize_host(host_part)?;
    if !LINK_HOSTS.contains(&host.as_str()) {
        return None;
    }

    // Separate path / query (drop fragment).
    let without_fragment = tail.split('#').next().unwrap_or("");
    let (path, query) = match without_fragment.find('?') {
        Some(i) => (&without_fragment[..i], &without_fragment[i + 1..]),
        None => (without_fragment, ""),
    };
    let segments: Vec<&str> = path.split('/').filter(|s| !s.is_empty()).collect();

    let candidate: Option<&str> = if host == "youtu.be" || host == "www.youtu.be" {
        segments.first().copied()
    } else {
        match segments.as_slice() {
            ["watch"] => query_param(query, "v"),
            ["shorts", id] | ["embed", id] | ["live", id] | ["v", id] | ["e", id] => Some(*id),
            _ => None,
        }
    };

    candidate.filter(|id| is_valid_video_id(id)).map(str::to_owned)
}

fn query_param<'a>(query: &'a str, key: &str) -> Option<&'a str> {
    query.split('&').find_map(|pair| {
        let mut kv = pair.splitn(2, '=');
        match (kv.next(), kv.next()) {
            (Some(k), Some(v)) if k == key => Some(v),
            _ => None,
        }
    })
}

fn normalize_host(host: &str) -> Option<String> {
    let h = host.trim().trim_end_matches('.').to_ascii_lowercase();
    if h.is_empty() || h.len() > 253 {
        return None;
    }
    if !h.bytes().all(|b| b.is_ascii_alphanumeric() || b == b'.' || b == b'-') {
        return None;
    }
    Some(h)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn bare_id() {
        assert_eq!(extract_video_id("  dQw4w9WgXcQ "), Some("dQw4w9WgXcQ".into()));
        assert_eq!(extract_video_id("dQw4w9WgXc"), None);
        assert_eq!(extract_video_id("dQw4w9WgXcQQ"), None);
        assert_eq!(extract_video_id("dQw4w9WgX!Q"), None);
    }

    #[test]
    fn standard_links() {
        let id = Some("dQw4w9WgXcQ".to_string());
        assert_eq!(extract_video_id("https://www.youtube.com/watch?v=dQw4w9WgXcQ"), id);
        assert_eq!(extract_video_id("https://m.youtube.com/watch?feature=share&v=dQw4w9WgXcQ&t=10"), id);
        assert_eq!(extract_video_id("https://youtu.be/dQw4w9WgXcQ?si=abc"), id);
        assert_eq!(extract_video_id("https://www.youtube.com/shorts/dQw4w9WgXcQ"), id);
        assert_eq!(extract_video_id("https://www.youtube.com/embed/dQw4w9WgXcQ"), id);
        assert_eq!(extract_video_id("https://www.youtube.com/live/dQw4w9WgXcQ?feature=x"), id);
        assert_eq!(extract_video_id("HTTPS://WWW.YOUTUBE.COM/watch?v=dQw4w9WgXcQ"), id);
        assert_eq!(extract_video_id("https://youtube.com:443/watch?v=dQw4w9WgXcQ#t=1"), id);
    }

    #[test]
    fn shared_text_with_title() {
        let text = "Check this out: \"Some title\" https://youtu.be/dQw4w9WgXcQ shared via app";
        assert_eq!(extract_video_id(text), Some("dQw4w9WgXcQ".into()));
    }

    #[test]
    fn rejects_spoofing() {
        assert_eq!(extract_video_id("https://youtube.com@evil.example/watch?v=dQw4w9WgXcQ"), None);
        assert_eq!(extract_video_id("https://notyoutube.com/watch?v=dQw4w9WgXcQ"), None);
        assert_eq!(extract_video_id("https://youtube.com.evil.example/watch?v=dQw4w9WgXcQ"), None);
        assert_eq!(extract_video_id("javascript:alert(1)//youtube.com/watch?v=dQw4w9WgXcQ"), None);
        assert_eq!(extract_video_id("ftp://youtube.com/watch?v=dQw4w9WgXcQ"), None);
        assert_eq!(extract_video_id("https://youtube.com:abc/watch?v=dQw4w9WgXcQ"), None);
        assert_eq!(extract_video_id("https://youtube.com/watch?v=dQw4w9WgXcQ%22"), None);
        assert_eq!(extract_video_id("https://youtube.com/watch?vv=dQw4w9WgXcQ"), None);
        assert_eq!(extract_video_id("https://youtube.com\\@evil/watch?v=dQw4w9WgXcQ"), None);
    }

    #[test]
    fn rejects_oversized_input() {
        let big = "a".repeat(MAX_INPUT_CHARS + 1);
        assert_eq!(extract_video_id(&big), None);
    }

    #[test]
    fn host_classification() {
        assert!(is_youtube_host("youtube.com"));
        assert!(is_youtube_host("WWW.YouTube.com."));
        assert!(is_youtube_host("rr3---sn-abc.googlevideo.com"));
        assert!(is_youtube_host("i.ytimg.com"));
        assert!(is_youtube_host("youtu.be"));
        assert!(!is_youtube_host("notyoutube.com"));
        assert!(!is_youtube_host("youtube.com.evil.example"));
        assert!(!is_youtube_host("archive.org"));
        assert!(!is_youtube_host(""));
        assert!(!is_youtube_host("you tube.com"));
    }
}
