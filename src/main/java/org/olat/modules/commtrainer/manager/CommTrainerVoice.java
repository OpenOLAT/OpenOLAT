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
package org.olat.modules.commtrainer.manager;

import java.time.Duration;
import java.util.List;

import org.olat.core.commons.services.ai.AiModule;
import org.olat.core.commons.services.ai.AiSpeechService;
import org.olat.core.commons.services.ai.conversation.manager.ConversationAiClient;
import org.olat.core.commons.services.ai.conversation.manager.ConversationAiClient.Permit;
import org.olat.core.commons.services.ai.model.AiUsageContext;
import org.olat.core.commons.services.ai.speech.AiSpeechAudio;
import org.olat.core.commons.services.ai.speech.AiSpeechException;
import org.olat.core.commons.services.ai.speech.AiTranscription;
import org.olat.modules.commtrainer.manager.CommTrainerVoiceStyle.Voices;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario.SimulatedPerson;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * The voice mode of the Communication Trainer on the AI speech service
 * ({@link AiSpeechService}). Voice is available exactly when both speech
 * features of the AI administration are switched on and configured; the
 * provider, the models and the default voice come from there only.
 * <p>
 * The trainer adds its own rules: the language of the scenario for the
 * transcription, the silence rule (a transcript of a recording without
 * speech is empty), the voice of the scenario (<code>female</code> or
 * <code>male</code>) mapped to a voice id of the properties
 * <code>ai.comm.trainer.voice.female</code> and
 * <code>.male</code>, and the mood tag of {@link CommTrainerVoiceStyle}.
 * <p>
 * Each call takes one permit of a limiter of the conversation engine and
 * waits at most {@link #PERMIT_WAIT} for it. The speech calls of a provider
 * have their own limiter ({@link #limiterKey(String)}): speech load never
 * makes a chat turn busy (security check of 1 Dec 2026, I-1).
 * <p>
 * A transcription of more than {@link #MAX_TRANSCRIPTION_SECONDS} seconds of
 * audio, by the duration that the provider returns, is refused: the
 * recording limit of the browser is no limit of the server. Without a
 * duration of the provider the upload size cap of the mapper applies.
 *
 * Initial date: 2026-12-01<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
@Service
public class CommTrainerVoice {

	/** The most time a voice call waits for a free permit of its provider */
	static final Duration PERMIT_WAIT = Duration.ofSeconds(2);
	/** The recording limit of the browser and a tolerance */
	public static final double MAX_TRANSCRIPTION_SECONDS = 65.0d;

	private final AiSpeechService speechService;
	private final AiModule aiModule;
	private final ConversationAiClient aiClient;
	private final Voices voices;

	/**
	 * @param femaleVoice The voice id for a scenario voice <code>female</code>, empty for the default voice
	 * @param maleVoice The voice id for a scenario voice <code>male</code>, empty for the default voice
	 * @param moodTags true to send the mood of the scenario to a model that reads emotion tags
	 */
	@Autowired
	public CommTrainerVoice(AiSpeechService speechService, AiModule aiModule, ConversationAiClient aiClient,
			@Value("${ai.comm.trainer.voice.female:}") String femaleVoice,
			@Value("${ai.comm.trainer.voice.male:}") String maleVoice,
			@Value("${ai.comm.trainer.voice.mood.tags:true}") boolean moodTags) {
		this.speechService = speechService;
		this.aiModule = aiModule;
		this.aiClient = aiClient;
		this.voices = new Voices(femaleVoice, maleVoice, moodTags);
	}

	/**
	 * @return true if speech to text and text to speech are both available
	 */
	public boolean isAvailable() {
		return speechService.isTranscriptionAvailable() && speechService.isSynthesisAvailable();
	}

	/**
	 * Transcribes one recorded Learner turn.
	 *
	 * @param audio The recording
	 * @param contentType The type of the recording
	 * @param scenario The scenario: its language is the language hint
	 * @param ctx The usage context of the conversation
	 * @return The transcript, untrusted, trimmed; empty for a recording without speech
	 * @throws AiSpeechException If the call fails
	 * @throws TooLongException If the provider reports more than
	 *         {@link #MAX_TRANSCRIPTION_SECONDS} seconds of audio
	 * @throws org.olat.core.commons.services.ai.conversation.manager.ConversationAiException
	 *         A busy failure if no permit of the provider is free in time
	 */
	public String transcribe(byte[] audio, String contentType, CommTrainerScenario scenario, AiUsageContext ctx) {
		String language = scenario == null ? null : scenario.language();
		List<Permit> permits = aiClient.acquire(limiterKey(aiModule.getSpeechToTextSpiId()), 1, false, PERMIT_WAIT, null);
		try {
			AiTranscription transcription = speechService.transcribe(audio, contentType, language, ctx);
			Double duration = transcription.durationSeconds();
			if (duration != null && duration.doubleValue() > MAX_TRANSCRIPTION_SECONDS) {
				throw new TooLongException();
			}
			return transcription.isSilence() ? "" : transcription.text();
		} finally {
			permits.forEach(Permit::release);
		}
	}

	/**
	 * Speaks a reply of the Simulated person with the voice and the mood of
	 * the scenario.
	 *
	 * @param text The reply
	 * @param person The Simulated person, <code>null</code> for the default
	 *        voice without a mood
	 * @param ctx The usage context of the conversation
	 * @return The audio
	 * @throws AiSpeechException If the call fails
	 * @throws org.olat.core.commons.services.ai.conversation.manager.ConversationAiException
	 *         A busy failure if no permit of the provider is free in time
	 */
	public AiSpeechAudio synthesize(String text, SimulatedPerson person, AiUsageContext ctx) {
		String voiceKey = person == null ? null : person.voice();
		String mood = person == null ? null : person.voiceMood();
		String voiceId = voices.voice(voiceKey, null);
		String input = voices.input(text == null ? null : text.trim(), mood, aiModule.getTextToSpeechModel());
		List<Permit> permits = aiClient.acquire(limiterKey(aiModule.getTextToSpeechSpiId()), 1, false, PERMIT_WAIT, null);
		try {
			return speechService.synthesize(input, voiceId, ctx);
		} finally {
			permits.forEach(Permit::release);
		}
	}

	/**
	 * Runs a voice task on a virtual thread of the conversation engine, as
	 * the turns run: the early synthesis of a reply starts there.
	 *
	 * @param task The task
	 * @throws java.util.concurrent.RejectedExecutionException If the engine
	 *         does not accept the task
	 */
	public void execute(Runnable task) {
		aiClient.execute(task);
	}

	/**
	 * @param spiId The speech provider
	 * @return The key of the limiter of the speech calls of the provider, not
	 *         the key of its chat calls
	 */
	static String limiterKey(String spiId) {
		return "speech:" + spiId;
	}

	/**
	 * The recording is longer than the server allows.
	 */
	public static class TooLongException extends RuntimeException {

		private static final long serialVersionUID = -3196428706416224185L;

		public TooLongException() {
			super("Recording longer than " + MAX_TRANSCRIPTION_SECONDS + " s");
		}
	}
}
