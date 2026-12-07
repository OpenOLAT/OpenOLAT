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
package org.olat.core.commons.services.metrics.manager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.File;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.junit.Test;
import org.olat.basesecurity.BaseSecurity;
import org.olat.basesecurity.OrganisationService;
import org.olat.core.commons.persistence.DB;
import org.olat.core.commons.services.metrics.AbstractCachedMetrics;
import org.olat.core.commons.services.metrics.model.KeyCount;
import org.olat.core.commons.services.metrics.model.RevisionsStatistics;
import org.olat.core.commons.services.metrics.model.StatusCount;
import org.olat.core.commons.services.metrics.model.TypeStatusCount;
import org.olat.core.commons.services.vfs.VFSStatistics;
import org.olat.core.commons.services.vfs.manager.VFSStatsDAO;
import org.olat.core.id.Identity;
import org.olat.core.util.DateUtils;
import org.olat.course.assessment.AssessmentConfigMock;
import org.olat.course.assessment.handler.AssessmentConfig.Mode;
import org.olat.course.certificate.Certificate;
import org.olat.course.certificate.CertificateStatus;
import org.olat.course.certificate.CertificatesManager;
import org.olat.course.certificate.model.AbstractCertificate;
import org.olat.course.certificate.model.CertificateImpl;
import org.olat.course.core.manager.CourseElementDAO;
import org.olat.course.learningpath.manager.LearningPathNodeAccessProvider;
import org.olat.course.nodes.CourseNode;
import org.olat.course.nodes.SPCourseNode;
import org.olat.fileresource.types.ImageFileResource;
import org.olat.group.BusinessGroup;
import org.olat.group.BusinessGroupService;
import org.olat.modules.curriculum.Curriculum;
import org.olat.modules.curriculum.CurriculumCalendars;
import org.olat.modules.curriculum.CurriculumElement;
import org.olat.modules.curriculum.CurriculumElementStatus;
import org.olat.modules.curriculum.CurriculumLearningProgress;
import org.olat.modules.curriculum.CurriculumLectures;
import org.olat.modules.curriculum.manager.CurriculumDAO;
import org.olat.modules.curriculum.manager.CurriculumElementDAO;
import org.olat.modules.openbadges.BadgeAssertion;
import org.olat.modules.openbadges.BadgeAssertion.BadgeAssertionStatus;
import org.olat.modules.openbadges.BadgeClass.BadgeClassTimeUnit;
import org.olat.modules.openbadges.OpenBadgesFactory;
import org.olat.modules.openbadges.manager.BadgeAssertionDAO;
import org.olat.modules.openbadges.manager.BadgeTestData;
import org.olat.modules.openbadges.model.BadgeClassImpl;
import org.olat.modules.portfolio.BinderStatus;
import org.olat.modules.portfolio.manager.BinderDAO;
import org.olat.modules.portfolio.model.BinderImpl;
import org.olat.modules.project.ProjectService;
import org.olat.modules.project.ui.ProjectBCFactory;
import org.olat.repository.RepositoryEntry;
import org.olat.repository.RepositoryEntryStatusEnum;
import org.olat.repository.RepositoryManager;
import org.olat.test.JunitTestHelper;
import org.olat.test.OlatTestCase;
import org.springframework.beans.factory.annotation.Autowired;

import jakarta.persistence.PersistenceException;

