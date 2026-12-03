// Licensed under the Apache License, Version 2.0.
package dev.hiconic.pocidade.client;

import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;
import dev.hiconic.pocidade.model.api.RepositoryFreshnessScope;

/** Wire-owned, single-use handoff. No static registry, persisted sessions or cross-operation scope reuse. */
public final class PocidadeBootstrapScope {
 record Entry(Path root,RepositoryFreshnessScope scope,String generation,String externalId) {}
 private final AtomicReference<Entry> pending=new AtomicReference<>();
 void publish(Path root,RepositoryFreshnessScope scope){publish(root,scope,null,null);}
 void publish(Path root,RepositoryFreshnessScope scope,String generation,String externalId){pending.set(new Entry(root.toAbsolutePath().normalize(),scope,generation,externalId));}
 RepositoryFreshnessScope claim(Path root){var entry=claimEntry(root,null);return entry==null?null:entry.scope();}
 Entry claimEntry(Path root,String externalId){
  var entry=pending.getAndSet(null);
  return entry!=null&&java.util.Objects.equals(entry.externalId(),externalId)&&entry.root().equals(root.toAbsolutePath().normalize())&&entry.scope().getExpiresAt()!=null&&entry.scope().getExpiresAt().getTime()>System.currentTimeMillis()?entry:null;
 }
}
