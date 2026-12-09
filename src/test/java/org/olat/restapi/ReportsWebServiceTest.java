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
package org.olat.restapi;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.UriBuilder;

import org.assertj.core.api.Assertions;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.dhatim.fastexcel.reader.Sheet;
import org.junit.Assert;
import org.junit.Test;
import org.olat.basesecurity.OrganisationRoles;
import org.olat.core.commons.persistence.DB;
import org.olat.core.commons.services.export.ArchiveType;
import org.olat.core.commons.services.export.ExportMetadata;
import org.olat.core.commons.services.export.manager.ExportMetadataDAO;
import org.olat.core.commons.services.export.model.SearchExportMetadataParameters;
import org.olat.core.id.Identity;
import org.olat.core.util.DateUtils;
import org.olat.modules.coach.reports.restapi.ReportErrorVO;
import org.olat.modules.coach.reports.restapi.ReportExportVO;
import org.olat.modules.coach.reports.restapi.ReportExportVOes;
import org.olat.modules.coach.reports.restapi.ReportParametersVO;
import org.olat.modules.coach.reports.restapi.ReportTemplateVO;
import org.olat.modules.coach.reports.restapi.ReportTemplateVOes;
import org.olat.modules.coach.reports.restapi.ReportsWebService;
import org.olat.modules.curriculum.reports.ReportRestPermissionService;
import org.olat.modules.curriculum.reports.ReportRestPermissionService.AddResult;
import org.olat.restapi.audit.ApiAuditLog;
import org.olat.restapi.audit.ApiAuditLogSearchParams;
import org.olat.restapi.audit.manager.ApiAuditLogDAO;
import org.olat.restapi.security.RestApiAuthenticationProvider;
import org.olat.test.JunitTestHelper;
import org.olat.test.JunitTestHelper.IdentityWithLogin;
import org.olat.test.OlatRestTestCase;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Initial date: 4 Dec 2026<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 */
public class ReportsWebServiceTest extends OlatRestTestCase {

	private static final String BOOKINGS = "courseplanner.bookingorders";
	private static final String ABSENCES = "coaching.absences";

	@Autowired
	private DB dbInstance;
	@Autowired
	private RestModule restModule;
	@Autowired
	private ApiAuditLogDAO auditLogDao;
	@Autowired
	private ExportMetadataDAO exportMetadataDao;
	@Autowired
	private ReportRestPermissionService reportRestPermissionService;
	@Autowired
	private RestApiAuthenticationProvider restApiAuthenticationProvider;

	@Test
	public void getTemplatesAsCoursePlanner() throws IOException, URISyntaxException, InterruptedException {
		IdentityWithLogin planner = createCoursePlanner("rest-reports-1");
		RestConnection conn = new RestConnection(planner);

		ReportTemplateVOes templates = getTemplates(conn);
		ReportTemplateVO bookings = templates.getTemplates().stream()
				.filter(template -> BOOKINGS.equals(template.getId()))
				.findFirst().orElse(null);
		Assert.assertNotNull(bookings);
		Assert.assertEquals(ReportTemplateVO.CONTEXT_COURSE_PLANNER, bookings.getContext());
		Assertions.assertThat(bookings.getParameters())
			.extracting(param -> param.getName())
			.contains("timeRange", "from", "to", "changedSince", "language");
		conn.close();
	}

	@Test
	public void getTemplatesAsUser() throws IOException, URISyntaxException, InterruptedException {
		IdentityWithLogin user = JunitTestHelper.createAndPersistRndUser("rest-reports-2");
		RestConnection conn = new RestConnection(user);

		ReportTemplateVOes templates = getTemplates(conn);
		Assertions.assertThat(templates.getTemplates())
			.extracting(ReportTemplateVO::getId)
			.doesNotContain(BOOKINGS);
		conn.close();
	}