/**
 *
 * Initial date: 3 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public class UsageMetricsDAOTest extends OlatTestCase {
	
	@Autowired
	private DB dbInstance;
	@Autowired
	private BaseSecurity securityManager;
	@Autowired
	private CourseElementDAO courseElementDao;
	@Autowired
	private RepositoryManager repositoryManager;
	@Autowired
	private BusinessGroupService businessGroupService;
	@Autowired
	private VFSStatsDAO vfsStatsDAO;
	@Autowired
	private CurriculumDAO curriculumDao;
	@Autowired
	private CurriculumElementDAO curriculumElementDao;
	@Autowired
	private OrganisationService organisationService;
	@Autowired
	private ProjectService projectService;
	@Autowired
	private BinderDAO binderDao;
	@Autowired
	private BadgeAssertionDAO badgeAssertionDao;
	@Autowired
	private CertificatesManager certificatesManager;
	@Autowired
	private UsageMetricsDAO sut;
	
	@Test
	public void shouldRunAllQueries() {
		assertThat(sut.countIdentitiesByStatus()).isNotNull();
		assertThat(sut.countRepositoryEntriesByTypeAndStatus()).isNotNull();
		assertThat(sut.countCourseElementsByType()).isNotNull();
		assertThat(sut.countBusinessGroups()).isNotNegative();
		sut.getLastRevisionsStatistics();
		assertThat(sut.countAuthenticationsByProvider()).isNotNull();
		assertThat(sut.countCoursesByDesign()).isNotNull();
		assertThat(sut.countCoursesWithLectures()).isNotNegative();
		assertThat(sut.countCurriculums()).isNotNegative();
		assertThat(sut.countCurriculumImplementations()).isNotNegative();
		assertThat(sut.countPortfolioBinders()).isNotNegative();
		assertThat(sut.countMedia()).isNotNegative();
		assertThat(sut.countCertificatesByStatus()).isNotNull();
		assertThat(sut.countCurrentCertificatesByValidity(new Date())).isNotNull();
		assertThat(sut.countBadgeAssertionsByStatus()).isNotNull();
		assertThat(sut.countIssuedBadgesByValidity(new Date())).containsOnlyKeys("unlimited", "valid", "expired");
		assertThat(sut.countQualityGenerators()).isNotNegative();
		assertThat(sut.countQualityDataCollections()).isNotNegative();
		assertThat(sut.countAssessmentModesWithSafeExamBrowser()).isNotNegative();
		assertThat(sut.countProjects()).isNotNegative();
		assertThat(sut.countActiveOrganisations()).isNotNegative();
		assertThat(sut.countQuestionItems()).isNotNegative();
		assertThat(sut.countLtiTools()).isNotNegative();
		assertThat(sut.countLtiPlatforms()).isNotNegative();
	}
	
	@Test
	public void shouldCountAuthenticationsByProvider() {
		long olat = sut.countAuthenticationsByProvider().stream()
				.filter(row -> "OLAT".equals(row.key()))
				.mapToLong(KeyCount::count)
				.sum();
				
		JunitTestHelper.createAndPersistIdentityAsRndUser("metrics", JunitTestHelper.PWD);
		dbInstance.commitAndCloseSession();
		
		assertThat(sut.countAuthenticationsByProvider())
				.filteredOn(row -> "OLAT".equals(row.key()))
				.extracting(KeyCount::count)
				.containsExactly(olat + 1);
	}
	
	@Test
	public void shouldCountCoursesByDesignWithoutTrash() {
		long learningPath = countCourses(LearningPathNodeAccessProvider.TYPE);
		
		Identity author = JunitTestHelper.createAndPersistIdentityAsRndUser("metrics");
		RepositoryEntry course = JunitTestHelper.deployBasicCourse(author);
		course.setTechnicalType(LearningPathNodeAccessProvider.TYPE);
		course = dbInstance.getCurrentEntityManager().merge(course);
		dbInstance.commitAndCloseSession();
		assertThat(countCourses(LearningPathNodeAccessProvider.TYPE)).isEqualTo(learningPath + 1);
		
		repositoryManager.setStatus(course, RepositoryEntryStatusEnum.trash);
		dbInstance.commitAndCloseSession();
		assertThat(countCourses(LearningPathNodeAccessProvider.TYPE)).isEqualTo(learningPath);
	}
	
	@Test
	public void shouldCountCurriculumImplementationsWithoutChildrenAndDeleted() {
		long implementations = sut.countCurriculumImplementations();
		long curriculums = sut.countCurriculums();
		
		Curriculum curriculum = curriculumDao.createAndPersist(JunitTestHelper.random(), "Metrics", "", false, null, null);
		CurriculumElement root = curriculumElementDao.createCurriculumElement(JunitTestHelper.random(), "Root",
				CurriculumElementStatus.active, null, null, null, null, CurriculumCalendars.disabled,
				CurriculumLectures.disabled, CurriculumLearningProgress.disabled, curriculum);
		curriculumElementDao.createCurriculumElement(JunitTestHelper.random(), "Child",
				CurriculumElementStatus.active, null, null, root, null, CurriculumCalendars.disabled,
				CurriculumLectures.disabled, CurriculumLearningProgress.disabled, curriculum);
		curriculumElementDao.createCurriculumElement(JunitTestHelper.random(), "Deleted",
				CurriculumElementStatus.deleted, null, null, null, null, CurriculumCalendars.disabled,
				CurriculumLectures.disabled, CurriculumLearningProgress.disabled, curriculum);
		dbInstance.commitAndCloseSession();
		
		assertThat(sut.countCurriculums()).isEqualTo(curriculums + 1);
		assertThat(sut.countCurriculumImplementations()).isEqualTo(implementations + 1);
	}
	
	@Test
	public void shouldCountOrganisationsAndProjects() {
		long organisations = sut.countActiveOrganisations();
		long projects = sut.countProjects();
		
		Identity owner = JunitTestHelper.createAndPersistIdentityAsRndUser("metrics");
		organisationService.createOrganisation("Metrics", JunitTestHelper.random(), "", null, null, null);
		projectService.createProject(owner, new ProjectBCFactory(), owner);
		dbInstance.commitAndCloseSession();
		
		assertThat(sut.countActiveOrganisations()).isEqualTo(organisations + 1);
		assertThat(sut.countProjects()).isEqualTo(projects + 1);
	}
	
	@Test
	public void shouldCountPersonalBindersWithoutTemplatesAndDeleted() {
		long binders = sut.countPortfolioBinders();
		
		Identity author = JunitTestHelper.createAndPersistIdentityAsRndUser("metrics");
		RepositoryEntry templateEntry = JunitTestHelper.createRandomRepositoryEntry(author);
		binderDao.createAndPersist("Personal", "", null, null);
		BinderImpl deleted = binderDao.createAndPersist("Deleted", "", null, null);
		deleted.setStatus(BinderStatus.deleted.name());
		dbInstance.getCurrentEntityManager().merge(deleted);
		binderDao.createAndPersist("Template", "", null, templateEntry);
		dbInstance.commitAndCloseSession();
		
		assertThat(sut.countPortfolioBinders()).isEqualTo(binders + 1);
	}
	
	@Test
	public void shouldCountBadgesByStatusAndValidity() {
		Date now = date(2026, 3, 30, 12);
		Map<String, Long> status = sut.countBadgeAssertionsByStatus();
		Map<String, Long> validity = sut.countIssuedBadgesByValidity(now);
		
		Identity recipient = JunitTestHelper.createAndPersistIdentityAsRndUser("metrics");
		BadgeClassImpl unlimitedClass = BadgeTestData.createTestBadgeClass("Metrics", "image.svg", null);
		BadgeClassImpl yearClass = createBadgeClass("Metrics year", 1, BadgeClassTimeUnit.year);
		BadgeClassImpl monthClass = createBadgeClass("Metrics month", 1, BadgeClassTimeUnit.month);
		BadgeClassImpl noUnitClass = createBadgeClass("Metrics no unit", 1, null);
		createBadgeAssertion(unlimitedClass, DateUtils.addDays(now, -400), null, BadgeAssertionStatus.issued, recipient);
		createBadgeAssertion(unlimitedClass, DateUtils.addDays(now, -400), DateUtils.addDays(now, -1), BadgeAssertionStatus.issued, recipient);
		createBadgeAssertion(noUnitClass, DateUtils.addDays(now, -400), null, BadgeAssertionStatus.issued, recipient);
		createBadgeAssertion(yearClass, DateUtils.addDays(now, -10), null, BadgeAssertionStatus.issued, recipient);
		createBadgeAssertion(yearClass, DateUtils.addDays(now, -400), null, BadgeAssertionStatus.issued, recipient);
		createBadgeAssertion(monthClass, date(2026, 2, 28, 14), null, BadgeAssertionStatus.issued, recipient);
		createBadgeAssertion(yearClass, DateUtils.addDays(now, -10), null, BadgeAssertionStatus.editing, recipient);
		createBadgeAssertion(yearClass, DateUtils.addDays(now, -10), null, BadgeAssertionStatus.revoked, recipient);
		dbInstance.commitAndCloseSession();
		
		Map<String, Long> statusAfter = sut.countBadgeAssertionsByStatus();
		assertThat(statusAfter.get("issued")).isEqualTo(status.getOrDefault("issued", 0L) + 6);
		assertThat(statusAfter.get("editing")).isEqualTo(status.getOrDefault("editing", 0L) + 1);
		assertThat(statusAfter.get("revoked")).isEqualTo(status.getOrDefault("revoked", 0L) + 1);
		Map<String, Long> validityAfter = sut.countIssuedBadgesByValidity(now);
		assertThat(validityAfter.get("unlimited")).isEqualTo(validity.get("unlimited") + 2);
		assertThat(validityAfter.get("valid")).isEqualTo(validity.get("valid") + 1);
		assertThat(validityAfter.get("expired")).isEqualTo(validity.get("expired") + 3);
	}
	
	private static Date date(int year, int month, int day, int hour) {
		return Date.from(LocalDateTime.of(year, month, day, hour, 0).atZone(ZoneId.systemDefault()).toInstant());
	}
	
	private BadgeClassImpl createBadgeClass(String name, int timelapse, BadgeClassTimeUnit unit) {
		BadgeClassImpl badgeClass = BadgeTestData.createTestBadgeClass(name, "image.svg", null);
		badgeClass.setValidityEnabled(true);
		badgeClass.setValidityTimelapse(timelapse);
		badgeClass.setValidityTimelapseUnit(unit);
		return dbInstance.getCurrentEntityManager().merge(badgeClass);
	}
	
	private void createBadgeAssertion(BadgeClassImpl badgeClass, Date issuedOn, Date expires, BadgeAssertionStatus status, Identity recipient) {
		BadgeAssertion assertion = badgeAssertionDao.createBadgeAssertion(OpenBadgesFactory.createIdentifier(), "{}", badgeClass, "{}",
				issuedOn, recipient, null);
		if (status != BadgeAssertionStatus.issued || expires != null) {
			assertion.setStatus(status);
			assertion.setExpires(expires);
			badgeAssertionDao.updateBadgeAssertion(assertion);
		}
	}
	
	@Test
	public void shouldCountCertificatesByStatusAndValidity() throws Exception {
		Date now = new Date();
		Map<String, Long> status = sut.countCertificatesByStatus();
		Map<String, Long> validity = sut.countCurrentCertificatesByValidity(now);
		
		RepositoryEntry entry = JunitTestHelper.createRandomRepositoryEntry(JunitTestHelper.createAndPersistIdentityAsRndUser("metrics"));
		File certificateFile = File.createTempFile("metrics", ".pdf");
		certificateFile.deleteOnExit();
		createCertificate(entry, certificateFile, null, null);
		createCertificate(entry, certificateFile, DateUtils.addDays(now, 30), null);
		createCertificate(entry, certificateFile, DateUtils.addDays(now, -1), DateUtils.addDays(now, 10));
		createCertificate(entry, certificateFile, DateUtils.addDays(now, -10), DateUtils.addDays(now, -1));
		Certificate revoked = createCertificate(entry, certificateFile, null, null);
		((AbstractCertificate)revoked).setStatus(CertificateStatus.revoked);
		dbInstance.getCurrentEntityManager().merge(revoked);
		dbInstance.commitAndCloseSession();
		
		Map<String, Long> statusAfter = sut.countCertificatesByStatus();
		assertThat(statusAfter.get("ok")).isEqualTo(status.getOrDefault("ok", 0L) + 4);
		assertThat(statusAfter.get("revoked")).isEqualTo(status.getOrDefault("revoked", 0L) + 1);
		Map<String, Long> validityAfter = sut.countCurrentCertificatesByValidity(now);
		assertThat(validityAfter.get("unlimited")).isEqualTo(validity.getOrDefault("unlimited", 0L) + 1);
		assertThat(validityAfter.get("valid")).isEqualTo(validity.getOrDefault("valid", 0L) + 1);
		assertThat(validityAfter.get("expired_renewable")).isEqualTo(validity.getOrDefault("expired_renewable", 0L) + 1);
		assertThat(validityAfter.get("expired")).isEqualTo(validity.getOrDefault("expired", 0L) + 1);
	}
	
	private Certificate createCertificate(RepositoryEntry entry, File certificateFile, Date nextRecertification, Date recertificationWindow) {
		Identity participant = JunitTestHelper.createAndPersistIdentityAsRndUser("metrics");
		Certificate certificate = certificatesManager.uploadCertificate(participant, new Date(), null, null, null,
				entry.getOlatResource(), nextRecertification, certificateFile, participant);
		if (recertificationWindow != null) {
			CertificateImpl certificateImpl = (CertificateImpl)certificate;
			certificateImpl.setRecertificationWindowDate(recertificationWindow);
			certificate = dbInstance.getCurrentEntityManager().merge(certificateImpl);
		}
		return certificate;
	}
	
	private long countCourses(String design) {
		return sut.countCoursesByDesign().stream()
				.filter(row -> design.equals(row.key()))
				.mapToLong(KeyCount::count)
				.sum();
	}
	
	@Test
	public void shouldCancelSlowQueryAfterTimeout() {
		Identity identity = JunitTestHelper.createAndPersistIdentityAsRndUser("metrics");
		dbInstance.commitAndCloseSession();
		String q = "select count(ident.key) from bidentity ident where ident.key=:key and function('pg_sleep', 8) is not null";
		
		long start = System.nanoTime();
		try {
			assertThatThrownBy(() -> sut.query(q, Long.class).setParameter("key", identity.getKey()).getSingleResult())
					.isInstanceOf(PersistenceException.class);
		} finally {
			dbInstance.rollbackAndCloseSession();
		}
		long durationMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
		
		assertThat(durationMillis).isBetween(AbstractCachedMetrics.QUERY_TIMEOUT_MILLIS - 1000l, 7500l);
	}
	
	@Test
	public void shouldCountBusinessGroupsLikeService() {
		Identity coach = JunitTestHelper.createAndPersistIdentityAsRndUser("metrics");
		businessGroupService.createBusinessGroup(coach, "Metrics", "", BusinessGroup.BUSINESS_TYPE, -1, -1, false, false, null);
		dbInstance.commitAndCloseSession();
		
		assertThat(sut.countBusinessGroups()).isEqualTo(businessGroupService.countBusinessGroups(null, null));
	}
	
	@Test
	public void shouldReadRevisionsStatisticsLikeDAO() {
		RevisionsStatistics statistics = sut.getLastRevisionsStatistics();
		VFSStatistics expected = vfsStatsDAO.getLastStatistics();
		
		if (expected == null) {
			assertThat(statistics).isNull();
		} else {
			assertThat(statistics.revisionsSize()).isEqualTo(expected.getRevisionsSize());
			assertThat(statistics.creationDate()).isEqualTo(expected.getCreationDate());
		}
	}
	
	@Test
	public void shouldCountIdentitiesByStatus() {
		long active = countUsers("active");
		long blocked = countUsers("blocked");
		
		Identity identity = JunitTestHelper.createAndPersistIdentityAsRndUser("metrics");
		dbInstance.commitAndCloseSession();
		assertThat(countUsers("active")).isEqualTo(active + 1);
		
		securityManager.saveIdentityStatus(identity, Identity.STATUS_LOGIN_DENIED, null);
		dbInstance.commitAndCloseSession();
		assertThat(countUsers("active")).isEqualTo(active);
		assertThat(countUsers("blocked")).isEqualTo(blocked + 1);
	}
	
	@Test
	public void shouldCountRepositoryEntriesByTypeAndStatus() {
		String type = ImageFileResource.TYPE_NAME;
		String preparation = RepositoryEntryStatusEnum.preparation.name();
		String trash = RepositoryEntryStatusEnum.trash.name();
		long preparationEntries = countRepositoryEntries(type, preparation);
		long trashEntries = countRepositoryEntries(type, trash);
		
		Identity author = JunitTestHelper.createAndPersistIdentityAsRndUser("metrics");
		RepositoryEntry entry = JunitTestHelper.createRandomRepositoryEntry(author);
		dbInstance.commitAndCloseSession();
		assertThat(countRepositoryEntries(type, preparation)).isEqualTo(preparationEntries + 1);
		
		repositoryManager.setStatus(entry, RepositoryEntryStatusEnum.trash);
		dbInstance.commitAndCloseSession();
		assertThat(countRepositoryEntries(type, preparation)).isEqualTo(preparationEntries);
		assertThat(countRepositoryEntries(type, trash)).isEqualTo(trashEntries + 1);
	}
	
	@Test
	public void shouldCountCourseElementsWithoutTrash() {
		Identity author = JunitTestHelper.createAndPersistIdentityAsRndUser("metrics");
		RepositoryEntry entry = JunitTestHelper.createRandomRepositoryEntry(author);
		dbInstance.commitAndCloseSession();
		long elements = countCourseElements("sp");
		
		CourseNode courseNode = new SPCourseNode();
		courseNode.setShortTitle(JunitTestHelper.miniRandom());
		AssessmentConfigMock assessmentConfig = new AssessmentConfigMock();
		assessmentConfig.setScoreMode(Mode.none);
		assessmentConfig.setPassedMode(Mode.none);
		courseElementDao.create(entry, courseNode, assessmentConfig);
		dbInstance.commitAndCloseSession();
		assertThat(countCourseElements("sp")).isEqualTo(elements + 1);
		
		repositoryManager.setStatus(entry, RepositoryEntryStatusEnum.trash);
		dbInstance.commitAndCloseSession();
		assertThat(countCourseElements("sp")).isEqualTo(elements);
	}
	
	private long countUsers(String status) {
		return sut.countIdentitiesByStatus().stream()
				.filter(row -> status.equals(UsageMetrics.toUserStatus(row.status())))
				.mapToLong(StatusCount::count)
				.sum();
	}
	
	private long countRepositoryEntries(String type, String status) {
		return sut.countRepositoryEntriesByTypeAndStatus().stream()
				.filter(row -> type.equals(row.type()) && status.equals(row.status()))
				.mapToLong(TypeStatusCount::count)
				.sum();
	}
	
	private long countCourseElements(String type) {
		return sut.countCourseElementsByType().stream()
				.filter(row -> type.equals(row.key()))
				.mapToLong(KeyCount::count)
				.sum();
	}
}
