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
package org.olat.modules.project.manager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.olat.test.JunitTestHelper.random;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.Test;
import org.olat.basesecurity.BaseSecurity;
import org.olat.basesecurity.OrganisationService;
import org.olat.basesecurity.manager.GroupDAO;
import org.olat.core.commons.persistence.DB;
import org.olat.core.commons.services.relevance.PersonalRelevanceService;
import org.olat.core.id.Identity;
import org.olat.core.id.Organisation;
import org.olat.core.id.UserConstants;
import org.olat.core.util.DateUtils;
import org.olat.modules.project.ProjProject;
import org.olat.modules.project.ProjectRole;
import org.olat.modules.project.ProjectService;
import org.olat.modules.project.ProjectStatus;
import org.olat.modules.project.model.ProjProjectInfos;
import org.olat.modules.project.model.ProjProjectQueryParams;
import org.olat.modules.project.model.ProjProjectQueryParams.OrderBy;
import org.olat.modules.project.ui.ProjectBCFactory;
import org.olat.test.JunitTestHelper;
import org.olat.test.OlatTestCase;
import org.olat.user.UserManager;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 
 * Initial date: 16 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public class ProjProjectQueriesTest extends OlatTestCase {
	
	@Autowired
	private DB dbInstance;
	@Autowired
	private GroupDAO groupDao;
	@Autowired
	private ProjectService projectService;
	@Autowired
	private ProjProjectDAO projectDao;
	@Autowired
	private ProjProjectUserInfoDAO projectUserInfoDao;
	@Autowired
	private PersonalRelevanceService personalRelevanceService;
	@Autowired
	private OrganisationService organisationService;
	@Autowired
	private BaseSecurity securityManager;
	@Autowired
	private UserManager userManager;
	
	@Autowired
	private ProjProjectQueries sut;
	
	@Test
	public void orderByActivity() {
		Date now = new Date();
		Identity user = createUser();
		ProjProject project1 = createProject(user);
		ProjProject project2 = createProject(user);
		ProjProject project3 = createProject(user);
		addVisits(project1, user, now, now, now, now, now);
		addVisits(project2, user, now);
		dbInstance.commitAndCloseSession();
		
		assertThat(searchKeys(createRelevanceParams(user, OrderBy.activity)))
				.containsExactly(project1.getKey(), project2.getKey(), project3.getKey());
	}
	
	@Test
	public void orderByActivityAsc() {
		Date now = new Date();
		Identity user = createUser();
		ProjProject project1 = createProject(user);
		ProjProject project2 = createProject(user);
		ProjProject project3 = createProject(user);
		addVisits(project1, user, now, now, now, now, now);
		addVisits(project2, user, now);
		dbInstance.commitAndCloseSession();
		
		ProjProjectQueryParams params = createRelevanceParams(user, OrderBy.activity);
		params.setAsc(true);
		
		assertThat(searchKeys(params)).containsExactly(project2.getKey(), project1.getKey(), project3.getKey());
	}
	
	@Test
	public void orderByNewest() {
		Date now = new Date();
		Identity user = createUser();
		ProjProject project1 = createProject(user);
		ProjProject project2 = createProject(user);
		ProjProject project3 = createProject(user);
		setMemberSince(project1, user, ProjectRole.owner, DateUtils.addDays(now, -10));
		setMemberSince(project2, user, ProjectRole.owner, DateUtils.addDays(now, -1));
		setMemberSince(project3, user, ProjectRole.owner, DateUtils.addDays(now, -5));
		dbInstance.commitAndCloseSession();
		
		assertThat(searchKeys(createRelevanceParams(user, OrderBy.newest)))
				.containsExactly(project2.getKey(), project3.getKey(), project1.getKey());
	}
	
	@Test
	public void orderByRelevanceNewOnTop() {
		Date now = new Date();
		Identity user = createUser();
		ProjProject dailyProject = createDailyUsedProject(user, now);
		ProjProject newProject = createProject(user);
		dbInstance.commitAndCloseSession();
		
		assertThat(searchKeys(createRelevanceParams(user, OrderBy.relevance)))
				.containsExactly(newProject.getKey(), dailyProject.getKey());
	}
	
	@Test
	public void orderByRelevanceNewnessFades() {
		Date now = new Date();
		Identity user = createUser();
		ProjProject dailyProject = createDailyUsedProject(user, now);
		ProjProject olderProject = createProject(user);
		setMemberSince(olderProject, user, ProjectRole.owner, DateUtils.addDays(now, -21));
		dbInstance.commitAndCloseSession();
		
		assertThat(searchKeys(createRelevanceParams(user, OrderBy.relevance)))
				.containsExactly(dailyProject.getKey(), olderProject.getKey());
	}
	
	@Test
	public void orderByRelevanceNow() {
		Date now = new Date();
		Identity user = createUser();
		ProjProject dailyProject = createDailyUsedProject(user, now);
		ProjProject newProject = createProject(user);
		dbInstance.commitAndCloseSession();
		
		ProjProjectQueryParams params = createRelevanceParams(user, OrderBy.relevance);
		params.setNow(now);
		assertThat(searchKeys(params)).containsExactly(newProject.getKey(), dailyProject.getKey());
		
		params.setNow(DateUtils.addDays(now, 60));
		assertThat(searchKeys(params)).containsExactly(dailyProject.getKey(), newProject.getKey());
	}
	
	@Test
	public void orderByRelevanceNoBonusAfterThreeVisits() {
		Date now = new Date();
		Identity user = createUser();
		ProjProject project1 = createProject(user);
		addVisits(project1, user, now, now, now);
		ProjProject project2 = createProject(user);
		setMemberSince(project2, user, ProjectRole.owner, DateUtils.addDays(now, -100));
		addVisits(project2, user, now, now, now, now);
		dbInstance.commitAndCloseSession();
		
		List<Long> relevanceKeys = searchKeys(createRelevanceParams(user, OrderBy.relevance));
		assertThat(relevanceKeys).containsExactly(project2.getKey(), project1.getKey());
		assertThat(relevanceKeys).isEqualTo(searchKeys(createRelevanceParams(user, OrderBy.activity)));
	}
	
	@Test
	public void projectWithoutUserInfo() {
		Identity user = createUser();
		ProjProject project = createProject(user);
		dbInstance.commitAndCloseSession();
		
		List<ProjProjectInfos> infos = sut.searchProjects(createRelevanceParams(user, OrderBy.relevance), 0, -1);
		
		assertThat(infos).hasSize(1);
		assertThat(infos.get(0).project()).isEqualTo(project);
		assertThat(infos.get(0).activity()).isZero();
		assertThat(infos.get(0).visit()).isZero();
	}
	
	@Test
	public void twoRolesOneRow() {
		Date now = new Date();
		Identity user = createUser();
		ProjProject project = createProject(user);
		groupDao.addMembershipOneWay(project.getBaseGroup(), user, ProjectRole.leader.name());
		dbInstance.commitAndCloseSession();
		Date leaderSince = DateUtils.addDays(now, -5);
		setMemberSince(project, user, ProjectRole.leader, leaderSince);
		dbInstance.commitAndCloseSession();
		
		List<ProjProjectInfos> infos = sut.searchProjects(createRelevanceParams(user, OrderBy.newest), 0, -1);
		
		assertThat(infos).hasSize(1);
		assertThat(infos.get(0).memberSince()).isCloseTo(leaderSince, 2000);
		assertThat(sut.countProjects(createRelevanceParams(user, OrderBy.newest))).isEqualTo(1);
	}
	
	@Test
	public void inviteeExcluded() {
		Identity owner = createUser();
		Identity invitee = createUser();
		ProjProject project = createProject(owner);
		groupDao.addMembershipOneWay(project.getBaseGroup(), invitee, ProjectRole.invitee.name());
		dbInstance.commitAndCloseSession();
		
		ProjProjectQueryParams params = createRelevanceParams(invitee, OrderBy.relevance);
		
		assertThat(sut.countProjects(params)).isZero();
		assertThat(sut.searchProjects(params, 0, -1)).isEmpty();
	}
	
	@Test
	public void filterOrphans() {
		Identity user = createUser();
		Identity participant = createUser();
		ProjProject orphan = createProject(user);
		groupDao.addMembershipOneWay(orphan.getBaseGroup(), user, ProjectRole.leader.name());
		ProjProject project = createProject(user);
		groupDao.addMembershipOneWay(project.getBaseGroup(), participant, ProjectRole.participant.name());
		dbInstance.commitAndCloseSession();
		
		ProjProjectQueryParams params = createParams(user);
		params.setOrphan(Boolean.TRUE);
		
		assertThat(searchKeys(params)).containsExactly(orphan.getKey());
		assertThat(sut.countProjects(params)).isEqualTo(1);
	}
	
	@Test
	public void filterMember() {
		String token = random();
		Identity user = createUser();
		
		Identity firstNameMember = createUser();
		firstNameMember.getUser().setProperty(UserConstants.FIRSTNAME, token + "first");
		userManager.updateUserFromIdentity(firstNameMember);
		Identity emailMember = createUser();
		emailMember.getUser().setProperty(UserConstants.EMAIL, token + "@example.org");
		userManager.updateUserFromIdentity(emailMember);
		Identity loginMember = JunitTestHelper.createAndPersistIdentityAsRndUser(token);
		Identity otherMember = createUser();
		Identity invitee = createUser();
		invitee.getUser().setProperty(UserConstants.LASTNAME, token + "last");
		userManager.updateUserFromIdentity(invitee);
		Identity deletedMember = createUser();
		deletedMember.getUser().setProperty(UserConstants.LASTNAME, token + "last");
		userManager.updateUserFromIdentity(deletedMember);
		
		ProjProject firstNameProject = createProjectWithMember(user, firstNameMember, ProjectRole.participant);
		ProjProject emailProject = createProjectWithMember(user, emailMember, ProjectRole.leader);
		ProjProject loginProject = createProjectWithMember(user, loginMember, ProjectRole.client);
		createProjectWithMember(user, otherMember, ProjectRole.participant);
		createProjectWithMember(user, invitee, ProjectRole.invitee);
		createProjectWithMember(user, deletedMember, ProjectRole.participant);
		dbInstance.commitAndCloseSession();
		securityManager.saveIdentityStatus(deletedMember, Identity.STATUS_DELETED, JunitTestHelper.getDefaultActor());
		dbInstance.commitAndCloseSession();
		
		ProjProjectQueryParams params = createParams(user);
		params.setMemberSearchString(token.toUpperCase());
		assertFilter(params, firstNameProject, emailProject, loginProject);
		
		params.setMemberSearchString(random());
		assertFilter(params);
	}
	
	@Test
	public void filterTemplateOwner() {
		Identity user = createUser();
		Identity other = createUser();
		ProjProject ownProject = createProject(user);
		ProjProject otherProject = createProject(other);
		groupDao.addMembershipOneWay(otherProject.getBaseGroup(), user, ProjectRole.participant.name());
		dbInstance.commitAndCloseSession();
		
		ProjProjectQueryParams params = createParams(user);
		params.setOwnedBy(user);
		assertThat(searchKeys(params)).containsExactly(ownProject.getKey());
		
		params = createParams(user);
		params.setNotOwnedBy(user);
		assertThat(searchKeys(params)).containsExactly(otherProject.getKey());
	}
	
	@Test
	public void noActivitySince() {
		Date now = new Date();
		Identity user = createUser();
		ProjProject inactiveProject = createProject(user);
		ProjProject activeProject = createProject(user);
		dbInstance.commitAndCloseSession();
		setActivityDate(inactiveProject, DateUtils.addDays(now, -40));
		dbInstance.commitAndCloseSession();
		
		ProjProjectQueryParams params = createParams(user);
		params.setNoActivitySince(DateUtils.addDays(now, -28));
		
		assertThat(searchKeys(params))
				.containsExactly(inactiveProject.getKey())
				.doesNotContain(activeProject.getKey());
		assertThat(sut.countProjects(params)).isEqualTo(1);
	}
	
	@Test
	public void orderByLastActivity() {
		Date now = new Date();
		Identity user = createUser();
		ProjProject project1 = createProject(user);
		ProjProject project2 = createProject(user);
		ProjProject project3 = createProject(user);
		dbInstance.commitAndCloseSession();
		setActivityDate(project1, DateUtils.addDays(now, -10));
		setActivityDate(project2, DateUtils.addDays(now, -1));
		deleteActivities(project3);
		dbInstance.commitAndCloseSession();
		
		ProjProjectQueryParams params = createParams(user);
		params.setOrderBy(OrderBy.lastActivityDate);
		assertThat(searchKeys(params)).containsExactly(project2.getKey(), project1.getKey(), project3.getKey());
		
		params.setAsc(true);
		assertThat(searchKeys(params)).containsExactly(project1.getKey(), project2.getKey(), project3.getKey());
	}
	
	@Test
	public void orderByColumns() {
		Date now = new Date();
		Identity user = createUser();
		ProjProject project1 = createProject(user);
		ProjProject project2 = createProject(user);
		ProjProject project3 = createProject(user);
		project1 = updateProject(project1, "Alpha", "ref-3", DateUtils.addDays(now, -2), false);
		project2 = updateProject(project2, "Bravo", "ref-1", DateUtils.addDays(now, -1), true);
		project3 = updateProject(project3, "Charlie", "ref-2", DateUtils.addDays(now, -3), false);
		dbInstance.commitAndCloseSession();
		
		assertOrder(user, OrderBy.title, true, project1, project2, project3);
		assertOrder(user, OrderBy.title, false, project3, project2, project1);
		assertOrder(user, OrderBy.externalRef, true, project2, project3, project1);
		assertOrder(user, OrderBy.externalRef, false, project1, project3, project2);
		assertOrder(user, OrderBy.deletedDate, true, project3, project1, project2);
		assertOrder(user, OrderBy.deletedDate, false, project2, project1, project3);
		assertOrder(user, OrderBy.type, true, project1, project3, project2);
		assertOrder(user, OrderBy.type, false, project2, project1, project3);
		assertOrder(user, OrderBy.id, true, project1, project2, project3);
		assertOrder(user, OrderBy.id, false, project3, project2, project1);
	}
	
	@Test
	public void orderByStatus() {
		Identity user = createUser();
		ProjProject activeProject = createProject(user);
		ProjProject doneProject = updateStatus(createProject(user), ProjectStatus.done);
		ProjProject deletedProject = updateStatus(createProject(user), ProjectStatus.deleted);
		dbInstance.commitAndCloseSession();
		
		ProjProjectQueryParams params = createParams(user);
		params.setOrderBy(OrderBy.status);
		params.setAsc(true);
		params.setStatusOrder(List.of(ProjectStatus.done, ProjectStatus.active, ProjectStatus.deleted));
		assertThat(searchKeys(params)).containsExactly(doneProject.getKey(), activeProject.getKey(), deletedProject.getKey());
		
		params.setStatusOrder(List.of(ProjectStatus.deleted, ProjectStatus.done, ProjectStatus.active));
		assertThat(searchKeys(params)).containsExactly(deletedProject.getKey(), doneProject.getKey(), activeProject.getKey());
		
		params.setAsc(false);
		assertThat(searchKeys(params)).containsExactly(activeProject.getKey(), doneProject.getKey(), deletedProject.getKey());
	}
	
	@Test
	public void orderByCreateFromTemplate() {
		Identity user = createUser();
		ProjProject template = updateProject(createProject(user), "Charlie", null, null, true);
		ProjProject deletedTemplate = updateProject(createProject(user), "Alpha", null, null, true);
		deletedTemplate = updateStatus(deletedTemplate, ProjectStatus.deleted);
		ProjProject project = updateProject(createProject(user), "Bravo", null, null, false);
		dbInstance.commitAndCloseSession();
		
		assertOrder(user, OrderBy.createFromTemplate, false, template, deletedTemplate, project);
		assertOrder(user, OrderBy.createFromTemplate, true, deletedTemplate, project, template);
		assertOrder(user, OrderBy.type, false, deletedTemplate, template, project);
	}
	
	@Test
	public void inheritedFilters() {
		Identity user = createUser();
		Organisation organisation = organisationService.createOrganisation(random(), random(), random(), null,
				null, JunitTestHelper.getDefaultActor());
		Organisation templateOrganisation = organisationService.createOrganisation(random(), random(), random(), null,
				null, JunitTestHelper.getDefaultActor());
		ProjProject doneProject = updateStatus(createProject(user), ProjectStatus.done);
		projectService.updateProjectOrganisations(user, doneProject, List.of(organisation));
		ProjProject template = updateProject(createProject(user), "Template", null, null, true);
		projectService.updateTemplateOrganisations(user, template, List.of(templateOrganisation));
		ProjProject projectWithNote = createProject(user);
		projectService.createNote(user, projectWithNote);
		ProjProject project = createProject(user);
		dbInstance.commitAndCloseSession();
		
		ProjProjectQueryParams params = createParams(user);
		params.setProjectKeys(List.of(doneProject, template));
		assertFilter(params, doneProject, template);
		
		params = createParams(user);
		params.setStatus(List.of(ProjectStatus.done));
		assertFilter(params, doneProject);
		
		params = createParams(user);
		params.setTemplate(Boolean.TRUE);
		assertFilter(params, template);
		
		params.setTemplate(Boolean.FALSE);
		assertFilter(params, doneProject, projectWithNote, project);
		
		params = createParams(user);
		params.setArtefactAvailable(Boolean.TRUE);
		assertFilter(params, projectWithNote);
		
		params = new ProjProjectQueryParams();
		params.setProjectOrganisations(List.of(organisation));
		assertFilter(params, doneProject);
		
		params = new ProjProjectQueryParams();
		params.setTemplateOrganisations(List.of(templateOrganisation));
		assertFilter(params, template);
	}
	
	@Test
	public void searchPagingStable() {
		Identity user = createUser();
		for (int i = 0; i < 25; i++) {
			createProject(user);
		}
		dbInstance.commitAndCloseSession();
		
		for (OrderBy orderBy : OrderBy.values()) {
			for (boolean asc : new boolean[] { true, false }) {
				ProjProjectQueryParams params = createRelevanceParams(user, orderBy);
				params.setAsc(asc);
				
				List<Long> keys = new ArrayList<>();
				keys.addAll(toKeys(sut.searchProjects(params, 0, 10)));
				keys.addAll(toKeys(sut.searchProjects(params, 10, 10)));
				keys.addAll(toKeys(sut.searchProjects(params, 20, 10)));
				
				Set<Long> distinctKeys = new HashSet<>(keys);
				assertThat(keys).as("Order by %s, asc %s", orderBy, asc).hasSize(25);
				assertThat(distinctKeys).as("Order by %s, asc %s", orderBy, asc).hasSize(25);
			}
		}
	}
	
	@Test
	public void loadAll() {
		Identity user = createUser();
		for (int i = 0; i < 3; i++) {
			createProject(user);
		}
		dbInstance.commitAndCloseSession();
		
		ProjProjectQueryParams params = createParams(user);
		
		assertThat(sut.searchProjects(params, 0, -1)).hasSize(3);
		assertThat(sut.searchProjects(params, 0, 2)).hasSize(2);
		assertThat(sut.countProjects(params)).isEqualTo(3);
	}
	
	private Identity createUser() {
		return JunitTestHelper.createAndPersistIdentityAsRndUser(random());
	}
	
	private ProjProject createProject(Identity owner) {
		ProjProject project = projectService.createProject(owner, new ProjectBCFactory(), owner);
		project.setTitle("Project");
		return projectDao.save(project);
	}
	
	private ProjProject updateProject(ProjProject project, String title, String externalRef, Date deletedDate, boolean template) {
		project.setTitle(title);
		project.setExternalRef(externalRef);
		project.setDeletedDate(deletedDate);
		project.setTemplatePrivate(template);
		return projectDao.save(project);
	}
	
	private ProjProject updateStatus(ProjProject project, ProjectStatus status) {
		project.setStatus(status);
		return projectDao.save(project);
	}
	
	private void assertOrder(Identity identity, OrderBy orderBy, boolean asc, ProjProject... expected) {
		ProjProjectQueryParams params = createParams(identity);
		params.setOrderBy(orderBy);
		params.setAsc(asc);
		
		List<Long> expectedKeys = List.of(expected).stream().map(ProjProject::getKey).toList();
		assertThat(searchKeys(params)).as("Order by %s, asc %s", orderBy, asc).isEqualTo(expectedKeys);
	}
	
	private void assertFilter(ProjProjectQueryParams params, ProjProject... expected) {
		Long[] expectedKeys = List.of(expected).stream().map(ProjProject::getKey).toArray(Long[]::new);
		assertThat(searchKeys(params)).containsExactlyInAnyOrder(expectedKeys);
		assertThat(sut.countProjects(params)).isEqualTo(expected.length);
	}
	
	private ProjProject createProjectWithMember(Identity owner, Identity member, ProjectRole role) {
		ProjProject project = createProject(owner);
		groupDao.addMembershipOneWay(project.getBaseGroup(), member, role.name());
		return project;
	}
	
	private ProjProject createDailyUsedProject(Identity user, Date now) {
		ProjProject project = createProject(user);
		setMemberSince(project, user, ProjectRole.owner, DateUtils.addDays(now, -100));
		Date[] visits = new Date[7];
		for (int i = 0; i < visits.length; i++) {
			visits[i] = DateUtils.addDays(now, -i);
		}
		addVisits(project, user, visits);
		return project;
	}
	
	private void addVisits(ProjProject project, Identity identity, Date... visits) {
		projectUserInfoDao.create(project, identity);
		dbInstance.commitAndCloseSession();
		for (Date visit : visits) {
			projectUserInfoDao.updateVisit(project, identity, visit, personalRelevanceService.calculateActivity(1, visit));
		}
	}
	
	private void setMemberSince(ProjProject project, Identity identity, ProjectRole role, Date memberSince) {
		dbInstance.commitAndCloseSession();
		dbInstance.getCurrentEntityManager()
				.createQuery("update bgroupmember set creationDate = :date where group.key = :groupKey and identity.key = :identityKey and role = :role")
				.setParameter("date", memberSince)
				.setParameter("groupKey", project.getBaseGroup().getKey())
				.setParameter("identityKey", identity.getKey())
				.setParameter("role", role.name())
				.executeUpdate();
	}
	
	private void setActivityDate(ProjProject project, Date date) {
		dbInstance.getCurrentEntityManager()
				.createQuery("update projactivity set creationDate = :date where project.key = :projectKey")
				.setParameter("date", date)
				.setParameter("projectKey", project.getKey())
				.executeUpdate();
	}
	
	private void deleteActivities(ProjProject project) {
		dbInstance.getCurrentEntityManager()
				.createQuery("delete from projactivity where project.key = :projectKey")
				.setParameter("projectKey", project.getKey())
				.executeUpdate();
	}
	
	private ProjProjectQueryParams createParams(Identity identity) {
		ProjProjectQueryParams params = new ProjProjectQueryParams();
		params.setIdentity(identity);
		return params;
	}
	
	private ProjProjectQueryParams createRelevanceParams(Identity identity, OrderBy orderBy) {
		ProjProjectQueryParams params = createParams(identity);
		params.setRelevanceIdentity(identity);
		params.setOrderBy(orderBy);
		params.setNow(new Date());
		return params;
	}
	
	private List<Long> searchKeys(ProjProjectQueryParams params) {
		return toKeys(sut.searchProjects(params, 0, -1));
	}
	
	private List<Long> toKeys(List<ProjProjectInfos> infos) {
		return infos.stream().map(info -> info.project().getKey()).toList();
	}
	
}
