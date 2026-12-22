package com.interstellartravel.client;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Locale;

/**
 * 客户端读取「别人的类」字段的小工具。
 *
 * <p>背景：{@code tile} 包与 {@code entity} 包由其它人并行编写，本渲染 / GUI 层
 * 只被告知「都继承 TileEntity 且实现 ICapabilityProvider」以及
 * {@code EntityRocket} 的大致形状。为了让本层<b>不因为对端多一个方法、
 * 少一个方法而编译失败</b>，所有可选字段 / 方法都通过反射按候选名查找，
 * 找不到就退回默认值。</p>
 *
 * <p>查找顺序：{@code 给定类型 -> 父类 -> 接口的 default 方法}，
 * 支持 {@code getX} / {@code isX} / 直接字段名三种写法。</p>
 */
public final class TileData {

    private TileData() {}

    /** 按候选方法名读取 double。 */
    public static double d(Object target, double fallback, String... methodNames) {
        final Object v = invoke(target, methodNames);
        if (v instanceof Number) {
            return ((Number) v).doubleValue();
        }
        if (v instanceof Boolean) {
            return ((Boolean) v) ? 1.0D : 0.0D;
        }
        return fallback;
    }

    /** 按候选方法名读取 long。 */
    public static long l(Object target, long fallback, String... methodNames) {
        final Object v = invoke(target, methodNames);
        if (v instanceof Number) {
            return ((Number) v).longValue();
        }
        return fallback;
    }

    /** 按候选方法名读取 int。 */
    public static int i(Object target, int fallback, String... methodNames) {
        final Object v = invoke(target, methodNames);
        if (v instanceof Number) {
            return ((Number) v).intValue();
        }
        return fallback;
    }

    /** 按候选方法名读取 boolean。 */
    public static boolean b(Object target, boolean fallback, String... methodNames) {
        final Object v = invoke(target, methodNames);
        if (v instanceof Boolean) {
            return ((Boolean) v).booleanValue();
        }
        if (v instanceof Number) {
            return ((Number) v).doubleValue() != 0.0D;
        }
        return fallback;
    }

    /** 按候选方法名读取对象。 */
    public static Object o(Object target, String... methodNames) {
        return invoke(target, methodNames);
    }

    /** 按候选名读取 String。 */
    public static String s(Object target, String fallback, String... methodNames) {
        final Object v = invoke(target, methodNames);
        return v instanceof String ? (String) v : fallback;
    }

    /** 是否至少有一个候选方法 / 字段存在（用于判断对端到底实现了什么）。 */
    public static boolean has(Object target, String... methodNames) {
        return invoke(target, methodNames) != null;
    }

    /* ------------------------------------------------------------------ */

    /**
     * 依次尝试：
     * <ol>
     *   <li>无参方法 {@code name}；</li>
     *   <li>{@code get} + 首字母大写；</li>
     *   <li>{@code is} + 首字母大写；</li>
     *   <li>同名字段（含父类私有字段）。</li>
     * </ol>
     */
    private static Object invoke(Object target, String... methodNames) {
        if (target == null || methodNames == null) {
            return null;
        }
        for (String raw : methodNames) {
            if (raw == null || raw.isEmpty()) {
                continue;
            }
            final String[] candidates = new String[] {
                    raw, "get" + capitalize(raw), "is" + capitalize(raw)
            };
            for (String name : candidates) {
                final Object byMethod = callMethod(target, name);
                if (byMethod != null) {
                    return byMethod;
                }
            }
            final Object byField = readField(target, raw);
            if (byField != null) {
                return byField;
            }
        }
        return null;
    }

    private static Object callMethod(Object target, String name) {
        Class<?> type = target.getClass();
        while (type != null && type != Object.class) {
            try {
                final Method method = type.getDeclaredMethod(name);
                if (method.getParameterTypes().length == 0
                        && method.getReturnType() != void.class) {
                    method.setAccessible(true);
                    return method.invoke(target);
                }
            } catch (NoSuchMethodException ignored) {
                // 继续往父类找
            } catch (Throwable ignored) {
                // 访问失败：当作不存在
                return null;
            }
            type = type.getSuperclass();
        }
        return null;
    }

    private static Object readField(Object target, String name) {
        Class<?> type = target.getClass();
        while (type != null && type != Object.class) {
            try {
                final Field field = type.getDeclaredField(name);
                if (!Modifier.isStatic(field.getModifiers())) {
                    field.setAccessible(true);
                    return field.get(target);
                }
            } catch (NoSuchFieldException ignored) {
                // 继续往父类找
            } catch (Throwable ignored) {
                return null;
            }
            type = type.getSuperclass();
        }
        return null;
    }

    private static String capitalize(String value) {
        if (value.isEmpty()) {
            return value;
        }
        return value.substring(0, 1).toUpperCase(Locale.ROOT) + value.substring(1);
    }
}
