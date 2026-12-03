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

import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.*;
import java.util.function.Function;
import com.braintribe.cfg.DestructionAware;
import com.braintribe.devrock.mc.api.context.*;
import com.braintribe.devrock.mc.api.commons.*;
import com.braintribe.devrock.mc.api.resolver.*;
import com.braintribe.devrock.mc.api.repository.local.PartAvailability;
import com.braintribe.devrock.mc.core.resolver.BasicArtifactDataResolution;
import com.braintribe.devrock.mc.core.resolver.BasicVersionInfo;
import com.braintribe.devrock.mc.core.download.PartDownloadInputStream;
import com.braintribe.devrock.model.repository.ResolvingMavenHttpRepository;
import com.braintribe.gm.model.reason.*;
import com.braintribe.gm.model.reason.essential.*;
import com.braintribe.gm.model.reason.essential.InternalError;
import com.braintribe.marshaller.artifact.maven.metadata.DeclaredMavenMetaDataMarshaller;
import com.braintribe.model.artifact.maven.meta.MavenMetaData;
import com.braintribe.model.artifact.compiled.*;
import com.braintribe.model.artifact.essential.*;
import com.braintribe.model.artifact.consumable.PartReflection;
import com.braintribe.model.resource.*;
import com.braintribe.model.version.Version;
import dev.hiconic.pocidade.model.api.*;

