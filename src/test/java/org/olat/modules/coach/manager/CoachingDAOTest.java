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
package org.olat.modules.coach.manager;

import static org.olat.test.JunitTestHelper.random;

import java.math.BigDecimal;
import java.net.URISyntaxException;
import java.net.URL;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.assertj.core.api.Assertions;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.olat.basesecurity.GroupRoles;
import org.olat.basesecurity.IdentityRef;
import org.olat.basesecurity.OrganisationRoles;
import org.olat.basesecurity.OrganisationService;
import org.olat.core.commons.persistence.DB;
import org.olat.core.id.Identity;
import org.olat.core.id.Organisation;
import org.olat.core.id.User;
import org.olat.core.id.UserConstants;
import org.olat.core.util.DateUtils;
import org.olat.course.CourseFactory;
import org.olat.course.ICourse;
import org.olat.course.assessment.manager.EfficiencyStatementManager;
import org.olat.course.assessment.manager.UserCourseInformationsManager;
import org.olat.group.BusinessGroup;
import org.olat.group.BusinessGroupRef;
import org.olat.group.BusinessGroupService;
import org.olat.group.manager.BusinessGroupRelationDAO;
import org.olat.modules.assessment.AssessmentEntry;
import org.olat.modules.assessment.AssessmentService;
import org.olat.modules.coach.CoachingLargeTest;
import org.olat.modules.coach.CoachingRoles;
import org.olat.modules.coach.CoachingService;
import org.olat.modules.coach.model.CourseStatEntry;
import org.olat.modules.coach.model.CoursesStatisticsParams;
import org.olat.modules.coach.model.CoursesStatisticsRuntimeTypesGroup;
import org.olat.modules.coach.model.GroupStatEntry;
import org.olat.modules.coach.model.ParticipantStatisticsEntry;
import org.olat.modules.coach.model.SearchCoachedIdentityParams;
import org.olat.modules.coach.model.SearchParticipantsStatisticsParams;
import org.olat.modules.coach.model.StudentStatEntry;
import org.olat.modules.coach.ui.UserListController;
import org.olat.modules.curriculum.Curriculum;
import org.olat.modules.curriculum.CurriculumCalendars;
import org.olat.modules.curriculum.CurriculumElement;
import org.olat.modules.curriculum.CurriculumElementStatus;
import org.olat.modules.curriculum.CurriculumLearningProgress;
import org.olat.modules.curriculum.CurriculumLectures;
import org.olat.modules.curriculum.CurriculumRoles;
import org.olat.modules.curriculum.CurriculumService;
import org.olat.modules.lecture.LectureBlock;
import org.olat.modules.lecture.LectureService;
import org.olat.repository.RepositoryEntry;
import org.olat.repository.RepositoryEntryRef;
import org.olat.repository.RepositoryEntryRuntimeType;
import org.olat.repository.RepositoryEntryStatusEnum;
import org.olat.repository.RepositoryManager;
import org.olat.repository.RepositoryService;
import org.olat.resource.accesscontrol.ConfirmationByEnum;
import org.olat.resource.accesscontrol.manager.ACReservationDAO;
import org.olat.test.JunitTestHelper;
import org.olat.test.OlatTestCase;
import org.olat.user.UserManager;
import org.olat.user.propertyhandlers.UserPropertyHandler;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 
 * Initial date: 24.07.2014<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 *
 */
public class CoachingDAOTest extends OlatTestCase {
	
	@Autowired
	private DB dbInstance;
	@Autowired
	private CoachingDAO coachingDAO;
	@Autowired
	private UserManager userManager;
	@Autowired
	private CoachingService coachingService;
	@Autowired
	private CurriculumService curriculumService;
	@Autowired
	private RepositoryManager repositoryManager;
	@Autowired
	private RepositoryService repositoryService;
	@Autowired
	private OrganisationService organisationService;
	@Autowired
	private BusinessGroupService businessGroupService;
	@Autowired
	private BusinessGroupRelationDAO businessGroupRelationDao;
	@Autowired
	private UserCourseInformationsManager userCourseInformationsManager;
	@Autowired
	private EfficiencyStatementManager efficiencyStatementManager;
	@Autowired
	private AssessmentService assessmentService;
	@Autowired
	private LectureService lectureService;
	@Autowired
	private ACReservationDAO reservationDao;
	
	private static Organisation defaultUnitTestOrganisation;
	
	@Before
	public void initDefaultUnitTestOrganisation() {
		if(defaultUnitTestOrganisation == null) {
			defaultUnitTestOrganisation = organisationService
					.createOrganisation("Org-service-unit-test", "Org-service-unit-test", "", null, null, JunitTestHelper.getDefaultActor());
		}
	}
	
	@Test
	public void getParticipantsEntriesStatisticsByCoach() {
		
		URL courseUrl = CoachingLargeTest.class.getResource("CoachingCourse.zip");
		RepositoryEntry re1 = JunitTestHelper.deployCourse(null, "Coaching course 1", RepositoryEntryStatusEnum.published,
				courseUrl, defaultUnitTestOrganisation);
		RepositoryEntry re2 = JunitTestHelper.deployCourse(null, "Coaching course 2", RepositoryEntryStatusEnum.published,
				courseUrl, defaultUnitTestOrganisation);
		dbInstance.commitAndCloseSession();
		
		//members of courses
		Identity coach = JunitTestHelper.createAndPersistIdentityAsRndUser("Coach-1-", defaultUnitTestOrganisation, null);
		repositoryService.addRole(coach, re1, GroupRoles.coach.name());
		repositoryService.addRole(coach, re2, GroupRoles.coach.name());
		
		Identity participant1 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-1", defaultUnitTestOrganisation, null);
		repositoryService.addRole(participant1, re1, GroupRoles.participant.name());
		repositoryService.addRole(participant1, re2, GroupRoles.participant.name());
		Identity participant2 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-2", defaultUnitTestOrganisation, null);
		repositoryService.addRole(participant2, re2, GroupRoles.participant.name());
		dbInstance.commitAndCloseSession();
		
		//make user infos
		userCourseInformationsManager.updateUserCourseInformations(re1.getOlatResource(), participant1);
		userCourseInformationsManager.updateUserCourseInformations(re2.getOlatResource(), participant1);
		userCourseInformationsManager.updateUserCourseInformations(re1.getOlatResource(), participant2);
		userCourseInformationsManager.updateUserCourseInformations(re2.getOlatResource(), participant2);
		dbInstance.commitAndCloseSession();
		
		// Coach statistics
		List<UserPropertyHandler> userPropertyHandlers = userManager.getUserPropertyHandlersFor(UserListController.usageIdentifyer, false);
		List<ParticipantStatisticsEntry> participantsStats = coachingDAO
				.loadParticipantsCoursesStatistics(coach, List.of(CoachingRoles.coach), null, null, userPropertyHandlers, Locale.ENGLISH);

		Assert.assertNotNull(participantsStats);
		Assert.assertEquals(2, participantsStats.size());
		
		// Participant 1, is in re2,
		ParticipantStatisticsEntry entryParticipant1 = getParticipantStatisticsEntry(participant1, participantsStats);
		Assert.assertNotNull(entryParticipant1);
		Assert.assertEquals(2, entryParticipant1.getEntries().numOfEntries());
		Assert.assertEquals(2, entryParticipant1.getEntries().numOfVisited());
		Assert.assertEquals(0, entryParticipant1.getEntries().numOfNotVisited());
		
		// Participant 2 is only in re2
		ParticipantStatisticsEntry entryParticipant2 = getParticipantStatisticsEntry(participant2, participantsStats);
		Assert.assertNotNull(entryParticipant2);
		Assert.assertEquals(1, entryParticipant2.getEntries().numOfEntries());
		Assert.assertEquals(1, entryParticipant2.getEntries().numOfVisited());
		Assert.assertEquals(0, entryParticipant2.getEntries().numOfNotVisited());
	}
	
	@Test
	public void getParticipantsEntriesStatisticsByOwner() {
		
		URL courseUrl = CoachingLargeTest.class.getResource("CoachingCourse.zip");
		RepositoryEntry re1 = JunitTestHelper.deployCourse(null, "Coaching course 1", RepositoryEntryStatusEnum.published,
				courseUrl, defaultUnitTestOrganisation);
		RepositoryEntry re2 = JunitTestHelper.deployCourse(null, "Coaching course 2", RepositoryEntryStatusEnum.published,
				courseUrl, defaultUnitTestOrganisation);
		dbInstance.commitAndCloseSession();
		
		//members of courses
		Identity owner = JunitTestHelper.createAndPersistIdentityAsRndUser("Coach-1-", defaultUnitTestOrganisation, null);
		repositoryService.addRole(owner, re1, GroupRoles.owner.name());
		repositoryService.addRole(owner, re2, GroupRoles.owner.name());
		
		Identity participant1 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-1", defaultUnitTestOrganisation, null);
		repositoryService.addRole(participant1, re1, GroupRoles.participant.name());
		repositoryService.addRole(participant1, re2, GroupRoles.participant.name());
		Identity participant2 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-2", defaultUnitTestOrganisation, null);
		repositoryService.addRole(participant2, re2, GroupRoles.participant.name());
		dbInstance.commitAndCloseSession();
		
		//make user infos
		userCourseInformationsManager.updateUserCourseInformations(re1.getOlatResource(), participant1);
		userCourseInformationsManager.updateUserCourseInformations(re2.getOlatResource(), participant1);
		userCourseInformationsManager.updateUserCourseInformations(re1.getOlatResource(), participant2);
		userCourseInformationsManager.updateUserCourseInformations(re2.getOlatResource(), participant2);
		dbInstance.commitAndCloseSession();
		
		// Coach statistics
		List<UserPropertyHandler> userPropertyHandlers = userManager.getUserPropertyHandlersFor(UserListController.usageIdentifyer, false);
		List<ParticipantStatisticsEntry> participantsStats = coachingDAO
				.loadParticipantsCoursesStatistics(owner, List.of(CoachingRoles.owner), null, null, userPropertyHandlers, Locale.ENGLISH);

		Assert.assertNotNull(participantsStats);
		Assert.assertEquals(2, participantsStats.size());
		
		// Participant 1, is in re2,
		ParticipantStatisticsEntry entryParticipant1 = getParticipantStatisticsEntry(participant1, participantsStats);
		Assert.assertNotNull(entryParticipant1);
		Assert.assertEquals(2, entryParticipant1.getEntries().numOfEntries());
		Assert.assertEquals(2, entryParticipant1.getEntries().numOfVisited());
		Assert.assertEquals(0, entryParticipant1.getEntries().numOfNotVisited());
		
		// Participant 2 is only in re2
		ParticipantStatisticsEntry entryParticipant2 = getParticipantStatisticsEntry(participant2, participantsStats);
		Assert.assertNotNull(entryParticipant2);
		Assert.assertEquals(1, entryParticipant2.getEntries().numOfEntries());
		Assert.assertEquals(1, entryParticipant2.getEntries().numOfVisited());
		Assert.assertEquals(0, entryParticipant2.getEntries().numOfNotVisited());
	}
	
	@Test
	public void getParticipantsPassedFailedStatisticsByCoach() {
		
		URL courseUrl = CoachingLargeTest.class.getResource("CoachingCourse.zip");
		RepositoryEntry re1 = JunitTestHelper.deployCourse(null, "Coaching course 1", RepositoryEntryStatusEnum.published,
				courseUrl, defaultUnitTestOrganisation);
		RepositoryEntry re2 = JunitTestHelper.deployCourse(null, "Coaching course 2", RepositoryEntryStatusEnum.published,
				courseUrl, defaultUnitTestOrganisation);
		dbInstance.commitAndCloseSession();
		
		//members of courses
		Identity coach = JunitTestHelper.createAndPersistIdentityAsRndUser("Coach-1-", defaultUnitTestOrganisation, null);
		repositoryService.addRole(coach, re1, GroupRoles.coach.name());
		repositoryService.addRole(coach, re2, GroupRoles.coach.name());
		
		Identity participant1 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-1", defaultUnitTestOrganisation, null);
		repositoryService.addRole(participant1, re1, GroupRoles.participant.name());
		repositoryService.addRole(participant1, re2, GroupRoles.participant.name());
		Identity participant2 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-2", defaultUnitTestOrganisation, null);
		repositoryService.addRole(participant2, re2, GroupRoles.participant.name());
		dbInstance.commitAndCloseSession();
		
		//make statements participant 1
		setScoreInformations(new Date(), 6.0f, null, "g1", "gs1", "pc1", true, participant1, re1);
		setScoreInformations(new Date(), 4.0f, null, "g2", "gs1", "pc2", null, participant1, re2);

		//make statements participant 2
	    setScoreInformations(new Date(), 6.0f, null, "g1", "gs1", "pc1", true, participant2, re1);
	    setScoreInformations(new Date(), 2.0f, null, "g2", "gs1", "pc2", false, participant2, re2);
		dbInstance.commitAndCloseSession();
		
		// Coach statistics
		List<UserPropertyHandler> userPropertyHandlers = userManager.getUserPropertyHandlersFor(UserListController.usageIdentifyer, false);
		SearchParticipantsStatisticsParams participantsSearch = SearchParticipantsStatisticsParams.as(coach, List.of(CoachingRoles.coach))
				.withCourseCompletion(true)
				.withCourseStatus(true);
		List<ParticipantStatisticsEntry> participantsStats = coachingService.getParticipantsStatistics(participantsSearch, userPropertyHandlers, Locale.ENGLISH);
		
		Assert.assertNotNull(participantsStats);
		Assert.assertEquals(2, participantsStats.size());
		
		// Participant 1, is in re2,
		ParticipantStatisticsEntry entryParticipant1 = getParticipantStatisticsEntry(participant1, participantsStats);
		Assert.assertNotNull(entryParticipant1);
		Assert.assertEquals(1, entryParticipant1.getSuccessStatus().numPassed());
		Assert.assertEquals(0, entryParticipant1.getSuccessStatus().numFailed());
		Assert.assertEquals(1, entryParticipant1.getSuccessStatus().numUndefined());
		
		// Participant 2 is only in re2
		ParticipantStatisticsEntry entryParticipant2 = getParticipantStatisticsEntry(participant2, participantsStats);
		Assert.assertNotNull(entryParticipant2);
		Assert.assertEquals(0, entryParticipant2.getSuccessStatus().numPassed());
		Assert.assertEquals(1, entryParticipant2.getSuccessStatus().numFailed());
		Assert.assertEquals(0, entryParticipant2.getSuccessStatus().numUndefined());
	}
	
	@Test
	public void getParticipantsPassedFailedStatisticsByOwner() {
		
		URL courseUrl = CoachingLargeTest.class.getResource("CoachingCourse.zip");
		RepositoryEntry re1 = JunitTestHelper.deployCourse(null, "Coaching course 1", RepositoryEntryStatusEnum.published,
				courseUrl, defaultUnitTestOrganisation);
		RepositoryEntry re2 = JunitTestHelper.deployCourse(null, "Coaching course 2", RepositoryEntryStatusEnum.published,
				courseUrl, defaultUnitTestOrganisation);
		dbInstance.commitAndCloseSession();
		
		//members of courses
		Identity owner = JunitTestHelper.createAndPersistIdentityAsRndUser("Owner-1-", defaultUnitTestOrganisation, null);
		repositoryService.addRole(owner, re1, GroupRoles.owner.name());
		repositoryService.addRole(owner, re2, GroupRoles.owner.name());
		
		Identity participant1 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-1", defaultUnitTestOrganisation, null);
		repositoryService.addRole(participant1, re1, GroupRoles.participant.name());
		repositoryService.addRole(participant1, re2, GroupRoles.participant.name());
		Identity participant2 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-2", defaultUnitTestOrganisation, null);
		repositoryService.addRole(participant2, re2, GroupRoles.participant.name());
		dbInstance.commitAndCloseSession();
		
		//make statements participant 1
		setScoreInformations(new Date(), 6.0f, null, "g1", "gs1", "pc1", true, participant1, re1);
		setScoreInformations(new Date(), 4.0f, null, "g2", "gs1", "pc2", null, participant1, re2);

		//make statements participant 2
	    setScoreInformations(new Date(), 6.0f, null, "g1", "gs1", "pc1", true, participant2, re1);
	    setScoreInformations(new Date(), 2.0f, null, "g2", "gs1", "pc2", false, participant2, re2);
		dbInstance.commitAndCloseSession();
		
		// Owner statistics
		List<UserPropertyHandler> userPropertyHandlers = userManager.getUserPropertyHandlersFor(UserListController.usageIdentifyer, false);
		SearchParticipantsStatisticsParams participantsSearch = SearchParticipantsStatisticsParams.as(owner, List.of(CoachingRoles.owner))
				.withCourseCompletion(true)
				.withCourseStatus(true);
		List<ParticipantStatisticsEntry> participantsStats = coachingService.getParticipantsStatistics(participantsSearch, userPropertyHandlers, Locale.ENGLISH);
		
		Assert.assertNotNull(participantsStats);
		Assert.assertEquals(2, participantsStats.size());
		
		// Participant 1, is in re2,
		ParticipantStatisticsEntry entryParticipant1 = getParticipantStatisticsEntry(participant1, participantsStats);
		Assert.assertNotNull(entryParticipant1);
		Assert.assertEquals(1, entryParticipant1.getSuccessStatus().numPassed());
		Assert.assertEquals(0, entryParticipant1.getSuccessStatus().numFailed());
		Assert.assertEquals(1, entryParticipant1.getSuccessStatus().numUndefined());
		
		// Participant 2 is only in re2
		ParticipantStatisticsEntry entryParticipant2 = getParticipantStatisticsEntry(participant2, participantsStats);
		Assert.assertNotNull(entryParticipant2);
		Assert.assertEquals(0, entryParticipant2.getSuccessStatus().numPassed());
		Assert.assertEquals(1, entryParticipant2.getSuccessStatus().numFailed());
		Assert.assertEquals(0, entryParticipant2.getSuccessStatus().numUndefined());
	}
	
