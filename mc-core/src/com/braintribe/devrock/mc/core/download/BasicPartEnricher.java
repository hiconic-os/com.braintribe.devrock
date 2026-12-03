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
package com.braintribe.devrock.mc.core.download;

import com.braintribe.devrock.mc.api.context.OperationContext;
import com.braintribe.model.artifact.compiled.CompiledPartIdentification;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;

import com.braintribe.cfg.Configurable;
import com.braintribe.cfg.Required;
import com.braintribe.devrock.mc.api.download.PartDownloadManager;
import com.braintribe.devrock.mc.api.download.PartDownloadScope;
import com.braintribe.devrock.mc.api.download.PartEnricher;
import com.braintribe.devrock.mc.api.download.PartEnrichingContext;
import com.braintribe.devrock.mc.api.resolver.ArtifactDataResolution;
import com.braintribe.devrock.mc.core.resolver.common.AnalysisArtifactResolutionPreparation;
import com.braintribe.devrock.model.mc.reason.UnresolvedPart;
import com.braintribe.gm.model.reason.Maybe;
import com.braintribe.gm.model.reason.Reason;
import com.braintribe.gm.model.reason.Reasons;
import com.braintribe.gm.model.reason.essential.InternalError;
import com.braintribe.gm.model.reason.essential.NotFound;
import com.braintribe.logging.Logger;
import com.braintribe.model.artifact.analysis.AnalysisArtifact;
import com.braintribe.model.artifact.analysis.AnalysisArtifactResolution;
import com.braintribe.model.artifact.analysis.AnalysisDependency;
import com.braintribe.model.artifact.analysis.AnalysisTerminal;
import com.braintribe.model.artifact.compiled.CompiledArtifactIdentification;
import com.braintribe.model.artifact.consumable.Part;
import com.braintribe.model.artifact.consumable.PartEnrichment;
import com.braintribe.model.artifact.essential.PartIdentification;
import com.braintribe.processing.async.api.Promise;

public class BasicPartEnricher implements PartEnricher {
	private static Logger log = Logger.getLogger(BasicPartEnricher.class);
	private PartDownloadManager partDownloadManager;
	
	@Configurable @Required
	public void setPartDownloadManager(PartDownloadManager partDownloadManager) {
		this.partDownloadManager = partDownloadManager;
	}
	
	@Override
	public void enrich(PartEnrichingContext context, AnalysisArtifactResolution resolution) {
		enrich(context,resolution,OperationContext.create());
	}

	@Override
	public void enrich(PartEnrichingContext context, Iterable<AnalysisArtifact> solutions) {
		enrich(context,solutions,OperationContext.create());
	}

 @Override public void enrich(PartEnrichingContext context, AnalysisArtifactResolution resolution, OperationContext operation) { new StateFullEnricher(context,operation).enrich(resolution); }
 @Override public void enrich(PartEnrichingContext context, Iterable<AnalysisArtifact> solutions, OperationContext operation) { new StateFullEnricher(context,operation).enrich(solutions); }

	private static class AsyncPartDownloadEntry {
		AnalysisArtifact artifact;
		Promise<Maybe<ArtifactDataResolution>> promise;
		PartEnrichment enrichment;
		
		public AsyncPartDownloadEntry(AnalysisArtifact artifact, PartEnrichment enrichment, Promise<Maybe<ArtifactDataResolution>> promise) {
			super();
			this.artifact = artifact;
			this.enrichment = enrichment;
			this.promise = promise;
		}
	}
	
	private class StateFullEnricher {
		private final PartDownloadScope downloadScope;
		private final List<AsyncPartDownloadEntry> asyncPartDownloadEntries = new ArrayList<>();
		private final PartEnrichingContext context;
		
		public StateFullEnricher(PartEnrichingContext context, OperationContext operation) {
			this.downloadScope=partDownloadManager.openDownloadScope(operation);
			this.context = context;
		}

		public void enrich(AnalysisArtifactResolution resolution) {
			Set<AnalysisArtifact> artifacts = collect(resolution);
			enrich(artifacts, (artifact, reason) -> {
				resolution.getIncompleteArtifacts().add(artifact);
				AnalysisArtifactResolutionPreparation.addFailure(resolution, reason);
			});
		}
		
		private Set<AnalysisArtifact> collect(AnalysisArtifactResolution resolution) {
			Set<AnalysisArtifact> artifacts = new LinkedHashSet<>();
			
			List<AnalysisArtifact> terminalArtifacts = new ArrayList<>();
			
			for (AnalysisTerminal terminal: resolution.getTerminals()) {
				if (terminal instanceof AnalysisArtifact) {
					AnalysisArtifact terminalArtifact = (AnalysisArtifact)terminal;
					collect(terminalArtifact, artifacts);
					terminalArtifacts.add(terminalArtifact);
				}
				else if (terminal instanceof AnalysisDependency)
					collect(((AnalysisDependency)terminal).getSolution(), artifacts);
			}
			
			artifacts.removeAll(terminalArtifacts);
			
			return artifacts;
		}
		
		private void collect(AnalysisArtifact analysisArtifact, Set<AnalysisArtifact> artifacts) {
			if (analysisArtifact == null)
				return;
			
			if (!artifacts.add(analysisArtifact)) 
				return;
			
			AnalysisDependency parent = analysisArtifact.getParent();
			if (parent != null) {
				AnalysisArtifact artifact = parent.getSolution();
				if (artifact == null)
					throw new IllegalStateException("No solution exists for parent: " + parent);

				collect(artifact, artifacts);
				for (AnalysisDependency importDep : artifact.getImports()) {
					AnalysisArtifact importSolution = importDep.getSolution();
					collect( importSolution, artifacts);
				}
			}
			
			for (AnalysisDependency dependency: analysisArtifact.getDependencies()) {
				AnalysisArtifact artifact = dependency.getSolution();
				collect(artifact, artifacts);
			}
		}

