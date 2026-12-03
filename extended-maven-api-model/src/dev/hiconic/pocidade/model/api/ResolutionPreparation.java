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
package dev.hiconic.pocidade.model.api;
import java.util.List;
import com.braintribe.model.generic.GenericEntity;
import com.braintribe.gm.model.reason.Reason;
import com.braintribe.model.generic.reflection.*;
public interface ResolutionPreparation extends GenericEntity {
 /** Accepted streaming entry bound; zero from an older server means the legacy limit of 256. */
 int getMaxBulkEntries(); void setMaxBulkEntries(int value);
 EntityType<ResolutionPreparation> T=EntityTypes.T(ResolutionPreparation.class);
 Reason getFailure(); void setFailure(Reason value);
 String getRepositoryName(); void setRepositoryName(String value);
 String getPreparationId(); void setPreparationId(String value);
 List<PreparedTerminal> getTerminals(); void setTerminals(List<PreparedTerminal> value);
 List<PreparedFile> getDescriptors(); void setDescriptors(List<PreparedFile> value);
 List<PreparedArtifact> getArtifacts(); void setArtifacts(List<PreparedArtifact> value);
 List<PreparedInvalidation> getInvalidations(); void setInvalidations(List<PreparedInvalidation> value);
 boolean getEffectiveDescriptors(); void setEffectiveDescriptors(boolean value);
 boolean getComplete(); void setComplete(boolean value);
 long getElapsedMillis(); void setElapsedMillis(long value);
 String getResolutionScope(); void setResolutionScope(String value);
}
