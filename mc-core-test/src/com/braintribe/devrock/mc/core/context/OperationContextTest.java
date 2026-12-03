// Licensed under the Apache License, Version 2.0.
package com.braintribe.devrock.mc.core.context;

import static org.junit.Assert.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import com.braintribe.common.attribute.TypeSafeAttribute;
import com.braintribe.devrock.mc.api.context.*;
import com.braintribe.devrock.mc.api.resolver.*;
import com.braintribe.devrock.mc.core.resolver.*;
import com.braintribe.gm.model.reason.Maybe;
import com.braintribe.model.artifact.compiled.*;
import com.braintribe.model.artifact.essential.ArtifactIdentification;
import com.braintribe.devrock.mc.api.commons.VersionInfo;

public class OperationContextTest {
 public interface Label extends TypeSafeAttribute<String> {}
 @Test public void derivationSharesStateButNotPathAttributesAndNewOperationsAreIndependent() {
  var key=OperationStates.<Object>key();var root=OperationContext.create().derive(a->a.set(Label.class,"root"));
  var child=root.derive(a->a.set(Label.class,"child"));
  assertEquals("root",root.attributes().getAttribute(Label.class));assertEquals("child",child.attributes().getAttribute(Label.class));
  assertSame(root.states(),child.states());assertSame(root.states().acquire(key,Object::new),child.states().acquire(key,Object::new));
  var next=child.newOperation();assertEquals("child",next.attributes().getAttribute(Label.class));
  assertNotSame(child.states().acquire(key,Object::new),next.states().acquire(key,Object::new));
 }
 @Test public void parallelTasksExplicitlyShareOneAcquiredState() throws Exception {
  var context=OperationContext.create();var key=OperationStates.<Object>key();var calls=new AtomicInteger();var pool=Executors.newFixedThreadPool(5);
  try {var jobs=new ArrayList<Future<Object>>();for(int i=0;i<30;i++)jobs.add(pool.submit(()->context.derive(a->a.set(Label.class,"worker")).states().acquire(key,()->{calls.incrementAndGet();return new Object();})));
   Object state=jobs.get(0).get(5,TimeUnit.SECONDS);for(var job:jobs)assertSame(state,job.get(5,TimeUnit.SECONDS));assertEquals(1,calls.get());
  } finally {pool.shutdownNow();}
 }
 @Test public void rangeKeepsOriginalDependencyAndAttributesThroughTheDependencyCache() {
  var dependency=CompiledDependencyIdentification.parse("test:library#[1,2)");var calls=new AtomicInteger();
  var versions=new ArtifactVersionsResolver(){public List<VersionInfo> getVersions(ArtifactIdentification id){throw new AssertionError("context lost");}public Maybe<List<VersionInfo>> getVersionsReasoned(ArtifactIdentification id){throw new AssertionError("context lost");}
   @Override public Maybe<List<VersionInfo>> getVersionsReasoned(ArtifactIdentification id,OperationContext op){assertEquals("request",op.attributes().getAttribute(Label.class));assertSame(dependency,op.attributes().getAttribute(DependencyResolutionAttribute.class));calls.incrementAndGet();return Maybe.complete(List.of(new BasicVersionInfo(com.braintribe.model.version.Version.parse("1.5"))));}};
  var resolver=new CachingDependencyResolver(new BasicDependencyResolver(versions));var operation=OperationContext.create().derive(a->a.set(Label.class,"request"));
  assertEquals("1.5",resolver.resolveDependency(dependency,operation).get().getVersion().asString());resolver.resolveDependency(dependency,operation);assertEquals(1,calls.get());
  resolver.resolveDependency(dependency,operation.newOperation());assertEquals(2,calls.get());assertTrue(operation.attributes().findAttribute(DependencyResolutionAttribute.class).isEmpty());
 }
 @Test public void oldImplementationsRemainUsableWithAnExplicitContext() {
  DependencyResolver old=id->Maybe.complete(CompiledArtifactIdentification.parse("test:library#1.0"));
  assertEquals("1.0",old.resolveDependency(CompiledDependencyIdentification.parse("test:library#[1,2)"),OperationContext.create()).get().getVersion().asString());
 }
 @Test public void actualWalkerPropagatesContextAcrossWorkersAndStartsFreshStateForEveryWalk() {
  var states=ConcurrentHashMap.<OperationStates>newKeySet();var threads=ConcurrentHashMap.<Thread>newKeySet();
  java.util.function.Consumer<OperationContext> check=op->{assertEquals("caller",op.attributes().getAttribute(Label.class));assertTrue(op.attributes().findAttribute(TransitiveWalkAttribute.class).isPresent());states.add(op.states());threads.add(Thread.currentThread());};
  DependencyResolver dependency=new DependencyResolver(){public Maybe<CompiledArtifactIdentification> resolveDependency(CompiledDependencyIdentification id){throw new AssertionError("Context lost at dependency resolver");}
   public Maybe<CompiledArtifactIdentification> resolveDependency(CompiledDependencyIdentification id,OperationContext op){check.accept(op);return Maybe.complete(CompiledArtifactIdentification.parse(id.getGroupId()+":"+id.getArtifactId()+"#1.0"));}};
  CompiledArtifactResolver artifacts=new CompiledArtifactResolver(){public Maybe<CompiledArtifact> resolve(CompiledArtifactIdentification id){throw new AssertionError("Context lost at artifact resolver");}
   public Maybe<CompiledArtifact> resolve(CompiledArtifactIdentification id,OperationContext op){check.accept(op);var result=CompiledArtifact.T.create();result.setGroupId(id.getGroupId());result.setArtifactId(id.getArtifactId());result.setVersion(id.getVersion());if(id.getArtifactId().equals("root"))for(String name:List.of("left","right"))result.getDependencies().add(CompiledDependency.from(CompiledDependencyIdentification.parse("test:"+name+"#1.0")));return Maybe.complete(result);}};
  ArtifactPartResolver parts=new ArtifactPartResolver(){public Maybe<ArtifactDataResolution> resolvePart(CompiledArtifactIdentification id,com.braintribe.model.artifact.essential.PartIdentification part,com.braintribe.model.version.Version version){throw new AssertionError("Context lost at POM resolver");}
   public Maybe<ArtifactDataResolution> resolvePart(CompiledArtifactIdentification id,com.braintribe.model.artifact.essential.PartIdentification part,com.braintribe.model.version.Version version,OperationContext op){check.accept(op);return Maybe.complete(new BasicArtifactDataResolution(com.braintribe.model.resource.Resource.createTransient(()->new java.io.ByteArrayInputStream(new byte[0]))));}};
  var walker=new com.braintribe.devrock.mc.core.resolver.transitive.BasicTransitiveDependencyResolver();walker.setDependencyResolver(dependency);walker.setDirectArtifactResolver(artifacts);walker.setRedirectAwareArtifactResolver(artifacts);walker.setArtifactDataResolver(parts);walker.postConstruct();
  var outer=OperationContext.create().derive(a->a.set(Label.class,"caller"));var settings=com.braintribe.devrock.mc.api.transitive.TransitiveResolutionContext.build().done();
  try {for(int i=1;i<=2;i++){var result=walker.resolve(settings,List.of(CompiledDependencyIdentification.parse("test:root#1.0")),outer);assertFalse(result.hasFailed());assertEquals(3,result.getSolutions().size());assertEquals(i,states.size());}
   assertTrue(outer.attributes().findAttribute(TransitiveWalkAttribute.class).isEmpty());assertFalse(states.contains(outer.states()));assertTrue(threads.stream().anyMatch(t->t!=Thread.currentThread()));
  } finally {walker.preDestroy();}
 }