/** A Wire-context scoped native mc repository expert. Prepared descriptors are isolated from other repo/cache origins. */
public final class PocidadeArtifactDataResolver implements PreparedArtifactDataResolver,BulkArtifactDataResolver,CompiledDescriptorProvider,DestructionAware {
 private final PocidadeRepositoryClient client;
 private final String alias;
 private final ArtifactDataResolver streamingFallback;
 private final Map<String,PreparedFile> files=new ConcurrentHashMap<>();
 private final Map<String,byte[]> descriptors=new HashMap<>();
 private final Map<String,PreparedArtifact> inventories=new HashMap<>();
 private final Set<String> seeds=ConcurrentHashMap.newKeySet();
 private boolean transitive;
 private boolean useEffectiveDescriptors=true;
 private final OperationStates.Key<PocidadeArtifactDataResolver> operationState = OperationStates.key();
 private long buffered;
 private boolean warmLoaded;
 private List<PreparedFile> warmDescriptors=List.of();
 private String warmMode(){return (classpathWalk==null?"graph":classpathWalk.scope().name())+"/"+useEffectiveDescriptors;}
 private void hydrate(ResolutionPreparation prepared){maxBulkEntries=prepared.getMaxBulkEntries()>0?Math.min(BulkDownload.MAX_ENTRIES,prepared.getMaxBulkEntries()):256;for(var artifact:prepared.getArtifacts()){inventories.put(identity(artifact.getArtifact()),artifact);for(var file:artifact.getParts())files.put(path(file.getPart()),file);}for(var file:prepared.getDescriptors())if(file.getFailure()==null){files.put(path(file.getPart()),file);if(file.getPart() instanceof ConventionalRepositoryPartAddress p&&("pom".equals(p.getType())||"artifact".equals(p.getClassifier())&&"yaml".equals(p.getType())))seeds.add(identity(p.getArtifact()));}}
 private OperationContext operation;
 private OperationTiming.Span timing(String phase){return OperationTiming.measure(operation,phase); }
 private Path cacheRoot;
 private PocidadeCursorCheckpoint checkpoint;
 private PocidadeBootstrapScope bootstrapScope;
 private String scopeToken;
 private long scopeExpires;
 private int maxBulkEntries=256;
 @Override public void configureCache(File root,Function<File,ReadWriteLock> locks){configureCache(root);checkpoint=new PocidadeCursorCheckpoint(client,alias,cacheRoot,locks);}
 @Override public void configureCache(File root){cacheRoot=root.toPath().toAbsolutePath().normalize();}
 private byte[] cached(PreparedFile file){if(cacheRoot==null||file.getChecksums().get("sha256")==null)return null;String relative=path(file.getPart());if(file.getPart() instanceof NamedRepositoryPartAddress named&&"maven-metadata.xml".equals(named.getFileName()))relative=relative.substring(0,relative.length()-"maven-metadata.xml".length())+"maven-metadata-"+alias+".xml";Path local=cacheRoot.resolve(relative).normalize();if(!local.startsWith(cacheRoot))return null;try{if(!Files.isRegularFile(local)||Files.size(local)>16777216)return null;byte[] bytes=Files.readAllBytes(local);return (file.getSize()==null||file.getSize()==bytes.length)&&file.getChecksums().get("sha256").equalsIgnoreCase(hex(bytes))?bytes:null;}catch(IOException e){return null;}}
 public PocidadeArtifactDataResolver(ResolvingMavenHttpRepository repository,ArtifactDataResolver streamingFallback){this(new PocidadeRepositoryClient(repository),repository.getName(),streamingFallback);this.useEffectiveDescriptors=!Boolean.FALSE.equals(repository.getUseEffectiveDescriptors());}
 public PocidadeArtifactDataResolver(ResolvingMavenHttpRepository repository,ArtifactDataResolver streamingFallback,PocidadeBootstrapScope bootstrapScope){this(repository,streamingFallback);this.bootstrapScope=bootstrapScope;}
 public PocidadeArtifactDataResolver(PocidadeRepositoryClient client,String alias,ArtifactDataResolver streamingFallback){this.client=client;this.alias=alias;this.streamingFallback=streamingFallback;}
 @Override public void preDestroy(){client.close();synchronized(this){files.clear();descriptors.clear();inventories.clear();seeds.clear();buffered=0;}}
 private static String identity(ArtifactCoordinates a){return a.getGroupId()+":"+a.getArtifactId()+"#"+a.getVersion();}
 private static ArtifactCoordinates coordinates(CompiledArtifactIdentification id){var a=ArtifactCoordinates.T.create();a.setGroupId(id.getGroupId());a.setArtifactId(id.getArtifactId());a.setVersion(id.getVersion().asString());return a;}
 private static String path(RepositoryPartAddress part){var a=part.getArtifact();String base=a.getGroupId().replace('.','/')+"/"+(a.getArtifactId()==null?"":a.getArtifactId()+"/")+(a.getVersion()==null?"":a.getVersion()+"/");if(part instanceof NamedRepositoryPartAddress n)return base+n.getFileName();var n=(ConventionalRepositoryPartAddress)part;return base+a.getArtifactId()+"-"+(n.getResolvedVersion()==null?a.getVersion():n.getResolvedVersion())+(n.getClassifier()==null||n.getClassifier().isEmpty()?"":"-"+n.getClassifier())+"."+n.getType();}
 private static ConventionalRepositoryPartAddress address(CompiledArtifactIdentification id,PartIdentification part,Version override){var p=ConventionalRepositoryPartAddress.T.create();p.setArtifact(coordinates(id));p.setClassifier(part.getClassifier());p.setType(part.getType());p.setResolvedVersion(override==null?id.getVersion().asString():override.asString());return p;}
 private static NamedRepositoryPartAddress metadata(ArtifactIdentification id,Version version){var a=ArtifactCoordinates.T.create();a.setGroupId(id.getGroupId());a.setArtifactId(id.getArtifactId());if(version!=null)a.setVersion(version.asString());var p=NamedRepositoryPartAddress.T.create();p.setArtifact(a);p.setFileName("maven-metadata.xml");return p;}
 private synchronized void prepare(CompiledArtifactIdentification id){
  prepareSeed(identity(coordinates(id)));
 }
 private com.braintribe.devrock.mc.api.classpath.ClasspathResolutionContext classpathWalk;
 private void loadWarm(){if(!warmLoaded){warmLoaded=true;if(checkpoint!=null)try{var warm=checkpoint.warm(warmMode());if(warm!=null){hydrate(warm);warmDescriptors=List.copyOf(warm.getDescriptors());}}catch(Exception ignored){/* Disposable local proofs may miss; normal preparation remains authoritative. */}}}
 private synchronized void prepareSeed(String seed){
  if(!transitive)return;ensureFreshness();
  loadWarm();
  if(seeds.contains(seed)){
   var descriptor=warmDescriptors.stream().filter(f->f.getPart() instanceof ConventionalRepositoryPartAddress p&&identity(p.getArtifact()).equals(seed)).findFirst().orElse(null);
   if(descriptor!=null&&!descriptors.containsKey(path(descriptor.getPart()))&&cached(descriptor)==null){fetchDescriptors(warmDescriptors);warmDescriptors=List.of();}
   return;
  }
  Maybe<ResolutionPreparation> result;try(var timing=timing("pocidade.prepare.rpc")){result=client.prepare(List.of(seed),classpathWalk==null?PreparationMode.dependencyGraph:PreparationMode.classpath,classpathWalk==null?ResolutionScope.compile:ResolutionScope.valueOf(classpathWalk.scope().name()),scopeToken,useEffectiveDescriptors&&classpathWalk!=null);}if(result.isUnsatisfied())throw new ReasonException(result.whyUnsatisfied());
  var prepared=result.get();maxBulkEntries=prepared.getMaxBulkEntries()>0?Math.min(BulkDownload.MAX_ENTRIES,prepared.getMaxBulkEntries()):256;for(var artifact:prepared.getArtifacts()){inventories.put(identity(artifact.getArtifact()),artifact);for(var file:artifact.getParts())files.put(path(file.getPart()),file);}
  var pending=new ArrayList<PreparedFile>();
  for(var file:prepared.getDescriptors()){String key=path(file.getPart());files.put(key,file);if(file.getFailure()==null&&(!descriptors.containsKey(key)||!Objects.equals(hex(descriptors.get(key)),file.getChecksums().get("sha256")))){byte[] old=descriptors.remove(key);if(old!=null)buffered-=old.length;pending.add(file);}}
  // Small descriptors only. No second filesystem cache or writes into competing/local GAVs.
  fetchDescriptors(pending);
  for(var file:prepared.getDescriptors())if(file.getFailure()==null&&file.getPart() instanceof ConventionalRepositoryPartAddress part&&("pom".equals(part.getType())||"artifact".equals(part.getClassifier())&&"yaml".equals(part.getType())))seeds.add(identity(part.getArtifact()));
  seeds.add(seed);
  if(checkpoint!=null)try{checkpoint.remember(warmMode(),prepared);}catch(Exception ignored){/* A cache failure must not change a successful resolution. */}
 }
 private synchronized void prepareVersions(ArtifactIdentification id,String seed){
  ensureFreshness();loadWarm();
  if(!files.containsKey(path(metadata(id,null))))prepareSeed(seed);
 }
 private void fetchDescriptors(List<PreparedFile> requested){try(var timing=timing("pocidade.descriptors.batch")){
  var pending=new ArrayList<PreparedFile>();for(var file:requested){if(descriptors.containsKey(path(file.getPart())))continue;byte[] hit=cached(file);if(hit!=null){if(buffered+hit.length>67108864)throw new IllegalStateException("Descriptor memory budget exceeded");buffered+=hit.length;descriptors.put(path(file.getPart()),hit);}else pending.add(file);}
  for(var batch:DescriptorBatches.split(pending,maxBulkEntries,33554432L))fetchDescriptorChunk(batch);
 } }
 private void fetchDescriptorChunk(List<PreparedFile> pending){
  var entries=new ArrayList<BulkDownloadEntry>();var received=new HashMap<String,ByteArrayOutputStream>();var events=new HashMap<String,RepositoryDownloadEvents>();
  for(var file:pending){var entry=entry(file);var bytes=new ByteArrayOutputStream();var event=new RepositoryDownloadEvents(file.getPart(),alias,path(file.getPart()));events.put(entry.getCapture().getGlobalId(),event);entry.getCapture().setOutputStreamProvider(()->{event.start();return new FilterOutputStream(bytes){@Override public void write(byte[] b,int off,int len)throws IOException{if(count+len>16777216||buffered+len>67108864)throw new IOException("Descriptor prefill memory budget exceeded");out.write(b,off,len);count+=len;buffered+=len;event.wrote(len);}@Override public void write(int b)throws IOException{write(new byte[]{(byte)b},0,1);}long count;};});entries.add(entry);received.put(entry.getCapture().getGlobalId(),bytes);}
  Maybe<BulkDownloadResult> result;try(var rpcTiming=timing("pocidade.descriptors.rpc")){result=client.download(entries,33554432,scopeToken);}if(result.isUnsatisfied())throw new ReasonException(result.whyUnsatisfied());
  for(var receipt:result.get().getEntries()){if(!receipt.getTransferred())throw new ReasonException(receipt.getFailure());var bytes=received.get(receipt.getCaptureId()).toByteArray();try{verify(bytes.length,hex(bytes),receipt);}catch(IOException e){throw new UncheckedIOException(e);}var requestedEntry=entries.stream().filter(e->e.getCapture().getGlobalId().equals(receipt.getCaptureId())).findFirst().orElseThrow();descriptors.put(path(requestedEntry.getPart()),bytes);events.get(receipt.getCaptureId()).complete();}
 }
 private static BulkDownloadEntry entry(PreparedFile file){var e=BulkDownloadEntry.T.create();e.setPart(file.getPart());e.setExpectedRevision(file.getRevision());e.setExpectedSha256(file.getChecksums().get("sha256"));var c=CallStreamCapture.T.create();c.setGlobalId(UUID.randomUUID().toString());e.setCapture(c);return e;}
 private synchronized Maybe<PreparedFile> lookup(RepositoryPartAddress address){ensureFreshness();String key=path(address);var existing=files.get(key);if(existing!=null)return existing.getFailure()==null?Maybe.complete(existing):existing.getFailure().asMaybe();var inventory=client.inventory(key,true,scopeToken);if(inventory.isUnsatisfied())return inventory.whyUnsatisfied().asMaybe();var item=inventory.get().getFile();if(!item.getCanDownload())return Reasons.build(com.braintribe.gm.model.security.reason.Forbidden.T).text("Part download is not permitted").toMaybe();var f=PreparedFile.T.create();f.setPart(address);f.setRevision(item.getRevision());f.setSize(item.getSize());f.getChecksums().putAll(item.getChecksums());files.put(key,f);return Maybe.complete(f);}
 private synchronized Maybe<PartAvailability> availabilityInOperation(CompiledPartIdentification id){
  try{
   prepare(id);String requested=path(address(id,id,null));var known=files.get(requested);
   if(known!=null)return known.getFailure()==null?Maybe.complete(PartAvailability.available):known.getFailure().asMaybe();
   var inventory=inventories.get(id.asString());if(inventory==null)inventory=inventories.get(identity(coordinates(id)));
   int dot=requested.lastIndexOf('.');
   if(inventory!=null&&dot>=0){
    String algorithm=requested.substring(dot+1),base=requested.substring(0,dot);
    if(Set.of("sha1","sha256","sha512","md5").contains(algorithm))for(var part:inventory.getParts())
     if(path(part.getPart()).equals(base)&&part.getChecksums().containsKey(algorithm))
      return part.getFailure()==null?Maybe.complete(PartAvailability.available):part.getFailure().asMaybe();
   }
   if(inventory!=null&&id.getVersion().asString().endsWith("-SNAPSHOT"))for(var candidate:inventory.getParts())
    if(candidate.getPart() instanceof ConventionalRepositoryPartAddress part&&Objects.equals(part.getType(),id.getType())&&Objects.toString(part.getClassifier(),"").equals(Objects.toString(id.getClassifier(),"")))
     return candidate.getFailure()==null?Maybe.complete(PartAvailability.available):candidate.getFailure().asMaybe();
   return Maybe.complete(inventory!=null&&inventory.getInventoryComplete()?PartAvailability.unavailable:PartAvailability.unknown);
  }catch(ReasonException e){return e.getReason().asMaybe();}catch(Exception e){return communication(e).asMaybe();}
 }
 private Maybe<ArtifactDataResolution> resolvePartInOperation(CompiledArtifactIdentification id,PartIdentification part,Version override){try{prepare(id);var address=address(id,part,override);var found=lookup(address);if(found.isUnsatisfied())return found.whyUnsatisfied().asMaybe();byte[] bytes; synchronized(this){bytes=descriptors.get(path(address));}var fallback=streamingFallback.resolvePart(id,part,override);if(fallback.isUnsatisfied())return fallback;if(found.get().getSize()!=null&&found.get().getSize()>8589934592L)return fallback;return Maybe.complete(new CapturedResolution(id,part,found.get(),bytes,fallback.get().getResource()));}catch(ReasonException e){return e.getReason().asMaybe();}catch(Exception e){return communication(e).asMaybe();}}
 @Override public Maybe<ArtifactDataResolution> resolveMetadata(ArtifactIdentification id){return resolveMetadata(id,OperationContext.create());}
 @Override public Maybe<ArtifactDataResolution> resolveMetadata(CompiledArtifactIdentification id){return resolveMetadata(id,OperationContext.create());}
 private synchronized Maybe<ArtifactDataResolution> resolveMetadata(NamedRepositoryPartAddress address){try{ensureFreshness();var found=lookup(address);if(found.isUnsatisfied())return found.whyUnsatisfied().asMaybe();if(!descriptors.containsKey(path(address)))fetchDescriptors(List.of(found.get()));byte[] bytes=descriptors.get(path(address));var resource=Resource.createTransient(()->new ByteArrayInputStream(bytes));resource.setFileSize((long)bytes.length);var result=new BasicArtifactDataResolution(resource);result.setRepositoryId(alias);return Maybe.complete(result);}catch(ReasonException e){return e.getReason().asMaybe();}catch(Exception e){return communication(e).asMaybe();}}
 @Override public List<VersionInfo> getVersions(ArtifactIdentification id){return getVersionsReasoned(id).get();}
 @Override public Maybe<List<VersionInfo>> getVersionsReasoned(ArtifactIdentification id){return getVersionsReasoned(id,OperationContext.create());}
 @Override public Maybe<List<VersionInfo>> getVersionsReasoned(ArtifactIdentification id,OperationContext operation){var data=resolveMetadata(id,operation);if(data.isUnsatisfied())return data.whyUnsatisfied().asMaybe();try(var input=data.get().openStream().get()){var metadata=(MavenMetaData)new DeclaredMavenMetaDataMarshaller().unmarshall(input);var result=new ArrayList<VersionInfo>();if(metadata.getVersioning()!=null)for(var version:metadata.getVersioning().getVersions())result.add(new BasicVersionInfo(version,List.of(alias)));return Maybe.complete(result);}catch(Exception e){return Reasons.build(ParseError.T).text("Cannot read repository metadata").cause(InternalError.from(e)).toMaybe();}}
 @Override public Maybe<List<PartReflection>> getPartsOfReasoned(CompiledArtifactIdentification id){
  var inventory=client.inventoryDirectory(id.getGroupId().replace('.','/')+"/"+id.getArtifactId()+"/"+id.getVersion().asString()+"/");if(inventory.isUnsatisfied())return inventory.whyUnsatisfied().asMaybe();var result=new ArrayList<PartReflection>();for(var entry:inventory.get().getEntries())if(entry instanceof InventoryPart part&&part.getCanDownload()&&!part.getLiteral()&&!part.getMetadata())result.add(PartReflection.create(part.getClassifier(),part.getType(),alias));return Maybe.complete(result);
 }
 @Override public Maybe<ArtifactDataResolution> getPartOverview(CompiledArtifactIdentification id){return Reasons.build(UnsupportedOperation.T).text("Use the modeled part inventory").toMaybe();}

