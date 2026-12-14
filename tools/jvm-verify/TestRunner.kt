// Reflective runner for @org.junit.Test methods (see Junit4Shim.kt). Prints a JUnit-like report
// and exits non-zero on any failure.
import kotlin.system.exitProcess

fun main(args: Array<String>) {
    var passed = 0
    val failures = mutableListOf<String>()
    for (className in args) {
        val cls = Class.forName(className)
        val methods = cls.declaredMethods.filter { it.isAnnotationPresent(org.junit.Test::class.java) }.sortedBy { it.name }
        for (m in methods) {
            val instance = cls.getDeclaredConstructor().newInstance()
            try {
                m.invoke(instance)
                passed++
                println("PASS  ${cls.simpleName}.${m.name}")
            } catch (e: java.lang.reflect.InvocationTargetException) {
                val cause = e.targetException
                failures += "${cls.simpleName}.${m.name}: ${cause::class.simpleName}: ${cause.message}"
                println("FAIL  ${cls.simpleName}.${m.name}: ${cause::class.simpleName}: ${cause.message}")
            }
        }
    }
    println("\n$passed passed, ${failures.size} failed")
    if (failures.isNotEmpty()) exitProcess(1)
}
