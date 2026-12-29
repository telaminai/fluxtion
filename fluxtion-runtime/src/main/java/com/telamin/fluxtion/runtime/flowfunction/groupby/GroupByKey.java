/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.groupby;

import com.telamin.fluxtion.runtime.context.buildtime.GeneratorNodeCollection;
import com.telamin.fluxtion.runtime.partition.LambdaReflection;
import lombok.Getter;
import lombok.ToString;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Constructs a compound key for using on group by constructs in a data flow. The key is composed using method references
 * of the type to be grouped by.
 *
 * @param <T> The type of data flow to create a key for
 */
@ToString(of = {"key", "name"})
public class GroupByKey<T> {
    public final List<LambdaReflection.SerializableFunction<T, ?>> accessors;
    public final transient List<Method> accessorsMethods;
    private final transient StringBuilder keyHolder = new StringBuilder();
    @Getter
    private final transient Class<T> valueClass;
    @Getter
    private transient String key;
    @Getter
    private transient T keyInstance;
    private transient final String name;

    public GroupByKey(List<LambdaReflection.SerializableFunction<T, ?>> accessorsToAdd) {
        this.accessors = new ArrayList<>();
        this.accessorsMethods = new ArrayList<>();
        String tmpName = "";
        for (LambdaReflection.SerializableFunction<T, ?> element : accessorsToAdd) {
            if (!accessors.contains(element)) {
                accessors.add(element);
                tmpName += "_" + element.method().getName();
                accessorsMethods.add(element.method());
            }
        }
        valueClass = (Class<T>) accessors.get(0).method().getDeclaringClass();
        name = valueClass.getName() + tmpName.substring(0, tmpName.length());
    }

    public GroupByKey(LambdaReflection.SerializableFunction<T, ?> accessor) {
        this(Arrays.asList(accessor));
    }

    @SafeVarargs
    public GroupByKey(LambdaReflection.SerializableFunction<T, ?>... accessorList) {
        this(Arrays.asList(accessorList));
    }

    /**
     * Closed-world constructor — {@code name} and {@code valueClass} are resolved
     * by the generator at build time, so this path performs no method-reference
     * introspection ({@code SerializedLambda}) on the accessors and is compatible
     * with native-image / TeaVM-WASM. {@code accessorsMethods} (used only by the
     * build-time {@code keyPresent} check) is left empty.
     */
    public GroupByKey(List<LambdaReflection.SerializableFunction<T, ?>> accessors, String name, Class<T> valueClass) {
        this.accessors = accessors;
        this.accessorsMethods = new ArrayList<>();
        this.valueClass = valueClass;
        this.name = name;
    }

    private GroupByKey(GroupByKey<T> toClone) {
        accessors = toClone.accessors;
        accessorsMethods = toClone.accessorsMethods;
        valueClass = toClone.getValueClass();
        name = toClone.name;
    }

    public static <T> LambdaReflection.SerializableFunction<T, GroupByKey<T>> build(LambdaReflection.SerializableFunction<T, ?> accessor) {
        GroupByKey<T> accessorKey = GeneratorNodeCollection.service().addOrReuse(new GroupByKey<>(accessor));
        return accessorKey::toKey;
    }

    @SafeVarargs
    public static <T> LambdaReflection.SerializableFunction<T, GroupByKey<T>> build(
            LambdaReflection.SerializableFunction<T, ?>... accessorList) {
        List<LambdaReflection.SerializableFunction<T, ?>> accessors = new ArrayList<>();
        accessors.addAll(Arrays.asList(accessorList));
        GroupByKey<T> accessorKey = GeneratorNodeCollection.service().addOrReuse(new GroupByKey<>(accessors));
        return accessorKey::toKey;
    }


    public boolean keyPresent(LambdaReflection.SerializableFunction<T, ?> keyToCheck) {
        return accessorsMethods.contains(keyToCheck.method());
    }

    public GroupByKey<T> toKey(T input) {
        //TODO add object pooling
        GroupByKey<T> cloned = new GroupByKey<>(this);
        cloned.keyHolder.setLength(0);
        cloned.keyInstance = input;
        for (int i = 0, accessorsSize = accessors.size(); i < accessorsSize; i++) {
            LambdaReflection.SerializableFunction<T, ?> accessor = accessors.get(i);
            cloned.keyHolder.append(accessor.apply(input).toString());
            cloned.keyHolder.append("_");
        }
        cloned.keyHolder.setLength(cloned.keyHolder.length() - 1);
        cloned.key = cloned.keyHolder.toString();
        return cloned;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;

        GroupByKey<?> that = (GroupByKey<?>) o;

        if (!valueClass.equals(that.valueClass)) return false;
        if (!Objects.equals(key, that.key)) return false;
        return name.equals(that.name);
    }

    @Override
    public int hashCode() {
        int result = valueClass.hashCode();
        result = 31 * result + (key != null ? key.hashCode() : 0);
        result = 31 * result + name.hashCode();
        return result;
    }

}