	/**
	 * 
	 * 1 course with 2 groups.
	 * 
	 * @throws URISyntaxException
	 */
	@Test
	public void getStatisticsDuplicateInGroups() {
		List<UserPropertyHandler> userPropertyHandlers = userManager.getUserPropertyHandlersFor(UserListController.usageIdentifyer, false);
		
		URL courseUrl = CoachingLargeTest.class.getResource("CoachingCourse.zip");
		RepositoryEntry re = JunitTestHelper.deployCourse(null, "Coaching course", RepositoryEntryStatusEnum.published,
				courseUrl, defaultUnitTestOrganisation);

		Assert.assertNotNull(re);

		dbInstance.commitAndCloseSession();
		
		ICourse course = CourseFactory.loadCourse(re);			
		boolean enabled = course.getCourseEnvironment().getCourseConfig().isEfficiencyStatementEnabled();
		Assert.assertTrue(enabled);
		
		//re -> owner,coach, p1, p2
		//  -> group 1 p1
		//  -> group 2 p2
		
		//members of courses
		Identity coach = JunitTestHelper.createAndPersistIdentityAsRndUser("Coach-1-", defaultUnitTestOrganisation, null);
		repositoryService.addRole(coach, re, GroupRoles.owner.name());
		repositoryService.addRole(coach, re, GroupRoles.coach.name());
		Identity participant1 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-1", defaultUnitTestOrganisation, null);
		repositoryService.addRole(participant1, re, GroupRoles.participant.name());
		Identity participant2 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-2", defaultUnitTestOrganisation, null);
		repositoryService.addRole(participant2, re, GroupRoles.participant.name());
		dbInstance.commitAndCloseSession();
		
		//members of 2 groups
		BusinessGroup group1 = businessGroupService.createBusinessGroup(coach, "Coaching-grp-1", "tg", BusinessGroup.BUSINESS_TYPE,
				null, null, false, false, null);
	    businessGroupRelationDao.addRole(participant1, group1, GroupRoles.participant.name());
	    BusinessGroup group2 = businessGroupService.createBusinessGroup(coach, "Coaching-grp-2", "tg", BusinessGroup.BUSINESS_TYPE,
	    		null, null, false, false, null);
	    businessGroupRelationDao.addRole(participant1, group2, GroupRoles.participant.name());
	    businessGroupRelationDao.addRelationToResource(group1, re);
	    businessGroupRelationDao.addRelationToResource(group2, re);
		dbInstance.commitAndCloseSession();
		
		//make statements
	    setScoreInformations(new Date(), 6.0f, null, "g1", "gs1", "pc1", true, participant1, re);
	    setScoreInformations(new Date(), 2.0f, null, "g2", "gs1", "pc2", false, participant2, re);
		dbInstance.commitAndCloseSession();
		//make user infos
		userCourseInformationsManager.updateUserCourseInformations(course.getCourseEnvironment().getCourseGroupManager().getCourseResource(), participant1);
		dbInstance.commitAndCloseSession();
		
		
		// Courses statistics
		CoursesStatisticsParams coursesStatisticsParams = CoursesStatisticsParams.valueOf(CoursesStatisticsRuntimeTypesGroup.standaloneAndCurricular);
		List<CourseStatEntry> nativeStats = coachingDAO.getCoursesStatistics(coach,
				List.of(CoachingRoles.coach), coursesStatisticsParams);
		Assert.assertNotNull(nativeStats);
		Assert.assertEquals(1, nativeStats.size());
		CourseStatEntry nativeStat = nativeStats.get(0);
		Assert.assertEquals(2, nativeStat.getParticipants());
		Assert.assertEquals(1, nativeStat.getParticipantsVisited());
		Assert.assertEquals(1, nativeStat.getSuccessStatus().numPassed());
		Assert.assertEquals(1, nativeStat.getSuccessStatus().numFailed());
		Assert.assertEquals(4.0f, nativeStat.getAverageScore(), 0.0001);

		// Participants statistics as coach
		SearchParticipantsStatisticsParams participantsSearch = SearchParticipantsStatisticsParams.as(coach, List.of(CoachingRoles.coach))
				.withCourseCompletion(true)
				.withCourseStatus(true);
		List<ParticipantStatisticsEntry> nativeUserStats = coachingService.getParticipantsStatistics(participantsSearch, userPropertyHandlers, Locale.ENGLISH);

		Assert.assertNotNull(nativeUserStats);
		Assert.assertEquals(2, nativeUserStats.size());
		//participant1
		ParticipantStatisticsEntry entryParticipant1 = getParticipantStatisticsEntry(participant1, nativeUserStats);
		Assert.assertNotNull(entryParticipant1);
		Assert.assertEquals(1, entryParticipant1.getSuccessStatus().numPassed());
		Assert.assertEquals(0, entryParticipant1.getSuccessStatus().numFailed());
		Assert.assertEquals(0, entryParticipant1.getEntries().numOfNotVisited());
		Assert.assertEquals(1, entryParticipant1.getEntries().numOfEntries());
		//participant2
		ParticipantStatisticsEntry entryParticipant2 = getParticipantStatisticsEntry(participant2, nativeUserStats);
		Assert.assertNotNull(entryParticipant2);
		Assert.assertEquals(0, entryParticipant2.getSuccessStatus().numPassed());
		Assert.assertEquals(1, entryParticipant2.getSuccessStatus().numFailed());
		Assert.assertEquals(1, entryParticipant2.getEntries().numOfNotVisited());
		Assert.assertEquals(0, entryParticipant2.getEntries().numOfVisited());

		
		// Group statistics
		List<GroupStatEntry> nativeGroupStats = coachingDAO.getGroupsStatisticsNative(coach);
		Assert.assertNotNull(nativeGroupStats);
		Assert.assertEquals(2, nativeGroupStats.size());
		//group 1
		GroupStatEntry entryGroup1 = getGroupStatEntry(group1, nativeGroupStats);
		Assert.assertNotNull(entryGroup1);
		Assert.assertEquals(1, entryGroup1.getCountCourses());
		Assert.assertEquals(1, entryGroup1.getCountPassed());
		Assert.assertEquals(0, entryGroup1.getCountFailed());
		Assert.assertEquals(0, entryGroup1.getCountNotAttempted());
		Assert.assertEquals(1, entryGroup1.getInitialLaunch());
		Assert.assertEquals(6.0f, entryGroup1.getAverageScore(), 0.0001f);
		//group 2
		GroupStatEntry entryGroup2 = getGroupStatEntry(group1, nativeGroupStats);
		Assert.assertNotNull(entryGroup2);
		Assert.assertEquals(1, entryGroup2.getCountCourses());
		Assert.assertEquals(1, entryGroup2.getCountPassed());
		Assert.assertEquals(0, entryGroup2.getCountFailed());
		Assert.assertEquals(0, entryGroup2.getCountNotAttempted());
		Assert.assertEquals(1, entryGroup2.getInitialLaunch());
		Assert.assertEquals(6.0f, entryGroup2.getAverageScore(), 0.0001f);
	}
	
	@Test
	public void getCoursesCurriculums() {
		Identity participant = JunitTestHelper.createAndPersistIdentityAsRndUser("my-implementations-view-5");
		Identity owner = JunitTestHelper.createAndPersistIdentityAsRndUser("repo-owner-1");
		
		Curriculum curriculum = curriculumService.createCurriculum("Cur-for-impl-5", "Curriculum for implementation", "Curriculum", false,
				null, JunitTestHelper.getDefaultOrganisation());
	
		CurriculumElement element = curriculumService.createCurriculumElement("Element-5", "5. Element",
				CurriculumElementStatus.active, new Date(), new Date(), null, null, CurriculumCalendars.disabled,
				CurriculumLectures.disabled, CurriculumLearningProgress.disabled, curriculum);
		curriculumService.addMember(element, participant, CurriculumRoles.participant, JunitTestHelper.getDefaultActor());
		curriculumService.addMember(element, owner, CurriculumRoles.owner, JunitTestHelper.getDefaultActor());
		
		URL courseUrl = JunitTestHelper.class.getResource("file_resources/curriculum_course.zip");
		RepositoryEntry course = JunitTestHelper.deployCourse(owner, "Course in curriculum", RepositoryEntryStatusEnum.published, courseUrl);
		curriculumService.addRepositoryEntry(element, course, false);
		dbInstance.commitAndCloseSession();
		
		List<Curriculum> list = coachingService.getCoursesCurriculums(owner, List.of(CoachingRoles.owner),
				CoursesStatisticsRuntimeTypesGroup.standaloneAndCurricular);
		Assertions.assertThat(list)
			.contains(curriculum);
	}

	@Test
	public void getCoursesStatisticsByCurriculumElement() {
		Identity participant = JunitTestHelper.createAndPersistIdentityAsRndUser("my-implementations-view-5b");
		Identity owner = JunitTestHelper.createAndPersistIdentityAsRndUser("repo-owner-1b");

		Curriculum curriculum = curriculumService.createCurriculum("Cur-for-impl-5b", "Curriculum for implementation", "Curriculum", false,
				null, JunitTestHelper.getDefaultOrganisation());

		CurriculumElement element = curriculumService.createCurriculumElement("Element-5b", "5b. Element",
				CurriculumElementStatus.active, new Date(), new Date(), null, null, CurriculumCalendars.disabled,
				CurriculumLectures.disabled, CurriculumLearningProgress.disabled, curriculum);
		curriculumService.addMember(element, participant, CurriculumRoles.participant, JunitTestHelper.getDefaultActor());
		curriculumService.addMember(element, owner, CurriculumRoles.owner, JunitTestHelper.getDefaultActor());

		URL courseUrl = JunitTestHelper.class.getResource("file_resources/curriculum_course.zip");
		RepositoryEntry course = JunitTestHelper.deployCourse(owner, "Course in curriculum stats", RepositoryEntryStatusEnum.published, courseUrl);
		curriculumService.addRepositoryEntry(element, course, false);
		dbInstance.commitAndCloseSession();

		List<CourseStatEntry> statistics = coachingDAO.getCoursesStatistics(element, owner);
		Assertions.assertThat(statistics)
			.map(CourseStatEntry::getRepoKey)
			.contains(course.getKey());
	}

	@Test
	public void getCourseReferences() {
		Identity participant = JunitTestHelper.createAndPersistIdentityAsRndUser("my-implementations-view-6");
		Identity owner = JunitTestHelper.createAndPersistIdentityAsRndUser("repo-owner-2");
		
		Curriculum curriculum = curriculumService.createCurriculum("Cur-for-impl-6", "Curriculum for implementation", "Curriculum", false,
				null, JunitTestHelper.getDefaultOrganisation());
	
		CurriculumElement element = curriculumService.createCurriculumElement("Element-6", "6. Element",
				CurriculumElementStatus.active, new Date(), new Date(), null, null, CurriculumCalendars.disabled,
				CurriculumLectures.disabled, CurriculumLearningProgress.disabled, curriculum);
		curriculumService.addMember(element, participant, CurriculumRoles.participant, JunitTestHelper.getDefaultActor());
		curriculumService.addMember(element, owner, CurriculumRoles.owner, JunitTestHelper.getDefaultActor());
		
		URL courseUrl = JunitTestHelper.class.getResource("file_resources/curriculum_course.zip");
		RepositoryEntry course = JunitTestHelper.deployCourse(owner, "Course with ref. to curriculum", RepositoryEntryStatusEnum.published, courseUrl);
		curriculumService.addRepositoryEntry(element, course, false);
		dbInstance.commitAndCloseSession();
		
		List<Curriculum> list = coachingService.getCourseReferences(course, owner, CoachingRoles.owner);
		Assertions.assertThat(list)
			.contains(curriculum);
	}
	
