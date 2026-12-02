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
package org.olat.modules.edusharing;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.ReadableByteChannel;
import java.nio.channels.WritableByteChannel;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.apache.logging.log4j.Logger;
import org.olat.core.dispatcher.Dispatcher;
import org.olat.core.dispatcher.DispatcherModule;
import org.olat.core.dispatcher.mapper.MapperService;
import org.olat.core.dispatcher.mapper.manager.MapperKey;
import org.olat.core.gui.UserRequest;
import org.olat.core.gui.UserRequestImpl;
import org.olat.core.gui.translator.Translator;
import org.olat.core.helpers.Settings;
import org.olat.core.id.Identity;
import org.olat.core.id.OLATResourceable;
import org.olat.core.id.Roles;
import org.olat.core.logging.Tracing;
import org.olat.core.util.StringHelper;
import org.olat.core.util.UserSession;
import org.olat.core.util.Util;
import org.olat.core.util.WebappHelper;
import org.olat.core.util.resource.OresHelper;
import org.olat.modules.edusharing.manager.EdusharingHtmlSanitizer;
import org.olat.modules.edusharing.model.SearchResult;
import org.olat.modules.edusharing.ui.EdusharingUIFactory;
import org.olat.repository.RepositoryEntry;
import org.olat.repository.RepositoryEntryStatusEnum;
import org.olat.repository.RepositoryManager;
import org.olat.repository.ui.settings.RepositoryEdusharingProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 
 * Initial date: 30 Nov 2018<br>
 * @author uhensler, urs.hensler@frentix.com, http://www.frentix.com
 *
 */
@Service
public class EdusharingDispatcher implements Dispatcher {
	
	private static final Logger log = Tracing.createLoggerFor(EdusharingDispatcher.class);
	
	private static final String EDUSHARING_PATH = "edusharing";
	private static final String METADATA_PATH = "metadata";
	private static final String SEARCH_PATH = "search";
	private static final String SEARCH_CALLBACK_PATH = "searchcallback";
	static final String LMS_INLINE_HELPER_SCRIPT = "{{{LMS_INLINE_HELPER_SCRIPT}}}";
	private static final String ALLOWED_ENTRY_KEYS = "edusharing.allowed.entry.keys";
	private static final Set<String> PREVIEW_IMAGE_TYPES = Set.of("image/png", "image/jpeg", "image/gif", "image/webp", "image/svg+xml");
	private static final String PREVIEW_CSP = "sandbox; default-src 'none'; style-src 'unsafe-inline'";
	
	@Autowired
	private EdusharingModule edusharingModule;
	@Autowired
	private EdusharingService edusharingService;
	@Autowired
	private EdusharingConversionService conversionService;
	@Autowired
	private RepositoryManager repositoryManager;
	@Autowired
	private MapperService mapperService;
	
	private volatile EdusharingHtmlSanitizer sanitizer;
	private volatile String sanitizerConfig;
	
	public static final String getMetadataUrl() {
		return getBaseUrl().append(METADATA_PATH).toString();
	}

	public static final String getSearchUrl() {
		return getBaseUrl().append(SEARCH_PATH).toString();
	}
	
	public static final String getSearchCallbackUrl() {
		return getBaseUrl().append(SEARCH_CALLBACK_PATH).toString();
	}

	static boolean isPreviewImage(String mimeType) {
		return StringHelper.containsNonWhitespace(mimeType)
				&& PREVIEW_IMAGE_TYPES.contains(mimeType.split(";")[0].trim().toLowerCase(Locale.ROOT));
	}
	
	private static String getGoToUrl(String identifier) {
		return getBaseUrl().append("goto?identifier=").append(StringHelper.urlEncodeUTF8(identifier)).toString();
	}
	
	public static String getGoToPath() {
		return WebappHelper.getServletContextPath() + "/" + EDUSHARING_PATH + "/goto";
	}
	
	private static StringBuilder getBaseUrl() {
		return new StringBuilder()
				.append(Settings.getServerContextPathURI())
				.append("/")
				.append(EDUSHARING_PATH)
				.append("/");
	}
	
