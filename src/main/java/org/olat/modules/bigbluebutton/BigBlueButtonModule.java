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
package org.olat.modules.bigbluebutton;

import java.net.URI;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.ws.rs.core.UriBuilder;

import org.olat.core.configuration.AbstractSpringModule;
import org.olat.core.configuration.ConfigExport;
import org.olat.core.configuration.ConfigOnOff;
import org.olat.core.util.StringHelper;
import org.olat.core.util.coordinate.CoordinatorManager;
import org.olat.modules.bigbluebutton.manager.BigBlueButtonNativeRecordingsHandler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * 
 * Initial date: 18 mars 2020<br>
 * @author srosse, stephane.rosse@frentix.com, http://www.frentix.com
 *
 */
@Service
public class BigBlueButtonModule extends AbstractSpringModule implements ConfigOnOff {
	
	private static final String PROP_ENABLED = "vc.bigbluebutton.enabled";
	private static final String PROP_GROUP_ENABLED = "vc.bigbluebutton.groups";
	private static final String PROP_COURSE_ENABLED = "vc.bigbluebutton.courses";
	private static final String PROP_CHAT_EXAM_ENABLED = "vc.bigbluebutton.chat.exams";
	private static final String PROP_LECTURES_ENABLED = "vc.bigbluebutton.lectures";
	private static final String PROP_APPOINTMENTS_ENABLED = "vc.bigbluebutton.appointments";
	private static final String PROP_AVATAR_ENABLED = "vc.bigbluebutton.avatar";
	private static final String PROP_SECRET = "vc.bigbluebutton.secret";
	private static final String PROP_SHARED_SECRET = "vc.bigbluebutton.shared.secret";
	private static final String PROP_PROTOCOL = "vc.bigbluebutton.protocol";
	private static final String PROP_PORT = "vc.bigbluebutton.port";
	private static final String PROP_BASEURL = "vc.bigbluebutton.baseurl";
	private static final String PROP_CONTEXTPATH = "vc.bigbluebutton.contextpath";
	private static final String PROP_PERMANENT_MEETING = "vc.bigbluebutton.permanent.meeting";
	private static final String PROP_ADHOC_MEETING = "vc.bigbluebutton.adhoc.meeting";
	private static final String PROP_USER_BANDWIDTH_REQUIREMENT = "vc.bigbluebutton.user.bandwidth.requirement";
	private static final String PROP_RECORDING_HANDLER_ID = "vc.bigbluebutton.recording.handler.id";
	private static final String PROP_MAX_UPLOAD_SIZE = "vc.bigbluebutton.max.upload.size";
	private static final String PROP_RECORDINGS_DEF_PERMANENT = "vc.bigbluebutton.recordings.permanent";
	private static final String PROP_MEETING_DELETION_DAYS = "vc.bigbluebutton.meeting.deletion.days";
	private static final String PROP_DEFAULT_RECORDING_PUBLICATION_SETTINGS = "vc.bigbluebutton.default.recording.publication.settings";
	
