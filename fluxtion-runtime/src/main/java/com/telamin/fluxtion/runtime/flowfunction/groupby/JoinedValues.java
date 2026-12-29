/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.groupby;

import com.telamin.fluxtion.runtime.flowfunction.helpers.HeldValues;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * What a join keeps of a side's value when it emits a key, so that a later value can be told from it, and whether that
 * tells every change.
 * <ul>
 *   <li>A value that cannot change: a String, a boxed primitive, a {@link BigInteger} or {@link BigDecimal}, a
 *   {@link UUID}, an enum constant, a {@code java.time} value, or a record whose components are all such values or
 *   primitives. It is kept as it is; the same object is the same value.</li>
 *   <li>A List, Set or Map that {@link HeldValues} copies, and a joined pair, is kept as a copy (a pair's sides as
 *   above). The copy tells every change when the members, a map's keys and values, a pair's sides, cannot change.</li>
 *   <li>Anything else, an object of the user's own included, is kept as it is: changed in place, it is still equal to
 *   itself.</li>
 * </ul>
 */
final class JoinedValues {

    private JoinedValues() {
    }

    /** A copy of a joined pair, made here, so that only it is ever reused as storage. */
    private static final class KeptPair extends MutableTuple<Object, Object> {
    }

    private static final int MAX_RECORD_DEPTH = 8;

    private static final ClassValue<Boolean> UNCHANGING = new ClassValue<Boolean>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return unchangingType(type, 0);
        }
    };

    /** Whether {@code value} cannot change: the same object is the same value. */
    static boolean unchanging(Object value) {
        return value == null || UNCHANGING.get(value.getClass());
    }

    private static boolean unchangingType(Class<?> type, int depth) {
        if (type.isPrimitive() || type == String.class || type == Integer.class || type == Long.class
                || type == Double.class || type == Float.class || type == Short.class || type == Byte.class
                || type == Character.class || type == Boolean.class || type == BigInteger.class
                || type == BigDecimal.class || type == UUID.class) {
            return true;
        }
        if (type.isEnum() || type.getSuperclass() != null && type.getSuperclass().isEnum()) {
            return true;
        }
        String name = type.getName();
        if (name.startsWith("java.time.") && name.indexOf('.', "java.time.".length()) < 0) {
            return true;
        }
        Class<?> superclass = type.getSuperclass();
        if (superclass == null || !superclass.getName().equals("java.lang.Record") || depth >= MAX_RECORD_DEPTH) {
            return false;
        }
        try {
            for (Field field : type.getDeclaredFields()) {
                if (!Modifier.isStatic(field.getModifiers()) && !unchangingType(field.getType(), depth + 1)) {
                    return false;
                }
            }
            return true;
        } catch (SecurityException e) {
            return false;
        }
    }

    /**
     * What to keep for {@code value}, reusing {@code kept} as storage when it is a copy of the same kind.
     *
     * @param value the value emitted
     * @param kept  what was kept for the value emitted before, or null
     * @return a copy, or the value itself
     */
    static Object keep(Object value, Object kept) {
        if (unchanging(value)) {
            return value;
        }
        if (value instanceof MutableTuple) {
            MutableTuple<?, ?> pair = (MutableTuple<?, ?>) value;
            KeptPair copy = kept instanceof KeptPair ? (KeptPair) kept : new KeptPair();
            copy.setFirst(keep(pair.getFirst(), copy.getFirst()));
            copy.setSecond(keep(pair.getSecond(), copy.getSecond()));
            return copy;
        }
        if (HeldValues.copies(value)) {
            return HeldValues.keep(value, kept);
        }
        return value;
    }

    /** Whether what {@link #keep} keeps for {@code value} tells every change made to it in place. */
    static boolean exact(Object value) {
        if (unchanging(value)) {
            return true;
        }
        if (value instanceof MutableTuple) {
            MutableTuple<?, ?> pair = (MutableTuple<?, ?>) value;
            return exact(pair.getFirst()) && exact(pair.getSecond());
        }
        if (!HeldValues.copies(value)) {
            return false;
        }
        if (value instanceof Map) {
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
                if (!unchanging(entry.getKey()) || !unchanging(entry.getValue())) {
                    return false;
                }
            }
            return true;
        }
        for (Object member : (Collection<?>) value) {
            if (!unchanging(member)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Whether a side's value changed since the join emitted it.
     *
     * @param emitted  the object the join emitted for the side, or null
     * @param kept     what {@link #keep} kept for it
     * @param exact    whether {@code kept} tells every change
     * @param now      the side's value now, or null
     * @param reported whether the side reported the key in a delta new to this call
     * @return true if the value changed
     */
    static boolean changed(Object emitted, Object kept, boolean exact, Object now, boolean reported) {
        if (emitted == null || now == null) {
            return emitted != now;
        }
        if (now != emitted) {
            return !now.equals(kept);
        }
        if (unchanging(now)) {
            return false;
        }
        if (kept != emitted && !HeldValues.same(now, kept)) {
            return true;
        }
        // equal to what was kept: unchanged if the copy tells every change, else the input's report decides
        return !(kept != emitted && exact) && reported;
    }
}
