// Licensed under the Apache License, Version 2.0.
package com.braintribe.devrock.mc.api.context;

import java.util.Objects;
import java.util.function.Consumer;
import com.braintribe.common.attribute.AttributeContext;
import com.braintribe.common.attribute.AttributeContextBuilder;
import com.braintribe.utils.collection.impl.AttributeContexts;

/** Explicit, thread-independent operation carrier. Derivations share operation-owned state. */
public final class OperationContext {
    private final AttributeContext attributes;
    private final OperationStates states;
    private OperationContext(AttributeContext attributes, OperationStates states) {
        this.attributes = Objects.requireNonNull(attributes); this.states = states;
    }
    /** Always creates a fresh state store; never a global empty operation. */
    public static OperationContext create() {
        String scope = ResolutionScopeAttribute.current();
        AttributeContext attributes = AttributeContexts.empty();
        if (scope != null)
            attributes = attributes.derive().set(ResolutionScopeAttribute.class, scope).build();
        return create(attributes);
    }
    public static OperationContext create(AttributeContext attributes) { return new OperationContext(attributes, new OperationStates()); }
    /** Explicit operation boundary: inherit attributes, start independent shared state. */
    public OperationContext newOperation() { return create(attributes); }
    public AttributeContext attributes() { return attributes; }
    public OperationStates states() { return states; }
    public OperationContext derive(Consumer<AttributeContextBuilder> derivation) {
        var builder = attributes.derive(); derivation.accept(builder);
        return new OperationContext(builder.build(), states);
    }
}
