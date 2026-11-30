/**
 * <a href="https://www.openolat.org">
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
 * frentix GmbH, https://www.frentix.com
 * <p>
 */
package org.olat.modules.certificationprogram.manager;

import java.io.File;
import java.math.BigDecimal;
import java.net.URISyntaxException;
import java.net.URL;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;

import org.apache.commons.lang3.time.DateUtils;
import org.assertj.core.api.Assertions;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.olat.basesecurity.OrganisationRoles;
import org.olat.basesecurity.OrganisationService;
import org.olat.basesecurity.manager.GroupDAO;
import org.olat.commons.calendar.CalendarUtils;
import org.olat.core.commons.persistence.DB;
import org.olat.core.id.Identity;
import org.olat.core.id.Organisation;
import org.olat.course.certificate.Certificate;
import org.olat.course.certificate.CertificateStatus;
import org.olat.course.certificate.CertificateTemplate;
import org.olat.course.certificate.CertificatesManager;
import org.olat.course.certificate.manager.CertificatesDAO;
import org.olat.course.certificate.manager.RepositoryEntryCertificateConfigurationDAOTest;
import org.olat.course.certificate.model.CertificateConfig;
import org.olat.course.certificate.model.CertificateImpl;
import org.olat.course.certificate.model.CertificateInfos;
import org.olat.modules.assessment.AssessmentEntry;
import org.olat.modules.certificationprogram.CertificationProgram;
import org.olat.modules.certificationprogram.CertificationProgramStatusEnum;
import org.olat.modules.certificationprogram.CertificationProgramToCurriculumElement;
import org.olat.modules.certificationprogram.CertificationRoles;
import org.olat.modules.certificationprogram.RecertificationMode;
import org.olat.modules.certificationprogram.model.CertificationProgramActiveMemberStatistics;
import org.olat.modules.certificationprogram.model.CertificationProgramWithStatistics;
import org.olat.modules.certificationprogram.ui.component.DurationType;
import org.olat.modules.creditpoint.CreditPointService;
import org.olat.modules.creditpoint.CreditPointSystem;
import org.olat.modules.creditpoint.CreditPointTransactionType;
import org.olat.modules.creditpoint.CreditPointWallet;
import org.olat.modules.curriculum.Curriculum;
import org.olat.modules.curriculum.CurriculumCalendars;
import org.olat.modules.curriculum.CurriculumElement;
import org.olat.modules.curriculum.CurriculumElementStatus;
import org.olat.modules.curriculum.CurriculumLearningProgress;
import org.olat.modules.curriculum.CurriculumLectures;
import org.olat.modules.curriculum.CurriculumRoles;
import org.olat.modules.curriculum.CurriculumService;
import org.olat.modules.curriculum.manager.CurriculumDAO;
import org.olat.modules.curriculum.manager.CurriculumElementDAO;
import org.olat.repository.RepositoryEntry;
import org.olat.repository.RepositoryEntryStatusEnum;
import org.olat.test.JunitTestHelper;
import org.olat.test.OlatTestCase;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 
 * Initial date: 25 août 2025<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 *
 */
public class CertificationProgramDAOTest extends OlatTestCase {
	
	@Autowired
	private DB dbInstance;
	@Autowired
	private GroupDAO groupDao;
	@Autowired
	private CurriculumDAO curriculumDao;
	@Autowired
	private CertificatesDAO certificatesDao;
	@Autowired
	private CurriculumService curriculumService;
	@Autowired
	private CreditPointService creditPointService;
	@Autowired
	private OrganisationService organisationService;
	@Autowired
	private CertificatesManager certificatesManager;
	@Autowired
	private CurriculumElementDAO curriculumElementDao;
	@Autowired
	private CertificationProgramDAO certificationProgramDao;
	@Autowired
	private CertificationProgramToOrganisationDAO certificationProgramToOrganisationDao;
	@Autowired
	private CertificationProgramToCurriculumElementDAO certificationProgramToCurriculumElementDao;
	
	private static Organisation defaultUnitTestOrganisation;
	
