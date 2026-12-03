// Licensed under the Apache License, Version 2.0.
package com.braintribe.devrock.mc.api.context;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.function.Consumer;
import com.braintribe.common.attribute.TypeSafeAttribute;

/** Optional caller-owned timing. Samples overlap/nest; elapsed times must not simply be added. */
public final class OperationTiming {
    public interface Attribute extends TypeSafeAttribute<Consumer<Sample>> {}
    public record Sample(String phase, long startNanos, long endNanos, long threadId, long cpuNanos) {}
    public interface Span extends AutoCloseable { @Override void close(); }
    private static final Span NONE = () -> {};
    private static final ThreadMXBean THREADS = ManagementFactory.getThreadMXBean();
    private OperationTiming() {}

    public static Span measure(OperationContext operation, String phase) {
        Consumer<Sample> listener = operation == null ? null : operation.attributes().findOrNull(Attribute.class);
        if (listener == null) return NONE;
        long thread = Thread.currentThread().getId(), started = System.nanoTime(), cpu = cpuTime();
        return new Span() {
            private boolean closed;
            @Override public void close() {
                if (closed) return;
                closed = true;
                long end = System.nanoTime(), endCpu = cpuTime();
                try { listener.accept(new Sample(phase, started, end, thread, cpu < 0 || endCpu < 0 ? -1 : endCpu - cpu)); }
                catch (RuntimeException ignored) { /* Diagnostic listeners cannot change resolution outcomes. */ }
            }
        };
    }
    private static long cpuTime() { return THREADS.isCurrentThreadCpuTimeSupported() && THREADS.isThreadCpuTimeEnabled() ? THREADS.getCurrentThreadCpuTime() : -1; }
}
