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
import java.util.*;
import com.braintribe.model.generic.GenericEntity;
import com.braintribe.model.generic.reflection.*;
import com.braintribe.model.generic.annotation.*;
import com.braintribe.model.generic.annotation.meta.*;
import com.braintribe.model.generic.eval.*;
import com.braintribe.model.service.api.ServiceRequest;
import hiconic.rx.webapi.model.annotation.RequestMapping;
import hiconic.rx.webapi.model.meta.HttpRequestMethod;
@RequestMapping(path="freshness/scopes",method=HttpRequestMethod.POST)
public interface OpenResolutionScope extends RepositoryContentRequest {
 EntityType<OpenResolutionScope> T=EntityTypes.T(OpenResolutionScope.class);
 String getRepositoryName(); void setRepositoryName(String value);
 String getCursor(); void setCursor(String value);
 @Initializer("200") int getLimit(); void setLimit(int value);
 @Override EvalContext<RepositoryFreshnessScope> eval(Evaluator<ServiceRequest> evaluator);
 @Initializer("true") boolean getTransitive(); void setTransitive(boolean value);
 int getDepth(); void setDepth(int value);

 /** Acquire the current head without replay; permitted only without a cursor. */
 /** Previously observed metadata inputs; the server validates them in this newly admitted scope. */
 java.util.List<PreparedFile> getKnownMetadata();void setKnownMetadata(java.util.List<PreparedFile> value);
 /** Zero uses the configured default; positive values are bounded to one hour. */
 int getLeaseSeconds();void setLeaseSeconds(int value);
 boolean getStartAtHead(); void setStartAtHead(boolean value);
}