	/**
	 * 3 courses in the same business group
	 * 
	 * @throws URISyntaxException
	 */
	@Test
	public void getCourseStatistics() {
		
		URL courseUrl = CoachingLargeTest.class.getResource("CoachingCourse.zip");
		RepositoryEntry re1 = JunitTestHelper.deployCourse(null, "Coaching course 1", RepositoryEntryStatusEnum.published,
				courseUrl, defaultUnitTestOrganisation);
		RepositoryEntry re2 = JunitTestHelper.deployCourse(null, "Coaching course 2", RepositoryEntryStatusEnum.published,
				courseUrl, defaultUnitTestOrganisation);
		RepositoryEntry re3 = JunitTestHelper.deployCourse(null, "Coaching course 3", RepositoryEntryStatusEnum.published,
				courseUrl, defaultUnitTestOrganisation);
		dbInstance.commitAndCloseSession();
		
		//members of courses
		Identity coach = JunitTestHelper.createAndPersistIdentityAsRndUser("Coach-1-", defaultUnitTestOrganisation, null);
		repositoryService.addRole(coach, re1, GroupRoles.owner.name());
		repositoryService.addRole(coach, re1, GroupRoles.coach.name());
		repositoryService.addRole(coach, re2, GroupRoles.coach.name());
		repositoryService.addRole(coach, re3, GroupRoles.coach.name());
		
		
		Identity participant1 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-1", defaultUnitTestOrganisation, null);
		repositoryService.addRole(participant1, re2, GroupRoles.participant.name());
		Identity participant2 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-2", defaultUnitTestOrganisation, null);
		repositoryService.addRole(participant2, re1, GroupRoles.participant.name());
		dbInstance.commitAndCloseSession();
		
		//members of 2 groups
		BusinessGroup group= businessGroupService.createBusinessGroup(coach, "Coaching-grp-1", "tg", BusinessGroup.BUSINESS_TYPE,
				null, null, false, false, null);
		businessGroupRelationDao.addRole(participant1, group, GroupRoles.participant.name());
		businessGroupRelationDao.addRole(participant2, group, GroupRoles.participant.name());
		dbInstance.commitAndCloseSession();
		businessGroupService.addResourceTo(group, re1);
		businessGroupService.addResourceTo(group, re2);
		businessGroupService.addResourceTo(group, re3);
		dbInstance.commitAndCloseSession();
		waitMessageAreConsumed();
		
		//make statements participant 1
		setScoreInformations(new Date(), 6.0f, null, "g1", "gs1", "pc1", true, participant1, re1);
		setScoreInformations(new Date(), 4.0f, null, "g2", "gs1", "pc2", null, participant1, re2);
	    setScoreInformations(new Date(), 2.0f, null, "g3", "gs1", "pc3", false, participant1, re3);

		//make statements participant 2
	    setScoreInformations(new Date(), 6.0f, null, "g1", "gs1", "pc1", true, participant2, re1);
	    setScoreInformations(new Date(), null, null, "g2", "gs1", "pc2", null, participant2, re2);
	    setScoreInformations(new Date(), null, null, "g3", "gs1", "pc3", null, participant2, re3);
		dbInstance.commitAndCloseSession();
		
		//make user infos
		userCourseInformationsManager.updateUserCourseInformations(re1.getOlatResource(), participant1);
		userCourseInformationsManager.updateUserCourseInformations(re2.getOlatResource(), participant1);
		userCourseInformationsManager.updateUserCourseInformations(re3.getOlatResource(), participant1);
		userCourseInformationsManager.updateUserCourseInformations(re1.getOlatResource(), participant2);
		userCourseInformationsManager.updateUserCourseInformations(re2.getOlatResource(), participant2);
		dbInstance.commitAndCloseSession();
		
		// Course statistics
		CoursesStatisticsParams coursesStatisticsParams = CoursesStatisticsParams.valueOf(CoursesStatisticsRuntimeTypesGroup.standaloneAndCurricular);
		List<CourseStatEntry> nativeStats = coachingDAO.getCoursesStatistics(coach,
				List.of(CoachingRoles.coach), coursesStatisticsParams);
		Assert.assertNotNull(nativeStats);
		Assert.assertEquals(3, nativeStats.size());
		CourseStatEntry entryRe1 = getCourseStatEntry(re1, nativeStats);
		Assert.assertEquals(2, entryRe1.getParticipants());
		Assert.assertEquals(2, entryRe1.getParticipantsVisited());
		Assert.assertEquals(2, entryRe1.getSuccessStatus().numPassed());
		Assert.assertEquals(0, entryRe1.getSuccessStatus().numFailed());
		Assert.assertEquals(0, entryRe1.getSuccessStatus().numUndefined());
		Assert.assertEquals(6.0f, entryRe1.getAverageScore(), 0.0001);
		
		CourseStatEntry entryRe2 = getCourseStatEntry(re2, nativeStats);
		Assert.assertEquals(2, entryRe2.getParticipants());
		Assert.assertEquals(0, entryRe2.getSuccessStatus().numPassed());
		Assert.assertEquals(0, entryRe2.getSuccessStatus().numFailed());
		Assert.assertEquals(2, entryRe2.getSuccessStatus().numUndefined());
		Assert.assertEquals(2, entryRe2.getParticipantsVisited());
		Assert.assertEquals(4.0f, entryRe2.getAverageScore(), 0.0001);
		
		CourseStatEntry entryRe3 = getCourseStatEntry(re3, nativeStats);
		Assert.assertEquals(2, entryRe3.getParticipants());
		Assert.assertEquals(1, entryRe3.getParticipantsVisited());
		Assert.assertEquals(0, entryRe3.getSuccessStatus().numPassed());
		Assert.assertEquals(1, entryRe3.getSuccessStatus().numFailed());
		Assert.assertEquals(1, entryRe3.getSuccessStatus().numUndefined());
		Assert.assertEquals(2.0f, entryRe3.getAverageScore(), 0.0001);
		
		// Coach statistics
		List<UserPropertyHandler> userPropertyHandlers = userManager.getUserPropertyHandlersFor(UserListController.usageIdentifyer, false);
		SearchParticipantsStatisticsParams participantsSearch = SearchParticipantsStatisticsParams.as(coach, List.of(CoachingRoles.coach))
				.withCourseCompletion(true)
				.withCourseStatus(true);
		List<ParticipantStatisticsEntry> participantsStats = coachingService.getParticipantsStatistics(participantsSearch, userPropertyHandlers, Locale.ENGLISH);
		
		Assert.assertNotNull(participantsStats);
		Assert.assertEquals(2, participantsStats.size());
		// Participant 1, is in r1 and re2 via group
		ParticipantStatisticsEntry entryParticipant1 = getParticipantStatisticsEntry(participant1, participantsStats);
		Assert.assertNotNull(entryParticipant1);
		Assert.assertEquals(1, entryParticipant1.getSuccessStatus().numPassed());
		Assert.assertEquals(1, entryParticipant1.getSuccessStatus().numFailed());
		Assert.assertEquals(0, entryParticipant1.getEntries().numOfNotVisited());
		Assert.assertEquals(3, entryParticipant1.getEntries().numOfVisited());
		Assert.assertEquals(3, entryParticipant1.getEntries().numOfEntries());
		// Participant 2
		ParticipantStatisticsEntry entryParticipant2 = getParticipantStatisticsEntry(participant2, participantsStats);
		Assert.assertNotNull(entryParticipant2);
		Assert.assertEquals(1, entryParticipant2.getSuccessStatus().numPassed());
		Assert.assertEquals(0, entryParticipant2.getSuccessStatus().numFailed());
		Assert.assertEquals(1, entryParticipant2.getEntries().numOfNotVisited());
		Assert.assertEquals(2, entryParticipant2.getEntries().numOfVisited());
		Assert.assertEquals(3, entryParticipant1.getEntries().numOfEntries());

		// Owner statistics
		SearchParticipantsStatisticsParams participantsOwnerSearch = SearchParticipantsStatisticsParams.as(coach, List.of(CoachingRoles.owner))
				.withCourseCompletion(true)
				.withCourseStatus(true);
		List<ParticipantStatisticsEntry> participantsOwnerStats = coachingService.getParticipantsStatistics(participantsOwnerSearch, userPropertyHandlers, Locale.ENGLISH);
		
		Assert.assertNotNull(participantsStats);
		Assert.assertEquals(2, participantsStats.size());
		// Participant 1, only in re1 where coach is owner
		ParticipantStatisticsEntry entryParticipantOwner1 = getParticipantStatisticsEntry(participant1, participantsOwnerStats);
		Assert.assertNotNull(entryParticipantOwner1);
		Assert.assertEquals(1, entryParticipantOwner1.getSuccessStatus().numPassed());
		Assert.assertEquals(0, entryParticipantOwner1.getSuccessStatus().numFailed());
		Assert.assertEquals(0, entryParticipantOwner1.getEntries().numOfNotVisited());
		Assert.assertEquals(1, entryParticipantOwner1.getEntries().numOfVisited());
		Assert.assertEquals(1, entryParticipantOwner1.getEntries().numOfEntries());
		// Participant 2
		ParticipantStatisticsEntry entryParticipantOwner2 = getParticipantStatisticsEntry(participant2, participantsOwnerStats);
		Assert.assertNotNull(entryParticipantOwner2);
		Assert.assertEquals(1, entryParticipantOwner2.getSuccessStatus().numPassed());
		Assert.assertEquals(0, entryParticipantOwner2.getSuccessStatus().numFailed());
		Assert.assertEquals(0, entryParticipantOwner2.getEntries().numOfNotVisited());
		Assert.assertEquals(1, entryParticipantOwner2.getEntries().numOfVisited());
		Assert.assertEquals(1, entryParticipantOwner2.getEntries().numOfEntries());
		
		
		// Group native
		List<GroupStatEntry> nativeGroupStats = coachingDAO.getGroupsStatisticsNative(coach);
		Assert.assertNotNull(nativeGroupStats);
		Assert.assertEquals(1, nativeGroupStats.size());
		//group 1
		GroupStatEntry entryGroup1 = getGroupStatEntry(group, nativeGroupStats);
		Assert.assertNotNull(entryGroup1);
		Assert.assertEquals(6, entryGroup1.getCountStudents());
		Assert.assertEquals(2, entryGroup1.getCountDistinctStudents());
		Assert.assertEquals(3, entryGroup1.getCountCourses());
		Assert.assertEquals(2, entryGroup1.getCountPassed());
		Assert.assertEquals(1, entryGroup1.getCountFailed());
		Assert.assertEquals(3, entryGroup1.getCountNotAttempted());
		Assert.assertEquals(5, entryGroup1.getInitialLaunch());
		Assert.assertEquals(4.5f, entryGroup1.getAverageScore(), 0.0001f);
	}
	
	@Test
	public void getStatisticsOwner() {
		URL courseUrl = CoachingLargeTest.class.getResource("CoachingCourse.zip");
		RepositoryEntry re1 = JunitTestHelper.deployCourse(null, "Coaching course 1", RepositoryEntryStatusEnum.published,
				courseUrl, defaultUnitTestOrganisation); 
		RepositoryEntry re2 = JunitTestHelper.deployCourse(null, "Coaching course 2", RepositoryEntryStatusEnum.published,
				courseUrl, defaultUnitTestOrganisation); 
		RepositoryEntry re3 = JunitTestHelper.deployCourse(null, "Coaching course 3", RepositoryEntryStatusEnum.published,
				courseUrl, defaultUnitTestOrganisation);
		dbInstance.commitAndCloseSession();
		
		//members of courses
		Identity coach = JunitTestHelper.createAndPersistIdentityAsRndUser("Coach-1-", defaultUnitTestOrganisation, null);
		repositoryService.addRole(coach, re1, GroupRoles.owner.name());
		repositoryService.addRole(coach, re2, GroupRoles.owner.name());
		repositoryService.addRole(coach, re3, GroupRoles.coach.name());
		
		Identity participant1 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-1", defaultUnitTestOrganisation, null);
		repositoryService.addRole(participant1, re1, GroupRoles.participant.name());
		Identity participant2 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-2", defaultUnitTestOrganisation, null);
		repositoryService.addRole(participant2, re1, GroupRoles.participant.name());
		dbInstance.commitAndCloseSession();
		
		//members of group of re 2
		BusinessGroup group2 = businessGroupService.createBusinessGroup(null, "Coaching-grp-1", "tg", BusinessGroup.BUSINESS_TYPE,
				null, null, false, false, null);
		businessGroupRelationDao.addRelationToResource(group2, re2);
		Identity participant3 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-3");
		businessGroupRelationDao.addRole(participant3, group2, GroupRoles.participant.name());
		Identity participant4 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-4");
		businessGroupRelationDao.addRole(participant4, group2, GroupRoles.participant.name());
		dbInstance.commitAndCloseSession();
		
		//members of group of re 3
		BusinessGroup group3 = businessGroupService.createBusinessGroup(null, "Coaching-grp-1", "tg", BusinessGroup.BUSINESS_TYPE,
				null, null, false, false, null);
		businessGroupRelationDao.addRelationToResource(group3, re3);
		Identity participant5 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-5");
		businessGroupRelationDao.addRole(participant5, group3, GroupRoles.participant.name());
		Identity participant6 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-6");
		businessGroupRelationDao.addRole(participant6, group3, GroupRoles.participant.name());
		dbInstance.commitAndCloseSession();
		
		//make statements participant 1
	    setScoreInformations(new Date(), 6.0f, null, "g1", "gs1", "pc1", true, participant1, re1);
	    setScoreInformations(new Date(), 4.0f, null, "g1", "gs1", "pc1", false, participant2, re1);
	    setScoreInformations(new Date(), 5.5f, null, "g1", "gs1", "pc1", true, participant3, re2);
	    setScoreInformations(new Date(), null, null, null, null, null, null, participant4, re2);
	    setScoreInformations(new Date(), 4.0f, null, "g1", "gs1", "pc1", true, participant5, re3);
	    setScoreInformations(new Date(), 3.0f, null, "g1", "gs1", "pc1", false, participant6, re3);
		dbInstance.commitAndCloseSession();
		
		//make user infos
		userCourseInformationsManager.updateUserCourseInformations(re1.getOlatResource(), participant1);
		userCourseInformationsManager.updateUserCourseInformations(re2.getOlatResource(), participant1);
		userCourseInformationsManager.updateUserCourseInformations(re3.getOlatResource(), participant1);
		userCourseInformationsManager.updateUserCourseInformations(re1.getOlatResource(), participant2);
		userCourseInformationsManager.updateUserCourseInformations(re2.getOlatResource(), participant2);
		userCourseInformationsManager.updateUserCourseInformations(re2.getOlatResource(), participant3);
		userCourseInformationsManager.updateUserCourseInformations(re2.getOlatResource(), participant4);
		userCourseInformationsManager.updateUserCourseInformations(re3.getOlatResource(), participant5);
		userCourseInformationsManager.updateUserCourseInformations(re3.getOlatResource(), participant6);
		dbInstance.commitAndCloseSession();
		
		//owner can see participant 1,2,3 and 4
		// p1 has 1 assessment in re1
		// p2 has 1 assessment in re1
		// p3 has 2 assessments in re1 and re2
		// p4 has 1 assessment in re2
		// 5 and p6 has 1 assessment in re3
		
		List<GroupStatEntry> nativeGroupStats = coachingDAO.getGroupsStatisticsNative(coach);
		Assert.assertNotNull(nativeGroupStats);
		Assert.assertEquals(1, nativeGroupStats.size());
		GroupStatEntry entryGroup2 = getGroupStatEntry(group2, nativeGroupStats);
		Assert.assertNotNull(entryGroup2);
		Assert.assertEquals(2, entryGroup2.getCountDistinctStudents());
		Assert.assertEquals(2, entryGroup2.getInitialLaunch());
		Assert.assertEquals(1, entryGroup2.getCountPassed());
		Assert.assertEquals(0, entryGroup2.getCountFailed());
		Assert.assertEquals(1, entryGroup2.getCountNotAttempted());
		Assert.assertEquals(5.5f, entryGroup2.getAverageScore(), 0.0001f);
		
		// Course statistics
		CoursesStatisticsParams coursesStatisticsParams = CoursesStatisticsParams.valueOf(CoursesStatisticsRuntimeTypesGroup.standaloneAndCurricular);
		List<CourseStatEntry> coursesStatisticsAsOwner = coachingDAO.getCoursesStatistics(coach,
				List.of(CoachingRoles.owner), coursesStatisticsParams);
		Assertions.assertThat(coursesStatisticsAsOwner)
			.hasSize(2);
		//re 1
		CourseStatEntry entryCourse1 = getCourseStatEntry(re1, coursesStatisticsAsOwner);
		Assert.assertNotNull(entryCourse1);
		Assert.assertEquals(2, entryCourse1.getParticipants());
		Assert.assertEquals(2, entryCourse1.getParticipantsVisited());
		Assert.assertEquals(1, entryCourse1.getSuccessStatus().numPassed());
		Assert.assertEquals(1, entryCourse1.getSuccessStatus().numFailed());
		Assert.assertEquals(0, entryCourse1.getSuccessStatus().numUndefined());
		Assert.assertEquals(5.0f, entryCourse1.getAverageScore(), 0.0001f);
		//re 2
		CourseStatEntry entryCourse2 = getCourseStatEntry(re2, coursesStatisticsAsOwner);
		Assert.assertNotNull(entryCourse2);
		Assert.assertEquals(2, entryCourse2.getParticipants());
		Assert.assertEquals(2, entryCourse2.getParticipantsVisited());
		Assert.assertEquals(1, entryCourse2.getSuccessStatus().numPassed());
		Assert.assertEquals(0, entryCourse2.getSuccessStatus().numFailed());
		Assert.assertEquals(1, entryCourse2.getSuccessStatus().numUndefined());
		Assert.assertEquals(5.5f, entryCourse2.getAverageScore(), 0.0001f);
		
		List<CourseStatEntry> coursesStatisticsAsCoach = coachingDAO.getCoursesStatistics(coach,
				List.of(CoachingRoles.coach), coursesStatisticsParams);
		Assertions.assertThat(coursesStatisticsAsCoach)
			.hasSize(1);
		//re 3
		CourseStatEntry entryCourse3 = getCourseStatEntry(re3, coursesStatisticsAsCoach);
		Assert.assertNotNull(entryCourse3);
		Assert.assertEquals(0, entryCourse3.getParticipants());
		Assert.assertEquals(0, entryCourse3.getParticipantsVisited());
		Assert.assertEquals(0, entryCourse3.getSuccessStatus().numPassed());
		Assert.assertEquals(0, entryCourse3.getSuccessStatus().numFailed());
		Assert.assertEquals(0, entryCourse3.getSuccessStatus().numUndefined());
		Assert.assertNull(entryCourse3.getAverageScore());
		
		
		//user native
		List<UserPropertyHandler> userPropertyHandlers = userManager.getUserPropertyHandlersFor(UserListController.usageIdentifyer, false);
		SearchParticipantsStatisticsParams participantsSearch = SearchParticipantsStatisticsParams.as(coach, List.of(CoachingRoles.owner))
				.withCourseCompletion(true)
				.withCourseStatus(true);
		List<ParticipantStatisticsEntry> usersStatistics = coachingService.getParticipantsStatistics(participantsSearch, userPropertyHandlers, Locale.ENGLISH);
		
		Assert.assertNotNull(usersStatistics);
		Assert.assertEquals(4, usersStatistics.size());
		
		// Participant1 is only in re 1
		ParticipantStatisticsEntry entryParticipant1 = getParticipantStatisticsEntry(participant1, usersStatistics);
		Assert.assertNotNull(entryParticipant1);
		Assert.assertEquals(1, entryParticipant1.getSuccessStatus().numPassed());
		Assert.assertEquals(0, entryParticipant1.getSuccessStatus().numFailed());
		Assert.assertEquals(0, entryParticipant1.getEntries().numOfNotVisited());
		Assert.assertEquals(1, entryParticipant1.getEntries().numOfVisited());
		Assert.assertEquals(1, entryParticipant1.getEntries().numOfEntries());
		
		// Participant2 is only in re 1
		ParticipantStatisticsEntry entryParticipant2 = getParticipantStatisticsEntry(participant2, usersStatistics);
		Assert.assertNotNull(entryParticipant2);
		Assert.assertEquals(0, entryParticipant2.getSuccessStatus().numPassed());
		Assert.assertEquals(1, entryParticipant2.getSuccessStatus().numFailed());
		Assert.assertEquals(1, entryParticipant2.getEntries().numOfEntries());
		Assert.assertEquals(1, entryParticipant2.getEntries().numOfVisited());
		Assert.assertEquals(0, entryParticipant2.getEntries().numOfNotVisited());
		
		// Participant3 is in re 2 ( via group 2)
		ParticipantStatisticsEntry entryParticipant3 = getParticipantStatisticsEntry(participant3, usersStatistics);
		Assert.assertNotNull(entryParticipant3);
		Assert.assertEquals(1, entryParticipant3.getSuccessStatus().numPassed());
		Assert.assertEquals(0, entryParticipant3.getSuccessStatus().numFailed());
		Assert.assertEquals(1, entryParticipant3.getEntries().numOfEntries());
		Assert.assertEquals(1, entryParticipant3.getEntries().numOfVisited());
		Assert.assertEquals(0, entryParticipant3.getEntries().numOfNotVisited());
		
		// Participant4 is in re 2 ( via group 2)
		ParticipantStatisticsEntry entryParticipant4 = getParticipantStatisticsEntry(participant4, usersStatistics);
		Assert.assertNotNull(entryParticipant4);
		Assert.assertEquals(0, entryParticipant4.getSuccessStatus().numPassed());
		Assert.assertEquals(0, entryParticipant4.getSuccessStatus().numFailed());
		Assert.assertEquals(1, entryParticipant4.getEntries().numOfEntries());
		Assert.assertEquals(1, entryParticipant4.getEntries().numOfVisited());
		Assert.assertEquals(0, entryParticipant4.getEntries().numOfNotVisited());
	}
	