 @Override public Maybe<CompiledDescriptorProvider.Descriptor> prepareCompiledDescriptor(CompiledArtifactIdentification id,OperationContext operation){
  var scoped=in(operation);if(!scoped.useEffectiveDescriptors||OriginalDescriptorAttribute.required(operation))return Reasons.build(UnsupportedOperation.T).text("Structural walks use original POMs").toMaybe();
  try{var part=PartIdentification.create("artifact","yaml");if(scoped.transitive)scoped.prepare(id);else{var stamp=scoped.lookup(address(id,part,null));if(stamp.isUnsatisfied())return stamp.emptyCast();}return scoped.files.containsKey(path(address(id,part,null)))?Maybe.complete(new CompiledDescriptorProvider.Descriptor(part,id.getVersion())):Reasons.build(UnsupportedOperation.T).text("No compact descriptor offered by the selected repository").toMaybe();}
  catch(ReasonException e){return e.getReason().asMaybe();}catch(Exception e){return communication(e).asMaybe();}
 }
 @Override public Maybe<CompiledArtifact> readCompiledDescriptor(CompiledArtifactIdentification id,ArtifactDataResolution data,OperationContext operation){
  try(var timing=OperationTiming.measure(operation,"pocidade.descriptor.decode")){var opened=data.openStream();if(opened.isUnsatisfied())return opened.emptyCast();try(var in=opened.get()){
   var model=com.braintribe.devrock.effective.EffectiveArtifactYaml.read(in.readAllBytes());var artifact=com.braintribe.devrock.effective.EffectiveArtifacts.compiled(model);artifact.getOrigin().setResource(data.getResource());return Maybe.complete(artifact);
  }}catch(Exception e){return Reasons.build(ParseError.T).text("Cannot decode effective artifact descriptor").cause(InternalError.from(e)).toMaybe();}
 }
 /** State belongs to the explicit operation, not the resolver/Wire lifetime. Clones share transport only. */
 private PocidadeArtifactDataResolver in(OperationContext operation){
  return operation.states().acquire(operationState,()->{var scoped=new PocidadeArtifactDataResolver(client,alias,streamingFallback);scoped.operation=operation;scoped.useEffectiveDescriptors=useEffectiveDescriptors;scoped.cacheRoot=cacheRoot;scoped.checkpoint=checkpoint==null?null:checkpoint.fork();scoped.bootstrapScope=bootstrapScope;scoped.classpathWalk=operation.attributes().findOrNull(ClasspathWalkAttribute.class);scoped.transitive=operation.attributes().findAttribute(TransitiveWalkAttribute.class).isPresent();return scoped;});
 }
 @Override public Maybe<PartAvailability> availability(CompiledPartIdentification id){return availability(id,OperationContext.create());}
 @Override public Maybe<PartAvailability> availability(CompiledPartIdentification id,OperationContext operation){return in(operation).availabilityInOperation(id);}
 @Override public Maybe<ArtifactDataResolution> resolvePart(CompiledArtifactIdentification id,PartIdentification part,Version override){return resolvePart(id,part,override,OperationContext.create());}
 @Override public Maybe<ArtifactDataResolution> resolvePart(CompiledArtifactIdentification id,PartIdentification part,Version override,OperationContext operation){return in(operation).resolvePartInOperation(id,part,override);}
 @Override public Maybe<ArtifactDataResolution> resolveMetadata(ArtifactIdentification id,OperationContext operation){
  var scoped=in(operation);var dependency=operation.attributes().findOrNull(DependencyResolutionAttribute.class);
  try{if(dependency!=null&&Objects.equals(id.getGroupId(),dependency.getGroupId())&&Objects.equals(id.getArtifactId(),dependency.getArtifactId()))scoped.prepareVersions(id,dependency.getGroupId()+":"+dependency.getArtifactId()+"#"+dependency.getVersion().asString());return scoped.resolveMetadata(metadata(id,null));}
  catch(ReasonException e){return e.getReason().asMaybe();}catch(Exception e){return communication(e).asMaybe();}
 }
 @Override public Maybe<ArtifactDataResolution> resolveMetadata(CompiledArtifactIdentification id,OperationContext operation){
  var scoped=in(operation);try{scoped.prepare(id);return scoped.resolveMetadata(metadata(id,id.getVersion()));}
  catch(ReasonException e){return e.getReason().asMaybe();}catch(Exception e){return communication(e).asMaybe();}
 }

