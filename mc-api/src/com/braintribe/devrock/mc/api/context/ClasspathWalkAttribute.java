// Licensed under the Apache License, Version 2.0.
package com.braintribe.devrock.mc.api.context;

import com.braintribe.common.attribute.TypeSafeAttribute;
import com.braintribe.devrock.mc.api.classpath.ClasspathResolutionContext;

/** Optional classpath intent for bounded speculative repository preparation.
 * The local resolver's predicates remain authoritative.
 */
public interface ClasspathWalkAttribute extends TypeSafeAttribute<ClasspathResolutionContext> {}
