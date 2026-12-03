// Licensed under the Apache License, Version 2.0.
package com.braintribe.devrock.mc.api.resolver;
import java.io.File;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.function.Function;
import com.braintribe.devrock.mc.api.context.OperationContext;
import com.braintribe.gm.model.reason.Reason;
/** Optional repository transport. Mixer selection is authoritative. */
public interface BulkArtifactDataResolver extends ArtifactDataResolver {
 /** Missing key: declined, use single path. Present null: committed success. Present Reason: failed.
  * Mirrors the existing downloadTo/Downloads success-null Reason convention.
  * Must acquire target locks only when opening captures and verify before publishing files.
  */
 Map<CachePartTransfer,Reason> downloadParts(List<CachePartTransfer> transfers, Function<File,ReadWriteLock> locks, OperationContext operation);
}
