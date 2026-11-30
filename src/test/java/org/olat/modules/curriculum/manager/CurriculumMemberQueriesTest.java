/**
 * <a href="http://www.openolat.org">
 * OpenOLAT - Online Learning and Training</a><br>
 * <p>
 * Licensed under the Apache License, Version 2.0 (the "License"); <br>
 * you may not use this file except in compliance with the License.<br>
 * You may obtain a copy of the License at the
 * <a href="http://www.apache.org/licenses/LICENSE-2.0">Apache homepage</a>
 * <p>
 * Unless required by applicable law or agreed to in writing,<br>
 * software distributed under the License is distributed on an "AS IS" BASIS, <br>
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. <br>
 * See the License for the specific language governing permissions and <br>
 * limitations under the License.
 * <p>
 * Initial code contributed and copyrighted by<br>
 * frentix GmbH, http://www.frentix.com
 * <p>
 */
package org.olat.modules.curriculum.manager;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.Assert;
import org.junit.Test;
import org.olat.basesecurity.OrganisationRoles;
import org.olat.basesecurity.OrganisationService;
import org.olat.core.commons.persistence.DB;
import org.olat.core.id.Identity;
import org.olat.core.id.Organisation;
import org.olat.modules.curriculum.Curriculum;
import org.olat.modules.curriculum.CurriculumCalendars;
import org.olat.modules.curriculum.CurriculumElement;
import org.olat.modules.curriculum.CurriculumElementStatus;
import org.olat.modules.curriculum.CurriculumLearningProgress;
import org.olat.modules.curriculum.CurriculumLectures;
import org.olat.modules.curriculum.CurriculumRoles;
import org.olat.modules.curriculum.CurriculumService;
import org.olat.modules.curriculum.model.CurriculumMember;
import org.olat.modules.curriculum.model.CurriculumMemberWithElement;
import org.olat.modules.curriculum.model.MemberImplementationsInfos;
import org.olat.modules.curriculum.model.SearchMemberParameters;
import org.olat.test.JunitTestHelper;
import org.olat.test.OlatTestCase;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 
 * Initial date: 17 juil. 2018<br>
 * @author srosse, stephane.rosse@frentix.com, http://www.frentix.com
 *
 */
public class CurriculumMemberQueriesTest extends OlatTestCase {
	
	@Autowired
	private DB dbInstance;
	@Autowired
	private CurriculumService curriculumService;
	@Autowired
	private CurriculumMemberQueries memberQueries;
	@Autowired
	private OrganisationService organisationService;
	
	@Test
	public void getCurriculumMembers() {
		// add a curriculum owner
		Identity manager = JunitTestHelper.createAndPersistIdentityAsRndUser("cur-manager-1");
		Curriculum curriculum = curriculumService.createCurriculum("CUR-1", "Curriculum 1", "Short desc.", false, null, null);
		dbInstance.commitAndCloseSession();
		curriculumService.addMember(curriculum, manager, CurriculumRoles.curriculumowner);
		dbInstance.commitAndCloseSession();
		
		// get memberships
		SearchMemberParameters params = new SearchMemberParameters(curriculum);
		List<CurriculumMember> members = memberQueries.getCurriculumMembers(params);
		Assert.assertNotNull(members);
		Assert.assertEquals(1, members.size());
		Assert.assertEquals(CurriculumRoles.curriculumowner.name(), members.get(0).getRole());
		Assert.assertEquals(manager, members.get(0).getIdentity());	
	}
	
	@Test
	public void getCurriculumElementMembers() {
		Identity actor = JunitTestHelper.getDefaultActor();
		Identity supervisor = JunitTestHelper.createAndPersistIdentityAsRndUser("cur-supervisor-1");
		Curriculum curriculum = curriculumService.createCurriculum("cur-for-el-4", "Curriculum for element", "Curriculum", false, null, null);
		CurriculumElement element = curriculumService.createCurriculumElement("Element-4", "4. Element",
				CurriculumElementStatus.active, null, null, null, null, CurriculumCalendars.disabled,
				CurriculumLectures.disabled, CurriculumLearningProgress.disabled, curriculum);
		curriculumService.addMember(element, supervisor, CurriculumRoles.curriculumelementowner, actor);
		dbInstance.commitAndCloseSession();
		
		SearchMemberParameters params = new SearchMemberParameters(element);
		List<CurriculumMember> members = memberQueries.getCurriculumElementsMembers(params);
		Assert.assertNotNull(members);
		Assert.assertEquals(1, members.size());
		CurriculumMember member = members.get(0);
		Assert.assertEquals(supervisor, member.getIdentity());
		Assert.assertEquals(CurriculumRoles.curriculumelementowner.name(), member.getRole());
	}
	
