//! ISO-8601 duration parsing as returned by YouTube Data API `contentDetails.duration`
//! (e.g. `PT4M13S`, `PT1H2M`, `P1DT2H`, `P0D` for live/upcoming).
//!
//! Years and months are rejected (calendar-dependent, never returned for videos).

/// Parses an ISO-8601 duration into whole seconds. Returns `None` for malformed,
/// unsupported, or overflowing input.
pub fn parse_iso8601_seconds(input: &str) -> Option<u64> {
    let s = input.trim();
    if s.len() > 64 {
        return None;
    }
    let bytes = s.as_bytes();
    if bytes.first() != Some(&b'P') || bytes.len() < 2 {
        return None;
    }

    let mut total: u64 = 0;
    let mut in_time = false;
    let mut number: Option<u64> = None;
    let mut seen_component = false;
    // Enforce ordering: W, D, then (T) H, M, S — each at most once.
    let mut last_rank: u8 = 0;

    for &b in &bytes[1..] {
        match b {
            b'0'..=b'9' => {
                let digit = u64::from(b - b'0');
                number = Some(number.unwrap_or(0).checked_mul(10)?.checked_add(digit)?);
            }
            b'T' => {
                if in_time || number.is_some() {
                    return None;
                }
                in_time = true;
            }
            unit => {
                let value = number.take()?;
                let (rank, multiplier) = match (in_time, unit) {
                    (false, b'W') => (1, 604_800),
                    (false, b'D') => (2, 86_400),
                    (true, b'H') => (3, 3_600),
                    (true, b'M') => (4, 60),
                    (true, b'S') => (5, 1),
                    _ => return None,
                };
                if rank <= last_rank {
                    return None;
                }
                last_rank = rank;
                total = total.checked_add(value.checked_mul(multiplier)?)?;
                seen_component = true;
            }
        }
    }

    if number.is_some() || !seen_component {
        return None;
    }
    // A trailing 'T' with no time components ("P1DT") is malformed.
    if in_time && last_rank < 3 {
        return None;
    }
    Some(total)
}

#[cfg(test)]
mod tests {
    use super::parse_iso8601_seconds as p;

    #[test]
    fn valid() {
        assert_eq!(p("PT4M13S"), Some(253));
        assert_eq!(p("PT1H"), Some(3600));
        assert_eq!(p("PT1H2M3S"), Some(3723));
        assert_eq!(p("P1DT2H"), Some(93_600));
        assert_eq!(p("P0D"), Some(0));
        assert_eq!(p("PT0S"), Some(0));
        assert_eq!(p("P1W"), Some(604_800));
        assert_eq!(p("PT59S"), Some(59));
        assert_eq!(p(" PT10M "), Some(600));
    }

    #[test]
    fn invalid() {
        for bad in ["", "P", "PT", "T1H", "PT1H1H", "PT1M1H", "P1Y", "P1M", "PT1.5S", "P1DT", "PT-1S", "PTS", "1H", "pt1h", "PT1X"] {
            assert_eq!(p(bad), None, "expected None for {bad:?}");
        }
    }

    #[test]
    fn overflow_is_rejected() {
        assert_eq!(p("PT99999999999999999999S"), None);
        assert_eq!(p("P99999999999999W"), None);
    }
}
