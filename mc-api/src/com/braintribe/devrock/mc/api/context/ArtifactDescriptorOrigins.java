// Licensed under the Apache License, Version 2.0.
package com.braintribe.devrock.mc.api.context;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import com.braintribe.devrock.mc.api.resolver.ArtifactDataResolution;
import com.braintribe.model.artifact.compiled.CompiledArtifact;
import com.braintribe.model.artifact.essential.PartIdentification;
/** Operation-owned provenance for optional compiled descriptors; no additional entity-model properties. */
public final class ArtifactDescriptorOrigins {
	private ArtifactDescriptorOrigins() {
	}

	public record Origin(PartIdentification part, ArtifactDataResolution data) {
	}

	private static final OperationStates.Key<Map<CompiledArtifact, Origin>> origins = OperationStates.key();

	private static Map<CompiledArtifact, Origin> values(OperationContext operation) {
		return operation.states().acquire(origins, () -> Collections.synchronizedMap(new IdentityHashMap<>()));
	}

	public static void remember(OperationContext operation, CompiledArtifact artifact, PartIdentification part, ArtifactDataResolution data) {
		values(operation).put(artifact, new Origin(part, data));
	}

	public static Origin find(OperationContext operation, CompiledArtifact artifact) {
		return values(operation).get(artifact);
	}
}
