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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.entity.mime.MultipartEntityBuilder;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.util.Timeout;
import org.apache.logging.log4j.Logger;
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
import org.olat.core.logging.Tracing;
import org.olat.core.util.StringHelper;
import org.olat.core.util.httpclient.HttpClientService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Two calls of the OpenAI-compatible audio API of a generic provider
 * instance:
 * <ul>
 * <li>Speech to text: <code>POST {base}/audio/transcriptions</code>, a
 * multipart form with <code>file</code>, <code>model</code>, the optional
 * <code>language</code> and <code>response_format=verbose_json</code>; a
 * JSON response with <code>text</code>, <code>duration</code> and the
 * <code>no_speech_prob</code> of each segment.</li>
 * <li>Text to speech: <code>POST {base}/audio/speech</code>, a JSON body with
 * <code>model</code>, <code>voice</code> and <code>input</code>; the audio
 * bytes as response.</li>
 * <li>Voice list for the administration: <code>GET {base}/audio/voices</code>,
 * not part of the OpenAI API, thus most providers answer 404 or 405 and the
 * list is empty. No row of the AI usage log.</li>
 * </ul>
 * LangChain4j 1.24.1 is not used: its transcription model sends no
 * <code>response_format</code> and returns the text only, thus no
 * <code>no_speech_prob</code> for the silence rule, and it retries.
 * <p>
 * The HTTP client of OpenOlat with the protection profile of the AI module,
 * without retries and without redirects. Each call has a hard deadline: the
 * timeouts of the request and a timer that aborts it. The body of a response
 * outside 2xx is never read; an accepted body is read up to its limit only.
 * The log lines name the call, the HTTP status, sizes and durations, never a
 * text, the audio, a URL or a key.
 *
 * Initial date: 2026-12-01<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
@Service
public class AiSpeechServiceImpl implements AiSpeechService {

	private static final Logger log = Tracing.createLoggerFor(AiSpeechServiceImpl.class);

	private static final String CALL_STT = "Speech to text";
	private static final String CALL_TTS = "Text to speech";
	private static final String CALL_VOICES = "Voice list";
	private static final Pattern LANGUAGE = Pattern.compile("[a-z]{2,3}");
	/** A voice id is a short token of the provider */
	private static final int MAX_VOICE_LENGTH = 128;
	private static final ObjectMapper VOICES_READER = new ObjectMapper();

	private final AiModule aiModule;
	private final HttpClientService httpClientService;
	private final AiUsageLogDAO usageLogDao;
	private final DB dbInstance;
	private final ObjectMapper objectMapper = new ObjectMapper();

	@Autowired
	public AiSpeechServiceImpl(AiModule aiModule, HttpClientService httpClientService, AiUsageLogDAO usageLogDao, DB dbInstance) {
		this.aiModule = aiModule;
		this.httpClientService = httpClientService;
		this.usageLogDao = usageLogDao;
		this.dbInstance = dbInstance;
	}

	@Override
	public boolean isTranscriptionAvailable() {
		return transcriptionConfig() != null;
	}

	@Override
	public boolean isSynthesisAvailable() {
		return synthesisConfig() != null;
	}

	/**
	 * Resolved at each call, thus a change in the administration applies at
	 * once.
	 *
	 * @return The configuration, <code>null</code> if not available
	 */
	private Config transcriptionConfig() {
		if (!aiModule.isSpeechToTextEnabled()) {
			return null;
		}
		return config(aiModule.getSpeechToTextSpiId(), aiModule.getSpeechToTextModel(), "-");
	}

	private Config synthesisConfig() {
		if (!aiModule.isTextToSpeechEnabled()) {
			return null;
		}
		return config(aiModule.getTextToSpeechSpiId(), aiModule.getTextToSpeechModel(), aiModule.getTextToSpeechVoice());
	}

	private Config config(String spiId, String model, String voice) {
		if (!StringHelper.containsNonWhitespace(model) || !StringHelper.containsNonWhitespace(voice)) {
			return null;
		}
		GenericAiSpiInstance provider = aiModule.resolveSpeechProvider(spiId);
		if (provider == null || !StringHelper.containsNonWhitespace(provider.getBaseUrl())) {
			return null;
		}
		String apiKey = provider.getApiKey();
		return new Config(provider.getId(), provider.getBaseUrl().trim(),
				StringHelper.containsNonWhitespace(apiKey) ? apiKey.trim() : null, model.trim(), voice.trim());
	}

	@Override
	public AiTranscription transcribe(byte[] audio, String contentType, String language, AiUsageContext ctx) {
		return transcribe(transcriptionConfig(), audio, contentType, language, ctx);
	}

