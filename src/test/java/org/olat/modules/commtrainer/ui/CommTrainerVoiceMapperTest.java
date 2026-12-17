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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.junit.Test;
import org.olat.core.commons.services.ai.speech.AiSpeechAudio;
import org.olat.core.gui.media.MediaResource;
import org.olat.modules.commtrainer.manager.ConversationAudioPlaylist;
import org.olat.modules.commtrainer.manager.ConversationAudioStore;
import org.olat.modules.commtrainer.manager.TempConversationAudioStore;
import org.olat.modules.commtrainer.model.CommTrainerSession.VoiceCheck;
import org.olat.modules.commtrainer.model.CommTrainerSpeaker;
import org.olat.modules.commtrainer.model.CommTrainerTurn;
import org.olat.modules.commtrainer.ui.CommTrainerVoiceMapper.AudioResource;
import org.olat.modules.commtrainer.ui.CommTrainerVoiceMapper.ConversationAudio;
import org.olat.modules.commtrainer.ui.CommTrainerVoiceMapper.UploadResult;
import org.olat.modules.commtrainer.ui.CommTrainerVoiceMapper.VoiceAudioResource;
import org.olat.modules.commtrainer.ui.CommTrainerVoiceMapper.VoiceStatusResource;

/**
 * Owner check, same-origin check (review M5), routing, type, signature and
 * size limits of the voice mapper. The handler is a fake.
 *
 * Initial date: 2026-11-19<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerVoiceMapperTest {

	private static final Long OWNER = Long.valueOf(42L);
	private static final String SESSION_ID = "7b0c2f1e-1d4a-4c55-9a36-0c1f7f0e2a11";
	private static final String SERVER_DOMAIN = "learn.example.org";

	/** Start of a recording of Chrome and Firefox: EBML header */
	private static final byte[] WEBM = bytes(0x1A, 0x45, 0xDF, 0xA3, 0x9F, 0x42, 0x86, 0x81, 0x01, 0x42);
	/** Start of a recording of Firefox: the first Ogg page */
	private static final byte[] OGG = bytes('O', 'g', 'g', 'S', 0x00, 0x02, 0x00, 0x00, 0x00, 0x00);
	/** Start of a recording of Safari: the size of the ftyp box, then ftyp */
	private static final byte[] MP4 = bytes(0x00, 0x00, 0x00, 0x1C, 'f', 't', 'y', 'p', 'i', 's', 'o', '5');

	@Test
	public void otherIdentity_isForbidden() throws Exception {
		FakeHandler handler = new FakeHandler();
		CommTrainerVoiceMapper mapper = mapper(handler, Long.valueOf(7L));

		MediaResource upload = mapper.handle("/upload", request("POST", "audio/webm", new byte[10], 10));
		MediaResource reply = mapper.handle("/reply/" + SESSION_ID + "/3", request("GET", null, null, -1));

		assertThat(status(upload)).isEqualTo(403);
		assertThat(status(reply)).isEqualTo(403);
		assertThat(handler.uploads).isEmpty();
		assertThat(handler.replies).isEmpty();
	}

	@Test
	public void noIdentity_isForbidden() throws Exception {
		FakeHandler handler = new FakeHandler();
		CommTrainerVoiceMapper mapper = mapper(handler, null);

		assertThat(status(mapper.handle("/upload", request("POST", "audio/webm", new byte[10], 10)))).isEqualTo(403);
		assertThat(handler.uploads).isEmpty();
	}

	@Test
	public void upload_ok() throws Exception {
		FakeHandler handler = new FakeHandler();
		CommTrainerVoiceMapper mapper = mapper(handler, OWNER);
		byte[] audio = WEBM;

		MediaResource resource = mapper.handle("/upload", request("POST", "audio/webm;codecs=opus", audio, audio.length));

		assertThat(status(resource)).isEqualTo(200);
		assertThat(((VoiceStatusResource)resource).toJson()).isEqualTo("{\"ok\":true}");
		assertThat(handler.uploads).hasSize(1);
		assertThat(handler.uploads.get(0)).isEqualTo(audio);
		assertThat(handler.uploadTypes).containsExactly("audio/webm");
	}

	@Test
	public void upload_handlerError_translatedMessage() throws Exception {
		FakeHandler handler = new FakeHandler();
		handler.result = UploadResult.error(409, "voice.error.busy");
		CommTrainerVoiceMapper mapper = mapper(handler, OWNER);

		MediaResource resource = mapper.handle("/upload", request("POST", "audio/ogg", OGG, OGG.length));

		assertThat(status(resource)).isEqualTo(409);
		assertThat(((VoiceStatusResource)resource).getMessage()).isEqualTo("T:voice.error.busy");
		assertThat(((VoiceStatusResource)resource).toJson()).contains("\"ok\":false").contains("T:voice.error.busy");
	}

	@Test
	public void upload_refusedBeforeBodyIsRead() throws Exception {
		FakeHandler handler = new FakeHandler();
		handler.refusal = UploadResult.error(429, "voice.error.budget");
		CommTrainerVoiceMapper mapper = mapper(handler, OWNER);
		HttpServletRequest request = request("POST", "audio/webm", new byte[10], 10);

		MediaResource resource = mapper.handle("/upload", request);

		assertThat(status(resource)).isEqualTo(429);
		assertThat(((VoiceStatusResource)resource).getMessage()).isEqualTo("T:voice.error.budget");
		assertThat(handler.uploads).isEmpty();
		verify(request, never()).getInputStream();
	}

	/**
	 * Audio off: the controller maps the refusal of the conversation to 409
	 * with its message, the mapper reads no body and calls no transcription.
	 */
	@Test
	public void upload_audioOff_refusedBeforeBodyIsRead() throws Exception {
		FakeHandler handler = new FakeHandler();
		handler.refusal = CommTrainerRunController.uploadRefusal(VoiceCheck.AUDIO_OFF);
		CommTrainerVoiceMapper mapper = mapper(handler, OWNER);
		HttpServletRequest request = request("POST", "audio/webm", WEBM, WEBM.length);

		MediaResource resource = mapper.handle("/upload", request);

		assertThat(status(resource)).isEqualTo(409);
		assertThat(((VoiceStatusResource)resource).getMessage()).isEqualTo("T:" + CommTrainerRunController.ERROR_AUDIO_OFF);
		assertThat(((VoiceStatusResource)resource).toJson()).contains("\"ok\":false");
		assertThat(handler.uploads).isEmpty();
		verify(request, never()).getInputStream();
	}

	@Test
	public void upload_automaticModeFlag() throws Exception {
		FakeHandler handler = new FakeHandler();
		CommTrainerVoiceMapper mapper = mapper(handler, OWNER);

		HttpServletRequest manual = request("POST", "audio/webm", WEBM, WEBM.length);
		HttpServletRequest automatic = request("POST", "audio/webm", WEBM, WEBM.length);
		when(automatic.getParameterValues(CommTrainerVoiceMapper.PARAM_MODE)).thenReturn(new String[] { "auto" });

		assertThat(status(mapper.handle("/upload", manual))).isEqualTo(200);
		assertThat(status(mapper.handle("/upload", automatic))).isEqualTo(200);
		assertThat(handler.automaticFlags).containsExactly(Boolean.FALSE, Boolean.TRUE);
	}

	@Test
	public void upload_unknownOrMalformedModeIsManual() throws Exception {
		FakeHandler handler = new FakeHandler();
		CommTrainerVoiceMapper mapper = mapper(handler, OWNER);
		String[][] values = { { "AUTO" }, { "1" }, { "true" }, { "" }, { "auto " }, { "auto", "auto" }, { "manual" }, {} };
		for (String[] value : values) {
			HttpServletRequest request = request("POST", "audio/webm", WEBM, WEBM.length);
			when(request.getParameterValues(CommTrainerVoiceMapper.PARAM_MODE)).thenReturn(value);
			assertThat(status(mapper.handle("/upload", request))).isEqualTo(200);
		}

		assertThat(handler.automaticFlags).hasSize(values.length).containsOnly(Boolean.FALSE);
		assertThat(CommTrainerVoiceMapper.isAutomaticMode(null)).isFalse();
		assertThat(CommTrainerVoiceMapper.isAutomaticMode(new String[] { null })).isFalse();
		assertThat(CommTrainerVoiceMapper.isAutomaticMode(new String[] { "auto" })).isTrue();
	}

	@Test
	public void otherIdentity_bodyIsNotRead() throws Exception {
		FakeHandler handler = new FakeHandler();
		CommTrainerVoiceMapper mapper = mapper(handler, Long.valueOf(7L));
		HttpServletRequest request = request("POST", "audio/webm", new byte[10], 10);

		mapper.handle("/upload", request);

		verify(request, never()).getInputStream();
		assertThat(handler.checks).isZero();
	}

	@Test
	public void upload_wrongType_isRejected() throws Exception {
		FakeHandler handler = new FakeHandler();
		CommTrainerVoiceMapper mapper = mapper(handler, OWNER);

		for (String type : new String[] { null, "text/plain", "application/x-www-form-urlencoded",
				"multipart/form-data; boundary=x", "audio/mpeg", "video/webm" }) {
			MediaResource resource = mapper.handle("/upload", request("POST", type, new byte[10], 10));
			assertThat(status(resource)).as(type).isEqualTo(415);
			assertThat(((VoiceStatusResource)resource).getMessage()).isEqualTo("T:voice.error.upload");
		}
		assertThat(handler.uploads).isEmpty();
	}

	@Test
	public void upload_tooLarge_byContentLength() throws Exception {
		FakeHandler handler = new FakeHandler();
		CommTrainerVoiceMapper mapper = mapper(handler, OWNER);

		MediaResource resource = mapper.handle("/upload", request("POST", "audio/webm", new byte[10],
				CommTrainerVoiceMapper.MAX_UPLOAD_BYTES + 1L));

		assertThat(status(resource)).isEqualTo(413);
		assertThat(handler.uploads).isEmpty();
	}

	@Test
	public void upload_tooLarge_byBody() throws Exception {
		FakeHandler handler = new FakeHandler();
		CommTrainerVoiceMapper mapper = mapper(handler, OWNER);

		// chunked upload without a content length
		MediaResource resource = mapper.handle("/upload", request("POST", "audio/webm",
				new byte[CommTrainerVoiceMapper.MAX_UPLOAD_BYTES + 1], -1));

		assertThat(status(resource)).isEqualTo(413);
		assertThat(handler.uploads).isEmpty();
	}

	@Test
	public void upload_maxSize_isAccepted() throws Exception {
		FakeHandler handler = new FakeHandler();
		CommTrainerVoiceMapper mapper = mapper(handler, OWNER);

		byte[] audio = new byte[CommTrainerVoiceMapper.MAX_UPLOAD_BYTES];
		System.arraycopy(MP4, 0, audio, 0, MP4.length);
		MediaResource resource = mapper.handle("/upload", request("POST", "audio/mp4", audio, audio.length));

		assertThat(status(resource)).isEqualTo(200);
		assertThat(handler.uploads).hasSize(1);
	}

	@Test
	public void upload_empty_isRejected() throws Exception {
		FakeHandler handler = new FakeHandler();
		CommTrainerVoiceMapper mapper = mapper(handler, OWNER);

		assertThat(status(mapper.handle("/upload", request("POST", "audio/webm", new byte[0], 0)))).isEqualTo(400);
		assertThat(handler.uploads).isEmpty();
	}

	@Test
	public void upload_validSignature_perType() throws Exception {
		FakeHandler handler = new FakeHandler();
		CommTrainerVoiceMapper mapper = mapper(handler, OWNER);

		assertThat(status(mapper.handle("/upload", request("POST", "audio/webm;codecs=opus", WEBM, WEBM.length)))).isEqualTo(200);
		assertThat(status(mapper.handle("/upload", request("POST", "audio/ogg;codecs=opus", OGG, OGG.length)))).isEqualTo(200);
		assertThat(status(mapper.handle("/upload", request("POST", "audio/mp4", MP4, MP4.length)))).isEqualTo(200);
		assertThat(handler.uploadTypes).containsExactly("audio/webm", "audio/ogg", "audio/mp4");
	}

	/**
	 * A body that is not audio, sent with an audio type: 415 like a wrong
	 * type. The handler never gets the upload, thus no budget slot is
	 * counted and no provider is called.
	 */
	@Test
	public void upload_plainTextAsMp4_isRejected() throws Exception {
		FakeHandler handler = new FakeHandler();
		CommTrainerVoiceMapper mapper = mapper(handler, OWNER);
		byte[] text = "Hello, this is not audio at all.".getBytes(StandardCharsets.US_ASCII);

		MediaResource resource = mapper.handle("/upload", request("POST", "audio/mp4", text, text.length));

		assertThat(status(resource)).isEqualTo(415);
		assertThat(((VoiceStatusResource)resource).getMessage()).isEqualTo("T:voice.error.upload");
		assertThat(handler.uploads).isEmpty();
	}

	@Test
	public void upload_signatureOfOtherType_isRejected() throws Exception {
		FakeHandler handler = new FakeHandler();
		CommTrainerVoiceMapper mapper = mapper(handler, OWNER);

		assertThat(status(mapper.handle("/upload", request("POST", "audio/mp4", WEBM, WEBM.length)))).isEqualTo(415);
		assertThat(status(mapper.handle("/upload", request("POST", "audio/webm", OGG, OGG.length)))).isEqualTo(415);
		assertThat(status(mapper.handle("/upload", request("POST", "audio/ogg", MP4, MP4.length)))).isEqualTo(415);
		// ftyp at offset 0 is not a mp4 box
		byte[] shifted = "ftypisom1234".getBytes(StandardCharsets.US_ASCII);
		assertThat(status(mapper.handle("/upload", request("POST", "audio/mp4", shifted, shifted.length)))).isEqualTo(415);
		assertThat(handler.uploads).isEmpty();
	}

	@Test
	public void upload_shorterThanSignature_isRejected() throws Exception {
		FakeHandler handler = new FakeHandler();
		CommTrainerVoiceMapper mapper = mapper(handler, OWNER);

		byte[] webm = bytes(0x1A, 0x45, 0xDF);
		byte[] ogg = bytes('O', 'g', 'g');
		byte[] mp4 = bytes(0x00, 0x00, 0x00, 0x1C, 'f', 't', 'y');
		for (Object[] upload : new Object[][] { { "audio/webm", webm }, { "audio/ogg", ogg }, { "audio/mp4", mp4 } }) {
			byte[] body = (byte[])upload[1];
			MediaResource resource = mapper.handle("/upload", request("POST", (String)upload[0], body, body.length));
			assertThat(status(resource)).as((String)upload[0]).isEqualTo(415);
			assertThat(((VoiceStatusResource)resource).getMessage()).isEqualTo("T:voice.error.upload");
		}
		assertThat(handler.uploads).isEmpty();
	}

	@Test
	public void hasAudioSignature() {
		assertThat(CommTrainerVoiceMapper.hasAudioSignature(WEBM, "audio/webm")).isTrue();
		assertThat(CommTrainerVoiceMapper.hasAudioSignature(OGG, "audio/ogg")).isTrue();
		assertThat(CommTrainerVoiceMapper.hasAudioSignature(MP4, "audio/mp4")).isTrue();
		// exactly the signature is enough
		assertThat(CommTrainerVoiceMapper.hasAudioSignature(bytes(0, 0, 0, 8, 'f', 't', 'y', 'p'), "audio/mp4")).isTrue();
		assertThat(CommTrainerVoiceMapper.hasAudioSignature(WEBM, "audio/mpeg")).isFalse();
		assertThat(CommTrainerVoiceMapper.hasAudioSignature(WEBM, null)).isFalse();
		assertThat(CommTrainerVoiceMapper.hasAudioSignature(null, "audio/webm")).isFalse();
		assertThat(CommTrainerVoiceMapper.hasAudioSignature(new byte[0], "audio/ogg")).isFalse();
	}

	@Test
	public void upload_withGet_isNotAllowed() throws Exception {
		FakeHandler handler = new FakeHandler();
		CommTrainerVoiceMapper mapper = mapper(handler, OWNER);

		assertThat(status(mapper.handle("/upload", request("GET", null, null, -1)))).isEqualTo(405);
	}

	@Test
	public void reply_returnsAudio() throws Exception {
		FakeHandler handler = new FakeHandler();
		handler.audio = new AiSpeechAudio(new byte[] { 'R', 'I', 'F', 'F' }, "audio/wav");
		CommTrainerVoiceMapper mapper = mapper(handler, OWNER);

		MediaResource resource = mapper.handle("/reply/" + SESSION_ID + "/5", request("GET", null, null, -1));

		assertThat(resource).isInstanceOf(VoiceAudioResource.class);
		assertThat(resource.getContentType()).isEqualTo("audio/wav");
		assertThat(resource.getSize()).isEqualTo(4L);
		assertThat(resource.getInputStream().readAllBytes()).isEqualTo(new byte[] { 'R', 'I', 'F', 'F' });
		assertThat(handler.replies).containsExactly(SESSION_ID + "/5");
	}

	@Test
	public void reply_withoutAudio_isNotFound() throws Exception {
		FakeHandler handler = new FakeHandler();
		CommTrainerVoiceMapper mapper = mapper(handler, OWNER);

		assertThat(status(mapper.handle("/reply/" + SESSION_ID + "/5", request("GET", null, null, -1)))).isEqualTo(404);
	}

	@Test
	public void unknownPaths_areNotFound() throws Exception {
		FakeHandler handler = new FakeHandler();
		handler.audio = new AiSpeechAudio(new byte[] { 1 }, "audio/mpeg");
		CommTrainerVoiceMapper mapper = mapper(handler, OWNER);

		for (String path : new String[] { "", "/", "/reply/", "/reply/" + SESSION_ID, "/reply/" + SESSION_ID + "/x",
				"/reply/../" + SESSION_ID + "/5", "/reply/" + SESSION_ID + "/5/6", "/uploads" }) {
			assertThat(status(mapper.handle(path, request("GET", null, null, -1)))).as(path).isEqualTo(404);
		}
		assertThat(status(mapper.handle("/reply/" + SESSION_ID + "/5", request("POST", "audio/webm", new byte[1], 1))))
			.isEqualTo(404);
		assertThat(handler.replies).isEmpty();
	}

	/**
	 * Review M5: both endpoints refuse a request from another site with 403,
	 * before the handler sees it. A browser sends Sec-Fetch-Site with every
	 * fetch; "same-site" is another origin as well.
	 */
	@Test
	public void crossSiteRequestRefused() throws Exception {
		FakeHandler handler = new FakeHandler();
		handler.audio = new AiSpeechAudio(new byte[] { 'R' }, "audio/wav");
		CommTrainerVoiceMapper mapper = mapper(handler, OWNER);

		for (String site : new String[] { "cross-site", "same-site", "none" }) {
			Map<String,String> headers = Map.of("Sec-Fetch-Site", site, "Origin", "https://" + SERVER_DOMAIN);
			assertThat(status(mapper.handle("/upload", request("POST", "audio/webm", new byte[10], 10, headers)))).as(site).isEqualTo(403);
			assertThat(status(mapper.handle("/reply/" + SESSION_ID + "/3", request("GET", null, null, -1, headers)))).as(site).isEqualTo(403);
		}
		assertThat(handler.checks).isZero();
		assertThat(handler.uploads).isEmpty();
		assertThat(handler.replies).isEmpty();
	}

	/**
	 * Without the fetch metadata (an older browser) the Origin or the
	 * Referer must name the server; without both the request is refused.
	 */
	@Test
	public void withoutFetchMetadata_originOrRefererDecides() throws Exception {
		FakeHandler handler = new FakeHandler();
		CommTrainerVoiceMapper mapper = mapper(handler, OWNER);

		assertThat(status(mapper.handle("/upload", request("POST", "audio/webm", new byte[10], 10,
				Map.of("Origin", "https://evil.example.com"))))).isEqualTo(403);
		assertThat(status(mapper.handle("/upload", request("POST", "audio/webm", new byte[10], 10,
				Map.of("Origin", "https://" + SERVER_DOMAIN + "@evil.example.com"))))).isEqualTo(403);
		assertThat(status(mapper.handle("/upload", request("POST", "audio/webm", new byte[10], 10, Map.of())))).isEqualTo(403);
		assertThat(handler.uploads).isEmpty();

		assertThat(status(mapper.handle("/upload", request("POST", "audio/webm", WEBM, WEBM.length,
				Map.of("Origin", "https://" + SERVER_DOMAIN))))).isEqualTo(200);
		assertThat(status(mapper.handle("/reply/" + SESSION_ID + "/3", request("GET", null, null, -1,
				Map.of("Referer", "https://" + SERVER_DOMAIN + "/olat/auth/RepositoryEntry/1"))))).isEqualTo(404);
		assertThat(handler.uploads).hasSize(1);
		assertThat(handler.replies).hasSize(1);
	}

	/**
	 * The playlist and the parts: only the owner, only from a page of this
	 * server, the part by its index in the playlist, never cached or sniffed.
	 */
	@Test
	public void audio_playlistAndPart() throws Exception {
		Path root = Files.createTempDirectory("ct-mapper");
		ConversationAudioStore store = new TempConversationAudioStore(root);
		try {
			FakeHandler handler = new FakeHandler();
			handler.conversationAudio = audio(store);
			CommTrainerVoiceMapper mapper = mapper(handler, OWNER);

			MediaResource playlist = mapper.handle("/audio/conversation.m3u", request("GET", null, null, -1));
			assertThat(playlist).isInstanceOf(AudioResource.class);
			assertThat(playlist.getContentType()).isEqualTo("audio/x-mpegurl; charset=UTF-8");
			assertThat(read(playlist)).isEqualTo("#EXTM3U\n#EXTINF:-1,1. Anna Muster\npart/0\n#EXTINF:-1,2. Robin\npart/1\n");
			assertNoStore(playlist);

			MediaResource part = mapper.handle("/audio/part/1", request("GET", null, null, -1));
			assertThat(part.getContentType()).isEqualTo("audio/mpeg");
			assertThat(part.getSize()).isEqualTo(Long.valueOf(MP3.length));
			assertThat(read(part)).isEqualTo(new String(MP3, StandardCharsets.ISO_8859_1));
			assertNoStore(part);
		} finally {
			store.delete();
			Files.deleteIfExists(root);
		}
	}

	@Test
	public void audio_indexOutOfBoundsAndPathsAreNotFound() throws Exception {
		Path root = Files.createTempDirectory("ct-mapper");
		ConversationAudioStore store = new TempConversationAudioStore(root);
		try {
			FakeHandler handler = new FakeHandler();
			handler.conversationAudio = audio(store);
			CommTrainerVoiceMapper mapper = mapper(handler, OWNER);

			assertThat(status(mapper.handle("/audio/part/2", request("GET", null, null, -1)))).isEqualTo(404);
			assertThat(status(mapper.handle("/audio/part/-1", request("GET", null, null, -1)))).isEqualTo(404);
			assertThat(status(mapper.handle("/audio/part/9999", request("GET", null, null, -1)))).isEqualTo(404);
			assertThat(status(mapper.handle("/audio/part/../001-learner.webm", request("GET", null, null, -1)))).isEqualTo(404);
			assertThat(status(mapper.handle("/audio/001-learner.webm", request("GET", null, null, -1)))).isEqualTo(404);
			assertThat(status(mapper.handle("/audio/conversation.m3u", request("POST", null, null, -1)))).isEqualTo(404);
		} finally {
			store.delete();
			Files.deleteIfExists(root);
		}
	}

	@Test
	public void audio_noAudio_notFound() throws Exception {
		FakeHandler handler = new FakeHandler();
		CommTrainerVoiceMapper mapper = mapper(handler, OWNER);

		assertThat(status(mapper.handle("/audio/conversation.m3u", request("GET", null, null, -1)))).isEqualTo(404);
		assertThat(status(mapper.handle("/audio/part/0", request("GET", null, null, -1)))).isEqualTo(404);
	}

	@Test
	public void audio_otherIdentityOrOtherSite_forbidden() throws Exception {
		FakeHandler handler = new FakeHandler();
		handler.conversationAudio = new ConversationAudio(ConversationAudioPlaylist.empty(), null, "A", "B");

		assertThat(status(mapper(handler, Long.valueOf(7L)).handle("/audio/conversation.m3u", request("GET", null, null, -1))))
			.isEqualTo(403);
		assertThat(status(mapper(handler, OWNER).handle("/audio/conversation.m3u",
				request("GET", null, null, -1, Map.of("Sec-Fetch-Site", "cross-site"))))).isEqualTo(403);
		assertThat(status(mapper(handler, OWNER).handle("/audio/part/0",
				request("GET", null, null, -1, Map.of("Sec-Fetch-Site", "same-site"))))).isEqualTo(403);
		assertThat(handler.audioRequests).isZero();
	}

	/** An MP3 frame header and some bytes */
	private static final byte[] MP3 = bytes(0xFF, 0xFB, 0x90, 0x64, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00);

	private static ConversationAudio audio(ConversationAudioStore store) {
		store.put(2, CommTrainerSpeaker.LEARNER, WEBM, "audio/webm");
		store.put(3, CommTrainerSpeaker.SIMULATED_PERSON, MP3, "audio/mpeg");
		List<CommTrainerTurn> turns = List.of(
				new CommTrainerTurn(1, CommTrainerSpeaker.SIMULATED_PERSON, "Opening", null),
				new CommTrainerTurn(2, CommTrainerSpeaker.LEARNER, "Text", null),
				new CommTrainerTurn(3, CommTrainerSpeaker.SIMULATED_PERSON, "Reply", null));
		return new ConversationAudio(ConversationAudioPlaylist.of(store.parts(), turns), store, "Anna Muster", "Robin");
	}

	private static String read(MediaResource resource) throws IOException {
		try (InputStream in = resource.getInputStream()) {
			return new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
		}
	}

	private static void assertNoStore(MediaResource resource) {
		HttpServletResponse response = mock(HttpServletResponse.class);
		resource.prepare(response);
		verify(response).setHeader("Cache-Control", "private, no-store");
		verify(response).setHeader("X-Content-Type-Options", "nosniff");
	}

	private static CommTrainerVoiceMapper mapper(FakeHandler handler, Long currentIdentityKey) {
		return new CommTrainerVoiceMapper(OWNER, handler) {
			@Override
			protected Long currentIdentityKey(HttpServletRequest request) {
				return currentIdentityKey;
			}

			@Override
			protected String serverDomain() {
				return SERVER_DOMAIN;
			}
		};
	}

	private static byte[] bytes(int... values) {
		byte[] data = new byte[values.length];
		for (int i = 0; i < values.length; i++) {
			data[i] = (byte)values[i];
		}
		return data;
	}

	private static int status(MediaResource resource) {
		if (resource instanceof VoiceStatusResource statusResource) {
			return statusResource.getStatus();
		}
		return 200;
	}

	/**
	 * A request of the page of the trainer: the browser sends
	 * Sec-Fetch-Site same-origin.
	 */
	private static HttpServletRequest request(String method, String contentType, byte[] body, long contentLength)
			throws IOException {
		return request(method, contentType, body, contentLength, Map.of("Sec-Fetch-Site", "same-origin"));
	}

	private static HttpServletRequest request(String method, String contentType, byte[] body, long contentLength,
			Map<String,String> headers) throws IOException {
		HttpServletRequest request = mock(HttpServletRequest.class);
		headers.forEach((name, value) -> when(request.getHeader(name)).thenReturn(value));
		when(request.getMethod()).thenReturn(method);
		when(request.getContentType()).thenReturn(contentType);
		when(request.getContentLengthLong()).thenReturn(Long.valueOf(contentLength));
		ByteArrayInputStream in = new ByteArrayInputStream(body == null ? new byte[0] : body);
		when(request.getInputStream()).thenReturn(new ServletInputStream() {
			@Override
			public int read() {
				return in.read();
			}

			@Override
			public int read(byte[] b, int off, int len) {
				return in.read(b, off, len);
			}

			@Override
			public boolean isFinished() {
				return in.available() == 0;
			}

			@Override
			public boolean isReady() {
				return true;
			}

			@Override
			public void setReadListener(ReadListener readListener) {
				//
			}
		});
		return request;
	}

	private static class FakeHandler implements CommTrainerVoiceMapper.Handler {

		private final List<byte[]> uploads = new ArrayList<>();
		private final List<String> uploadTypes = new ArrayList<>();
		private final List<Boolean> automaticFlags = new ArrayList<>();
		private final List<String> replies = new ArrayList<>();
		private UploadResult result = UploadResult.ok();
		private UploadResult refusal;
		private int checks;
		private AiSpeechAudio audio;
		private ConversationAudio conversationAudio;
		private int audioRequests;

		@Override
		public UploadResult checkUpload() {
			checks++;
			return refusal;
		}

		@Override
		public UploadResult upload(byte[] audioData, String contentType, boolean automatic) {
			uploads.add(audioData);
			uploadTypes.add(contentType);
			automaticFlags.add(Boolean.valueOf(automatic));
			return result;
		}

		@Override
		public AiSpeechAudio replyAudio(String sessionId, int turnNumber) {
			replies.add(sessionId + "/" + turnNumber);
			return audio;
		}

		@Override
		public ConversationAudio conversationAudio() {
			audioRequests++;
			return conversationAudio;
		}

		@Override
		public String translate(String key) {
			return "T:" + key;
		}
	}
}
