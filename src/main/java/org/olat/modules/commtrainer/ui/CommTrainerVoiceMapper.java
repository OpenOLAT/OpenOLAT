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
package org.olat.modules.commtrainer.ui;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.apache.logging.log4j.Logger;
import org.json.JSONObject;
import org.olat.core.CoreSpringFactory;
import org.olat.core.commons.services.ai.speech.AiSpeechAudio;
import org.olat.core.dispatcher.mapper.Mapper;
import org.olat.core.gui.media.DefaultMediaResource;
import org.olat.core.gui.media.MediaResource;
import org.olat.core.helpers.Settings;
import org.olat.core.id.Identity;
import org.olat.core.logging.Tracing;
import org.olat.core.util.StringHelper;
import org.olat.core.util.UserSession;
import org.olat.core.util.http.OriginValidator;
import org.olat.core.util.session.UserSessionManager;
import org.olat.modules.commtrainer.manager.ConversationAudioPlaylist;
import org.olat.modules.commtrainer.manager.ConversationAudioStore;

/**
 * The endpoints of the voice mode of one run controller. The controller
 * registers the mapper in the user session and the mapper is deregistered
 * with the controller. The mapper is not serializable: it is never stored
 * in the database.
 * <ul>
 * <li><code>POST {mapper}/upload</code>: the recorded Learner turn as raw
 * body with the content type of the recording. The query parameter
 * <code>mode=auto</code> marks a recording of the automatic mode of the
 * browser: untrusted, it only adds a hint to the instruction of the
 * Simulated person. Answers JSON
 * <code>{"ok":true}</code> or <code>{"ok":false,"message":"..."}</code>.</li>
 * <li><code>GET {mapper}/reply/{sessionId}/{turnNumber}</code>: the audio of
 * the newest reply of the Simulated person, or 404.</li>
 * <li><code>GET {mapper}/audio/conversation.m3u</code>: the playlist of the
 * audio of the ended conversation (extended M3U), or 404.</li>
 * <li><code>GET {mapper}/audio/part/{index}</code>: one part of that
 * playlist, addressed by its index in the playlist, never by a name or a
 * path of the request; the stored type of the part, checked by its first
 * bytes when it was stored. 404 for an index out of bounds. Both audio
 * answers carry <code>Cache-Control: no-store</code> and
 * <code>nosniff</code>.</li>
 * </ul>
 * Only the identity that owns the controller can use the mapper, and only
 * from a page of this server (review M5): the browser must send
 * <code>Sec-Fetch-Site: same-origin</code>, or, without fetch metadata, an
 * <code>Origin</code> or <code>Referer</code> of the server domain. Any other
 * request gets 403, also the GET of a reply, which starts a paid synthesis.
 * An upload accepts only the types of MediaRecorder and at most
 * {@link #MAX_UPLOAD_BYTES}. Owner, origin, type, size, phase, busy flag and
 * upload budget are checked before the body is read. The first bytes of the
 * body must match the declared type, before the handler counts the upload
 * and calls the provider. The audio types are not types that a cross-site
 * HTML form can send either.
 *
 * Initial date: 2026-11-19<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerVoiceMapper implements Mapper {

	private static final Logger log = Tracing.createLoggerFor(CommTrainerVoiceMapper.class);

	public static final String PATH_UPLOAD = "/upload";
	public static final String PATH_AUDIO = "/audio/";
	public static final String PATH_PLAYLIST = PATH_AUDIO + ConversationAudioPlaylist.FILE_NAME;
	/** The type of the playlist file */
	static final String PLAYLIST_TYPE = "audio/x-mpegurl; charset=UTF-8";
	/** The query parameter of the upload that marks a recording of the automatic mode */
	public static final String PARAM_MODE = "mode";
	/** The only value of {@link #PARAM_MODE} that marks the automatic mode */
	public static final String MODE_AUTO = "auto";

	public static final String ERROR_UPLOAD = "voice.error.upload";
	public static final String ERROR_TOO_LONG = "voice.error.too.long";

	/** The largest accepted recording: 2 MB */
	public static final int MAX_UPLOAD_BYTES = 2 * 1024 * 1024;
	/** The browser stops a recording after this time */
	public static final int MAX_RECORDING_SECONDS = 60;
	/** The types that MediaRecorder produces in Chrome, Firefox and Safari */
	private static final List<String> UPLOAD_TYPES = List.of("audio/webm", "audio/ogg", "audio/mp4");

	private static final Pattern REPLY_PATH = Pattern.compile("^/reply/([0-9a-fA-F-]{1,64})/([0-9]{1,6})$");
	private static final Pattern AUDIO_PART_PATH = Pattern.compile("^/audio/" + ConversationAudioPlaylist.PART_PATH + "([0-9]{1,3})$");

	private final Long ownerKey;
	private final Handler handler;

	/**
	 * @param ownerKey The key of the identity that owns the Communication Trainer session
	 * @param handler The run controller
	 */
	public CommTrainerVoiceMapper(Long ownerKey, Handler handler) {
		this.ownerKey = ownerKey;
		this.handler = handler;
	}

	@Override
	public MediaResource handle(String relPath, HttpServletRequest request) {
		try {
			if (ownerKey == null || !ownerKey.equals(currentIdentityKey(request))) {
				return new VoiceStatusResource(HttpServletResponse.SC_FORBIDDEN, null);
			}
			if (!isSameOrigin(request, serverDomain())) {
				log.info("Communication Trainer voice: a request from another site is refused");
				return new VoiceStatusResource(HttpServletResponse.SC_FORBIDDEN, null);
			}
			String method = request.getMethod();
			if (PATH_UPLOAD.equals(relPath)) {
				if (!"POST".equalsIgnoreCase(method)) {
					return new VoiceStatusResource(HttpServletResponse.SC_METHOD_NOT_ALLOWED, null);
				}
				return upload(request);
			}
			if (relPath == null || !"GET".equalsIgnoreCase(method)) {
				return new VoiceStatusResource(HttpServletResponse.SC_NOT_FOUND, null);
			}
			Matcher matcher = REPLY_PATH.matcher(relPath);
			if (matcher.matches()) {
				return reply(matcher.group(1), Integer.parseInt(matcher.group(2)));
			}
			if (PATH_PLAYLIST.equals(relPath)) {
				return playlist();
			}
			Matcher partMatcher = AUDIO_PART_PATH.matcher(relPath);
			if (partMatcher.matches()) {
				return audioPart(Integer.parseInt(partMatcher.group(1)));
			}
			return new VoiceStatusResource(HttpServletResponse.SC_NOT_FOUND, null);
		} catch (Exception e) {
			log.error("Communication Trainer voice: the request failed", e);
			return new VoiceStatusResource(HttpServletResponse.SC_INTERNAL_SERVER_ERROR, null);
		}
	}

	private MediaResource upload(HttpServletRequest request) {
		String type = acceptedUploadType(request.getContentType());
		if (type == null) {
			return status(HttpServletResponse.SC_UNSUPPORTED_MEDIA_TYPE, ERROR_UPLOAD);
		}
		if (request.getContentLengthLong() > MAX_UPLOAD_BYTES) {
			return status(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE, ERROR_TOO_LONG);
		}
		// phase, busy flag and budget before the body is buffered
		UploadResult refusal = handler.checkUpload();
		if (refusal != null) {
			return status(refusal.status(), refusal.messageKey());
		}

		byte[] audio;
		try (InputStream in = request.getInputStream()) {
			audio = readLimited(in, MAX_UPLOAD_BYTES);
		} catch (IOException e) {
			log.info("Communication Trainer voice: cannot read the upload: {}", e.getClass().getSimpleName());
			return status(HttpServletResponse.SC_BAD_REQUEST, ERROR_UPLOAD);
		}
		if (audio == null) {
			return status(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE, ERROR_TOO_LONG);
		}
		if (!isAcceptedUploadSize(audio.length)) {
			return status(HttpServletResponse.SC_BAD_REQUEST, ERROR_UPLOAD);
		}
		// before the handler counts the budget and calls the provider
		if (!hasAudioSignature(audio, type)) {
			return status(HttpServletResponse.SC_UNSUPPORTED_MEDIA_TYPE, ERROR_UPLOAD);
		}

		// read after the body: an audio body is never parsed as parameters
		UploadResult result = handler.upload(audio, type, isAutomaticMode(request.getParameterValues(PARAM_MODE)));
		if (result == null) {
			return status(HttpServletResponse.SC_INTERNAL_SERVER_ERROR, ERROR_UPLOAD);
		}
		return status(result.status(), result.messageKey());
	}

	private MediaResource reply(String sessionId, int turnNumber) {
		AiSpeechAudio audio = handler.replyAudio(sessionId, turnNumber);
		if (audio == null || audio.data() == null || audio.data().length == 0) {
			return new VoiceStatusResource(HttpServletResponse.SC_NOT_FOUND, null);
		}
		return new VoiceAudioResource(audio);
	}

	private MediaResource playlist() {
		ConversationAudio audio = handler.conversationAudio();
		if (audio == null) {
			return new VoiceStatusResource(HttpServletResponse.SC_NOT_FOUND, null);
		}
		byte[] m3u = audio.playlist().toM3u(audio.learnerTitle(), audio.personTitle()).getBytes(StandardCharsets.UTF_8);
		return new AudioResource(PLAYLIST_TYPE, m3u.length, new ByteArrayInputStream(m3u));
	}

	private MediaResource audioPart(int index) {
		ConversationAudio audio = handler.conversationAudio();
		ConversationAudioPlaylist.Entry entry = audio == null ? null : audio.playlist().get(index);
		if (entry == null) {
			return new VoiceStatusResource(HttpServletResponse.SC_NOT_FOUND, null);
		}
		try {
			InputStream in = audio.store().open(entry.part());
			return new AudioResource(entry.part().contentType(), entry.part().size(), in);
		} catch (IOException e) {
			log.info("Communication Trainer voice: cannot read an audio part: {}", e.getClass().getSimpleName());
			return new VoiceStatusResource(HttpServletResponse.SC_NOT_FOUND, null);
		}
	}

	private MediaResource status(int status, String messageKey) {
		String message = messageKey == null ? null : handler.translate(messageKey);
		return new VoiceStatusResource(status, message);
	}

	/**
	 * @param contentType The content type of an upload, with or without
	 *        parameters (e.g. <code>audio/webm;codecs=opus</code>)
	 * @return The accepted media type without parameters, or
	 *         <code>null</code> if the type is not accepted
	 */
	public static String acceptedUploadType(String contentType) {
		if (!StringHelper.containsNonWhitespace(contentType)) {
			return null;
		}
		String type = contentType;
		int semicolon = type.indexOf(';');
		if (semicolon >= 0) {
			type = type.substring(0, semicolon);
		}
		type = type.trim().toLowerCase(Locale.ROOT);
		return UPLOAD_TYPES.contains(type) ? type : null;
	}

	/**
	 * @param values The values of the query parameter {@link #PARAM_MODE}
	 * @return true only for exactly one value {@link #MODE_AUTO}. A missing,
	 *         unknown, repeated or malformed value is the manual mode.
	 */
	static boolean isAutomaticMode(String[] values) {
		return values != null && values.length == 1 && MODE_AUTO.equals(values[0]);
	}

	/**
	 * Checks the first bytes of an upload against its declared type: the
	 * EBML header <code>1A 45 DF A3</code> for webm, <code>OggS</code> for
	 * ogg, the box type <code>ftyp</code> at offset 4 for mp4. MediaRecorder
	 * starts every recording with these bytes, also a fragmented mp4.
	 *
	 * @param data The body of the upload
	 * @param type The accepted media type without parameters
	 * @return true if the body starts with the signature of the type
	 */
	static boolean hasAudioSignature(byte[] data, String type) {
		if (data == null || type == null) {
			return false;
		}
		return switch (type) {
			case "audio/webm" -> startsWith(data, 0, (byte)0x1A, (byte)0x45, (byte)0xDF, (byte)0xA3);
			case "audio/ogg" -> startsWith(data, 0, (byte)'O', (byte)'g', (byte)'g', (byte)'S');
			case "audio/mp4" -> startsWith(data, 4, (byte)'f', (byte)'t', (byte)'y', (byte)'p');
			default -> false;
		};
	}

	private static boolean startsWith(byte[] data, int offset, byte... signature) {
		if (data.length < offset + signature.length) {
			return false;
		}
		for (int i = 0; i < signature.length; i++) {
			if (data[offset + i] != signature[i]) {
				return false;
			}
		}
		return true;
	}

	/**
	 * @param size The size of an upload in bytes
	 * @return true if the size is between 1 byte and {@link #MAX_UPLOAD_BYTES}
	 */
	public static boolean isAcceptedUploadSize(long size) {
		return size > 0 && size <= MAX_UPLOAD_BYTES;
	}

	/**
	 * The CSRF check of both endpoints (review M5). A browser sends
	 * <code>Sec-Fetch-Site</code> with every fetch: only
	 * <code>same-origin</code> passes. Without it the <code>Origin</code>,
	 * else the <code>Referer</code>, must name the server domain.
	 *
	 * @param request The request
	 * @param serverDomain The domain of this server
	 * @return true if the request comes from a page of this server
	 */
	static boolean isSameOrigin(HttpServletRequest request, String serverDomain) {
		String fetchSite = request.getHeader("Sec-Fetch-Site");
		if (StringHelper.containsNonWhitespace(fetchSite)) {
			return "same-origin".equalsIgnoreCase(fetchSite.trim());
		}
		if (!StringHelper.containsNonWhitespace(serverDomain)) {
			return false;
		}
		return new OriginValidator(List.of(serverDomain), false).isAllowed(request);
	}

	/**
	 * Test seam.
	 *
	 * @return The domain name of this server
	 */
	protected String serverDomain() {
		return Settings.getServerDomainName();
	}

	/**
	 * Test seam.
	 *
	 * @return The key of the identity of the user session of the request,
	 *         or <code>null</code>
	 */
	protected Long currentIdentityKey(HttpServletRequest request) {
		UserSession usess = CoreSpringFactory.getImpl(UserSessionManager.class).getUserSessionIfAlreadySet(request);
		Identity identity = usess == null ? null : usess.getIdentity();
		return identity == null ? null : identity.getKey();
	}

	/**
	 * @return The bytes, or <code>null</code> if the stream has more than
	 *         <code>maxBytes</code>
	 */
	static byte[] readLimited(InputStream in, int maxBytes) throws IOException {
		if (in == null) {
			return new byte[0];
		}
		ByteArrayOutputStream out = new ByteArrayOutputStream(64 * 1024);
		byte[] buffer = new byte[8192];
		int total = 0;
		int read;
		while ((read = in.read(buffer)) != -1) {
			total += read;
			if (total > maxBytes) {
				return null;
			}
			out.write(buffer, 0, read);
		}
		return out.toByteArray();
	}

	/**
	 * The run controller behind the mapper.
	 */
	public interface Handler {

		/**
		 * Checks phase, busy flag and upload budget without changing them.
		 *
		 * @return <code>null</code> if an upload is allowed now, else the refusal
		 */
		UploadResult checkUpload();

		/**
		 * Transcribes the recording and adds it as a Learner turn.
		 *
		 * @param audio The recording, accepted type and size
		 * @param contentType The accepted media type without parameters
		 * @param automatic true if the browser marked the recording as made
		 *        in the automatic mode. Untrusted information: it only adds a
		 *        hint to the instruction of the Simulated person.
		 * @return The result
		 */
		UploadResult upload(byte[] audio, String contentType, boolean automatic);

		/**
		 * @param sessionId The id of the Communication Trainer session
		 * @param turnNumber The number of the turn of the Simulated person
		 * @return The audio, or <code>null</code> if the turn is not the newest
		 *         reply of the current session or the synthesis failed
		 */
		AiSpeechAudio replyAudio(String sessionId, int turnNumber);

		/**
		 * @return The audio of the ended conversation of the controller, only
		 *         if it has a spoken Learner turn that counts; else
		 *         <code>null</code>
		 */
		ConversationAudio conversationAudio();

		/**
		 * @param key An i18n key of the run controller
		 * @return The translated text
		 */
		String translate(String key);
	}

	/**
	 * @param status The HTTP status
	 * @param messageKey The i18n key of the message for the Learner, or
	 *        <code>null</code>
	 */
	public record UploadResult(int status, String messageKey) {

		public static UploadResult ok() {
			return new UploadResult(HttpServletResponse.SC_OK, null);
		}

		public static UploadResult error(int status, String messageKey) {
			return new UploadResult(status, messageKey);
		}
	}

	/**
	 * The audio of one conversation for the replay and the download.
	 *
	 * @param playlist The playlist of the parts that count
	 * @param store The store that holds the parts of the playlist
	 * @param learnerTitle The title of a Learner part in the playlist file
	 * @param personTitle The title of a part of the Simulated person
	 */
	public record ConversationAudio(ConversationAudioPlaylist playlist, ConversationAudioStore store, String learnerTitle,
			String personTitle) {
		//
	}

	/**
	 * A playlist or an audio part: never cached, never sniffed.
	 */
	static class AudioResource extends DefaultMediaResource {

		private final InputStream in;

		AudioResource(String contentType, long size, InputStream in) {
			this.in = in;
			setContentType(contentType);
			setSize(Long.valueOf(size));
		}

		@Override
		public InputStream getInputStream() {
			return in;
		}

		@Override
		public void prepare(HttpServletResponse hres) {
			hres.setHeader("Cache-Control", "private, no-store");
			hres.setHeader("X-Content-Type-Options", "nosniff");
		}

		@Override
		public void release() {
			try {
				in.close();
			} catch (IOException e) {
				// closed
			}
		}
	}

	/**
	 * A JSON answer with a HTTP status.
	 */
	static class VoiceStatusResource extends DefaultMediaResource {

		private final int status;
		private final String message;

		VoiceStatusResource(int status, String message) {
			this.status = status;
			this.message = message;
			setContentType("application/json; charset=UTF-8");
		}

		int getStatus() {
			return status;
		}

		String getMessage() {
			return message;
		}

		String toJson() {
			JSONObject json = new JSONObject();
			json.put("ok", status >= 200 && status < 300);
			if (message != null) {
				json.put("message", message);
			}
			return json.toString();
		}

		@Override
		public void prepare(HttpServletResponse hres) {
			hres.setStatus(status);
			try {
				hres.setCharacterEncoding("UTF-8");
				hres.getWriter().write(toJson());
			} catch (IOException e) {
				log.debug("Communication Trainer voice: cannot write the answer", e);
			}
		}
	}

	/**
	 * The audio of a reply, from memory.
	 */
	static class VoiceAudioResource extends DefaultMediaResource {

		private final byte[] data;

		VoiceAudioResource(AiSpeechAudio audio) {
			data = audio.data();
			setContentType(audio.contentType());
			setSize(Long.valueOf(data.length));
		}

		@Override
		public InputStream getInputStream() {
			return new ByteArrayInputStream(data);
		}
	}
}