	@Before
	public void initDefaultUnitTestOrganisation() {
		if(defaultUnitTestOrganisation == null) {
			defaultUnitTestOrganisation = organisationService
					.createOrganisation("Certification-prog-service-unit-test", "Certification-prog-service-unit-test", "", null, null, JunitTestHelper.getDefaultActor());
		}
	}
	
	@Test
	public void createCertificationProgram() {
		String programIdentifier = "Program 1";
		String programName = "OpenOlat certification 1";
		
		CertificationProgram program = certificationProgramDao.createCertificationProgram(programIdentifier, programName);
		dbInstance.commitAndCloseSession();
		Assert.assertNotNull(program);
		Assert.assertNotNull(program.getKey());
		Assert.assertNotNull(program.getCreationDate());
		Assert.assertEquals(programIdentifier, program.getIdentifier());
		Assert.assertEquals(programName, program.getDisplayName());
	}
	
	@Test
	public void loadCertificationProgram() {
		String programIdentifier = "Program 2";
		String programName = "OpenOlat certification 2";
		
		CertificationProgram program = certificationProgramDao.createCertificationProgram(programIdentifier, programName);
		dbInstance.commitAndCloseSession();
		
		CertificationProgram loadedProgram = certificationProgramDao.loadCertificationProgram(program.getKey());
		
		Assert.assertNotNull(loadedProgram);
		Assert.assertNotNull(loadedProgram.getKey());
		Assert.assertNotNull(loadedProgram.getCreationDate());
		Assert.assertEquals(program, loadedProgram);
		Assert.assertEquals(programIdentifier, loadedProgram.getIdentifier());
		Assert.assertEquals(programName, loadedProgram.getDisplayName());
	}
	
	@Test
	public void loadCertificationPrograms() {
		String programIdentifier = "Program 3";
		String programName = "OpenOlat certification 3";
		
		CertificationProgram program = certificationProgramDao.createCertificationProgram(programIdentifier, programName);
		dbInstance.commitAndCloseSession();
		
		List<CertificationProgram> programs = certificationProgramDao.loadCertificationPrograms();
		Assertions.assertThat(programs)
			.hasSizeGreaterThanOrEqualTo(1)
			.contains(program);
	}
	
	@Test
	public void loadCertificationProgramsByOrganisation() {
		String programIdentifier = "PO - 10";
		String programName = "OpenOlat certification 10 (organisation)";
		
		Identity owner = JunitTestHelper.createAndPersistIdentityAsRndUser("cp-1-owner");
		CertificationProgram program = certificationProgramDao.createCertificationProgram(programIdentifier, programName);
		certificationProgramToOrganisationDao.createRelation(program, defaultUnitTestOrganisation);
		groupDao.addMembershipOneWay(program.getGroup(), owner, CertificationRoles.programowner.name());
		dbInstance.commitAndCloseSession();
		
		List<CertificationProgram> programs = certificationProgramDao.loadCertificationPrograms(defaultUnitTestOrganisation, owner);
		Assertions.assertThat(programs)
			.hasSizeGreaterThanOrEqualTo(1)
			.contains(program);
	}
	
	@Test
	public void loadCertificationProgramsByOrganisationNoPermissions() {
		String programIdentifier = "PO - 10n";
		String programName = "OpenOlat certification 10n (organisation)";
		
		Identity notowner = JunitTestHelper.createAndPersistIdentityAsRndUser("cp-2-not-owner");
		CertificationProgram program = certificationProgramDao.createCertificationProgram(programIdentifier, programName);
		certificationProgramToOrganisationDao.createRelation(program, defaultUnitTestOrganisation);
		dbInstance.commitAndCloseSession();
		
		List<CertificationProgram> programs = certificationProgramDao.loadCertificationPrograms(defaultUnitTestOrganisation, notowner);
		Assertions.assertThat(programs)
			.isEmpty();
	}
	
