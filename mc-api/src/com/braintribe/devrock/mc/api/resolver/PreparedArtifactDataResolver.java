// Licensed under the Apache License, Version 2.0.
package com.braintribe.devrock.mc.api.resolver;

import com.braintribe.devrock.mc.api.context.OperationContext;
import com.braintribe.devrock.mc.api.repository.local.PartAvailability;
import com.braintribe.gm.model.reason.Maybe;
import com.braintribe.model.artifact.compiled.CompiledPartIdentification;
/** Resolution-context scoped repository preparation; does not select repositories or overwrite local artifacts. */
public interface PreparedArtifactDataResolver extends ArtifactDataResolver {
 /** Read-only cache hints; installs still go through the selected repository/cache path. */
 default void configureCache(java.io.File root) {}
 Maybe<PartAvailability> availability(CompiledPartIdentification part);
    default Maybe<PartAvailability> availability(CompiledPartIdentification id, OperationContext operation) { return availability(id); }


 default void configureCache(java.io.File root,java.util.function.Function<java.io.File,java.util.concurrent.locks.ReadWriteLock> locks) { configureCache(root); }
}
