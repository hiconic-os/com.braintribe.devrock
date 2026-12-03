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
public interface PreparedArtifact extends GenericEntity {
 EntityType<PreparedArtifact> T=EntityTypes.T(PreparedArtifact.class);
 Reason getFailure(); void setFailure(Reason value);
 ArtifactCoordinates getArtifact(); void setArtifact(ArtifactCoordinates value);
 /** Base parts, with checksum values on each file. Derived checksum sidecars are not enumerated. */
 List<PreparedFile> getParts(); void setParts(List<PreparedFile> value);
 /** True only when every eligible repository branch has authoritative local inventory. */
 boolean getInventoryComplete(); void setInventoryComplete(boolean value);
}
