// ============================================================================
// Copyright BRAINTRIBE TECHNOLOGY GMBH, Austria, 2002-2022
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//     http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.
// ============================================================================
package com.braintribe.devrock.mc.core.resolver;

import com.braintribe.devrock.mc.api.context.OperationContext;
import com.braintribe.devrock.mc.api.context.OperationStates;
import com.braintribe.devrock.mc.api.resolver.DependencyResolver;
import com.braintribe.devrock.mc.core.declared.commons.HashComparators;
import com.braintribe.gm.model.reason.Maybe;
import com.braintribe.model.artifact.compiled.CompiledArtifactIdentification;
import com.braintribe.model.artifact.compiled.CompiledDependencyIdentification;

/** Dependency results are shared within one operation, never across independent freshness decisions. */
public class CachingDependencyResolver implements DependencyResolver {
    private final DependencyResolver delegate;
    private final OperationStates.Key<OperationCache<Object, Maybe<CompiledArtifactIdentification>>> cache = OperationStates.key();

    public CachingDependencyResolver(DependencyResolver delegate) { this.delegate = delegate; }
	
    @Override
    public Maybe<CompiledArtifactIdentification> resolveDependency(CompiledDependencyIdentification id) {
        return resolveDependency(id, OperationContext.create());
    }
	
    @Override
    public Maybe<CompiledArtifactIdentification> resolveDependency(CompiledDependencyIdentification id, OperationContext operation) {
        return operation.states().acquire(cache, OperationCache::new).get(
                HashComparators.compiledDependencyIdentification.eqProxy(id), () -> delegate.resolveDependency(id, operation));
    }
}
