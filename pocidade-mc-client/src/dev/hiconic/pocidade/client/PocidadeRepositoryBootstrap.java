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
import java.io.File;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.function.Function;
import com.braintribe.cfg.DestructionAware;
import com.braintribe.devrock.mc.api.repository.RepositoryBootstrapExpert;
import com.braintribe.devrock.model.repository.ResolvingMavenHttpRepository;
import com.braintribe.gm.model.reason.*;
import com.braintribe.gm.model.reason.essential.InternalError;
/** Native startup invalidation. With a Wire-owned handoff, opening the initial scope also supplies cursor deltas. */
public final class PocidadeRepositoryBootstrap implements RepositoryBootstrapExpert,DestructionAware {
 private final PocidadeRepositoryClient client;private final String alias;private final Function<File,ReadWriteLock> locks;private final PocidadeBootstrapScope handoff;
 public PocidadeRepositoryBootstrap(ResolvingMavenHttpRepository repository,Function<File,ReadWriteLock> locks){this(repository,locks,null);}
 public PocidadeRepositoryBootstrap(ResolvingMavenHttpRepository repository,Function<File,ReadWriteLock> locks,PocidadeBootstrapScope handoff){this(new PocidadeRepositoryClient(repository),repository.getName(),locks,handoff);}
 PocidadeRepositoryBootstrap(PocidadeRepositoryClient client,String alias,Function<File,ReadWriteLock> locks,PocidadeBootstrapScope handoff){this.client=client;this.alias=alias;this.locks=locks;this.handoff=handoff;}
 @Override public Reason synchronize(File root){try{var checkpoint=new PocidadeCursorCheckpoint(client,alias,root.toPath(),locks);if(handoff==null)checkpoint.bootstrap();else{String id=com.braintribe.devrock.mc.api.context.ResolutionScopeAttribute.current();var scope=checkpoint.open(true,id);handoff.publish(root.toPath(),scope,checkpoint.generation(),id);}return null;}catch(ReasonException e){return e.getReason();}catch(Exception e){return InternalError.from(e,"Cannot synchronize Pocidade repository cursor");}}
 @Override public void preDestroy(){client.close();}
}