	/**
	 * Check the access permissions on course (coach can only see their courses or their groups)
	 * 
	 * @throws URISyntaxException
	 */
	@Test
	public void getStatisticsPermissionOnCourses() {
		URL courseUrl = CoachingLargeTest.class.getResource("CoachingCourse.zip");
		RepositoryEntry re1 = JunitTestHelper.deployCourse(null, "Coaching course 1",
				RepositoryEntryStatusEnum.preparation, courseUrl, defaultUnitTestOrganisation);
		RepositoryEntry re2 = JunitTestHelper.deployCourse(null, "Coaching course 2",
				RepositoryEntryStatusEnum.review, courseUrl, defaultUnitTestOrganisation);
		RepositoryEntry re3 = JunitTestHelper.deployCourse(null, "Coaching course 3",
				RepositoryEntryStatusEnum.published, courseUrl, defaultUnitTestOrganisation);
		dbInstance.commitAndCloseSession();
		
		//members of courses
		Identity courseCoach = JunitTestHelper.createAndPersistIdentityAsRndUser("Coach-1-", defaultUnitTestOrganisation, null);
		Identity groupCoach = JunitTestHelper.createAndPersistIdentityAsRndUser("Coach-1-", defaultUnitTestOrganisation, null);
		repositoryService.addRole(courseCoach, re3, GroupRoles.coach.name());
		
		//add participants to courses
		Identity participant1 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-1", defaultUnitTestOrganisation, null);
		repositoryService.addRole(participant1, re1, GroupRoles.participant.name());
		Identity participant11 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-11", defaultUnitTestOrganisation, null);
		repositoryService.addRole(participant11, re1, GroupRoles.participant.name());
		Identity participant2 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-2", defaultUnitTestOrganisation, null);
		repositoryService.addRole(participant2, re2, GroupRoles.participant.name());
		Identity participant21 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-21", defaultUnitTestOrganisation, null);
		repositoryService.addRole(participant21, re2, GroupRoles.participant.name());
		Identity participant3 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-3", defaultUnitTestOrganisation, null);
		repositoryService.addRole(participant3, re3, GroupRoles.participant.name());
		Identity participant31 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-31", defaultUnitTestOrganisation, null);
		repositoryService.addRole(participant31, re3, GroupRoles.participant.name());
		dbInstance.commitAndCloseSession();
		
		//members of group of re 1
		BusinessGroup group1 = businessGroupService.createBusinessGroup(null, "Coaching-grp-1", "tg", BusinessGroup.BUSINESS_TYPE,
				null, null, false, false, null);
		Identity participantG1 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-g1", defaultUnitTestOrganisation, null);
		businessGroupRelationDao.addRole(participantG1, group1, GroupRoles.participant.name());
		Identity participantG11 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-g11", defaultUnitTestOrganisation, null);
		businessGroupRelationDao.addRole(participantG11, group1, GroupRoles.participant.name());
		businessGroupRelationDao.addRelationToResource(group1, re1);
		dbInstance.commitAndCloseSession();

		//members of group of re 2
		BusinessGroup group2 = businessGroupService.createBusinessGroup(null, "Coaching-grp-2", "tg", BusinessGroup.BUSINESS_TYPE,
				null, null, false, false, null);
		Identity participantG2 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-g2", defaultUnitTestOrganisation, null);
		businessGroupRelationDao.addRole(participantG2, group2, GroupRoles.participant.name());
		Identity participantG21 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-g22", defaultUnitTestOrganisation, null);
		businessGroupRelationDao.addRole(participantG21, group2, GroupRoles.participant.name());
		businessGroupRelationDao.addRelationToResource(group2, re2);
		dbInstance.commitAndCloseSession();
		
		//members of group of re 3
		BusinessGroup group3 = businessGroupService.createBusinessGroup(groupCoach, "Coaching-grp-3", "tg", BusinessGroup.BUSINESS_TYPE,
				null, null, false, false, re3);
		Identity participantG3 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-g3", defaultUnitTestOrganisation, null);
		businessGroupRelationDao.addRole(participantG3, group3, GroupRoles.participant.name());
		Identity participantG31 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-g33", defaultUnitTestOrganisation, null);
		businessGroupRelationDao.addRole(participantG31, group3, GroupRoles.participant.name());
		businessGroupRelationDao.addRelationToResource(group3, re3);
		dbInstance.commitAndCloseSession();
		
		//make statements participants
	    setScoreInformations(new Date(), 6.230429f, null, "g1", "gs1", "pc1", true, participant1, re1);
	    setScoreInformations(new Date(), 4.182317f, null, "g1", "gs1", "pc1", false, participant11, re1);
	    setScoreInformations(new Date(), 4.095833f, null, "g1", "gs1", "pc1", false, participantG1, re1);
	    setScoreInformations(new Date(), 4.578924f, null, "g1", "gs1", "pc1", false, participantG11, re1);
	    
	    setScoreInformations(new Date(), 2.2894727f, null, "g1", "gs1", "pc1", true, participant2, re2);
	    setScoreInformations(new Date(), null, null, null, null, null, null, participant21, re2);
	    setScoreInformations(new Date(), 5.2347774f, null, "g1", "gs1", "pc1", true, participantG2, re2);
	    setScoreInformations(new Date(), null, null, null, null, null, null, participantG21, re2);
	    
	    setScoreInformations(new Date(), 4.0f, null, "g1", "gs1", "pc1", true, participant3, re3);
	    setScoreInformations(new Date(), 3.0f, null, "g1", "gs1", "pc1", false, participant31, re3);
	    setScoreInformations(new Date(), 5.5f, null, "g1", "gs1", "pc1", true, participantG3, re3);
	    setScoreInformations(new Date(), 1.0f, null, "g1", "gs1", "pc1", false, participantG31, re3);
		dbInstance.commitAndCloseSession();
		
		//make user infos
		userCourseInformationsManager.updateUserCourseInformations(re1.getOlatResource(), participant1);
		userCourseInformationsManager.updateUserCourseInformations(re1.getOlatResource(), participant11);
		userCourseInformationsManager.updateUserCourseInformations(re1.getOlatResource(), participantG1);
		userCourseInformationsManager.updateUserCourseInformations(re1.getOlatResource(), participantG11);
		
		userCourseInformationsManager.updateUserCourseInformations(re2.getOlatResource(), participant2);
		userCourseInformationsManager.updateUserCourseInformations(re2.getOlatResource(), participant21);
		userCourseInformationsManager.updateUserCourseInformations(re2.getOlatResource(), participantG2);
		userCourseInformationsManager.updateUserCourseInformations(re2.getOlatResource(), participantG21);
		
		userCourseInformationsManager.updateUserCourseInformations(re3.getOlatResource(), participant3);
		userCourseInformationsManager.updateUserCourseInformations(re3.getOlatResource(), participant31);
		userCourseInformationsManager.updateUserCourseInformations(re3.getOlatResource(), participantG3);
		userCourseInformationsManager.updateUserCourseInformations(re3.getOlatResource(), participantG31);
		dbInstance.commitAndCloseSession();
		

		// Course coach cannot see groups
		List<GroupStatEntry> courseCoachGroupStats = coachingDAO.getGroupsStatisticsNative(courseCoach);
		Assert.assertNotNull(courseCoachGroupStats);
		Assert.assertEquals(0, courseCoachGroupStats.size());

		
		// Group coach can see its group 3
		List<GroupStatEntry> groupCoachGroupStats = coachingDAO.getGroupsStatisticsNative(groupCoach);
		Assert.assertNotNull(groupCoachGroupStats);
		Assert.assertEquals(1, groupCoachGroupStats.size());
		GroupStatEntry entryGroup3 = getGroupStatEntry(group3, groupCoachGroupStats);
		Assert.assertNotNull(entryGroup3);
		Assert.assertEquals(2, entryGroup3.getCountDistinctStudents());
		Assert.assertEquals(2, entryGroup3.getInitialLaunch());
		Assert.assertEquals(1, entryGroup3.getCountPassed());
		Assert.assertEquals(1, entryGroup3.getCountFailed());
		Assert.assertEquals(0, entryGroup3.getCountNotAttempted());
		Assert.assertEquals(3.25f, entryGroup3.getAverageScore(), 0.0001f);
		

		// Course statistics
		CoursesStatisticsParams coursesStatisticsParams = CoursesStatisticsParams.valueOf(CoursesStatisticsRuntimeTypesGroup.standaloneAndCurricular);
		List<CourseStatEntry> courseCoachCourseStats = coachingDAO.getCoursesStatistics(courseCoach,
				List.of(CoachingRoles.coach), coursesStatisticsParams);
		Assert.assertNotNull(courseCoachCourseStats);
		Assert.assertEquals(1, courseCoachCourseStats.size());
		CourseStatEntry entryCourse3 = getCourseStatEntry(re3, courseCoachCourseStats);
		Assert.assertNotNull(entryCourse3);
		Assert.assertEquals(2, entryCourse3.getParticipants());
		Assert.assertEquals(2, entryCourse3.getParticipantsVisited());
		Assert.assertEquals(1, entryCourse3.getSuccessStatus().numPassed());
		Assert.assertEquals(1, entryCourse3.getSuccessStatus().numFailed());
		Assert.assertEquals(0, entryCourse3.getSuccessStatus().numUndefined());
		Assert.assertEquals(3.5f, entryCourse3.getAverageScore(), 0.0001f);
		
		// Group coach can see course 3 via group 3
		List<CourseStatEntry> groupCoachCourseStats = coachingDAO.getCoursesStatistics(groupCoach,
				List.of(CoachingRoles.coach), coursesStatisticsParams);
		Assert.assertNotNull(groupCoachCourseStats);
		Assert.assertEquals(1, groupCoachCourseStats.size());
		CourseStatEntry entryCourse3g = getCourseStatEntry(re3, groupCoachCourseStats);
		Assert.assertEquals(2, entryCourse3g.getParticipants());
		Assert.assertEquals(2, entryCourse3g.getParticipantsVisited());
		Assert.assertEquals(1, entryCourse3g.getSuccessStatus().numPassed());
		Assert.assertEquals(1, entryCourse3g.getSuccessStatus().numFailed());
		Assert.assertEquals(0, entryCourse3g.getSuccessStatus().numUndefined());
		Assert.assertEquals(3.25f, entryCourse3g.getAverageScore(), 0.0001f);
	
		
		List<UserPropertyHandler> userPropertyHandlers = userManager.getUserPropertyHandlersFor(UserListController.usageIdentifyer, false);
		// Participants as course coach
		SearchParticipantsStatisticsParams courseCoachSearchParams = SearchParticipantsStatisticsParams.as(courseCoach, List.of(CoachingRoles.coach))
				.withCourseCompletion(true)
				.withCourseStatus(true);
		List<ParticipantStatisticsEntry> courseCoachUserStats = coachingService.getParticipantsStatistics(courseCoachSearchParams, userPropertyHandlers, Locale.ENGLISH);
		Assert.assertNotNull(courseCoachUserStats);
		Assert.assertEquals(2, courseCoachUserStats.size());
		// Participant3 is only in re 1
		ParticipantStatisticsEntry entryParticipant3 = getParticipantStatisticsEntry(participant3, courseCoachUserStats);
		Assert.assertNotNull(entryParticipant3);
		Assert.assertEquals(1, entryParticipant3.getSuccessStatus().numPassed());
		Assert.assertEquals(0, entryParticipant3.getSuccessStatus().numFailed());
		Assert.assertEquals(0, entryParticipant3.getEntries().numOfNotVisited());
		Assert.assertEquals(1, entryParticipant3.getEntries().numOfVisited());
		Assert.assertEquals(1, entryParticipant3.getEntries().numOfEntries());
		// Participant31 is only in re 1
		ParticipantStatisticsEntry entryParticipant31 = getParticipantStatisticsEntry(participant31, courseCoachUserStats);
		Assert.assertNotNull(entryParticipant31);
		Assert.assertEquals(0, entryParticipant31.getSuccessStatus().numPassed());
		Assert.assertEquals(1, entryParticipant31.getSuccessStatus().numFailed());
		Assert.assertEquals(0, entryParticipant31.getEntries().numOfNotVisited());
		Assert.assertEquals(1, entryParticipant31.getEntries().numOfVisited());
		Assert.assertEquals(1, entryParticipant31.getEntries().numOfEntries());
		
		// Participants as group coach of group 3
		SearchParticipantsStatisticsParams groupCoachSearchParams = SearchParticipantsStatisticsParams.as(groupCoach, List.of(CoachingRoles.coach))
				.withCourseCompletion(true)
				.withCourseStatus(true);
		List<ParticipantStatisticsEntry> groupCoachUserStats = coachingService.getParticipantsStatistics(groupCoachSearchParams, userPropertyHandlers, Locale.ENGLISH);
		Assert.assertNotNull(groupCoachUserStats);
		Assert.assertEquals(2, groupCoachUserStats.size());

		//participantG3 is in re 3 ( via group 3)
		ParticipantStatisticsEntry entryParticipantG3 = getParticipantStatisticsEntry(participantG3, groupCoachUserStats);
		Assert.assertNotNull(entryParticipantG3);
		//TODO coaching Assert.assertEquals(1, entryParticipantG3.getSuccessStatus().numPassed());
		Assert.assertEquals(0, entryParticipantG3.getSuccessStatus().numFailed());
		Assert.assertEquals(0, entryParticipantG3.getEntries().numOfNotVisited());
		Assert.assertEquals(1, entryParticipantG3.getEntries().numOfVisited());
		Assert.assertEquals(1, entryParticipantG3.getEntries().numOfEntries());
		//participantG3 is in re 3 ( via group 3)
		ParticipantStatisticsEntry entryParticipantG31 = getParticipantStatisticsEntry(participantG31, groupCoachUserStats);
		Assert.assertNotNull(entryParticipantG31);
		Assert.assertEquals(0, entryParticipantG31.getSuccessStatus().numPassed());
		//TODO coaching Assert.assertEquals(1, entryParticipantG31.getSuccessStatus().numFailed());
		Assert.assertEquals(0, entryParticipantG31.getEntries().numOfNotVisited());
		Assert.assertEquals(1, entryParticipantG31.getEntries().numOfVisited());
		Assert.assertEquals(1, entryParticipantG31.getEntries().numOfEntries());
	}
	
