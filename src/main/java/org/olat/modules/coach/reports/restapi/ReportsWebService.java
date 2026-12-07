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
package org.olat.modules.coach.reports.restapi;

import static org.olat.restapi.security.RestSecurityHelper.getUserRequest;

import java.io.File;
import java.nio.file.Files;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.CacheControl;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import jakarta.ws.rs.core.StreamingOutput;

import org.apache.logging.log4j.Logger;
import org.olat.core.commons.services.export.ArchiveType;
import org.olat.core.commons.services.export.ExportManager;
import org.olat.core.commons.services.export.ExportMetadata;
import org.olat.core.gui.UserRequest;
import org.olat.core.helpers.Settings;
import org.olat.core.id.Identity;
import org.olat.core.id.OLATResourceable;
import org.olat.core.id.Roles;
import org.olat.core.logging.Tracing;
import org.olat.core.util.DateUtils;
import org.olat.core.util.Formatter;
import org.olat.core.util.StringHelper;
import org.olat.core.util.coordinate.CoordinatorManager;
import org.olat.core.util.i18n.I18nManager;
import org.olat.core.util.i18n.I18nModule;
import org.olat.core.util.resource.OresHelper;
import org.olat.core.util.vfs.LocalFileImpl;
import org.olat.core.util.vfs.VFSManager;
import org.olat.modules.coach.reports.DefaultReportConfigurationAccessSecurityCallback;
import org.olat.modules.coach.reports.ReportConfiguration;
import org.olat.modules.coach.reports.ReportConfigurationAccessSecurityCallback;
import org.olat.modules.coach.reports.ReportParameterDefinition;
import org.olat.modules.coach.reports.ReportParameterName;
import org.olat.modules.coach.reports.ReportParameters;
import org.olat.modules.coach.reports.ReportParametersFormatter;
import org.olat.modules.coach.reports.ReportRestAccessProvider;
import org.olat.modules.coach.reports.ReportScope;
import org.olat.modules.coach.reports.ReportTemplatesRegistry;
import org.olat.modules.coach.reports.ReportTimeRange;
import org.olat.modules.coach.reports.restapi.ReportParametersMapper.MappingResult;
import org.olat.modules.curriculum.CurriculumReportConfiguration;
import org.olat.repository.LifecycleModule;
import org.olat.repository.manager.RepositoryEntryLifecycleDAO;
import org.olat.repository.model.RepositoryEntryLifecycle;
import org.olat.restapi.RestModule;
import org.olat.restapi.audit.ApiAuditLogService;
import org.olat.restapi.security.RestSecurityHelper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Lists the report templates of the Course Planner and of the coaching tool,
 * starts reports and delivers their Excel files. A caller only sees and
 * downloads its own reports. The reports started here are not listed in
 * the user interface.
 *
 * Initial date: 4 Dec 2026<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 */
@Tag(name = "Reports")
@Component
@Path("reports")
public class ReportsWebService {

	private static final Logger log = Tracing.createLoggerFor(ReportsWebService.class);

	/** Prefix of the sub-path of the exports started through REST */
	public static final String REST_SUB_PATH_PREFIX = ReportRestAccessProvider.REST_SUB_PATH_PREFIX;
	/** Maximum number of reports not finished at the same time, per caller */
	public static final int MAX_UNFINISHED_EXPORTS = 3;
	/** Margin of the next "changed since" value before the start of the report */
	public static final int NEXT_CHANGED_SINCE_MARGIN_MINUTES = 10;

	private static final String XLSX_MEDIA_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

	@Autowired
	private I18nModule i18nModule;
	@Autowired
	private ExportManager exportManager;
	@Autowired
	private LifecycleModule lifecycleModule;
	@Autowired
	private ReportTemplatesRegistry templatesRegistry;
	@Autowired
	private RepositoryEntryLifecycleDAO lifecycleDao;
	@Autowired
	private CoordinatorManager coordinatorManager;
	@Autowired
	private List<ReportConfiguration> reportConfigurations;
	@Autowired(required = false)
	private List<ReportRestAccessProvider> accessProviders;

