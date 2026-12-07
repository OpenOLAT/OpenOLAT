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
package org.olat.modules.curriculum.reports.manager;

import java.util.List;

import org.assertj.core.api.Assertions;
import org.junit.Assert;
import org.junit.Test;
import org.olat.basesecurity.GroupMembership;
import org.olat.core.commons.persistence.DB;
import org.olat.core.id.Identity;
import org.olat.modules.curriculum.CurriculumModule;
import org.olat.modules.curriculum.reports.ReportRestPermissionService;
import org.olat.modules.curriculum.reports.ReportRestPermissionService.AddResult;
import org.olat.test.JunitTestHelper;
import org.olat.test.OlatTestCase;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Initial date: 4 Dec 2026<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 */
public class ReportRestPermissionServiceTest extends OlatTestCase {

	@Autowired
	private DB dbInstance;
	@Autowired
	private CurriculumModule curriculumModule;
	@Autowired
	private ReportRestPermissionService reportRestPermissionService;

	@Test
	public void addMembers() {
		Identity admin = JunitTestHelper.findIdentityByLogin("administrator");
		Identity technicalUser = JunitTestHelper.createAndPersistIdentityAsRndUser("rest-perm-1");
		dbInstance.commitAndCloseSession();
		Assert.assertFalse(reportRestPermissionService.isMember(technicalUser));

		AddResult result = reportRestPermissionService.addMembers(List.of(technicalUser), admin);
		dbInstance.commitAndCloseSession();
		Assertions.assertThat(result.added()).containsExactly(technicalUser);
		Assertions.assertThat(result.refusedRoles()).isEmpty();
		Assertions.assertThat(result.refusedAuthentications()).isEmpty();

		Assert.assertNotNull(curriculumModule.getReportsRestGroupKey());
		Assert.assertTrue(reportRestPermissionService.isMember(technicalUser));
		Assertions.assertThat(reportRestPermissionService.getMemberships())
			.extracting(GroupMembership::getIdentity)
			.contains(technicalUser);
	}

	@Test
	public void addMembersTwice() {
		Identity admin = JunitTestHelper.findIdentityByLogin("administrator");
		Identity technicalUser = JunitTestHelper.createAndPersistIdentityAsRndUser("rest-perm-2");
		dbInstance.commitAndCloseSession();

		reportRestPermissionService.addMembers(List.of(technicalUser), admin);
		dbInstance.commitAndCloseSession();
		AddResult result = reportRestPermissionService.addMembers(List.of(technicalUser), admin);
		dbInstance.commitAndCloseSession();
		Assertions.assertThat(result.added()).containsExactly(technicalUser);

		long memberships = reportRestPermissionService.getMemberships().stream()
				.filter(membership -> membership.getIdentity().equals(technicalUser))
				.count();
		Assert.assertEquals(1l, memberships);
	}

	@Test
	public void removeMembers() {
		Identity admin = JunitTestHelper.findIdentityByLogin("administrator");
		Identity technicalUser = JunitTestHelper.createAndPersistIdentityAsRndUser("rest-perm-3");
		Identity otherUser = JunitTestHelper.createAndPersistIdentityAsRndUser("rest-perm-4");
		dbInstance.commitAndCloseSession();
		reportRestPermissionService.addMembers(List.of(technicalUser, otherUser), admin);
		dbInstance.commitAndCloseSession();

		int removed = reportRestPermissionService.removeMembers(List.of(technicalUser), admin);
		dbInstance.commitAndCloseSession();
		Assert.assertEquals(1, removed);
		Assert.assertFalse(reportRestPermissionService.isMember(technicalUser));
		Assert.assertTrue(reportRestPermissionService.isMember(otherUser));

		// Not a member anymore
		Assert.assertEquals(0, reportRestPermissionService.removeMembers(List.of(technicalUser), admin));
	}

	@Test
	public void addMembersWithRoleRefused() {
		Identity admin = JunitTestHelper.findIdentityByLogin("administrator");
		Identity author = JunitTestHelper.createAndPersistRndAuthor("rest-perm-5").getIdentity();

		AddResult result = reportRestPermissionService.addMembers(List.of(author), admin);
		Assertions.assertThat(result.added()).isEmpty();
		Assertions.assertThat(result.refusedRoles()).containsExactly(author);
		Assert.assertFalse(reportRestPermissionService.isMember(author));
	}
}
