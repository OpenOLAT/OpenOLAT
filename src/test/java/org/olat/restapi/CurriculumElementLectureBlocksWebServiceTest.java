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
package org.olat.restapi;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Date;
import java.util.List;

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.UriBuilder;

import org.assertj.core.api.Assertions;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.olat.basesecurity.OrganisationService;
import org.olat.core.commons.persistence.DB;
import org.olat.core.id.Identity;
import org.olat.core.id.Organisation;
import org.olat.core.util.httpclient.ConnectionUtilities;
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
import org.olat.modules.lecture.manager.LectureBlockDAO;
import org.olat.modules.lecture.model.LectureBlockRefImpl;
import org.olat.modules.lecture.restapi.LectureBlockVO;
import org.olat.repository.RepositoryEntry;
import org.olat.test.JunitTestHelper;
import org.olat.test.JunitTestHelper.IdentityWithLogin;
import org.olat.test.OlatRestTestCase;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 
 * Initial date: 17 juil. 2026<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 *
 */
public class CurriculumElementLectureBlocksWebServiceTest extends OlatRestTestCase {
	
	private static Identity author;
	private static Organisation defaultUnitTestOrganisation;
	private static IdentityWithLogin defaultUnitTestAdministrator;
	
	@Autowired
	private DB dbInstance;
	@Autowired
	private LectureService lectureService;
	@Autowired
	private LectureBlockDAO lectureBlockDao;
	@Autowired
	private CurriculumService curriculumService;
	@Autowired
	private OrganisationService organisationService;
	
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
	
	@Test
	public void getLectureBlock()
	throws IOException, URISyntaxException, InterruptedException {
		Curriculum curriculum = curriculumService.createCurriculum("Lectures-blocks-cur", "Curriculum with lectures", "Curriculum", false, null, defaultUnitTestOrganisation);
		CurriculumElement element = curriculumService.createCurriculumElement("Block to curriculum", "Element for relation",
				CurriculumElementStatus.active, null, null, null, null, CurriculumCalendars.disabled,
				CurriculumLectures.enabled, CurriculumLearningProgress.disabled, curriculum);
		
		LectureBlock lectureBlock = lectureBlockDao.createLectureBlock(null, element);
		lectureBlock.setStartDate(new Date());
		lectureBlock.setEndDate(new Date());
		lectureBlock.setTitle("Hello lecturers");
		lectureBlock = lectureBlockDao.update(lectureBlock);
		dbInstance.commitAndCloseSession();
		
		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);
		URI uri = UriBuilder.fromUri(getContextURI()).path("curriculum").path(curriculum.getKey().toString()).path("elements")
				.path(element.getKey().toString())
				.path("lectureblocks").build();
		HttpRequest method = conn.createGet(uri, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		
		// check the response
		Assert.assertEquals(200, response.statusCode());
		List<LectureBlockVO> blockVoes = conn.parseList(response, LectureBlockVO.class);
		Assertions.assertThat(blockVoes)
			.hasSize(1)
			.map(LectureBlockVO::getKey)
			.containsExactly(lectureBlock.getKey());
		
		Assert.assertEquals(element.getKey(), blockVoes.get(0).getCurriculumElementKey());
		Assert.assertEquals("Hello lecturers", blockVoes.get(0).getTitle());
		conn.close();
	}
	