	@Test
	public void getCurriculumElementMembersWith() {
		Identity actor = JunitTestHelper.getDefaultActor();
		Identity participant = JunitTestHelper.createAndPersistIdentityAsRndUser("cur-supervisor-1");
		Curriculum curriculum = curriculumService.createCurriculum("cur-for-el-4-with", "Curriculum for element", "Curriculum", false, null, null);
		CurriculumElement element = curriculumService.createCurriculumElement("Element-4-with", "4. Element",
				CurriculumElementStatus.active, null, null, null, null, CurriculumCalendars.disabled,
				CurriculumLectures.disabled, CurriculumLearningProgress.disabled, curriculum);
		curriculumService.addMember(element, participant, CurriculumRoles.participant, actor);
		dbInstance.commitAndCloseSession();
		
		SearchMemberParameters params = new SearchMemberParameters(element);
		List<CurriculumMemberWithElement> members = memberQueries.getCurriculumElementsMembersWith(params);
		Assert.assertNotNull(members);
		Assert.assertEquals(1, members.size());
		CurriculumMemberWithElement member = members.get(0);
		Assert.assertEquals(participant, member.identity());
		Assert.assertEquals(CurriculumRoles.participant.name(), member.role());
	}
	
	@Test
	public void getCurriculumElementMembersByLogin() {
		Identity actor = JunitTestHelper.getDefaultActor();
		Identity masterCoach = JunitTestHelper.createAndPersistIdentityAsRndUser("cur-supervisor-5");
		Curriculum curriculum = curriculumService.createCurriculum("cur-for-el-5", "Curriculum for element", "Curriculum", false, null, null);
		CurriculumElement element = curriculumService.createCurriculumElement("Element-5", "5. Element",
				CurriculumElementStatus.active, null, null, null, null, CurriculumCalendars.disabled,
				CurriculumLectures.disabled, CurriculumLearningProgress.disabled, curriculum);
		curriculumService.addMember(element, masterCoach, CurriculumRoles.mastercoach, actor);
		dbInstance.commitAndCloseSession();
		
		SearchMemberParameters params = new SearchMemberParameters(element);
		params.setLogin("cur-supervisor-5");
		List<CurriculumMember> members = memberQueries.getCurriculumElementsMembers(params);
		Assert.assertNotNull(members);
		Assert.assertEquals(1, members.size());
		CurriculumMember member = members.get(0);
		Assert.assertEquals(masterCoach, member.getIdentity());
		Assert.assertEquals(CurriculumRoles.mastercoach.name(), member.getRole());
		
		// negative test
		SearchMemberParameters negativeParams = new SearchMemberParameters(element);
		negativeParams.setLogin("cur-five");
		List<CurriculumMember> notFoundMembers = memberQueries.getCurriculumElementsMembers(negativeParams);
		Assert.assertNotNull(notFoundMembers);
		Assert.assertTrue(notFoundMembers.isEmpty());
	}