	@Test
	public void getTemplate() throws IOException, URISyntaxException, InterruptedException {
		IdentityWithLogin planner = createCoursePlanner("rest-reports-3");
		RestConnection conn = new RestConnection(planner);

		URI uri = reportsUri().path(BOOKINGS).build();
		HttpResponse<InputStream> response = conn.execute(conn.createGet(uri, MediaType.APPLICATION_JSON));
		Assert.assertEquals(200, response.statusCode());
		ReportTemplateVO template = conn.parse(response, ReportTemplateVO.class);
		Assert.assertEquals(BOOKINGS, template.getId());

		URI unknownUri = reportsUri().path("unknown.template").build();
		HttpResponse<InputStream> unknownResponse = conn.execute(conn.createGet(unknownUri, MediaType.APPLICATION_JSON));
		Assert.assertEquals(404, unknownResponse.statusCode());
		RestConnection.consume(unknownResponse);
		conn.close();
	}

	@Test
	public void startAndDownload() throws IOException, URISyntaxException, InterruptedException {
		IdentityWithLogin planner = createCoursePlanner("rest-reports-4");
		RestConnection conn = new RestConnection(planner);

		ReportParametersVO params = new ReportParametersVO();
		params.setTimeRange("last12Months");
		params.setChangedSince("2026-01-01T00:00:00+01:00");
		params.setLanguage("en");
		ReportExportVO export = start(conn, BOOKINGS, params);
		Assert.assertNotNull(export.getKey());
		Assert.assertEquals(BOOKINGS, export.getTemplateId());
		Assertions.assertThat(export.getStatus()).isIn("pending", "running", "done");

		// The next delta starts 10 minutes before the start of the report
		OffsetDateTime creation = OffsetDateTime.parse(export.getCreationDate());
		OffsetDateTime nextChangedSince = OffsetDateTime.parse(export.getNextChangedSince());
		Assert.assertEquals(creation.minusMinutes(ReportsWebService.NEXT_CHANGED_SINCE_MARGIN_MINUTES), nextChangedSince);
		// Retention of 2 days
		Assert.assertTrue(OffsetDateTime.parse(export.getExpirationDate()).isAfter(creation.plusDays(1)));

		ReportExportVO doneExport = waitDone(conn, export.getKey());
		Assert.assertEquals("done", doneExport.getStatus());
		Assert.assertNotNull(doneExport.getFileSize());

		URI fileUri = reportsUri().path("exports").path(export.getKey().toString()).path("file").build();
		HttpResponse<InputStream> response = conn.execute(conn.createGet(fileUri, "*/*"));
		Assert.assertEquals(200, response.statusCode());
		Assertions.assertThat(response.headers().firstValue("Content-Disposition").orElse(""))
			.startsWith("attachment;");
		byte[] content = response.body().readAllBytes();
		// An xlsx file is a ZIP file
		Assert.assertTrue(content.length > 4);
		Assert.assertEquals('P', content[0]);
		Assert.assertEquals('K', content[1]);
		conn.close();
		
		// Check the reports as at least 2 sheets, all and additional informations
		try(InputStream in = new ByteArrayInputStream(content);
				ReadableWorkbook wb = new ReadableWorkbook(in)) {
			Sheet allSheet = wb.getFirstSheet();
			Assert.assertNotNull(allSheet);
			Optional<Sheet> infoSheets = wb.getSheet(1);
			Assert.assertTrue(infoSheets.isPresent());
		} catch(IOException e) {
			throw e;
		}
	}

	@Test
	public void startAsUserForbidden() throws IOException, URISyntaxException, InterruptedException {
		IdentityWithLogin user = JunitTestHelper.createAndPersistRndUser("rest-reports-5");
		RestConnection conn = new RestConnection(user);

		HttpResponse<InputStream> response = startResponse(conn, BOOKINGS, new ReportParametersVO());
		Assert.assertEquals(403, response.statusCode());
		RestConnection.consume(response);
		conn.close();
	}