	@GET
	@Operation(summary = "List the report templates",
		description = "List the report templates the caller may start, with their parameters.")
	@ApiResponse(responseCode = "200", description = "The templates", content = {
			@Content(mediaType = "application/json", schema = @Schema(implementation = ReportTemplateVOes.class)),
			@Content(mediaType = "application/xml", schema = @Schema(implementation = ReportTemplateVOes.class)) })
	@ApiResponse(responseCode = "401", description = "Not authenticated")
	@Produces({ MediaType.APPLICATION_JSON, MediaType.APPLICATION_XML })
	public Response getTemplates(@Context HttpServletRequest request) {
		ReportsAccess access = createAccess(request);
		Locale locale = RestSecurityHelper.getLocale(request);
		List<RepositoryEntryLifecycle> timePeriods = getTimePeriods();

		List<ReportTemplateVO> templates = reportConfigurations.stream()
				.filter(access::hasAccess)
				.sorted(Comparator.comparingInt(ReportConfiguration::getOrder))
				.map(template -> toVO(template, timePeriods, locale))
				.toList();

		ReportTemplateVOes voes = new ReportTemplateVOes();
		voes.setTemplates(new ArrayList<>(templates));
		return Response.ok(voes).build();
	}

	@GET
	@Path("exports")
	@Operation(summary = "List the own reports",
		description = "List the reports the caller started through REST and which didn't expire, the newest first.")
	@ApiResponse(responseCode = "200", description = "The reports", content = {
			@Content(mediaType = "application/json", schema = @Schema(implementation = ReportExportVOes.class)),
			@Content(mediaType = "application/xml", schema = @Schema(implementation = ReportExportVOes.class)) })
	@ApiResponse(responseCode = "401", description = "Not authenticated")
	@Produces({ MediaType.APPLICATION_JSON, MediaType.APPLICATION_XML })
	public Response getExports(@QueryParam("templateId") @Parameter(description = "Only the reports of this template") String templateId,
			@Context HttpServletRequest request) {
		Identity identity = RestSecurityHelper.getIdentity(request);
		boolean withTemplate = StringHelper.containsNonWhitespace(templateId);
		String prefix = withTemplate ? subPath(templateId) : REST_SUB_PATH_PREFIX;

		List<ExportMetadata> exports = exportManager.getExports(identity, prefix, new Date());
		List<ReportExportVO> exportVoes = exports.stream()
				// The prefix of a template matches the identifiers which start with it
				.filter(export -> !withTemplate || subPath(templateId).equals(export.getSubIdent()))
				.map(this::toVO)
				.toList();

		ReportExportVOes voes = new ReportExportVOes();
		voes.setExports(new ArrayList<>(exportVoes));
		return Response.ok(voes).build();
	}

	@GET
	@Path("exports/{exportKey}")
	@Operation(summary = "Get the status of a report",
		description = "Get the status of an own report: pending, running, done or failed.")
	@ApiResponse(responseCode = "200", description = "The report", content = {
			@Content(mediaType = "application/json", schema = @Schema(implementation = ReportExportVO.class)),
			@Content(mediaType = "application/xml", schema = @Schema(implementation = ReportExportVO.class)) })
	@ApiResponse(responseCode = "401", description = "Not authenticated")
	@ApiResponse(responseCode = "404", description = "No own report with this key, or the report expired", content = {
			@Content(mediaType = "application/json", schema = @Schema(implementation = ReportErrorVO.class)) })
	@Produces({ MediaType.APPLICATION_JSON, MediaType.APPLICATION_XML })
	public Response getExport(@PathParam("exportKey") @Parameter(description = "The key of the report") Long exportKey,
			@Context HttpServletRequest request) {
		forceAudit(request);
		ExportMetadata export = loadOwnExport(exportKey, request);
		if(export == null) {
			return notFound();
		}
		return Response.ok(toVO(export)).build();
	}

