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
package org.olat.modules.curriculum.reports;

import java.util.List;

import org.olat.basesecurity.GroupMembership;
import org.olat.basesecurity.IdentityRef;
import org.olat.core.id.Identity;

/**
 * The list "Reports via REST" of the Course Planner. The members start the
 * Course Planner reports through REST with the data of the entire system.
 * They may only log in with an API key and never use the user interface.
 *
 * Initial date: 4 Dec 2026<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 */
public interface ReportRestPermissionService {

	/**
	 * @return The memberships with their identities, empty if the list doesn't exist yet
	 */
	List<GroupMembership> getMemberships();

	/**
	 * @param identity The person
	 * @return true if the person is in the list
	 */
	boolean isMember(IdentityRef identity);

	/**
	 * Adds the persons with no other role than "user" and no other
	 * authentication than an API key. The open sessions of the added
	 * persons are ended.
	 *
	 * @param identities The persons to add
	 * @param doer The administrator
	 * @return The added and the refused persons
	 */
	AddResult addMembers(List<Identity> identities, Identity doer);

	/**
	 * Removes the persons and deletes the reports they started through REST.
	 *
	 * @param identities The persons to remove
	 * @param doer The administrator
	 * @return The number of removed persons
	 */
	int removeMembers(List<? extends IdentityRef> identities, Identity doer);

	/**
	 * @param added The persons added, or already in the list
	 * @param refusedRoles The persons refused because they have other roles
	 * @param refusedAuthentications The persons refused because they have other authentications than an API key
	 */
	record AddResult(List<Identity> added, List<Identity> refusedRoles, List<Identity> refusedAuthentications) {
		//
	}
}