 /** Transfer only mixer-selected parts. At most five calls run concurrently; endpoint limits may require more waves. */
 @Override public Map<CachePartTransfer,Reason> downloadParts(List<CachePartTransfer> transfers,Function<File,ReadWriteLock> locks,OperationContext operation){try{return in(operation).downloadPartsInOperation(transfers,locks,operation);}catch(ReasonException e){var result=new LinkedHashMap<CachePartTransfer,Reason>();for(var transfer:transfers)result.put(transfer,e.getReason());return result;}}
 private Map<CachePartTransfer,Reason> downloadPartsInOperation(List<CachePartTransfer> transfers,Function<File,ReadWriteLock> locks,OperationContext operation){
  ensureFreshness();
  var completed=new LinkedHashMap<CachePartTransfer,Reason>();var pending=new ArrayList<CachePartTransfer>();
  for(var transfer:transfers){
   if(!(transfer.resolution() instanceof CapturedResolution resolution))continue;
   try{if(resolution.valid(transfer.target().toPath(),resolution.stamp.getChecksums().get("sha256"))){completed.put(transfer,null);continue;}}
   catch(IOException ignored){}
   if(resolution.bytes!=null){completed.put(transfer,resolution.downloadTo(transfer.target(),locks));continue;}
   pending.add(transfer);
  }
  if(pending.isEmpty())return completed;
  pending.sort(Comparator.comparingLong((CachePartTransfer t)->Objects.requireNonNullElse(((CapturedResolution)t.resolution()).stamp.getSize(),1048576L)).reversed());
  var groups=new ArrayList<List<CachePartTransfer>>();var sizes=new ArrayList<Long>();
  for(int i=0;i<Math.min(5,pending.size());i++){groups.add(new ArrayList<>());sizes.add(0L);}
  for(var transfer:pending){long size=Objects.requireNonNullElse(((CapturedResolution)transfer.resolution()).stamp.getSize(),1048576L);int selected=-1;
   for(int i=0;i<groups.size();i++)if(groups.get(i).size()<256&&sizes.get(i)+size<=8589934592L&&(selected<0||sizes.get(i)<sizes.get(selected)))selected=i;
   if(selected<0){selected=groups.size();groups.add(new ArrayList<>());sizes.add(0L);}
   groups.get(selected).add(transfer);sizes.set(selected,sizes.get(selected)+size);
  }
  long deadline=System.nanoTime()+150_000_000_000L;
  var pool=java.util.concurrent.Executors.newFixedThreadPool(Math.min(5,groups.size()));
  var ambient=com.braintribe.utils.collection.impl.AttributeContexts.peek();
  var jobs=new ArrayList<java.util.concurrent.Future<Map<CachePartTransfer,Reason>>>();
  try{
   for(var group:groups)if(!group.isEmpty())jobs.add(pool.submit(()->{com.braintribe.utils.collection.impl.AttributeContexts.push(ambient);try{return downloadChunk(group,locks,deadline);}finally{com.braintribe.utils.collection.impl.AttributeContexts.pop();}}));
   for(var job:jobs)completed.putAll(job.get());
  }catch(InterruptedException e){Thread.currentThread().interrupt();for(var job:jobs)job.cancel(true);for(var transfer:pending)if(!completed.containsKey(transfer))completed.put(transfer,communication(e));}
  catch(Exception e){for(var transfer:pending)if(!completed.containsKey(transfer))completed.put(transfer,communication(e));}
  finally{pool.shutdownNow();}
  return completed;
 }

