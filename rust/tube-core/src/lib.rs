//! PatronHubDevs Tube deterministic core.
//!
//! Scope (deliberately narrow — see ARCHITECTURE.md "Rust boundary"):
//! * `youtube_ref` — strict parsing of untrusted shared text / links into YouTube
//!   video IDs, and YouTube host classification used by the playback-isolation guard.
//! * `duration`    — ISO-8601 duration parsing for YouTube `contentDetails.duration`.
//! * `query`       — search query normalisation and de-duplication keys.
//! * `sniff`       — media container signature detection for user-imported local files.
//!
//! Nothing here performs I/O, networking, or touches Android lifecycle/UI/OAuth.
//! Kotlin is the authoritative application layer; it calls these functions through
//! the JNI bridge in `jni_bridge` (feature `android`).

#![forbid(unsafe_op_in_unsafe_fn)]
#![deny(clippy::unwrap_used, clippy::expect_used, clippy::panic)]

pub mod duration;
pub mod query;
pub mod sniff;
pub mod youtube_ref;

#[cfg(feature = "android")]
mod jni_bridge;

/// Hard upper bound for any string input accepted by this crate.
pub const MAX_INPUT_CHARS: usize = 4096;
