// Licensed under the Apache License, Version 2.0.
package com.braintribe.devrock.mc.core.context;
import static org.junit.Assert.*;
import java.util.concurrent.*;
import org.junit.Test;
import com.braintribe.devrock.mc.api.context.*;

public class OperationTimingTest {
 @Test public void followsExplicitContextAcrossWorkersAndClosesOnce() throws Exception {
  var samples=new ConcurrentLinkedQueue<OperationTiming.Sample>();
  var root=OperationContext.create().derive(a->a.set(OperationTiming.Attribute.class,samples::add));
  var child=root.newOperation().derive(a->{});var pool=Executors.newSingleThreadExecutor();
  try {pool.submit(()->{var span=OperationTiming.measure(child,"test");span.close();span.close();}).get(5,TimeUnit.SECONDS);}
  finally {pool.shutdownNow();}
  assertEquals(1,samples.size());var sample=samples.element();assertEquals("test",sample.phase());assertTrue(sample.endNanos()>=sample.startNanos());assertNotEquals(Thread.currentThread().getId(),sample.threadId());
  try(var ignored=OperationTiming.measure(OperationContext.create(),"absent")){}
  assertEquals(1,samples.size());
 }
 @Test public void diagnosticFailureDoesNotChangeTheOperation() {
  var context=OperationContext.create().derive(a->a.set(OperationTiming.Attribute.class,s->{throw new IllegalStateException("observer");}));
  try(var ignored=OperationTiming.measure(context,"test")){}
 }
}
