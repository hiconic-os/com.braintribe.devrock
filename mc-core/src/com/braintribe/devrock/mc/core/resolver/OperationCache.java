// Licensed under the Apache License, Version 2.0.
package com.braintribe.devrock.mc.core.resolver;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import com.braintribe.utils.lcd.LazyInitialized;
/** Construct entries atomically; evaluate outside the map lock (recursive compiler loads). */
public final class OperationCache<K,V> {
 private final ConcurrentHashMap<K,LazyInitialized<V>> values = new ConcurrentHashMap<>();
 public V find(K key) { var value=values.get(key); return value==null?null:value.get(); }
 public V get(K key, Supplier<V> loader) { return values.computeIfAbsent(key, ignored -> new LazyInitialized<>(loader)).get(); }
}