 private Map<CachePartTransfer,Reason> downloadChunk(List<CachePartTransfer> requested,Function<File,ReadWriteLock> locks,long deadline){
  var completed=new LinkedHashMap<CachePartTransfer,Reason>();var pending=new ArrayList<>(requested);
  for(int attempt=0;attempt<3&&!pending.isEmpty();attempt++){
   var outcomes=downloadChunkOnce(pending,locks,deadline);var retry=new ArrayList<CachePartTransfer>();
   for(var transfer:pending){Reason failure=outcomes.get(transfer);if(failure instanceof CommunicationError&&attempt<2&&System.nanoTime()<deadline&&!Thread.currentThread().isInterrupted())retry.add(transfer);else completed.put(transfer,failure);}
   pending=retry;
   if(!pending.isEmpty())try{Thread.sleep(100L<<attempt);}catch(InterruptedException e){Thread.currentThread().interrupt();for(var transfer:pending)completed.put(transfer,communication(e));break;}
  }
  return completed;
 }

 private final class BulkCapture {
  final CachePartTransfer transfer;final CapturedResolution resolution;final CapturedResolution.Sink sink;final BulkDownloadEntry entry;
  BulkCapture(CachePartTransfer transfer,Function<File,ReadWriteLock> locks,long deadline){
   this.transfer=transfer;resolution=(CapturedResolution)transfer.resolution();
   sink=resolution.new Sink(transfer.target().toPath(),locks,resolution.stamp.getChecksums().get("sha256"),deadline);
   entry=entry(resolution.stamp);entry.getCapture().setOutputStreamProvider(sink::open);
  }
 }