	public static final Set<String> SLIDES_MIME_TYPES = Set.of("image/jpg", "image/jpeg", "image/png", "application/pdf",
			"application/vnd.openxmlformats-officedocument.wordprocessingml.document",
			"application/vnd.openxmlformats-officedocument.presentationml.presentation",
			"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

	@Value("${vc.bigbluebutton.enabled}")
	private boolean enabled;
	
	@Value("${vc.bigbluebutton.protocol:https}")
	private String protocol;
	@Value("${vc.bigbluebutton.port:443}")
	private int port;
	@Value("${vc.bigbluebutton.baseurl}")
	private String baseUrl;
	@Value("${vc.bigbluebutton.context:/api/xml}")
	private String contextPath;
	
	@ConfigExport
	@Value("${vc.bigbluebutton.groups:true}")
	private String groupsEnabled;
	@ConfigExport
	@Value("${vc.bigbluebutton.courses:true}")
	private String coursesEnabled;
	@ConfigExport
	@Value("${vc.bigbluebutton.chat.exams:true}")
	private String chatExamsEnabled;
	@ConfigExport
	@Value("${vc.bigbluebutton.appointments:true}")
	private String appointmentsEnabled;
	@ConfigExport
	@Value("${vc.bigbluebutton.lectures:true}")
	private String lecturesEnabled;
	@Value("${vc.bigbluebutton.avatar:true}")
	private String avatarEnabled;
	@Value("${vc.bigbluebutton.secret}")
	private String secret;
	@Value("${vc.bigbluebutton.shared.secret}")
	private String sharedSecret;

	@Value("${vc.bigbluebutton.max.upload.size:100}")
	private Integer maxUploadSize;
	
	@ConfigExport
	@Value("${vc.bigbluebutton.permanent.meeting:false}")
	private String permanentMeetingEnabled;
	@ConfigExport
	@Value("${vc.bigbluebutton.adhoc.meeting:true}")
	private String adhocMeetingEnabled;
	@Value("${vc.bigbluebutton.user.bandwidth.requirement:0.4}")
	private Double userBandwidhtRequirement;
	
	@Value("${vc.http.connect.timeout:30000}")
	private int httpConnectTimeout;
	@Value("${vc.http.connect.request.timeout:30000}")
	private int httpConnectRequestTimeout;
	@Value("${vc.http.connect.socket.timeout:30000}")
	private int httpSocketTimeout;
	
	@ConfigExport
	@Value("${vc.bigbluebutton.recording.handler.id:native}")
	private String recordingHandlerId;
	@ConfigExport
	@Value("${vc.bigbluebutton.recordings.permanent:false}")
	private String recordingsPermanent;
	@ConfigExport
	@Value("${vc.bigbluebutton.meeting.deletion.days}")
	private Integer meetingDeletionDays;
	@Value("${vc.bigbluebutton.default.recording.publication.settings}")
	private String defaultRecordingPublicationSettings;

	@Autowired
	public BigBlueButtonModule(CoordinatorManager coordinatorManager) {
		super(coordinatorManager);
	}
	
	@Override
	public void init() {
		String enabledObj = getStringPropertyValue(PROP_ENABLED, true);
		if(StringHelper.containsNonWhitespace(enabledObj)) {
			enabled = "true".equals(enabledObj);
		}
		
		protocol = getStringPropertyValue(PROP_PROTOCOL, protocol);
		String portObj = getStringPropertyValue(PROP_PORT, true);
		if(StringHelper.containsNonWhitespace(portObj)) {
			port = Integer.parseInt(portObj);
		}
		baseUrl = getStringPropertyValue(PROP_BASEURL, baseUrl);
		contextPath = getStringPropertyValue(PROP_CONTEXTPATH, contextPath);
		secret = getStringPropertyValue(PROP_SECRET, secret);
		sharedSecret = getStringPropertyValue(PROP_SHARED_SECRET, sharedSecret);
		adhocMeetingEnabled = getStringPropertyValue(PROP_ADHOC_MEETING, adhocMeetingEnabled);
		permanentMeetingEnabled = getStringPropertyValue(PROP_PERMANENT_MEETING, permanentMeetingEnabled);
		
		groupsEnabled = getStringPropertyValue(PROP_GROUP_ENABLED, groupsEnabled);
		coursesEnabled = getStringPropertyValue(PROP_COURSE_ENABLED, coursesEnabled);
		chatExamsEnabled = getStringPropertyValue(PROP_CHAT_EXAM_ENABLED, chatExamsEnabled);
		appointmentsEnabled = getStringPropertyValue(PROP_APPOINTMENTS_ENABLED, appointmentsEnabled);
		lecturesEnabled = getStringPropertyValue(PROP_LECTURES_ENABLED, lecturesEnabled);
		avatarEnabled = getStringPropertyValue(PROP_AVATAR_ENABLED, avatarEnabled);

		String maxUploadSizeObj = getStringPropertyValue(PROP_MAX_UPLOAD_SIZE, maxUploadSize.toString());
		if(StringHelper.containsNonWhitespace(maxUploadSizeObj)) {
			maxUploadSize = Integer.valueOf(maxUploadSizeObj);
		}
		
		String bandwidthReqObj = getStringPropertyValue(PROP_USER_BANDWIDTH_REQUIREMENT, true);
		if(StringHelper.containsNonWhitespace(bandwidthReqObj)) {
			userBandwidhtRequirement = Double.parseDouble(bandwidthReqObj);
		}

		recordingHandlerId = getStringPropertyValue(PROP_RECORDING_HANDLER_ID, recordingHandlerId);
		recordingsPermanent = getStringPropertyValue(PROP_RECORDINGS_DEF_PERMANENT, recordingsPermanent);
		
		String meetingDeletionDaysObj = getStringPropertyValue(PROP_MEETING_DELETION_DAYS, true);
		if(StringHelper.containsNonWhitespace(meetingDeletionDaysObj)) {
			meetingDeletionDays = Integer.valueOf(meetingDeletionDaysObj);
		}

		defaultRecordingPublicationSettings = getStringPropertyValue(PROP_DEFAULT_RECORDING_PUBLICATION_SETTINGS, defaultRecordingPublicationSettings);
	}
	
	@Override
	protected void initFromChangedProperties() {
		init();
	}

	@Override
	public boolean isEnabled() {
		return enabled;
	}
	
	public void setEnabled(boolean enabled) {
		this.enabled = enabled;
		setBooleanProperty(PROP_ENABLED, enabled, true);
	}
	
	public boolean isGroupsEnabled() {
		return "true".equals(groupsEnabled);
	}

	public void setGroupsEnabled(boolean enabled) {
		groupsEnabled = enabled ? "true" : "false";
		setStringProperty(PROP_GROUP_ENABLED, groupsEnabled, true);
	}

	public boolean isCoursesEnabled() {
		return "true".equals(coursesEnabled);
	}

	public void setCoursesEnabled(boolean enabled) {
		coursesEnabled = enabled ? "true" : "false";
		setStringProperty(PROP_COURSE_ENABLED, coursesEnabled, true);
	}
	
	public boolean isChatExamsEnabled() {
		return "true".equals(chatExamsEnabled);
	}

	public void setChatExamsEnabled(boolean enabled) {
		chatExamsEnabled = enabled ? "true" : "false";
		setStringProperty(PROP_CHAT_EXAM_ENABLED, chatExamsEnabled, true);
	}

	public boolean isAppointmentsEnabled() {
		return "true".equals(appointmentsEnabled);
	}

	public void setAppointmentsEnabled(boolean enabled) {
		appointmentsEnabled = enabled ? "true" : "false";
		setStringProperty(PROP_APPOINTMENTS_ENABLED, appointmentsEnabled, true);
	}
	
	public boolean isLecturesEnabled() {
		return "true".equals(lecturesEnabled);
	}

	public void setLecturesEnabled(boolean enabled) {
		lecturesEnabled = enabled ? "true" : "false";
		setStringProperty(PROP_LECTURES_ENABLED, lecturesEnabled, true);
	}
	
	public boolean isAvatarEnabled() {
		return "true".equals(avatarEnabled);
	}

	public void setAvatarEnabled(boolean enabled) {
		avatarEnabled = enabled ? "true" : "false";
		setStringProperty(PROP_AVATAR_ENABLED, avatarEnabled, true);
	}
	
	public URI getBigBlueButtonURI() {
		if(StringHelper.containsNonWhitespace(baseUrl)) {
			UriBuilder builder = getBigBlueButtonUriBuilder();
			return builder.build();
		}
		return null;
	}
	
	public UriBuilder getBigBlueButtonUriBuilder() {
		String acProtocol = getProtocol();
		UriBuilder builder = UriBuilder.fromUri(acProtocol + "://" + getBaseUrl());
		int acPort = getPort();
		if(acPort > 0
				&& !(acPort == 443 && "https".equals(acProtocol))
				&& !(acPort == 80 && "http".equals(acProtocol))) {
			builder = builder.port(getPort());
		}
		if(StringHelper.containsNonWhitespace(getContextPath())) {
			builder = builder.path(getContextPath());
		}
		return builder;
	}
	
	public UriBuilder getBigBlueButtonHostUriBuilder() {
		String acProtocol = getProtocol();
		UriBuilder builder = UriBuilder.fromUri(acProtocol + "://" + getBaseUrl());
		int acPort = getPort();
		if(acPort > 0
				&& !(acPort == 443 && "https".equals(acProtocol))
				&& !(acPort == 80 && "http".equals(acProtocol))) {
			builder = builder.port(getPort());
		}
		return builder;
	}
	
	public void setBigBlueButtonURI(URI uri) {
		if(uri == null) {
			setBaseUrl(null);
			setContextPath(null);
			setProtocol(null);
		} else {
			String host = uri.getHost();
			setBaseUrl(host);
			int omPort = uri.getPort();
			setPort(omPort);
			String path = uri.getPath();
			if(StringHelper.containsNonWhitespace(path) && path.startsWith("/")) {
				path = path.substring(1, path.length());
			}
			setContextPath(path);
			String scheme = uri.getScheme();
			setProtocol(scheme);
		}
	}
	
	public String getBaseUrl() {
		return baseUrl;
	}

	public void setBaseUrl(String baseUrl) {
		this.baseUrl = baseUrl;
		setStringProperty(PROP_BASEURL, baseUrl, true);
	}
	
	public String getContextPath() {
		return contextPath;
	}
	
	public void setContextPath(String contextPath) {
		this.contextPath = contextPath;
		setStringProperty(PROP_CONTEXTPATH, contextPath, true);
	}
	
	public String getProtocol() {
		return protocol;
	}

	public void setProtocol(String protocol) {
		this.protocol = protocol;
		setStringProperty(PROP_PROTOCOL, protocol, true);
	}
	
	public int getPort() {
		return port;
	}

	public void setPort(int port) {
		this.port = port;
		setStringProperty(PROP_PORT, String.valueOf(port), true);
	}
	
	public String getSecret() {
		return secret;
	}
	
	public void setSecret(String secret) {
		this.secret = secret;
		setStringProperty(PROP_SECRET, secret, true);
	}

	public String getSharedSecret() {
		return sharedSecret;
	}

	public void setSharedSecret(String sharedSecret) {
		this.sharedSecret = sharedSecret;
		setStringProperty(PROP_SHARED_SECRET, sharedSecret, true);
	}

	/**
	 * 
	 * @return The max. size of the slides to upload to BigBlueButton servers
	 * 		in MB.
	 */
	public Integer getMaxUploadSize() {
		return maxUploadSize;
	}

	public void setMaxUploadSize(Integer maxUploadSize) {
		this.maxUploadSize = maxUploadSize;
		setStringProperty(PROP_MAX_UPLOAD_SIZE, maxUploadSize.toString(), true);
	}

	public Double getUserBandwidhtRequirement() {
		return userBandwidhtRequirement;
	}

	public void setUserBandwidhtRequirement(Double userBandwidhtRequirement) {
		this.userBandwidhtRequirement = userBandwidhtRequirement;
		setStringProperty(PROP_USER_BANDWIDTH_REQUIREMENT, userBandwidhtRequirement.toString(), true);
	}

	public boolean isPermanentMeetingEnabled() {
		return "true".equals(permanentMeetingEnabled);
	}

	public void setPermanentMeetingEnabled(boolean permanentMeetingEnabled) {
		this.permanentMeetingEnabled = Boolean.toString(permanentMeetingEnabled);
		setStringProperty(PROP_PERMANENT_MEETING, this.permanentMeetingEnabled, true);
	}

	public boolean isAdhocMeetingEnabled() {
		return "true".equals(adhocMeetingEnabled);
	}

	public void setAdhocMeetingEnabled(boolean adhocMeetingEnabled) {
		this.adhocMeetingEnabled = Boolean.toString(adhocMeetingEnabled);
		setStringProperty(PROP_ADHOC_MEETING, this.adhocMeetingEnabled, true);
	}
	
	public String getRecordingHandlerId() {
		return StringHelper.containsNonWhitespace(recordingHandlerId)
				? recordingHandlerId : BigBlueButtonNativeRecordingsHandler.NATIVE_RECORDING_HANDLER_ID;
	}

	public void setRecordingHandlerId(String recordingHandlerId) {
		this.recordingHandlerId = recordingHandlerId;
		setStringProperty(PROP_RECORDING_HANDLER_ID, recordingHandlerId, true);
	}

	/**
	 * Default value for the recordings references.
	 * 
	 * @return true if the recordings must be held indefinitely
	 */
	public boolean isRecordingsPermanent() {
		return "true".equals(recordingsPermanent);
	}

	public void setRecordingsPermanent(boolean permanent) {
		recordingsPermanent = permanent ? "true" : "false";
		setStringProperty(PROP_RECORDINGS_DEF_PERMANENT, recordingsPermanent, true);
	}

	public Integer getMeetingDeletionDays() {
		return meetingDeletionDays;
	}

	public void setMeetingDeletionDays(Integer meetingDeletionDays) {
		this.meetingDeletionDays = meetingDeletionDays;
		String value = meetingDeletionDays != null? meetingDeletionDays.toString(): null;
		setStringProperty(PROP_MEETING_DELETION_DAYS, value, true);
	}

	public int getHttpConnectTimeout() {
		return httpConnectTimeout;
	}

	public int getHttpConnectRequestTimeout() {
		return httpConnectRequestTimeout;
	}

	public int getHttpSocketTimeout() {
		return httpSocketTimeout;
	}
	
	public Set<BigBlueButtonRecordingsPublishedRoles> getDefaultRecordingPublicationSettings() {
		return stringToPublicationEnumSet(defaultRecordingPublicationSettings);
	}

	public BigBlueButtonRecordingsPublishedRoles[] defaultPublishValues() {
		return getDefaultRecordingPublicationSettings().toArray(new BigBlueButtonRecordingsPublishedRoles[]{});
	}

	private Set<BigBlueButtonRecordingsPublishedRoles> stringToPublicationEnumSet(String value) {
		if (!StringHelper.containsNonWhitespace(value)) {
			return Set.of();
		}
		try {
			return Arrays.stream(value.split(",")).map(BigBlueButtonRecordingsPublishedRoles::valueOf)
					.collect(Collectors.toSet());
		}  catch (IllegalArgumentException e) {
			return Set.of();
		}
	}

	public void setDefaultRecordingPublicationSettings(Set<BigBlueButtonRecordingsPublishedRoles> value) {
		this.defaultRecordingPublicationSettings = publicationEnumSetToString(value);
		setStringProperty(PROP_DEFAULT_RECORDING_PUBLICATION_SETTINGS, this.defaultRecordingPublicationSettings, true);
	}

	private String publicationEnumSetToString(Set<BigBlueButtonRecordingsPublishedRoles> value) {
		if (value == null || value.isEmpty()) {
			return "";
		}
		return value.stream().map(BigBlueButtonRecordingsPublishedRoles::name).collect(Collectors.joining(","));
	}
}