	@Test
	public void updateSerialNumberCounter() {
		String programIdentifier = "C0 - 10n";
		String programName = "OpenOlat counter 10n";
		CertificationProgram program = certificationProgramDao.createCertificationProgram(programIdentifier, programName);
		program.setSerialNumberEnabled(true);
		program.setSerialNumberFormat("REF-{counter:5}");
		program.setSerialNumberStartNumber(10);
		program = certificationProgramDao.updateCertificationProgram(program);
		dbInstance.commitAndCloseSession();
		
		long firstValue = certificationProgramDao.updateSerialNumberCounter(program);
		dbInstance.commitAndCloseSession();
		
		long secondValue = certificationProgramDao.updateSerialNumberCounter(program);
		dbInstance.commitAndCloseSession();
		
		Assert.assertEquals(10l, firstValue);
		Assert.assertEquals(11l, secondValue);
	}
	
	/**
	 * Make sure the first value is 1
	 */
	@Test
	public void firstSerialNumberC() {
		String programIdentifier = "C1 - 1";
		String programName = "OpenOlat counter 1";
		CertificationProgram program = certificationProgramDao.createCertificationProgram(programIdentifier, programName);
		program.setSerialNumberEnabled(true);
		program.setSerialNumberFormat("REF-{counter:5}");
		program.setSerialNumberStartNumber(1);
		program = certificationProgramDao.updateCertificationProgram(program);
		dbInstance.commitAndCloseSession();
		
		long firstValue = certificationProgramDao.updateSerialNumberCounter(program);
		dbInstance.commitAndCloseSession();
		
		long secondValue = certificationProgramDao.updateSerialNumberCounter(program);
		dbInstance.commitAndCloseSession();
		
		Assert.assertEquals(1l, firstValue);
		Assert.assertEquals(2l, secondValue);
	}
	
	@Test
	public void isCertificationProgram() {
		Identity actor = JunitTestHelper.getDefaultActor();
		Curriculum curriculum = curriculumDao.createAndPersist("Cur-for-program-1", "Curriculum for element", "Curriculum", false, null, null);
		CurriculumElement element = curriculumElementDao.createCurriculumElement("Element-1", "1. Element of the prgram",
				CurriculumElementStatus.active, new Date(), new Date(), null, null, CurriculumCalendars.disabled,
				CurriculumLectures.disabled, CurriculumLearningProgress.disabled, curriculum);
		CertificationProgram program = certificationProgramDao.createCertificationProgram("program-to-curriculum-1", "Program to curriculum");
		CertificationProgramToCurriculumElement relation = certificationProgramToCurriculumElementDao.createRelation(program, element);
		RepositoryEntry entry = JunitTestHelper.createRandomRepositoryEntry(actor);
		curriculumService.addRepositoryEntry(element, entry, true);
		dbInstance.commitAndCloseSession();
		Assert.assertNotNull(element);
		Assert.assertNotNull(program);
		Assert.assertNotNull(relation);
		Assert.assertNotNull(entry);
		
		boolean certificationEnabled = certificationProgramDao.isCertificationProgram(entry);
		Assert.assertTrue(certificationEnabled);
	}
	
	@Test
	public void getCertificationPrograms() {
		Identity actor = JunitTestHelper.getDefaultActor();
		Curriculum curriculum = curriculumDao.createAndPersist("Cur-for-program-2", "Curriculum for element", "Curriculum", false, null, null);
		CurriculumElement element = curriculumElementDao.createCurriculumElement("Element-2", "2. Element of the program",
				CurriculumElementStatus.active, new Date(), new Date(), null, null, CurriculumCalendars.disabled,
				CurriculumLectures.disabled, CurriculumLearningProgress.disabled, curriculum);
		CertificationProgram program = certificationProgramDao.createCertificationProgram("program-to-curriculum-2", "Program to curriculum");
		CertificationProgramToCurriculumElement relation = certificationProgramToCurriculumElementDao.createRelation(program, element);
		RepositoryEntry entry = JunitTestHelper.createRandomRepositoryEntry(actor);
		curriculumService.addRepositoryEntry(element, entry, true);
		dbInstance.commitAndCloseSession();
		Assert.assertNotNull(element);
		Assert.assertNotNull(program);
		Assert.assertNotNull(relation);
		Assert.assertNotNull(entry);
		
		List<CertificationProgram> programs = certificationProgramDao.getCertificationPrograms(entry);
		Assertions.assertThat(programs)
			.hasSize(1)
			.contains(program);
	}
	