		public void enrich(Iterable<AnalysisArtifact> artifacts) {
			enrich(artifacts, (a, r) -> { /* NO OP */ });
		}
		
		public void enrich(Iterable<AnalysisArtifact> artifacts, BiConsumer<AnalysisArtifact, Reason> errorListener) {
			
			for (AnalysisArtifact artifact: artifacts) {
				enrich(artifact);
			}
			

            // All enrichment experts have finished before any transport is selected.
            var requests=new java.util.LinkedHashMap<String,CompiledPartIdentification>();
            for(var entry:asyncPartDownloadEntries){var part=CompiledPartIdentification.from(CompiledArtifactIdentification.from(entry.artifact),entry.enrichment);requests.putIfAbsent(part.asString(),part);}
            var parts=new java.util.ArrayList<>(requests.values());
            var promises=downloadScope.downloadAll(parts);
            if(promises.size()!=parts.size())throw new IllegalStateException("Download scope returned a different number of results");
            var byIdentity=new java.util.HashMap<String,Promise<Maybe<ArtifactDataResolution>>>();
            for(int i=0;i<parts.size();i++)byIdentity.put(parts.get(i).asString(),promises.get(i));
            for(var entry:asyncPartDownloadEntries)entry.promise=byIdentity.get(CompiledPartIdentification.from(CompiledArtifactIdentification.from(entry.artifact),entry.enrichment).asString());
			for (AsyncPartDownloadEntry entry: asyncPartDownloadEntries) {
				Maybe<ArtifactDataResolution> optionalResolution;
				try {
					optionalResolution = entry.promise.get();
				}
				catch (Throwable e) {
					Reason reason = Reasons.build(InternalError.T).text(e.getMessage()) //
							.assign(InternalError::setJavaException, e) //
							.text("Error while resolving part [" + PartIdentification.asString(entry.enrichment) + "] for artifact [" + entry.artifact.asString() + "]") //
							.toReason();
					
					AnalysisArtifactResolutionPreparation.acquireCollatorReason(entry.artifact).getReasons().add(reason);
					
					errorListener.accept(entry.artifact, reason);
					continue;
				}
				
				// TODO: null values for a Maybe is broken - analyze why this is the case
				if (optionalResolution == null) {
					if (entry.enrichment.getMandatory()) {
						String msg = "unexpected failure during download of mandatory part [" + entry.enrichment.asString() + "] of [" + entry.artifact.toString() + "]";
						log.error(msg);
					}
					else {
						String msg = "unexpected failure during download of optional part [" + entry.enrichment.asString() + "] of [" + entry.artifact.toString() + "]";
						log.error(msg);
					}
					continue;
				}
				
				Reason unresolved = null;
				
				if (optionalResolution.isSatisfied()) {
					ArtifactDataResolution partResolution = optionalResolution.get();
					
					// TODO: establish a primitive filesystem cache in case the ArtifactDataResolution tells us that it is not locally backed as a file
					if (partResolution.isBacked()) {
						// TODO: think of async listening
						Part part = Part.T.create();
						part.setResource(partResolution.getResource());
						part.setClassifier(entry.enrichment.getClassifier());
						part.setType(entry.enrichment.getType());
						part.setRepositoryOrigin(partResolution.repositoryId());
						String key = entry.enrichment.getKey();
						if (key == null)
							key = PartIdentification.asString(entry.enrichment);
						
						entry.artifact.getParts().put(key, part);
					}
					else {
						unresolved = Reasons.build(NotFound.T).toReason();
					}
				}
				else {
					unresolved = optionalResolution.whyUnsatisfied();
				}
				
				if (unresolved != null && entry.enrichment.getMandatory()) {				
					// create a failed part equipped with a failure reason
					Part part = Part.T.create();
					part.setClassifier(entry.enrichment.getClassifier());
					part.setType(entry.enrichment.getType());
					part.setFailure(unresolved);
					
					String key = entry.enrichment.getKey();
					if (key == null)
						key = PartIdentification.asString(entry.enrichment);
					
					entry.artifact.getParts().put(key, part);

					// enrich artifact failure
					Reason reason = Reasons.build(UnresolvedPart.T) //
							.enrich( r -> r.setPart(entry.enrichment))
							.enrich( r -> r.setArtifact( CompiledArtifactIdentification.from( entry.artifact)))
							.text("Unresolved required part [" + PartIdentification.asString(entry.enrichment) + "] for artifact [" + entry.artifact.asString() + "]") //
							.cause(unresolved) //
							.toReason();
					
					// add reason to artifact 
					AnalysisArtifactResolutionPreparation.acquireCollatorReason(entry.artifact).getReasons().add(reason);
					
					// notify error
					errorListener.accept(entry.artifact, reason);
				}
			}
		}
		
		private void enrich(AnalysisArtifact analysisArtifact) {
			List<PartEnrichment> enrichments = context.enrichmentExpert().apply(analysisArtifact);
			
			for (PartEnrichment enrichment: enrichments) {
				downloadPart(analysisArtifact, enrichment);
			}
		}


		private void downloadPart(AnalysisArtifact analysisArtifact, PartEnrichment enrichment) {
			Promise<Maybe<ArtifactDataResolution>> promise = null; // Filled after complete demand collection.
			
			AsyncPartDownloadEntry entry = new AsyncPartDownloadEntry(analysisArtifact, enrichment, promise);
			asyncPartDownloadEntries.add(entry);
		}

	}
}
