// SPDX-License-Identifier: Apache-2.0
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//     https://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.
package dev.hiconic.pocidade.client;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.locks.*;
import java.util.function.Function;
import com.braintribe.devrock.mc.core.commons.FileCommons;
import com.braintribe.gm.model.reason.*;
import dev.hiconic.pocidade.model.api.*;
import dev.hiconic.pocidade.model.reason.RepositoryCursorInvalid;

/** Cursor advancement follows successful invalidation. No payload file is removed or re-fetched here. */
final class PocidadeCursorCheckpoint {
 private final PocidadeRepositoryClient client;private final Path root,file;private final String alias;
 private final Function<File,ReadWriteLock> locks;
 private String generation;
 private String scopedId;
 PocidadeCursorCheckpoint fork(){return new PocidadeCursorCheckpoint(client,alias,root,locks);}
 String generation(){return generation;}
 private Path directory(){return file.getParent();}
 private String currentGeneration()throws Exception{Path path=directory().resolve("generation");if(!Files.isRegularFile(path))Files.writeString(path,UUID.randomUUID().toString());return Files.readString(path);}
 void adopt(String value){generation=value;}
 private void invalidateWarm()throws Exception{generation=UUID.randomUUID().toString();Path target=directory().resolve("generation"),temp=Files.createTempFile(directory(),"generation-",".tmp");try{Files.writeString(temp,generation);Files.move(temp,target,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}finally{Files.deleteIfExists(temp);}try(var files=Files.list(directory())){for(var p:files.filter(p->p.getFileName().toString().startsWith("warm-")).toList())Files.deleteIfExists(p);}}
 private Path warmFile(String mode){return directory().resolve("warm-"+PocidadeWarmState.hash(mode)+".yaml");}
 ResolutionPreparation warm(String mode)throws Exception{Lock lock=locks.apply(file.toFile()).writeLock();lock.lock();try{if(generation==null||!generation.equals(currentGeneration()))return null;Object value=PocidadeWarmState.read(warmFile(mode));return value instanceof ResolutionPreparation p&&p.getComplete()&&p.getFailure()==null&&generation.equals(p.getPreparationId())?p:null;}finally{lock.unlock();}}
 void remember(String mode,ResolutionPreparation value)throws Exception{if(!value.getComplete()||value.getFailure()!=null)return;Lock lock=locks.apply(file.toFile()).writeLock();lock.lock();try{if(generation==null||!generation.equals(currentGeneration()))return;Object prior=PocidadeWarmState.read(warmFile(mode));var merged=PocidadeWarmState.merge(prior instanceof ResolutionPreparation p&&generation.equals(p.getPreparationId())?p:null,value);merged.setPreparationId(generation);PocidadeWarmState.write(warmFile(mode),merged);}finally{lock.unlock();}}
 private List<PreparedFile> knownMetadata()throws Exception{var found=new LinkedHashMap<String,PreparedFile>();try(var files=Files.list(directory())){for(var p:files.filter(p->p.getFileName().toString().startsWith("warm-")).toList())if(PocidadeWarmState.read(p) instanceof ResolutionPreparation prepared&&generation.equals(prepared.getPreparationId()))for(var d:prepared.getDescriptors())if(d.getPart() instanceof NamedRepositoryPartAddress n&&"maven-metadata.xml".equals(n.getFileName())&&d.getChecksums().get("sha256")!=null)found.put(PocidadeWarmState.path(d),d);}if(found.size()>4096){invalidateWarm();return List.of();}return List.copyOf(found.values());}

 PocidadeCursorCheckpoint(PocidadeRepositoryClient client,String alias,Path root,Function<File,ReadWriteLock> locks){
  if(alias==null||!alias.matches("[A-Za-z0-9_.-]+"))throw new IllegalArgumentException("Repository alias is not a safe cache file name");
  this.client=client;this.alias=alias;this.root=root.toAbsolutePath().normalize();this.locks=locks;
  try{String key=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest((client.identity()+"|"+alias).getBytes(StandardCharsets.UTF_8)));file=this.root.resolve(".pocidade").resolve(key).resolve("cursor");}catch(Exception e){throw new IllegalStateException(e);}
 }
 RepositoryFreshnessScope open(boolean transitive)throws Exception{return open(transitive,com.braintribe.devrock.mc.api.context.ResolutionScopeAttribute.current());}
 RepositoryFreshnessScope open(boolean transitive,String id)throws Exception{scopedId=com.braintribe.devrock.mc.api.context.ResolutionScopeAttribute.validate(id);return synchronize(true,transitive);}