	@Test
	public void getAssessmentEntries() {
		Identity actor = JunitTestHelper.getDefaultActor();
		Identity participant = JunitTestHelper.createAndPersistIdentityAsRndUser("prog-participant-1");
		
		URL courseUrl = JunitTestHelper.class.getResource("file_resources/course_with_assessment.zip");
		RepositoryEntry entry = JunitTestHelper.deployCourse(actor, "QTI 2.1 Course", courseUrl);
		dbInstance.commitAndCloseSession();
		
		Curriculum curriculum = curriculumDao.createAndPersist("Cur-for-program-3", "Curriculum for element", "Curriculum", false, null, null);
		CurriculumElement element = curriculumElementDao.createCurriculumElement("Element-3", "3. Element of the program",
				CurriculumElementStatus.active, new Date(), new Date(), null, null, CurriculumCalendars.disabled,
				CurriculumLectures.disabled, CurriculumLearningProgress.disabled, curriculum);
		CertificationProgram program = certificationProgramDao.createCertificationProgram("program-to-curriculum-3", "Program to curriculum");
		CertificationProgramToCurriculumElement relation = certificationProgramToCurriculumElementDao.createRelation(program, element);
		curriculumService.addRepositoryEntry(element, entry, true);
		curriculumService.addMember(element, participant, CurriculumRoles.participant, actor);
		dbInstance.commitAndCloseSession();
		Assert.assertNotNull(element);
		Assert.assertNotNull(program);
		Assert.assertNotNull(relation);
		Assert.assertNotNull(entry);
		// Wait event processing
		waitMessageAreConsumed();
		
		List<AssessmentEntry> entries = certificationProgramDao.getAssessmentEntries(program, participant,
				List.of(RepositoryEntryStatusEnum.coachPublishedToClosed()));
		Assertions.assertThat(entries)
			.hasSize(1);
	}
	
	@Test
	public void loadCertificationProgramsWithStatistics() {
		Identity owner = JunitTestHelper.getDefaultActor();
		Identity participant = JunitTestHelper.createAndPersistIdentityAsRndUser("prog-participant-4");
		
		URL courseUrl = JunitTestHelper.class.getResource("file_resources/course_with_assessment.zip");
		RepositoryEntry entry = JunitTestHelper.deployCourse(owner, "QTI 2.1 Course", courseUrl);
		dbInstance.commitAndCloseSession();
		
		Curriculum curriculum = curriculumDao.createAndPersist("Cur-for-program-4", "Curriculum for element", "Curriculum", false, null, null);
		CurriculumElement element = curriculumElementDao.createCurriculumElement("Element-4", "4. Element of the program",
				CurriculumElementStatus.active, new Date(), new Date(), null, null, CurriculumCalendars.disabled,
				CurriculumLectures.disabled, CurriculumLearningProgress.disabled, curriculum);
		CertificationProgram program = certificationProgramDao.createCertificationProgram("program-to-curriculum-4", "Program to curriculum");
		groupDao.addMembershipOneWay(program.getGroup(), owner, CertificationRoles.programowner.name());
		CertificationProgramToCurriculumElement relation = certificationProgramToCurriculumElementDao.createRelation(program, element);
		curriculumService.addRepositoryEntry(element, entry, true);
		curriculumService.addMember(element, participant, CurriculumRoles.participant, owner);
		dbInstance.commitAndCloseSession();
		Assert.assertNotNull(element);
		Assert.assertNotNull(program);
		Assert.assertNotNull(relation);
		Assert.assertNotNull(entry);
		// Wait event processing
		waitMessageAreConsumed();
		
		List<CertificationProgramWithStatistics> statisticsList = certificationProgramDao.loadCertificationProgramsWithStatistics(owner, new Date());
		Assertions.assertThat(statisticsList)
			.hasSizeGreaterThanOrEqualTo(1)
			.filteredOn(statistics -> program.equals(statistics.certificationProgram()))
			.hasSize(1);
	}
	
