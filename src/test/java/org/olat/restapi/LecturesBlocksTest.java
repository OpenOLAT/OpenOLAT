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
package org.olat.restapi;

import static org.olat.test.JunitTestHelper.random;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.UriBuilder;

import org.assertj.core.api.Assertions;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.olat.basesecurity.Group;
import org.olat.basesecurity.OrganisationService;
import org.olat.core.commons.persistence.DB;
import org.olat.core.id.Identity;
import org.olat.core.id.Organisation;
import org.olat.course.CourseFactory;
import org.olat.course.ICourse;
import org.olat.modules.bigbluebutton.BigBlueButtonManager;
import org.olat.modules.bigbluebutton.BigBlueButtonMeeting;
import org.olat.modules.bigbluebutton.BigBlueButtonMeetingTemplate;
import org.olat.modules.bigbluebutton.restapi.BigBlueButtonMeetingVO;
import org.olat.modules.curriculum.Curriculum;
import org.olat.modules.curriculum.CurriculumCalendars;
import org.olat.modules.curriculum.CurriculumElement;
import org.olat.modules.curriculum.CurriculumElementStatus;
import org.olat.modules.curriculum.CurriculumLearningProgress;
import org.olat.modules.curriculum.CurriculumLectures;
import org.olat.modules.curriculum.CurriculumService;
import org.olat.modules.lecture.LectureBlock;
import org.olat.modules.lecture.LectureBlockStatus;
import org.olat.modules.lecture.LectureBlockToTaxonomyLevel;
import org.olat.modules.lecture.LectureRollCallStatus;
import org.olat.modules.lecture.LectureService;
import org.olat.modules.lecture.RepositoryEntryLectureConfiguration;
import org.olat.modules.lecture.manager.LectureBlockToTaxonomyLevelDAO;
import org.olat.modules.lecture.model.LectureBlockRefImpl;
import org.olat.modules.lecture.restapi.LectureBlockVO;
import org.olat.modules.lecture.restapi.RepositoryEntryLectureConfigurationVO;
import org.olat.modules.taxonomy.Taxonomy;
import org.olat.modules.taxonomy.TaxonomyLevel;
import org.olat.modules.taxonomy.manager.TaxonomyDAO;
import org.olat.modules.taxonomy.manager.TaxonomyLevelDAO;
import org.olat.modules.taxonomy.restapi.TaxonomyLevelVO;
import org.olat.modules.teams.TeamsMeeting;
import org.olat.modules.teams.TeamsModule;
import org.olat.modules.teams.TeamsRecordingsPublishedRoles;
import org.olat.modules.teams.TeamsService;
import org.olat.modules.teams.restapi.TeamsMeetingVO;
import org.olat.repository.RepositoryEntry;
import org.olat.repository.RepositoryService;
import org.olat.test.JunitTestHelper;
import org.olat.test.JunitTestHelper.IdentityWithLogin;
import org.olat.test.OlatRestTestCase;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 
 * 
 * Initial date: 8 juin 2017<br>
 * @author srosse, stephane.rosse@frentix.com, http://www.frentix.com
 *
 */
public class LecturesBlocksTest extends OlatRestTestCase {
	
	@Autowired
	private DB dbInstance;
	@Autowired
	private TaxonomyDAO taxonomyDao;
	@Autowired
	private TaxonomyLevelDAO taxonomyLevelDao;
	@Autowired
	private LectureService lectureService;
	@Autowired
	private RepositoryService repositoryService;
	@Autowired
	private CurriculumService curriculumService;
	@Autowired
	private OrganisationService organisationService;
	@Autowired
	private BigBlueButtonManager bigBlueButtonManager;
	@Autowired
	private TeamsModule teamsModule;
	@Autowired
	private TeamsService teamsService;
	@Autowired
	private LectureBlockToTaxonomyLevelDAO lectureBlockToTaxonomyLevelDao;
	
	private static Identity author;
	private static Organisation defaultUnitTestOrganisation;
	private static IdentityWithLogin defaultUnitTestAdministrator;
	
	@Before
	public void initDefaultUnitTestOrganisation() {
		if(defaultUnitTestOrganisation == null) {
			defaultUnitTestOrganisation = organisationService
					.createOrganisation("Org-lectures-unit-test", "Org-lectures-unit-test", "", null, null, JunitTestHelper.getDefaultActor());
			author = JunitTestHelper.createAndPersistIdentityAsRndUser("lecture_author", defaultUnitTestOrganisation, null);
			defaultUnitTestAdministrator = JunitTestHelper
					.createAndPersistRndAdmin("Cur-Elem-Web", defaultUnitTestOrganisation);
		}
	}
	
