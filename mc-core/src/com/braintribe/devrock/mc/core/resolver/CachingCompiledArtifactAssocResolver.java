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

import java.util.function.Predicate;
import com.braintribe.caffeine.ValuePredicateStalingCacheExpiry;
import com.braintribe.cc.lcd.EqProxy;
import com.braintribe.cfg.Configurable;
import com.braintribe.cfg.InitializationAware;
import com.braintribe.cfg.Required;
import com.braintribe.devrock.mc.api.context.OperationContext;
import com.braintribe.devrock.mc.api.context.OperationStates;
import com.braintribe.devrock.mc.api.resolver.CompiledArtifactIdentificationAssocResolver;
import com.braintribe.devrock.mc.core.declared.commons.HashComparators;
import com.braintribe.gm.model.reason.Maybe;
import com.braintribe.model.artifact.compiled.CompiledArtifactIdentification;
import com.braintribe.utils.lcd.LazyInitialized;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.LoadingCache;

/** Contextual compiled/declared results cannot suppress a new operation's descriptor refresh. */
public class CachingCompiledArtifactAssocResolver<V> implements CompiledArtifactIdentificationAssocResolver<V>, InitializationAware {
    private CompiledArtifactIdentificationAssocResolver<V> delegate;
    private Predicate<? super V> updateFilter;
    private final OperationStates.Key<LoadingCache<EqProxy<CompiledArtifactIdentification>, LazyInitialized<Maybe<V>>>> cache = OperationStates.key();

    private final OperationStates.Key<LoadingCache<EqProxy<CompiledArtifactIdentification>, LazyInitialized<Maybe<V>>>> originalCache=OperationStates.key();

    @Configurable @Required
    public void setDelegate(CompiledArtifactIdentificationAssocResolver<V> delegate) { this.delegate = delegate; }
    @Configurable
    public void setUpdateFilter(Predicate<? super V> updateFilter) { this.updateFilter = updateFilter; }
    /** Retained for existing manually constructed and Wire-managed clients. */
    @Override public void postConstruct() {}

    private LoadingCache<EqProxy<CompiledArtifactIdentification>, LazyInitialized<Maybe<V>>> newCache(OperationContext operation) {
        Caffeine<Object, Object> builder = Caffeine.newBuilder();
        if (updateFilter != null) builder.expireAfter(new ValuePredicateStalingCacheExpiry<>(updateFilter));
        return builder.build(key -> new LazyInitialized<>(() -> delegate.resolve(key.get(), operation)));
    }
    @Override
    public Maybe<V> resolve(CompiledArtifactIdentification id) { return resolve(id, OperationContext.create()); }
    @Override
    public Maybe<V> resolve(CompiledArtifactIdentification id, OperationContext operation) {
        return operation.states().acquire(com.braintribe.devrock.mc.api.context.OriginalDescriptorAttribute.required(operation)?originalCache:cache, () -> newCache(operation))
                .get(HashComparators.compiledArtifactIdentification.eqProxy(id)).get();
    }
}
