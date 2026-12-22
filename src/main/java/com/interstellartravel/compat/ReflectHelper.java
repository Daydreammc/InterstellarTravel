package com.interstellartravel.compat;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.interstellartravel.InterstellarTravel;
import com.interstellartravel.Tags;

/**
 * 兼容层专用的<b>反射工具</b>（设定文档十七、模组兼容性）。
 *
 * <h2>为什么整个兼容层都用反射</h2>
 * <p>真实 Galacticraft / Mekanism / CraftTweaker 的 jar 不一定存在于编译环境
 * （见 {@code build.gradle} 的 {@code useRealGalacticraft} 开关与 {@code src/apistubs}）。
 * 因此本模组<b>绝不</b> {@code import micdoodle8.*} 或任何第三方模组的类：所有跨模组调用
 * 一律经过本类。这样即使运行时一个兼容模组都没有，本模组依然能正常编译、加载并启动。</p>
 *
 * <h2>设计约定</h2>
 * <ul>
 *   <li><b>静默失败</b>：查找类 / 字段 / 方法 / 调用失败一律返回 {@code null}（或 {@code false}），
 *       只写 debug 日志，绝不抛出异常打断加载；</li>
 *   <li><b>全部缓存</b>：{@link Class}、{@link Method}、{@link Field}、{@link Constructor} 都带缓存，
 *       找不到的结果也缓存（负缓存），避免每 tick 重复做昂贵的反射查找；</li>
 *   <li><b>容忍签名差异</b>：第三方模组的不同版本经常出现 {@code int} / {@code Integer}、
 *       {@code EntityPlayer} / {@code Entity} 这类差异，{@link #findMethod} 会在精确匹配失败后
 *       做一次「基本类型装箱 + 子类型」的模糊匹配；</li>
 *   <li><b>容忍命名差异</b>：同一语义的 getter 在不同版本里名字不同，调用方可以传入多个候选名
 *       （见 {@link #invokeFirst}）。</li>
 * </ul>
 */
public final class ReflectHelper {

    private ReflectHelper() {}

    /* =====================================================================
     *  缓存
     * ===================================================================== */

    private static final Map<String, Class<?>> CLASS_CACHE = new ConcurrentHashMap<String, Class<?>>();
    private static final Set<String> MISSING_CLASSES =
            Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    private static final Map<String, Method> METHOD_CACHE = new ConcurrentHashMap<String, Method>();
    private static final Set<String> MISSING_METHODS =
            Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    private static final Map<String, Field> FIELD_CACHE = new ConcurrentHashMap<String, Field>();
    private static final Set<String> MISSING_FIELDS =
            Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    private static final Map<String, Constructor<?>> CTOR_CACHE =
            new ConcurrentHashMap<String, Constructor<?>>();

    private static final Class<?>[] NO_SIG = new Class<?>[0];
    private static final Object[] NO_ARGS = new Object[0];

    /* =====================================================================
     *  类
     * ===================================================================== */

    /**
     * 查找类。找不到返回 {@code null}（结果会被负缓存）。
     *
     * <p>先试本模组的类加载器，再试线程上下文类加载器——某些模组（尤其是
     * Coremod / 独立 ClassLoader 的模组）的类只在后者可见。</p>
     */
    public static Class<?> findClass(String className) {
        if (className == null || className.isEmpty()) {
            return null;
        }
        final Class<?> cached = CLASS_CACHE.get(className);
        if (cached != null) {
            return cached;
        }
        if (MISSING_CLASSES.contains(className)) {
            return null;
        }
        Class<?> found = loadClass(className, ReflectHelper.class.getClassLoader());
        if (found == null) {
            found = loadClass(className, Thread.currentThread().getContextClassLoader());
        }
        if (found == null) {
            MISSING_CLASSES.add(className);
            debug("未找到类 " + className);
            return null;
        }
        CLASS_CACHE.put(className, found);
        return found;
    }

