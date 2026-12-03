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
import com.braintribe.model.generic.eval.*;
import com.braintribe.model.service.api.ServiceRequest;
import hiconic.rx.webapi.model.annotation.RequestMapping;
import hiconic.rx.webapi.model.meta.HttpRequestMethod;
/** Resolve a logical Maven path to a file or an immediate, policy-filtered directory listing. */
@RequestMapping(path="inventory",method=HttpRequestMethod.GET)
public interface ListRepositoryPath extends ArtifactBrowseRequest {
 /** Require existing remote content to have a persisted upstream checksum verification too. */
 boolean getVerifyChecksum(); void setVerifyChecksum(boolean value);
 /** Revalidate mutable upstream metadata even on a sealed path or within a freshness window. */
 boolean getRefreshMetadata(); void setRefreshMetadata(boolean value);
 EntityType<ListRepositoryPath> T=EntityTypes.T(ListRepositoryPath.class);
 /** Repository-relative decoded path. A trailing slash explicitly selects a directory. */
 Boolean getFile(); void setFile(Boolean file);
 Boolean getFetch(); void setFetch(Boolean fetch);
 String getPath(); void setPath(String path);
 @Override EvalContext<RepositoryInventory> eval(Evaluator<ServiceRequest> evaluator);
 /** Explicitly enumerate virtual checksum sidecars; base-part checksum maps are always present. */
 boolean getIncludeChecksums(); void setIncludeChecksums(boolean value);
}