	@Test
	public void createLectureBlock()
	throws IOException, URISyntaxException, InterruptedException {
		Curriculum curriculum = curriculumService.createCurriculum("Lectures-blocks-cur", "Curriculum with lectures", "Curriculum", false, null, defaultUnitTestOrganisation);
		CurriculumElement element = curriculumService.createCurriculumElement("Block to curriculum 1", "Element for with course and lecture",
				CurriculumElementStatus.active, null, null, null, null, CurriculumCalendars.disabled,
				CurriculumLectures.enabled, CurriculumLearningProgress.disabled, curriculum);
		
		RepositoryEntry entry = JunitTestHelper.createRandomRepositoryEntry(author, defaultUnitTestOrganisation);
		curriculumService.addRepositoryEntry(element, entry, false);
		dbInstance.commitAndCloseSession();
		
		LectureBlockVO lectureBlockVo = new LectureBlockVO();
		lectureBlockVo.setTitle("Block 1 in curriculum");
		lectureBlockVo.setPlannedLectures(4);
		lectureBlockVo.setStartDate(new Date());
		lectureBlockVo.setEndDate(new Date());
		lectureBlockVo.setCurriculumElementKey(element.getKey());

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);
		URI uri = UriBuilder.fromUri(getContextURI()).path("curriculum").path(curriculum.getKey().toString()).path("elements")
				.path(element.getKey().toString())
				.path("lectureblocks").build();
		HttpRequest method = conn.createPut(uri, lectureBlockVo, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		
		// check the response
		Assertions.assertThat(response.statusCode()).isIn(200, 201);

		LectureBlockVO blockVo = conn.parse(response, LectureBlockVO.class);
		Assert.assertNotNull(blockVo);
		Assert.assertNotNull(blockVo.getKey());
		Assert.assertEquals(entry.getKey(), blockVo.getRepoEntryKey());
		Assert.assertEquals(element.getKey(), blockVo.getCurriculumElementKey());
		
		// check the database
		LectureBlock dbBlock = lectureService.getLectureBlock(new LectureBlockRefImpl(blockVo.getKey()));
		Assert.assertNotNull(dbBlock);
		Assert.assertEquals("Block 1 in curriculum", dbBlock.getTitle());
		Assert.assertEquals(element, dbBlock.getCurriculumElement());
		Assert.assertEquals(entry, dbBlock.getEntry());
		conn.close();
	}
	
	@Test
	public void createLectureBlockEmptyElement()
	throws IOException, URISyntaxException, InterruptedException {
		Curriculum curriculum = curriculumService.createCurriculum("Lectures-blocks-cur", "Curriculum with lectures but no courses", "Curriculum", false, null, defaultUnitTestOrganisation);
		CurriculumElement element = curriculumService.createCurriculumElement("Block to curriculum 2", "Element with a lecture and no course",
				CurriculumElementStatus.active, null, null, null, null, CurriculumCalendars.disabled,
				CurriculumLectures.enabled, CurriculumLearningProgress.disabled, curriculum);

		dbInstance.commitAndCloseSession();
		
		LectureBlockVO lectureBlockVo = new LectureBlockVO();
		lectureBlockVo.setTitle("Block 1 in curriculum");
		lectureBlockVo.setPlannedLectures(4);
		lectureBlockVo.setStartDate(new Date());
		lectureBlockVo.setEndDate(new Date());
		lectureBlockVo.setCurriculumElementKey(element.getKey());

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);
		URI uri = UriBuilder.fromUri(getContextURI()).path("curriculum").path(curriculum.getKey().toString()).path("elements")
				.path(element.getKey().toString())
				.path("lectureblocks").build();
		HttpRequest method = conn.createPut(uri, lectureBlockVo, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		
		// check the response
		Assertions.assertThat(response.statusCode()).isIn(200, 201);

		LectureBlockVO blockVo = conn.parse(response, LectureBlockVO.class);
		Assert.assertNotNull(blockVo);
		Assert.assertNotNull(blockVo.getKey());
		Assert.assertNull(blockVo.getRepoEntryKey());
		Assert.assertEquals(element.getKey(), blockVo.getCurriculumElementKey());
		
		// check the database
		LectureBlock dbBlock = lectureService.getLectureBlock(new LectureBlockRefImpl(blockVo.getKey()));
		Assert.assertNotNull(dbBlock);
		Assert.assertEquals("Block 1 in curriculum", dbBlock.getTitle());
		Assert.assertEquals(element, dbBlock.getCurriculumElement());
		Assert.assertNull(dbBlock.getEntry());
		conn.close();
	}
	