	/**
	 * This is an important test to check if the return values of the statistics
	 * are correctly handled because some of them can be null or 0.
	 * 
	 * @throws URISyntaxException
	 */
	@Test
	public void getCoursesStatisticsEmptyStatementsEmptyCourseInfos() {
		URL courseUrl = CoachingLargeTest.class.getResource("CoachingCourse.zip");
		RepositoryEntry re1 = JunitTestHelper.deployCourse(null, "Coaching course 1", RepositoryEntryStatusEnum.published,
				courseUrl, defaultUnitTestOrganisation);
		RepositoryEntry re2 = JunitTestHelper.deployCourse(null, "Coaching course 2", RepositoryEntryStatusEnum.published,
				courseUrl, defaultUnitTestOrganisation);
		dbInstance.commitAndCloseSession();
		
		//members of courses
		Identity coach = JunitTestHelper.createAndPersistIdentityAsRndUser("Coach-1-", defaultUnitTestOrganisation, null);
		repositoryService.addRole(coach, re1, GroupRoles.owner.name());
		repositoryService.addRole(coach, re2, GroupRoles.coach.name());
		
		Identity participant1 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-1", defaultUnitTestOrganisation, null);
		repositoryService.addRole(participant1, re1, GroupRoles.participant.name());
		Identity participant2 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-2", defaultUnitTestOrganisation, null);
		repositoryService.addRole(participant2, re1, GroupRoles.participant.name());
		dbInstance.commitAndCloseSession();

		// initialize assessment entries
		setScoreInformations(new Date(), null, null, null, null, null, null, participant1, re1);
		setScoreInformations(new Date(), null, null, null, null, null, null, participant2, re1);
		
		//groups
		BusinessGroup group1 = businessGroupService.createBusinessGroup(null, "Coaching-grp-1", "tg", BusinessGroup.BUSINESS_TYPE,
				null, null, false, false, null);
		Identity participant3 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-3", defaultUnitTestOrganisation, null);
		businessGroupRelationDao.addRole(participant3, group1, GroupRoles.participant.name());
		Identity participant4 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-4", defaultUnitTestOrganisation, null);
		businessGroupRelationDao.addRole(participant4, group1, GroupRoles.participant.name());
		businessGroupRelationDao.addRelationToResource(group1, re1);
		dbInstance.commitAndCloseSession();
		
		// initialize assessment entries
		setScoreInformations(new Date(), null, null, null, null, null, false, participant3, re1);
		setScoreInformations(new Date(), null, null, null, null, null, null, participant4, re1);
		
		//check groups statistics
		List<GroupStatEntry> nativeGroupStats = coachingDAO.getGroupsStatisticsNative(coach);
		Assert.assertNotNull(nativeGroupStats);
		Assert.assertEquals(1, nativeGroupStats.size());
		GroupStatEntry entryGroup1 = getGroupStatEntry(group1, nativeGroupStats);
		Assert.assertNotNull(entryGroup1);
		Assert.assertEquals(2, entryGroup1.getCountDistinctStudents());
		Assert.assertEquals(0, entryGroup1.getInitialLaunch());
		Assert.assertEquals(0, entryGroup1.getCountPassed());
		Assert.assertEquals(0, entryGroup1.getCountFailed());
		Assert.assertEquals(2, entryGroup1.getCountNotAttempted());
		Assert.assertNull(entryGroup1.getAverageScore());
		
		//courses
		CoursesStatisticsParams coursesStatisticsParams = CoursesStatisticsParams.valueOf(CoursesStatisticsRuntimeTypesGroup.standaloneAndCurricular);
		List<CourseStatEntry> nativeCourseStatsAsOwner = coachingDAO.getCoursesStatistics(coach,
				List.of(CoachingRoles.owner), coursesStatisticsParams);
		Assertions.assertThat(nativeCourseStatsAsOwner)
			.hasSize(1);
		//re 1
		CourseStatEntry entryCourse1 = getCourseStatEntry(re1, nativeCourseStatsAsOwner);
		Assert.assertNotNull(entryCourse1);
		Assert.assertEquals(4, entryCourse1.getParticipants());
		Assert.assertEquals(0, entryCourse1.getParticipantsVisited());
		Assert.assertEquals(0, entryCourse1.getSuccessStatus().numPassed());
		Assert.assertEquals(1, entryCourse1.getSuccessStatus().numFailed());
		Assert.assertEquals(3, entryCourse1.getSuccessStatus().numUndefined());
		Assert.assertNull(entryCourse1.getAverageScore());

		// Coach is owner of the first entry -> look at participants
		SearchParticipantsStatisticsParams searchParams = SearchParticipantsStatisticsParams.as(coach, List.of(CoachingRoles.owner));
		List<UserPropertyHandler> userPropertyHandlers = userManager.getUserPropertyHandlersFor(UserListController.usageIdentifyer, false);
		List<ParticipantStatisticsEntry> nativeUserStats = coachingService.getParticipantsStatistics(searchParams, userPropertyHandlers, Locale.ENGLISH);
		Assert.assertNotNull(nativeUserStats);
		Assert.assertEquals(4, nativeUserStats.size());
		
		//participants have all the same statistics
		Identity[] participants = new Identity[]{ participant1, participant2, participant3, participant4};
		for(Identity participant:participants) {
			ParticipantStatisticsEntry entryParticipant = getParticipantStatisticsEntry(participant, nativeUserStats);
			Assert.assertNotNull(entryParticipant);
			Assert.assertEquals(0, entryParticipant.getSuccessStatus().numPassed());
			Assert.assertEquals(0, entryParticipant.getSuccessStatus().numFailed());
			Assert.assertEquals(1, entryParticipant.getEntries().numOfNotVisited());
			Assert.assertEquals(0, entryParticipant.getEntries().numOfVisited());
			Assert.assertEquals(1, entryParticipant.getEntries().numOfEntries());
		}
	}
	
	/**
	 * This is an important test to check if the return values of the statistics
	 * are correctly handled because some of them can be null or 0.
	 * 
	 * @throws URISyntaxException
	 */
	@Test
	public void getStatisticsEmpty() {
		URL courseUrl = CoachingLargeTest.class.getResource("CoachingCourse.zip");
		RepositoryEntry re1 = JunitTestHelper.deployCourse(null, "Coaching course 1", RepositoryEntryStatusEnum.published,
				courseUrl, defaultUnitTestOrganisation);
		RepositoryEntry re2 = JunitTestHelper.deployCourse(null, "Coaching course 2", RepositoryEntryStatusEnum.published,
				courseUrl, defaultUnitTestOrganisation);
		dbInstance.commitAndCloseSession();
		
		//members of courses
		Identity coach = JunitTestHelper.createAndPersistIdentityAsRndUser("Coach-1-", defaultUnitTestOrganisation, null);
		repositoryService.addRole(coach, re1, GroupRoles.owner.name());
		repositoryService.addRole(coach, re2, GroupRoles.coach.name());
		//groups
		BusinessGroup group = businessGroupService.createBusinessGroup(null, "Coaching-grp-1", "tg", BusinessGroup.BUSINESS_TYPE,
				null, null, false, false, null);
		businessGroupRelationDao.addRelationToResource(group, re1);
		dbInstance.commitAndCloseSession();
		Assert.assertNotNull(group);

		//groups (method doesn't return courses without participant)
		List<GroupStatEntry> nativeGroupStats = coachingDAO.getGroupsStatisticsNative(coach);
		Assert.assertNotNull(nativeGroupStats);
		Assert.assertEquals(0, nativeGroupStats.size());
		
		//courses (method doesn't return courses without participant)
		CoursesStatisticsParams coursesStatisticsParams = CoursesStatisticsParams.valueOf(CoursesStatisticsRuntimeTypesGroup.standaloneAndCurricular);
		List<CourseStatEntry> nativeCourseStatsAsCoach = coachingDAO.getCoursesStatistics(coach,
				List.of(CoachingRoles.coach), coursesStatisticsParams);
		Assertions.assertThat(nativeCourseStatsAsCoach)
			.hasSize(1);
		List<CourseStatEntry> nativeCourseStatsAsOwner = coachingDAO.getCoursesStatistics(coach,
				List.of(CoachingRoles.owner), coursesStatisticsParams);
		Assertions.assertThat(nativeCourseStatsAsOwner)
			.hasSize(1);
		
		List<UserPropertyHandler> userPropertyHandlers = userManager.getUserPropertyHandlersFor(UserListController.usageIdentifyer, false);
		//Participants
		SearchParticipantsStatisticsParams searchParams = SearchParticipantsStatisticsParams.as(coach, List.of(CoachingRoles.coach));
		List<ParticipantStatisticsEntry> nativeUserStats = coachingService.getParticipantsStatistics(searchParams, userPropertyHandlers, Locale.ENGLISH);
		Assert.assertNotNull(nativeUserStats);
		Assert.assertTrue(nativeUserStats.isEmpty());
	}
	
	@Test
	public void getStatisticsCompletion() {
		URL courseUrl = CoachingLargeTest.class.getResource("CoachingCourse.zip");
		RepositoryEntry re1 = JunitTestHelper.deployCourse(null, "Coaching course 1", RepositoryEntryStatusEnum.published,
				courseUrl, defaultUnitTestOrganisation); 
		RepositoryEntry re2 = JunitTestHelper.deployCourse(null, "Coaching course 2", RepositoryEntryStatusEnum.published,
				courseUrl, defaultUnitTestOrganisation); 
		RepositoryEntry re3 = JunitTestHelper.deployCourse(null, "Coaching course 3", RepositoryEntryStatusEnum.published,
				courseUrl, defaultUnitTestOrganisation);
		RepositoryEntry re4 = JunitTestHelper.deployCourse(null, "Coaching course 4", RepositoryEntryStatusEnum.published,
				courseUrl, defaultUnitTestOrganisation);
		dbInstance.commitAndCloseSession();
		
		Identity coach = JunitTestHelper.createAndPersistIdentityAsRndUser("Coach-1-");
		Identity participant1 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-1", defaultUnitTestOrganisation, null);
		Identity participant2 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-2", defaultUnitTestOrganisation, null);
		Identity participant3 = JunitTestHelper.createAndPersistIdentityAsRndUser("Coaching-Part-3", defaultUnitTestOrganisation, null);

		//members of courses
		repositoryService.addRole(coach, re1, GroupRoles.coach.name());
		repositoryService.addRole(participant1, re1, GroupRoles.participant.name());
		repositoryService.addRole(participant2, re1, GroupRoles.participant.name());
		repositoryService.addRole(participant3, re1, GroupRoles.participant.name());
		dbInstance.commitAndCloseSession();
		
		//members of group of re 2
		BusinessGroup group2 = businessGroupService.createBusinessGroup(null, "Coaching-grp-1", "tg", BusinessGroup.BUSINESS_TYPE,
				null, null, false, false, null);
		businessGroupRelationDao.addRelationToResource(group2, re2);
		businessGroupRelationDao.addRole(coach, group2, GroupRoles.coach.name());
		businessGroupRelationDao.addRole(participant1, group2, GroupRoles.participant.name());
		businessGroupRelationDao.addRole(participant2, group2, GroupRoles.participant.name());
		dbInstance.commitAndCloseSession();
		
		//members of group of re 3
		BusinessGroup group3 = businessGroupService.createBusinessGroup(null, "Coaching-grp-2", "tg", BusinessGroup.BUSINESS_TYPE,
				null, null, false, false, null);
		businessGroupRelationDao.addRelationToResource(group3, re3);
		businessGroupRelationDao.addRole(coach, group3, GroupRoles.coach.name());
		businessGroupRelationDao.addRole(participant1, group3, GroupRoles.participant.name());
		businessGroupRelationDao.addRole(participant2, group3, GroupRoles.participant.name());
		dbInstance.commitAndCloseSession();
		
		//members of course 4
		repositoryService.addRole(coach, re4, GroupRoles.coach.name());
		repositoryService.addRole(participant1, re4, GroupRoles.participant.name());
		repositoryService.addRole(participant2, re4, GroupRoles.participant.name());
		dbInstance.commitAndCloseSession();
		
		// Override assessments participant 1
		AssessmentEntry aeParticipant1Course1 = assessmentService.getOrCreateAssessmentEntry(participant1, null, re1, random(), Boolean.TRUE, null, false);
		aeParticipant1Course1.setCompletion(Double.valueOf(1));
		assessmentService.updateAssessmentEntry(aeParticipant1Course1);
		AssessmentEntry aeParticipant1Course1a = assessmentService.getOrCreateAssessmentEntry(participant1, null, re1, random(), Boolean.FALSE, null, false);
		aeParticipant1Course1a.setCompletion(Double.valueOf(1));
		assessmentService.updateAssessmentEntry(aeParticipant1Course1a);
		AssessmentEntry aeParticipant1Course2 = assessmentService.getOrCreateAssessmentEntry(participant1, null, re2, random(), Boolean.TRUE, null, false);
		aeParticipant1Course2.setCompletion(Double.valueOf(0.2));
		assessmentService.updateAssessmentEntry(aeParticipant1Course2);
		AssessmentEntry aeParticipant1Course3 = assessmentService.getOrCreateAssessmentEntry(participant1, null, re3, random(), Boolean.TRUE, null, false);
		aeParticipant1Course3.setCompletion(null);
		assessmentService.updateAssessmentEntry(aeParticipant1Course3);
		AssessmentEntry aeParticipant1Course4 = assessmentService.getOrCreateAssessmentEntry(participant1, null, re4, random(), Boolean.TRUE, null, false);
		aeParticipant1Course4.setCompletion(Double.valueOf(0.6));
		assessmentService.updateAssessmentEntry(aeParticipant1Course4);
		dbInstance.commitAndCloseSession();
		
		// Override assessments participant 2
		AssessmentEntry aeParticipant2Course3 = assessmentService.getOrCreateAssessmentEntry(participant2, null, re3, random(), Boolean.TRUE, null, false);
		aeParticipant2Course3.setCompletion(null);
		assessmentService.updateAssessmentEntry(aeParticipant2Course3);
		
		// Override assessments participant 3
		AssessmentEntry aeParticipant3Course1 = assessmentService.getOrCreateAssessmentEntry(participant3, null, re1, random(), Boolean.TRUE, null, false);
		aeParticipant3Course1.setCompletion(Double.valueOf(0.4));
		assessmentService.updateAssessmentEntry(aeParticipant3Course1);
		dbInstance.commitAndCloseSession();
		
		
		List<UserPropertyHandler> userPropertyHandlers = userManager.getUserPropertyHandlersFor(UserListController.usageIdentifyer, false);
		SearchParticipantsStatisticsParams searchParams = SearchParticipantsStatisticsParams.as(coach, List.of(CoachingRoles.coach))
				.withCourseCompletion(true)
				.withCourseStatus(true);
		List<ParticipantStatisticsEntry> nativeUserStats = coachingService.getParticipantsStatistics(searchParams, userPropertyHandlers, Locale.ENGLISH);
		
		// Assert average completions of members
		ParticipantStatisticsEntry statsParticipant1 = getParticipantStatisticsEntry(participant1, nativeUserStats);
		Assert.assertNotNull(statsParticipant1);
		Assert.assertEquals(0.6, statsParticipant1.getAverageCompletion(), 0.0001f);
		
		ParticipantStatisticsEntry statsParticipant2 = getParticipantStatisticsEntry(participant2, nativeUserStats);
		Assert.assertNotNull(statsParticipant2);
		Assert.assertNull(statsParticipant2.getAverageCompletion());
		
		// Assert average completions of courses
		CoursesStatisticsParams coursesStatisticsParams = CoursesStatisticsParams.valueOf(CoursesStatisticsRuntimeTypesGroup.standaloneAndCurricular);
		List<CourseStatEntry> courseCoachCourseStats = coachingDAO.getCoursesStatistics(coach,
				List.of(CoachingRoles.coach), coursesStatisticsParams);
		CourseStatEntry statsCourse1 = getCourseStatEntry(re1, courseCoachCourseStats);
		Assert.assertNotNull(statsCourse1);
		Assert.assertEquals(0.7, statsCourse1.getAverageCompletion(), 0.0001f);

		CourseStatEntry statsCourse2 = getCourseStatEntry(re2, courseCoachCourseStats);
		Assert.assertNotNull(statsCourse2);
		Assert.assertEquals(0.2, statsCourse2.getAverageCompletion(), 0.0001f);
		
		CourseStatEntry statsCourse3 = getCourseStatEntry(re3, courseCoachCourseStats);
		Assert.assertNotNull(statsCourse3);
		Assert.assertNull(statsCourse3.getAverageCompletion());
		
		CourseStatEntry statsCourse4 = getCourseStatEntry(re4, courseCoachCourseStats);
		Assert.assertNotNull(statsCourse4);
		Assert.assertEquals(0.6, statsCourse4.getAverageCompletion(), 0.0001f);
	}
	
