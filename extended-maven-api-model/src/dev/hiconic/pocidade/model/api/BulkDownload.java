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
import com.braintribe.model.generic.eval.*;
import com.braintribe.model.generic.reflection.*;
import com.braintribe.model.generic.annotation.Initializer;
import com.braintribe.model.service.api.ServiceRequest;
/** Web-RPC bulk transfer: each entry supplies a client-owned CallStreamCapture. No implicit resolve. */
public interface BulkDownload extends RepositoryContentRequest {
 /** Entry bound for the streaming protocol; payload bytes are bounded separately. */
 int MAX_ENTRIES=2048;
 EntityType<BulkDownload> T=EntityTypes.T(BulkDownload.class);
 String getRepositoryName(); void setRepositoryName(String value);
 List<BulkDownloadEntry> getEntries(); void setEntries(List<BulkDownloadEntry> value);
 /** Total transferred byte budget, including failed entries. */
 @Initializer("1073741824L") long getMaxBytes(); void setMaxBytes(long value);
 @Override EvalContext<BulkDownloadResult> eval(Evaluator<ServiceRequest> evaluator);
}