	@Test
	public void createLectureBlockWithCourse()
	throws IOException, URISyntaxException, InterruptedException {
		Curriculum curriculum = curriculumService.createCurriculum("Lectures-blocks-cur", "Curriculum with lectures", "Curriculum", false, null, defaultUnitTestOrganisation);
		CurriculumElement element = curriculumService.createCurriculumElement("Block to curriculum 3", "Element for relation",
				CurriculumElementStatus.active, null, null, null, null, CurriculumCalendars.disabled,
				CurriculumLectures.enabled, CurriculumLearningProgress.disabled, curriculum);
		
		RepositoryEntry entry = JunitTestHelper.createRandomRepositoryEntry(author, defaultUnitTestOrganisation);
		curriculumService.addRepositoryEntry(element, entry, false);
		RepositoryEntry otherEntry = JunitTestHelper.createRandomRepositoryEntry(author, defaultUnitTestOrganisation);
		curriculumService.addRepositoryEntry(element, otherEntry, false);
		dbInstance.commitAndCloseSession();
		
		LectureBlockVO lectureBlockVo = new LectureBlockVO();
		lectureBlockVo.setTitle("Block 2 in curriculum");
		lectureBlockVo.setPlannedLectures(4);
		lectureBlockVo.setStartDate(new Date());
		lectureBlockVo.setEndDate(new Date());
		lectureBlockVo.setRepoEntryKey(entry.getKey());
		lectureBlockVo.setCurriculumElementKey(element.getKey());

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);
		URI uri = UriBuilder.fromUri(getContextURI()).path("curriculum").path(curriculum.getKey().toString()).path("elements")
				.path(element.getKey().toString())
				.path("lectureblocks").build();
		HttpRequest method = conn.createPut(uri, lectureBlockVo, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		
		// check the response
		Assertions.assertThat(response.statusCode()).isIn(200, 201);

		LectureBlockVO blockVo = conn.parse(response, LectureBlockVO.class);
		Assert.assertNotNull(blockVo);
		Assert.assertNotNull(blockVo.getKey());
		Assert.assertEquals(entry.getKey(), blockVo.getRepoEntryKey());
		Assert.assertEquals(element.getKey(), blockVo.getCurriculumElementKey());
		
		// check the database
		LectureBlock dbBlock = lectureService.getLectureBlock(new LectureBlockRefImpl(blockVo.getKey()));
		Assert.assertNotNull(dbBlock);
		Assert.assertEquals("Block 2 in curriculum", dbBlock.getTitle());
		Assert.assertEquals(element, dbBlock.getCurriculumElement());
		Assert.assertEquals(entry, dbBlock.getEntry());
		
		List<LectureBlock> blocks = lectureService.getLectureBlocks(entry);
		Assertions.assertThat(blocks)
			.hasSize(1)
			.map(LectureBlock::getKey)
			.containsExactly(blockVo.getKey());

		List<LectureBlock> otherBlocks = lectureService.getLectureBlocks(otherEntry);
		Assertions.assertThat(otherBlocks)
			.isEmpty();
		conn.close();
	}
	
	@Test
	public void updateLectureBlock()
	throws IOException, URISyntaxException, InterruptedException {
		Curriculum curriculum = curriculumService.createCurriculum("Lectures-blocks-cur", "Curriculum with lectures", "Curriculum", false, null, defaultUnitTestOrganisation);
		CurriculumElement element = curriculumService.createCurriculumElement("Block to curriculum 7", "Element for relation",
				CurriculumElementStatus.active, null, null, null, null, CurriculumCalendars.disabled,
				CurriculumLectures.enabled, CurriculumLearningProgress.disabled, curriculum);
		
		LectureBlock lectureBlock = lectureService.createLectureBlock(element, null);
		lectureBlock.setStartDate(new Date());
		lectureBlock.setEndDate(new Date());
		lectureBlock.setTitle("Hello block 7");
		lectureBlock.setPlannedLecturesNumber(4);
		lectureBlock = lectureService.save(lectureBlock, null);
		
		dbInstance.commitAndCloseSession();
		
		LectureBlockVO lectureBlockVo = new LectureBlockVO();
		lectureBlockVo.setKey(lectureBlock.getKey());
		lectureBlockVo.setTitle("Block 7 in curriculum");
		lectureBlockVo.setDescription("Under my element");
		lectureBlockVo.setPlannedLectures(4);
		lectureBlockVo.setStartDate(new Date());
		lectureBlockVo.setEndDate(new Date());
		lectureBlockVo.setCurriculumElementKey(element.getKey());

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);
		URI uri = UriBuilder.fromUri(getContextURI()).path("curriculum").path(curriculum.getKey().toString()).path("elements")
				.path(element.getKey().toString())
				.path("lectureblocks").build();
		HttpRequest method = conn.createPut(uri, lectureBlockVo, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		ConnectionUtilities.consume(response);
		
		// check the response
		Assertions.assertThat(response.statusCode())
			.isEqualTo(200);
		
		// check the database
		LectureBlock dbBlock = lectureService.getLectureBlock(new LectureBlockRefImpl(lectureBlock.getKey()));
		Assert.assertNotNull(dbBlock);
		Assert.assertEquals("Block 7 in curriculum", dbBlock.getTitle());
		Assert.assertEquals(element, dbBlock.getCurriculumElement());
		Assert.assertEquals("Under my element", dbBlock.getDescription());
		conn.close();
	}
	
