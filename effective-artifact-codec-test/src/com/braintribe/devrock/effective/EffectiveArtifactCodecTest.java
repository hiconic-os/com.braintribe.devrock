// Licensed under the Apache License, Version 2.0.
package com.braintribe.devrock.effective;
import static org.junit.Assert.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.Test;
import com.braintribe.devrock.model.artifact.effective.*;
import com.braintribe.model.artifact.compiled.*;
import com.braintribe.model.version.Version;
public class EffectiveArtifactCodecTest {
 private EffectiveArtifact artifact(){var a=EffectiveArtifact.T.create();a.setArtifact(EffectiveArtifactYaml.address("test:app#1.0"));return a;}
 @Test public void compactAndComplexDependenciesRoundTripWithoutLosingFields(){
  var a=artifact();a.getDependencies().add(EffectiveArtifactYaml.dependency("test:api#[1,2)/tests:jar@runtime"));
  var d=EffectiveArtifactYaml.dependency("test:complex#2.0");d.setOptional(true);d.setVersionIsNegotiable(true);d.getExclusions().add(EffectiveArtifactYaml.key("legacy:bridge"));d.getTags().add("asset");var pi=EffectiveInstruction.T.create();pi.setTarget("custom");pi.setData("one: two # three");d.getProcessingInstructions().add(pi);a.getDependencies().add(d);
  byte[] bytes=EffectiveArtifactYaml.write(a);String text=new String(bytes,StandardCharsets.UTF_8);assertTrue(text,text.contains("api#[1,2)/tests:jar@runtime"));assertTrue(text,text.contains("exclusions:"));assertTrue(text,text.contains("selector: \"complex#2.0\""));assertTrue(text,text.contains("processingInstructions:"));assertFalse(text,text.contains("!com.braintribe"));
  var b=EffectiveArtifactYaml.read(bytes);assertEquals(EffectiveArtifactFingerprint.of(a),EffectiveArtifactFingerprint.of(b));assertEquals("runtime",b.getDependencies().get(0).getSelector().getScope());assertTrue(b.getDependencies().get(1).getOptional());assertEquals("one: two # three",b.getDependencies().get(1).getProcessingInstructions().get(0).getData());
 }
 @Test public void structuredDependenciesOmitDefaultsWithoutMutatingCaller(){
  var a=artifact();var d=EffectiveArtifactYaml.dependency("test:lib#1.0");d.getExclusions().add(EffectiveArtifactYaml.key("legacy:bridge"));a.getDependencies().add(d);
  var bytes=EffectiveArtifactYaml.write(a);String text=new String(bytes,StandardCharsets.UTF_8);
  assertFalse(text,text.contains("format:"));assertFalse(text,text.contains("fixedInputs:"));assertFalse(text,text.contains("packaging:"));assertEquals("jar",EffectiveArtifactYaml.read(bytes).getPackaging());assertFalse(text,text.contains("optional:"));assertFalse(text,text.contains("versionIsNegotiable:"));assertFalse(text,text.contains("scope:"));assertFalse(text,text.contains("type:"));
  assertEquals("compile",d.getSelector().getScope());assertEquals("jar",d.getSelector().getType());
  var read=EffectiveArtifactYaml.read(bytes).getDependencies().get(0);assertEquals("compile",read.getSelector().getScope());assertEquals("jar",read.getSelector().getType());assertFalse(read.getOptional());
  assertEquals(EffectiveArtifactFingerprint.of(a),EffectiveArtifactFingerprint.of(EffectiveArtifactYaml.read(bytes)));
  d.getSelector().setScope("runtime");d.getSelector().setType("zip");d.setOptional(true);text=new String(EffectiveArtifactYaml.write(a),StandardCharsets.UTF_8);
  assertTrue(text,text.contains("selector: \"lib#1.0/:zip@runtime\""));assertTrue(text,text.contains("optional: true"));
 }
 @Test public void complexDependencyKeepsItsSelectorScalarIncludingScopeAndPart(){
  var a=artifact();var d=EffectiveArtifactYaml.dependency("log4j:log4j#1.2.17/tests:jar@provided");d.getExclusions().add(EffectiveArtifactYaml.key("com.sun.jdmk:jmxtools"));a.getDependencies().add(d);
  String text=new String(EffectiveArtifactYaml.write(a),StandardCharsets.UTF_8);
  assertTrue(text,text.contains("selector: \"log4j:log4j#1.2.17/tests:jar@provided\""));assertFalse(text,text.contains("scope:"));assertFalse(text,text.contains("classifier:"));
  var read=EffectiveArtifactYaml.read(text.getBytes(StandardCharsets.UTF_8));assertEquals("provided",read.getDependencies().get(0).getSelector().getScope());assertEquals("tests",read.getDependencies().get(0).getSelector().getClassifier());assertEquals(EffectiveArtifactFingerprint.of(a),EffectiveArtifactFingerprint.of(read));
  d.getSelector().setScope("custom scope");text=new String(EffectiveArtifactYaml.write(a),StandardCharsets.UTF_8);
  assertTrue(text,text.contains("groupId:"));assertEquals("custom scope",EffectiveArtifactYaml.read(text.getBytes(StandardCharsets.UTF_8)).getDependencies().get(0).getSelector().getScope());
 }
 @Test public void relativeSelectorsInheritOnlyTheOwnerGroupAndKeepTheSemanticHash(){
  var a=artifact();var local=EffectiveArtifactYaml.dependency("test:lib#[1,2)@runtime");local.getExclusions().add(EffectiveArtifactYaml.key("test:excluded"));a.getDependencies().add(local);a.getDependencies().add(EffectiveArtifactYaml.dependency("other:lib#2.0"));
  String text=new String(EffectiveArtifactYaml.write(a),StandardCharsets.UTF_8);assertTrue(text,text.contains("selector: \"lib#[1,2)@runtime\""));assertTrue(text,text.contains("other:lib#2.0"));assertTrue(text,text.contains("test:excluded"));assertEquals("test",local.getSelector().getGroupId());
  var read=EffectiveArtifactYaml.read(text.getBytes(StandardCharsets.UTF_8));assertEquals("test",read.getDependencies().get(0).getSelector().getGroupId());assertEquals("other",read.getDependencies().get(1).getSelector().getGroupId());assertEquals(EffectiveArtifactFingerprint.of(a),EffectiveArtifactFingerprint.of(read));
  // Inheritance also applies when a selector cannot be represented as a scalar.
  local.getSelector().setScope("custom scope");text=new String(EffectiveArtifactYaml.write(a),StandardCharsets.UTF_8);assertEquals("test",EffectiveArtifactYaml.read(text.getBytes(StandardCharsets.UTF_8)).getDependencies().get(0).getSelector().getGroupId());
 }
 @Test public void fingerprintIgnoresSetOrderAndChangesForSemantics(){var a=artifact();var d=EffectiveArtifactYaml.dependency("test:lib#1.0");a.getDependencies().add(d);d.getTags().addAll(List.of("a","b"));String first=EffectiveArtifactFingerprint.of(a);d.getTags().clear();d.getTags().addAll(List.of("b","a"));assertEquals(first,EffectiveArtifactFingerprint.of(a));d.getSelector().setScope("runtime");assertNotEquals(first,EffectiveArtifactFingerprint.of(a));}
 @Test public void stabilityMeansParentAndImportRangesNotOrdinaryDependencyRanges(){var source=CompiledArtifact.T.create();source.setGroupId("test");source.setArtifactId("app");source.setVersion(Version.parse("1.0"));source.getDependencies().add(CompiledDependency.from(CompiledDependencyIdentification.parse("test:lib#[1,2)")));assertTrue(EffectiveArtifacts.hasStableCompilationInputs(source));source.setParent(CompiledDependencyIdentification.parse("test:base#[1,2)"));assertFalse(EffectiveArtifacts.hasStableCompilationInputs(source));source.setParent(null);source.getImports().add(CompiledDependencyIdentification.parse("test:bom#[1,2)"));assertFalse(EffectiveArtifacts.hasStableCompilationInputs(source));}
 @Test public void rejectsAmbiguousOrMalformedShortcuts(){for(String text:List.of("test:lib","test:lib#1.0@","test:lib#1.0/a:b:c","test:lib#1.0@bad scope")){try{EffectiveArtifactYaml.dependency(text);fail(text);}catch(IllegalArgumentException expected){}}}
 @Test public void compactDescriptorReconstitutesDependencyWalkSemantics(){
  var a=artifact();a.setArchetype("model");a.setRelocation(EffectiveArtifactYaml.address("new:app#2.0"));var d=EffectiveArtifactYaml.dependency("test:lib#[1,2)/tests:jar@runtime");d.setOptional(true);d.setVersionIsNegotiable(true);d.getExclusions().add(EffectiveArtifactYaml.key("other:excluded"));d.getTags().add("custom");var instruction=EffectiveInstruction.T.create();instruction.setTarget("custom");instruction.setData("keep");d.getProcessingInstructions().add(instruction);var part=EffectivePart.T.create();part.setClassifier("sources");part.setType("jar");part.setValue("source");d.getParts().add(part);a.getDependencies().add(d);a.getExclusions().add(EffectiveArtifactYaml.key("global:excluded"));a.getDominants().add(EffectiveArtifactYaml.address("other:dominant#[1,3)"));var redirect=EffectiveRedirect.T.create();redirect.setFrom(EffectiveArtifactYaml.address("old:lib#[1,2)"));redirect.setTo(EffectiveArtifactYaml.address("new:lib#2.0"));a.getRedirects().add(redirect);
  var restored=EffectiveArtifacts.compiled(EffectiveArtifactYaml.read(EffectiveArtifactYaml.write(a)));assertSame(restored,restored.getDependencies().get(0).getOrigin());assertNotNull(restored.getOrigin());assertEquals(EffectiveArtifactFingerprint.of(a),EffectiveArtifactFingerprint.of(EffectiveArtifacts.from(restored)));
 }

}