	@Override
	public void execute(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
		if (!edusharingModule.isEnabled()) {
			response.setStatus(HttpServletResponse.SC_NOT_FOUND);
			response.setContentType("text/plain");
			return;
		}
		
		UserRequest ureq = null;
		try{
			//upon creation URL is checked for
			ureq = new UserRequestImpl("edusharing", request, response);
		} catch(NumberFormatException nfe) {
			DispatcherModule.sendBadRequest(request.getPathInfo(), response);
			return;
		}

		try {
			String command = getCommand(request);
			if (METADATA_PATH.equals(command)) {
				buildMetadata(ureq, response);
			} else if (ureq.getUserSession().isAuthenticated()) {
				switch (command) {
				case "search":
					redirectToSearch(ureq, response);
					break;
				case SEARCH_CALLBACK_PATH:
					buildSearchCallback(ureq, response);
					break;
				case "preview":
					buildPreview(ureq, response);
					break;
				case "render":
					buildRender(ureq, response);
					break;
				case "frame":
					redirectToFrame(ureq, response);
					break;
				case "goto":
					buildGoTo(ureq, response);
					break;
				default:
					response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
				}
			} else {
				response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
			}
		} catch (Exception e) {
			log.error("", e);
			response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
		}
	}

	private String getCommand(HttpServletRequest request) {
		String uriPrefix = DispatcherModule.getLegacyUriPrefix(request);
		final String origUri = request.getRequestURI();
		String encodedRestPart = origUri.substring(uriPrefix.length());
		String restPart = encodedRestPart;
		try {
			restPart = URLDecoder.decode(encodedRestPart, "UTF8");
		} catch (UnsupportedEncodingException e) {
			log.error("Unsupported encoding", e);
		}
		
		String[] split = restPart.split("/");
		if (split.length >= 1) {
			return split[0];
		}
		return null;
	}

	/**
	 * Metadata to register OpenOLAT as application in edu-sharing.
	 *
	 * @param ureq
	 * @param response
	 * @throws IOException 
	 */
	private void buildMetadata(UserRequest ureq, HttpServletResponse response) throws Exception {
		Properties properties = edusharingService.getConfigForRegistration();
		properties.storeToXML(
				response.getOutputStream(),
				"Generated by OpenOlat on " + LocalDateTime.now(),
				"UTF-8");
	}
	
	private void redirectToSearch(UserRequest ureq, HttpServletResponse response) {
		if (ureq.getUserSession().isContentDelivery()) {
			response.setStatus(HttpServletResponse.SC_FORBIDDEN);
			return;
		}
		String language = ureq.getLocale().getLanguage();
		Ticket ticket = edusharingService.getTicket(ureq.getIdentity());
		
		String reurl = ureq.getParameter("reurl");
		if (!StringHelper.containsNonWhitespace(reurl)) {
			reurl = getSearchCallbackUrl();
		}
		
		String url = new StringBuilder()
				.append(edusharingModule.getBaseUrl())
				.append("components/search")
				.append("?locale=").append(language)
				.append("&ticket=").append(ticket.getTooken())
				.append("&reurl=").append(reurl)
				.toString();
		
		log.debug("edu-sharing start search {}", url);
		DispatcherModule.redirectTo(response, url);
	}

	private void buildSearchCallback(UserRequest ureq, HttpServletResponse response) throws IOException {
		if (ureq.getUserSession().isContentDelivery()) {
			response.setStatus(HttpServletResponse.SC_FORBIDDEN);
			return;
		}
		log.debug("edu-sharing search callback url: " + ureq.getHttpReq().getRequestURL() + "?" + ureq.getHttpReq().getQueryString());
		
		SearchResult result = conversionService.toSearchResult(ureq);
		String json = conversionService.toJson(result);
		log.debug("edu-sharing search callback: {}", json);
		
		StringBuilder sb = new StringBuilder();
		sb.append("<!DOCTYPE html>");
		sb.append("<html>");
		sb.append("<head>");
		sb.append("<meta charset=\"UTF-8\">");
		sb.append("<script>");
		sb.append("  (function() {");
		sb.append(" \"use strict\";");
		sb.append(" window.parent.postMessage({ mceAction: \"mceEdusharingContent\", params: ").append(json).append("})}());");
		sb.append("</script>");
		sb.append("</head>");
		sb.append("<body />");
		sb.append("</html>");

		response.setStatus(HttpServletResponse.SC_OK);
		response.setContentType("text/html");
		response.getWriter().write(sb.toString());
		response.getWriter().flush();
		response.getWriter().close();
	}

	private void buildPreview(UserRequest ureq, HttpServletResponse response) throws Exception {
		log.debug("edu-sharing preview url: " + ureq.getHttpReq().getRequestURL() + "?" + ureq.getHttpReq().getQueryString());
		
		String objectUrl = ureq.getParameter("objectUrl");
		Ticket ticket = edusharingService.getTicket(ureq.getIdentity());
		if (ticket == null) {
			response.setStatus(HttpServletResponse.SC_NOT_FOUND);
			return;
		}
		
		try (EdusharingResponse edusharingResponse = edusharingService.getPreview(ticket, objectUrl)) {
			if (edusharingResponse.hasContent() && !isPreviewImage(edusharingResponse.getMimeType())) {
				response.setStatus(HttpServletResponse.SC_UNSUPPORTED_MEDIA_TYPE);
				return;
			}
			response.setStatus(edusharingResponse.getStatus());
			if (edusharingResponse.hasContent()) {
				response.setContentType(edusharingResponse.getMimeType());
				response.setHeader("Content-Security-Policy", PREVIEW_CSP);
				response.setContentLengthLong(edusharingResponse.getContentLength());
				stream(edusharingResponse.getContent(), response.getOutputStream());
			}
		}
	}