	@Test
	public void getCurriculumElementMembersByRoles() {
		Identity actor = JunitTestHelper.getDefaultActor();
		Identity masterCoach = JunitTestHelper.createAndPersistIdentityAsRndUser("cur-mastercoach-7");
		Identity owner = JunitTestHelper.createAndPersistIdentityAsRndUser("cur-owner-8");
		Identity participant = JunitTestHelper.createAndPersistIdentityAsRndUser("cur-participant-9");
		Curriculum curriculum = curriculumService.createCurriculum("cur-for-el-6", "Curriculum for element", "Curriculum", false, null, null);
		CurriculumElement element = curriculumService.createCurriculumElement("Element-6", "6. Element",
				CurriculumElementStatus.active, null, null, null, null, CurriculumCalendars.disabled,
				CurriculumLectures.disabled, CurriculumLearningProgress.disabled, curriculum);
		curriculumService.addMember(element, masterCoach, CurriculumRoles.mastercoach, actor);
		curriculumService.addMember(element, owner, CurriculumRoles.owner, actor);
		curriculumService.addMember(element, participant, CurriculumRoles.participant, actor);
		dbInstance.commitAndCloseSession();
		
		// 1 role
		SearchMemberParameters ownerParams = new SearchMemberParameters(element);
		ownerParams.setRoles(List.of(CurriculumRoles.owner));
		List<CurriculumMember> owners = memberQueries.getCurriculumElementsMembers(ownerParams);
		assertThat(owners)
			.hasSize(1)
			.extracting(CurriculumMember::getIdentity)
			.containsExactly(owner);
		
		// 2 roles
		SearchMemberParameters twoParams = new SearchMemberParameters(element);
		twoParams.setRoles(List.of(CurriculumRoles.mastercoach, CurriculumRoles.participant));
		List<CurriculumMember> towRolesMembers = memberQueries.getCurriculumElementsMembers(twoParams);
		assertThat(towRolesMembers)
			.hasSize(2)
			.extracting(CurriculumMember::getIdentity)
			.containsExactlyInAnyOrder(masterCoach, participant);
		
		// negative
		SearchMemberParameters noParams = new SearchMemberParameters(element);
		noParams.setRoles(List.of(CurriculumRoles.curriculumelementowner));
		List<CurriculumMember> noMembers = memberQueries.getCurriculumElementsMembers(noParams);
		Assert.assertTrue(noMembers.isEmpty());
	}

	@Test
	public void getCurriculumElementMembersIntersection() {
		Identity actor = JunitTestHelper.getDefaultActor();
		Identity userBoth = JunitTestHelper.createAndPersistIdentityAsRndUser("cur-intersect-both");
		Identity userE1Only = JunitTestHelper.createAndPersistIdentityAsRndUser("cur-intersect-e1");
		Identity userE2Only = JunitTestHelper.createAndPersistIdentityAsRndUser("cur-intersect-e2");
		Identity userMixedRoles = JunitTestHelper.createAndPersistIdentityAsRndUser("cur-intersect-mixed");
		Curriculum curriculum = curriculumService.createCurriculum("cur-intersect", "Curriculum intersect", null, false, null, null);
		CurriculumElement e1 = curriculumService.createCurriculumElement("e1-intersect", "E1",
				CurriculumElementStatus.active, null, null, null, null,
				CurriculumCalendars.disabled, CurriculumLectures.disabled, CurriculumLearningProgress.disabled, curriculum);
		CurriculumElement e2 = curriculumService.createCurriculumElement("e2-intersect", "E2",
				CurriculumElementStatus.active, null, null, null, null,
				CurriculumCalendars.disabled, CurriculumLectures.disabled, CurriculumLearningProgress.disabled, curriculum);
		curriculumService.addMember(e1, userBoth, CurriculumRoles.owner, actor);
		curriculumService.addMember(e2, userBoth, CurriculumRoles.owner, actor);
		curriculumService.addMember(e1, userE1Only, CurriculumRoles.owner, actor);
		curriculumService.addMember(e2, userE2Only, CurriculumRoles.curriculumelementowner, actor);
		curriculumService.addMember(e1, userMixedRoles, CurriculumRoles.owner, actor);
		curriculumService.addMember(e2, userMixedRoles, CurriculumRoles.curriculumelementowner, actor);
		dbInstance.commitAndCloseSession();

		SearchMemberParameters params = new SearchMemberParameters(List.of(e1, e2));
		params.setRoles(List.of(CurriculumRoles.owner, CurriculumRoles.curriculumelementowner));
		List<CurriculumMember> members = memberQueries.getCurriculumElementsMembersIntersection(params);

		assertThat(members)
				.extracting(CurriculumMember::getIdentity)
				.contains(userBoth, userMixedRoles)
				.doesNotContain(userE1Only, userE2Only);
	}