	@Override
	public AiTranscription transcribe(byte[] audio, String contentType, String language, String spiId, String model,
			AiUsageContext ctx) {
		return transcribe(config(spiId, model, "-"), audio, contentType, language, ctx);
	}

	private AiTranscription transcribe(Config config, byte[] audio, String contentType, String language, AiUsageContext ctx) {
		if (config == null) {
			throw new AiSpeechException(CALL_STT + " is not available");
		}
		String type = acceptedAudioType(contentType);
		if (type == null) {
			throw new AiSpeechException(CALL_STT + ": the audio type is not accepted");
		}
		if (audio == null || audio.length == 0 || audio.length > MAX_AUDIO_BYTES) {
			throw new AiSpeechException(CALL_STT + ": the audio size is not accepted");
		}

		long start = System.nanoTime();
		try {
			HttpPost post = new HttpPost(endpointUrl(config.baseUrl(), "audio/transcriptions"));
			authorize(post, config);
			post.addHeader("Accept", "application/json");
			ContentType text = ContentType.TEXT_PLAIN.withCharset(StandardCharsets.UTF_8);
			MultipartEntityBuilder entity = MultipartEntityBuilder.create()
					.addBinaryBody("file", audio, ContentType.create(type), "audio." + fileExtension(type))
					.addTextBody("model", config.model(), text)
					.addTextBody("response_format", "verbose_json", text);
			String languageCode = languageCode(language);
			if (languageCode != null) {
				entity.addTextBody("language", languageCode, text);
			}
			post.setEntity(entity.build());

			Response response = send(post, TRANSCRIPTION_DEADLINE, MAX_TRANSCRIPTION_RESPONSE_BYTES, CALL_STT);
			AiTranscription transcription = parseTranscription(response.body());
			writeUsageLog(AiFeature.SpeechToText, config, ctx, start, null, null);
			return transcription;
		} catch (AiSpeechException e) {
			writeUsageLog(AiFeature.SpeechToText, config, ctx, start, null, e);
			throw e;
		}
	}

	private AiTranscription parseTranscription(byte[] body) {
		JsonNode json;
		try {
			json = objectMapper.readTree(body);
		} catch (IOException e) {
			throw new AiSpeechException(CALL_STT + ": the response is not JSON");
		}
		JsonNode textNode = json == null ? null : json.get("text");
		if (textNode == null || !textNode.isTextual()) {
			throw new AiSpeechException(CALL_STT + ": the response has no text");
		}
		JsonNode durationNode = json.get("duration");
		Double duration = durationNode != null && durationNode.isNumber() ? Double.valueOf(durationNode.asDouble()) : null;
		List<Double> noSpeechProbabilities = new ArrayList<>();
		JsonNode segments = json.get("segments");
		if (segments != null && segments.isArray()) {
			for (JsonNode segment : segments) {
				JsonNode prob = segment.get("no_speech_prob");
				// a segment without the value counts as speech
				noSpeechProbabilities.add(Double.valueOf(prob != null && prob.isNumber() ? prob.asDouble() : 0.0d));
			}
		}
		return new AiTranscription(textNode.asText(), duration, noSpeechProbabilities);
	}

	@Override
	public AiSpeechAudio synthesize(String text, String voiceId, AiUsageContext ctx) {
		return synthesize(synthesisConfig(), text, voiceId, ctx);
	}

	@Override
	public AiSpeechAudio synthesize(String text, String spiId, String model, String voiceId, AiUsageContext ctx) {
		return synthesize(config(spiId, model, voiceId), text, null, ctx);
	}

	private AiSpeechAudio synthesize(Config config, String text, String voiceId, AiUsageContext ctx) {
		if (config == null) {
			throw new AiSpeechException(CALL_TTS + " is not available");
		}
		if (!StringHelper.containsNonWhitespace(text)) {
			throw new AiSpeechException(CALL_TTS + ": the text is empty");
		}
		String input = text.trim();
		if (input.length() > MAX_SYNTHESIS_CHARS) {
			throw new AiSpeechException(CALL_TTS + ": the text is too long");
		}
		String voice = StringHelper.containsNonWhitespace(voiceId) ? voiceId.trim() : config.voice();
		if (voice.length() > MAX_VOICE_LENGTH) {
			throw new AiSpeechException(CALL_TTS + ": the voice is not accepted");
		}

		long start = System.nanoTime();
		Long textLength = Long.valueOf(input.length());
		try {
			HttpPost post = new HttpPost(endpointUrl(config.baseUrl(), "audio/speech"));
			authorize(post, config);
			ObjectNode body = objectMapper.createObjectNode();
			body.put("model", config.model());
			body.put("input", input);
			body.put("voice", voice);
			post.setEntity(new StringEntity(body.toString(), ContentType.APPLICATION_JSON));

			Response response = send(post, SYNTHESIS_DEADLINE, MAX_SYNTHESIS_RESPONSE_BYTES, CALL_TTS);
			byte[] audio = response.body();
			String type = audioType(audio);
			if (type == null) {
				throw new AiSpeechException(CALL_TTS + ": the response is not audio");
			}
			writeUsageLog(AiFeature.TextToSpeech, config, ctx, start, textLength, null);
			return new AiSpeechAudio(audio, type);
		} catch (AiSpeechException e) {
			writeUsageLog(AiFeature.TextToSpeech, config, ctx, start, textLength, e);
			throw e;
		}
	}