	@GET
	@Path("exports/{exportKey}/file")
	@Operation(summary = "Download the Excel file of a report",
		description = "Download the Excel file of an own report with the status done.")
	@ApiResponse(responseCode = "200", description = "The Excel file", content = {
			@Content(mediaType = XLSX_MEDIA_TYPE) })
	@ApiResponse(responseCode = "401", description = "Not authenticated")
	@ApiResponse(responseCode = "404", description = "No own report with this key, or the report expired", content = {
			@Content(mediaType = "application/json", schema = @Schema(implementation = ReportErrorVO.class)) })
	@ApiResponse(responseCode = "409", description = "The report is not done", content = {
			@Content(mediaType = "application/json", schema = @Schema(implementation = ReportErrorVO.class)) })
	@Produces({ XLSX_MEDIA_TYPE, MediaType.APPLICATION_JSON })
	public Response getExportFile(@PathParam("exportKey") @Parameter(description = "The key of the report") Long exportKey,
			@Context HttpServletRequest request) {
		forceAudit(request);
		ExportMetadata export = loadOwnExport(exportKey, request);
		if(export == null) {
			return notFound();
		}

		LocalFileImpl file = getFile(export);
		if(getStatus(export, file) != ReportExportStatus.done) {
			return error(Status.CONFLICT, ReportErrorVO.EXPORT_NOT_DONE, null);
		}

		File basefile = file.getBasefile();
		StreamingOutput stream = out -> Files.copy(basefile.toPath(), out);
		CacheControl cacheControl = new CacheControl();
		cacheControl.setNoCache(true);
		cacheControl.setNoStore(true);
		return Response.ok(stream, XLSX_MEDIA_TYPE)
				.header("Content-Disposition", "attachment; filename*=UTF-8''" + StringHelper.urlEncodeUTF8(export.getFilename()))
				.header("Content-Length", Long.toString(basefile.length()))
				.cacheControl(cacheControl)
				.build();
	}

	@DELETE
	@Path("exports/{exportKey}")
	@Operation(summary = "Delete a report",
		description = "Delete an own report. An unfinished report is cancelled. The report is gone at once.")
	@ApiResponse(responseCode = "200", description = "The report is deleted")
	@ApiResponse(responseCode = "401", description = "Not authenticated")
	@ApiResponse(responseCode = "404", description = "No own report with this key, or the report expired", content = {
			@Content(mediaType = "application/json", schema = @Schema(implementation = ReportErrorVO.class)) })
	@Produces({ MediaType.APPLICATION_JSON, MediaType.APPLICATION_XML })
	public Response deleteExport(@PathParam("exportKey") @Parameter(description = "The key of the report") Long exportKey,
			@Context HttpServletRequest request) {
		forceAudit(request);
		ExportMetadata export = loadOwnExport(exportKey, request);
		if(export == null) {
			return notFound();
		}
		exportManager.deleteExportMetadata(export);
		return Response.ok().build();
	}

	@GET
	@Path("{templateId}")
	@Operation(summary = "Get a report template",
		description = "Get a report template the caller may start, with its parameters.")
	@ApiResponse(responseCode = "200", description = "The template", content = {
			@Content(mediaType = "application/json", schema = @Schema(implementation = ReportTemplateVO.class)),
			@Content(mediaType = "application/xml", schema = @Schema(implementation = ReportTemplateVO.class)) })
	@ApiResponse(responseCode = "401", description = "Not authenticated")
	@ApiResponse(responseCode = "403", description = "The caller may not start this template")
	@ApiResponse(responseCode = "404", description = "The template doesn't exist")
	@Produces({ MediaType.APPLICATION_JSON, MediaType.APPLICATION_XML })
	public Response getTemplate(@PathParam("templateId") @Parameter(description = "The identifier of the template") String templateId,
			@Context HttpServletRequest request) {
		ReportConfiguration template = templatesRegistry.getTemplate(templateId);
		if(template == null) {
			return error(Status.NOT_FOUND, ReportErrorVO.TEMPLATE_NOT_FOUND, null);
		}
		ReportsAccess access = createAccess(request);
		if(!access.hasAccess(template)) {
			return Response.serverError().status(Status.FORBIDDEN).build();
		}
		Locale locale = RestSecurityHelper.getLocale(request);
		return Response.ok(toVO(template, getTimePeriods(), locale)).build();
	}