	@Test
	public void createFailedLectureBlockWithCourses()
	throws IOException, URISyntaxException, InterruptedException {
		Curriculum curriculum = curriculumService.createCurriculum("Lectures-blocks-cur", "Curriculum with lectures", "Curriculum", false, null, defaultUnitTestOrganisation);
		CurriculumElement element = curriculumService.createCurriculumElement("Block to curriculum 4", "Element for relation",
				CurriculumElementStatus.active, null, null, null, null, CurriculumCalendars.disabled,
				CurriculumLectures.enabled, CurriculumLearningProgress.disabled, curriculum);
		
		RepositoryEntry entry = JunitTestHelper.createRandomRepositoryEntry(author, defaultUnitTestOrganisation);
		curriculumService.addRepositoryEntry(element, entry, false);
		RepositoryEntry otherEntry = JunitTestHelper.createRandomRepositoryEntry(author, defaultUnitTestOrganisation);
		curriculumService.addRepositoryEntry(element, otherEntry, false);
		dbInstance.commitAndCloseSession();
		
		LectureBlockVO lectureBlockVo = new LectureBlockVO();
		lectureBlockVo.setTitle("Block 2 in curriculum");
		lectureBlockVo.setPlannedLectures(4);
		lectureBlockVo.setStartDate(new Date());
		lectureBlockVo.setEndDate(new Date());
		lectureBlockVo.setCurriculumElementKey(element.getKey());

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);
		URI uri = UriBuilder.fromUri(getContextURI()).path("curriculum").path(curriculum.getKey().toString()).path("elements")
				.path(element.getKey().toString())
				.path("lectureblocks").build();
		HttpRequest method = conn.createPut(uri,lectureBlockVo, MediaType.APPLICATION_JSON );
		HttpResponse<InputStream> response = conn.execute(method);
		
		// check the response
		Assertions.assertThat(response.statusCode())
			.isEqualTo(409);
		
