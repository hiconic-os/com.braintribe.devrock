package com.braintribe.devrock.mc.core.context;
import static org.junit.Assert.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import com.braintribe.devrock.mc.api.context.*;
import com.braintribe.devrock.mc.api.transitive.TransitiveResolutionContext;
import com.braintribe.devrock.mc.core.resolver.transitive.BasicTransitiveDependencyResolver;

public class OperationControlTest {
 @Test public void controlSurvivesPathDerivationAndNestedOperationBoundariesAcrossThreads()throws Exception{
  AtomicInteger events=new AtomicInteger();var control=new OperationControl(event->events.incrementAndGet());
  var operation=OperationContext.create().derive(a->a.set(OperationControl.Attribute.class,control));
  var derived=operation.newOperation().derive(a->{});assertSame(control,OperationControl.find(derived));
  var pool=Executors.newSingleThreadExecutor();try{
   pool.submit(()->{OperationControl.find(derived).completed("artifact");OperationControl.find(derived).cancel();}).get(2,TimeUnit.SECONDS);
   assertEquals(1,events.get());assertThrows(CancellationException.class,()->OperationControl.check(operation));
  }finally{pool.shutdownNow();}
  OperationControl.check(OperationContext.create());
 }
 @Test public void cancelledWalkDoesNotStartDependencyWork(){
  var control=new OperationControl(event->{});control.cancel();
  var operation=OperationContext.create().derive(a->a.set(OperationControl.Attribute.class,control));
  var resolver=new BasicTransitiveDependencyResolver();resolver.postConstruct();
  try{assertThrows(CancellationException.class,()->resolver.resolve(TransitiveResolutionContext.build().done(),List.of(),operation));}
  finally{resolver.preDestroy();}
 }
}
