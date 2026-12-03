// Licensed under the Apache License, Version 2.0.
package com.braintribe.devrock.mc.api.context;

import com.braintribe.common.attribute.TypeSafeAttribute;
import com.braintribe.model.artifact.compiled.CompiledDependencyIdentification;
/** Original version expression for candidate metadata queries; local version choice remains authoritative. */
public interface DependencyResolutionAttribute extends TypeSafeAttribute<CompiledDependencyIdentification> {}
