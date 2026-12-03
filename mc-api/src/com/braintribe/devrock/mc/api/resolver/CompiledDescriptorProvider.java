// Licensed under the Apache License, Version 2.0.
package com.braintribe.devrock.mc.api.resolver;
import com.braintribe.devrock.mc.api.context.OperationContext;
import com.braintribe.gm.model.reason.Maybe;
import com.braintribe.model.artifact.compiled.*;
import com.braintribe.model.artifact.essential.PartIdentification;
/** Optional repository expertise. The mixer selects origin; it also persists the actual descriptor part normally. */
public interface CompiledDescriptorProvider {
 record Descriptor(PartIdentification part,com.braintribe.model.version.Version resolvedVersion) {}
 Maybe<Descriptor> prepareCompiledDescriptor(CompiledArtifactIdentification id,OperationContext operation);
 Maybe<CompiledArtifact> readCompiledDescriptor(CompiledArtifactIdentification id,ArtifactDataResolution data,OperationContext operation);
}
