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
import java.security.MessageDigest;
import java.util.*;
import com.braintribe.codec.marshaller.yaml.YamlMarshaller;
import dev.hiconic.pocidade.model.api.*;
/** Disposable checksummed model proofs, separate from payload/descriptor files. Caller holds checkpoint lock. */
final class PocidadeWarmState {
 static final int MAX_BYTES=16*1024*1024;
 static String hash(String text){return hash(text.getBytes(StandardCharsets.UTF_8));}
 static String hash(byte[] bytes){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));}catch(Exception e){throw new IllegalStateException(e);}}
 static Object read(Path file){try{if(!Files.isRegularFile(file)||Files.size(file)>MAX_BYTES+65)return null;byte[] raw=Files.readAllBytes(file);if(raw.length<65||raw[64]!='\n')return null;byte[] bytes=Arrays.copyOfRange(raw,65,raw.length);if(!new String(raw,0,64,StandardCharsets.US_ASCII).equals(hash(bytes)))return null;return new YamlMarshaller().unmarshall(new ByteArrayInputStream(bytes));}catch(Exception e){return null;}}
 static void write(Path file,Object value)throws IOException{
  var bytes=new ByteArrayOutputStream();var bounded=new FilterOutputStream(bytes){
   void room(int n)throws IOException{if((long)bytes.size()+n>MAX_BYTES)throw new IOException("Warm proof exceeds bounded size");}
   @Override public void write(int n)throws IOException{room(1);out.write(n);}
   @Override public void write(byte[] b,int off,int len)throws IOException{room(len);out.write(b,off,len);}
  };new YamlMarshaller().marshall(bounded,value);byte[] body=bytes.toByteArray();Files.createDirectories(file.getParent());Path temp=Files.createTempFile(file.getParent(),"proof-",".tmp");
  try{try{Files.setPosixFilePermissions(temp,java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"));}catch(UnsupportedOperationException ignored){}try(var out=Files.newOutputStream(temp)){out.write((hash(body)+"\n").getBytes(StandardCharsets.US_ASCII));out.write(body);}Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}finally{Files.deleteIfExists(temp);}
 }
 static String path(PreparedFile file){var a=file.getPart().getArtifact();String base=a.getGroupId()+":"+a.getArtifactId()+"#"+a.getVersion();if(file.getPart() instanceof NamedRepositoryPartAddress n)return base+"/"+n.getFileName();var p=(ConventionalRepositoryPartAddress)file.getPart();return base+"/"+p.getResolvedVersion()+"/"+p.getClassifier()+":"+p.getType();}
 static ResolutionPreparation merge(ResolutionPreparation old,ResolutionPreparation added){
  var result=ResolutionPreparation.T.create();result.setComplete(true);result.setEffectiveDescriptors(added.getEffectiveDescriptors());result.setMaxBulkEntries(added.getMaxBulkEntries());result.setRepositoryName(added.getRepositoryName());
  var descriptors=new LinkedHashMap<String,PreparedFile>();var artifacts=new LinkedHashMap<String,PreparedArtifact>();
  for(var source:new ResolutionPreparation[]{old,added})if(source!=null){for(var f:source.getDescriptors())if(f.getFailure()==null)descriptors.put(path(f),f);for(var a:source.getArtifacts())if(a.getFailure()==null&&a.getParts().stream().noneMatch(p->p.getFailure()!=null))artifacts.put(a.getArtifact().getGroupId()+":"+a.getArtifact().getArtifactId()+"#"+a.getArtifact().getVersion(),a);}
  result.getDescriptors().addAll(descriptors.values());result.getArtifacts().addAll(artifacts.values());return result;
 }
}