	@Override
	public List<String> getVoices(String spiId) {
		GenericAiSpiInstance provider = aiModule.resolveSpeechProvider(spiId);
		if (provider == null || !StringHelper.containsNonWhitespace(provider.getBaseUrl())) {
			return List.of();
		}
		long start = System.nanoTime();
		try {
			HttpGet get = new HttpGet(endpointUrl(provider.getBaseUrl(), "audio/voices"));
			String apiKey = provider.getApiKey();
			if (StringHelper.containsNonWhitespace(apiKey)) {
				get.addHeader("Authorization", "Bearer " + apiKey.trim());
			}
			get.addHeader("Accept", "application/json");
			Response response = execute(get, VOICES_DEADLINE, MAX_VOICES_RESPONSE_BYTES);
			if (response.status() < 200 || response.status() >= 300) {
				// most providers have no list of voices: not an error
				log.debug("AI speech: {} answered HTTP {} after {} ms", CALL_VOICES, response.status(), elapsedMillis(start));
				return List.of();
			}
			List<String> voices = parseVoices(response.body());
			log.debug("AI speech: {} took {} ms, {} voices", CALL_VOICES, elapsedMillis(start), voices.size());
			return voices;
		} catch (IOException | RuntimeException e) {
			String failure = deadlineOver(e) ? "deadline" : e.getClass().getSimpleName();
			log.debug("AI speech: {} failed after {} ms: {}", CALL_VOICES, elapsedMillis(start), failure);
			return List.of();
		}
	}

	/**
	 * Reads a voice list in one of the formats of OpenAI-compatible servers:
	 * a JSON array, or an object with the array under <code>voices</code> or
	 * <code>data</code>. An entry is a string, or an object with the id under
	 * <code>id</code>, <code>voice_id</code> or <code>name</code>. An entry
	 * that is blank, longer than {@link AiSpeechService#MAX_LISTED_VOICE_LENGTH}
	 * or holds a control character is left out, as a second entry with the
	 * same id. At most {@link AiSpeechService#MAX_VOICES} voices.
	 *
	 * @param body The body of the response
	 * @return The voice ids, empty for a body in another format
	 */
	static List<String> parseVoices(byte[] body) {
		JsonNode json;
		try {
			json = VOICES_READER.readTree(body);
		} catch (IOException e) {
			return List.of();
		}
		JsonNode array = null;
		if (json != null && json.isArray()) {
			array = json;
		} else if (json != null && json.isObject()) {
			array = json.get("voices");
			if (array == null || !array.isArray()) {
				array = json.get("data");
			}
		}
		if (array == null || !array.isArray()) {
			return List.of();
		}
		Set<String> voices = new LinkedHashSet<>();
		for (JsonNode entry : array) {
			String voice = voiceId(entry);
			if (voice != null) {
				voices.add(voice);
				if (voices.size() >= MAX_VOICES) {
					break;
				}
			}
		}
		return List.copyOf(voices);
	}

	private static String voiceId(JsonNode entry) {
		JsonNode idNode = entry;
		if (entry != null && entry.isObject()) {
			idNode = null;
			for (String field : new String[] { "id", "voice_id", "name" }) {
				JsonNode candidate = entry.get(field);
				if (candidate != null && candidate.isTextual()) {
					idNode = candidate;
					break;
				}
			}
		}
		if (idNode == null || !idNode.isTextual()) {
			return null;
		}
		String voice = idNode.asText().trim();
		if (voice.isEmpty() || voice.length() > MAX_LISTED_VOICE_LENGTH) {
			return null;
		}
		for (int i = 0; i < voice.length(); i++) {
			if (Character.isISOControl(voice.charAt(i))) {
				return null;
			}
		}
		return voice;
	}