 void bootstrap()throws Exception{synchronize(false,false);}
 private RepositoryFreshnessScope synchronize(boolean open,boolean transitive)throws Exception{
  Files.createDirectories(file.getParent());Lock lock=locks.apply(file.toFile()).writeLock();lock.lock();
  try{
   generation=currentGeneration();
   Path lease=scopedId==null?null:directory().resolve("scope-"+PocidadeWarmState.hash(scopedId)+".yaml");
   if(lease!=null&&Files.exists(lease)){
    Object saved=PocidadeWarmState.read(lease);
    if(!(saved instanceof RepositoryFreshnessScope cached)||cached.getToken()==null||cached.getExpiresAt()==null||cached.getExpiresAt().getTime()<=System.currentTimeMillis()){var reason=dev.hiconic.pocidade.model.reason.FreshnessScopeExpired.T.create();reason.setText("Shared pipeline scope expired or its local proof is damaged; start a new scope explicitly");throw new ReasonException(reason);}
    Path proof=lease.resolveSibling(lease.getFileName()+".generation");generation=Files.isRegularFile(proof)?Files.readString(proof):null;
    if(cached.getExpiresAt().getTime()-System.currentTimeMillis()<300000){var renewed=client.renewScope(cached.getToken(),3600);if(renewed.isUnsatisfied())throw new ReasonException(renewed.whyUnsatisfied());cached=renewed.get();PocidadeWarmState.write(lease,cached);}
    return cached;
   }
   String cursor=Files.isRegularFile(file)?Files.readString(file,StandardCharsets.UTF_8):null;
   if(cursor==null){markAll();invalidateWarm();}boolean head=cursor==null;if(head)cursor=null;RepositoryFreshnessScope scope=null;RepositoryChanges page;
   if(open){var response=client.openScope(cursor,scopedId!=null||transitive,0,head,knownMetadata(),scopedId==null?0:3600);if(response.isUnsatisfiedBy(RepositoryCursorInvalid.T)){markAll();invalidateWarm();response=client.openScope(null,scopedId!=null||transitive,0,true,List.of(),scopedId==null?0:3600);}if(response.isUnsatisfied())throw new ReasonException(response.whyUnsatisfied());scope=response.get();page=scope.getChanges();}
   else{var response=client.changes(cursor,null,false,head);if(response.isUnsatisfiedBy(RepositoryCursorInvalid.T)){markAll();invalidateWarm();response=client.changes(null,null,false,true);}if(response.isUnsatisfied())throw new ReasonException(response.whyUnsatisfied());page=response.get();}
   Set<Path> marked=new HashSet<>();int pages=0;boolean changed=scope!=null&&!scope.getKnownMetadataUnchanged();
   while(true){
    for(var change:page.getChanges()){changed=true;invalidate(change.getArtifact(),marked);}
    String next=page.getNextCursor();if(next==null||Objects.equals(cursor,next)&&page.getHasMore())throw new IllegalStateException("Change cursor did not advance");cursor=next;
    if(!page.getHasMore())break;if(++pages>10000)throw new IllegalStateException("Change page limit exceeded");
    var response=client.changes(cursor,scope==null?null:scope.getToken(),false);if(response.isUnsatisfied())throw new ReasonException(response.whyUnsatisfied());page=response.get();
   }
   if(changed)invalidateWarm();
   Path temp=Files.createTempFile(file.getParent(),"cursor-",".tmp");try{Files.writeString(temp,cursor,StandardCharsets.UTF_8);Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}finally{Files.deleteIfExists(temp);}
   if(lease!=null){var saved=RepositoryFreshnessScope.T.create();saved.setToken(scope.getToken());saved.setExpiresAt(scope.getExpiresAt());Files.writeString(lease.resolveSibling(lease.getFileName()+".generation"),generation);PocidadeWarmState.write(lease,saved);}
   return scope;
  }finally{lock.unlock();}
 }
 private void invalidate(ArtifactCoordinates a,Set<Path> marked)throws Exception{
  if(a==null||a.getGroupId()==null)return;
  for(String segment:a.getGroupId().split("\\.",-1))safe(segment);
  Path group=root.resolve(a.getGroupId().replace('.','/'));String name="maven-metadata-"+alias+".xml";
  mark(group.resolve(name),marked);
  if(a.getArtifactId()!=null){safe(a.getArtifactId());Path artifact=group.resolve(a.getArtifactId());mark(artifact.resolve(name),marked);if(a.getVersion()!=null){safe(a.getVersion());mark(artifact.resolve(a.getVersion()).resolve(name),marked);}}
 }
 private static void safe(String segment){if(segment.isBlank()||segment.equals(".")||segment.equals("..")||segment.indexOf('/')>=0||segment.indexOf('\\')>=0)throw new IllegalArgumentException("Unsafe change coordinates");}
 private boolean hasMetadata()throws Exception{if(!Files.isDirectory(root))return false;try(var paths=Files.walk(root)){return paths.anyMatch(p->Files.isRegularFile(p)&&p.getFileName().toString().equals("maven-metadata-"+alias+".xml"));}}
 private void markAll()throws Exception{if(!Files.exists(root))return;try(var paths=Files.walk(root)){for(var path:paths.filter(p->p.getFileName().toString().equals("maven-metadata-"+alias+".xml")).toList())mark(path,new HashSet<>());}}
 private void mark(Path path,Set<Path> marked)throws Exception{
  path=path.toAbsolutePath().normalize();if(!path.startsWith(root))throw new IllegalArgumentException("Metadata path escapes cache");if(!Files.isRegularFile(path)||!marked.add(path))return;
  Lock target=locks.apply(path.toFile()).writeLock();target.lock();try{if(!Files.isRegularFile(path))return;Path marker=FileCommons.markerFile(path.toFile()).toPath();Lock guard=locks.apply(marker.toFile()).writeLock();guard.lock();try{Files.write(marker,new byte[0],StandardOpenOption.CREATE,StandardOpenOption.TRUNCATE_EXISTING);}finally{guard.unlock();}}finally{target.unlock();}
 }
}