	@Test
	public void startInvalidParameters() throws IOException, URISyntaxException, InterruptedException {
		IdentityWithLogin planner = createCoursePlanner("rest-reports-6");
		RestConnection conn = new RestConnection(planner);

		ReportParametersVO params = new ReportParametersVO();
		params.setTimeRange("custom");
		params.setFrom("secret-value-2026");
		params.setTo("2026-03-31");
		HttpResponse<InputStream> response = startResponse(conn, BOOKINGS, params);
		Assert.assertEquals(400, response.statusCode());
		String body = new String(response.body().readAllBytes(), StandardCharsets.UTF_8);
		Assertions.assertThat(body)
			.contains(ReportErrorVO.PARAMETER_INVALID)
			.contains("\"from\"")
			.doesNotContain("secret-value-2026");

		ReportParametersVO futureParams = new ReportParametersVO();
		futureParams.setChangedSince(OffsetDateTime.now().plusDays(3).toString());
		HttpResponse<InputStream> futureResponse = startResponse(conn, BOOKINGS, futureParams);
		Assert.assertEquals(400, futureResponse.statusCode());
		ReportErrorVO error = conn.parse(futureResponse, ReportErrorVO.class);
		Assert.assertEquals("changedSince", error.getParameter());
		conn.close();
	}

	@Test
	public void startWithScopeRefused() throws IOException, URISyntaxException, InterruptedException {
		IdentityWithLogin planner = createCoursePlanner("rest-reports-7");
		RestConnection conn = new RestConnection(planner);

		// The scope is never chosen by the client
		URI uri = reportsUri().path(BOOKINGS).path("exports").build();
		HttpResponse<InputStream> response = conn.execute(conn.createPost(uri,
				Map.of("timeRange", "all", "scope", "INSTANCE"), MediaType.APPLICATION_JSON));
		Assert.assertEquals(400, response.statusCode());
		ReportErrorVO error = conn.parse(response, ReportErrorVO.class);
		Assert.assertEquals(ReportErrorVO.PARAMETER_INVALID, error.getCode());
		Assert.assertEquals("scope", error.getParameter());
		conn.close();
	}

	@Test
	public void exportOfOtherUserNotFound() throws IOException, URISyntaxException, InterruptedException {
		IdentityWithLogin planner = createCoursePlanner("rest-reports-8");
		IdentityWithLogin otherPlanner = createCoursePlanner("rest-reports-9");
		ExportMetadata otherExport = createDoneExport(otherPlanner.getIdentity(), "reports-rest:" + BOOKINGS);
		// A report of the user interface of the same creator
		ExportMetadata uiExport = createDoneExport(planner.getIdentity(), "curriculum");

		RestConnection conn = new RestConnection(planner);
		for(ExportMetadata export:List.of(otherExport, uiExport)) {
			String key = export.getKey().toString();
			assertNotFound(conn, conn.createGet(reportsUri().path("exports").path(key).build(), MediaType.APPLICATION_JSON));
			assertNotFound(conn, conn.createGet(reportsUri().path("exports").path(key).path("file").build(), "*/*"));
			assertNotFound(conn, conn.createDelete(reportsUri().path("exports").path(key).build(), MediaType.APPLICATION_JSON));
		}
		// Not found is the same answer
		assertNotFound(conn, conn.createGet(reportsUri().path("exports").path("999999999").build(), MediaType.APPLICATION_JSON));
		conn.close();

		Assert.assertNotNull(exportMetadataDao.getMetadataByKey(otherExport.getKey()));
		Assert.assertNotNull(exportMetadataDao.getMetadataByKey(uiExport.getKey()));
	}

	@Test
	public void expiredExportNotFound() throws IOException, URISyntaxException, InterruptedException {
		IdentityWithLogin planner = createCoursePlanner("rest-reports-10");
		ExportMetadata export = exportMetadataDao.createMetadata("Expired", null, null, "expired.xlsx", ArchiveType.COURSEPLANNER,
				DateUtils.addDays(new Date(), -1), true, null, null, "reports-rest:" + BOOKINGS, planner.getIdentity(), null);
		dbInstance.commitAndCloseSession();

		RestConnection conn = new RestConnection(planner);
		assertNotFound(conn, conn.createGet(reportsUri().path("exports").path(export.getKey().toString()).build(), MediaType.APPLICATION_JSON));
		conn.close();
	}