	@Test
	public void canViewCertificationProgramOwner() {
		Identity owner = JunitTestHelper.createAndPersistIdentityAsRndUser("cert-owner-1");
		Identity notOwner = JunitTestHelper.createAndPersistIdentityAsRndUser("cert-not-owner-2");
		
		CertificationProgram program = certificationProgramDao.createCertificationProgram("program-to-curriculum-4", "Program to curriculum");
		groupDao.addMembershipOneWay(program.getGroup(), owner, CertificationRoles.programowner.name());
		dbInstance.commitAndCloseSession();
		Assert.assertNotNull(program);
		
		boolean canView = certificationProgramDao.canViewCertificationProgram(program, owner);
		Assert.assertTrue(canView);
		
		boolean canNotView = certificationProgramDao.canViewCertificationProgram(program, notOwner);
		Assert.assertFalse(canNotView);
	}
	
	@Test
	public void canViewCertificationProgramManager() {
		Identity curriculumManager = JunitTestHelper.createAndPersistIdentityAsRndUser("cert-manager-1");
		Identity notManager = JunitTestHelper.createAndPersistIdentityAsRndUser("cert-not-manager-1");
		organisationService.addMember(defaultUnitTestOrganisation, curriculumManager,
				OrganisationRoles.curriculummanager, JunitTestHelper.getDefaultActor());
		organisationService.addMember(defaultUnitTestOrganisation, notManager,
				OrganisationRoles.qualitymanager, JunitTestHelper.getDefaultActor());
		
		CertificationProgram program = certificationProgramDao.createCertificationProgram("Manager or not - 10",
				"OpenOlat certification 10 (managed by)");
		certificationProgramToOrganisationDao.createRelation(program, defaultUnitTestOrganisation);
		dbInstance.commitAndCloseSession();
		
		boolean canView = certificationProgramDao.canViewCertificationProgram(program, curriculumManager);
		Assert.assertTrue(canView);
		
		boolean canNotView = certificationProgramDao.canViewCertificationProgram(program, notManager);
		Assert.assertFalse(canNotView);
	}
	
	@Test
	public void loadCertificationProgramsActiveMembersStatistics() {
		Identity participant = JunitTestHelper.createAndPersistIdentityAsRndUser("prog-participant-20");
		Identity expireSoon = JunitTestHelper.createAndPersistIdentityAsRndUser("prog-participant-21");
		Identity inRecertification = JunitTestHelper.createAndPersistIdentityAsRndUser("prog-participant-22");
		CertificationProgram program = certificationProgramDao.createCertificationProgram("program-to-curriculum-4", "Program to curriculum");
		program.setStatus(CertificationProgramStatusEnum.active);
		program.setValidityEnabled(true);
		program.setValidityTimelapse(7);
		program.setValidityTimelapseUnit(DurationType.day);
		

		Date now = new Date();
		generateCertificate(participant, program, now, 10, 17);
		generateCertificate(expireSoon, program, now, 5, 12);
		generateCertificate(inRecertification, program, now, -3, 4);
		
		dbInstance.commitAndCloseSession();
		
		List<CertificationProgramActiveMemberStatistics> statisticsList = certificationProgramDao.loadCertificationProgramsActiveMembersStatistics(program, new Date());
		Assertions.assertThat(statisticsList)
			.hasSize(1);
		
		CertificationProgramActiveMemberStatistics stats = statisticsList.get(0);
		Assert.assertEquals(2l, stats.certified());
		Assert.assertEquals(1l, stats.expiringSoon());
		Assert.assertEquals(1l, stats.inRecertification());
	}
	
