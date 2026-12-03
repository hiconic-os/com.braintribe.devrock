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
@RequestMapping(path="changes",method=HttpRequestMethod.GET)
public interface GetRepositoryChanges extends RepositoryContentRequest {
 EntityType<GetRepositoryChanges> T=EntityTypes.T(GetRepositoryChanges.class);
 String getRepositoryName(); void setRepositoryName(String value);
 String getCursor(); void setCursor(String value);
 @Initializer("200") int getLimit(); void setLimit(int value);
 /** False reads only committed local changes, for lightweight client bootstrap. */
 @Initializer("true") boolean getRefresh(); void setRefresh(boolean value);
 @Override EvalContext<RepositoryChanges> eval(Evaluator<ServiceRequest> evaluator);

 /** Acquire the current head without replay; permitted only without a cursor. */
 boolean getStartAtHead(); void setStartAtHead(boolean value);
}