	@Test
	public void failedExportNotDownloadable() throws IOException, URISyntaxException, InterruptedException {
		IdentityWithLogin planner = createCoursePlanner("rest-reports-11");
		// No task and no file: the report failed
		ExportMetadata export = createDoneExport(planner.getIdentity(), "reports-rest:" + BOOKINGS);

		RestConnection conn = new RestConnection(planner);
		String key = export.getKey().toString();
		HttpResponse<InputStream> statusResponse = conn.execute(conn.createGet(reportsUri().path("exports").path(key).build(), MediaType.APPLICATION_JSON));
		Assert.assertEquals(200, statusResponse.statusCode());
		Assert.assertEquals("failed", conn.parse(statusResponse, ReportExportVO.class).getStatus());

		HttpResponse<InputStream> fileResponse = conn.execute(conn.createGet(reportsUri().path("exports").path(key).path("file").build(), "*/*"));
		Assert.assertEquals(409, fileResponse.statusCode());
		RestConnection.consume(fileResponse);
		conn.close();
	}

	@Test
	public void listAndDeleteOwnExport() throws IOException, URISyntaxException, InterruptedException {
		IdentityWithLogin planner = createCoursePlanner("rest-reports-12");
		ExportMetadata export = createDoneExport(planner.getIdentity(), "reports-rest:" + BOOKINGS);

		RestConnection conn = new RestConnection(planner);
		HttpResponse<InputStream> listResponse = conn.execute(conn.createGet(reportsUri().path("exports").build(), MediaType.APPLICATION_JSON));
		Assert.assertEquals(200, listResponse.statusCode());
		ReportExportVOes exports = conn.parse(listResponse, ReportExportVOes.class);
		Assertions.assertThat(exports.getExports())
			.extracting(ReportExportVO::getKey)
			.containsExactly(export.getKey());

		URI uri = reportsUri().path("exports").path(export.getKey().toString()).build();
		HttpResponse<InputStream> deleteResponse = conn.execute(conn.createDelete(uri, MediaType.APPLICATION_JSON));
		Assert.assertEquals(200, deleteResponse.statusCode());
		RestConnection.consume(deleteResponse);

		assertNotFound(conn, conn.createGet(uri, MediaType.APPLICATION_JSON));
		conn.close();
		Assert.assertNull(exportMetadataDao.getMetadataByKey(export.getKey()));
	}

	@Test
	public void auditOfStatusEvenIfNotFound() throws IOException, URISyntaxException, InterruptedException {
		boolean currentEnabled = restModule.isAuditLogEnabled();
		boolean currentReads = restModule.isAuditLogReads();
		restModule.setAuditLogEnabled(true);
		restModule.setAuditLogReads(false);
		waitMessageAreConsumed();

		IdentityWithLogin planner = createCoursePlanner("rest-reports-14");
		RestConnection conn = new RestConnection(planner);
		assertNotFound(conn, conn.createGet(reportsUri().path("exports").path("999999998").build(), MediaType.APPLICATION_JSON));
		conn.close();
		dbInstance.commitAndCloseSession();

		ApiAuditLogSearchParams params = new ApiAuditLogSearchParams();
		params.setIdentityKeys(List.of(planner.getIdentity().getKey()));
		params.setCreatedAfter(DateUtils.addHours(new Date(), -1));
		List<ApiAuditLog> rows = auditLogDao.search(params, 0, -1);
		Assertions.assertThat(rows)
			.anyMatch(row -> "getExport".equals(row.getResourceMethod())
					&& row.getStatus() == 404
					&& row.getPathParams() != null && row.getPathParams().contains("999999998"));

		restModule.setAuditLogEnabled(currentEnabled);
		restModule.setAuditLogReads(currentReads);
		waitMessageAreConsumed();
	}

