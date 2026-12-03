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
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.apache.http.HttpHost;
import org.apache.http.impl.client.HttpClientBuilder;
import org.apache.http.client.protocol.HttpClientContext;
import com.braintribe.devrock.model.repository.ResolvingMavenHttpRepository;
import com.braintribe.gm.model.reason.Maybe;
import com.braintribe.model.generic.eval.Evaluator;
import com.braintribe.model.processing.service.common.eval.ConfigurableServiceRequestEvaluator;
import com.braintribe.model.processing.service.api.aspect.DomainIdAspect;
import com.braintribe.model.processing.webrpc.client.GmWebRpcRemoteServiceProcessor;
import com.braintribe.model.service.api.ServiceRequest;
import com.braintribe.transport.http.DefaultHttpClientProvider;
import com.braintribe.transport.http.ClientParameters;
import com.braintribe.utils.stream.api.StreamPipes;
import dev.hiconic.pocidade.model.api.*;
/** Optional, typed API adapter. Does not change mc repository ordering or install files behind its cache. */
public final class PocidadeRepositoryClient implements AutoCloseable {
 private final String repositoryName;
 private final String identity;
 String identity(){return identity;}
 private final Evaluator<ServiceRequest> evaluator;
 private final GmWebRpcRemoteServiceProcessor transport;
 /** Select explicitly by modeled type; ordinary/offline repositories require no API probing. */
 public static Optional<PocidadeRepositoryClient> openIfSupported(com.braintribe.devrock.model.repository.Repository repository){return repository instanceof ResolvingMavenHttpRepository pocidade&&!repository.getOffline()?Optional.of(new PocidadeRepositoryClient(pocidade)):Optional.empty();}
 public PocidadeRepositoryClient(ResolvingMavenHttpRepository repository){this(repository,repository.getUser()==null?null:"Basic "+Base64.getEncoder().encodeToString((repository.getUser()+":"+Objects.toString(repository.getPassword(),"")).getBytes(StandardCharsets.UTF_8)));}
 public PocidadeRepositoryClient(ResolvingMavenHttpRepository repository,String authorization){
  require(repository.getRepositoryName()!=null&&!repository.getRepositoryName().isBlank(),"Logical repositoryName required");repositoryName=repository.getRepositoryName();
  require(repository.getApiUrl()!=null,"Pocidade apiUrl required");URI endpoint=URI.create(repository.getApiUrl());require(Set.of("http","https").contains(endpoint.getScheme())&&endpoint.getHost()!=null&&endpoint.getUserInfo()==null,"API URL must be absolute HTTP(S) without user info");
  identity=endpoint.toString()+"|"+repositoryName+"|actor:"+PocidadeWarmState.hash(Objects.toString(authorization,"anonymous"));
  transport=new GmWebRpcRemoteServiceProcessor();transport.setUrl(endpoint.toString());transport.setStreamPipeFactory(StreamPipes.simpleFactory());
  if(authorization!=null){
   transport.setHttpClientProvider(new DefaultHttpClientProvider(){@Override public HttpClientBuilder provideClientBuilder(ClientParameters parameters)throws Exception{return super.provideClientBuilder(parameters).addInterceptorFirst((org.apache.http.HttpRequestInterceptor)(request,context)->{HttpHost host=HttpClientContext.adapt(context).getTargetHost();int expected=endpoint.getPort()>=0?endpoint.getPort():"https".equals(endpoint.getScheme())?443:80;int actual=host.getPort()>=0?host.getPort():"https".equals(host.getSchemeName())?443:80;if(endpoint.getHost().equalsIgnoreCase(host.getHostName())&&endpoint.getScheme().equalsIgnoreCase(host.getSchemeName())&&expected==actual)request.setHeader("Authorization",authorization);else request.removeHeaders("Authorization");});}});
  }
  var configured=new ConfigurableServiceRequestEvaluator();configured.setServiceProcessor(transport);evaluator=configured;
 }
 /** Injection point for an existing modeled evaluator, including application/session integration. */
 public PocidadeRepositoryClient(String repositoryName,Evaluator<ServiceRequest> evaluator){require(repositoryName!=null&&!repositoryName.isBlank(),"Logical repositoryName required");this.repositoryName=repositoryName;this.identity="injected:"+repositoryName;this.evaluator=Objects.requireNonNull(evaluator);transport=null;}
 public Maybe<ResolutionPreparation> prepare(Collection<String> terminals,PreparationMode mode,ResolutionScope scope){return prepare(terminals,mode,scope,null);}
 public Maybe<ResolutionPreparation> prepare(Collection<String> terminals,PreparationMode mode,ResolutionScope scope,String token){var request=PrepareResolution.T.create();request.setRepositoryName(repositoryName);request.setTerminals(new ArrayList<>(terminals));request.setMode(mode);request.setScope(scope);request.setResolutionScope(token);return prepare(request);}
 public Maybe<ResolutionPreparation> prepare(Collection<String> terminals,PreparationMode mode,ResolutionScope scope,String token,boolean effective){var request=PrepareResolution.T.create();request.setRepositoryName(repositoryName);request.setTerminals(new ArrayList<>(terminals));request.setMode(mode);request.setScope(scope);request.setResolutionScope(token);request.setEffectiveDescriptors(effective);return prepare(request);}
 public Maybe<ResolutionPreparation> prepare(PrepareResolution request){require(repositoryName.equals(request.getRepositoryName()),"Request must use the configured logical repository");var evaluation=request.eval(evaluator);evaluation.setAttribute(DomainIdAspect.class,"pocidade");return evaluation.getReasoned();}
 public Maybe<RepositoryInventory> inventory(String path,boolean fetch){return inventory(path,fetch,null);}
 public Maybe<RepositoryInventory> inventory(String path,boolean fetch,String token){var request=ListRepositoryPath.T.create();request.setRepositoryName(repositoryName);request.setPath(path);request.setFile(true);request.setFetch(fetch);request.setResolutionScope(token);var evaluation=request.eval(evaluator);evaluation.setAttribute(DomainIdAspect.class,"pocidade");return evaluation.getReasoned();}
 public Maybe<RepositoryInventory> inventoryDirectory(String path){var request=ListRepositoryPath.T.create();request.setRepositoryName(repositoryName);request.setPath(path);request.setFile(false);request.setFetch(false);request.setPageLimit(0);var evaluation=request.eval(evaluator);evaluation.setAttribute(DomainIdAspect.class,"pocidade");return evaluation.getReasoned();}
 public Maybe<BulkDownloadResult> download(List<BulkDownloadEntry> entries,long maxBytes){return download(entries,maxBytes,null);}
 public Maybe<BulkDownloadResult> download(List<BulkDownloadEntry> entries,long maxBytes,String token){var request=BulkDownload.T.create();request.setRepositoryName(repositoryName);request.setEntries(entries);request.setMaxBytes(maxBytes);request.setResolutionScope(token);var evaluation=request.eval(evaluator);evaluation.setAttribute(DomainIdAspect.class,"pocidade");return evaluation.getReasoned();}