 private Map<CachePartTransfer,Reason> downloadChunkOnce(List<CachePartTransfer> pending,Function<File,ReadWriteLock> locks,long deadline){
  var completed=new LinkedHashMap<CachePartTransfer,Reason>();var captures=new ArrayList<BulkCapture>();var discarded=new LinkedHashMap<BulkCapture,String>();
  try{
   for(var transfer:pending){var resolution=(CapturedResolution)transfer.resolution();if(resolution.valid(transfer.target().toPath(),resolution.stamp.getChecksums().get("sha256")))completed.put(transfer,null);else captures.add(new BulkCapture(transfer,locks,deadline));}
   if(captures.isEmpty())return completed;
   Maybe<BulkDownloadResult> result;try(var timing=timing("pocidade.payload.rpc")){result=client.download(captures.stream().map(c->c.entry).toList(),8589934592L,scopeToken);}
   if(result.isUnsatisfied()){for(var capture:captures)completed.put(capture.transfer,result.whyUnsatisfied());return completed;}
   var expected=new HashSet<String>();for(var capture:captures)expected.add(capture.entry.getCapture().getGlobalId());
   var receipts=new HashMap<String,BulkDownloadEntryResult>();
   for(var receipt:result.get().getEntries())if(!expected.contains(receipt.getCaptureId())||receipts.put(receipt.getCaptureId(),receipt)!=null)throw new IOException("Unknown or duplicate bulk receipt");
   for(var capture:captures){
    try{
     var receipt=receipts.get(capture.entry.getCapture().getGlobalId());if(receipt==null)throw new IOException("Missing bulk receipt");
     if(!receipt.getTransferred()){completed.put(capture.transfer,receipt.getFailure()!=null?receipt.getFailure():communication(new IOException("Failed receipt without Reason")));continue;}
     if(receipt.getFailure()!=null)throw new IOException("Success receipt carries a failure");
     String hash=receipt.getChecksums().get("sha256"),expectedHash=capture.resolution.stamp.getChecksums().get("sha256");
     if(hash==null||expectedHash!=null&&!hash.equalsIgnoreCase(expectedHash))throw new IOException("Receipt differs from selected manifest hash");
     if(capture.resolution.stamp.getSize()!=null&&receipt.getSize()!=capture.resolution.stamp.getSize())throw new IOException("Receipt differs from selected manifest size");
     if(capture.sink.discard){discarded.put(capture,hash);continue;}
     verify(Files.size(capture.sink.temporary),hex(capture.sink.temporary),receipt);capture.sink.commit();
     Reason failure=capture.sink.awaitValid(hash);completed.put(capture.transfer,failure);if(failure==null)capture.sink.events.complete();capture.sink.close();
    }catch(Exception e){completed.put(capture.transfer,communication(e));}
   }
  }catch(Exception e){for(var transfer:pending)if(!completed.containsKey(transfer))completed.put(transfer,communication(e));}
  finally{
   // Release every owned target before waiting for discarded ones: crossed batches must not deadlock.
   for(var capture:captures)try{capture.sink.close();}catch(IOException e){completed.put(capture.transfer,communication(e));}
  }
  for(var entry:discarded.entrySet())try{completed.put(entry.getKey().transfer,entry.getKey().sink.awaitValid(entry.getValue()));}catch(InterruptedException e){Thread.currentThread().interrupt();completed.put(entry.getKey().transfer,communication(e));}catch(Exception e){completed.put(entry.getKey().transfer,communication(e));}
  for(var transfer:pending)if(!completed.containsKey(transfer))completed.put(transfer,communication(new IOException("Bulk transfer has no outcome")));
  return completed;
 }