	private void buildRender(UserRequest ureq, HttpServletResponse response) throws Exception {
		log.debug("edu-sharing render url: " + ureq.getHttpReq().getRequestURL() + "?" + ureq.getHttpReq().getQueryString());
		
		String identifier = ureq.getParameter("identifier");
		String version = ureq.getParameter("version");
		String width = ureq.getParameter("width");
		String height = ureq.getParameter("height");
		Identity viewer = ureq.getUserSession().getIdentity();
		Locale locale = ureq.getLocale();
		String language = locale.getLanguage();
		
		EdusharingUsage usage = loadUsage(ureq.getIdentity(), ureq.getUserSession().getRoles(), ureq.getUserSession(), identifier);
		if (usage != null && !isAllowed(ureq.getIdentity(), ureq.getUserSession().getRoles(), ureq.getUserSession(), usage)) {
			response.setStatus(HttpServletResponse.SC_FORBIDDEN);
			return;
		}
		
		try (EdusharingResponse edusharingResponse = edusharingService.getRendered(viewer, usage, version, width, height, language)) {
			response.setStatus(edusharingResponse.getStatus());
			if (edusharingResponse.hasContent()) {
				String html = new String(edusharingResponse.getContent().readAllBytes(), StandardCharsets.UTF_8)
						.replace(LMS_INLINE_HELPER_SCRIPT, getGoToUrl(identifier));
				if (ureq.getUserSession().isContentDelivery()) {
					byte[] raw = html.getBytes(StandardCharsets.UTF_8);
					response.setContentType(edusharingResponse.getMimeType());
					response.setContentLength(raw.length);
					response.getOutputStream().write(raw);
					return;
				}
				byte[] sanitized = getSanitizer().sanitize(html).getBytes(StandardCharsets.UTF_8);
				response.setContentType("text/html;charset=UTF-8");
				response.setContentLength(sanitized.length);
				response.getOutputStream().write(sanitized);
			} else {
				response.setContentType("text/plain");
				Translator translator = Util.createPackageTranslator(EdusharingUIFactory.class, locale);
				String errorText = switch (edusharingResponse.getStatus()) {
				case 401 -> translator.translate("error.render.401");
				case 404 -> translator.translate("error.render.404");
				case 500 -> translator.translate("error.render.500");
				default -> translator.translate("error.render", String.valueOf(edusharingResponse.getStatus()));
				};
				stream( new ByteArrayInputStream(errorText.getBytes(StandardCharsets.UTF_8)) , response.getOutputStream());
			}
		}
	}

	/**
	 * Course element "edu-sharing" and display mode ORIGINAL_IFRAME: registers a sandboxed
	 * mapper with the unchanged edu-sharing HTML and redirects the iFrame to the content domain.
	 */
	private void redirectToFrame(UserRequest ureq, HttpServletResponse response) {
		String identifier = ureq.getParameter("identifier");
		EdusharingUsage usage = loadUsage(ureq.getIdentity(), ureq.getUserSession().getRoles(), ureq.getUserSession(), identifier);
		if (!Settings.isContentDomainNameEnabled() || ureq.getUserSession().isContentDelivery() || usage == null) {
			response.setStatus(HttpServletResponse.SC_NOT_FOUND);
			return;
		}
		UserSession usess = ureq.getUserSession();
		if (!isAllowed(ureq.getIdentity(), usess.getRoles(), usess, usage)) {
			response.setStatus(HttpServletResponse.SC_FORBIDDEN);
			return;
		}
		
		EdusharingIFrameMapper mapper = new EdusharingIFrameMapper(ureq.getIdentity(), usage, ureq.getParameter("version"),
				ureq.getParameter("width"), ureq.getParameter("height"), ureq.getLocale().getLanguage(), getGoToUrl(identifier),
				"hide".equals(ureq.getParameter("license")), "hide".equals(ureq.getParameter("infos")));
		String mapperId = "edusharing:" + ureq.getHttpReq().getSession().getId() + ":" + identifier;
		MapperKey mapperKey = mapperService.sandbox(usess, mapperId, mapper);
		DispatcherModule.redirectTo(response, Settings.createContentServerURI() + mapperKey.getUrl()
				+ "/frame.html?token=" + mapperKey.getToken());
	}
	
