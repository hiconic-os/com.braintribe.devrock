// Licensed under the Apache License, Version 2.0.
package com.braintribe.devrock.mc.api.context;

import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/** Operation-owned state. Factories must be short and must not acquire another state recursively. */
public final class OperationStates {
    public static final class Key<T> { private Key() {} }
    public static <T> Key<T> key() { return new Key<>(); }
    private final ConcurrentHashMap<Key<?>, Object> values = new ConcurrentHashMap<>();
    @SuppressWarnings("unchecked")
    public <T> T acquire(Key<T> key, Supplier<? extends T> factory) {
        return (T) values.computeIfAbsent(Objects.requireNonNull(key), ignored -> Objects.requireNonNull(factory.get()));
    }
}