	@POST
	@Path("{templateId}/exports")
	@Operation(summary = "Start a report",
		description = """
			Start a report with the same parameters as in the dialog of the user interface,
			plus the language. Check the status of the report until it's done, then download the file.
			A caller runs at most 3 reports at the same time. The reports are deleted after 2 days.""")
	@ApiResponse(responseCode = "200", description = "The report is started", content = {
			@Content(mediaType = "application/json", schema = @Schema(implementation = ReportExportVO.class)),
			@Content(mediaType = "application/xml", schema = @Schema(implementation = ReportExportVO.class)) })
	@ApiResponse(responseCode = "400", description = "A parameter is invalid", content = {
			@Content(mediaType = "application/json", schema = @Schema(implementation = ReportErrorVO.class)) })
	@ApiResponse(responseCode = "401", description = "Not authenticated")
	@ApiResponse(responseCode = "403", description = "The caller may not start this template")
	@ApiResponse(responseCode = "404", description = "The template doesn't exist")
	@ApiResponse(responseCode = "429", description = "Too many reports running", content = {
			@Content(mediaType = "application/json", schema = @Schema(implementation = ReportErrorVO.class)) })
	@Consumes({ MediaType.APPLICATION_JSON, MediaType.APPLICATION_XML })
	@Produces({ MediaType.APPLICATION_JSON, MediaType.APPLICATION_XML })
	public Response startExport(@PathParam("templateId") @Parameter(description = "The identifier of the template") String templateId,
			ReportParametersVO parametersVo, @Context HttpServletRequest request) {
		ReportConfiguration template = templatesRegistry.getTemplate(templateId);
		if(template == null) {
			return error(Status.NOT_FOUND, ReportErrorVO.TEMPLATE_NOT_FOUND, null);
		}
		ReportsAccess access = createAccess(request);
		if(!access.hasAccess(template)) {
			return Response.serverError().status(Status.FORBIDDEN).build();
		}

		Date now = new Date();
		List<Long> timePeriodKeys = getTimePeriods().stream()
				.map(RepositoryEntryLifecycle::getKey)
				.toList();
		ReportParametersMapper mapper = new ReportParametersMapper(template.getParameterDefinitions(),
				timePeriodKeys, i18nModule.getEnabledLanguageKeys(), ZoneId.systemDefault());
		MappingResult result = mapper.map(parametersVo, now);
		if(!result.isValid()) {
			return error(Status.BAD_REQUEST, ReportErrorVO.PARAMETER_INVALID, result.invalidParameter());
		}

		ReportParameters params = result.params();
		params.setReferenceDate(now);
		params.setScope(access.getScope(template));
		Locale locale = result.language() == null
				? RestSecurityHelper.getLocale(request)
				: I18nManager.getInstance().getLocaleOrDefault(result.language());

		Identity identity = access.identity();
		OLATResourceable lockOres = OresHelper.createOLATResourceableInstance("ReportsRest", identity.getKey());
		StartResult start = coordinatorManager.getCoordinator().getSyncer()
				.doInSync(lockOres, () -> doStartExport(identity, template, params, locale, now));
		if(start.errorCode() != null) {
			return error(Status.TOO_MANY_REQUESTS, start.errorCode(), null);
		}
		return Response.ok(toVO(start.export())).build();
	}

