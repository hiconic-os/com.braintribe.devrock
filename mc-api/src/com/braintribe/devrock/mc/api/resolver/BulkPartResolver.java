// Licensed under the Apache License, Version 2.0.
package com.braintribe.devrock.mc.api.resolver;
import java.util.List;
import java.util.Map;
import com.braintribe.devrock.mc.api.context.OperationContext;
import com.braintribe.gm.model.reason.Maybe;
import com.braintribe.model.artifact.compiled.CompiledPartIdentification;
/** Optional first pass. Omitted requests must use normal single resolution, in normal repository order. */
public interface BulkPartResolver extends ArtifactPartResolver {
 /** Allows mixers with no capable delegate to retain the exact ordinary scheduling path. */
 default boolean supportsBulkParts() { return true; }
 Map<CompiledPartIdentification,Maybe<ArtifactDataResolution>> resolveBulkParts(List<CompiledPartIdentification> parts, OperationContext operation);
}
