//! Media container signature detection for user-imported local files.
//!
//! The app reads at most `MAX_HEADER_BYTES` from a user-selected document and asks
//! this module what the bytes are. Unknown content is refused before it reaches
//! Media3. This complements (does not replace) Media3's own extractor validation.

pub const MAX_HEADER_BYTES: usize = 512;

/// Stable codes shared with Kotlin (`MediaKind` in `NativeBridge.kt`). Never renumber.
#[repr(i32)]
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum MediaKind {
    Unknown = 0,
    Mp4 = 1,
    Matroska = 2,
    Mp3 = 3,
    Flac = 4,
    Ogg = 5,
    Wav = 6,
    Avi = 7,
    MpegTs = 8,
    Aac = 9,
    Amr = 10,
}

pub fn sniff(header: &[u8]) -> MediaKind {
    let h = &header[..header.len().min(MAX_HEADER_BYTES)];

    if h.len() >= 12 && &h[4..8] == b"ftyp" {
        return MediaKind::Mp4; // MP4 / M4A / MOV / 3GP all use ISO-BMFF 'ftyp'.
    }
    if h.starts_with(&[0x1A, 0x45, 0xDF, 0xA3]) {
        return MediaKind::Matroska; // MKV / WebM (EBML header)
    }
    if h.starts_with(b"fLaC") {
        return MediaKind::Flac;
    }
    if h.starts_with(b"OggS") {
        return MediaKind::Ogg;
    }
    if h.len() >= 12 && h.starts_with(b"RIFF") {
        match &h[8..12] {
            b"WAVE" => return MediaKind::Wav,
            b"AVI " => return MediaKind::Avi,
            _ => return MediaKind::Unknown,
        }
    }
    if h.starts_with(b"#!AMR") {
        return MediaKind::Amr;
    }
    if h.starts_with(b"ID3") && h.len() >= 10 {
        return MediaKind::Mp3;
    }
    // MPEG-TS: sync byte 0x47 repeated at 188-byte packet boundaries.
    if h.len() >= 189 && h[0] == 0x47 && h[188] == 0x47 {
        return MediaKind::MpegTs;
    }
    if h.len() >= 4 && h[0] == 0xFF {
        // ADTS AAC: 12-bit sync 0xFFF, layer bits == 00.
        if h[1] & 0xF6 == 0xF0 {
            return MediaKind::Aac;
        }
        // MPEG audio frame: 11-bit sync, version != reserved(01), layer != reserved(00),
        // bitrate index != 1111, sample-rate index != 11.
        if h[1] & 0xE0 == 0xE0 {
            let version = (h[1] >> 3) & 0x03;
            let layer = (h[1] >> 1) & 0x03;
            let bitrate = (h[2] >> 4) & 0x0F;
            let sample_rate = (h[2] >> 2) & 0x03;
            if version != 0x01 && layer != 0x00 && bitrate != 0x0F && sample_rate != 0x03 {
                return MediaKind::Mp3;
            }
        }
    }
    MediaKind::Unknown
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn containers() {
        assert_eq!(sniff(b"\x00\x00\x00\x20ftypisom\x00\x00\x02\x00"), MediaKind::Mp4);
        assert_eq!(sniff(&[0x1A, 0x45, 0xDF, 0xA3, 0x9F]), MediaKind::Matroska);
        assert_eq!(sniff(b"fLaC\x00\x00\x00\x22"), MediaKind::Flac);
        assert_eq!(sniff(b"OggS\x00\x02"), MediaKind::Ogg);
        assert_eq!(sniff(b"RIFF\x24\x08\x00\x00WAVEfmt "), MediaKind::Wav);
        assert_eq!(sniff(b"RIFF\x24\x08\x00\x00AVI LIST"), MediaKind::Avi);
        assert_eq!(sniff(b"RIFF\x24\x08\x00\x00WEBPVP8 "), MediaKind::Unknown);
        assert_eq!(sniff(b"#!AMR\n"), MediaKind::Amr);
        assert_eq!(sniff(b"ID3\x04\x00\x00\x00\x00\x00\x00"), MediaKind::Mp3);
    }

    #[test]
    fn frame_sync_audio() {
        assert_eq!(sniff(&[0xFF, 0xF1, 0x50, 0x80]), MediaKind::Aac);
        assert_eq!(sniff(&[0xFF, 0xFB, 0x90, 0x64]), MediaKind::Mp3); // MPEG-1 L3 128k 44.1k
        assert_eq!(sniff(&[0xFF, 0xFB, 0xF0, 0x64]), MediaKind::Unknown); // bad bitrate idx
        assert_eq!(sniff(&[0xFF, 0xE9, 0x90, 0x64]), MediaKind::Unknown); // reserved layer
    }

    #[test]
    fn mpeg_ts() {
        let mut ts = vec![0u8; 200];
        ts[0] = 0x47;
        ts[188] = 0x47;
        assert_eq!(sniff(&ts), MediaKind::MpegTs);
        ts[188] = 0x00;
        assert_eq!(sniff(&ts), MediaKind::Unknown);
    }

    #[test]
    fn rejects_non_media() {
        assert_eq!(sniff(b""), MediaKind::Unknown);
        assert_eq!(sniff(b"PK\x03\x04"), MediaKind::Unknown); // zip / apk
        assert_eq!(sniff(b"<!DOCTYPE html>"), MediaKind::Unknown);
        assert_eq!(sniff(b"%PDF-1.7"), MediaKind::Unknown);
        assert_eq!(sniff(b"\x7FELF"), MediaKind::Unknown);
        assert_eq!(sniff(b"ID3"), MediaKind::Unknown); // truncated tag header
    }

    #[test]
    fn never_panics_on_arbitrary_input() {
        // Deterministic pseudo-random sweep (xorshift) over many short buffers.
        let mut state: u64 = 0x9E37_79B9_7F4A_7C15;
        for len in 0..600 {
            let mut buf = Vec::with_capacity(len);
            for _ in 0..len {
                state ^= state << 13;
                state ^= state >> 7;
                state ^= state << 17;
                buf.push((state & 0xFF) as u8);
            }
            let _ = sniff(&buf);
        }
    }
}
