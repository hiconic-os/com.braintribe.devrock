// Licensed under the Apache License, Version 2.0.
package com.braintribe.devrock.mc.core.view;
import static org.junit.Assert.*;
import java.util.*;
import org.junit.Test;
import com.braintribe.devrock.mc.core.filters.ArtifactFilters;
import com.braintribe.devrock.model.repository.MavenHttpRepository;
import com.braintribe.devrock.model.repository.filters.LockArtifactFilter;
import com.braintribe.devrock.model.repositoryview.RepositoryView;
import com.braintribe.devrock.model.repositoryview.enrichments.ArtifactFilterEnrichment;
import com.braintribe.devrock.model.repositoryview.selectors.ByNameRepositorySelector;
import com.braintribe.model.artifact.compiled.CompiledArtifactIdentification;

public class RepositoryViewCompositionTest {
 private LockArtifactFilter lock(String version){var f=LockArtifactFilter.T.create();f.getLocks().add("test:app#"+version);return f;}
 private RepositoryView view(String version){var view=RepositoryView.T.create();var repository=MavenHttpRepository.T.create();repository.setName("published");repository.setArtifactFilter(lock(version));view.getRepositories().add(repository);return view;}
 @Test public void composesLocksAndSelectorEnrichmentsWithoutResolverOrCache(){
  var first=view("1.0");var second=view("2.0");var enrichment=ArtifactFilterEnrichment.T.create();var selector=ByNameRepositorySelector.T.create();selector.setName("published");enrichment.setSelector(selector);enrichment.setArtifactFilter(lock("3.0"));second.getEnrichments().add(enrichment);
  var definitions=new LinkedHashMap<RepositoryView,com.braintribe.model.artifact.analysis.AnalysisArtifact>();definitions.put(first,null);definitions.put(second,null);
  var result=BasicRepositoryViewResolver.composeRepositoryViews(definitions,false,null,List.of());assertEquals(1,result.getRepositories().size());var filter=ArtifactFilters.forDenotation(result.getRepositories().get(0).getArtifactFilter());for(String version:List.of("1.0","2.0","3.0"))assertTrue(filter.matches(CompiledArtifactIdentification.parse("test:app#"+version)));assertFalse(filter.matches(CompiledArtifactIdentification.parse("test:app#4.0")));
 }
 @Test public void developmentModePreservesRestrictionsAndOpensOtherGroups(){
  var definitions=new LinkedHashMap<RepositoryView,com.braintribe.model.artifact.analysis.AnalysisArtifact>();definitions.put(view("1.0"),null);var result=BasicRepositoryViewResolver.composeRepositoryViews(definitions,true,null,List.of());var filter=ArtifactFilters.forDenotation(result.getRepositories().get(0).getArtifactFilter());assertTrue(filter.matches(CompiledArtifactIdentification.parse("other:app#2.0")));assertFalse(filter.matches(CompiledArtifactIdentification.parse("test:app#2.0")));
 }
}
