// Minimal JUnit-4-compatible shim used ONLY by tools/jvm-verify/run.sh in environments where
// Maven Central is unreachable. It lets the real app/src/test sources compile and run unchanged.
// The Android Gradle build uses the real junit:junit:4.13.2 and never sees this file.
package org.junit

@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.FUNCTION)
annotation class Test

class AssertionFailedError(message: String) : AssertionError(message)

object Assert {
    @JvmStatic fun fail(message: String = "failed"): Nothing = throw AssertionFailedError(message)
    @JvmStatic fun assertTrue(condition: Boolean) { if (!condition) fail("expected true") }
    @JvmStatic fun assertTrue(message: String, condition: Boolean) { if (!condition) fail(message) }
    @JvmStatic fun assertFalse(condition: Boolean) { if (condition) fail("expected false") }
    @JvmStatic fun assertFalse(message: String, condition: Boolean) { if (condition) fail(message) }
    @JvmStatic fun assertNull(value: Any?) { if (value != null) fail("expected null but was <$value>") }
    @JvmStatic fun assertNotNull(value: Any?) { if (value == null) fail("expected non-null") }
    @JvmStatic fun assertEquals(expected: Any?, actual: Any?) {
        if (expected != actual) fail("expected <$expected> but was <$actual>")
    }
    @JvmStatic fun assertEquals(message: String, expected: Any?, actual: Any?) {
        if (expected != actual) fail("$message: expected <$expected> but was <$actual>")
    }
    @JvmStatic fun assertSame(expected: Any?, actual: Any?) { if (expected !== actual) fail("not same") }
}