	private static void authorize(HttpUriRequestBase request, Config config) {
		if (config.apiKey() != null) {
			request.addHeader("Authorization", "Bearer " + config.apiKey());
		}
	}

	/**
	 * @param contentType A content type, with or without parameters
	 * @return The accepted type without parameters, <code>null</code> if the
	 *         type is not one of {@link AiSpeechService#ACCEPTED_AUDIO_TYPES}
	 */
	static String acceptedAudioType(String contentType) {
		if (!StringHelper.containsNonWhitespace(contentType)) {
			return null;
		}
		String type = contentType;
		int semicolon = type.indexOf(';');
		if (semicolon >= 0) {
			type = type.substring(0, semicolon);
		}
		type = type.trim().toLowerCase(Locale.ROOT);
		return ACCEPTED_AUDIO_TYPES.contains(type) ? type : null;
	}

	/**
	 * @return The ISO 639 code in lower case, <code>null</code> for a blank or
	 *         a malformed hint: the model then detects the language
	 */
	static String languageCode(String language) {
		if (!StringHelper.containsNonWhitespace(language)) {
			return null;
		}
		String code = language.trim().toLowerCase(Locale.ROOT);
		return LANGUAGE.matcher(code).matches() ? code : null;
	}

	private static String fileExtension(String type) {
		return switch (type) {
			case "audio/ogg" -> "ogg";
			case "audio/mp4" -> "mp4";
			case "audio/wav" -> "wav";
			case "audio/mpeg" -> "mp3";
			default -> "webm";
		};
	}

	static String endpointUrl(String baseUrl, String path) {
		String base = baseUrl.trim();
		while (base.endsWith("/")) {
			base = base.substring(0, base.length() - 1);
		}
		return base + "/" + path;
	}

	/**
	 * The type of the audio by its first bytes only. A content type header
	 * does not count: a body that is no known audio format fails, whatever
	 * the header says.
	 *
	 * @param audio The body of the response
	 * @return The content type, or <code>null</code> if the data is not audio
	 */
	static String audioType(byte[] audio) {
		if (audio == null || audio.length < 12) {
			return null;
		}
		if (startsWith(audio, 0, "RIFF") && startsWith(audio, 8, "WAVE")) {
			return "audio/wav";
		}
		if (startsWith(audio, 0, "ID3")) {
			return "audio/mpeg";
		}
		int b0 = audio[0] & 0xFF;
		int b1 = audio[1] & 0xFF;
		if (b0 == 0xFF && (b1 & 0xF6) == 0xF0) {
			return "audio/aac";
		}
		if (b0 == 0xFF && (b1 & 0xE0) == 0xE0 && (b1 & 0x06) != 0) {
			return "audio/mpeg";
		}
		if (startsWith(audio, 0, "OggS")) {
			return "audio/ogg";
		}
		if (startsWith(audio, 0, "fLaC")) {
			return "audio/flac";
		}
		if (startsWith(audio, 4, "ftyp")) {
			return "audio/mp4";
		}
		if (b0 == 0x1A && b1 == 0x45 && (audio[2] & 0xFF) == 0xDF && (audio[3] & 0xFF) == 0xA3) {
			return "audio/webm";
		}
		return null;
	}

	private static boolean startsWith(byte[] data, int offset, String ascii) {
		if (data.length < offset + ascii.length()) {
			return false;
		}
		for (int i = 0; i < ascii.length(); i++) {
			if (data[offset + i] != (byte)ascii.charAt(i)) {
				return false;
			}
		}
		return true;
	}

	private Response send(HttpUriRequestBase post, Duration deadline, int maxBytes, String callName) {
		long start = System.nanoTime();
		Response response;
		try {
			response = execute(post, deadline, maxBytes);
		} catch (IOException | RuntimeException e) {
			String failure = deadlineOver(e) ? "deadline" : e.getClass().getSimpleName();
			log.info("AI speech: {} failed after {} ms: {}", callName, elapsedMillis(start), failure);
			throw new AiSpeechException(callName + " failed: " + failure);
		}
		if (response.status() < 200 || response.status() >= 300) {
			log.info("AI speech: {} failed after {} ms with HTTP {}", callName, elapsedMillis(start), response.status());
			throw new AiSpeechException(callName + " failed with HTTP " + response.status(), response.status());
		}
		log.debug("AI speech: {} took {} ms, {} bytes", callName, elapsedMillis(start), response.body().length);
		return response;
	}

	private static boolean deadlineOver(Throwable e) {
		return e instanceof DeadlineException;
	}