 private synchronized void ensureFreshness(){ try(var timing = timing("pocidade.freshness")) {
  String externalId=com.braintribe.devrock.mc.api.context.ResolutionScopeAttribute.find(operation);
  long now=System.currentTimeMillis();
  if(scopeToken!=null&&now<scopeExpires&&(externalId==null||now<scopeExpires-300000))return;
  if(scopeToken!=null&&externalId!=null&&now>=scopeExpires){var reason=dev.hiconic.pocidade.model.reason.FreshnessScopeExpired.T.create();reason.setText("Shared pipeline scope expired; explicitly choose a new scope");throw new ReasonException(reason);}
  try{
   var handoff=bootstrapScope!=null&&cacheRoot!=null?bootstrapScope.claimEntry(cacheRoot,externalId):null;
   RepositoryFreshnessScope scope=handoff==null?null:handoff.scope();if(handoff!=null&&checkpoint!=null)checkpoint.adopt(handoff.generation());
   if(scope==null&&checkpoint!=null)scope=checkpoint.open(transitive,externalId);
   else if(scope==null){var response=scopeToken!=null&&externalId!=null?client.renewScope(scopeToken,3600):client.openScope(null,transitive,0,true);if(response.isUnsatisfied())throw new ReasonException(response.whyUnsatisfied());scope=response.get();}
   if(scopeToken!=null&&externalId==null){files.clear();descriptors.clear();inventories.clear();seeds.clear();buffered=0;warmLoaded=false;}
   scopeToken=scope.getToken();scopeExpires=scope.getExpiresAt().getTime();
  }catch(ReasonException e){throw e;}catch(Exception e){throw new ReasonException(communication(e));}
  } }

