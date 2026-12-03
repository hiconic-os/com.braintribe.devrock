// Licensed under the Apache License, Version 2.0.
package com.braintribe.devrock.model.repository;
import com.braintribe.model.generic.annotation.Initializer;
import com.braintribe.model.generic.annotation.meta.Mandatory;
import com.braintribe.model.generic.reflection.*;
/** Explicit protocol selection. Maven URL and API endpoint need not share an origin. */
public interface ResolvingMavenHttpRepository extends MavenHttpRepository {
 EntityType<ResolvingMavenHttpRepository> T=EntityTypes.T(ResolvingMavenHttpRepository.class);
 @Mandatory String getApiUrl(); void setApiUrl(String value);
 @Mandatory String getRepositoryName(); void setRepositoryName(String value);
 /** Opt out for a POM-only compatibility/performance control. Null means enabled. */
 @Initializer("true") Boolean getUseEffectiveDescriptors(); void setUseEffectiveDescriptors(Boolean value);
 @Initializer("none") RepositoryProbingMethod getProbingMethod();
 @Initializer("none") RepositoryRestSupport getRestSupport();

}