	/**
	 * Sends the request without retries and without redirects. A timer
	 * aborts the request when the deadline is over, thus the call returns
	 * after the deadline at the latest, also when the provider sends slowly.
	 *
	 * @return The status and, for a status in 2xx, the body
	 * @throws IOException On a network failure, a timeout or a body larger
	 *         than <code>maxBytes</code>
	 */
	private Response execute(HttpUriRequestBase post, Duration deadline, int maxBytes) throws IOException {
		Timeout timeout = Timeout.ofMilliseconds(deadline.toMillis());
		post.setConfig(RequestConfig.custom()
				.setResponseTimeout(timeout)
				.setConnectionRequestTimeout(timeout)
				.setRedirectsEnabled(false)
				.build());
		AtomicBoolean deadlineOver = new AtomicBoolean(false);
		CompletableFuture<Void> abort = CompletableFuture.runAsync(() -> {
				deadlineOver.set(true);
				post.cancel();
			}, CompletableFuture.delayedExecutor(deadline.toMillis(), TimeUnit.MILLISECONDS));
		try (CloseableHttpClient httpClient = httpClientService.createHttpClientBuilder(AiModule.PROTECTION_PROFILE)
				.disableAutomaticRetries()
				.disableRedirectHandling()
				.build()) {
			return httpClient.execute(post, httpResponse -> {
				int code = httpResponse.getCode();
				if (code < 200 || code >= 300) {
					// the body of an error is never read
					return new Response(code, new byte[0]);
				}
				HttpEntity entity = httpResponse.getEntity();
				if (entity == null) {
					return new Response(code, new byte[0]);
				}
				try (InputStream in = entity.getContent()) {
					return new Response(code, readLimited(in, maxBytes));
				}
			});
		} catch (IOException | RuntimeException e) {
			if (deadlineOver.get()) {
				throw new DeadlineException();
			}
			throw e;
		} finally {
			abort.cancel(false);
		}
	}

	private static byte[] readLimited(InputStream in, int maxBytes) throws IOException {
		if (in == null) {
			return new byte[0];
		}
		ByteArrayOutputStream out = new ByteArrayOutputStream(Math.min(maxBytes, 64 * 1024));
		byte[] buffer = new byte[8192];
		int total = 0;
		int read;
		while ((read = in.read(buffer)) != -1) {
			total += read;
			if (total > maxBytes) {
				throw new IOException("The response is larger than " + maxBytes + " bytes");
			}
			out.write(buffer, 0, read);
		}
		return out.toByteArray();
	}

	/**
	 * Writes one row of the AI usage log and commits it: the row stays when
	 * the caller rolls back. Never throws, never stores text or audio.
	 */
	private void writeUsageLog(AiFeature feature, Config config, AiUsageContext ctx, long start, Long textLength,
			AiSpeechException error) {
		try {
			AiUsageLogImpl entry = new AiUsageLogImpl();
			entry.setAiFeature(feature.getType());
			entry.setModelProvider(config.spiId());
			entry.setRequestModel(config.model());
			entry.setDurationMillis(Long.valueOf(elapsedMillis(start)));
			entry.setRequestTextLength(textLength);
			if (ctx != null) {
				entry.setUsageContextType(ctx.usageContextType());
				entry.setUsageContextId(ctx.usageContextId());
				entry.setIdentity(ctx.identity());
				entry.setResourceType(ctx.resourceType());
				entry.setResourceId(ctx.resourceId());
				entry.setResourceSubId(ctx.resourceSubId());
				if (ctx.locale() != null) {
					entry.setLocale(ctx.locale().toString());
				}
			}
			if (error == null) {
				entry.setStatus(AiUsageLogStatus.SUCCESS);
			} else {
				entry.setStatus(AiUsageLogStatus.FAILED);
				entry.setErrorCode(error.getClass().getSimpleName());
				// fixed words, an exception class or the HTTP status, see AiSpeechException
				entry.setErrorMessage(error.getMessage());
			}
			usageLogDao.create(entry);
			dbInstance.commit();
		} catch (Exception e) {
			log.warn("AI speech: cannot write the AI usage log: {}", e.getClass().getSimpleName());
		}
	}

	private static long elapsedMillis(long start) {
		return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
	}

	/**
	 * One resolved configuration. The key never leaves this class.
	 */
	private record Config(String spiId, String baseUrl, String apiKey, String model, String voice) {

		@Override
		public String toString() {
			return "Config[" + spiId + ", " + model + "]";
		}
	}

	private record Response(int status, byte[] body) {
		//
	}

	/**
	 * The timer aborted the request.
	 */
	private static class DeadlineException extends IOException {

		private static final long serialVersionUID = -1904532731409812771L;

		DeadlineException() {
			super("The deadline is over");
		}
	}
}
