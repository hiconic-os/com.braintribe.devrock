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
import com.braintribe.model.generic.reflection.*;
import com.braintribe.model.generic.GenericEntity;
import java.util.List;
import com.braintribe.model.pagination.Paginated;
public interface RepositoryInventory extends Paginated {
 EntityType<RepositoryInventory> T=EntityTypes.T(RepositoryInventory.class);
 String getRepositoryName(); void setRepositoryName(String repositoryName);
 InventoryLocation getLocation(); void setLocation(InventoryLocation location);
 String getPath(); void setPath(String path);
 boolean getDirectory(); void setDirectory(boolean directory);
 /** True only when the returned directory fully lists its visible stored files. Legacy/unknown and proxy-cache inventories default to false. */
 boolean getCompletePartInventory(); void setCompletePartInventory(boolean value);
 InventoryPart getFile(); void setFile(InventoryPart file);
 List<InventoryEntry> getEntries(); void setEntries(List<InventoryEntry> entries);
}
