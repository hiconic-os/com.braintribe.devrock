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
import com.braintribe.model.generic.reflection.*;
import com.braintribe.gm.model.reason.Reason;
/** Stream closure alone is not success. Verify transferred, size and SHA-256 before committing a client file. */
public interface BulkDownloadEntryResult extends GenericEntity {
 EntityType<BulkDownloadEntryResult> T=EntityTypes.T(BulkDownloadEntryResult.class);
 String getCaptureId(); void setCaptureId(String value);
 RepositoryPartAddress getPart(); void setPart(RepositoryPartAddress value);
 /** Derived diagnostic path; the request identity is structured. */
 String getPath(); void setPath(String value);
 String getRevision(); void setRevision(String value);
 long getSize(); void setSize(long value);
 Map<String,String> getChecksums(); void setChecksums(Map<String,String> value);
 boolean getTransferred(); void setTransferred(boolean value);
 Reason getFailure(); void setFailure(Reason value);
}
