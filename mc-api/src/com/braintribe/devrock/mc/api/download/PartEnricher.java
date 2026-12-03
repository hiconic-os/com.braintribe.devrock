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
package com.braintribe.devrock.mc.api.download;

import java.util.Collections;

import com.braintribe.model.artifact.analysis.AnalysisArtifact;
import com.braintribe.model.artifact.analysis.AnalysisArtifactResolution;

public interface PartEnricher {
	void enrich(PartEnrichingContext context, AnalysisArtifactResolution resolution);
	void enrich(PartEnrichingContext context, Iterable<AnalysisArtifact> solutions);
	
	default void enrich(PartEnrichingContext context, AnalysisArtifact solution) {
		enrich(context, Collections.singleton(solution));
	}

 default void enrich(PartEnrichingContext context, AnalysisArtifactResolution resolution, com.braintribe.devrock.mc.api.context.OperationContext operation) { enrich(context,resolution); }
 default void enrich(PartEnrichingContext context, Iterable<AnalysisArtifact> solutions, com.braintribe.devrock.mc.api.context.OperationContext operation) { enrich(context,solutions); }

}
