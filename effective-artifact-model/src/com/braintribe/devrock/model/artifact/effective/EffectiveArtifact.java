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
package com.braintribe.devrock.model.artifact.effective;

import java.util.*;
import com.braintribe.model.generic.GenericEntity;
import com.braintribe.model.generic.annotation.Initializer;
import com.braintribe.model.generic.reflection.*;

public interface EffectiveArtifact extends GenericEntity {
 EntityType<EffectiveArtifact> T=EntityTypes.T(EffectiveArtifact.class);
 EffectiveArtifactAddress getArtifact(); void setArtifact(EffectiveArtifactAddress value);
 @Initializer("'jar'") String getPackaging(); void setPackaging(String value);
 EffectiveArtifactAddress getRelocation(); void setRelocation(EffectiveArtifactAddress value);
 String getArchetype(); void setArchetype(String value);
 List<EffectiveDependency> getDependencies(); void setDependencies(List<EffectiveDependency> value);
 List<EffectiveDependency> getManagedDependencies(); void setManagedDependencies(List<EffectiveDependency> value);
 List<EffectiveArtifactKey> getExclusions(); void setExclusions(List<EffectiveArtifactKey> value);
 List<EffectiveArtifactAddress> getDominants(); void setDominants(List<EffectiveArtifactAddress> value);
 List<EffectiveRedirect> getRedirects(); void setRedirects(List<EffectiveRedirect> value);
}