	/**
	 * Checks the limits and starts the report. Runs under a cluster-wide lock
	 * of the caller, parallel calls cannot pass the limits.
	 */
	private StartResult doStartExport(Identity identity, ReportConfiguration template, ReportParameters params,
			Locale locale, Date now) {
		if(exportManager.countUnfinishedExports(identity, REST_SUB_PATH_PREFIX) >= MAX_UNFINISHED_EXPORTS) {
			return new StartResult(null, ReportErrorVO.EXPORT_LIMIT);
		}

		String name = template.getName(locale);
		String fileName = StringHelper.transformDisplayNameToFileSystemName(name) + "_"
				+ Formatter.formatDatetimeFilesystemSave(now) + ".xlsx";
		ReportParametersFormatter parametersFormatter = new ReportParametersFormatter(locale);
		String title = parametersFormatter.formatTitle(name, params, now);
		String description = parametersFormatter.formatDescription(template, params, now);
		Date expirationDate = DateUtils.addDays(now, RestReportTask.REST_RETENTION_DAYS);
		ArchiveType type = template instanceof CurriculumReportConfiguration
				? ArchiveType.COURSEPLANNER
				: ArchiveType.COACHING;
		String url = Settings.getServerContextPathURI();

		RestReportTask task = new RestReportTask(title, identity, locale, template.getId(), params);
		ExportMetadata export = exportManager.startExport(task, title, description, url, fileName, type,
				expirationDate, true, subPath(template.getId()), identity);
		log.info("Report started through REST: {} by {} with scope {}", template.getId(), identity.getKey(), params.getScope());
		return new StartResult(export, null);
	}

	private ReportsAccess createAccess(HttpServletRequest request) {
		UserRequest ureq = getUserRequest(request);
		Identity identity = ureq.getIdentity();
		Roles roles = ureq.getUserSession().getRoles();
		String authProvider = ureq.getUserSession().getSessionInfo() == null
				? null : ureq.getUserSession().getSessionInfo().getAuthProvider();
		boolean reportRestUser = RestModule.RESTAPI_AUTH.equals(authProvider) && isReportRestUser(identity) && !roles.isMoreThanUser();

		ReportConfigurationAccessSecurityCallback curriculumCallback = new RestReportAccessSecurityCallback(
				new DefaultReportConfigurationAccessSecurityCallback(identity, roles, false, true, true), reportRestUser);
		// The members of the list "Reports via REST" have no access to the coaching reports
		ReportConfigurationAccessSecurityCallback coachingCallback = new RestReportAccessSecurityCallback(
				new DefaultReportConfigurationAccessSecurityCallback(identity, roles, true, false, false), false);
		return new ReportsAccess(identity, reportRestUser, curriculumCallback, coachingCallback);
	}

	/**
	 * Exactly one provider is valid. None or more than one, or an error, means no access.
	 */
	private boolean isReportRestUser(Identity identity) {
		if(accessProviders == null || accessProviders.isEmpty()) {
			return false;
		}
		if(accessProviders.size() > 1) {
			log.error("More than one provider of the reports REST access, access denied: {}", accessProviders.size());
			return false;
		}
		try {
			return accessProviders.get(0).isReportRestUser(identity);
		} catch (Exception e) {
			log.error("Cannot check the reports REST access of {}", identity.getKey(), e);
			return false;
		}
	}

	/**
	 * Missing, foreign, expired and not REST exports give the same answer.
	 */
	private ExportMetadata loadOwnExport(Long exportKey, HttpServletRequest request) {
		if(exportKey == null) {
			return null;
		}
		Identity identity = RestSecurityHelper.getIdentity(request);
		ExportMetadata export = exportManager.getExportMetadataByKey(exportKey);
		if(export == null
				|| export.getCreator() == null
				|| !export.getCreator().getKey().equals(identity.getKey())
				|| export.getSubIdent() == null
				|| !export.getSubIdent().startsWith(REST_SUB_PATH_PREFIX)
				|| (export.getExpirationDate() != null && export.getExpirationDate().before(new Date()))) {
			return null;
		}
		return export;
	}