	private void buildGoTo(UserRequest ureq, HttpServletResponse response) throws Exception {
		log.debug("edu-sharing go to url: " + ureq.getHttpReq().getRequestURL() + "?" + ureq.getHttpReq().getQueryString());
		
		if (ureq.getUserSession().isContentDelivery()) {
			response.setStatus(HttpServletResponse.SC_FORBIDDEN);
			return;
		}
		String identifier = ureq.getParameter("identifier");
		EdusharingUsage usage = loadUsage(ureq.getIdentity(), ureq.getUserSession().getRoles(), ureq.getUserSession(), identifier);
		if (usage == null) {
			response.setStatus(HttpServletResponse.SC_NOT_FOUND);
			return;
		}
		if (!isAllowed(ureq.getIdentity(), ureq.getUserSession().getRoles(), ureq.getUserSession(), usage)) {
			response.setStatus(HttpServletResponse.SC_FORBIDDEN);
			return;
		}
		Ticket ticket = edusharingService.getTicket(ureq.getIdentity());
		Identity viewer = ureq.getUserSession().getIdentity();
		String language = ureq.getLocale().getLanguage();
		String url = edusharingService.getRenderAsWindowUrl(ticket, viewer, usage, language);
		
		if (!StringHelper.containsNonWhitespace(url)) {
			url = edusharingModule.getBaseUrl();
		}
		log.debug("edu-sharing go to " + url);
		DispatcherModule.redirectTo(response, url);
	}
	
	EdusharingUsage loadUsage(Identity identity, Roles roles, UserSession usess, String identifier) {
		List<EdusharingUsage> usages = edusharingService.loadUsagesByIdentifier(identifier);
		return usages.stream()
				.filter(usage -> isAllowed(identity, roles, usess, usage))
				.findFirst()
				.orElse(usages.isEmpty()? null: usages.get(0));
	}
	
	/**
	 * The viewer must be allowed to open the course of the usage. The course info page
	 * is visible to everybody if the course is published and public. The allowed courses
	 * are kept in the user session, so a page with many items checks its course only once.
	 */
	boolean isAllowed(Identity identity, Roles roles, UserSession usess, EdusharingUsage usage) {
		OLATResourceable ores = usage.getOlatResourceable();
		if (!OresHelper.calculateTypeName(RepositoryEntry.class).equals(ores.getResourceableTypeName())) {
			return false;
		}
		
		Long entryKey = ores.getResourceableId();
		@SuppressWarnings("unchecked")
		Set<Long> allowedEntryKeys = (Set<Long>)usess.getEntry(ALLOWED_ENTRY_KEYS);
		if (allowedEntryKeys != null && allowedEntryKeys.contains(entryKey)) {
			return true;
		}
		
		RepositoryEntry entry = repositoryManager.lookupRepositoryEntry(entryKey);
		if (entry == null) {
			return false;
		}
		if (repositoryManager.isAllowed(identity, roles, entry).canLaunch()) {
			if (allowedEntryKeys == null) {
				allowedEntryKeys = ConcurrentHashMap.newKeySet();
				usess.putEntry(ALLOWED_ENTRY_KEYS, allowedEntryKeys);
			}
			allowedEntryKeys.add(entryKey);
			return true;
		}
		return RepositoryEdusharingProvider.SUB_PATH_INFO.equals(usage.getSubPath()) && isInfoPageVisible(entry);
	}
	
	private boolean isInfoPageVisible(RepositoryEntry entry) {
		RepositoryEntryStatusEnum status = entry.getEntryStatus();
		return entry.isPublicVisible()
				&& (status == RepositoryEntryStatusEnum.published || status == RepositoryEntryStatusEnum.closed);
	}
	
	private EdusharingHtmlSanitizer getSanitizer() {
		String config = edusharingModule.getBaseUrl() + "|" + edusharingModule.getAllowedHosts();
		if (sanitizer == null || !config.equals(sanitizerConfig)) {
			sanitizer = new EdusharingHtmlSanitizer(edusharingModule.getBaseUrl(), edusharingModule.getAllowedHostList());
			sanitizerConfig = config;
		}
		return sanitizer;
	}
	
	private static long stream(InputStream input, OutputStream output) throws IOException {
		try (
			ReadableByteChannel inputChannel = Channels.newChannel(input);
			WritableByteChannel outputChannel = Channels.newChannel(output);
		) {
			ByteBuffer buffer = ByteBuffer.allocateDirect(10240);
			long size = 0;

			while (inputChannel.read(buffer) != -1) {
				buffer.flip();
				size += outputChannel.write(buffer);
				buffer.clear();
			}
			return size;
		}
	}
	
}