	@Test
	public void getCurriculumElementMembersUnion() {
		Identity actor = JunitTestHelper.getDefaultActor();
		Identity userBoth = JunitTestHelper.createAndPersistIdentityAsRndUser("cur-union-both");
		Identity userE1Only = JunitTestHelper.createAndPersistIdentityAsRndUser("cur-union-e1");
		Identity userE2Only = JunitTestHelper.createAndPersistIdentityAsRndUser("cur-union-e2");
		Identity userMixedRoles = JunitTestHelper.createAndPersistIdentityAsRndUser("cur-union-mixed");
		Curriculum curriculum = curriculumService.createCurriculum("cur-union", "Curriculum union", null, false, null, null);
		CurriculumElement e1 = curriculumService.createCurriculumElement("e1-union", "E1",
				CurriculumElementStatus.active, null, null, null, null,
				CurriculumCalendars.disabled, CurriculumLectures.disabled, CurriculumLearningProgress.disabled, curriculum);
		CurriculumElement e2 = curriculumService.createCurriculumElement("e2-union", "E2",
				CurriculumElementStatus.active, null, null, null, null,
				CurriculumCalendars.disabled, CurriculumLectures.disabled, CurriculumLearningProgress.disabled, curriculum);
		curriculumService.addMember(e1, userBoth, CurriculumRoles.owner, actor);
		curriculumService.addMember(e2, userBoth, CurriculumRoles.owner, actor);
		curriculumService.addMember(e1, userE1Only, CurriculumRoles.owner, actor);
		curriculumService.addMember(e2, userE2Only, CurriculumRoles.curriculumelementowner, actor);
		curriculumService.addMember(e1, userMixedRoles, CurriculumRoles.owner, actor);
		curriculumService.addMember(e2, userMixedRoles, CurriculumRoles.curriculumelementowner, actor);
		dbInstance.commitAndCloseSession();

		SearchMemberParameters params = new SearchMemberParameters(List.of(e1, e2));
		params.setRoles(List.of(CurriculumRoles.owner, CurriculumRoles.curriculumelementowner));
		List<CurriculumMember> members = memberQueries.getCurriculumElementsMembers(params);

		assertThat(members)
				.extracting(CurriculumMember::getIdentity)
				.contains(userBoth, userE1Only, userE2Only, userMixedRoles);
	}
	
	@Test
	public void getMembersByCurriculumOwner() {
		Identity owner = JunitTestHelper.createAndPersistIdentityAsRndUser("cur-owner-1");
		Identity participant = JunitTestHelper.createAndPersistIdentityAsRndUser("cur-participant-12");
		Curriculum curriculum = curriculumService.createCurriculum("cur-for-el-12", "Curriculum for element", "Curriculum", false, null, null);
		CurriculumElement element = curriculumService.createCurriculumElement("Element-12", "12. Element",
				CurriculumElementStatus.active, null, null, null, null, CurriculumCalendars.disabled,
				CurriculumLectures.disabled, CurriculumLearningProgress.disabled, curriculum);
		curriculumService.addMember(curriculum, owner, CurriculumRoles.curriculumowner);
		curriculumService.addMember(element, participant, CurriculumRoles.participant, participant);
		dbInstance.commitAndCloseSession();
		
		List<MemberImplementationsInfos> members = memberQueries.getMembersByManager(owner,
				List.of(CurriculumRoles.participant.name(), CurriculumRoles.coach.name()));
		Assert.assertEquals(1l, members.size());
	}
	
	@Test
	public void getMembersByCurriculummanager() {
		Identity manager = JunitTestHelper.createAndPersistIdentityAsRndUser("cur-manager-2");
		Identity participant = JunitTestHelper.createAndPersistIdentityAsRndUser("cur-participant-12");
		Organisation organisation = organisationService.createOrganisation("Curriculum with members", "CUR-MEM-1", null, null, null, manager);
		Curriculum curriculum = curriculumService.createCurriculum("cur-for-el-12", "Curriculum for element", "Curriculum", false, null, organisation);
		CurriculumElement element = curriculumService.createCurriculumElement("Element-12", "12. Element",
				CurriculumElementStatus.active, null, null, null, null, CurriculumCalendars.disabled,
				CurriculumLectures.disabled, CurriculumLearningProgress.disabled, curriculum);
		curriculumService.addMember(element, participant, CurriculumRoles.participant, participant);
		organisationService.addMember(organisation, manager, OrganisationRoles.curriculummanager, manager);
		dbInstance.commitAndCloseSession();
		
		List<MemberImplementationsInfos> members = memberQueries.getMembersByManager(manager,
				List.of(CurriculumRoles.participant.name(), CurriculumRoles.coach.name()));
		Assert.assertEquals(1l, members.size());
	}
}
