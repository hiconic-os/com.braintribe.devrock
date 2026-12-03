// Licensed under the Apache License, Version 2.0.
package com.braintribe.devrock.mc.api.context;

import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.*;
import java.util.function.Consumer;
import com.braintribe.common.attribute.TypeSafeAttribute;

/** Optional caller-owned control, inherited through operation derivations and parallel workers. No transport dependency. */
public final class OperationControl {
    public interface Attribute extends TypeSafeAttribute<OperationControl> {}
    public record Progress(String phase, String activity, long completed) {}
    private final AtomicBoolean cancelled = new AtomicBoolean();
    private final AtomicLong completed = new AtomicLong();
    private final Consumer<Progress> listener;
    public OperationControl(Consumer<Progress> listener) { this.listener = listener; }
    public void cancel() { cancelled.set(true); }
    public boolean isCancelled() { return cancelled.get(); }
    public void check() { if (cancelled.get()) throw new CancellationException("Resolution cancelled"); }
    public void phase(String phase) { check(); completed.set(0); listener.accept(new Progress(phase,"",0)); }
    public void activity(String activity) { check(); listener.accept(new Progress("walk",activity,completed.get())); }
    public void completed(String activity) { check(); listener.accept(new Progress("walk",activity,completed.incrementAndGet())); }
    public static OperationControl find(OperationContext context) { return context.attributes().findOrNull(Attribute.class); }
    public static void check(OperationContext context) { var control=find(context); if(control!=null) control.check(); }
}