		conn.close();
	}
	
	@Test
	public void createFailedLectureBlockWithNotLinkedCourses()
	throws IOException, URISyntaxException, InterruptedException {
		Curriculum curriculum = curriculumService.createCurriculum("Lectures-blocks-cur", "Curriculum with lectures", "Curriculum", false, null, defaultUnitTestOrganisation);
		CurriculumElement element = curriculumService.createCurriculumElement("Block to curriculum 5", "Element for relation",
				CurriculumElementStatus.active, null, null, null, null, CurriculumCalendars.disabled,
				CurriculumLectures.enabled, CurriculumLearningProgress.disabled, curriculum);
		
		RepositoryEntry entry = JunitTestHelper.createRandomRepositoryEntry(author, defaultUnitTestOrganisation);
		dbInstance.commitAndCloseSession();
		
		LectureBlockVO lectureBlockVo = new LectureBlockVO();
		lectureBlockVo.setTitle("Block 2 in curriculum");
		lectureBlockVo.setPlannedLectures(4);
		lectureBlockVo.setStartDate(new Date());
		lectureBlockVo.setEndDate(new Date());
		lectureBlockVo.setRepoEntryKey(entry.getKey());
		lectureBlockVo.setCurriculumElementKey(element.getKey());

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);
		URI uri = UriBuilder.fromUri(getContextURI()).path("curriculum").path(curriculum.getKey().toString()).path("elements")
				.path(element.getKey().toString())
				.path("lectureblocks").build();
		HttpRequest method = conn.createPut(uri, lectureBlockVo, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		
		// check the response
		Assertions.assertThat(response.statusCode())
			.isEqualTo(409);
		conn.close();
	}
	
	@Test
	public void addTeacherToLectureBlock()
	throws IOException, URISyntaxException, InterruptedException {
		Identity teacher = JunitTestHelper.createAndPersistIdentityAsRndUser("teacher-1", defaultUnitTestOrganisation, null);
		Curriculum curriculum = curriculumService.createCurriculum("Lectures-blocks-cur", "Curriculum with lectures", "Curriculum", false, null, defaultUnitTestOrganisation);
		CurriculumElement element = curriculumService.createCurriculumElement("Block to curriculum 6", "Element for lecture with teachers",
				CurriculumElementStatus.active, null, null, null, null, CurriculumCalendars.disabled,
				CurriculumLectures.enabled, CurriculumLearningProgress.disabled, curriculum);
		
		LectureBlock lectureBlock = lectureBlockDao.createLectureBlock(null, element);
		lectureBlock.setStartDate(new Date());
		lectureBlock.setEndDate(new Date());
		lectureBlock.setTitle("Hello teacher");
		lectureBlock = lectureBlockDao.update(lectureBlock);
		dbInstance.commitAndCloseSession();

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);

		URI uri = UriBuilder.fromUri(getContextURI()).path("curriculum").path(curriculum.getKey().toString()).path("elements")
				.path(element.getKey().toString())
				.path("lectureblocks").path(lectureBlock.getKey().toString())
				.path("teachers").path(teacher.getKey().toString()).build();
		HttpRequest method = conn.createPut(uri, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		// check the response
		Assert.assertEquals(200, response.statusCode());
		ConnectionUtilities.consume(response);
		conn.close();
		
		//check the database
		List<Identity> teachers = lectureService.getTeachers(lectureBlock);
		Assert.assertTrue(teachers.contains(teacher));
	}
	
	@Test
	public void updateLectureBlockWithInconsistency()
	throws IOException, URISyntaxException, InterruptedException {
		Curriculum curriculum = curriculumService.createCurriculum("Lectures-blocks-cur", "Curriculum with lectures", "Curriculum", false, null, defaultUnitTestOrganisation);
		CurriculumElement element1 = curriculumService.createCurriculumElement("Block to curriculum 6", "Element for relation",
				CurriculumElementStatus.active, null, null, null, null, CurriculumCalendars.disabled,
				CurriculumLectures.enabled, CurriculumLearningProgress.disabled, curriculum);
		
		CurriculumElement element2 = curriculumService.createCurriculumElement("Block to curriculum 6.1", "Element for relation",
				CurriculumElementStatus.active, null, null, null, null, CurriculumCalendars.disabled,
				CurriculumLectures.enabled, CurriculumLearningProgress.disabled, curriculum);
		
		dbInstance.commitAndCloseSession();
		
		LectureBlockVO lectureBlockVo = new LectureBlockVO();
		lectureBlockVo.setTitle("Block 6 in curriculum");
		lectureBlockVo.setDescription("Under my element");
		lectureBlockVo.setPlannedLectures(4);
		lectureBlockVo.setStartDate(new Date());
		lectureBlockVo.setEndDate(new Date());
		lectureBlockVo.setCurriculumElementKey(element1.getKey());

		RestConnection conn = new RestConnection(defaultUnitTestAdministrator);
		URI uri = UriBuilder.fromUri(getContextURI()).path("curriculum").path(curriculum.getKey().toString()).path("elements")
				.path(element1.getKey().toString())
				.path("lectureblocks").build();
		HttpRequest method = conn.createPut(uri, lectureBlockVo, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		
		// check the response
		Assertions.assertThat(response.statusCode())
			.isEqualTo(200);
		
		LectureBlockVO savedLectureBlock = conn.parse(response, LectureBlockVO.class);
		savedLectureBlock.setTitle("Block 6.1 in curriculum");
		savedLectureBlock.setDescription("Block saved in the wrong element");
		savedLectureBlock.setCurriculumElementKey(element2.getKey());
		
		URI updateUri = UriBuilder.fromUri(getContextURI()).path("curriculum").path(curriculum.getKey().toString()).path("elements")
				.path(element2.getKey().toString())
				.path("lectureblocks").build();
		HttpRequest updateMethod = conn.createPut(updateUri, savedLectureBlock, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> updateResponse = conn.execute(updateMethod);

		// No lecture block with this key found under element 2 (used in URI)
		Assertions.assertThat(updateResponse.statusCode())
			.isEqualTo(404);
		
		// check the database
		LectureBlock dbBlock = lectureService.getLectureBlock(new LectureBlockRefImpl(savedLectureBlock.getKey()));
		Assert.assertNotNull(dbBlock);
		Assert.assertEquals("Block 6 in curriculum", dbBlock.getTitle());
		Assert.assertEquals(element1, dbBlock.getCurriculumElement());
		Assert.assertEquals("Under my element", dbBlock.getDescription());
		
		conn.close();
	}
	
	
	@Test
	public void updateLectureBlockWithSwap()
	throws IOException, URISyntaxException, InterruptedException {
		Curriculum curriculum1 = curriculumService.createCurriculum("Lectures-blocks-cur-8", "Curriculum with lectures 8", "Curriculum", false, null, defaultUnitTestOrganisation);
		CurriculumElement element1 = curriculumService.createCurriculumElement("Block to curriculum 8", "Element for relation",
				CurriculumElementStatus.active, null, null, null, null, CurriculumCalendars.disabled,
				CurriculumLectures.enabled, CurriculumLearningProgress.disabled, curriculum1);
		IdentityWithLogin curriculum1Manager = JunitTestHelper.createAndPersistRndUser("curr-8-owner");
		curriculumService.addMember(curriculum1, curriculum1Manager.getIdentity(), CurriculumRoles.curriculummanager);
		
		LectureBlock lectureBlock = lectureService.createLectureBlock(element1, null);
		lectureBlock.setStartDate(new Date());
		lectureBlock.setEndDate(new Date());
		lectureBlock.setTitle("Hello block 7");
		lectureBlock.setPlannedLecturesNumber(4);
		lectureBlock = lectureService.save(lectureBlock, null);
		
		Curriculum curriculum2 = curriculumService.createCurriculum("Lectures-blocks-cur-9", "Curriculum with lectures 9", "Curriculum", false, null, defaultUnitTestOrganisation);
		CurriculumElement element2 = curriculumService.createCurriculumElement("Block to curriculum 9", "Element for relation",
				CurriculumElementStatus.active, null, null, null, null, CurriculumCalendars.disabled,
				CurriculumLectures.enabled, CurriculumLearningProgress.disabled, curriculum2);
		IdentityWithLogin curriculum2Manager = JunitTestHelper.createAndPersistRndUser("curr-9-owner");
		curriculumService.addMember(curriculum2, curriculum2Manager.getIdentity(), CurriculumRoles.curriculummanager);
		
		dbInstance.commitAndCloseSession();
		
		LectureBlockVO lectureBlockVo = new LectureBlockVO();
		lectureBlockVo.setKey(lectureBlock.getKey());
		lectureBlockVo.setTitle("Block 8 in curriculum");
		lectureBlockVo.setDescription("Under my element");
		lectureBlockVo.setPlannedLectures(4);
		lectureBlockVo.setStartDate(new Date());
		lectureBlockVo.setEndDate(new Date());
		lectureBlockVo.setCurriculumElementKey(element1.getKey());

		RestConnection conn = new RestConnection(curriculum2Manager);
		URI uri = UriBuilder.fromUri(getContextURI()).path("curriculum").path(curriculum2.getKey().toString()).path("elements")
				.path(element2.getKey().toString())
				.path("lectureblocks").build();
		HttpRequest method = conn.createPut(uri, lectureBlockVo, MediaType.APPLICATION_JSON);
		HttpResponse<InputStream> response = conn.execute(method);
		
		// Try to update a block in the wrong curriculum
		Assertions.assertThat(response.statusCode())
			.isEqualTo(404);
		ConnectionUtilities.consume(response);
		
		// check the database
		LectureBlock dbBlock = lectureService.getLectureBlock(new LectureBlockRefImpl(lectureBlock.getKey()));
		Assert.assertNotNull(dbBlock);
		Assert.assertEquals("Hello block 7", dbBlock.getTitle());
		Assert.assertEquals(element1, dbBlock.getCurriculumElement());
		
		conn.close();
	}
}