	@Test
	public void reportRestUser() throws IOException, URISyntaxException, InterruptedException {
		Identity admin = JunitTestHelper.findIdentityByLogin("administrator");
		ApiKey apiKey = createTechnicalUser("rest-reports-tech-1");
		AddResult result = reportRestPermissionService.addMembers(List.of(apiKey.identity()), admin);
		Assertions.assertThat(result.added()).containsExactly(apiKey.identity());
		dbInstance.commitAndCloseSession();

		RestConnection conn = new RestConnection(apiKey.clientId(), apiKey.clientSecret());
		ReportTemplateVOes templates = getTemplates(conn);
		Assertions.assertThat(templates.getTemplates())
			.extracting(ReportTemplateVO::getId)
			.contains(BOOKINGS)
			.doesNotContain(ABSENCES);

		// Course Planner reports only
		ReportExportVO export = start(conn, BOOKINGS, new ReportParametersVO());
		Assert.assertNotNull(export.getKey());
		HttpResponse<InputStream> coachingResponse = startResponse(conn, ABSENCES, new ReportParametersVO());
		Assert.assertEquals(403, coachingResponse.statusCode());
		RestConnection.consume(coachingResponse);

		// No users REST
		URI meUri = UriBuilder.fromUri(getContextURI()).path("users").path("me").build();
		HttpResponse<InputStream> meResponse = conn.execute(conn.createGet(meUri, MediaType.APPLICATION_JSON));
		Assert.assertEquals(403, meResponse.statusCode());
		RestConnection.consume(meResponse);
		conn.close();
	}

	@Test
	public void reportRestUserRemoved() throws IOException, URISyntaxException, InterruptedException {
		Identity admin = JunitTestHelper.findIdentityByLogin("administrator");
		ApiKey apiKey = createTechnicalUser("rest-reports-tech-2");
		reportRestPermissionService.addMembers(List.of(apiKey.identity()), admin);
		ExportMetadata export = createDoneExport(apiKey.identity(), "reports-rest:" + BOOKINGS);
		dbInstance.commitAndCloseSession();

		reportRestPermissionService.removeMembers(List.of(apiKey.identity()), admin);
		dbInstance.commitAndCloseSession();
		// The reports of the removed member are deleted
		Assert.assertNull(exportMetadataDao.getMetadataByKey(export.getKey()));

		RestConnection conn = new RestConnection(apiKey.clientId(), apiKey.clientSecret());
		ReportTemplateVOes templates = getTemplates(conn);
		Assertions.assertThat(templates.getTemplates())
			.extracting(ReportTemplateVO::getId)
			.doesNotContain(BOOKINGS);
		conn.close();
	}

	@Test
	public void reportRestUserWithPasswordRefused() {
		Identity admin = JunitTestHelper.findIdentityByLogin("administrator");
		IdentityWithLogin userWithPassword = JunitTestHelper.createAndPersistRndUser("rest-reports-tech-3");
		IdentityWithLogin planner = createCoursePlanner("rest-reports-tech-4");

		AddResult result = reportRestPermissionService.addMembers(
				List.of(userWithPassword.getIdentity(), planner.getIdentity()), admin);
		Assertions.assertThat(result.added()).isEmpty();
		Assertions.assertThat(result.refusedAuthentications())
			.containsExactlyInAnyOrder(userWithPassword.getIdentity(), planner.getIdentity());
		Assertions.assertThat(result.refusedRoles()).containsExactly(planner.getIdentity());
		Assert.assertFalse(reportRestPermissionService.isMember(userWithPassword.getIdentity()));
		Assert.assertFalse(reportRestPermissionService.isMember(planner.getIdentity()));
	}

