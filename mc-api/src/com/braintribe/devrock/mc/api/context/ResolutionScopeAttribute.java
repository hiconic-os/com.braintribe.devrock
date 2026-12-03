// Licensed under the Apache License, Version 2.0.
package com.braintribe.devrock.mc.api.context;

import com.braintribe.common.attribute.TypeSafeAttribute;
import com.braintribe.utils.collection.impl.AttributeContexts;

/**
 * Optional caller-owned freshness lifetime, independent of a single walk.
 * This identity is never an authorization token.
 */
public interface ResolutionScopeAttribute extends TypeSafeAttribute<String> {
    String ENVIRONMENT = "DEVROCK_RESOLUTION_SCOPE";
    String PROPERTY = "devrock.resolutionScope";

    static String validate(String value) {
        if (value == null)
            return null;
        if (value.isBlank() || value.length() > 512 || value.chars().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Resolution scope ID must contain 1..512 non-control characters");
        return value;
    }

    /** Command entry points may supply an ambient attribute, JVM property or environment variable. */
    static String current() {
        String value = AttributeContexts.peek().findOrNull(ResolutionScopeAttribute.class);
        if (value == null)
            value = System.getProperty(PROPERTY);
        if (value == null)
            value = System.getenv(ENVIRONMENT);
        return validate(value);
    }

    /** Explicit operation attributes take precedence over command-wide defaults. */
    static String find(OperationContext operation) {
        String value = operation == null ? null : operation.attributes().findOrNull(ResolutionScopeAttribute.class);
        return value == null ? current() : validate(value);
    }
}