	/**
	 * Test different cases at once
	 */
	@Test
	public void getEligibleForRecertificationsWithCreditPoints() {
		Identity actor = JunitTestHelper.getDefaultActor();
		Identity participant = JunitTestHelper.createAndPersistIdentityAsRndUser("prog-participant-4");
		Identity outOfProgramParticipant = JunitTestHelper.createAndPersistIdentityAsRndUser("prog-participant-5");
		Identity notParticipant = JunitTestHelper.createAndPersistIdentityAsRndUser("prog-participant-6");
		Identity poorParticipant = JunitTestHelper.createAndPersistIdentityAsRndUser("prog-participant-7");
		
		URL courseUrl = JunitTestHelper.class.getResource("file_resources/course_with_assessment.zip");
		RepositoryEntry entry = JunitTestHelper.deployCourse(actor, "QTI 2.1 Course", courseUrl);
		dbInstance.commitAndCloseSession();
		
		CreditPointSystem system = creditPointService.createCreditPointSystem("Unit test coins", "UT1", null, null, false, false);
		CreditPointWallet participantWallet = creditPointService.getOrCreateWallet(participant, system);
		creditPointService.createCreditPointTransaction(CreditPointTransactionType.deposit, new BigDecimal("30"), null, "Testing", participantWallet, actor, null, null, null, null, null);
		
		CreditPointWallet outOfProgramParticipantWallet = creditPointService.getOrCreateWallet(outOfProgramParticipant, system);
		creditPointService.createCreditPointTransaction(CreditPointTransactionType.deposit, new BigDecimal("30"), null, "Testing", outOfProgramParticipantWallet, actor, null, null, null, null, null);
		
		CreditPointWallet poorParticipantWallet = creditPointService.getOrCreateWallet(poorParticipant, system);
		creditPointService.createCreditPointTransaction(CreditPointTransactionType.deposit, new BigDecimal("5"), null, "Testing", poorParticipantWallet, actor, null, null, null, null, null);
		
		Curriculum curriculum = curriculumDao.createAndPersist("Cur-for-program-4", "Curriculum for element", "Curriculum", false, null, null);
		CurriculumElement element = curriculumElementDao.createCurriculumElement("Element-4", "4. Element of the program",
				CurriculumElementStatus.active, new Date(), new Date(), null, null, CurriculumCalendars.disabled,
				CurriculumLectures.disabled, CurriculumLearningProgress.disabled, curriculum);
		
		CertificationProgram program = certificationProgramDao.createCertificationProgram("program-to-curriculum-4", "Program to curriculum");
		program.setRecertificationMode(RecertificationMode.automatic);
		program.setStatus(CertificationProgramStatusEnum.active);
		program.setCreditPoints(new BigDecimal("20"));
		program.setCreditPointSystem(system);
		// Valid for 30 days
		program.setValidityEnabled(true);
		program.setValidityTimelapse(30);
		program.setValidityTimelapseUnit(DurationType.day);
		// Recertification with a 30 days window
		program.setRecertificationEnabled(true);
		program.setRecertificationWindowEnabled(true);
		program.setRecertificationWindow(30);
		program.setRecertificationWindowUnit(DurationType.day);
		program = certificationProgramDao.updateCertificationProgram(program);
		
		CertificationProgramToCurriculumElement relation = certificationProgramToCurriculumElementDao.createRelation(program, element);
		curriculumService.addRepositoryEntry(element, entry, true);
		curriculumService.addMember(element, participant, CurriculumRoles.participant, actor);
		curriculumService.addMember(element, poorParticipant, CurriculumRoles.participant, actor);
		curriculumService.addMember(element, outOfProgramParticipant, CurriculumRoles.participant, actor);
		dbInstance.commit();
		Assert.assertNotNull(relation);

		Date now = new Date();
		generateCertificate(participant, program, now, -5, 15);
		generateCertificate(outOfProgramParticipant, program, now, -60, -30);
		generateCertificate(notParticipant, program, now, -5, 15);
		generateCertificate(poorParticipant, program, now, -5, 15);
		
		dbInstance.commitAndCloseSession();

		
		List<Identity> eligibleIdentities = certificationProgramDao.getEligibleForRecertificationsWithCreditPoints(program, now);
		Assertions.assertThat(eligibleIdentities)
			.hasSize(1)
			.containsExactlyInAnyOrder(participant)
			.doesNotContain(outOfProgramParticipant, notParticipant, poorParticipant);
	}
	