	@Test
	public void reportsNotInUserInterfaceLists() {
		IdentityWithLogin planner = createCoursePlanner("rest-reports-15");
		ExportMetadata restExport = createDoneExport(planner.getIdentity(), "reports-rest:" + BOOKINGS);
		ExportMetadata uiExport = createDoneExport(planner.getIdentity(), "curriculum");

		SearchExportMetadataParameters params = new SearchExportMetadataParameters(null, null, List.of(ArchiveType.COURSEPLANNER));
		params.setCreator(planner.getIdentity());
		params.setResSubPath("curriculum");
		List<ExportMetadata> exports = exportMetadataDao.searchMetadatas(params);
		Assertions.assertThat(exports)
			.contains(uiExport)
			.doesNotContain(restExport);
	}

	private ReportTemplateVOes getTemplates(RestConnection conn) throws IOException, URISyntaxException, InterruptedException {
		HttpResponse<InputStream> response = conn.execute(conn.createGet(reportsUri().build(), MediaType.APPLICATION_JSON));
		Assert.assertEquals(200, response.statusCode());
		return conn.parse(response, ReportTemplateVOes.class);
	}

	private ReportExportVO start(RestConnection conn, String templateId, ReportParametersVO params)
	throws IOException, URISyntaxException, InterruptedException {
		HttpResponse<InputStream> response = startResponse(conn, templateId, params);
		Assert.assertEquals(200, response.statusCode());
		return conn.parse(response, ReportExportVO.class);
	}

	private HttpResponse<InputStream> startResponse(RestConnection conn, String templateId, ReportParametersVO params)
	throws IOException, URISyntaxException, InterruptedException {
		URI uri = reportsUri().path(templateId).path("exports").build();
		return conn.execute(conn.createPost(uri, params, MediaType.APPLICATION_JSON));
	}

	private ReportExportVO waitDone(RestConnection conn, Long exportKey)
	throws IOException, URISyntaxException, InterruptedException {
		URI uri = reportsUri().path("exports").path(exportKey.toString()).build();
		ReportExportVO export = null;
		for(int i=0; i<120; i++) {
			HttpResponse<InputStream> response = conn.execute(conn.createGet(uri, MediaType.APPLICATION_JSON));
			Assert.assertEquals(200, response.statusCode());
			export = conn.parse(response, ReportExportVO.class);
			if("done".equals(export.getStatus()) || "failed".equals(export.getStatus())) {
				break;
			}
			Thread.sleep(250);
		}
		return export;
	}

	private void assertNotFound(RestConnection conn, HttpRequest request)
	throws IOException, URISyntaxException, InterruptedException {
		HttpResponse<InputStream> response = conn.execute(request);
		Assert.assertEquals(404, response.statusCode());
		ReportErrorVO error = conn.parse(response, ReportErrorVO.class);
		Assert.assertEquals(ReportErrorVO.EXPORT_NOT_FOUND, error.getCode());
	}

	private ExportMetadata createDoneExport(Identity creator, String subIdent) {
		ExportMetadata export = exportMetadataDao.createMetadata("Report", null, null, "report.xlsx", ArchiveType.COURSEPLANNER,
				DateUtils.addDays(new Date(), 2), true, null, null, subIdent, creator, null);
		dbInstance.commitAndCloseSession();
		return export;
	}

	private IdentityWithLogin createCoursePlanner(String prefix) {
		return JunitTestHelper.createAndPersistRndManager(prefix, JunitTestHelper.getDefaultOrganisation(),
				OrganisationRoles.curriculummanager);
	}

	private ApiKey createTechnicalUser(String prefix) {
		// No password, only an API key
		Identity identity = JunitTestHelper.createAndPersistIdentityAsRndUser(prefix);
		String clientId = restApiAuthenticationProvider.generateClientId();
		String clientSecret = restApiAuthenticationProvider.generateClientSecret();
		restApiAuthenticationProvider.setClientAuthentication(identity, clientId, clientSecret);
		dbInstance.commitAndCloseSession();
		return new ApiKey(identity, clientId, clientSecret);
	}

	private UriBuilder reportsUri() {
		return UriBuilder.fromUri(getContextURI()).path("reports");
	}

	private record ApiKey(Identity identity, String clientId, String clientSecret) {
		//
	}
}
