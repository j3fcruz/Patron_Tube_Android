//! JNI surface for `com.patronhubdevs.tube.nativecore.NativeBridge` (Kotlin object with
//! `@JvmStatic external` functions).
//!
//! Boundary rules:
//! * Every entry point is wrapped in `catch_unwind`; a panic never crosses FFI.
//! * Every failure maps to a safe "reject" value (null / -1 / false / Unknown / "").
//! * Inputs are length-bounded before any processing.

use std::panic::{catch_unwind, AssertUnwindSafe};

use jni::objects::{JByteArray, JClass, JString};
use jni::sys::{jboolean, jint, jlong, jstring, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;

use crate::{duration, query, sniff, youtube_ref, MAX_INPUT_CHARS};

fn read_string(env: &mut JNIEnv<'_>, s: &JString<'_>) -> Option<String> {
    if s.is_null() {
        return None;
    }
    let value: String = env.get_string(s).ok()?.into();
    if value.chars().count() > MAX_INPUT_CHARS {
        return None;
    }
    Some(value)
}

fn new_jstring(env: &mut JNIEnv<'_>, value: &str) -> jstring {
    env.new_string(value).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_patronhubdevs_tube_nativecore_NativeBridge_nativeExtractVideoId<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    input: JString<'local>,
) -> jstring {
    catch_unwind(AssertUnwindSafe(|| {
        let Some(text) = read_string(&mut env, &input) else {
            return std::ptr::null_mut();
        };
        match youtube_ref::extract_video_id(&text) {
            Some(id) => new_jstring(&mut env, &id),
            None => std::ptr::null_mut(),
        }
    }))
    .unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_patronhubdevs_tube_nativecore_NativeBridge_nativeIsYouTubeHost<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    host: JString<'local>,
) -> jboolean {
    // Fail closed: on any error, report "is YouTube" so the item is refused by the
    // independent-media guard.
    catch_unwind(AssertUnwindSafe(|| match read_string(&mut env, &host) {
        Some(h) if youtube_ref::is_youtube_host(&h) => JNI_TRUE,
        Some(_) => JNI_FALSE,
        None => JNI_TRUE,
    }))
    .unwrap_or(JNI_TRUE)
}

#[no_mangle]
pub extern "system" fn Java_com_patronhubdevs_tube_nativecore_NativeBridge_nativeParseDurationSeconds<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    input: JString<'local>,
) -> jlong {
    catch_unwind(AssertUnwindSafe(|| {
        read_string(&mut env, &input)
            .and_then(|s| duration::parse_iso8601_seconds(&s))
            .and_then(|v| i64::try_from(v).ok())
            .unwrap_or(-1)
    }))
    .unwrap_or(-1)
}

#[no_mangle]
pub extern "system" fn Java_com_patronhubdevs_tube_nativecore_NativeBridge_nativeNormalizeQuery<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    input: JString<'local>,
) -> jstring {
    catch_unwind(AssertUnwindSafe(|| {
        let normalized = read_string(&mut env, &input).map(|s| query::normalize_query(&s)).unwrap_or_default();
        new_jstring(&mut env, &normalized)
    }))
    .unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_patronhubdevs_tube_nativecore_NativeBridge_nativeQueryKey<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    input: JString<'local>,
) -> jstring {
    catch_unwind(AssertUnwindSafe(|| {
        let key = read_string(&mut env, &input).map(|s| query::query_key(&s)).unwrap_or_default();
        new_jstring(&mut env, &key)
    }))
    .unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_patronhubdevs_tube_nativecore_NativeBridge_nativeSniffMedia<'local>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    header: JByteArray<'local>,
) -> jint {
    catch_unwind(AssertUnwindSafe(|| {
        if header.is_null() {
            return sniff::MediaKind::Unknown as jint;
        }
        let len = env.get_array_length(&header).unwrap_or(0).max(0) as usize;
        let take = len.min(sniff::MAX_HEADER_BYTES);
        let mut buf = vec![0i8; take];
        if take > 0 && env.get_byte_array_region(&header, 0, &mut buf).is_err() {
            return sniff::MediaKind::Unknown as jint;
        }
        let bytes: Vec<u8> = buf.into_iter().map(|b| b as u8).collect();
        sniff::sniff(&bytes) as jint
    }))
    .unwrap_or(sniff::MediaKind::Unknown as jint)
}

#[no_mangle]
pub extern "system" fn Java_com_patronhubdevs_tube_nativecore_NativeBridge_nativeCoreVersion<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
) -> jstring {
    new_jstring(&mut env, env!("CARGO_PKG_VERSION"))
}
