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
import com.braintribe.model.generic.annotation.Abstract;
import com.braintribe.model.generic.reflection.*;
/** Optional authentication. Content policy is evaluated inside the API for both anonymous and authenticated callers.
 * Maven HTTP adapters must evaluate these requests with the caller's context, never elevate to a system caller.
 */
@Abstract
public interface RepositoryContentRequest extends PocidadeRequest {
 EntityType<RepositoryContentRequest> T=EntityTypes.T(RepositoryContentRequest.class);

 /** Optional, opaque server-issued token sharing freshness across calls. */
 String getResolutionScope(); void setResolutionScope(String value);
}