 private OutputStream timedOutput(OutputStream output){return new FilterOutputStream(output){
  @Override public void write(byte[] bytes,int offset,int length)throws IOException{try(var timing=timing("pocidade.fs.write")){out.write(bytes,offset,length);}}
  @Override public void write(int value)throws IOException{try(var timing=timing("pocidade.fs.write")){out.write(value);}}
  @Override public void close()throws IOException{try(var timing=timing("pocidade.fs.close")){out.close();}}
 };}
 private static Reason communication(Exception e){return Reasons.build(CommunicationError.T).text("Pocidade repository operation failed").cause(InternalError.from(e)).toReason();}
 private String hex(byte[] bytes){ try(var timing = timing("pocidade.hash.memory")) { try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));}catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);} } }
 private String hex(Path file)throws IOException{ try(var timing = timing("pocidade.hash.file")) { try(var input=Files.newInputStream(file)){try{var digest=MessageDigest.getInstance("SHA-256");byte[] buffer=new byte[65536];int n;while((n=input.read(buffer))!=-1)digest.update(buffer,0,n);return HexFormat.of().formatHex(digest.digest());}catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}} } }
 private static void verify(long size,String hash,BulkDownloadEntryResult receipt)throws IOException{if(!receipt.getTransferred()||receipt.getFailure()!=null||size!=receipt.getSize()||!hash.equals(receipt.getChecksums().get("sha256")))throw new IOException("Bulk receipt/hash/size mismatch");}
 private final class CapturedResolution extends BasicArtifactDataResolution implements DirectCacheArtifactDataResolution {
  private final CompiledArtifactIdentification artifact;private final PartIdentification part;private final PreparedFile stamp;private final byte[] bytes;
  CapturedResolution(CompiledArtifactIdentification artifact,PartIdentification part,PreparedFile stamp,byte[] bytes,Resource fallback){super(fallback);setRepositoryId(alias);this.artifact=artifact;this.part=part;this.stamp=stamp;this.bytes=bytes;}
  @Override public Resource getResource(){
   if(!"artifact".equals(part.getClassifier())||!"yaml".equals(part.getType()))return super.getResource();
   var resource=Resource.createTransient(()->{var stream=openStream();if(stream.isUnsatisfied())throw new com.braintribe.gm.model.reason.UnsatisfiedMaybeTunneling(stream);return stream.get();});resource.setName(path(stamp.getPart()).substring(path(stamp.getPart()).lastIndexOf('/')+1));resource.setFileSize(stamp.getSize());resource.setMimeType("application/yaml");return resource;
  }
  @Override public Maybe<InputStream> openStream(){
   if(bytes!=null)return Maybe.complete(new ByteArrayInputStream(bytes));
   if("artifact".equals(part.getClassifier())&&"yaml".equals(part.getType()))try{synchronized(PocidadeArtifactDataResolver.this){String key=path(stamp.getPart());if(!descriptors.containsKey(key))fetchDescriptors(List.of(stamp));return Maybe.complete(new ByteArrayInputStream(descriptors.get(key)));}}catch(ReasonException e){return e.getReason().asMaybe();}catch(Exception e){return communication(e).asMaybe();}
   return super.openStream();
  }
  @Override public Reason downloadTo(File file,Function<File,ReadWriteLock> locks){ try(var timing = timing(bytes!=null?"pocidade.descriptor.install":"pocidade.payload.single")) {
   long deadline=System.nanoTime()+150_000_000_000L;Reason last=null;
   for(int attempt=0;attempt<3;attempt++){
    last=attemptTo(file,locks,deadline);if(!(last instanceof CommunicationError)||System.nanoTime()>=deadline||Thread.currentThread().isInterrupted())return last;
    try{Thread.sleep(100L<<attempt);}catch(InterruptedException e){Thread.currentThread().interrupt();return last;}
   }return last;
   } }
  private Reason attemptTo(File file,Function<File,ReadWriteLock> locks,long deadline){
   Path target=file.toPath();String expected=stamp.getChecksums().get("sha256");try{if(valid(target,expected))return null;}catch(IOException ignored){}
   try(var sink=new Sink(target,locks,expected,deadline)){
    if(bytes!=null){try(var output=sink.open()){output.write(bytes);}if(!sink.discard){if(!hex(sink.temporary).equals(expected))throw new IOException("Descriptor hash mismatch");sink.commit();}return sink.awaitValid(expected);}
    var entry=entry(stamp);entry.getCapture().setOutputStreamProvider(sink::open);var result=client.download(List.of(entry),8589934592L,scopeToken);if(result.isUnsatisfied())return result.whyUnsatisfied();var receipt=result.get().getEntries().stream().filter(r->r.getCaptureId().equals(entry.getCapture().getGlobalId())).findFirst().orElseThrow();if(!receipt.getTransferred())return receipt.getFailure();String actual=receipt.getChecksums().get("sha256");if(!sink.discard){verify(Files.size(sink.temporary),hex(sink.temporary),receipt);sink.commit();}Reason outcome=sink.awaitValid(actual);if(outcome==null&&!sink.discard)sink.events.complete();return outcome;
   }catch(ReasonException e){return e.getReason();}catch(Exception e){return communication(e);}
  }
  private boolean valid(Path target,String sha)throws IOException{return sha!=null&&Files.isRegularFile(target)&&(stamp.getSize()==null||Files.size(target)==stamp.getSize())&&sha.equalsIgnoreCase(hex(target));}
  private final class Sink implements AutoCloseable {
   final Path target;final Function<File,ReadWriteLock> locks;final String expected;final long deadline;Path temporary;Lock lock;boolean discard;final RepositoryDownloadEvents events;
   Sink(Path target,Function<File,ReadWriteLock> locks,String expected,long deadline){this.target=target;this.locks=locks;this.expected=expected;this.deadline=deadline;events=new RepositoryDownloadEvents(stamp.getPart(),alias,target.toString());}
   OutputStream open()throws IOException{ try(var timing = timing("pocidade.fs.open")) { lock=locks.apply(target.toFile()).writeLock();if(!lock.tryLock()){lock=null;discard=true;return OutputStream.nullOutputStream();}if(valid(target,expected)){discard=true;lock.unlock();lock=null;return OutputStream.nullOutputStream();}Files.createDirectories(target.getParent());temporary=Files.createTempFile(target.getParent(),target.getFileName()+".",".part");var output=timedOutput(Files.newOutputStream(temporary));if(bytes!=null)return output;events.start();return new FilterOutputStream(output){@Override public void write(byte[] b,int off,int len)throws IOException{out.write(b,off,len);events.wrote(len);}@Override public void write(int b)throws IOException{out.write(b);events.wrote(1);}}; } }
   void commit()throws IOException{ try(var timing = timing("pocidade.fs.commit")) { Files.move(temporary,target,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);temporary=null; } }
   Reason awaitValid(String sha)throws Exception{if(!discard)return valid(target,sha)?null:Reasons.build(CommunicationError.T).text("Committed cache target did not verify").toReason();while(System.nanoTime()<deadline){Lock probe=locks.apply(target.toFile()).writeLock();if(probe.tryLock()){try{return valid(target,sha)?null:Reasons.build(CommunicationError.T).text("Concurrent cache producer did not publish matching content").toReason();}finally{probe.unlock();}}Thread.sleep(50);}return Reasons.build(CommunicationError.T).text("Cache target remained busy past transfer deadline").toReason();}
   public void close()throws IOException{try{if(temporary!=null)Files.deleteIfExists(temporary);}finally{if(lock!=null){Lock owned=lock;lock=null;owned.unlock();}}}
  }
 }
}