	/**
	 * Get the list of lecture block through the course.
	 * 
	 * @throws IOException
	 * @throws URISyntaxException
	 */
	@Test
	public void getLecturesBlock_course()
	throws IOException, URISyntaxException, InterruptedException {
		RepositoryEntry courseEntry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		ICourse course = CourseFactory.loadCourse(courseEntry);
		RepositoryEntry entry = course.getCourseEnvironment().getCourseGroupManager().getCourseEntry();
		LectureBlock block = createLectureBlock(entry);
		dbInstance.commit();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		URI uri = UriBuilder.fromUri(getContextURI()).path("repo").path("courses")
				.path(course.getResourceableId().toString()).path("lectureblocks").build();
		HttpRequest method = conn.createGet(uri, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		
		Assert.assertEquals(200, response.statusCode());
		List<LectureBlockVO> voList = conn.parseList(response, LectureBlockVO.class);
		Assert.assertNotNull(voList);
		Assert.assertEquals(1, voList.size());
		LectureBlockVO blockVo = voList.get(0);
		Assert.assertEquals(block.getKey(), blockVo.getKey());
		Assert.assertEquals(entry.getKey(), blockVo.getRepoEntryKey());
		conn.close();
	}
	
	
	/**
	 * Get the list of lecture block with meetings
	 * 
	 * @throws IOException
	 * @throws URISyntaxException
	 */
	@Test
	public void getLectureBlockWithBigBlueButtonMeeting()
	throws IOException, URISyntaxException, InterruptedException {
		RepositoryEntry courseEntry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		ICourse course = CourseFactory.loadCourse(courseEntry);
		RepositoryEntry entry = course.getCourseEnvironment().getCourseGroupManager().getCourseEntry();
		LectureBlock block = createLectureBlock(entry);

		List<BigBlueButtonMeetingTemplate> templates = bigBlueButtonManager.getTemplates();
		BigBlueButtonMeetingTemplate template = templates.get(0);
		BigBlueButtonMeeting meeting = bigBlueButtonManager.createAndPersistMeeting("Big blue button 1", entry, null, null, author);
		meeting.setTemplate(template);
		block.setBBBMeeting(meeting);
		block = lectureService.save(block, null);

		dbInstance.commit();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		URI uri = UriBuilder.fromUri(getContextURI()).path("repo").path("courses")
				.path(course.getResourceableId().toString()).path("lectureblocks").build();
		HttpRequest method = conn.createGet(uri, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);

		Assert.assertEquals(200, response.statusCode());
		List<LectureBlockVO> voList = conn.parseList(response, LectureBlockVO.class);
		Assert.assertNotNull(voList);
		Assert.assertEquals(1, voList.size());
		LectureBlockVO blockVo = voList.get(0);
		Assert.assertEquals(block.getKey(), blockVo.getKey());
		Assert.assertEquals(entry.getKey(), blockVo.getRepoEntryKey());
		
		Long meetingKey = blockVo.getBigBlueButtonMeetingKey();
		Assert.assertEquals(meeting.getKey(), meetingKey);
		conn.close();
	}
	
	
	/**
	 * Get the meeting of a specific of lecture block
	 * 
	 * @throws IOException
	 * @throws URISyntaxException
	 */
	@Test
	public void getBigBlueButtonMeetingOfLectureBlock()
	throws IOException, URISyntaxException, InterruptedException {
		RepositoryEntry courseEntry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		ICourse course = CourseFactory.loadCourse(courseEntry);
		RepositoryEntry entry = course.getCourseEnvironment().getCourseGroupManager().getCourseEntry();
		LectureBlock block = createLectureBlock(entry);

		List<BigBlueButtonMeetingTemplate> templates = bigBlueButtonManager.getTemplates();
		BigBlueButtonMeetingTemplate template = templates.get(0);
		BigBlueButtonMeeting meeting = bigBlueButtonManager.createAndPersistMeeting("Big blue button 2", entry, null, null, author);
		meeting.setTemplate(template);
		block.setBBBMeeting(meeting);
		block = lectureService.save(block, null);
		meeting = block.getBBBMeeting();

		dbInstance.commit();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		URI uri = UriBuilder.fromUri(getContextURI()).path("repo").path("courses")
				.path(course.getResourceableId().toString()).path("lectureblocks").path(block.getKey().toString()).path("bigbluebuttonmeeting").build();
		HttpRequest method = conn.createGet(uri, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);

		Assert.assertEquals(200, response.statusCode());
		BigBlueButtonMeetingVO meetingVo = conn.parse(response, BigBlueButtonMeetingVO.class);
		Assert.assertNotNull(meetingVo);
		Assert.assertEquals(meeting.getKey(), meetingVo.getKey());
		conn.close();
	}
	
	/**
	 *  Get the list of lecture block through the repository entry.
	 *  
	 * @throws IOException
	 * @throws URISyntaxException
	 */
	@Test
	public void getLecturesBlock_repository()
	throws IOException, URISyntaxException, InterruptedException {
		RepositoryEntry courseEntry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		ICourse course = CourseFactory.loadCourse(courseEntry);
		RepositoryEntry entry = course.getCourseEnvironment().getCourseGroupManager().getCourseEntry();
		LectureBlock block = createLectureBlock(entry);
		dbInstance.commit();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		URI uri = UriBuilder.fromUri(getContextURI()).path("repo").path("entries")
				.path(entry.getKey().toString()).path("lectureblocks").build();
		HttpRequest method = conn.createGet(uri, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		
		Assert.assertEquals(200, response.statusCode());
		List<LectureBlockVO> voList = conn.parseList(response, LectureBlockVO.class);
		Assert.assertNotNull(voList);
		Assert.assertEquals(1, voList.size());
		LectureBlockVO blockVo = voList.get(0);
		Assert.assertEquals(block.getKey(), blockVo.getKey());
		Assert.assertEquals(entry.getKey(), blockVo.getRepoEntryKey());
		conn.close();
	}
	
	@Test
	public void putLecturesBlock_repository()
	throws IOException, URISyntaxException, InterruptedException {
		RepositoryEntry courseEntry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		ICourse course = CourseFactory.loadCourse(courseEntry);
		RepositoryEntry entry = course.getCourseEnvironment().getCourseGroupManager().getCourseEntry();
		dbInstance.commit();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		String externalId = UUID.randomUUID().toString();
		LectureBlockVO lectureBlockVo = new LectureBlockVO();
		lectureBlockVo.setTitle("New block");
		lectureBlockVo.setDescription("A little description");
		lectureBlockVo.setComment("A comment");
		lectureBlockVo.setLocation("The secret location");
		lectureBlockVo.setManagedFlagsString("all");
		lectureBlockVo.setPreparation("Lot of");
		lectureBlockVo.setPlannedLectures(4);
		lectureBlockVo.setExternalId(externalId);
		lectureBlockVo.setExternalRef("lot-of-0001");
		lectureBlockVo.setStartDate(new Date());
		lectureBlockVo.setEndDate(new Date());

		URI uri = UriBuilder.fromUri(getContextURI()).path("repo").path("entries")
				.path(entry.getKey().toString()).path("lectureblocks").build();
		HttpRequest method = conn.createPut(uri, lectureBlockVo, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		
		// check the response
		Assertions.assertThat(response.statusCode()).isIn(200, 201);

		LectureBlockVO blockVo = conn.parse(response, LectureBlockVO.class);
		Assert.assertNotNull(blockVo);
		Assert.assertEquals(entry.getKey(), blockVo.getRepoEntryKey());
		Assert.assertEquals("New block", blockVo.getTitle());
		Assert.assertEquals("A little description", blockVo.getDescription());
		Assert.assertEquals("A comment", blockVo.getComment());
		Assert.assertEquals("The secret location", blockVo.getLocation());
		Assert.assertEquals("all", blockVo.getManagedFlagsString());
		Assert.assertEquals(4, blockVo.getPlannedLectures());
		Assert.assertEquals(externalId, blockVo.getExternalId());
		Assert.assertEquals("lot-of-0001", blockVo.getExternalRef());
		Assert.assertNotNull(blockVo.getStartDate());
		Assert.assertNotNull(blockVo.getEndDate());
		
		// check the database
		LectureBlock dbBlock = lectureService.getLectureBlock(new LectureBlockRefImpl(blockVo.getKey()));
		Assert.assertNotNull(dbBlock);
		Assert.assertEquals("New block", dbBlock.getTitle());
		Assert.assertEquals("A little description", dbBlock.getDescription());
		Assert.assertEquals("A comment", dbBlock.getComment());
		Assert.assertEquals("The secret location", dbBlock.getLocation());
		Assert.assertEquals("all", dbBlock.getManagedFlagsString());
		Assert.assertEquals(4, dbBlock.getPlannedLecturesNumber());
		Assert.assertEquals(externalId, dbBlock.getExternalId());
		Assert.assertNotNull(dbBlock.getStartDate());
		Assert.assertNotNull(dbBlock.getEndDate());
		conn.close();
	}
	
	@Test
	public void putLecturesBlockInCourseWithBigBlueButtonMeeting()
	throws IOException, URISyntaxException, InterruptedException {
		RepositoryEntry courseEntry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		ICourse course = CourseFactory.loadCourse(courseEntry);
		RepositoryEntry entry = course.getCourseEnvironment().getCourseGroupManager().getCourseEntry();
		
		BigBlueButtonMeetingTemplate template = bigBlueButtonManager.createAndPersistTemplate("Lectures-" + random());
		dbInstance.commit();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		String externalId = UUID.randomUUID().toString();
		LectureBlockVO lectureBlockVo = new LectureBlockVO();
		lectureBlockVo.setTitle("New block");
		lectureBlockVo.setDescription("A little description");
		lectureBlockVo.setPlannedLectures(4);
		lectureBlockVo.setExternalId(externalId);
		lectureBlockVo.setExternalRef("lot-of-0001");
		lectureBlockVo.setStartDate(new Date());
		lectureBlockVo.setEndDate(new Date());
		
		URI uri = UriBuilder.fromUri(getContextURI()).path("repo").path("entries")
				.path(entry.getKey().toString()).path("lectureblocks").build();
		HttpRequest method = conn.createPut(uri, lectureBlockVo, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		// check the response
		Assertions.assertThat(response.statusCode()).isIn(200, 201);
		// Check the lecture block
		LectureBlockVO blockVo = conn.parse(response, LectureBlockVO.class);
		
		// Set an online meeting
		BigBlueButtonMeetingVO meetingVo = new BigBlueButtonMeetingVO();
		meetingVo.setName("New block meeting");
		meetingVo.setLeadTime(15);
		meetingVo.setFollowupTime(20);
		meetingVo.setTemplateKey(template.getKey());
		
		URI meetingUri = UriBuilder.fromUri(getContextURI()).path("repo").path("entries")
				.path(entry.getKey().toString()).path("lectureblocks")
				.path(blockVo.getKey().toString()).path("bigbluebuttonmeeting").build();
		HttpRequest meetingMethod = conn.createPut(meetingUri, meetingVo, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> meetingResponse = conn.execute(meetingMethod);
		// check the response
		Assertions.assertThat(meetingResponse.statusCode()).isIn(200, 201);
		
		BigBlueButtonMeetingVO persistedMeetingVo = conn.parse(meetingResponse, BigBlueButtonMeetingVO.class);
		Assert.assertNotNull(persistedMeetingVo);
		Assert.assertNotNull(persistedMeetingVo.getKey());
		Assert.assertNotNull(persistedMeetingVo.getStartDate());
		Assert.assertNotNull(persistedMeetingVo.getEndDate());
		Assert.assertEquals(15, persistedMeetingVo.getLeadTime());
		Assert.assertEquals(20, persistedMeetingVo.getFollowupTime());
		conn.close();
	}
	
	
	/**
	 * Get the list of lecture block with meetings
	 * 
	 * @throws IOException
	 * @throws URISyntaxException
	 */
	@Test
	public void deleteBigBlueButtonMeetingInLectureBlock()
	throws IOException, URISyntaxException, InterruptedException {
		RepositoryEntry courseEntry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		ICourse course = CourseFactory.loadCourse(courseEntry);
		RepositoryEntry entry = course.getCourseEnvironment().getCourseGroupManager().getCourseEntry();
		LectureBlock block = createLectureBlock(entry);

		List<BigBlueButtonMeetingTemplate> templates = bigBlueButtonManager.getTemplates();
		BigBlueButtonMeetingTemplate template = templates.get(0);
		BigBlueButtonMeeting meeting = bigBlueButtonManager.createAndPersistMeeting("Big blue button 1", entry, null, null, author);
		meeting.setTemplate(template);
		block.setBBBMeeting(meeting);
		block = lectureService.save(block, null);
		dbInstance.commitAndCloseSession();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		URI uri = UriBuilder.fromUri(getContextURI()).path("repo").path("courses")
				.path(course.getResourceableId().toString()).path("lectureblocks")
				.path(block.getKey().toString()).path("bigbluebuttonmeeting").build();
		HttpRequest method = conn.createDelete(uri, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		Assert.assertEquals(200, response.statusCode());
		RestConnection.consume(response);
		
		LectureBlock reloadedBlock = lectureService.getLectureBlock(new LectureBlockRefImpl(block.getKey()));
		Assert.assertNull(reloadedBlock.getBBBMeeting());
		conn.close();
	}
	
	/**
	 * Check that the done and autoclosed status are set.
	 * 
	 * @throws IOException
	 * @throws URISyntaxException
	 */
	@Test
	public void putLecturesBlock_autoclosed()
	throws IOException, URISyntaxException, InterruptedException {
		RepositoryEntry courseEntry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		ICourse course = CourseFactory.loadCourse(courseEntry);
		RepositoryEntry entry = course.getCourseEnvironment().getCourseGroupManager().getCourseEntry();
		dbInstance.commit();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		String externalId = UUID.randomUUID().toString();
		LectureBlockVO lectureBlockVo = new LectureBlockVO();
		lectureBlockVo.setTitle("A block to close");
		lectureBlockVo.setDescription("A description");
		lectureBlockVo.setManagedFlagsString("all");
		lectureBlockVo.setPlannedLectures(4);
		lectureBlockVo.setExternalId(externalId);
		lectureBlockVo.setStartDate(new Date());
		lectureBlockVo.setEndDate(new Date());
		lectureBlockVo.setStatus("done");
		lectureBlockVo.setRollCallStatus("autoclosed");

		URI uri = UriBuilder.fromUri(getContextURI()).path("repo").path("entries")
				.path(entry.getKey().toString()).path("lectureblocks").build();
		HttpRequest method = conn.createPut(uri, lectureBlockVo, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		
		// check the response
		Assertions.assertThat(response.statusCode()).isIn(200, 201);

		LectureBlockVO blockVo = conn.parse(response, LectureBlockVO.class);
		Assert.assertNotNull(blockVo);
		
		// check the database
		LectureBlock dbBlock = lectureService.getLectureBlock(new LectureBlockRefImpl(blockVo.getKey()));
		Assert.assertNotNull(dbBlock);
		Assert.assertEquals("A block to close", dbBlock.getTitle());
		Assert.assertEquals("A description", dbBlock.getDescription());
		Assert.assertEquals("all", dbBlock.getManagedFlagsString());
		Assert.assertEquals(4, dbBlock.getPlannedLecturesNumber());
		Assert.assertEquals(externalId, dbBlock.getExternalId());
		Assert.assertNotNull(dbBlock.getStartDate());
		Assert.assertNotNull(dbBlock.getEndDate());
		Assert.assertEquals(LectureBlockStatus.done, dbBlock.getStatus());
		Assert.assertEquals(LectureRollCallStatus.autoclosed, dbBlock.getRollCallStatus());
		conn.close();
	}
	
	@Test
	public void getLecturesBlockConfiguration()
	throws IOException, URISyntaxException, InterruptedException {
		RepositoryEntry courseEntry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		ICourse course = CourseFactory.loadCourse(courseEntry);
		RepositoryEntry entry = course.getCourseEnvironment().getCourseGroupManager().getCourseEntry();
		dbInstance.commit();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);
		
		URI uri = UriBuilder.fromUri(getContextURI()).path("repo").path("entries")
				.path(entry.getKey().toString()).path("lectureblocks").path("configuration").build();
		HttpRequest method = conn.createGet(uri, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		
		Assert.assertEquals(200, response.statusCode());
		RepositoryEntryLectureConfigurationVO configVo = conn.parse(response, RepositoryEntryLectureConfigurationVO.class);
		Assert.assertNotNull(configVo);
		conn.close();
	}
	
	/**
	 * @throws IOException
	 * @throws URISyntaxException
	 * @throws InterruptedException 
	 */
	@Test
	public void putLecturesBlockWithMeetingAndRecordingUrls()
	throws IOException, URISyntaxException, InterruptedException {
		RepositoryEntry courseEntry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		ICourse course = CourseFactory.loadCourse(courseEntry);
		RepositoryEntry entry = course.getCourseEnvironment().getCourseGroupManager().getCourseEntry();
		dbInstance.commit();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		String externalId = UUID.randomUUID().toString();
		LectureBlockVO lectureBlockVo = new LectureBlockVO();
		lectureBlockVo.setTitle("A block to close");
		lectureBlockVo.setDescription("A description");
		lectureBlockVo.setManagedFlagsString("all");
		lectureBlockVo.setPlannedLectures(4);
		lectureBlockVo.setExternalId(externalId);
		lectureBlockVo.setStartDate(new Date());
		lectureBlockVo.setEndDate(new Date());
		lectureBlockVo.setMeetingTitle("A meeting");
		lectureBlockVo.setMeetingUrl("https://www.openolat.com/meeting.mp4");
		lectureBlockVo.setRecordingUrl("https://www.openolat.com/recording.mp4");

		URI uri = UriBuilder.fromUri(getContextURI()).path("repo").path("entries")
				.path(entry.getKey().toString()).path("lectureblocks").build();
		HttpRequest method = conn.createPut(uri, lectureBlockVo, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		
		// check the response
		Assertions.assertThat(response.statusCode()).isIn(200, 201);

		LectureBlockVO blockVo = conn.parse(response, LectureBlockVO.class);
		Assert.assertNotNull(blockVo);
		
		// check the database
		LectureBlock dbBlock = lectureService.getLectureBlock(new LectureBlockRefImpl(blockVo.getKey()));
		Assert.assertNotNull(dbBlock);
		Assert.assertEquals("A block to close", dbBlock.getTitle());
		Assert.assertEquals("A description", dbBlock.getDescription());
		Assert.assertEquals("all", dbBlock.getManagedFlagsString());
		Assert.assertEquals(4, dbBlock.getPlannedLecturesNumber());
		Assert.assertEquals(externalId, dbBlock.getExternalId());
		Assert.assertNotNull(dbBlock.getStartDate());
		Assert.assertNotNull(dbBlock.getEndDate());
		Assert.assertEquals("A meeting", dbBlock.getMeetingTitle());
		Assert.assertEquals("https://www.openolat.com/meeting.mp4", dbBlock.getMeetingUrl());
		Assert.assertEquals("https://www.openolat.com/recording.mp4", dbBlock.getRecordingUrl());
		conn.close();
	}
	
	@Test
	public void updateLecturesBlockConfiguration()
	throws IOException, URISyntaxException, InterruptedException {
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		dbInstance.commit();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);
		
		RepositoryEntryLectureConfigurationVO configVo = new RepositoryEntryLectureConfigurationVO();
		configVo.setLectureEnabled(Boolean.TRUE);
		configVo.setCalculateAttendanceRate(Boolean.TRUE);
		configVo.setOverrideModuleDefault(Boolean.TRUE);
		configVo.setCourseCalendarSyncEnabled(Boolean.TRUE);
		configVo.setRequiredAttendanceRate(34.0d);
		configVo.setRollCallEnabled(Boolean.TRUE);
		configVo.setTeacherCalendarSyncEnabled(Boolean.TRUE);
		
		URI uri = UriBuilder.fromUri(getContextURI()).path("repo").path("entries")
				.path(entry.getKey().toString()).path("lectureblocks").path("configuration").build();
		HttpRequest method = conn.createPost(uri, configVo, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);

		// check the response
		Assert.assertEquals(200, response.statusCode());
		RepositoryEntryLectureConfigurationVO updateConfigVo = conn.parse(response, RepositoryEntryLectureConfigurationVO.class);
		Assert.assertNotNull(updateConfigVo);
		Assert.assertEquals(Boolean.TRUE, updateConfigVo.getLectureEnabled());
		Assert.assertEquals(Boolean.TRUE, updateConfigVo.getCalculateAttendanceRate());
		Assert.assertEquals(Boolean.TRUE, updateConfigVo.getOverrideModuleDefault());
		Assert.assertEquals(Boolean.TRUE, updateConfigVo.getCourseCalendarSyncEnabled());
		Assert.assertEquals(34.0d, updateConfigVo.getRequiredAttendanceRate(), 0000.1);
		Assert.assertEquals(Boolean.TRUE, updateConfigVo.getRollCallEnabled());
		Assert.assertEquals(Boolean.TRUE, updateConfigVo.getTeacherCalendarSyncEnabled());
		
		// check the database
		RepositoryEntryLectureConfiguration dbConfig = lectureService.getRepositoryEntryLectureConfiguration(entry);
		Assert.assertNotNull(dbConfig);
		Assert.assertTrue(dbConfig.isLectureEnabled());
		Assert.assertEquals(Boolean.TRUE, dbConfig.getCalculateAttendanceRate());
		Assert.assertTrue(dbConfig.isOverrideModuleDefault());
		Assert.assertEquals(Boolean.TRUE, dbConfig.getCourseCalendarSyncEnabled());
		Assert.assertEquals(34.0d, dbConfig.getRequiredAttendanceRate(), 0000.1);
		Assert.assertEquals(Boolean.TRUE, dbConfig.getRollCallEnabled());
		Assert.assertEquals(Boolean.TRUE, dbConfig.getTeacherCalendarSyncEnabled());
		conn.close();
	}
	
	@Test
	public void getLectureBlock()
	throws IOException, URISyntaxException, InterruptedException {
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		LectureBlock block = createLectureBlock(entry);
		dbInstance.commit();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		URI uri = UriBuilder.fromUri(getContextURI()).path("repo").path("entries")
				.path(entry.getKey().toString())
				.path("lectureblocks").path(block.getKey().toString()).build();
		HttpRequest method = conn.createGet(uri, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		
		// check the response
		Assert.assertEquals(200, response.statusCode());
		LectureBlockVO blockVo = conn.parse(response, LectureBlockVO.class);
		Assert.assertNotNull(blockVo);
		Assert.assertEquals(block.getKey(), blockVo.getKey());
		Assert.assertEquals(entry.getKey(), blockVo.getRepoEntryKey());
		conn.close();
	}
	
	@Test
	public void deleteLectureBlock()
	throws IOException, URISyntaxException, InterruptedException {
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		LectureBlock block = createLectureBlock(entry);
		dbInstance.commit();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		URI uri = UriBuilder.fromUri(getContextURI()).path("repo").path("entries")
				.path(entry.getKey().toString())
				.path("lectureblocks").path(block.getKey().toString()).build();
		HttpRequest method = conn.createDelete(uri, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		
		// check the response
		Assert.assertEquals(200, response.statusCode());
		LectureBlock deletedBlock = lectureService.getLectureBlock(block);
		Assert.assertNull(deletedBlock);
		conn.close();
	}
	
	@Test
	public void addRepositoryEntryDefaultGroupToLectureBlock()
	throws IOException, URISyntaxException, InterruptedException {
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		LectureBlock block = createLectureBlock(entry);
		dbInstance.commit();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		URI uri = UriBuilder.fromUri(getContextURI()).path("repo").path("entries")
				.path(entry.getKey().toString())
				.path("lectureblocks").path(block.getKey().toString())
				.path("participants").path("repositoryentry").build();
		HttpRequest method = conn.createPut(uri, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		
		// check the response
		Assert.assertEquals(200, response.statusCode());
		RestConnection.consume(response);
		
		//check the database
		List<Group> groups = lectureService.getLectureBlockToGroups(block);
		Assert.assertNotNull(groups);
		Assert.assertEquals(1, groups.size());
		Group defGroup = repositoryService.getDefaultGroup(entry);
		Assert.assertEquals(defGroup, groups.get(0));
		conn.close();
	}
	
	/**
	 * Check if setting several times the group leads to problems.
	 * 
	 * @throws IOException
	 * @throws URISyntaxException
	 */
	@Test
	public void addRepositoryEntryDefaultGroupToLectureBlockMultipleTimes()
	throws IOException, URISyntaxException, InterruptedException {
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		LectureBlock block = createLectureBlock(entry);
		dbInstance.commit();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);
		
		URI uri = UriBuilder.fromUri(getContextURI()).path("repo").path("entries")
				.path(entry.getKey().toString())
				.path("lectureblocks").path(block.getKey().toString())
				.path("participants").path("repositoryentry").build();
		
		for(int i=0; i<5; i++) {
			HttpRequest method = conn.createPut(uri, MediaType.APPLICATION_JSON);
			HttpResponse<InputStream> response = conn.execute(method);
			// check the response
			Assert.assertEquals(200, response.statusCode());
			RestConnection.consume(response);
		}
		
		//check the database
		List<Group> groups = lectureService.getLectureBlockToGroups(block);
		Assert.assertNotNull(groups);
		Assert.assertEquals(1, groups.size());
		Group defGroup = repositoryService.getDefaultGroup(entry);
		Assert.assertEquals(defGroup, groups.get(0));
		conn.close();
	}
	
	@Test
	public void removeRepositoryEntryDefaultGroupToLectureBlock()
	throws IOException, URISyntaxException, InterruptedException {
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		LectureBlock block = createLectureBlock(entry);
		Group defGroup = repositoryService.getDefaultGroup(entry);
		lectureService.save(block, Collections.singletonList(defGroup));
		dbInstance.commit();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		URI uri = UriBuilder.fromUri(getContextURI()).path("repo").path("entries")
				.path(entry.getKey().toString())
				.path("lectureblocks").path(block.getKey().toString())
				.path("participants").path("repositoryentry").build();
		HttpRequest method = conn.createDelete(uri, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		
		// check the response
		Assert.assertEquals(200, response.statusCode());
		RestConnection.consume(response);
		
		//check the database
		List<Group> groups = lectureService.getLectureBlockToGroups(block);
		Assert.assertNotNull(groups);
		Assert.assertEquals(0, groups.size());
		conn.close();
	}

	@Test
	public void syncRepositoryEntryCurriculumElementToLectureBlock()
	throws IOException, URISyntaxException, InterruptedException {
		// prepare a course with a curriculum element and a lecture block
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		LectureBlock block = createLectureBlock(entry);
		dbInstance.commit();
		
		Curriculum curriculum = curriculumService.createCurriculum("add-group", "Add group REST", "", false, null, defaultUnitTestOrganisation);
		CurriculumElement curriculumElement = curriculumService.createCurriculumElement("add-group",
				"Add element group", CurriculumElementStatus.active, null, null, null, null,
				CurriculumCalendars.disabled, CurriculumLectures.disabled, CurriculumLearningProgress.disabled,
				curriculum);
		curriculumService.addRepositoryEntry(curriculumElement, entry, true);
		dbInstance.commit();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		URI uri = UriBuilder.fromUri(getContextURI()).path("repo").path("entries")
				.path(entry.getKey().toString())
				.path("lectureblocks").path(block.getKey().toString())
				.path("participants").path("curriculum").build();
		HttpRequest method = conn.createPut(uri, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		
		// check the response
		Assert.assertEquals(200, response.statusCode());
		RestConnection.consume(response);
		
		//check the database
		List<Group> groups = lectureService.getLectureBlockToGroups(block);
		Assert.assertNotNull(groups);
		Assert.assertEquals(1, groups.size());
		Assert.assertTrue(groups.contains(curriculumElement.getGroup()));
		conn.close();
	}
	
	@Test
	public void syncRepositoryEntryCurriculumElementToLectureBlockAddRemove()
	throws IOException, URISyntaxException, InterruptedException {
		// prepare a course with a curriculum element and a lecture block
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		LectureBlock block = createLectureBlock(entry);
		dbInstance.commit();
		
		Curriculum curriculum = curriculumService.createCurriculum("add-groups", "Add groups REST", "", false, null, defaultUnitTestOrganisation);
		CurriculumElement curriculumElement1 = curriculumService.createCurriculumElement("add-group-1",
				"Add element group", CurriculumElementStatus.active, null, null, null, null,
				CurriculumCalendars.disabled, CurriculumLectures.disabled, CurriculumLearningProgress.disabled,
				curriculum);
		CurriculumElement curriculumElement2 = curriculumService.createCurriculumElement("add-group-2",
				"Add element group", CurriculumElementStatus.active, null, null, null, null,
				CurriculumCalendars.disabled, CurriculumLectures.disabled, CurriculumLearningProgress.disabled,
				curriculum);
		
		curriculumService.addRepositoryEntry(curriculumElement1, entry, true);
		curriculumService.addRepositoryEntry(curriculumElement2, entry, true);
		dbInstance.commit();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		URI uri = UriBuilder.fromUri(getContextURI()).path("repo").path("entries")
				.path(entry.getKey().toString())
				.path("lectureblocks").path(block.getKey().toString())
				.path("participants").path("curriculum").build();
		
		HttpRequest method = conn.createPut(uri, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		// check the response
		Assert.assertEquals(200, response.statusCode());
		RestConnection.consume(response);
		
		//check the database
		List<Group> groups = lectureService.getLectureBlockToGroups(block);
		Assert.assertNotNull(groups);
		Assert.assertEquals(2, groups.size());
		
		// remove a curriculum
		curriculumService.removeRepositoryEntry(curriculumElement2, entry);
		dbInstance.commit();
		
		method = conn.createPut(uri, MediaType.APPLICATION_JSON);
		response = conn.execute(method);
		// check the response
		Assert.assertEquals(200, response.statusCode());
		RestConnection.consume(response);
		
		List<Group> synchedGroups = lectureService.getLectureBlockToGroups(block);
		Assert.assertNotNull(synchedGroups);
		Assert.assertEquals(1, synchedGroups.size());
		Assert.assertEquals(curriculumElement1.getGroup(), synchedGroups.get(0));	
		conn.close();
	}
	
	@Test
	public void syncRepositoryEntryCurriculumElementToLectureBlockAddRemoveOtherGroups()
	throws IOException, URISyntaxException, InterruptedException {
		// prepare a course with a curriculum element and a lecture block
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		LectureBlock block = createLectureBlock(entry);
		dbInstance.commit();
		
		Curriculum curriculum = curriculumService.createCurriculum("add-groups-but-notall", "Add groups REST", "", false, null, defaultUnitTestOrganisation);
		CurriculumElement curriculumElement1 = curriculumService.createCurriculumElement("add-group-1",
				"Add element group", CurriculumElementStatus.active, null, null, null, null,
				CurriculumCalendars.disabled, CurriculumLectures.disabled, CurriculumLearningProgress.disabled,
				curriculum);
		CurriculumElement curriculumElement2 = curriculumService.createCurriculumElement("add-group-2",
				"Add element group", CurriculumElementStatus.active, null, null, null, null,
				CurriculumCalendars.disabled, CurriculumLectures.disabled, CurriculumLearningProgress.disabled,
				curriculum);
		CurriculumElement curriculumElement3 = curriculumService.createCurriculumElement("add-group-3",
				"Add element group", CurriculumElementStatus.active, null, null, null, null,
				CurriculumCalendars.disabled, CurriculumLectures.disabled, CurriculumLearningProgress.disabled,
				curriculum);
		
		curriculumService.addRepositoryEntry(curriculumElement1, entry, true);
		curriculumService.addRepositoryEntry(curriculumElement2, entry, true);
		curriculumService.addRepositoryEntry(curriculumElement3, entry, true);
		dbInstance.commit();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		// add curriculum elements groups
		URI cUri = UriBuilder.fromUri(getContextURI()).path("repo").path("entries")
				.path(entry.getKey().toString())
				.path("lectureblocks").path(block.getKey().toString())
				.path("participants").path("curriculum").build();
		
		HttpRequest cMethod = conn.createPut(cUri, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> cResponse = conn.execute(cMethod);
		// check the response
		Assert.assertEquals(200, cResponse.statusCode());
		RestConnection.consume(cResponse);
		
		// add repository entry default group
		URI rUri = UriBuilder.fromUri(getContextURI()).path("repo").path("entries")
				.path(entry.getKey().toString())
				.path("lectureblocks").path(block.getKey().toString())
				.path("participants").path("repositoryentry").build();
		
		HttpRequest rMethod = conn.createPut(rUri, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> rResponse = conn.execute(rMethod);
		// check the response
		Assert.assertEquals(200, rResponse.statusCode());
		RestConnection.consume(rResponse);
		
		//check the lecture block has 4 groups (3 from curriculum elements and 1 default from course)
		List<Group> groups = lectureService.getLectureBlockToGroups(block);
		Assert.assertNotNull(groups);
		Assert.assertEquals(4, groups.size());
		
		// remove a curriculum
		curriculumService.removeRepositoryEntry(curriculumElement2, entry);
		dbInstance.commit();
		
		// re-sync
		
		HttpRequest syncMethod = conn.createPut(cUri, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> syncResponse = conn.execute(syncMethod);
		// check the response
		Assert.assertEquals(200, syncResponse.statusCode());
		RestConnection.consume(syncResponse);
		
		List<Group> synchedGroups = lectureService.getLectureBlockToGroups(block);
		Assert.assertNotNull(synchedGroups);
		Assert.assertEquals(3, synchedGroups.size());
		Assert.assertTrue(synchedGroups.contains(curriculumElement1.getGroup()));
		Assert.assertFalse(synchedGroups.contains(curriculumElement2.getGroup()));
		Assert.assertTrue(synchedGroups.contains(curriculumElement3.getGroup()));
		
		Group defGroup = repositoryService.getDefaultGroup(entry);
		Assert.assertTrue(synchedGroups.contains(defGroup));
		conn.close();
	}
	
	@Test
	public void syncRepositoryEntryCurriculumElementToLectureBlockSeveralAdd()
	throws IOException, URISyntaxException, InterruptedException {
		// prepare a course with a curriculum element and a lecture block
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		LectureBlock block = createLectureBlock(entry);
		dbInstance.commit();
		
		Curriculum curriculum = curriculumService.createCurriculum("add-group-serveral", "Add several times group REST", "", false, null, defaultUnitTestOrganisation);
		CurriculumElement curriculumElement = curriculumService.createCurriculumElement("add-group",
				"Add several times element group", CurriculumElementStatus.active, null, null, null, null,
				CurriculumCalendars.disabled, CurriculumLectures.disabled, CurriculumLearningProgress.disabled,
				curriculum);
		curriculumService.addRepositoryEntry(curriculumElement, entry, true);
		dbInstance.commit();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		URI uri = UriBuilder.fromUri(getContextURI()).path("repo").path("entries")
				.path(entry.getKey().toString())
				.path("lectureblocks").path(block.getKey().toString())
				.path("participants").path("curriculum").build();
		
		for(int i=0; i<4; i++) {
			HttpRequest method = conn.createPut(uri, MediaType.APPLICATION_JSON);
			HttpResponse<InputStream> response = conn.execute(method);
			
			// check the response
			Assert.assertEquals(200, response.statusCode());
			RestConnection.consume(response);
		}
		
		//check the database
		List<Group> groups = lectureService.getLectureBlockToGroups(block);
		Assert.assertNotNull(groups);
		Assert.assertEquals(1, groups.size());
		Assert.assertTrue(groups.contains(curriculumElement.getGroup()));
		conn.close();
	}
	
	@Test
	public void removeRepositoryEntryCurriculumElementToLectureBlock()
	throws IOException, URISyntaxException, InterruptedException {
		// prepare a course with a curriculum element and a lecture block
		// the lecture block use already the curriculum element as source of participants
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		LectureBlock block = createLectureBlock(entry);
		dbInstance.commit();
		Curriculum curriculum = curriculumService.createCurriculum("rm-group", "Remove group REST", "", false, null, defaultUnitTestOrganisation);
		CurriculumElement curriculumElement = curriculumService.createCurriculumElement("rm-group",
				"Remove element group", CurriculumElementStatus.active, null, null, null, null,
				CurriculumCalendars.disabled, CurriculumLectures.disabled, CurriculumLearningProgress.disabled,
				curriculum);
		curriculumService.addRepositoryEntry(curriculumElement, entry, true);
		dbInstance.commit();
		lectureService.save(block, Collections.singletonList(curriculumElement.getGroup()));
		dbInstance.commit();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		URI uri = UriBuilder.fromUri(getContextURI()).path("repo").path("entries")
				.path(entry.getKey().toString())
				.path("lectureblocks").path(block.getKey().toString())
				.path("participants").path("curriculum").build();
		HttpRequest method = conn.createDelete(uri, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		
		// check the response
		Assert.assertEquals(200, response.statusCode());
		RestConnection.consume(response);
		
		//check the database
		List<Group> groups = lectureService.getLectureBlockToGroups(block);
		Assert.assertNotNull(groups);
		Assert.assertTrue(groups.isEmpty());
		conn.close();
	}

	@Test
	public void addTeacherToLectureBlock()
	throws IOException, URISyntaxException, InterruptedException {
		Identity teacher = JunitTestHelper.createAndPersistIdentityAsRndUser("teacher-1", defaultUnitTestOrganisation, null);
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		LectureBlock block = createLectureBlock(entry);
		dbInstance.commit();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		URI uri = UriBuilder.fromUri(getContextURI()).path("repo").path("entries")
				.path(entry.getKey().toString())
				.path("lectureblocks").path(block.getKey().toString())
				.path("teachers").path(teacher.getKey().toString()).build();
		HttpRequest method = conn.createPut(uri, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		// check the response
		Assert.assertEquals(200, response.statusCode());
		RestConnection.consume(response);
		
		//check the database
		List<Identity> teachers = lectureService.getTeachers(block);
		Assert.assertTrue(teachers.contains(teacher));
		conn.close();
	}
	
	@Test
	public void removeTeacherToLectureBlock()
	throws IOException, URISyntaxException, InterruptedException {
		Identity teacher1 = JunitTestHelper.createAndPersistIdentityAsRndUser("teacher-2", defaultUnitTestOrganisation, null);
		Identity teacher2 = JunitTestHelper.createAndPersistIdentityAsRndUser("teacher-3", defaultUnitTestOrganisation, null);
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		LectureBlock block = createLectureBlock(entry);
		dbInstance.commit();
		lectureService.addTeacher(block, teacher1);
		lectureService.addTeacher(block, teacher2);
		dbInstance.commit();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		URI uri = UriBuilder.fromUri(getContextURI()).path("repo").path("entries")
				.path(entry.getKey().toString())
				.path("lectureblocks").path(block.getKey().toString())
				.path("teachers").path(teacher1.getKey().toString()).build();
		HttpRequest method = conn.createDelete(uri, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		// check the response
		Assert.assertEquals(200, response.statusCode());
		RestConnection.consume(response);
		
		//check the database
		List<Identity> teachers = lectureService.getTeachers(block);
		Assert.assertEquals(1, teachers.size());
		Assert.assertFalse(teachers.contains(teacher1));
		Assert.assertTrue(teachers.contains(teacher2));
		conn.close();
	}
	
	/**
	 * Move a lecture block from one course to the other.
	 * 
	 * @throws IOException
	 * @throws URISyntaxException
	 */
	@Test
	public void moveLectureBlock()
	throws IOException, URISyntaxException, InterruptedException {
		RepositoryEntry entryOrigin = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		RepositoryEntry entryTarget = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		ICourse courseOrigin = CourseFactory.loadCourse(entryOrigin);
		entryOrigin = courseOrigin.getCourseEnvironment().getCourseGroupManager().getCourseEntry();
		LectureBlock block = createLectureBlock(entryOrigin);
		dbInstance.commit();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		URI uri = UriBuilder.fromUri(getContextURI()).path("repo").path("courses").path(courseOrigin.getResourceableId().toString())
				.path("lectureblocks").path(block.getKey().toString())
				.path("entry").path(entryTarget.getKey().toString()).build();
		HttpRequest method = conn.createPost(uri, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		Assert.assertEquals(200, response.statusCode());
		LectureBlockVO movedBlock = conn.parse(response, LectureBlockVO.class);
		Assert.assertNotNull(movedBlock);
		Assert.assertEquals(entryTarget.getKey(), movedBlock.getRepoEntryKey());
		
		// check lecture blocks of origin
		List<LectureBlock> originBlocks = lectureService.getLectureBlocks(entryOrigin);
		Assert.assertNotNull(originBlocks);
		Assert.assertTrue(originBlocks.isEmpty());
		
		// check lecture block of target
		List<LectureBlock> targetBlocks = lectureService.getLectureBlocks(entryTarget);
		Assert.assertNotNull(targetBlocks);
		Assert.assertEquals(1, targetBlocks.size());
		Assert.assertEquals(block.getKey(), targetBlocks.get(0).getKey());		
		conn.close();
	}
	
	@Test
	public void getTaxonomyLevels()
	throws IOException, URISyntaxException, InterruptedException {
		Identity teacher = JunitTestHelper.createAndPersistIdentityAsRndUser("teacher-2", defaultUnitTestOrganisation, null);
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		LectureBlock block = createLectureBlock(entry);
		dbInstance.commit();
		lectureService.addTeacher(block, teacher);
		
		Taxonomy taxonomy = taxonomyDao.createTaxonomy("ID-200", "Leveled taxonomy", null, null);
		TaxonomyLevel level = taxonomyLevelDao.createTaxonomyLevel("ID-Level-0", random(), "My first taxonomy level", "A basic level", null, null, null, null, taxonomy);
		lectureBlockToTaxonomyLevelDao.createRelation(block, level);
		dbInstance.commit();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		URI uri = UriBuilder.fromUri(getContextURI()).path("repo").path("entries")
				.path(entry.getKey().toString())
				.path("lectureblocks").path(block.getKey().toString())
				.path("taxonomy").path("levels").build();
		HttpRequest method = conn.createGet(uri, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		Assert.assertEquals(200, response.statusCode());
		List<TaxonomyLevelVO> levelVoes = conn.parseList(response, TaxonomyLevelVO.class);
		Assert.assertNotNull(levelVoes);
		Assert.assertEquals(1, levelVoes.size());
		conn.close();
	}
	
	@Test
	public void addTaxonomyLevels()
	throws IOException, URISyntaxException, InterruptedException {
		Identity teacher = JunitTestHelper.createAndPersistIdentityAsRndUser("teacher-2", defaultUnitTestOrganisation, null);
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		LectureBlock block = createLectureBlock(entry);
		dbInstance.commit();
		lectureService.addTeacher(block, teacher);
		
		Taxonomy taxonomy = taxonomyDao.createTaxonomy("ID-200", "Leveled taxonomy", null, null);
		TaxonomyLevel level = taxonomyLevelDao.createTaxonomyLevel("ID-Level-0", random(), "My first taxonomy level", "A basic level", null, null, null, null, taxonomy);
		dbInstance.commitAndCloseSession();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		URI uri = UriBuilder.fromUri(getContextURI()).path("repo").path("entries")
				.path(entry.getKey().toString())
				.path("lectureblocks").path(block.getKey().toString())
				.path("taxonomy").path("levels").path(level.getKey().toString()).build();
		HttpRequest method = conn.createPut(uri, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		Assert.assertEquals(200, response.statusCode());
		RestConnection.consume(response);
		
		LectureBlock reloadedBlock = lectureService.getLectureBlock(block);
		Set<LectureBlockToTaxonomyLevel> relationToLevels = reloadedBlock.getTaxonomyLevels();
		Assert.assertNotNull(relationToLevels);
		Assert.assertEquals(1, relationToLevels.size());
		LectureBlockToTaxonomyLevel relationToLevel = relationToLevels.iterator().next();
		Assert.assertEquals(level, relationToLevel.getTaxonomyLevel());
		conn.close();
	}
	
	@Test
	public void addTwiceTaxonomyLevels()
	throws IOException, URISyntaxException, InterruptedException {
		Identity teacher = JunitTestHelper.createAndPersistIdentityAsRndUser("teacher-2", defaultUnitTestOrganisation, null);
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		LectureBlock block = createLectureBlock(entry);
		dbInstance.commit();
		lectureService.addTeacher(block, teacher);
		
		Taxonomy taxonomy = taxonomyDao.createTaxonomy("ID-200", "Leveled taxonomy", null, null);
		TaxonomyLevel level = taxonomyLevelDao.createTaxonomyLevel("ID-Level-0", random(), "My first taxonomy level", "A basic level", null, null, null, null, taxonomy);
		lectureBlockToTaxonomyLevelDao.createRelation(block, level);
		dbInstance.commitAndCloseSession();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		URI uri = UriBuilder.fromUri(getContextURI()).path("repo").path("entries")
				.path(entry.getKey().toString())
				.path("lectureblocks").path(block.getKey().toString())
				.path("taxonomy").path("levels").path(level.getKey().toString()).build();
		HttpRequest method = conn.createPut(uri, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		Assert.assertEquals(304, response.statusCode());
		RestConnection.consume(response);
		
		LectureBlock reloadedBlock = lectureService.getLectureBlock(block);
		Set<LectureBlockToTaxonomyLevel> relationToLevels = reloadedBlock.getTaxonomyLevels();
		Assert.assertNotNull(relationToLevels);
		Assert.assertEquals(1, relationToLevels.size());
		LectureBlockToTaxonomyLevel relationToLevel = relationToLevels.iterator().next();
		Assert.assertEquals(level, relationToLevel.getTaxonomyLevel());
		conn.close();
	}
	
	@Test
	public void deleteTaxonomyLevel()
	throws IOException, URISyntaxException, InterruptedException {
		Identity teacher = JunitTestHelper.createAndPersistIdentityAsRndUser("teacher-2", defaultUnitTestOrganisation, null);
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		LectureBlock block = createLectureBlock(entry);
		dbInstance.commit();
		lectureService.addTeacher(block, teacher);
		
		Taxonomy taxonomy = taxonomyDao.createTaxonomy("ID-202", "Leveled taxonomy", null, null);
		TaxonomyLevel level1 = taxonomyLevelDao.createTaxonomyLevel("ID-Level-0", random(), "My first taxonomy level", "A basic level", null, null, null, null, taxonomy);
		TaxonomyLevel level2 = taxonomyLevelDao.createTaxonomyLevel("ID-Level-0", random(), "My first taxonomy level", "A basic level", null, null, null, null, taxonomy);
		lectureBlockToTaxonomyLevelDao.createRelation(block, level1);
		lectureBlockToTaxonomyLevelDao.createRelation(block, level2);
		dbInstance.commitAndCloseSession();
		
		// make sure we have something to delete
		List<TaxonomyLevel> levels = lectureBlockToTaxonomyLevelDao.getTaxonomyLevels(block);
		Assert.assertEquals(2, levels.size());
		dbInstance.commitAndCloseSession();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		URI uri = UriBuilder.fromUri(getContextURI()).path("repo").path("entries")
				.path(entry.getKey().toString())
				.path("lectureblocks").path(block.getKey().toString())
				.path("taxonomy").path("levels").path(level1.getKey().toString()).build();
		HttpRequest method = conn.createDelete(uri, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		Assert.assertEquals(200, response.statusCode());
		RestConnection.consume(response);
		
		// check that the right relation was deleted
		List<TaxonomyLevel> survivingLevels = lectureBlockToTaxonomyLevelDao.getTaxonomyLevels(block);
		Assert.assertEquals(1, survivingLevels.size());
		Assert.assertEquals(level2, survivingLevels.get(0));
		conn.close();
	}
	
	/**
	 * The lecture block signals its Teams meeting.
	 */
	@Test
	public void getLectureBlockWithTeamsMeeting()
	throws IOException, URISyntaxException, InterruptedException {
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		LectureBlock block = createLectureBlockWithTeamsMeeting(entry);
		TeamsMeeting meeting = block.getTeamsMeeting();
		dbInstance.commitAndCloseSession();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		URI uri = UriBuilder.fromUri(getContextURI()).path("repo").path("entries")
				.path(entry.getKey().toString()).path("lectureblocks").path(block.getKey().toString()).build();
		HttpRequest method = conn.createGet(uri, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);

		Assert.assertEquals(200, response.statusCode());
		LectureBlockVO blockVo = conn.parse(response, LectureBlockVO.class);
		Assert.assertEquals(block.getKey(), blockVo.getKey());
		Assert.assertEquals(meeting.getKey(), blockVo.getTeamsMeetingKey());
		Assert.assertNull(blockVo.getBigBlueButtonMeetingKey());
		conn.close();
	}
	
	/**
	 * Get the Teams meeting of a lecture block.
	 */
	@Test
	public void getTeamsMeetingOfLectureBlock()
	throws IOException, URISyntaxException, InterruptedException {
		RepositoryEntry courseEntry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		ICourse course = CourseFactory.loadCourse(courseEntry);
		LectureBlock block = createLectureBlockWithTeamsMeeting(courseEntry);
		TeamsMeeting meeting = block.getTeamsMeeting();
		dbInstance.commitAndCloseSession();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		URI uri = UriBuilder.fromUri(getContextURI()).path("repo").path("courses")
				.path(course.getResourceableId().toString()).path("lectureblocks")
				.path(block.getKey().toString()).path("teamsmeeting").build();
		HttpRequest method = conn.createGet(uri, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);

		Assert.assertEquals(200, response.statusCode());
		TeamsMeetingVO meetingVo = conn.parse(response, TeamsMeetingVO.class);
		Assert.assertNotNull(meetingVo);
		Assert.assertEquals(meeting.getKey(), meetingVo.getKey());
		Assert.assertEquals("Teams of lecture", meetingVo.getSubject());
		Assert.assertEquals(Boolean.TRUE, meetingVo.getRecord());
		Assert.assertEquals(Boolean.TRUE, meetingVo.getRecordAutoStart());
		Assert.assertEquals("coach", meetingVo.getRecordingsPublishing());
		conn.close();
	}
	
	/**
	 * Get the Teams meeting of a lecture block without one: 404.
	 */
	@Test
	public void getTeamsMeetingOfLectureBlockNotFound()
	throws IOException, URISyntaxException, InterruptedException {
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		LectureBlock block = createLectureBlock(entry);
		dbInstance.commitAndCloseSession();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		URI uri = getTeamsMeetingUri(entry, block);
		HttpRequest method = conn.createGet(uri, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		Assert.assertEquals(404, response.statusCode());
		RestConnection.consume(response);
		conn.close();
	}
	
	/**
	 * Create a Teams meeting with all settings.
	 */
	@Test
	public void putTeamsMeetingInLectureBlock()
	throws IOException, URISyntaxException, InterruptedException {
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		LectureBlock block = createLectureBlock(entry);
		dbInstance.commitAndCloseSession();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		TeamsMeetingVO meetingVo = new TeamsMeetingVO();
		meetingVo.setSubject("REST Teams meeting");
		meetingVo.setDescription("Online lesson");
		meetingVo.setMainPresenter("Prof. Teams");
		meetingVo.setLeadTime(10L);
		meetingVo.setFollowupTime(5L);
		meetingVo.setGuest(Boolean.TRUE);
		meetingVo.setAllowedPresenters("everyone");
		meetingVo.setParticipantsCanOpen(Boolean.FALSE);
		meetingVo.setRecord(Boolean.TRUE);
		meetingVo.setRecordAutoStart(Boolean.TRUE);
		meetingVo.setRecordingsPublishing("coach,participant");
		// Ignored, the dates of the lecture block are used
		meetingVo.setPermanent(Boolean.TRUE);
		meetingVo.setStartDate(new Date(0l));
		
		HttpRequest method = conn.createPut(getTeamsMeetingUri(entry, block), meetingVo, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		Assert.assertEquals(200, response.statusCode());
		
		TeamsMeetingVO savedVo = conn.parse(response, TeamsMeetingVO.class);
		Assert.assertNotNull(savedVo.getKey());
		Assert.assertEquals("REST Teams meeting", savedVo.getSubject());
		Assert.assertEquals(Long.valueOf(10L), savedVo.getLeadTime());
		Assert.assertEquals(Long.valueOf(5L), savedVo.getFollowupTime());
		Assert.assertEquals(Boolean.FALSE, savedVo.getPermanent());
		Assert.assertEquals(Boolean.TRUE, savedVo.getRecord());
		Assert.assertEquals(Boolean.TRUE, savedVo.getRecordAutoStart());
		Assert.assertEquals("coach,participant", savedVo.getRecordingsPublishing());
		
		// Check the database
		LectureBlock reloadedBlock = lectureService.getLectureBlock(new LectureBlockRefImpl(block.getKey()));
		Assert.assertNotNull(reloadedBlock.getTeamsMeeting());
		Assert.assertNull(reloadedBlock.getBBBMeeting());
		TeamsMeeting meeting = teamsService.getMeeting(reloadedBlock.getTeamsMeeting());
		Assert.assertEquals(savedVo.getKey(), meeting.getKey());
		Assert.assertEquals("REST Teams meeting", meeting.getSubject());
		Assert.assertEquals("Online lesson", meeting.getDescription());
		Assert.assertEquals("Prof. Teams", meeting.getMainPresenter());
		Assert.assertEquals("Everyone", meeting.getAllowedPresenters());
		Assert.assertTrue(meeting.isGuest());
		Assert.assertFalse(meeting.isParticipantsCanOpen());
		Assert.assertFalse(meeting.isPermanent());
		Assert.assertTrue(meeting.isRecord());
		Assert.assertTrue(meeting.isRecordAutoStart());
		Assertions.assertThat(meeting.getRecordingsPublishingEnum())
			.containsExactlyInAnyOrder(TeamsRecordingsPublishedRoles.coach, TeamsRecordingsPublishedRoles.participant);
		Assert.assertNull(meeting.getEntry());
		Assertions.assertThat(meeting.getStartDate()).isCloseTo(reloadedBlock.getStartDate(), 1000);
		Assertions.assertThat(meeting.getEndDate()).isCloseTo(reloadedBlock.getEndDate(), 1000);
		conn.close();
	}
	
	/**
	 * Update the Teams meeting, disable the recording.
	 */
	@Test
	public void postTeamsMeetingInLectureBlock()
	throws IOException, URISyntaxException, InterruptedException {
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		LectureBlock block = createLectureBlockWithTeamsMeeting(entry);
		TeamsMeeting meeting = block.getTeamsMeeting();
		dbInstance.commitAndCloseSession();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		TeamsMeetingVO meetingVo = new TeamsMeetingVO();
		meetingVo.setKey(meeting.getKey());
		meetingVo.setSubject("Updated Teams meeting");
		meetingVo.setLeadTime(15L);
		meetingVo.setRecord(Boolean.FALSE);
		meetingVo.setRecordAutoStart(Boolean.TRUE);
		
		HttpRequest method = conn.createPost(getTeamsMeetingUri(entry, block), meetingVo, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		Assert.assertEquals(200, response.statusCode());
		TeamsMeetingVO savedVo = conn.parse(response, TeamsMeetingVO.class);
		Assert.assertEquals(meeting.getKey(), savedVo.getKey());
		
		TeamsMeeting reloadedMeeting = teamsService.getMeeting(meeting);
		Assert.assertEquals("Updated Teams meeting", reloadedMeeting.getSubject());
		Assert.assertEquals(15L, reloadedMeeting.getLeadTime());
		Assert.assertFalse(reloadedMeeting.isRecord());
		Assert.assertFalse(reloadedMeeting.isRecordAutoStart());
		Assertions.assertThat(reloadedMeeting.getRecordingsPublishingEnum()).isEmpty();
		conn.close();
	}
	
	/**
	 * Update a Teams meeting with the key of another meeting: 409.
	 */
	@Test
	public void postTeamsMeetingInLectureBlockWrongKey()
	throws IOException, URISyntaxException, InterruptedException {
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		LectureBlock block = createLectureBlockWithTeamsMeeting(entry);
		LectureBlock otherBlock = createLectureBlockWithTeamsMeeting(entry);
		dbInstance.commitAndCloseSession();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		TeamsMeetingVO meetingVo = new TeamsMeetingVO();
		meetingVo.setKey(otherBlock.getTeamsMeeting().getKey());
		meetingVo.setSubject("Hijack");
		
		HttpRequest method = conn.createPost(getTeamsMeetingUri(entry, block), meetingVo, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		Assert.assertEquals(409, response.statusCode());
		RestConnection.consume(response);
		
		TeamsMeeting otherMeeting = teamsService.getMeeting(otherBlock.getTeamsMeeting());
		Assert.assertEquals("Teams of lecture", otherMeeting.getSubject());
		conn.close();
	}
	
	/**
	 * A lecture block with a BigBlueButton meeting cannot have a Teams meeting.
	 */
	@Test
	public void putTeamsMeetingInLectureBlockWithBigBlueButtonMeeting()
	throws IOException, URISyntaxException, InterruptedException {
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		LectureBlock block = createLectureBlock(entry);
		BigBlueButtonMeetingTemplate template = bigBlueButtonManager.getTemplates().get(0);
		BigBlueButtonMeeting bbbMeeting = bigBlueButtonManager.createAndPersistMeeting("Big blue button 3", entry, null, null, author);
		bbbMeeting.setTemplate(template);
		block.setBBBMeeting(bbbMeeting);
		block = lectureService.save(block, null);
		dbInstance.commitAndCloseSession();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		TeamsMeetingVO meetingVo = new TeamsMeetingVO();
		meetingVo.setSubject("Not possible");
		HttpRequest method = conn.createPut(getTeamsMeetingUri(entry, block), meetingVo, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		Assert.assertEquals(409, response.statusCode());
		RestConnection.consume(response);
		
		LectureBlock reloadedBlock = lectureService.getLectureBlock(new LectureBlockRefImpl(block.getKey()));
		Assert.assertNull(reloadedBlock.getTeamsMeeting());
		Assert.assertNotNull(reloadedBlock.getBBBMeeting());
		conn.close();
	}
	
	/**
	 * Teams for lecture blocks is disabled: 409.
	 */
	@Test
	public void putTeamsMeetingInLectureBlockDisabled()
	throws IOException, URISyntaxException, InterruptedException {
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		LectureBlock block = createLectureBlock(entry);
		dbInstance.commitAndCloseSession();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);
		boolean lecturesEnabled = teamsModule.isLecturesEnabled();
		try {
			teamsModule.setLecturesEnabled(false);
			waitMessageAreConsumed();
			
			TeamsMeetingVO meetingVo = new TeamsMeetingVO();
			meetingVo.setSubject("Disabled");
			HttpRequest method = conn.createPut(getTeamsMeetingUri(entry, block), meetingVo, MediaType.APPLICATION_JSON);
			HttpResponse<InputStream> response = conn.execute(method);
			Assert.assertEquals(409, response.statusCode());
			RestConnection.consume(response);
		} finally {
			teamsModule.setLecturesEnabled(lecturesEnabled);
			waitMessageAreConsumed();
		}
		
		LectureBlock reloadedBlock = lectureService.getLectureBlock(new LectureBlockRefImpl(block.getKey()));
		Assert.assertNull(reloadedBlock.getTeamsMeeting());
		conn.close();
	}
	
	/**
	 * Change the dates of the lecture block via REST, the Teams meeting follows.
	 */
	@Test
	public void updateLectureBlockDatesWithTeamsMeeting()
	throws IOException, URISyntaxException, InterruptedException {
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		LectureBlock block = createLectureBlockWithTeamsMeeting(entry);
		TeamsMeeting meeting = block.getTeamsMeeting();
		dbInstance.commitAndCloseSession();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		Calendar cal = Calendar.getInstance();
		cal.add(Calendar.DATE, 3);
		cal.set(Calendar.MILLISECOND, 0);
		Date start = cal.getTime();
		cal.add(Calendar.HOUR_OF_DAY, 2);
		Date end = cal.getTime();
		
		LectureBlockVO blockVo = LectureBlockVO.valueOf(block, entry, null);
		blockVo.setStartDate(start);
		blockVo.setEndDate(end);
		
		URI uri = UriBuilder.fromUri(getContextURI()).path("repo").path("entries")
				.path(entry.getKey().toString()).path("lectureblocks").build();
		HttpRequest method = conn.createPost(uri, blockVo, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		Assert.assertEquals(200, response.statusCode());
		RestConnection.consume(response);
		
		TeamsMeeting reloadedMeeting = teamsService.getMeeting(meeting);
		Assertions.assertThat(reloadedMeeting.getStartDate()).isCloseTo(start, 1000);
		Assertions.assertThat(reloadedMeeting.getEndDate()).isCloseTo(end, 1000);
		conn.close();
	}
	
	/**
	 * Delete the Teams meeting of a lecture block, a second time returns 304.
	 */
	@Test
	public void deleteTeamsMeetingInLectureBlock()
	throws IOException, URISyntaxException, InterruptedException {
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		LectureBlock block = createLectureBlockWithTeamsMeeting(entry);
		TeamsMeeting meeting = block.getTeamsMeeting();
		dbInstance.commitAndCloseSession();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		HttpRequest method = conn.createDelete(getTeamsMeetingUri(entry, block), MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		Assert.assertEquals(200, response.statusCode());
		RestConnection.consume(response);
		
		LectureBlock reloadedBlock = lectureService.getLectureBlock(new LectureBlockRefImpl(block.getKey()));
		Assert.assertNull(reloadedBlock.getTeamsMeeting());
		Assert.assertNull(teamsService.getMeeting(meeting));
		
		HttpRequest secondMethod = conn.createDelete(getTeamsMeetingUri(entry, block), MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> secondResponse = conn.execute(secondMethod);
		Assert.assertEquals(304, secondResponse.statusCode());
		RestConnection.consume(secondResponse);
		conn.close();
	}
	
	/**
	 * Delete a lecture block, its Teams meeting is deleted too.
	 */
	@Test
	public void deleteLectureBlockWithTeamsMeeting()
	throws IOException, URISyntaxException, InterruptedException {
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		LectureBlock block = createLectureBlockWithTeamsMeeting(entry);
		TeamsMeeting meeting = block.getTeamsMeeting();
		dbInstance.commitAndCloseSession();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		URI uri = UriBuilder.fromUri(getContextURI()).path("repo").path("entries")
				.path(entry.getKey().toString())
				.path("lectureblocks").path(block.getKey().toString()).build();
		HttpRequest method = conn.createDelete(uri, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		Assert.assertEquals(200, response.statusCode());
		RestConnection.consume(response);
		
		Assert.assertNull(lectureService.getLectureBlock(block));
		Assert.assertNull(teamsService.getMeeting(meeting));
		conn.close();
	}
	
	/**
	 * Delete a lecture block, its BigBlueButton meeting is deleted too.
	 */
	@Test
	public void deleteLectureBlockWithBigBlueButtonMeeting()
	throws IOException, URISyntaxException, InterruptedException {
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(author, defaultUnitTestOrganisation);
		LectureBlock block = createLectureBlock(entry);
		BigBlueButtonMeetingTemplate template = bigBlueButtonManager.getTemplates().get(0);
		BigBlueButtonMeeting bbbMeeting = bigBlueButtonManager.createAndPersistMeeting("Big blue button 4", entry, null, null, author);
		bbbMeeting.setTemplate(template);
		block.setBBBMeeting(bbbMeeting);
		block = lectureService.save(block, null);
		dbInstance.commitAndCloseSession();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		URI uri = UriBuilder.fromUri(getContextURI()).path("repo").path("entries")
				.path(entry.getKey().toString())
				.path("lectureblocks").path(block.getKey().toString()).build();
		HttpRequest method = conn.createDelete(uri, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		Assert.assertEquals(200, response.statusCode());
		RestConnection.consume(response);
		
		Assert.assertNull(lectureService.getLectureBlock(block));
		Assert.assertNull(bigBlueButtonManager.getMeeting(bbbMeeting));
		conn.close();
	}
	
	private URI getTeamsMeetingUri(RepositoryEntry entry, LectureBlock block) {
		return UriBuilder.fromUri(getContextURI()).path("repo").path("entries")
				.path(entry.getKey().toString()).path("lectureblocks")
				.path(block.getKey().toString()).path("teamsmeeting").build();
	}
	
	private LectureBlock createLectureBlockWithTeamsMeeting(RepositoryEntry entry) {
		LectureBlock block = createLectureBlock(entry);
		TeamsMeeting meeting = teamsService.createMeeting("Teams of lecture", block.getStartDate(), block.getEndDate(),
				null, null, null, author);
		meeting.setRecord(true);
		meeting.setRecordAutoStart(true);
		meeting.setRecordingsPublishingEnum(new TeamsRecordingsPublishedRoles[] { TeamsRecordingsPublishedRoles.coach });
		meeting = teamsService.updateMeeting(meeting, false);
		block.setTeamsMeeting(meeting);
		return lectureService.save(block, null);
	}
	
	private LectureBlock createLectureBlock(RepositoryEntry entry) {
		LectureBlock lectureBlock = lectureService.createLectureBlock(entry);
		lectureBlock.setStartDate(new Date());
		lectureBlock.setEndDate(new Date());
		lectureBlock.setTitle("Hello lecturers");
		lectureBlock.setPlannedLecturesNumber(4);
		return lectureService.save(lectureBlock, null);
	}
}
