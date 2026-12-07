/**
 * <a href="https://www.openolat.org">
 * OpenOLAT - Online Learning and Training</a><br>
 * <p>
 * Licensed under the Apache License, Version 2.0 (the "License"); <br>
 * you may not use this file except in compliance with the License.<br>
 * You may obtain a copy of the License at the
 * <a href="https://www.apache.org/licenses/LICENSE-2.0">Apache homepage</a>
 * <p>
 * Unless required by applicable law or agreed to in writing,<br>
 * software distributed under the License is distributed on an "AS IS" BASIS, <br>
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. <br>
 * See the License for the specific language governing permissions and <br>
 * limitations under the License.
 * <p>
 * Initial code contributed and copyrighted by<br>
 * frentix GmbH, https://www.frentix.com
 * <p>
 */
package org.olat.modules.coach.reports;

import org.olat.basesecurity.IdentityRef;

/**
 * Says if a person may start the reports through REST with the data of
 * the entire system. Exactly one implementation must exist as Spring bean,
 * none or more than one means no access.
 *
 * Initial date: 4 Dec 2026<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 */
public interface ReportRestAccessProvider {

	/**
	 * Prefix of the sub-path of the exports started through REST, followed
	 * by the identifier of the template.
	 */
	public static final String REST_SUB_PATH_PREFIX = "reports-rest:";

	/**
	 * @param identity The person
	 * @return true if the person is in the list "Reports via REST"
	 */
	boolean isReportRestUser(IdentityRef identity);

}
