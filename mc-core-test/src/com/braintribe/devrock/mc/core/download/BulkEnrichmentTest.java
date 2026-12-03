// Licensed under the Apache License, Version 2.0.
package com.braintribe.devrock.mc.core.download;

import static org.junit.Assert.*;
import java.io.ByteArrayInputStream;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import com.braintribe.common.attribute.TypeSafeAttribute;
import com.braintribe.devrock.mc.api.context.OperationContext;
import com.braintribe.devrock.mc.api.download.*;
import com.braintribe.devrock.mc.api.event.*;
import com.braintribe.devrock.mc.api.resolver.*;
import com.braintribe.devrock.mc.core.resolver.BasicArtifactDataResolution;
import com.braintribe.devrock.model.mc.core.event.*;
import com.braintribe.gm.model.reason.Maybe;
import com.braintribe.gm.model.reason.Reasons;
import com.braintribe.gm.model.reason.essential.NotFound;
import com.braintribe.model.artifact.analysis.AnalysisArtifact;
import com.braintribe.model.artifact.compiled.*;
import com.braintribe.model.artifact.consumable.PartEnrichment;
import com.braintribe.model.artifact.essential.PartIdentification;
import com.braintribe.model.resource.Resource;
import com.braintribe.model.version.Version;
import com.braintribe.processing.async.impl.HubPromise;
import com.braintribe.utils.collection.impl.AttributeContexts;

public class BulkEnrichmentTest {
 public interface Label extends TypeSafeAttribute<String> {}
 private static AnalysisArtifact artifact(String name){var a=AnalysisArtifact.T.create();a.setGroupId("test.bulk");a.setArtifactId(name);a.setVersion("1.0");return a;}
 private static ArtifactDataResolution content(){var result=new BasicArtifactDataResolution(Resource.createTransient(()->new ByteArrayInputStream(new byte[]{1,2,3})));result.setRepositoryId("selected");return result;}
 private static PartEnrichment enrichment(boolean mandatory,String key){var e=PartEnrichment.T.create();e.setType("jar");e.setMandatory(mandatory);e.setKey(key);return e;}
 @Test public void allExpertsRunBeforeAnyDownloadAndLegacyScopesKeepCustomKeys(){
  var calls=new AtomicInteger();var downloads=new AtomicInteger();
  PartDownloadManager legacy=()->(id,part)->{assertEquals(4,calls.get());downloads.incrementAndGet();var p=new HubPromise<Maybe<ArtifactDataResolution>>();p.onSuccess(Maybe.complete(content()));return p;};
  var enricher=new BasicPartEnricher();enricher.setPartDownloadManager(legacy);
  var settings=PartEnrichingContext.build().enrichingExpert(a->{calls.incrementAndGet();return List.of(enrichment(true,"first"));}).enrichingExpert(a->{calls.incrementAndGet();return List.of(enrichment(false,"second"));}).done();
  var artifacts=List.of(artifact("a"),artifact("b"));enricher.enrich(settings,artifacts);
  assertEquals(2,downloads.get());for(var a:artifacts){assertEquals(Set.of("first","second"),a.getParts().keySet());assertSame(a.getParts().get("first").getResource(),a.getParts().get("second").getResource());}
 }
 @Test public void bulkAndFallbackShareContextFailureSemanticsAndLifecycleEvents(){
  var operation=OperationContext.create().derive(a->a.set(Label.class,"request"));var singleCalls=new AtomicInteger();var bulkCalls=new AtomicInteger();
  BulkPartResolver resolver=new BulkPartResolver(){
   public Map<CompiledPartIdentification,Maybe<ArtifactDataResolution>> resolveBulkParts(List<CompiledPartIdentification> parts,OperationContext op){assertSame(operation,op);bulkCalls.incrementAndGet();var results=new HashMap<CompiledPartIdentification,Maybe<ArtifactDataResolution>>();for(var p:parts){if(p.getArtifactId().equals("bulk"))results.put(p,Maybe.complete(content()));if(p.getArtifactId().equals("optional"))results.put(p,Reasons.build(NotFound.T).toMaybe());}return results;}
   public Maybe<ArtifactDataResolution> resolvePart(CompiledArtifactIdentification id,PartIdentification part,Version version){throw new AssertionError("Context lost");}
   public Maybe<ArtifactDataResolution> resolvePart(CompiledArtifactIdentification id,PartIdentification part,Version version,OperationContext op){assertSame(operation,op);assertEquals("request",op.attributes().getAttribute(Label.class));singleCalls.incrementAndGet();return id.getArtifactId().equals("required")?Reasons.build(NotFound.T).toMaybe():Maybe.complete(content());}
  };
  var manager=new BasicPartDownloadManager();manager.setPartResolver(resolver);var enricher=new BasicPartEnricher();enricher.setPartDownloadManager(manager);var artifacts=List.of(artifact("bulk"),artifact("optional"),artifact("required"),artifact("ordinary"));
  var events=new CopyOnWriteArrayList<com.braintribe.model.generic.GenericEntity>();var attributes=AttributeContexts.derivePeek().set(EventBroadcasterAttribute.class,(EventBroadcaster)events::add).build();
  try{AttributeContexts.with(attributes).run(()->enricher.enrich(PartEnrichingContext.build().enrichingExpert(a->List.of(enrichment(!a.getArtifactId().equals("optional"),"payload"))).done(),artifacts,operation));
   assertEquals(1,bulkCalls.get());assertEquals(2,singleCalls.get());assertNotNull(artifacts.get(0).getParts().get("payload").getResource());assertTrue(artifacts.get(1).getParts().isEmpty());assertTrue(artifacts.get(2).getParts().get("payload").getFailure() instanceof NotFound);assertNotNull(artifacts.get(3).getParts().get("payload").getResource());
   assertEquals(4,events.stream().filter(e->e instanceof OnPartDownloadEnqueued).count());assertEquals(4,events.stream().filter(e->e instanceof OnPartDownloadProcessing).count());assertEquals(4,events.stream().filter(e->e instanceof OnPartDownloadProcessed).count());
  }finally{manager.preDestroy();}
 }
 @Test public void ordinaryLegacyResolversStillDownloadInParallel(){
  var started=new CountDownLatch(3);var manager=new BasicPartDownloadManager();manager.setPartResolver((id,part,version)->{started.countDown();try{assertTrue("Single fallback must retain parallel workers",started.await(5,TimeUnit.SECONDS));}catch(InterruptedException e){Thread.currentThread().interrupt();throw new RuntimeException(e);}return Maybe.complete(content());});
  var enricher=new BasicPartEnricher();enricher.setPartDownloadManager(manager);var artifacts=List.of(artifact("a"),artifact("b"),artifact("c"));
  try{enricher.enrich(PartEnrichingContext.build().enrichPart(PartIdentification.create("jar"),true).done(),artifacts);for(var a:artifacts)assertNotNull(a.getParts().get(PartIdentification.create("jar").asString()).getResource());}finally{manager.preDestroy();}
 }
}
