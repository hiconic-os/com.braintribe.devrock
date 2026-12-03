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
import com.braintribe.devrock.mc.api.event.*;
import com.braintribe.devrock.model.mc.core.event.*;
import com.braintribe.model.artifact.essential.*;
import com.braintribe.model.generic.reflection.EntityType;
import com.braintribe.model.time.*;
import com.braintribe.model.version.Version;
import com.braintribe.utils.collection.impl.AttributeContexts;
import dev.hiconic.pocidade.model.api.*;
final class RepositoryDownloadEvents {
 private final EventBroadcaster broadcaster=AttributeContexts.peek().findAttribute(EventBroadcasterAttribute.class).orElse(EventBroadcaster.empty);
 private final RepositoryPartAddress address;private final String repository,path;private long started,total;
 RepositoryDownloadEvents(RepositoryPartAddress address,String repository,String path){this.address=address;this.repository=repository;this.path=path;}
 private <T extends PartDownloadEvent>T event(EntityType<T> type){var result=type.create();var scope=address.getArtifact();result.setArtifact(ArtifactIdentification.create(scope.getGroupId(),scope.getArtifactId()));if(scope.getVersion()!=null)result.setVersion(Version.parse(scope.getVersion()));if(address instanceof ConventionalRepositoryPartAddress part)result.setPart(PartIdentification.create(part.getClassifier(),part.getType()));result.setRepositoryOrigin(repository);result.setPath(path);return result;}
 void start(){started=System.nanoTime();broadcaster.sendEvent(event(OnPartDownloading.T));}
 void wrote(int count){total+=count;var e=event(OnPartDownloading.T);e.setDataAmount(count);e.setTotalDataAmount((int)Math.min(Integer.MAX_VALUE,total));broadcaster.sendEvent(e);}
 void complete(){var e=event(OnPartDownloaded.T);e.setDownloadSize(total);e.setElapsedTime(TimeSpan.create((System.nanoTime()-started)/1_000_000_000.0,TimeUnit.second));broadcaster.sendEvent(e);}
}