 @Test public void classpathWalkAndItsFinalEnrichmentShareTheSameOperation() {
  var outer=OperationContext.create().derive(a->a.set(Label.class,"caller"));var seen=new java.util.concurrent.atomic.AtomicReference<OperationContext>();var enriched=new java.util.concurrent.atomic.AtomicBoolean();
  var transitive=new com.braintribe.devrock.mc.api.transitive.TransitiveDependencyResolver(){
   public com.braintribe.model.artifact.analysis.AnalysisArtifactResolution resolve(com.braintribe.devrock.mc.api.transitive.TransitiveResolutionContext c,Iterable<? extends CompiledTerminal> terminals){throw new AssertionError("Walk context lost");}
   public com.braintribe.model.artifact.analysis.AnalysisArtifactResolution resolve(com.braintribe.devrock.mc.api.transitive.TransitiveResolutionContext c,Iterable<? extends CompiledTerminal> terminals,OperationContext op){assertTrue(op.attributes().findAttribute(TransitiveWalkAttribute.class).isPresent());assertEquals("caller",op.attributes().getAttribute(Label.class));assertEquals(com.braintribe.devrock.mc.api.classpath.ClasspathResolutionScope.compile,op.attributes().getAttribute(ClasspathWalkAttribute.class).scope());seen.set(op);return com.braintribe.model.artifact.analysis.AnalysisArtifactResolution.T.create();}
  };
  var parts=new com.braintribe.devrock.mc.api.download.PartEnricher(){
   public void enrich(com.braintribe.devrock.mc.api.download.PartEnrichingContext c,com.braintribe.model.artifact.analysis.AnalysisArtifactResolution r){throw new AssertionError("Enrichment context lost");}
   public void enrich(com.braintribe.devrock.mc.api.download.PartEnrichingContext c,Iterable<com.braintribe.model.artifact.analysis.AnalysisArtifact> artifacts){throw new AssertionError("Enrichment context lost");}
   public void enrich(com.braintribe.devrock.mc.api.download.PartEnrichingContext c,com.braintribe.model.artifact.analysis.AnalysisArtifactResolution r,OperationContext op){assertSame(seen.get().states(),op.states());enriched.set(true);}
  };
  var resolver=new com.braintribe.devrock.mc.core.resolver.classpath.BasicClasspathDependencyResolver();resolver.setTransitiveDependencyResolver(transitive);resolver.setPartEnricher(parts);
  resolver.resolve(com.braintribe.devrock.mc.api.classpath.ClasspathResolutionContext.build().enrichJar(true).done(),List.of(),outer);
  assertTrue(enriched.get());assertNotSame(outer.states(),seen.get().states());
 }
 @Test public void originalCompilationAndCompactWalkResultsHaveSeparateOperationCaches(){
  var calls=new AtomicInteger();var cache=new CachingCompiledArtifactAssocResolver<String>();cache.setDelegate(new CompiledArtifactIdentificationAssocResolver<String>(){
   public Maybe<String> resolve(CompiledArtifactIdentification id){throw new AssertionError("Operation lost");}
   public Maybe<String> resolve(CompiledArtifactIdentification id,OperationContext op){calls.incrementAndGet();return Maybe.complete(OriginalDescriptorAttribute.required(op)?"original":"compact");}
  });var id=CompiledArtifactIdentification.parse("test:library#1.0");var operation=OperationContext.create();var original=operation.derive(a->a.set(OriginalDescriptorAttribute.class,true));
  assertEquals("compact",cache.resolve(id,operation).get());assertEquals("original",cache.resolve(id,original).get());assertEquals("compact",cache.resolve(id,operation).get());assertEquals("original",cache.resolve(id,original).get());assertEquals(2,calls.get());
 }