	private void forceAudit(HttpServletRequest request) {
		request.setAttribute(ApiAuditLogService.REQ_ATTR_FORCE, Boolean.TRUE);
	}

	private List<RepositoryEntryLifecycle> getTimePeriods() {
		return lifecycleModule.isEnabled() ? lifecycleDao.loadPublicLifecycle() : List.of();
	}

	private static String subPath(String templateId) {
		return REST_SUB_PATH_PREFIX + templateId;
	}

	private static LocalFileImpl getFile(ExportMetadata export) {
		if(!StringHelper.containsNonWhitespace(export.getFilePath())) {
			return null;
		}
		LocalFileImpl file = VFSManager.olatRootLeaf(export.getFilePath());
		return file.exists() ? file : null;
	}

	private static ReportExportStatus getStatus(ExportMetadata export, LocalFileImpl file) {
		return ReportExportStatus.valueOf(export.getTask(), file != null);
	}

	private ReportExportVO toVO(ExportMetadata export) {
		LocalFileImpl file = getFile(export);
		ReportExportStatus status = getStatus(export, file);

		ReportExportVO vo = new ReportExportVO();
		vo.setKey(export.getKey());
		vo.setTemplateId(export.getSubIdent().substring(REST_SUB_PATH_PREFIX.length()));
		vo.setTitle(export.getTitle());
		vo.setFilename(export.getFilename());
		vo.setStatus(status.name());
		vo.setCreationDate(formatDateTime(export.getCreationDate()));
		vo.setExpirationDate(formatDateTime(export.getExpirationDate()));
		if(export.getCreationDate() != null) {
			Date nextChangedSince = DateUtils.addMinutes(export.getCreationDate(), -NEXT_CHANGED_SINCE_MARGIN_MINUTES);
			vo.setNextChangedSince(formatDateTime(nextChangedSince));
		}
		if(status == ReportExportStatus.done) {
			vo.setFileSize(Long.valueOf(file.getSize()));
		}
		return vo;
	}

	private static String formatDateTime(Date date) {
		if(date == null) {
			return null;
		}
		return OffsetDateTime.ofInstant(date.toInstant(), ZoneId.systemDefault())
				.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
	}

	private ReportTemplateVO toVO(ReportConfiguration template, List<RepositoryEntryLifecycle> timePeriods, Locale locale) {
		ReportTemplateVO vo = new ReportTemplateVO();
		vo.setId(template.getId());
		vo.setName(template.getName(locale));
		vo.setDescription(template.getDescription(locale));
		vo.setCategory(template.getCategory(locale));
		vo.setContext(template instanceof CurriculumReportConfiguration
				? ReportTemplateVO.CONTEXT_COURSE_PLANNER
				: ReportTemplateVO.CONTEXT_COACHING);

		ReportParametersFormatter formatter = new ReportParametersFormatter(locale);
		List<ReportParameterDefinitionVO> parameters = new ArrayList<>();
		for(ReportParameterDefinition definition:template.getParameterDefinitions()) {
			if(definition.name() == ReportParameterName.timeRange) {
				parameters.addAll(toTimeRangeVOs(definition, timePeriods, formatter));
			} else if(definition.name() == ReportParameterName.changedSince) {
				parameters.add(new ReportParameterDefinitionVO(ReportParametersMapper.PARAM_CHANGED_SINCE,
						ReportParameterDefinitionVO.TYPE_DATETIME, null, false, null));
			}
		}
		parameters.add(toLanguageVO(locale));
		vo.setParameters(parameters);
		return vo;
	}