	/**
	 * Test different cases at once in case there is not payment involved.
	 */
	@Test
	public void getEligibleForRecertifications() {
		Identity actor = JunitTestHelper.getDefaultActor();
		Identity participant = JunitTestHelper.createAndPersistIdentityAsRndUser("prog-participant-8");
		Identity outOfProgramParticipant = JunitTestHelper.createAndPersistIdentityAsRndUser("prog-participant-9");
		Identity notParticipant = JunitTestHelper.createAndPersistIdentityAsRndUser("prog-participant-10");
		
		URL courseUrl = JunitTestHelper.class.getResource("file_resources/course_with_assessment.zip");
		RepositoryEntry entry = JunitTestHelper.deployCourse(actor, "QTI 2.1 Course", courseUrl);
		dbInstance.commitAndCloseSession();
		
		Curriculum curriculum = curriculumDao.createAndPersist("Cur-for-program-5", "Curriculum for element", "Curriculum", false, null, null);
		CurriculumElement element = curriculumElementDao.createCurriculumElement("Element-5", "5. Element of the program",
				CurriculumElementStatus.active, new Date(), new Date(), null, null, CurriculumCalendars.disabled,
				CurriculumLectures.disabled, CurriculumLearningProgress.disabled, curriculum);
		
		CertificationProgram program = certificationProgramDao.createCertificationProgram("program-to-curriculum-5", "Program to curriculum");
		program.setRecertificationMode(RecertificationMode.automatic);
		program.setStatus(CertificationProgramStatusEnum.active);
		// Valid for 30 days
		program.setValidityEnabled(true);
		program.setValidityTimelapse(30);
		program.setValidityTimelapseUnit(DurationType.day);
		// Recertification with a 30 days window
		program.setRecertificationEnabled(true);
		program.setRecertificationWindowEnabled(true);
		program.setRecertificationWindow(30);
		program.setRecertificationWindowUnit(DurationType.day);
		program = certificationProgramDao.updateCertificationProgram(program);
		
		CertificationProgramToCurriculumElement relation = certificationProgramToCurriculumElementDao.createRelation(program, element);
		curriculumService.addRepositoryEntry(element, entry, true);
		curriculumService.addMember(element, participant, CurriculumRoles.participant, actor);
		curriculumService.addMember(element, outOfProgramParticipant, CurriculumRoles.participant, actor);
		dbInstance.commit();
		Assert.assertNotNull(relation);

		Date now = new Date();
		generateCertificate(participant, program, now, -5, 15);
		generateCertificate(outOfProgramParticipant, program, now, -60, -30);
		generateCertificate(notParticipant, program, now, -5, 15);
		
		List<Identity> eligibleIdentities = certificationProgramDao.getEligibleForRecertifications(program, now);
		Assertions.assertThat(eligibleIdentities)
			.hasSize(2)
			.containsExactlyInAnyOrder(participant, notParticipant)
			.doesNotContain(outOfProgramParticipant);
	}
	
	@Test
	public void loadCertificationProgramsWithIdentity() {
		Identity curriculumManager = JunitTestHelper.createAndPersistIdentityAsRndUser("prog-owner-20");
		Identity notManager = JunitTestHelper.createAndPersistIdentityAsRndUser("prog-notowner-21");
		CertificationProgram program = certificationProgramDao.createCertificationProgram("program-to-curriculum-6", "Program to curriculum");
		certificationProgramToOrganisationDao.createRelation(program, defaultUnitTestOrganisation);
		organisationService.addMember(defaultUnitTestOrganisation, curriculumManager,
				OrganisationRoles.curriculummanager, JunitTestHelper.getDefaultActor());
		dbInstance.commitAndCloseSession();
		
		// Manager
		List<CertificationProgram> programs = certificationProgramDao.loadCertificationPrograms(curriculumManager);
		Assertions.assertThat(programs)
			.hasSizeGreaterThanOrEqualTo(1)
			.contains(program);
		
		// Not manager
		List<CertificationProgram> noPrograms = certificationProgramDao.loadCertificationPrograms(notManager);
		Assert.assertTrue(noPrograms.isEmpty());
	}
	