	@Test
	public void getUsers() {
		URL courseUrl = CoachingLargeTest.class.getResource("CoachingCourse.zip");
		RepositoryEntry re1 = JunitTestHelper.deployCourse(null, "Coaching course 1", RepositoryEntryStatusEnum.published,
				courseUrl, defaultUnitTestOrganisation);
		RepositoryEntry re2 = JunitTestHelper.deployCourse(null, "Coaching course 2", RepositoryEntryStatusEnum.published,
				courseUrl, defaultUnitTestOrganisation);
		RepositoryEntry re3 = JunitTestHelper.deployCourse(null, "Coaching course 3", RepositoryEntryStatusEnum.published,
				courseUrl, defaultUnitTestOrganisation);
		dbInstance.commitAndCloseSession();
		
		//members of courses
		Identity participant = JunitTestHelper.createAndPersistIdentityAsRndUser("User-Part-1", defaultUnitTestOrganisation, null);
		repositoryService.addRole(participant, re1, GroupRoles.participant.name());
		repositoryService.addRole(participant, re2, GroupRoles.participant.name());
		dbInstance.commitAndCloseSession();
		// groups
		BusinessGroup group2 = businessGroupService.createBusinessGroup(null, "Coaching-grp-1", "tg", BusinessGroup.BUSINESS_TYPE,
				null, null, false, false, null);
		businessGroupRelationDao.addRole(participant, group2, GroupRoles.participant.name());
		BusinessGroup group3 = businessGroupService.createBusinessGroup(null, "Coaching-grp-1", "tg", BusinessGroup.BUSINESS_TYPE,
				null, null, false, false, null);
		businessGroupRelationDao.addRole(participant, group3, GroupRoles.participant.name());
		businessGroupRelationDao.addRelationToResource(group2, re2);
		businessGroupRelationDao.addRelationToResource(group3, re3);
		dbInstance.commitAndCloseSession();

		//make statements participant 1
	    setScoreInformations(new Date(), 6.0f, null, "g1", "gs1", "pc1", true, participant, re1);
	    setScoreInformations(new Date(), 4.0f, null, "g1", "gs1", "pc1", false, participant, re2);
	    setScoreInformations(new Date(), 2.0f, null, "g1", "gs1", "pc1", false, participant, re3);
		dbInstance.commitAndCloseSession();
		
		//make user infos
		userCourseInformationsManager.updateUserCourseInformations(re1.getOlatResource(), participant);
		userCourseInformationsManager.updateUserCourseInformations(re2.getOlatResource(), participant);
		userCourseInformationsManager.updateUserCourseInformations(re3.getOlatResource(), participant);
		dbInstance.commitAndCloseSession();

		//update props
		User partUser = participant.getUser();
		partUser.setProperty(UserConstants.FIRSTNAME, "Rei");
		partUser.setProperty(UserConstants.LASTNAME, "Ayanami");
		partUser.setProperty(UserConstants.EMAIL, "rei.ayanami@openolat.com");
		partUser = userManager.updateUser(participant, partUser);
		dbInstance.commitAndCloseSession();
		
		List<UserPropertyHandler> userPropertyHandlers = userManager.getUserPropertyHandlersFor(UserListController.usageIdentifyer, false);
		
		//search by first name
		SearchCoachedIdentityParams params = new SearchCoachedIdentityParams();
		Map<String,String> props = new HashMap<>();
		props.put(UserConstants.FIRSTNAME, "re");
		params.setUserProperties(props);
		List<StudentStatEntry> stats = coachingDAO.getUsersStatisticsNative(params, userPropertyHandlers, Locale.ENGLISH);
		Assert.assertNotNull(stats);
		Assert.assertFalse(stats.isEmpty());
		
		//check participant
		StudentStatEntry entryStat = getStudentStatEntry(participant, stats);
		Assert.assertNotNull(entryStat);
		Assert.assertEquals(3, entryStat.getCountRepo());
		Assert.assertEquals(3, entryStat.getInitialLaunch());
		Assert.assertEquals(1, entryStat.getCountPassed());
		Assert.assertEquals(2, entryStat.getCountFailed());
		Assert.assertEquals(0, entryStat.getCountNotAttempted());


		//search by user name
		SearchCoachedIdentityParams loginParams = new SearchCoachedIdentityParams();
		loginParams.setLogin(participant.getName());
		List<StudentStatEntry> loginStats = coachingDAO.getUsersStatisticsNative(loginParams, userPropertyHandlers, Locale.ENGLISH);
		Assert.assertNotNull(loginStats);
		Assert.assertEquals(1, loginStats.size());
		
		//check participant
		StudentStatEntry loginStat = loginStats.get(0);
		Assert.assertNotNull(loginStat);
		Assert.assertEquals(3, loginStat.getCountRepo());
		Assert.assertEquals(3, loginStat.getInitialLaunch());
		Assert.assertEquals(1, loginStat.getCountPassed());
		Assert.assertEquals(2, loginStat.getCountFailed());
		Assert.assertEquals(0, loginStat.getCountNotAttempted());
	}
	
	@Test
	public void getStudentsByCoachAndCourse() {
		URL courseUrl = CoachingLargeTest.class.getResource("CoachingCourse.zip");
		RepositoryEntry re = JunitTestHelper.deployCourse(null, "Coaching course", RepositoryEntryStatusEnum.published,
				courseUrl, defaultUnitTestOrganisation);
		dbInstance.commitAndCloseSession();
		
		//members of courses
		Identity coach = JunitTestHelper.createAndPersistIdentityAsRndUser("User-Part-1", defaultUnitTestOrganisation, null);
		Identity participant1 = JunitTestHelper.createAndPersistIdentityAsRndUser("User-Part-1", defaultUnitTestOrganisation, null);
		Identity participant2 = JunitTestHelper.createAndPersistIdentityAsRndUser("User-Part-2", defaultUnitTestOrganisation, null);
		Identity participant3 = JunitTestHelper.createAndPersistIdentityAsRndUser("User-Part-3", defaultUnitTestOrganisation, null);
		
		repositoryService.addRole(coach, re, GroupRoles.coach.name());
		repositoryService.addRole(participant1, re, GroupRoles.participant.name());
		repositoryService.addRole(participant2, re, GroupRoles.participant.name());
		dbInstance.commitAndCloseSession();
		// groups
		BusinessGroup group2 = businessGroupService.createBusinessGroup(coach, "Coaching-grp-1", "tg", BusinessGroup.BUSINESS_TYPE,
				null, null, false, false, null);
		businessGroupRelationDao.addRole(participant2, group2, GroupRoles.participant.name());
		BusinessGroup group3 = businessGroupService.createBusinessGroup(coach, "Coaching-grp-1", "tg", BusinessGroup.BUSINESS_TYPE,
				null, null, false, false, null);
		businessGroupRelationDao.addRole(participant3, group3, GroupRoles.participant.name());
		businessGroupRelationDao.addRelationToResource(group2, re);
		businessGroupRelationDao.addRelationToResource(group3, re);
		dbInstance.commitAndCloseSession();

		List<Identity> students = coachingDAO.getStudents(coach, re);
		Assert.assertNotNull(students);
		Assert.assertEquals(3, students.size());
		Assert.assertTrue(students.contains(participant1));
		Assert.assertTrue(students.contains(participant2));
		Assert.assertTrue(students.contains(participant3));
	}
	
	@Test
	public void getStudents_owner_course() {
		URL courseUrl = CoachingLargeTest.class.getResource("CoachingCourse.zip");
		RepositoryEntry re = JunitTestHelper.deployCourse(null, "Coaching course", RepositoryEntryStatusEnum.published,
				courseUrl, defaultUnitTestOrganisation);
		dbInstance.commitAndCloseSession();
		
		//members of courses
		Identity owner = JunitTestHelper.createAndPersistIdentityAsRndUser("Owner-1", defaultUnitTestOrganisation, null);
		Identity groupCoach = JunitTestHelper.createAndPersistIdentityAsRndUser("Group coach-1", defaultUnitTestOrganisation, null);
		Identity participant1 = JunitTestHelper.createAndPersistIdentityAsRndUser("Part-1", defaultUnitTestOrganisation, null);
		Identity participant2 = JunitTestHelper.createAndPersistIdentityAsRndUser("Part-2", defaultUnitTestOrganisation, null);
		Identity participant3 = JunitTestHelper.createAndPersistIdentityAsRndUser("Part-3", defaultUnitTestOrganisation, null);
		Identity participant4 = JunitTestHelper.createAndPersistIdentityAsRndUser("Part-4", defaultUnitTestOrganisation, null);
		
		repositoryService.addRole(owner, re, GroupRoles.owner.name());
		repositoryService.addRole(participant1, re, GroupRoles.participant.name());
		repositoryService.addRole(participant2, re, GroupRoles.participant.name());
		dbInstance.commitAndCloseSession();
		// groups
		BusinessGroup group2 = businessGroupService.createBusinessGroup(groupCoach, "Coaching-grp-1", "tg", BusinessGroup.BUSINESS_TYPE,
				null, null, false, false, null);
		businessGroupRelationDao.addRole(participant2, group2, GroupRoles.participant.name());
		BusinessGroup group3 = businessGroupService.createBusinessGroup(groupCoach, "Coaching-grp-1", "tg", BusinessGroup.BUSINESS_TYPE,
				null, null, false, false, null);
		businessGroupRelationDao.addRole(participant3, group3, GroupRoles.participant.name());
		businessGroupRelationDao.addRole(participant4, group3, GroupRoles.participant.name());
		businessGroupRelationDao.addRelationToResource(group2, re);
		businessGroupRelationDao.addRelationToResource(group3, re);
		dbInstance.commitAndCloseSession();
		
		//owner
		List<Identity> ownerStudents = coachingDAO.getStudents(owner, re);
		Assert.assertNotNull(ownerStudents);
		Assert.assertEquals(4, ownerStudents.size());
		Assert.assertTrue(ownerStudents.contains(participant1));
		Assert.assertTrue(ownerStudents.contains(participant2));
		Assert.assertTrue(ownerStudents.contains(participant3));
		Assert.assertTrue(ownerStudents.contains(participant4));
		
		//groups coach
		List<Identity> coachedStudents = coachingDAO.getStudents(groupCoach, re);
		Assert.assertEquals(3, coachedStudents.size());
		Assert.assertTrue(coachedStudents.contains(participant2));
		Assert.assertTrue(coachedStudents.contains(participant3));
		Assert.assertTrue(coachedStudents.contains(participant4));
	}

	@Test
	public void isMemberByOwner() throws URISyntaxException {
		URL courseUrl = CoachingLargeTest.class.getResource("CoachingCourse.zip");
		RepositoryEntry re = JunitTestHelper.deployCourse(null, "Coaching course", RepositoryEntryStatusEnum.published,
				courseUrl, defaultUnitTestOrganisation);
		dbInstance.commitAndCloseSession();
	
		//members of courses
		Identity owner = JunitTestHelper.createAndPersistIdentityAsRndUser("Owner-1-", defaultUnitTestOrganisation, null);
		repositoryService.addRole(owner, re, GroupRoles.owner.name());
		dbInstance.commitAndCloseSession();
		
		boolean canCoach = coachingDAO.isMember(owner, GroupRoles.owner, RepositoryEntryStatusEnum.preparationToClosed());
		Assert.assertTrue(canCoach);
	}
	
	@Test
	public void isMemberByCoach() {
		URL courseUrl = CoachingLargeTest.class.getResource("CoachingCourse.zip");
		RepositoryEntry re = JunitTestHelper.deployCourse(null, "Coaching course", RepositoryEntryStatusEnum.published,
				courseUrl, defaultUnitTestOrganisation);
		dbInstance.commitAndCloseSession();
	
		//coach of course
		Identity courseCoach = JunitTestHelper.createAndPersistIdentityAsRndUser("Coach-1", defaultUnitTestOrganisation, null);
		repositoryService.addRole(courseCoach, re, GroupRoles.coach.name());
		dbInstance.commitAndCloseSession();

		//coach in a group of the course
		Identity groupCoach = JunitTestHelper.createAndPersistIdentityAsRndUser("Coach-2", defaultUnitTestOrganisation, null);
		BusinessGroup group = businessGroupService.createBusinessGroup(groupCoach, "Coaching-grp-1", "tg", BusinessGroup.BUSINESS_TYPE,
				null, null, false, false, null);
		businessGroupRelationDao.addRelationToResource(group, re);
		Assert.assertNotNull(group);
		dbInstance.commitAndCloseSession();
		
		//check if coaching tool is enabled
		boolean canCourseCoach = coachingDAO.isMember(courseCoach, GroupRoles.coach, RepositoryEntryStatusEnum.coachPublishedToClosed());
		Assert.assertTrue(canCourseCoach);
		boolean canGroupCoach = coachingDAO.isMember(groupCoach, GroupRoles.coach, RepositoryEntryStatusEnum.coachPublishedToClosed());
		Assert.assertTrue(canGroupCoach);
	}
	
	@Test
	public void isBusinessGroupMemberInCourse() {
		RepositoryEntry re = JunitTestHelper.createAndPersistRepositoryEntry();
		dbInstance.commitAndCloseSession();
	
		//coach in a group of the course
		Identity groupCoach = JunitTestHelper.createAndPersistIdentityAsRndUser("Coach-15", defaultUnitTestOrganisation, null);
		BusinessGroup group = businessGroupService.createBusinessGroup(groupCoach, "Coaching-grp-10", "tg", BusinessGroup.BUSINESS_TYPE,
				null, null, false, false, re);
		dbInstance.commitAndCloseSession();
		Assert.assertNotNull(group);
		
		//check if coaching tool is enabled
		boolean canCourseGroupCoach = coachingDAO.isBusinessGroupMember(groupCoach, GroupRoles.coach, RepositoryEntryStatusEnum.coachPublishedToClosed());
		Assert.assertTrue(canCourseGroupCoach);
	}
	
	@Test
	public void isBusinessGroupMemberNotInCourse() {
		//coach in a group of the course
		Identity groupCoach = JunitTestHelper.createAndPersistIdentityAsRndUser("Coach-16", defaultUnitTestOrganisation, null);
		BusinessGroup group = businessGroupService.createBusinessGroup(groupCoach, "Coaching-grp-11", "tg", BusinessGroup.BUSINESS_TYPE,
				null, null, false, false, null);
		dbInstance.commitAndCloseSession();
		Assert.assertNotNull(group);
		
		//check if coaching tool is enabled
		boolean canCourseGroupCoach = coachingDAO.isBusinessGroupMember(groupCoach, GroupRoles.coach, RepositoryEntryStatusEnum.coachPublishedToClosed());
		Assert.assertFalse(canCourseGroupCoach);
	}
	
	@Test
	public void isCourseOwnerWithBusinessGroup() {
		Identity owner = JunitTestHelper.createAndPersistIdentityAsRndUser("course-owner");
		RepositoryEntry re = JunitTestHelper.createAndPersistRepositoryEntry();
		repositoryService.addRole(owner, re, GroupRoles.owner.name());
		dbInstance.commitAndCloseSession();
		
		// Check if course owner with coach
		boolean noBusinessGroup = coachingDAO.isCourseOwnerWithGroups(owner, RepositoryEntryStatusEnum.coachPublishedToClosed());
		Assert.assertFalse(noBusinessGroup);

		//coach in a group of the course
		Identity groupCoach = JunitTestHelper.createAndPersistIdentityAsRndUser("Coach-not-owner-1", defaultUnitTestOrganisation, null);
		BusinessGroup group = businessGroupService.createBusinessGroup(groupCoach, "Coaching-grp-12", "tg", BusinessGroup.BUSINESS_TYPE,
				null, null, false, false, re);
		dbInstance.commitAndCloseSession();
		Assert.assertNotNull(group);
		
		// One business group attached to the course
		boolean oneBusinessGroup = coachingDAO.isCourseOwnerWithGroups(owner, RepositoryEntryStatusEnum.coachPublishedToClosed());
		Assert.assertTrue(oneBusinessGroup);
	}
	
	@Test
	public void isCourseOwnerOfBusinessGroup() {
		Identity owner = JunitTestHelper.createAndPersistIdentityAsRndUser("course-owner");
		RepositoryEntry re = JunitTestHelper.createAndPersistRepositoryEntry();
		repositoryService.addRole(owner, re, GroupRoles.owner.name());
		dbInstance.commitAndCloseSession();
		
		//coach in a group of the course
		Identity groupCoach = JunitTestHelper.createAndPersistIdentityAsRndUser("Coach-not-owner-14", defaultUnitTestOrganisation, null);
		BusinessGroup group = businessGroupService.createBusinessGroup(groupCoach, "Coaching-grp-14", "tg", BusinessGroup.BUSINESS_TYPE,
				null, null, false, false, re);
		dbInstance.commitAndCloseSession();
		Assert.assertNotNull(group);
		
		// Check if course owner with coach
		boolean indirectlyOnwedBusinessGroup = coachingDAO.isCourseOwnerOfBusinessGroup(owner, group);
		Assert.assertTrue(indirectlyOnwedBusinessGroup);
	}
	
	@Test
	public void isCourseNotOwnerOfBusinessGroup() {
		Identity notOwner = JunitTestHelper.createAndPersistIdentityAsRndUser("not-course-owner");

		//coach in a group of the course
		BusinessGroup group = businessGroupService.createBusinessGroup(notOwner, "Coaching-grp-15", "tg", BusinessGroup.BUSINESS_TYPE,
				null, null, false, false, null);
		dbInstance.commitAndCloseSession();
		Assert.assertNotNull(group);
		
		// Check if course owner with coach
		boolean indirectlyOnwedBusinessGroup = coachingDAO.isCourseOwnerOfBusinessGroup(notOwner, group);
		Assert.assertFalse(indirectlyOnwedBusinessGroup);
	}
	
