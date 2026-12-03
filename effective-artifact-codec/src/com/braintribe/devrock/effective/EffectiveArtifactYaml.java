// Licensed under the Apache License, Version 2.0.
package com.braintribe.devrock.effective;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import com.braintribe.codec.marshaller.api.*;
import com.braintribe.codec.marshaller.common.ConfigurableScalarEntityParsers;
import com.braintribe.codec.marshaller.yaml.YamlMarshaller;
import com.braintribe.devrock.model.artifact.effective.*;
import com.braintribe.model.generic.GenericEntity;
import com.braintribe.model.version.VersionExpression;

/** One typed model, with lossless entity scalar shortcuts on both read and write. */
public final class EffectiveArtifactYaml {
 private EffectiveArtifactYaml() {}
 private static final ConfigurableScalarEntityParsers SCALARS=new ConfigurableScalarEntityParsers();
 static {
  SCALARS.addParser(EffectiveArtifactAddress.T,EffectiveArtifactYaml::address);
  SCALARS.addFormatter(EffectiveArtifactAddress.T,EffectiveArtifactYaml::addressText);
  SCALARS.addParser(EffectiveArtifactKey.T,EffectiveArtifactYaml::key);
  SCALARS.addFormatter(EffectiveArtifactKey.T,a->simple(a,Set.of("groupId","artifactId"))?a.getGroupId()+":"+a.getArtifactId():null);
  SCALARS.addParser(EffectiveDependencySelector.T,EffectiveArtifactYaml::selector);
  SCALARS.addFormatter(EffectiveDependencySelector.T,EffectiveArtifactYaml::selectorText);
  SCALARS.addParser(EffectiveDependency.T,EffectiveArtifactYaml::dependency);
  SCALARS.addFormatter(EffectiveDependency.T,EffectiveArtifactYaml::dependencyText);
 }
 public static EffectiveArtifactAddress address(String text) {
  if(text==null||!text.matches("[^\\s:#/@]+:[^\\s:#/@]+#[^\\s/@]+"))throw new IllegalArgumentException("Expected groupId:artifactId#version expression");
  int colon=text.indexOf(':'),hash=text.indexOf('#');VersionExpression.parse(text.substring(hash+1));
  var a=EffectiveArtifactAddress.T.create();a.setGroupId(text.substring(0,colon));a.setArtifactId(text.substring(colon+1,hash));a.setVersion(text.substring(hash+1));return a;
 }
 public static EffectiveArtifactKey key(String text) {
  if(text==null||!text.matches("[^\\s:#/@]+:[^\\s:#/@]+"))throw new IllegalArgumentException("Expected groupId:artifactId");
  int colon=text.indexOf(':');var a=EffectiveArtifactKey.T.create();a.setGroupId(text.substring(0,colon));a.setArtifactId(text.substring(colon+1));return a;
 }
 public static EffectiveDependency dependency(String text) {
  var d=EffectiveDependency.T.create();d.setSelector(selector(text));return d;
 }
 public static EffectiveDependencySelector selector(String text) {
  var d=EffectiveDependencySelector.T.create();int at=text.lastIndexOf('@');
  if(at>=0){d.setScope(text.substring(at+1));text=text.substring(0,at);if(!d.getScope().matches("[A-Za-z0-9_.-]+"))throw new IllegalArgumentException("Invalid dependency scope");}
  int slash=text.indexOf('/');if(slash>=0){String part=text.substring(slash+1);text=text.substring(0,slash);int colon=part.indexOf(':');
   d.setClassifier(colon<0?null:part.substring(0,colon));d.setType(colon<0?part:part.substring(colon+1));
   if(!d.getType().matches("[A-Za-z0-9_.-]+")||d.getClassifier()!=null&&!d.getClassifier().matches("[A-Za-z0-9_.-]*"))throw new IllegalArgumentException("Invalid dependency part");}
  int hash=text.indexOf('#');
  if(hash>0&&text.substring(0,hash).indexOf(':')<0){
   if(!text.matches("[^\\s:#/@]+#[^\\s/@]+"))throw new IllegalArgumentException("Expected relative artifactId#version expression");
   VersionExpression.parse(text.substring(hash+1));d.setArtifactId(text.substring(0,hash));d.setVersion(text.substring(hash+1));d.setGroupId(null);
  }else {var address=address(text);d.setGroupId(address.getGroupId());d.setArtifactId(address.getArtifactId());d.setVersion(address.getVersion());}
  return d;
 }
 public static String coordinate(EffectiveArtifactAddress a){return a.getGroupId()+":"+a.getArtifactId()+"#"+a.getVersion();}
 private static String addressText(EffectiveArtifactAddress a){if(!simple(a,Set.of("groupId","artifactId","version"))||a.getGroupId()==null||a.getArtifactId()==null||a.getVersion()==null)return null;String text=coordinate(a);try{address(text);return text;}catch(IllegalArgumentException invalid){return null;}}
 private static String dependencyText(EffectiveDependency d) {
  return simple(d,Set.of("selector"))&&d.getSelector()!=null?selectorText(d.getSelector()):null;
 }
 private static String selectorText(EffectiveDependencySelector d) {
  if(!simple(d,Set.of("groupId","artifactId","version","scope","type","classifier"))||d.getArtifactId()==null||d.getVersion()==null)return null;
  String coordinate=d.getGroupId()==null?d.getArtifactId()+"#"+d.getVersion():coordinate(d);try{selector(coordinate);}catch(IllegalArgumentException invalid){return null;}
  String scope=Objects.toString(d.getScope(),"compile"),type=Objects.toString(d.getType(),"jar"),classifier=Objects.toString(d.getClassifier(),"");
  if(!scope.matches("[A-Za-z0-9_.-]+")||!type.matches("[A-Za-z0-9_.-]+")||!classifier.matches("[A-Za-z0-9_.-]*"))return null;
  return coordinate+(!classifier.isEmpty()||!type.equals("jar")?"/"+classifier+":"+type:"")+(!scope.equals("compile")?"@"+scope:"");
 }
 private static boolean simple(GenericEntity e,Set<String> allowed){
  for(var p:e.entityType().getProperties())if(!allowed.contains(p.getName())){var value=p.get(e);if(!p.isEmptyValue(value))return false;}return true;
 }
 public static byte[] write(EffectiveArtifact artifact){EffectiveArtifact compact=artifact.clone(new com.braintribe.model.generic.reflection.StandardCloningContext());dependencyDefaults(compact,true);var out=new ByteArrayOutputStream();new YamlMarshaller().marshall(out,compact,GmSerializationOptions.deriveDefaults().inferredRootType(EffectiveArtifact.T).set(TypeExplicitnessOption.class,TypeExplicitness.never).set(ScalarEntityParsers.class,SCALARS).writeEmptyProperties(false).build());return out.toByteArray();}
 public static EffectiveArtifact read(byte[] bytes){var result=(EffectiveArtifact)new YamlMarshaller().unmarshall(new ByteArrayInputStream(bytes),GmDeserializationOptions.deriveDefaults().setInferredRootType(EffectiveArtifact.T).set(ScalarEntityParsers.class,SCALARS).build());dependencyDefaults(result,false);return result;}
 // YAML entities are created raw; restore protocol defaults explicitly rather than relying on @Initializer.
 private static void dependencyDefaults(EffectiveArtifact artifact,boolean writing){
  if(artifact.getArtifact()==null||artifact.getArtifact().getGroupId()==null||artifact.getArtifact().getGroupId().isBlank())throw new IllegalArgumentException("Fully qualified owner artifact required");
  String ownerGroup=artifact.getArtifact().getGroupId();
  if(writing){if("jar".equals(artifact.getPackaging()))artifact.setPackaging(null);}
  else if(artifact.getPackaging()==null)artifact.setPackaging("jar");
  for(var dependencies:List.of(artifact.getDependencies(),artifact.getManagedDependencies()))for(var dependency:dependencies){
   var d=dependency.getSelector();if(d==null)throw new IllegalArgumentException("Dependency selector required");
   if(writing){if(ownerGroup.equals(d.getGroupId()))d.setGroupId(null);if("compile".equals(d.getScope()))d.setScope(null);if("jar".equals(d.getType()))d.setType(null);}
   else {if(d.getGroupId()==null)d.setGroupId(ownerGroup);if(d.getScope()==null)d.setScope("compile");if(d.getType()==null)d.setType("jar");}
  }
 }

}
