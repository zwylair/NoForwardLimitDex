package org.zwylair.nfldex

import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XC_MethodHook.MethodHookParam
import de.robv.android.xposed.XposedBridge
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.Optional
import java.util.concurrent.ConcurrentHashMap
import kotlin.properties.ReadOnlyProperty
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

val methodsCache: ConcurrentHashMap<String, Optional<Method>> = ConcurrentHashMap()
val fieldsCache: ConcurrentHashMap<String, Optional<Field>> = ConcurrentHashMap()
val classesCache: ConcurrentHashMap<String, Class<*>> = ConcurrentHashMap()
val classesNotFound: MutableSet<String> = ConcurrentHashMap.newKeySet()

fun hook(method: Method, hookInstance: XC_MethodHook) =
    PluginCore.unhookObjs.add(XposedBridge.hookMethod(method, hookInstance))

fun Method.hook(
    before: ((MethodHookParam) -> Unit)? = null,
    after: ((MethodHookParam) -> Unit)? = null,
) = hook(this, object : XC_MethodHook() {
    override fun beforeHookedMethod(param: MethodHookParam) {
        before?.let { runLogged("$name.beforeHookedMethod") { it(param) } }
    }

    override fun afterHookedMethod(param: MethodHookParam) {
        after?.let { runLogged("$name.afterHookedMethod") { it(param) } }
    }
})

fun Method.before(callable: (MethodHookParam) -> Unit) = hook(before = callable)

fun Method.after(callable: (MethodHookParam) -> Unit) = hook(after = callable)

fun Class<*>.afterConstructors(callable: (MethodHookParam) -> Unit) =
    PluginCore.unhookObjs.addAll(XposedBridge.hookAllConstructors(this, object : XC_MethodHook() {
        override fun afterHookedMethod(param: MethodHookParam) {
            runLogged("$name.<init>") { callable(param) }
        }
    }))

inline fun runLogged(where: String, block: () -> Unit) {
    try {
        block()
    } catch (e: Throwable) {
        PluginCore.log("An error occurred in $where:", exception = e)
    }
}

@Suppress("UNCHECKED_CAST")
fun <T> MethodHookParam.self() = thisObject as T

inline fun <reified T> MethodHookParam.arg(index: Int) = args[index] as? T

fun findClass(className: String): Class<*>? {
    if (className in classesNotFound) return null

    return classesCache[className]
        ?: runCatching { Class.forName(className) }
            .getOrNull()?.also { classesCache[className] = it }
    ?: run {
        classesNotFound.add(className)
        PluginCore.log("Class '$className' not found.")
        null
    }
}

fun Any.findField(fieldName: String): Field? {
    return try {
        val cacheKey = "${this.javaClass.name}#$fieldName"
        val optionalField = fieldsCache.getOrPut(cacheKey) {
            var currentClass: Class<*>? = this.javaClass
            var field: Field? = null

            while (field == null && currentClass != null) {
                try { field = currentClass.getDeclaredField(fieldName)  }
                catch (_: NoSuchFieldException) { currentClass = currentClass.superclass }
            }

            field?.apply { isAccessible = true }
                ?: run {
                    PluginCore.log("Field '$fieldName' not found in ${this.javaClass.name} hierarchy.")
                    null
                }

            Optional.ofNullable(field)
        }
        optionalField.orElse(null)
    } catch (e: Exception) {
        PluginCore.log("An error occurred while getting field '$fieldName':", exception = e)
        null
    }
}

fun Any.getFieldValue(fieldName: String): Any? =
    this.findField(fieldName)?.get(this)

fun Any.setFieldValue(fieldName: String, value: Any?) =
    this.findField(fieldName)?.set(this, value)

fun Any.findMethod(methodName: String, argsCount: Int = 0): Method? {
    val targetClass: Class<*> = if (this is Class<*>) this else this.javaClass
    val cacheKey = "${targetClass.name}#$methodName($argsCount)"

    return methodsCache.getOrPut(cacheKey) {
        Optional.ofNullable(
            targetClass.declaredMethods.firstOrNull {
                it.name == methodName && it.parameterCount == argsCount
            }?.apply { isAccessible = true }
        )
    }.orElseGet {
        PluginCore.log("Method '$methodName' ($argsCount args) not found for class ${targetClass.name}.")
        null
    }
}

fun Class<*>.findMaxArgsMethod(methodName: String): Method? {
    val cacheKey = "$name#$methodName(max)"

    return methodsCache.getOrPut(cacheKey) {
        Optional.ofNullable(
            declaredMethods
                .filter { it.name == methodName }
                .maxByOrNull { it.parameterCount }
                ?.apply { isAccessible = true }
        )
    }.orElseGet {
        PluginCore.log("Method '$methodName' not found for class $name.")
        null
    }
}

fun Class<*>.findMethods(methodName: String): List<Method> =
    declaredMethods
        .filter { it.name == methodName }
        .onEach { it.isAccessible = true }
        .also { if (it.isEmpty()) PluginCore.log("No methods named '$methodName' in class $name.") }

fun Any.safeInvoke(methodName: String, argsCount: Int = 0, vararg args: Any?) =
    this.findMethod(methodName, argsCount)?.invoke(this, *args)

@Suppress("UNCHECKED_CAST")
fun <V> field(name: String? = null) = object : ReadWriteProperty<Any, V> {
    private fun fieldOf(thisRef: Any, property: KProperty<*>) = (name ?: property.name).let {
        thisRef.findField(it) ?: error("Field '$it' not found in ${thisRef.javaClass.name}")
    }

    override fun getValue(thisRef: Any, property: KProperty<*>) = fieldOf(thisRef, property).get(thisRef) as V

    override fun setValue(thisRef: Any, property: KProperty<*>, value: V) =
        fieldOf(thisRef, property).set(thisRef, value)
}

class BoundMethod(private val target: Any, private val method: Method) {
    operator fun invoke(vararg args: Any?): Any? = method.invoke(target, *args)

    fun original(vararg args: Any?): Any? = XposedBridge.invokeOriginalMethod(method, target, args)
}

inline fun <reified R : Any> method(name: String, argsCount: Int) = ReadOnlyProperty<R, BoundMethod> { thisRef, _ ->
    BoundMethod(thisRef, R::class.java.findMethod(name, argsCount) ?: error("Method '$name' not found in ${R::class.java.name}"))
}

inline fun <reified R : Any> maxArgsMethod(name: String) = ReadOnlyProperty<R, BoundMethod> { thisRef, _ ->
    BoundMethod(thisRef, R::class.java.findMaxArgsMethod(name) ?: error("Method '$name' not found in ${R::class.java.name}"))
}

fun clearReflectionCache() {
    methodsCache.clear()
    fieldsCache.clear()
    classesCache.clear()
}