	@Test
	public void isCoachNotPermitted() {
		URL courseUrl = CoachingLargeTest.class.getResource("CoachingCourse.zip");
		RepositoryEntry re = JunitTestHelper.deployCourse(null, "Coaching course",
				RepositoryEntryStatusEnum.published, courseUrl, defaultUnitTestOrganisation);
		dbInstance.commitAndCloseSession();
	
		//owner of course
		Identity courseOwner = JunitTestHelper.createAndPersistIdentityAsRndUser("Coach-1");
		Identity courseParticipant = JunitTestHelper.createAndPersistIdentityAsRndUser("Participant-1");
		repositoryService.addRole(courseOwner, re, GroupRoles.owner.name());
		repositoryService.addRole(courseParticipant, re, GroupRoles.participant.name());
		dbInstance.commitAndCloseSession();

		//coach in a group of the course
		Identity groupCoach = JunitTestHelper.createAndPersistIdentityAsRndUser("Coach-2");
		BusinessGroup group = businessGroupService.createBusinessGroup(groupCoach, "Coaching-grp-1", "tg", BusinessGroup.BUSINESS_TYPE,
				null, null, false, false, null);
		businessGroupRelationDao.addRelationToResource(group, re);
		Assert.assertNotNull(group);
		dbInstance.commitAndCloseSession();
		
		// Owner
		boolean canCourseCoach = coachingDAO.isMember(courseOwner, GroupRoles.owner, RepositoryEntryStatusEnum.preparationToClosed());
		Assert.assertTrue(canCourseCoach);
		
		// Coach
		boolean canGroupCoach = coachingDAO.isMember(groupCoach, GroupRoles.coach, RepositoryEntryStatusEnum.coachPublishedToClosed());
		Assert.assertTrue(canGroupCoach);
		
		// Participant
		boolean canCourseParticipantAsCoach = coachingDAO.isMember(courseParticipant, GroupRoles.coach, RepositoryEntryStatusEnum.coachPublishedToClosed());
		Assert.assertFalse(canCourseParticipantAsCoach);
		boolean canCourseParticipantAsOwner = coachingDAO.isMember(courseParticipant, GroupRoles.owner, RepositoryEntryStatusEnum.preparationToClosed());
		Assert.assertFalse(canCourseParticipantAsOwner);
	}
	
	@Test
	public void isParticipantCoachedByCourseCoach() {
		RepositoryEntry re = JunitTestHelper.createAndPersistRepositoryEntry();
		RepositoryEntry otherRe = JunitTestHelper.createAndPersistRepositoryEntry();
		Identity coach = JunitTestHelper.createAndPersistIdentityAsRndUser("Coached-by-1");
		Identity participant = JunitTestHelper.createAndPersistIdentityAsRndUser("Coached-by-2");
		Identity otherParticipant = JunitTestHelper.createAndPersistIdentityAsRndUser("Coached-by-3");
		Identity otherCoach = JunitTestHelper.createAndPersistIdentityAsRndUser("Coached-by-4");
		repositoryService.addRole(coach, re, GroupRoles.coach.name());
		repositoryService.addRole(participant, re, GroupRoles.participant.name());
		repositoryService.addRole(otherParticipant, otherRe, GroupRoles.participant.name());
		repositoryService.addRole(otherCoach, re, GroupRoles.coach.name());
		dbInstance.commitAndCloseSession();
		
		List<CoachingRoles> roles = List.of(CoachingRoles.owner, CoachingRoles.coach, CoachingRoles.mastercoach);
		Assertions.assertThat(coachingDAO.isParticipantCoachedBy(coach, roles, participant)).isTrue();
		Assertions.assertThat(coachingDAO.isParticipantCoachedBy(coach, List.of(CoachingRoles.coach), participant)).isTrue();
		Assertions.assertThat(coachingDAO.isParticipantCoachedBy(coach, roles, otherParticipant)).isFalse();
		Assertions.assertThat(coachingDAO.isParticipantCoachedBy(participant, roles, coach)).isFalse();
		Assertions.assertThat(coachingDAO.isParticipantCoachedBy(coach, roles, otherCoach)).isFalse();
		Assertions.assertThat(coachingDAO.isParticipantCoachedBy(coach, List.of(CoachingRoles.owner), participant)).isFalse();
		Assertions.assertThat(coachingDAO.isParticipantCoachedBy(coach, List.of(), participant)).isFalse();
	}
	
	@Test
	public void isParticipantCoachedByCourseCoachStatus() {
		RepositoryEntry re = JunitTestHelper.createAndPersistRepositoryEntry();
		Identity coach = JunitTestHelper.createAndPersistIdentityAsRndUser("Coached-by-5");
		Identity participant = JunitTestHelper.createAndPersistIdentityAsRndUser("Coached-by-6");
		repositoryService.addRole(coach, re, GroupRoles.coach.name());
		repositoryService.addRole(participant, re, GroupRoles.participant.name());
		dbInstance.commitAndCloseSession();
		
		re = repositoryManager.setStatus(re, RepositoryEntryStatusEnum.preparation);
		dbInstance.commitAndCloseSession();
		Assertions.assertThat(coachingDAO.isParticipantCoachedBy(coach, List.of(CoachingRoles.coach), participant)).isFalse();
		
		re = repositoryManager.setStatus(re, RepositoryEntryStatusEnum.coachpublished);
		dbInstance.commitAndCloseSession();
		Assertions.assertThat(coachingDAO.isParticipantCoachedBy(coach, List.of(CoachingRoles.coach), participant)).isTrue();
		
		re = repositoryManager.setStatus(re, RepositoryEntryStatusEnum.trash);
		dbInstance.commitAndCloseSession();
		Assertions.assertThat(coachingDAO.isParticipantCoachedBy(coach, List.of(CoachingRoles.coach), participant)).isFalse();
	}
	
	@Test
	public void isParticipantCoachedByOwner() {
		RepositoryEntry re = JunitTestHelper.createAndPersistRepositoryEntry();
		Identity owner = JunitTestHelper.createAndPersistIdentityAsRndUser("Coached-by-7");
		Identity participant = JunitTestHelper.createAndPersistIdentityAsRndUser("Coached-by-8");
		repositoryService.addRole(owner, re, GroupRoles.owner.name());
		repositoryService.addRole(participant, re, GroupRoles.participant.name());
		dbInstance.commitAndCloseSession();
		
		Assertions.assertThat(coachingDAO.isParticipantCoachedBy(owner, List.of(CoachingRoles.owner), participant)).isTrue();
		Assertions.assertThat(coachingDAO.isParticipantCoachedBy(owner, List.of(CoachingRoles.coach, CoachingRoles.mastercoach), participant)).isFalse();
		
		re = repositoryManager.setStatus(re, RepositoryEntryStatusEnum.preparation);
		dbInstance.commitAndCloseSession();
		Assertions.assertThat(coachingDAO.isParticipantCoachedBy(owner, List.of(CoachingRoles.owner), participant)).isTrue();
		
		re = repositoryManager.setStatus(re, RepositoryEntryStatusEnum.trash);
		dbInstance.commitAndCloseSession();
		Assertions.assertThat(coachingDAO.isParticipantCoachedBy(owner, List.of(CoachingRoles.owner), participant)).isFalse();
	}
	
	@Test
	public void isParticipantCoachedByOwnerOfBusinessGroupParticipant() {
		RepositoryEntry re = JunitTestHelper.createAndPersistRepositoryEntry();
		Identity owner = JunitTestHelper.createAndPersistIdentityAsRndUser("Coached-by-9");
		Identity groupCoach = JunitTestHelper.createAndPersistIdentityAsRndUser("Coached-by-10");
		Identity groupParticipant = JunitTestHelper.createAndPersistIdentityAsRndUser("Coached-by-11");
		Identity courseParticipant = JunitTestHelper.createAndPersistIdentityAsRndUser("Coached-by-12");
		repositoryService.addRole(owner, re, GroupRoles.owner.name());
		repositoryService.addRole(courseParticipant, re, GroupRoles.participant.name());
		BusinessGroup group = businessGroupService.createBusinessGroup(groupCoach, "Coached-by-grp", "tg", BusinessGroup.BUSINESS_TYPE,
				null, null, false, false, null);
		businessGroupRelationDao.addRelationToResource(group, re);
		businessGroupRelationDao.addRole(groupParticipant, group, GroupRoles.participant.name());
		dbInstance.commitAndCloseSession();
		
		List<CoachingRoles> roles = List.of(CoachingRoles.owner, CoachingRoles.coach, CoachingRoles.mastercoach);
		Assertions.assertThat(coachingDAO.isParticipantCoachedBy(owner, roles, groupParticipant)).isTrue();
		Assertions.assertThat(coachingDAO.isParticipantCoachedBy(owner, roles, courseParticipant)).isTrue();
		Assertions.assertThat(coachingDAO.isParticipantCoachedBy(groupCoach, roles, groupParticipant)).isTrue();
		Assertions.assertThat(coachingDAO.isParticipantCoachedBy(groupCoach, roles, courseParticipant)).isFalse();
	}
	
	@Test
	public void isParticipantCoachedByMasterCoach() {
		Identity masterCoach = JunitTestHelper.createAndPersistIdentityAsRndUser("Coached-by-13");
		Identity participant = JunitTestHelper.createAndPersistIdentityAsRndUser("Coached-by-14");
		Curriculum curriculum = curriculumService.createCurriculum("Cur-coached-by", "Curriculum coached by", "Curriculum", false,
				null, JunitTestHelper.getDefaultOrganisation());
		CurriculumElement element = curriculumService.createCurriculumElement("Element-coached-by", "Element coached by",
				CurriculumElementStatus.active, new Date(), new Date(), null, null, CurriculumCalendars.disabled,
				CurriculumLectures.disabled, CurriculumLearningProgress.disabled, curriculum);
		curriculumService.addMember(element, masterCoach, CurriculumRoles.mastercoach, JunitTestHelper.getDefaultActor());
		curriculumService.addMember(element, participant, CurriculumRoles.participant, JunitTestHelper.getDefaultActor());
		URL courseUrl = JunitTestHelper.class.getResource("file_resources/curriculum_course.zip");
		RepositoryEntry course = JunitTestHelper.deployCourse(null, "Course coached by", RepositoryEntryStatusEnum.published, courseUrl);
		curriculumService.addRepositoryEntry(element, course, false);
		dbInstance.commitAndCloseSession();
		
		Assertions.assertThat(coachingDAO.isParticipantCoachedBy(masterCoach, List.of(CoachingRoles.mastercoach), participant)).isTrue();
		Assertions.assertThat(coachingDAO.isParticipantCoachedBy(masterCoach, List.of(CoachingRoles.owner, CoachingRoles.coach), participant)).isFalse();
	}
	
	/**
	 * The quick check must agree with the participants list of the coaching tool.
	 */
	@Test
	public void isParticipantCoachedByMatchesParticipantsList() {
		RepositoryEntry re1 = JunitTestHelper.createAndPersistRepositoryEntry();
		RepositoryEntry re2 = JunitTestHelper.createAndPersistRepositoryEntry();
		RepositoryEntry re3 = JunitTestHelper.createAndPersistRepositoryEntry();
		Identity coach = JunitTestHelper.createAndPersistIdentityAsRndUser("Coached-by-15");
		repositoryService.addRole(coach, re1, GroupRoles.coach.name());
		repositoryService.addRole(coach, re2, GroupRoles.owner.name());
		List<Identity> identities = new ArrayList<>();
		for(int i=0; i<6; i++) {
			Identity identity = JunitTestHelper.createAndPersistIdentityAsRndUser("Coached-by-list-" + i);
			repositoryService.addRole(identity, i % 3 == 0 ? re1 : (i % 3 == 1 ? re2 : re3), GroupRoles.participant.name());
			identities.add(identity);
		}
		dbInstance.commitAndCloseSession();
		
		List<CoachingRoles> roles = List.of(CoachingRoles.owner, CoachingRoles.coach);
		List<Long> listedKeys = coachingDAO.loadParticipantsCoursesStatistics(coach, roles, null, null, List.of(), Locale.ENGLISH)
				.stream()
				.map(ParticipantStatisticsEntry::getIdentityKey)
				.toList();
		for(Identity identity:identities) {
			Assertions.assertThat(coachingDAO.isParticipantCoachedBy(coach, roles, identity))
				.as("Identity %s", identity.getName())
				.isEqualTo(listedKeys.contains(identity.getKey()));
		}
		Assertions.assertThat(listedKeys).hasSize(4);
	}
	
	@Test
	public void isParticipantCoachedByService() {
		RepositoryEntry re = JunitTestHelper.createAndPersistRepositoryEntry();
		Identity coach = JunitTestHelper.createAndPersistIdentityAsRndUser("Coached-by-16");
		Identity participant = JunitTestHelper.createAndPersistIdentityAsRndUser("Coached-by-17");
		repositoryService.addRole(coach, re, GroupRoles.coach.name());
		repositoryService.addRole(participant, re, GroupRoles.participant.name());
		dbInstance.commitAndCloseSession();
		
		Assertions.assertThat(coachingService.isParticipantCoachedBy(coach, participant)).isTrue();
		Assertions.assertThat(coachingService.isParticipantCoachedBy(participant, coach)).isFalse();
	}
	
	/**
	 * The runtime types group decides which courses are visible and, for the
	 * embedded / template group, that no statistics are loaded at all.
	 */
	@Test
	public void getCoursesStatisticsRuntimeTypesGroups() {
		URL courseUrl = CoachingLargeTest.class.getResource("CoachingCourse.zip");
		RepositoryEntry standaloneCourse = JunitTestHelper.deployCourse(null, "Coaching standalone course",
				RepositoryEntryStatusEnum.published, courseUrl, defaultUnitTestOrganisation);
		RepositoryEntry templateCourse = JunitTestHelper.deployCourse(null, "Coaching template course",
				RepositoryEntryStatusEnum.published, courseUrl, defaultUnitTestOrganisation);
		dbInstance.commitAndCloseSession();

		Identity owner = JunitTestHelper.createAndPersistIdentityAsRndUser("Owner-rt-1", defaultUnitTestOrganisation, null);
		Identity participant = JunitTestHelper.createAndPersistIdentityAsRndUser("Part-rt-1", defaultUnitTestOrganisation, null);
		repositoryService.addRole(owner, standaloneCourse, GroupRoles.owner.name());
		repositoryService.addRole(owner, templateCourse, GroupRoles.owner.name());
		repositoryService.addRole(participant, standaloneCourse, GroupRoles.participant.name());
		repositoryService.addRole(participant, templateCourse, GroupRoles.participant.name());
		dbInstance.commitAndCloseSession();

		setScoreInformations(new Date(), 6.0f, null, "g1", "gs1", "pc1", true, participant, standaloneCourse);
		setScoreInformations(new Date(), 5.0f, null, "g1", "gs1", "pc1", true, participant, templateCourse);
		dbInstance.commitAndCloseSession();

		templateCourse = repositoryManager.setRuntimeType(templateCourse, RepositoryEntryRuntimeType.template);
		dbInstance.commitAndCloseSession();

		List<CourseStatEntry> standaloneStats = coachingDAO.getCoursesStatistics(owner, List.of(CoachingRoles.owner),
				CoursesStatisticsParams.valueOf(CoursesStatisticsRuntimeTypesGroup.standaloneAndCurricular));
		Assertions.assertThat(standaloneStats)
			.map(CourseStatEntry::getRepoKey)
			.contains(standaloneCourse.getKey())
			.doesNotContain(templateCourse.getKey());
		CourseStatEntry standaloneEntry = getCourseStatEntry(standaloneCourse, standaloneStats);
		Assertions.assertThat(standaloneEntry.getParticipants()).isEqualTo(1);
		Assertions.assertThat(standaloneEntry.getSuccessStatus().numPassed()).isEqualTo(1);

		List<CourseStatEntry> templateStats = coachingDAO.getCoursesStatistics(owner, List.of(CoachingRoles.owner),
				CoursesStatisticsParams.valueOf(CoursesStatisticsRuntimeTypesGroup.embeddedAndTemplate));
		Assertions.assertThat(templateStats)
			.map(CourseStatEntry::getRepoKey)
			.contains(templateCourse.getKey())
			.doesNotContain(standaloneCourse.getKey());
		CourseStatEntry templateEntry = getCourseStatEntry(templateCourse, templateStats);
		Assertions.assertThat(templateEntry.getParticipants()).isZero();
		Assertions.assertThat(templateEntry.getAverageScore()).isNull();
		Assertions.assertThat(templateEntry.getAverageCompletion()).isNull();
	}