 @org.junit.Test public void callerScopeIsCapturedWithoutLeakingUnrelatedAmbientAttributes(){
  var context=com.braintribe.utils.collection.impl.AttributeContexts.derivePeek().set(com.braintribe.devrock.mc.api.context.ResolutionScopeAttribute.class,"pipeline-attempt-1").set(Label.class,"private").build();
  com.braintribe.utils.collection.impl.AttributeContexts.push(context);
  try{
   var operation=OperationContext.create();assertEquals("pipeline-attempt-1",com.braintribe.devrock.mc.api.context.ResolutionScopeAttribute.find(operation));assertNull(operation.attributes().findOrNull(Label.class));
   var derived=operation.derive(a->a.set(com.braintribe.devrock.mc.api.context.ResolutionScopeAttribute.class,"explicit"));assertEquals("explicit",com.braintribe.devrock.mc.api.context.ResolutionScopeAttribute.find(derived));assertSame(operation.states(),derived.states());assertNotSame(operation.states(),operation.newOperation().states());
   for(String invalid:new String[]{"","  ","bad\nvalue","x".repeat(513)})try{com.braintribe.devrock.mc.api.context.ResolutionScopeAttribute.validate(invalid);fail("Invalid scope accepted");}catch(IllegalArgumentException expected){}
  }finally{com.braintribe.utils.collection.impl.AttributeContexts.pop();}
 }

}
