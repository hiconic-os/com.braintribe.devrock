// Licensed under the Apache License, Version 2.0.
package com.braintribe.devrock.model.artifact.effective;

import com.braintribe.model.generic.annotation.Initializer;
import com.braintribe.model.generic.reflection.*;

/** Artifact selection and dependency usage, compactly encoded independently of exclusions and instructions. */
public interface EffectiveDependencySelector extends EffectiveArtifactAddress {
 EntityType<EffectiveDependencySelector> T=EntityTypes.T(EffectiveDependencySelector.class);
 @Initializer("'compile'") String getScope(); void setScope(String value);
 @Initializer("'jar'") String getType(); void setType(String value);
 String getClassifier(); void setClassifier(String value);
}
