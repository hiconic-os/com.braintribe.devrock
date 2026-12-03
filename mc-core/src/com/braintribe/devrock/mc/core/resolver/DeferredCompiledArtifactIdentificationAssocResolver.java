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

import com.braintribe.devrock.mc.api.context.*;

import java.util.function.Supplier;

import com.braintribe.devrock.mc.api.resolver.CompiledArtifactIdentificationAssocResolver;
import com.braintribe.gm.model.reason.Maybe;
import com.braintribe.model.artifact.compiled.CompiledArtifactIdentification;
import com.braintribe.utils.lcd.LazyInitialized;

public class DeferredCompiledArtifactIdentificationAssocResolver<T> implements CompiledArtifactIdentificationAssocResolver<T> {
	private final LazyInitialized<CompiledArtifactIdentificationAssocResolver<T>> lazyDelegate; 
	
	public DeferredCompiledArtifactIdentificationAssocResolver(
			Supplier<CompiledArtifactIdentificationAssocResolver<T>> delegateSupplier) {
		super();
		lazyDelegate = new LazyInitialized<>(delegateSupplier);
	}

	@Override
	public Maybe<T> resolve(CompiledArtifactIdentification compiledArtifactIdentification) {
		return lazyDelegate.get().resolve(compiledArtifactIdentification);
	}

 @Override public Maybe<T> resolve(CompiledArtifactIdentification id, OperationContext operation) { return lazyDelegate.get().resolve(id, operation); }
}
