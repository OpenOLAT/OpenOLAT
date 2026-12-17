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
package org.olat.core.commons.services.ai;

import java.time.Duration;
import java.util.List;

import org.olat.core.commons.services.ai.model.AiUsageContext;
import org.olat.core.commons.services.ai.speech.AiSpeechAudio;
import org.olat.core.commons.services.ai.speech.AiSpeechException;
import org.olat.core.commons.services.ai.speech.AiTranscription;

/**
 * Speech to text and text to speech for any module. The two AI features
 * {@link AiFeature#SpeechToText} ("Spracherkennung") and
 * {@link AiFeature#TextToSpeech} ("Sprachausgabe") hold the configuration:
 * on or off, the provider, the model and, for text to speech, the default
 * voice. Only generic OpenAI-compatible provider instances can do speech;
 * the service reads their base URL and API key, and neither leaves the
 * server.
 * <p>
 * The limits below are fixed. They are the second line of defence: a caller
 * checks its own, smaller limits first. A call has no retry. Each call writes
 * one row of the AI usage log with the feature, the provider, the model, the
 * duration and the status, never audio or text. An error names the call,
 * the exception class and the HTTP status only, never a body of the provider.
 * <p>
 * The text of a transcription and the audio of a synthesis come from the
 * provider and are untrusted: the caller validates the text as it validates
 * typed input.
 *
 * Initial date: 2026-12-01<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public interface AiSpeechService {

	/** The audio types that {@link #transcribe(byte[], String, String, AiUsageContext)} accepts */
	List<String> ACCEPTED_AUDIO_TYPES = List.of("audio/webm", "audio/ogg", "audio/mp4", "audio/wav", "audio/mpeg");
	/** The largest audio for one transcription: 10 MB */
	int MAX_AUDIO_BYTES = 10 * 1024 * 1024;
	/** The longest text for one synthesis */
	int MAX_SYNTHESIS_CHARS = 4000;
	/** The largest JSON response of a transcription: 256 KB */
	int MAX_TRANSCRIPTION_RESPONSE_BYTES = 256 * 1024;
	/** The largest audio response of a synthesis: 10 MB */
	int MAX_SYNTHESIS_RESPONSE_BYTES = 10 * 1024 * 1024;
	/** The deadline of one transcription, connection and response included */
	Duration TRANSCRIPTION_DEADLINE = Duration.ofSeconds(20);
	/** The deadline of one synthesis, connection and response included */
	Duration SYNTHESIS_DEADLINE = Duration.ofSeconds(20);
	/** The deadline of the request for the voice list, connection and response included */
	Duration VOICES_DEADLINE = Duration.ofSeconds(5);
	/** The largest JSON response of the voice list: 256 KB */
	int MAX_VOICES_RESPONSE_BYTES = 256 * 1024;
	/** The most voices of a voice list */
	int MAX_VOICES = 200;
	/** The longest voice id of a voice list, a longer id is left out */
	int MAX_LISTED_VOICE_LENGTH = 100;

	/**
	 * @return true if speech to text is switched on and its provider (an
	 *         enabled generic instance with a base URL) and model are set
	 */
	boolean isTranscriptionAvailable();

	/**
	 * @return true if text to speech is switched on and its provider, model
	 *         and default voice are set
	 */
	boolean isSynthesisAvailable();

	/**
	 * Transcribes a recording.
	 *
	 * @param audio The recording, 1 byte to {@link #MAX_AUDIO_BYTES}
	 * @param contentType One of {@link #ACCEPTED_AUDIO_TYPES}, parameters such
	 *        as <code>;codecs=opus</code> are allowed
	 * @param language The language of the speech as ISO 639-1 code, for
	 *        example "de", <code>null</code> to let the model detect it
	 * @param ctx The usage context of the log row
	 * @return The transcription, see {@link AiTranscription#isSilence()}
	 * @throws AiSpeechException If the feature is not available, the audio is
	 *         not accepted or the call fails
	 */
	AiTranscription transcribe(byte[] audio, String contentType, String language, AiUsageContext ctx);

	/**
	 * Speaks a text.
	 *
	 * @param text The text, 1 to {@link #MAX_SYNTHESIS_CHARS} characters
	 * @param voiceId A voice of the model, <code>null</code> for the default
	 *        voice of the feature
	 * @param ctx The usage context of the log row
	 * @return The audio, its type detected from its first bytes
	 * @throws AiSpeechException If the feature is not available, the text is
	 *         not accepted, the call fails or the response is not audio
	 */
	AiSpeechAudio synthesize(String text, String voiceId, AiUsageContext ctx);

	/**
	 * Transcribes a recording with the given provider and model, not with the
	 * configuration of the feature. For the test in the administration: the
	 * feature need not be switched on or saved. Same checks, limits and usage
	 * log as {@link #transcribe(byte[], String, String, AiUsageContext)}.
	 *
	 * @param spiId The id of an enabled generic provider instance
	 * @param model The name of the model
	 * @throws AiSpeechException If the provider or the model is not usable,
	 *         the audio is not accepted or the call fails
	 */
	AiTranscription transcribe(byte[] audio, String contentType, String language, String spiId, String model,
			AiUsageContext ctx);

	/**
	 * Speaks a text with the given provider, model and voice, not with the
	 * configuration of the feature. For the test in the administration: the
	 * feature need not be switched on or saved. Same checks, limits and usage
	 * log as {@link #synthesize(String, String, AiUsageContext)}.
	 *
	 * @param spiId The id of an enabled generic provider instance
	 * @param model The name of the model
	 * @param voiceId The voice
	 * @throws AiSpeechException If the provider, the model or the voice is not
	 *         usable, the text is not accepted, the call fails or the
	 *         response is not audio
	 */
	AiSpeechAudio synthesize(String text, String spiId, String model, String voiceId, AiUsageContext ctx);

	/**
	 * The voices that a provider lists. There is no standard endpoint for
	 * voices: the service asks <code>GET {base}/audio/voices</code> once,
	 * with {@link #VOICES_DEADLINE}, without retry and without redirect. A
	 * provider without this endpoint, an error or an unknown response format
	 * give an empty list. The voice ids come from the provider and are
	 * untrusted text: at most {@link #MAX_VOICES}, each of at most
	 * {@link #MAX_LISTED_VOICE_LENGTH} characters. No row of the AI usage log.
	 *
	 * @param spiId The id of an enabled generic provider instance
	 * @return The voice ids in the order of the provider, never <code>null</code>
	 */
	List<String> getVoices(String spiId);

}
