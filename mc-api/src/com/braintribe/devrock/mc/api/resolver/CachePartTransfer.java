// Licensed under the Apache License, Version 2.0.
package com.braintribe.devrock.mc.api.resolver;
import java.io.File;
import com.braintribe.model.artifact.compiled.CompiledPartIdentification;
/** A selected repository resolution and the cache-owned destination. No lock is held yet. */
public record CachePartTransfer(CompiledPartIdentification part, ArtifactDataResolution resolution, File target) {}
