/**
 * <a href="https://www.openolat.org">
 * OpenOlat - Online Learning and Training</a><br>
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
package org.olat.core.commons.services.ai.manager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.olat.core.commons.persistence.DB;
import org.olat.core.commons.services.ai.AiFeature;
import org.olat.core.commons.services.ai.AiModule;
import org.olat.core.commons.services.ai.AiSpeechService;
import org.olat.core.commons.services.ai.AiUsageLogStatus;
import org.olat.core.commons.services.ai.model.AiUsageContext;
import org.olat.core.commons.services.ai.model.AiUsageLogImpl;
import org.olat.core.commons.services.ai.spi.generic.GenericAiSpiInstance;
import org.olat.core.commons.services.ai.speech.AiSpeechAudio;
import org.olat.core.commons.services.ai.speech.AiSpeechException;
import org.olat.core.commons.services.ai.speech.AiTranscription;
import org.olat.core.util.httpclient.HttpClientService;
import org.olat.test.OlatTestCase;
import org.springframework.beans.factory.annotation.Autowired;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * The speech service against a local stub of an OpenAI-compatible audio API:
 * availability, request shape, the fixed limits, no retry, the usage log
 * row and that no provider body reaches an exception or the log. The Spring
 * context gives the HTTP client service of OpenOlat; the AI module and the
 * usage log DAO are mocks.
 *
 * Initial date: 2026-12-01<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class AiSpeechServiceImplTest extends OlatTestCase {

	private static final String SECRET = "SECRET-PROVIDER-BODY";
	/** The first bytes of a WAV file */
	private static final byte[] WAV = "RIFF\0\0\0\0WAVEfmt data".getBytes(StandardCharsets.ISO_8859_1);

	@Autowired
	private HttpClientService httpClientService;

	private HttpServer stub;
	private final AtomicInteger requests = new AtomicInteger();
	private final AtomicInteger redirected = new AtomicInteger();
	private volatile int status = 200;
	private volatile byte[] responseBody;
	private volatile String responseType;
	private volatile String lastPath;
	private volatile String lastMethod;
	private volatile String lastAuthorization;
	private volatile String lastBody;

	private AiModule aiModule;
	private GenericAiSpiInstance provider;
	private AiUsageLogDAO usageLogDao;
	private AiSpeechServiceImpl service;
	private final AiUsageContext ctx = AiUsageContext.builder().usageContextType("test-voice").usageContextId("conv-1").build();

	@Before
	public void setUp() throws IOException {
		stub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		stub.createContext("/v1/audio/", this::answer);
		stub.createContext("/elsewhere", exchange -> {
			redirected.incrementAndGet();
			exchange.sendResponseHeaders(200, -1);
			exchange.close();
		});
		stub.start();

		provider = mock(GenericAiSpiInstance.class);
		when(provider.getId()).thenReturn("Generic_7");
		when(provider.getBaseUrl()).thenReturn("http://127.0.0.1:" + stub.getAddress().getPort() + "/v1/");
		when(provider.getApiKey()).thenReturn("stub-key");

		aiModule = mock(AiModule.class);
		when(aiModule.resolveSpeechProvider("Generic_7")).thenReturn(provider);
		when(aiModule.isSpeechToTextEnabled()).thenReturn(true);
		when(aiModule.getSpeechToTextSpiId()).thenReturn("Generic_7");
		when(aiModule.getSpeechToTextModel()).thenReturn("whisper-stub");
		when(aiModule.isTextToSpeechEnabled()).thenReturn(true);
		when(aiModule.getTextToSpeechSpiId()).thenReturn("Generic_7");
		when(aiModule.getTextToSpeechModel()).thenReturn("tts-stub");
		when(aiModule.getTextToSpeechVoice()).thenReturn("voice_default");

		usageLogDao = mock(AiUsageLogDAO.class);
		service = new AiSpeechServiceImpl(aiModule, httpClientService, usageLogDao, mock(DB.class));
	}

	@After
	public void stopStub() {
		if (stub != null) {
			stub.stop(0);
		}
	}

	@Test
	public void unavailableWhenFeatureOff() {
		assertThat(service.isTranscriptionAvailable()).isTrue();
		assertThat(service.isSynthesisAvailable()).isTrue();

		when(aiModule.isSpeechToTextEnabled()).thenReturn(false);
		when(aiModule.isTextToSpeechEnabled()).thenReturn(false);

		assertThat(service.isTranscriptionAvailable()).isFalse();
		assertThat(service.isSynthesisAvailable()).isFalse();
		assertThatThrownBy(() -> service.transcribe(WAV, "audio/wav", "de", ctx)).isInstanceOf(AiSpeechException.class);
		assertThatThrownBy(() -> service.synthesize("Guten Tag.", null, ctx)).isInstanceOf(AiSpeechException.class);
		assertThat(requests.get()).isZero();
	}

	@Test
	public void unavailableWithoutSpeechProviderOrModel() {
		when(aiModule.getSpeechToTextSpiId()).thenReturn("OpenAI");
		assertThat(service.isTranscriptionAvailable()).isFalse();

		when(aiModule.getTextToSpeechModel()).thenReturn(" ");
		assertThat(service.isSynthesisAvailable()).isFalse();

		when(aiModule.getTextToSpeechModel()).thenReturn("tts-stub");
		when(provider.getBaseUrl()).thenReturn(null);
		assertThat(service.isSynthesisAvailable()).isFalse();
	}

	@Test
	public void synthesisUnavailableWithoutDefaultVoice() {
		when(aiModule.getTextToSpeechVoice()).thenReturn("");
		assertThat(service.isSynthesisAvailable()).isFalse();
	}

	@Test
	public void transcribe_requestShapeAndResult() {
		respond(200, "application/json", "{\"text\":\" Guten Tag. \",\"duration\":2.5,"
				+ "\"segments\":[{\"no_speech_prob\":0.02},{\"no_speech_prob\":0.1}]}");

		AiTranscription result = service.transcribe(WAV, "audio/webm;codecs=opus", "de", ctx);

		assertThat(result.text()).isEqualTo("Guten Tag.");
		assertThat(result.durationSeconds()).isEqualTo(2.5d);
		assertThat(result.noSpeechProbabilities()).containsExactly(0.02d, 0.1d);
		assertThat(result.isSilence()).isFalse();
		assertThat(lastPath).isEqualTo("/v1/audio/transcriptions");
		assertThat(lastAuthorization).isEqualTo("Bearer stub-key");
		assertThat(lastBody).contains("name=\"file\"", "Content-Type: audio/webm",
				"name=\"model\"", "whisper-stub", "name=\"language\"", "de",
				"name=\"response_format\"", "verbose_json");
	}

	@Test
	public void transcribe_invalidLanguageHintIsNotSent() {
		respond(200, "application/json", "{\"text\":\"Hallo\"}");

		service.transcribe(WAV, "audio/ogg", "de\"; x", ctx);
		assertThat(lastBody).doesNotContain("name=\"language\"");

		service.transcribe(WAV, "audio/ogg", null, ctx);
		assertThat(lastBody).doesNotContain("name=\"language\"");
	}

	@Test
	public void withoutApiKeyNoAuthorizationHeader() {
		when(provider.getApiKey()).thenReturn(null);
		respond(200, "application/json", "{\"text\":\"Hallo\"}");

		service.transcribe(WAV, "audio/wav", "de", ctx);

		assertThat(lastAuthorization).isNull();
	}

	@Test
	public void transcribe_rejectsTypeSizeAndEmptyBeforeTheCall() {
		assertThatThrownBy(() -> service.transcribe(WAV, "text/html", "de", ctx)).isInstanceOf(AiSpeechException.class);
		assertThatThrownBy(() -> service.transcribe(WAV, null, "de", ctx)).isInstanceOf(AiSpeechException.class);
		assertThatThrownBy(() -> service.transcribe(new byte[0], "audio/wav", "de", ctx)).isInstanceOf(AiSpeechException.class);
		assertThatThrownBy(() -> service.transcribe(new byte[AiSpeechService.MAX_AUDIO_BYTES + 1], "audio/wav", "de", ctx))
			.isInstanceOf(AiSpeechException.class);
		assertThat(requests.get()).isZero();
	}

	@Test
	public void transcribe_jsonResponseOverLimitFails() {
		String text = "x".repeat(AiSpeechService.MAX_TRANSCRIPTION_RESPONSE_BYTES);
		respond(200, "application/json", "{\"text\":\"" + text + "\"}");

		assertThatThrownBy(() -> service.transcribe(WAV, "audio/wav", "de", ctx)).isInstanceOf(AiSpeechException.class);
	}

	@Test
	public void transcribe_nonJsonResponseFails() {
		respond(200, "text/html", "<html>" + SECRET + "</html>");

		assertThatThrownBy(() -> service.transcribe(WAV, "audio/wav", "de", ctx))
			.isInstanceOf(AiSpeechException.class)
			.satisfies(e -> assertThat(e.getMessage()).doesNotContain(SECRET));
	}

	@Test
	public void synthesize_requestShapeAndDetectedType() {
		respond(200, "audio/mpeg", WAV);

		AiSpeechAudio audio = service.synthesize("  Guten Tag.  ", null, ctx);

		assertThat(audio.data()).isEqualTo(WAV);
		// the bytes win over the header
		assertThat(audio.contentType()).isEqualTo("audio/wav");
		assertThat(lastPath).isEqualTo("/v1/audio/speech");
		assertThat(lastAuthorization).isEqualTo("Bearer stub-key");
		assertThat(lastBody).contains("\"model\":\"tts-stub\"", "\"voice\":\"voice_default\"", "\"input\":\"Guten Tag.\"");

		service.synthesize("Guten Tag.", "voice_481", ctx);
		assertThat(lastBody).contains("\"voice\":\"voice_481\"");
	}

	@Test
	public void synthesize_rejectsBlankAndTooLongTextBeforeTheCall() {
		assertThatThrownBy(() -> service.synthesize(" ", null, ctx)).isInstanceOf(AiSpeechException.class);
		assertThatThrownBy(() -> service.synthesize("x".repeat(AiSpeechService.MAX_SYNTHESIS_CHARS + 1), null, ctx))
			.isInstanceOf(AiSpeechException.class);
		assertThat(requests.get()).isZero();
	}

	/**
	 * Fail closed: a body that is not audio is no audio, whatever the header
	 * says.
	 */
	@Test
	public void synthesize_nonAudioBodyFails() {
		respond(200, "audio/mpeg", "{\"error\":\"" + SECRET + "\"}");

		assertThatThrownBy(() -> service.synthesize("Guten Tag.", null, ctx))
			.isInstanceOf(AiSpeechException.class)
			.satisfies(e -> assertThat(e.getMessage()).doesNotContain(SECRET));
		AiUsageLogImpl row = loggedRow();
		assertThat(row.getStatus()).isEqualTo(AiUsageLogStatus.FAILED);
	}

	@Test
	public void synthesize_audioResponseOverLimitFails() {
		byte[] large = Arrays.copyOf(WAV, AiSpeechService.MAX_SYNTHESIS_RESPONSE_BYTES + 1);
		respond(200, "audio/wav", large);

		assertThatThrownBy(() -> service.synthesize("Guten Tag.", null, ctx)).isInstanceOf(AiSpeechException.class);
	}

	@Test
	public void providerErrorBodyNeverLeaks() {
		respond(500, "application/json", "{\"error\":{\"message\":\"" + SECRET + "\"}}");

		assertThatThrownBy(() -> service.synthesize("Guten Tag.", null, ctx))
			.isInstanceOfSatisfying(AiSpeechException.class, e -> {
				assertThat(e.getStatus()).isEqualTo(500);
				assertThat(e.getMessage()).contains("500").doesNotContain(SECRET);
				assertThat(e.getCause()).isNull();
			});
		AiUsageLogImpl row = loggedRow();
		assertThat(row.getErrorMessage()).contains("500").doesNotContain(SECRET);
		assertThat(row.getErrorCode()).isEqualTo("AiSpeechException");
	}

	/**
	 * No retry: neither the service nor the HTTP client repeats a request,
	 * also not on HTTP 503 and 429 (the default client of HttpClientService
	 * repeats these once).
	 */
	@Test
	public void noRetry() {
		for (int code : new int[] { 503, 429, 500 }) {
			requests.set(0);
			respond(code, "application/json", "{}");
			assertThatThrownBy(() -> service.transcribe(WAV, "audio/wav", "de", ctx)).isInstanceOf(AiSpeechException.class);
			assertThat(requests.get()).as("HTTP " + code).isEqualTo(1);
		}
	}

	@Test
	public void redirectIsNotFollowed() {
		status = 302;
		responseType = null;
		responseBody = null;
		redirectTarget = "http://127.0.0.1:" + stub.getAddress().getPort() + "/elsewhere";

		assertThatThrownBy(() -> service.synthesize("Guten Tag.", null, ctx))
			.isInstanceOfSatisfying(AiSpeechException.class, e -> assertThat(e.getStatus()).isEqualTo(302));
		assertThat(redirected.get()).isZero();
	}

	@Test
	public void usageRowPerCallWithoutText() {
		respond(200, "application/json", "{\"text\":\"Guten Tag.\"}");
		service.transcribe(WAV, "audio/wav", "de", ctx);
		AiUsageLogImpl stt = loggedRow();
		assertThat(stt.getAiFeature()).isEqualTo(AiFeature.SpeechToText.getType());
		assertThat(stt.getModelProvider()).isEqualTo("Generic_7");
		assertThat(stt.getRequestModel()).isEqualTo("whisper-stub");
		assertThat(stt.getStatus()).isEqualTo(AiUsageLogStatus.SUCCESS);
		assertThat(stt.getUsageContextType()).isEqualTo("test-voice");
		assertThat(stt.getUsageContextId()).isEqualTo("conv-1");
		assertThat(stt.getRequestTextLength()).isNull();
		assertThat(stt.getDurationMillis()).isNotNull();

		usageLogDao = mock(AiUsageLogDAO.class);
		service = new AiSpeechServiceImpl(aiModule, httpClientService, usageLogDao, mock(DB.class));
		respond(200, "audio/wav", WAV);
		service.synthesize("Guten Tag.", null, ctx);
		AiUsageLogImpl tts = loggedRow();
		assertThat(tts.getAiFeature()).isEqualTo(AiFeature.TextToSpeech.getType());
		assertThat(tts.getRequestModel()).isEqualTo("tts-stub");
		assertThat(tts.getRequestTextLength()).isEqualTo(10L);
		assertThat(tts.getErrorMessage()).isNull();
	}

	/**
	 * The overloads for the test of the administration use the provider,
	 * model and voice of the form, also when the feature is switched off.
	 */
	@Test
	public void overloadsUseGivenConfiguration() {
		when(aiModule.isSpeechToTextEnabled()).thenReturn(false);
		when(aiModule.isTextToSpeechEnabled()).thenReturn(false);

		respond(200, "application/json", "{\"text\":\"Good morning.\"}");
		AiTranscription transcription = service.transcribe(WAV, "audio/mpeg", "en", "Generic_7", "stt-form", null);
		assertThat(transcription.text()).isEqualTo("Good morning.");
		assertThat(lastBody).contains("stt-form").doesNotContain("whisper-stub");

		respond(200, "audio/wav", WAV);
		AiSpeechAudio audio = service.synthesize("Good morning.", "Generic_7", "tts-form", "voice_form", null);
		assertThat(audio.contentType()).isEqualTo("audio/wav");
		assertThat(lastBody).contains("\"model\":\"tts-form\"", "\"voice\":\"voice_form\"");
	}

	@Test
	public void overloadsRefuseUnknownProviderAndBlankValues() {
		assertThatThrownBy(() -> service.transcribe(WAV, "audio/wav", "en", "OpenAI", "stt-form", null))
			.isInstanceOf(AiSpeechException.class);
		assertThatThrownBy(() -> service.transcribe(WAV, "audio/wav", "en", "Generic_7", " ", null))
			.isInstanceOf(AiSpeechException.class);
		assertThatThrownBy(() -> service.synthesize("Hello.", "Generic_7", "tts-form", null, null))
			.isInstanceOf(AiSpeechException.class);
		assertThat(requests.get()).isZero();
	}

	@Test
	public void voices_requestShape() {
		respond(200, "application/json", "[\"alloy\",\"voice_481\"]");

		assertThat(service.getVoices("Generic_7")).containsExactly("alloy", "voice_481");
		assertThat(lastMethod).isEqualTo("GET");
		assertThat(lastPath).isEqualTo("/v1/audio/voices");
		assertThat(lastAuthorization).isEqualTo("Bearer stub-key");
		verify(usageLogDao, never()).create(any());
	}

	@Test
	public void voices_formats() {
		respond(200, "application/json", "{\"voices\":[{\"id\":\"a\"},{\"voice_id\":\"b\"},{\"name\":\"c\"},\"d\"]}");
		assertThat(service.getVoices("Generic_7")).containsExactly("a", "b", "c", "d");

		respond(200, "application/json", "{\"object\":\"list\",\"data\":[{\"id\":\"e\",\"name\":\"E\"}]}");
		assertThat(service.getVoices("Generic_7")).containsExactly("e");
	}

	@Test
	public void voices_emptyWithoutListOrOnError() {
		for (int code : new int[] { 404, 405, 500 }) {
			respond(code, "application/json", "[\"" + SECRET + "\"]");
			assertThat(service.getVoices("Generic_7")).as("HTTP " + code).isEmpty();
		}
		respond(200, "text/html", "<html>" + SECRET + "</html>");
		assertThat(service.getVoices("Generic_7")).isEmpty();
		respond(200, "application/json", "{\"models\":[\"x\"]}");
		assertThat(service.getVoices("Generic_7")).isEmpty();
		respond(200, "application/json", "[1, true, {\"voice\":\"x\"}]");
		assertThat(service.getVoices("Generic_7")).isEmpty();

		assertThat(service.getVoices("OpenAI")).isEmpty();
		assertThat(service.getVoices(null)).isEmpty();
	}

	@Test
	public void voices_limits() {
		StringBuilder many = new StringBuilder("[");
		for (int i = 0; i < AiSpeechService.MAX_VOICES + 50; i++) {
			many.append(i == 0 ? "" : ",").append("\"v").append(i).append('"');
		}
		many.append(']');
		assertThat(AiSpeechServiceImpl.parseVoices(many.toString().getBytes(StandardCharsets.UTF_8)))
			.hasSize(AiSpeechService.MAX_VOICES)
			.startsWith("v0", "v1");

		String tooLong = "x".repeat(AiSpeechService.MAX_LISTED_VOICE_LENGTH + 1);
		String body = "[\" ok \",\"ok\",\"\",\"" + tooLong + "\",\"bad\\u0007voice\",\"<b>x</b>\"]";
		assertThat(AiSpeechServiceImpl.parseVoices(body.getBytes(StandardCharsets.UTF_8)))
			.containsExactly("ok", "<b>x</b>");

		byte[] large = ("[\"" + "x".repeat(AiSpeechService.MAX_VOICES_RESPONSE_BYTES) + "\"]").getBytes(StandardCharsets.UTF_8);
		respond(200, "application/json", large);
		assertThat(service.getVoices("Generic_7")).isEmpty();
	}

	@Test
	public void refusedInputWritesNoUsageRow() {
		assertThatThrownBy(() -> service.transcribe(WAV, "text/plain", "de", ctx)).isInstanceOf(AiSpeechException.class);
		verify(usageLogDao, never()).create(any());
	}

	private volatile String redirectTarget;

	private AiUsageLogImpl loggedRow() {
		ArgumentCaptor<AiUsageLogImpl> row = ArgumentCaptor.forClass(AiUsageLogImpl.class);
		verify(usageLogDao).create(row.capture());
		return row.getValue();
	}

	private void respond(int code, String type, String body) {
		respond(code, type, body.getBytes(StandardCharsets.UTF_8));
	}

	private void respond(int code, String type, byte[] body) {
		status = code;
		responseType = type;
		responseBody = body;
	}

	private void answer(HttpExchange exchange) throws IOException {
		requests.incrementAndGet();
		lastPath = exchange.getRequestURI().getPath();
		lastMethod = exchange.getRequestMethod();
		lastAuthorization = exchange.getRequestHeaders().getFirst("Authorization");
		lastBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
		if (redirectTarget != null) {
			exchange.getResponseHeaders().add("Location", redirectTarget);
		}
		if (responseType != null) {
			exchange.getResponseHeaders().add("Content-Type", responseType);
		}
		byte[] body = responseBody == null ? new byte[0] : responseBody;
		exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
		if (body.length > 0) {
			try (OutputStream out = exchange.getResponseBody()) {
				out.write(body);
			}
		}
		exchange.close();
	}
}