    private static Class<?> loadClass(String className, ClassLoader loader) {
        if (loader == null) {
            return null;
        }
        try {
            // initialize = false：只做加载，不触发静态初始化，避免兼容模组的初始化副作用
            return Class.forName(className, false, loader);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** 类是否存在（{@code findClass} 的布尔包装）。 */
    public static boolean classExists(String className) {
        return findClass(className) != null;
    }

    /* =====================================================================
     *  字段
     * ===================================================================== */

    /** 查找字段（含父类）。找不到返回 {@code null}。 */
    public static Field findField(Class<?> owner, String name) {
        if (owner == null || name == null) {
            return null;
        }
        final String key = owner.getName() + '#' + name;
        final Field cached = FIELD_CACHE.get(key);
        if (cached != null) {
            return cached;
        }
        if (MISSING_FIELDS.contains(key)) {
            return null;
        }
        for (Class<?> c = owner; c != null; c = c.getSuperclass()) {
            try {
                final Field field = c.getDeclaredField(name);
                try {
                    field.setAccessible(true);
                } catch (Throwable ignored) {
                    // 只读场景下 setAccessible 失败不致命，继续用
                }
                FIELD_CACHE.put(key, field);
                return field;
            } catch (Throwable ignored) {
                // 继续往父类找
            }
        }
        MISSING_FIELDS.add(key);
        debug("未找到字段 " + key);
        return null;
    }

    /** 读取静态字段。 */
    public static Object getStaticField(Class<?> owner, String name) {
        final Field field = findField(owner, name);
        if (field == null) {
            return null;
        }
        try {
            return field.get(null);
        } catch (Throwable t) {
            debug("读取静态字段失败 " + owner.getName() + '#' + name + " : " + rootMessage(t));
            return null;
        }
    }

    /** 读取静态字段（按类名）。 */
    public static Object getStaticField(String className, String name) {
        return getStaticField(findClass(className), name);
    }

    /** 读取实例字段。 */
    public static Object getField(Object target, String name) {
        if (target == null) {
            return null;
        }
        final Field field = findField(target.getClass(), name);
        if (field == null) {
            return null;
        }
        try {
            return field.get(target);
        } catch (Throwable t) {
            debug("读取字段失败 " + target.getClass().getName() + '#' + name + " : " + rootMessage(t));
            return null;
        }
    }

    /**
     * 写入字段（含父类），会自动做数值类型转换（{@code Integer -> double} 等）。
     *
     * @return 是否写入成功
     */
    public static boolean setField(Object target, String name, Object value) {
        if (target == null || name == null) {
            return false;
        }
        final Field field = findField(target.getClass(), name);
        if (field == null) {
            return false;
        }
        try {
            field.set(target, coerce(field.getType(), value));
            return true;
        } catch (Throwable t) {
            debug("写入字段失败 " + target.getClass().getName() + '#' + name + " : " + rootMessage(t));
            return false;
        }
    }

    /* =====================================================================
     *  方法
     * ===================================================================== */

    /**
     * 查找方法。精确签名匹配失败时会做一次模糊匹配
     * （基本类型装箱、实参为形参子类型），因此可以安全地传 {@code int.class} 去匹配 {@code Integer}。
     */
    public static Method findMethod(Class<?> owner, String name, Class<?>[] sig) {
        if (owner == null || name == null) {
            return null;
        }
        final Class<?>[] signature = sig == null ? NO_SIG : sig;
        final String key = key(owner, name, signature);
        final Method cached = METHOD_CACHE.get(key);
        if (cached != null) {
            return cached;
        }
        if (MISSING_METHODS.contains(key)) {
            return null;
        }
        final Method found = lookupMethod(owner, name, signature);
        if (found == null) {
            MISSING_METHODS.add(key);
            debug("未找到方法 " + key);
            return null;
        }
        METHOD_CACHE.put(key, found);
        return found;
    }

    /** 方法是否存在。 */
    public static boolean hasMethod(Class<?> owner, String name, Class<?>[] sig) {
        return findMethod(owner, name, sig) != null;
    }

    private static Method lookupMethod(Class<?> owner, String name, Class<?>[] sig) {
        // 1) 精确匹配（含继承的 public 方法）
        try {
            return prepare(owner.getMethod(name, sig));
        } catch (Throwable ignored) {
            // 继续
        }
        // 2) 声明方法，沿继承链查找
        for (Class<?> c = owner; c != null; c = c.getSuperclass()) {
            try {
                return prepare(c.getDeclaredMethod(name, sig));
            } catch (Throwable ignored) {
                // 继续
            }
        }
        // 3) 模糊匹配：先看类层次里的声明方法，再看接口
        for (Class<?> c = owner; c != null; c = c.getSuperclass()) {
            final Method fuzzy = fuzzyMatch(c.getDeclaredMethods(), name, sig);
            if (fuzzy != null) {
                return prepare(fuzzy);
            }
        }
        for (Class<?> c = owner; c != null; c = c.getSuperclass()) {
            for (Class<?> itf : c.getInterfaces()) {
                final Method fuzzy = fuzzyMatch(itf.getMethods(), name, sig);
                if (fuzzy != null) {
                    return prepare(fuzzy);
                }
            }
        }
        // 4) 最后再看一遍全部 public 方法
        return prepare(fuzzyMatch(owner.getMethods(), name, sig));
    }

    private static Method prepare(Method method) {
        if (method == null) {
            return null;
        }
        try {
            method.setAccessible(true);
        } catch (Throwable ignored) {
            // 公开方法不需要 setAccessible；失败也不致命
        }
        return method;
    }

    private static Method fuzzyMatch(Method[] candidates, String name, Class<?>[] sig) {
        if (candidates == null) {
            return null;
        }
        Method fallback = null;
        for (Method candidate : candidates) {
            if (!candidate.getName().equals(name)) {
                continue;
            }
            final Class<?>[] params = candidate.getParameterTypes();
            if (params.length != sig.length) {
                continue;
            }
            if (accepts(params, sig)) {
                // 静态方法优先（调用方通常明确知道是静态还是实例）
                if (java.lang.reflect.Modifier.isStatic(candidate.getModifiers())) {
                    return candidate;
                }
                if (fallback == null) {
                    fallback = candidate;
                }
            }
        }
        return fallback;
    }

    private static boolean accepts(Class<?>[] params, Class<?>[] sig) {
        for (int i = 0; i < params.length; i++) {
            final Class<?> param = box(params[i]);
            final Class<?> arg = sig[i];
            if (arg == null) {
                // 传 null 实参只能匹配引用类型形参
                if (params[i].isPrimitive()) {
                    return false;
                }
                continue;
            }
            if (!param.isAssignableFrom(box(arg))) {
                return false;
            }
        }
        return true;
    }

    /* =====================================================================
     *  调用
     * ===================================================================== */

    /**
     * 调用实例方法。失败返回 {@code null}。
     *
     * <p>注意：目标方法本身返回 {@code null} 时也返回 {@code null}，
     * 因此「想区分调用失败」请先用 {@link #hasMethod} 判断。</p>
     */
    public static Object invoke(Object target, String method, Class<?>[] sig, Object[] args) {
        if (target == null || method == null) {
            return null;
        }
        final Method found = findMethod(target.getClass(), method, sig);
        if (found == null) {
            return null;
        }
        try {
            return found.invoke(target, args == null ? NO_ARGS : args);
        } catch (Throwable t) {
            debug("调用失败 " + target.getClass().getName() + '#' + method + " : " + rootMessage(t));
            return null;
        }
    }

    /** 调用静态方法。 */
    public static Object invokeStatic(Class<?> owner, String method, Class<?>[] sig, Object[] args) {
        if (owner == null || method == null) {
            return null;
        }
        final Method found = findMethod(owner, method, sig);
        if (found == null) {
            return null;
        }
        try {
            return found.invoke(null, args == null ? NO_ARGS : args);
        } catch (Throwable t) {
            debug("静态调用失败 " + owner.getName() + '#' + method + " : " + rootMessage(t));
            return null;
        }
    }

    /** 调用静态方法（按类名）。 */
    public static Object invokeStatic(String className, String method, Class<?>[] sig, Object[] args) {
        return invokeStatic(findClass(className), method, sig, args);
    }

    /** 无参实例调用。 */
    public static Object invokeNoArg(Object target, String method) {
        return invoke(target, method, NO_SIG, NO_ARGS);
    }

    /** 无参静态调用。 */
    public static Object invokeNoArgStatic(Class<?> owner, String method) {
        return invokeStatic(owner, method, NO_SIG, NO_ARGS);
    }

    /**
     * 依次尝试多个候选方法名，返回第一个「调用成功且结果非 null」的值。
     *
     * <p>第三方模组同一语义的 getter 在不同版本里常常改名（例如
     * {@code getName} / {@code getTranslationKey} / {@code getTranslationKey}），
     * 用本方法可以一次覆盖所有候选。</p>
     */
    public static Object invokeFirst(Object target, String[] methodNames, Class<?>[] sig, Object[] args) {
        if (target == null || methodNames == null) {
            return null;
        }
        for (String name : methodNames) {
            if (!hasMethod(target.getClass(), name, sig)) {
                continue;
            }
            final Object result = invoke(target, name, sig, args);
            if (result != null) {
                return result;
            }
        }
        return null;
    }

    /** 依次尝试多个候选方法名（无参）。 */
    public static Object invokeFirst(Object target, String... methodNames) {
        return invokeFirst(target, methodNames, NO_SIG, NO_ARGS);
    }

    /** 构造实例。 */
    public static Object newInstance(Class<?> owner, Class<?>[] sig, Object[] args) {
        if (owner == null) {
            return null;
        }
        final Class<?>[] signature = sig == null ? NO_SIG : sig;
        final String key = key(owner, "<init>", signature);
        try {
            Constructor<?> ctor = CTOR_CACHE.get(key);
            if (ctor == null) {
                ctor = owner.getDeclaredConstructor(signature);
                try {
                    ctor.setAccessible(true);
                } catch (Throwable ignored) {
                    // 忽略
                }
                CTOR_CACHE.put(key, ctor);
            }
            return ctor.newInstance(args == null ? NO_ARGS : args);
        } catch (Throwable t) {
            debug("构造失败 " + key + " : " + rootMessage(t));
            return null;
        }
    }

    /* =====================================================================
     *  取值转换
     * ===================================================================== */

    public static String asString(Object value, String fallback) {
        if (value == null) {
            return fallback;
        }
        final String s = String.valueOf(value);
        return s.isEmpty() ? fallback : s;
    }

    public static int asInt(Object value, int fallback) {
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        if (value instanceof Boolean) {
            return ((Boolean) value) ? 1 : 0;
        }
        return fallback;
    }

    public static long asLong(Object value, long fallback) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        return fallback;
    }

    public static double asDouble(Object value, double fallback) {
        if (value instanceof Number) {
            return ((Number) value).doubleValue();
        }
        return fallback;
    }

    public static float asFloat(Object value, float fallback) {
        if (value instanceof Number) {
            return ((Number) value).floatValue();
        }
        return fallback;
    }

    public static boolean asBoolean(Object value, boolean fallback) {
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if (value instanceof Number) {
            return ((Number) value).doubleValue() != 0.0D;
        }
        return fallback;
    }

    /**
     * 把任意对象规整成 {@link List}：
     * {@link Collection} 直接拷贝，数组逐个取出，单个对象包成单元素列表。
     */
    public static List<Object> asList(Object value) {
        final List<Object> result = new ArrayList<Object>();
        if (value == null) {
            return result;
        }
        if (value instanceof Collection) {
            result.addAll((Collection<?>) value);
            return result;
        }
        if (value instanceof Iterable) {
            for (Object element : (Iterable<?>) value) {
                result.add(element);
            }
            return result;
        }
        if (value.getClass().isArray()) {
            final int length = Array.getLength(value);
            for (int i = 0; i < length; i++) {
                result.add(Array.get(value, i));
            }
            return result;
        }
        if (value instanceof Map) {
            result.addAll(((Map<?, ?>) value).values());
            return result;
        }
        result.add(value);
        return result;
    }

    /** 把任意对象规整成 {@link Collection}（内部就是 {@link #asList}）。 */
    public static Collection<Object> asCollection(Object value) {
        return asList(value);
    }

    /* =====================================================================
     *  日志
     * ===================================================================== */

    /** 静默失败时的 debug 日志（文档十七：缺失时优雅降级，不打断加载）。 */
    public static void debug(String message) {
        logger().debug("[兼容层/反射] {}", message);
    }

    public static void warn(String message) {
        logger().warn("[兼容层/反射] {}", message);
    }

    private static Logger logger() {
        final Logger modLogger = InterstellarTravel.logger;
        return modLogger != null ? modLogger : LogManager.getLogger(Tags.MODID);
    }

    /* =====================================================================
     *  内部工具
     * ===================================================================== */

    private static String key(Class<?> owner, String name, Class<?>[] sig) {
        final StringBuilder sb = new StringBuilder(owner.getName()).append('#').append(name).append('(');
        for (int i = 0; i < sig.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(sig[i] == null ? "?" : sig[i].getName());
        }
        return sb.append(')').toString();
    }

    private static Class<?> box(Class<?> type) {
        if (type == null || !type.isPrimitive()) {
            return type;
        }
        if (type == int.class) {
            return Integer.class;
        }
        if (type == long.class) {
            return Long.class;
        }
        if (type == double.class) {
            return Double.class;
        }
        if (type == float.class) {
            return Float.class;
        }
        if (type == boolean.class) {
            return Boolean.class;
        }
        if (type == short.class) {
            return Short.class;
        }
        if (type == byte.class) {
            return Byte.class;
        }
        if (type == char.class) {
            return Character.class;
        }
        return type;
    }

    private static Object coerce(Class<?> type, Object value) {
        if (value == null || type.isInstance(value)) {
            return value;
        }
        if (value instanceof Number) {
            final Number number = (Number) value;
            if (type == double.class || type == Double.class) {
                return number.doubleValue();
            }
            if (type == float.class || type == Float.class) {
                return number.floatValue();
            }
            if (type == int.class || type == Integer.class) {
                return number.intValue();
            }
            if (type == long.class || type == Long.class) {
                return number.longValue();
            }
            if (type == short.class || type == Short.class) {
                return number.shortValue();
            }
            if (type == byte.class || type == Byte.class) {
                return number.byteValue();
            }
        }
        if (value instanceof Boolean && (type == boolean.class || type == Boolean.class)) {
            return value;
        }
        return value;
    }

    private static String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        final String message = current.getMessage();
        return current.getClass().getSimpleName() + (message == null ? "" : ": " + message);
    }
}