	private List<ReportParameterDefinitionVO> toTimeRangeVOs(ReportParameterDefinition definition,
			List<RepositoryEntryLifecycle> timePeriods, ReportParametersFormatter formatter) {
		List<ReportParameterDefinitionVO> parameters = new ArrayList<>(4);

		String defaultTimeRange = definition.defaultTimeRange() == null ? null : definition.defaultTimeRange().name();
		ReportParameterDefinitionVO timeRangeVo = new ReportParameterDefinitionVO(ReportParametersMapper.PARAM_TIME_RANGE,
				ReportParameterDefinitionVO.TYPE_PRESET, defaultTimeRange, false, null);
		for(ReportTimeRange timeRange:ReportTimeRange.values()) {
			if(timeRange != ReportTimeRange.timePeriod || !timePeriods.isEmpty()) {
				timeRangeVo.getValues().add(new ReportParameterValueVO(timeRange.name(), formatter.formatTimeRangeLabel(timeRange)));
			}
		}
		parameters.add(timeRangeVo);

		parameters.add(new ReportParameterDefinitionVO(ReportParametersMapper.PARAM_FROM,
				ReportParameterDefinitionVO.TYPE_DATE, null, true, ReportTimeRange.custom.name()));
		parameters.add(new ReportParameterDefinitionVO(ReportParametersMapper.PARAM_TO,
				ReportParameterDefinitionVO.TYPE_DATE, null, true, ReportTimeRange.custom.name()));

		if(!timePeriods.isEmpty()) {
			ReportParameterDefinitionVO timePeriodVo = new ReportParameterDefinitionVO(ReportParametersMapper.PARAM_TIME_PERIOD_KEY,
					ReportParameterDefinitionVO.TYPE_KEY, null, true, ReportTimeRange.timePeriod.name());
			for(RepositoryEntryLifecycle timePeriod:timePeriods) {
				String label = StringHelper.containsNonWhitespace(timePeriod.getLabel())
						? timePeriod.getLabel() : timePeriod.getSoftKey();
				timePeriodVo.getValues().add(new ReportParameterValueVO(timePeriod.getKey().toString(), label));
			}
			parameters.add(timePeriodVo);
		}
		return parameters;
	}

	private ReportParameterDefinitionVO toLanguageVO(Locale locale) {
		Set<String> enabledLanguages = i18nModule.getEnabledLanguageKeys().stream()
				.collect(Collectors.toCollection(TreeSet::new));
		String defaultLanguage = enabledLanguages.contains(locale.toString()) ? locale.toString() : null;
		ReportParameterDefinitionVO languageVo = new ReportParameterDefinitionVO(ReportParametersMapper.PARAM_LANGUAGE,
				ReportParameterDefinitionVO.TYPE_LANGUAGE, defaultLanguage, false, null);
		for(String language:enabledLanguages) {
			Locale languageLocale = I18nManager.getInstance().getLocaleOrNull(language);
			String label = languageLocale == null ? language : languageLocale.getDisplayName(locale);
			languageVo.getValues().add(new ReportParameterValueVO(language, label));
		}
		return languageVo;
	}

	private static Response notFound() {
		return error(Status.NOT_FOUND, ReportErrorVO.EXPORT_NOT_FOUND, null);
	}

	private static Response error(Status status, String code, String parameter) {
		ReportErrorVO error = new ReportErrorVO(code, parameter, status.getStatusCode());
		return Response.status(status).entity(error).type(MediaType.APPLICATION_JSON).build();
	}

	private record StartResult(ExportMetadata export, String errorCode) {
		//
	}

	/**
	 * The rights of the caller, computed once per request.
	 */
	private record ReportsAccess(Identity identity, boolean reportRestUser,
			ReportConfigurationAccessSecurityCallback curriculumCallback,
			ReportConfigurationAccessSecurityCallback coachingCallback) {

		boolean hasAccess(ReportConfiguration template) {
			return template instanceof CurriculumReportConfiguration
					? template.hasAccess(curriculumCallback)
					: template.hasAccess(coachingCallback);
		}

		/**
		 * The data of the entire system only for the Course Planner templates and
		 * the members of the list "Reports via REST" with an API key.
		 */
		ReportScope getScope(ReportConfiguration template) {
			return reportRestUser && template instanceof CurriculumReportConfiguration
					? ReportScope.INSTANCE
					: ReportScope.USER;
		}
	}
}
