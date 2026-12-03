// Licensed under the Apache License, Version 2.0.
package com.braintribe.devrock.effective;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import com.braintribe.model.generic.GenericEntity;
import com.braintribe.devrock.model.artifact.effective.EffectiveArtifact;

/** Versioned, length-framed semantic SHA-256. No YAML, file, or whole-model serialization buffer. */
public final class EffectiveArtifactFingerprint {
 private EffectiveArtifactFingerprint() {}
 public static String of(EffectiveArtifact artifact){return digest(artifact);}
 private static String digest(Object value){try{var md=MessageDigest.getInstance("SHA-256");try(var out=new DataOutputStream(new DigestOutputStream(OutputStream.nullOutputStream(),md))){text(out,"devrock-effective-artifact-v1");write(out,value);}return HexFormat.of().formatHex(md.digest());}catch(IOException|NoSuchAlgorithmException e){throw new IllegalStateException(e);}}
 private static void text(DataOutputStream out,String value)throws IOException{var bytes=value.getBytes(StandardCharsets.UTF_8);out.writeInt(bytes.length);out.write(bytes);}
 private static void write(DataOutputStream out,Object value)throws IOException{
  if(value==null){out.writeByte(0);return;}
  if(value instanceof GenericEntity e){out.writeByte(1);text(out,e.entityType().getTypeSignature());var props=e.entityType().getProperties().stream().filter(p->!Set.of("id","globalId","partition").contains(p.getName())).sorted(Comparator.comparing(p->p.getName())).toList();out.writeInt(props.size());for(var p:props){text(out,p.getName());Object v=p.get(e);if(p.getName().equals("classifier")&&"".equals(v))v=null;if(e instanceof com.braintribe.devrock.model.artifact.effective.EffectiveDependencySelector&&v==null){if(p.getName().equals("scope"))v="compile";if(p.getName().equals("type"))v="jar";}if(e instanceof EffectiveArtifact&&p.getName().equals("packaging")&&v==null)v="jar";if((p.getName().equals("tags")||p.getName().equals("exclusions"))&&v instanceof Collection<?> values){var hashes=values.stream().map(EffectiveArtifactFingerprint::digest).distinct().sorted().toList();out.writeByte(7);out.writeInt(hashes.size());for(var hash:hashes)text(out,hash);}else write(out,v);}return;}
  if(value instanceof Set<?> set){out.writeByte(2);var hashes=set.stream().map(EffectiveArtifactFingerprint::digest).sorted().toList();out.writeInt(hashes.size());for(var hash:hashes)text(out,hash);return;}
  if(value instanceof List<?> list){out.writeByte(3);out.writeInt(list.size());for(var item:list)write(out,item);return;}
  if(value instanceof Boolean b){out.writeByte(4);out.writeBoolean(b);return;}
  if(value instanceof Integer n){out.writeByte(5);out.writeInt(n);return;}
  if(value instanceof String s){out.writeByte(6);text(out,s);return;}
  throw new IllegalArgumentException("Unsupported semantic value: "+value.getClass());
 }
}