 public Maybe<RepositoryFreshnessScope> openScope(String cursor,boolean transitive){return openScope(cursor,transitive,0);}
 public Maybe<RepositoryFreshnessScope> openScope(String cursor,boolean transitive,int depth){return openScope(cursor,transitive,depth,false);}
 public Maybe<RepositoryFreshnessScope> openScope(String cursor,boolean transitive,int depth,boolean head){return openScope(cursor,transitive,depth,head,List.of(),0);}
 public Maybe<RepositoryFreshnessScope> openScope(String cursor,boolean transitive,int depth,boolean head,List<PreparedFile> metadata,int leaseSeconds){var request=OpenResolutionScope.T.create();request.setRepositoryName(repositoryName);request.setCursor(cursor);request.setTransitive(transitive);request.setDepth(depth);request.setStartAtHead(head);request.setKnownMetadata(metadata);request.setLeaseSeconds(leaseSeconds);var evaluation=request.eval(evaluator);evaluation.setAttribute(DomainIdAspect.class,"pocidade");return evaluation.getReasoned();}
 public Maybe<RepositoryFreshnessScope> renewScope(String token,int seconds){var request=RenewResolutionScope.T.create();request.setRepositoryName(repositoryName);request.setResolutionScope(token);request.setLeaseSeconds(seconds);var evaluation=request.eval(evaluator);evaluation.setAttribute(DomainIdAspect.class,"pocidade");return evaluation.getReasoned();}
 public Maybe<RepositoryChanges> changes(String cursor,String token,boolean refresh){return changes(cursor,token,refresh,false);}
 public Maybe<RepositoryChanges> changes(String cursor,String token,boolean refresh,boolean head){var request=GetRepositoryChanges.T.create();request.setRepositoryName(repositoryName);request.setCursor(cursor);request.setResolutionScope(token);request.setRefresh(refresh);request.setStartAtHead(head);var evaluation=request.eval(evaluator);evaluation.setAttribute(DomainIdAspect.class,"pocidade");return evaluation.getReasoned();}
 /** Typed administration uses the same normal authorization/domain as all other calls. */
 @SuppressWarnings("unchecked") public <T> Maybe<T> administration(ServiceRequest request){var evaluation=request.eval(evaluator);evaluation.setAttribute(DomainIdAspect.class,"pocidade");return (Maybe<T>)evaluation.getReasoned();}
 @Override public void close(){if(transport!=null)transport.close();}
 private static void require(boolean value,String text){if(!value)throw new IllegalArgumentException(text);}
}
