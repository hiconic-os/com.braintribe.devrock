// Licensed under the Apache License, Version 2.0.
package com.braintribe.devrock.mc.api.repository;
import java.io.File;
import com.braintribe.gm.model.reason.Reason;
/** Optional owner of repository startup freshness. Null Reason is success; legacy probing is skipped. */
@FunctionalInterface
public interface RepositoryBootstrapExpert {
 Reason synchronize(File cacheRoot);
}