	@Test
	public void isTemplateInUse() throws URISyntaxException {
		Identity identity = JunitTestHelper.createAndPersistIdentityAsRndUser("cer-0");
		URL templateUrl = RepositoryEntryCertificateConfigurationDAOTest.class.getResource("template.pdf");
		Assert.assertNotNull(templateUrl);
		File templateFile = new File(templateUrl.toURI());
		
		String certificateName = UUID.randomUUID().toString();
		CertificateTemplate template1 = certificatesManager.addTemplate(certificateName + "_1.pdf", templateFile, null, null, true, identity);
		CertificateTemplate template2 = certificatesManager.addTemplate(certificateName + "_2.pdf", templateFile, null, null, true, identity);
		
		CertificationProgram program = certificationProgramDao.createCertificationProgram("program-to-template-8", "Program to with template");
		program.setTemplate(template1);
		certificationProgramDao.updateCertificationProgram(program);
		dbInstance.commitAndCloseSession();
		
		boolean inUse = certificationProgramDao.isTemplateInUse(template1);
		Assert.assertTrue(inUse);
		boolean notInUse = certificationProgramDao.isTemplateInUse(template2);
		Assert.assertFalse(notInUse);
	}
	
	@Test
	public void isTemplateInUsePrintOnly() throws URISyntaxException {
		Identity identity = JunitTestHelper.createAndPersistIdentityAsRndUser("cer-0");
		URL templateUrl = RepositoryEntryCertificateConfigurationDAOTest.class.getResource("template.pdf");
		Assert.assertNotNull(templateUrl);
		File templateFile = new File(templateUrl.toURI());
		
		String certificateName = UUID.randomUUID().toString();
		CertificateTemplate template1 = certificatesManager.addTemplate(certificateName + "_1.pdf", templateFile, null, null, true, identity);
		CertificateTemplate template2 = certificatesManager.addTemplate(certificateName + "_2.pdf", templateFile, null, null, true, identity);
		
		CertificationProgram program = certificationProgramDao.createCertificationProgram("program-to-template-9", "Program to with template");
		program.setPrintTemplate(template1);
		certificationProgramDao.updateCertificationProgram(program);
		dbInstance.commitAndCloseSession();
		
		boolean inUse = certificationProgramDao.isTemplateInUse(template1);
		Assert.assertTrue(inUse);
		boolean notInUse = certificationProgramDao.isTemplateInUse(template2);
		Assert.assertFalse(notInUse);
	}
	
	private Certificate generateCertificate(Identity participant, CertificationProgram program, Date now, int nextRecertification, int window) {
		CertificateConfig config = CertificateConfig.builder().build();
		CertificateInfos certificateInfos = new CertificateInfos(participant, null, null, null, null, "", null);
		Certificate certificate = certificatesManager.generateCertificate(certificateInfos, program, null, config);
		
		triggerAndWaitCertificate(certificate.getKey());
		
		certificate = certificatesManager.getCertificateById(certificate.getKey());
		certificate.setNextRecertificationDate(CalendarUtils.endOfDay(DateUtils.addDays(now, nextRecertification)));
		((CertificateImpl)certificate).setRecertificationWindowDate(CalendarUtils.endOfDay(DateUtils.addDays(now, window)));
		certificate = certificatesDao.updateCertificate(certificate);
		dbInstance.commit();
		return certificate;
	}
	
	/**
	 * Wait that the certificate is generated, email sent, and flag last set.
	 * 
	 * @param certificateKey The primary key of the certificate
	 */
	private void triggerAndWaitCertificate(Long certificateKey) {
		certificatesManager.triggerGenerationJob();
		//wait until the certificate is created
		waitForCondition(new Callable<Boolean>() {
			@Override
			public Boolean call() throws Exception {
				Certificate reloadedCertificate = certificatesManager.getCertificateById(certificateKey);
				return CertificateStatus.ok.equals(reloadedCertificate.getStatus());
			}
		}, 30000);
	}
}