	/**
	 * The statistics of an owner are restricted by the list of courses, the queries
	 * which load the statistics don't filter by role anymore.
	 */
	@Test
	public void getCoursesStatisticsOwnerDoesNotLeakForeignCourses() {
		URL courseUrl = CoachingLargeTest.class.getResource("CoachingCourse.zip");
		RepositoryEntry ownedCourse = JunitTestHelper.deployCourse(null, "Coaching owned course",
				RepositoryEntryStatusEnum.published, courseUrl, defaultUnitTestOrganisation);
		RepositoryEntry foreignCourse = JunitTestHelper.deployCourse(null, "Coaching foreign course",
				RepositoryEntryStatusEnum.published, courseUrl, defaultUnitTestOrganisation);
		RepositoryEntry participatedCourse = JunitTestHelper.deployCourse(null, "Coaching participated course",
				RepositoryEntryStatusEnum.published, courseUrl, defaultUnitTestOrganisation);
		dbInstance.commitAndCloseSession();

		Identity owner = JunitTestHelper.createAndPersistIdentityAsRndUser("Owner-leak-1", defaultUnitTestOrganisation, null);
		Identity foreignOwner = JunitTestHelper.createAndPersistIdentityAsRndUser("Owner-leak-2", defaultUnitTestOrganisation, null);
		Identity participant = JunitTestHelper.createAndPersistIdentityAsRndUser("Part-leak-1", defaultUnitTestOrganisation, null);
		repositoryService.addRole(owner, ownedCourse, GroupRoles.owner.name());
		repositoryService.addRole(owner, participatedCourse, GroupRoles.participant.name());
		repositoryService.addRole(foreignOwner, foreignCourse, GroupRoles.owner.name());
		repositoryService.addRole(participant, ownedCourse, GroupRoles.participant.name());
		repositoryService.addRole(participant, foreignCourse, GroupRoles.participant.name());
		dbInstance.commitAndCloseSession();

		setScoreInformations(new Date(), 6.0f, null, "g1", "gs1", "pc1", true, participant, ownedCourse);
		setScoreInformations(new Date(), 3.0f, null, "g1", "gs1", "pc1", false, participant, foreignCourse);
		dbInstance.commitAndCloseSession();

		List<CourseStatEntry> statistics = coachingDAO.getCoursesStatistics(owner, List.of(CoachingRoles.owner),
				CoursesStatisticsParams.valueOf(CoursesStatisticsRuntimeTypesGroup.standaloneAndCurricular));
		Assertions.assertThat(statistics)
			.map(CourseStatEntry::getRepoKey)
			.contains(ownedCourse.getKey())
			.doesNotContain(foreignCourse.getKey(), participatedCourse.getKey());

		CourseStatEntry entry = getCourseStatEntry(ownedCourse, statistics);
		Assertions.assertThat(entry.getParticipants()).isEqualTo(1);
		Assertions.assertThat(entry.getSuccessStatus().numPassed()).isEqualTo(1);
		Assertions.assertThat(entry.getSuccessStatus().numFailed()).isZero();
	}

	@Test
	public void getCoursesStatisticsOwnerExcludesTrashedCourses() {
		URL courseUrl = CoachingLargeTest.class.getResource("CoachingCourse.zip");
		RepositoryEntry preparationCourse = JunitTestHelper.deployCourse(null, "Coaching course in preparation",
				RepositoryEntryStatusEnum.preparation, courseUrl, defaultUnitTestOrganisation);
		RepositoryEntry trashedCourse = JunitTestHelper.deployCourse(null, "Coaching course in trash",
				RepositoryEntryStatusEnum.trash, courseUrl, defaultUnitTestOrganisation);
		dbInstance.commitAndCloseSession();

		Identity owner = JunitTestHelper.createAndPersistIdentityAsRndUser("Owner-trash-1", defaultUnitTestOrganisation, null);
		repositoryService.addRole(owner, preparationCourse, GroupRoles.owner.name());
		repositoryService.addRole(owner, trashedCourse, GroupRoles.owner.name());
		dbInstance.commitAndCloseSession();

		List<CourseStatEntry> statistics = coachingDAO.getCoursesStatistics(owner, List.of(CoachingRoles.owner),
				CoursesStatisticsParams.valueOf(CoursesStatisticsRuntimeTypesGroup.standaloneAndCurricular));
		Assertions.assertThat(statistics)
			.map(CourseStatEntry::getRepoKey)
			.contains(preparationCourse.getKey())
			.doesNotContain(trashedCourse.getKey());
	}

	@Test
	public void hasResourcesAsOwner() {
		URL courseUrl = CoachingLargeTest.class.getResource("CoachingCourse.zip");
		RepositoryEntry course = JunitTestHelper.deployCourse(null, "Coaching course as owner",
				RepositoryEntryStatusEnum.published, courseUrl, defaultUnitTestOrganisation);
		dbInstance.commitAndCloseSession();

		Identity owner = JunitTestHelper.createAndPersistIdentityAsRndUser("Owner-res-1", defaultUnitTestOrganisation, null);
		Identity coach = JunitTestHelper.createAndPersistIdentityAsRndUser("Coach-res-1", defaultUnitTestOrganisation, null);
		repositoryService.addRole(owner, course, GroupRoles.owner.name());
		repositoryService.addRole(coach, course, GroupRoles.coach.name());
		dbInstance.commitAndCloseSession();

		Assertions.assertThat(coachingDAO.hasResourcesAsOwner(owner, CoursesStatisticsRuntimeTypesGroup.standaloneAndCurricular)).isTrue();
		Assertions.assertThat(coachingDAO.hasResourcesAsOwner(owner, CoursesStatisticsRuntimeTypesGroup.embeddedAndTemplate)).isFalse();
		Assertions.assertThat(coachingDAO.hasResourcesAsOwner(coach, CoursesStatisticsRuntimeTypesGroup.standaloneAndCurricular)).isFalse();
	}

	@Test
	public void isTeacherAndMasterCoach() {
		RepositoryEntry entry = JunitTestHelper.createAndPersistRepositoryEntry();
		Identity teacher = JunitTestHelper.createAndPersistIdentityAsRndUser("Teacher-1", defaultUnitTestOrganisation, null);
		Identity masterCoach = JunitTestHelper.createAndPersistIdentityAsRndUser("Master-coach-1", defaultUnitTestOrganisation, null);
		Identity other = JunitTestHelper.createAndPersistIdentityAsRndUser("No-coach-1", defaultUnitTestOrganisation, null);
		dbInstance.commitAndCloseSession();

		LectureBlock lectureBlock = lectureService.createLectureBlock(entry);
		lectureBlock.setStartDate(new Date());
		lectureBlock.setEndDate(new Date());
		lectureBlock.setTitle("Coaching lecture");
		lectureBlock.setPlannedLecturesNumber(2);
		lectureBlock = lectureService.save(lectureBlock, null);
		dbInstance.commit();
		lectureService.addTeacher(lectureBlock, teacher);
		dbInstance.commitAndCloseSession();

		Curriculum curriculum = curriculumService.createCurriculum("Cur-master-coach", "Curriculum master coach", "Curriculum", false,
				null, JunitTestHelper.getDefaultOrganisation());
		CurriculumElement element = curriculumService.createCurriculumElement("Element-mc", "Element master coach",
				CurriculumElementStatus.active, new Date(), new Date(), null, null, CurriculumCalendars.disabled,
				CurriculumLectures.disabled, CurriculumLearningProgress.disabled, curriculum);
		curriculumService.addMember(element, masterCoach, CurriculumRoles.mastercoach, JunitTestHelper.getDefaultActor());
		dbInstance.commitAndCloseSession();

		Assertions.assertThat(coachingDAO.isTeacher(teacher)).isTrue();
		Assertions.assertThat(coachingDAO.isTeacher(other)).isFalse();
		Assertions.assertThat(coachingDAO.isMasterCoach(masterCoach)).isTrue();
		Assertions.assertThat(coachingDAO.isMasterCoach(other)).isFalse();
	}

	@Test
	public void getCoursesReferences() {
		Identity owner = JunitTestHelper.createAndPersistIdentityAsRndUser("repo-owner-refs-1");

		Curriculum curriculum = curriculumService.createCurriculum("Cur-for-refs", "Curriculum for references", "Curriculum", false,
				null, JunitTestHelper.getDefaultOrganisation());
		CurriculumElement element = curriculumService.createCurriculumElement("Element-refs", "Element references",
				CurriculumElementStatus.active, new Date(), new Date(), null, null, CurriculumCalendars.disabled,
				CurriculumLectures.disabled, CurriculumLearningProgress.disabled, curriculum);
		curriculumService.addMember(element, owner, CurriculumRoles.owner, JunitTestHelper.getDefaultActor());

		URL courseUrl = JunitTestHelper.class.getResource("file_resources/curriculum_course.zip");
		RepositoryEntry course = JunitTestHelper.deployCourse(owner, "Courses with ref. to curriculum",
				RepositoryEntryStatusEnum.published, courseUrl);
		curriculumService.addRepositoryEntry(element, course, false);
		dbInstance.commitAndCloseSession();

		List<Curriculum> list = coachingDAO.getCoursesReferences(owner, CoachingRoles.owner,
				CoursesStatisticsRuntimeTypesGroup.standaloneAndCurricular.runtimeTypes());
		Assertions.assertThat(list)
			.contains(curriculum);
	}

	@Test
	public void getUsersByOrganization() {
		Organisation organisation = organisationService.createOrganisation("Coaching-org-users", "Coaching-org-users", "",
				null, null, JunitTestHelper.getDefaultActor());
		Organisation otherOrganisation = organisationService.createOrganisation("Coaching-org-other", "Coaching-org-other", "",
				null, null, JunitTestHelper.getDefaultActor());
		dbInstance.commitAndCloseSession();

		Identity userManagerIdentity = JunitTestHelper.createAndPersistIdentityAsRndUser("Org-manager-1", organisation, null);
		Identity user = JunitTestHelper.createAndPersistIdentityAsRndUser("Org-user-1", organisation, null);
		Identity otherUser = JunitTestHelper.createAndPersistIdentityAsRndUser("Org-user-2", otherOrganisation, null);
		organisationService.addMember(organisation, userManagerIdentity, OrganisationRoles.usermanager, JunitTestHelper.getDefaultActor());
		dbInstance.commitAndCloseSession();

		List<UserPropertyHandler> userPropertyHandlers = userManager.getUserPropertyHandlersFor(UserListController.usageIdentifyer, false);
		List<StudentStatEntry> entries = coachingDAO.getUsersByOrganization(userPropertyHandlers, userManagerIdentity,
				List.of(organisation), OrganisationRoles.usermanager, Locale.ENGLISH);
		Assertions.assertThat(entries)
			.map(StudentStatEntry::getIdentityKey)
			.contains(user.getKey())
			.doesNotContain(otherUser.getKey(), userManagerIdentity.getKey());
	}

	@Test
	public void getStudentsCompletionStatement() {
		Identity participant = JunitTestHelper.createAndPersistIdentityAsRndUser("Completion-part-1");

		Curriculum curriculum = curriculumService.createCurriculum("Cur-for-completion", "Curriculum for completion", "Curriculum", false,
				null, JunitTestHelper.getDefaultOrganisation());
		CurriculumElement element = curriculumService.createCurriculumElement("Element-completion", "Element completion",
				CurriculumElementStatus.active, new Date(), new Date(), null, null, CurriculumCalendars.disabled,
				CurriculumLectures.disabled, CurriculumLearningProgress.disabled, curriculum);
		curriculumService.addMember(element, participant, CurriculumRoles.participant, JunitTestHelper.getDefaultActor());

		RepositoryEntry course = JunitTestHelper.createAndPersistRepositoryEntry();
		curriculumService.addRepositoryEntry(element, course, false);
		dbInstance.commitAndCloseSession();

		AssessmentEntry assessmentEntry = assessmentService.getOrCreateAssessmentEntry(participant, null, course,
				random(), Boolean.TRUE, null, false);
		assessmentEntry.setCompletion(Double.valueOf(1));
		assessmentService.updateAssessmentEntry(assessmentEntry);
		dbInstance.commitAndCloseSession();

		List<UserPropertyHandler> userPropertyHandlers = userManager.getUserPropertyHandlersFor(UserListController.usageIdentifyer, false);
		StudentStatEntry statEntry = new StudentStatEntry(participant, userPropertyHandlers, Locale.ENGLISH);
		Map<Long,StudentStatEntry> statistics = Map.of(participant.getKey(), statEntry);

		boolean found = coachingDAO.getStudentsCompletionStatement(List.of(element), statistics);
		Assertions.assertThat(found).isTrue();
		Assertions.assertThat(statEntry.getAverageCompletion()).isEqualTo(1.0d);
	}

	@Test
	public void getParticipantsStatisticsWithReservations() {
		URL courseUrl = CoachingLargeTest.class.getResource("CoachingCourse.zip");
		RepositoryEntry course = JunitTestHelper.deployCourse(null, "Coaching course with reservation",
				RepositoryEntryStatusEnum.published, courseUrl, defaultUnitTestOrganisation);
		dbInstance.commitAndCloseSession();

		Identity owner = JunitTestHelper.createAndPersistIdentityAsRndUser("Owner-resa-1", defaultUnitTestOrganisation, null);
		Identity participant = JunitTestHelper.createAndPersistIdentityAsRndUser("Part-resa-1", defaultUnitTestOrganisation, null);
		repositoryService.addRole(owner, course, GroupRoles.owner.name());
		repositoryService.addRole(participant, course, GroupRoles.participant.name());
		dbInstance.commitAndCloseSession();

		reservationDao.createReservation(participant, "repo_participant", DateUtils.addDays(new Date(), 3),
				ConfirmationByEnum.PARTICIPANT, course.getOlatResource());
		dbInstance.commitAndCloseSession();

		List<UserPropertyHandler> userPropertyHandlers = userManager.getUserPropertyHandlersFor(UserListController.usageIdentifyer, false);
		SearchParticipantsStatisticsParams participantsSearch = SearchParticipantsStatisticsParams.as(owner, List.of(CoachingRoles.owner))
				.withReservations(true);
		List<ParticipantStatisticsEntry> participantsStats = coachingService.getParticipantsStatistics(participantsSearch,
				userPropertyHandlers, Locale.ENGLISH);

		ParticipantStatisticsEntry entry = getParticipantStatisticsEntry(participant, participantsStats);
		Assertions.assertThat(entry).isNotNull();
		Assertions.assertThat(entry.getReservations()).isEqualTo(1);
		Assertions.assertThat(entry.getReservationsConfirmedByUser()).isEqualTo(1);
		Assertions.assertThat(entry.getReservationsConfirmedByAdmin()).isZero();
	}

	private void setScoreInformations(Date date, Float score, Float weightedScore,
			String grade, String gradeSystemIdent, String performanceClassIdent,
			Boolean passed, Identity identity, RepositoryEntry entry) {
		
		ICourse course = CourseFactory.loadCourse(entry);
		AssessmentEntry assessmentEntry = course.getCourseEnvironment().getAssessmentManager()
				.getOrCreateAssessmentEntry(course.getRunStructure().getRootNode(), identity, Boolean.TRUE);
		assessmentEntry.setScore(score == null ? null : new BigDecimal(Float.toString(score)));
		assessmentEntry.setWeightedScore(weightedScore == null ? null : new BigDecimal(Float.toString(weightedScore)));
		assessmentEntry.setPassed(passed);
		assessmentEntry.setCompletion(1.0d);
		course.getCourseEnvironment().getAssessmentManager().updateAssessmentEntry(assessmentEntry);

		efficiencyStatementManager.createUserEfficiencyStatement(date, score, weightedScore,
	    		grade, gradeSystemIdent, performanceClassIdent,
	    		passed, identity, entry.getOlatResource());
	}
	
	private ParticipantStatisticsEntry getParticipantStatisticsEntry(IdentityRef identity, List<ParticipantStatisticsEntry> entries) {
		ParticipantStatisticsEntry entry = null;
		for(ParticipantStatisticsEntry e:entries) {
			if(e.getIdentityKey().equals(identity.getKey())) {
				entry = e;
			}
		}
		return entry;
	}
	
	private StudentStatEntry getStudentStatEntry(IdentityRef identity, List<StudentStatEntry> entries) {
		StudentStatEntry entry = null;
		for(StudentStatEntry e:entries) {
			if(e.getIdentityKey().equals(identity.getKey())) {
				entry = e;
			}
		}
		return entry;
	}
	
	private GroupStatEntry getGroupStatEntry(BusinessGroupRef group, List<GroupStatEntry> entries) {
		GroupStatEntry entry = null;
		for(GroupStatEntry e:entries) {
			if(e.getGroupKey().equals(group.getKey())) {
				entry = e;
			}
		}
		return entry;
	}
	
	private CourseStatEntry getCourseStatEntry(RepositoryEntryRef re, List<CourseStatEntry> entries) {
		CourseStatEntry entry = null;
		for(CourseStatEntry e:entries) {
			if(e.getRepoKey().equals(re.getKey())) {
				entry = e;
			}
		}
		return entry;
	}
}