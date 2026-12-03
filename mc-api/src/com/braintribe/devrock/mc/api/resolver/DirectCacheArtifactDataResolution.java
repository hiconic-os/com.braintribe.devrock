// Licensed under the Apache License, Version 2.0.
package com.braintribe.devrock.mc.api.resolver;
import java.io.File;
import java.util.function.Function;
import java.util.concurrent.locks.ReadWriteLock;
import com.braintribe.gm.model.reason.Reason;
/** Transport can deliver directly to a cache file, acquiring the supplied lock only at its sink. */
public interface DirectCacheArtifactDataResolution extends ArtifactDataResolution {
 Reason downloadTo(File target,Function<File,ReadWriteLock> locks);
}
