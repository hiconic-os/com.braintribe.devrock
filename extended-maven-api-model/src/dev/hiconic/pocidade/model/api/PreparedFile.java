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
import java.util.Map;
import com.braintribe.model.generic.GenericEntity;
import com.braintribe.gm.model.reason.Reason;
import com.braintribe.model.generic.reflection.*;
/** Logical, caller-visible content stamp. Checksums may be unavailable for unobserved proxy parts. */
public interface PreparedFile extends GenericEntity {
 EntityType<PreparedFile> T=EntityTypes.T(PreparedFile.class);
 Reason getFailure(); void setFailure(Reason value);
 RepositoryPartAddress getPart(); void setPart(RepositoryPartAddress value);
 String getRevision(); void setRevision(String value);
 Long getSize(); void setSize(Long value);
 Map<String,String> getChecksums(); void setChecksums(Map<String,String> value);
 /** Generator capability only; no revision/hash is implied until actual retrieval. */
 boolean getPotential(); void setPotential(boolean value);
}
