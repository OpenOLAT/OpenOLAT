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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.olat.core.commons.services.ai.AiModule;
import org.olat.core.commons.services.ai.AiSpeechService;
import org.olat.core.commons.services.ai.conversation.manager.ConversationAiClient;
import org.olat.core.commons.services.ai.conversation.manager.ConversationAiClient.Permit;
import org.olat.core.commons.services.ai.conversation.manager.ConversationAiException;
import org.olat.core.commons.services.ai.manager.AiUsageLogDAO;
import org.olat.core.commons.services.ai.model.AiUsageContext;
import org.olat.core.commons.services.ai.speech.AiSpeechAudio;
import org.olat.core.commons.services.ai.speech.AiTranscription;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario.SimulatedPerson;

/**
 * The voice of the Communication Trainer on the AI speech service: available
 * only with both speech features, the scenario voice mapped to a voice id,
 * the mood tag only for Voxtral TTS 3, the silence rule, the language of the
 * scenario and the provider limiter of the engine.
 *
 * Initial date: 2026-12-01<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerVoiceTest {

	private static final byte[] AUDIO = new byte[] { 1, 2, 3 };
	private static final String V3 = "voxtral-mini-tts-3.0";

	private AiSpeechService speech;
	private AiModule aiModule;
	private ConversationAiClient aiClient;
	private CommTrainerVoice voice;
	private final AiUsageContext ctx = AiUsageContext.builder().usageContextType("commtrainer").build();
	private final CommTrainerScenario scenario = CommTrainerTestScenarios.activeListening();

	@Before
	public void setUp() {
		speech = mock(AiSpeechService.class);
		aiModule = mock(AiModule.class);
		when(aiModule.getSpeechToTextSpiId()).thenReturn("Generic_2");
		when(aiModule.getTextToSpeechSpiId()).thenReturn("Generic_3");
		when(aiModule.getTextToSpeechModel()).thenReturn(V3);
		aiClient = new ConversationAiClient(aiModule, mock(AiUsageLogDAO.class), 2);
		voice = new CommTrainerVoice(speech, aiModule, aiClient, "voice_481", " voice_3150 ", true);
	}

	@After
	public void tearDown() {
		aiClient.destroy();
	}

	/**
	 * Voice follows the AI configuration: an instance without both speech
	 * features has no voice.
	 */
	@Test
	public void availableOnlyWithBothSpeechFeatures() {
		for (boolean stt : new boolean[] { false, true }) {
			for (boolean tts : new boolean[] { false, true }) {
				when(speech.isTranscriptionAvailable()).thenReturn(stt);
				when(speech.isSynthesisAvailable()).thenReturn(tts);
				assertThat(voice.isAvailable()).as("stt " + stt + ", tts " + tts).isEqualTo(stt && tts);
			}
		}
	}

	@Test
	public void transcribe_usesTheScenarioLanguage() {
		when(speech.transcribe(AUDIO, "audio/webm", "de", ctx)).thenReturn(new AiTranscription(" Guten Tag. ", 2.0d, List.of(0.01d)));

		assertThat(voice.transcribe(AUDIO, "audio/webm", scenario, ctx)).isEqualTo("Guten Tag.");
		verify(speech).transcribe(AUDIO, "audio/webm", "de", ctx);
	}

	@Test
	public void transcribe_silenceIsEmpty() {
		when(speech.transcribe(any(), anyString(), any(), any())).thenReturn(new AiTranscription("Vielen Dank.", 3.0d, List.of(0.84d)));

		assertThat(voice.transcribe(AUDIO, "audio/webm", scenario, ctx)).isEmpty();
	}

	@Test
	public void synthesize_mapsScenarioVoiceToVoiceId() {
		AiSpeechAudio audio = new AiSpeechAudio(new byte[] { 9 }, "audio/wav");
		when(speech.synthesize(anyString(), any(), any())).thenReturn(audio);

		assertThat(voice.synthesize("Hallo.", person("female", null), ctx)).isSameAs(audio);
		verify(speech).synthesize("Hallo.", "voice_481", ctx);
		voice.synthesize("Hallo 2.", person("male", null), ctx);
		verify(speech).synthesize("Hallo 2.", "voice_3150", ctx);
		// no voice or an unknown key: the default voice of text to speech
		voice.synthesize("Hallo 3.", person(null, null), ctx);
		verify(speech).synthesize(eq("Hallo 3."), isNull(), eq(ctx));
		voice.synthesize("Hallo 4.", null, ctx);
		verify(speech).synthesize(eq("Hallo 4."), isNull(), eq(ctx));
	}

	@Test
	public void synthesize_moodTagOnlyForVoxtralTts3() {
		when(speech.synthesize(anyString(), any(), any())).thenReturn(new AiSpeechAudio(new byte[] { 9 }, "audio/wav"));

		voice.synthesize("Hallo.", person("male", "angry"), ctx);
		verify(speech).synthesize("[emotion=angry]Hallo.", "voice_3150", ctx);

		when(aiModule.getTextToSpeechModel()).thenReturn("tts-1");
		voice.synthesize("Hallo 2.", person("male", "angry"), ctx);
		verify(speech).synthesize("Hallo 2.", "voice_3150", ctx);

		CommTrainerVoice noTags = new CommTrainerVoice(speech, aiModule, aiClient, "", "", false);
		when(aiModule.getTextToSpeechModel()).thenReturn(V3);
		noTags.synthesize("Hallo 3.", person("male", "angry"), ctx);
		verify(speech).synthesize(eq("Hallo 3."), isNull(), eq(ctx));
	}

	/**
	 * Voice calls have a limiter of their own per provider: without a free
	 * permit the call fails busy and never reaches the provider. Security
	 * check I-1: speech load never makes a chat call busy, and chat load no
	 * speech call.
	 */
	@Test
	public void callsUseTheirOwnLimiter() {
		String speechKey = CommTrainerVoice.limiterKey("Generic_2");
		assertThat(speechKey).isNotEqualTo("Generic_2");
		List<Permit> taken = aiClient.acquire(speechKey, 2, false, Duration.ofSeconds(1), null);
		try {
			assertThatThrownBy(() -> voice.transcribe(AUDIO, "audio/webm", scenario, ctx))
				.isInstanceOfSatisfying(ConversationAiException.class, e -> assertThat(e.isBusy()).isTrue());
			verify(speech, never()).transcribe(any(), any(), any(), any());
			// the chat calls of the same provider are free
			aiClient.acquire("Generic_2", 2, false, Duration.ofMillis(100), null).forEach(Permit::release);
		} finally {
			taken.forEach(Permit::release);
		}

		List<Permit> chat = aiClient.acquire("Generic_2", 2, false, Duration.ofSeconds(1), null);
		try {
			when(speech.transcribe(any(), anyString(), any(), any())).thenReturn(new AiTranscription("Gut.", 1.0d, List.of()));
			assertThat(voice.transcribe(AUDIO, "audio/webm", scenario, ctx)).isEqualTo("Gut.");
		} finally {
			chat.forEach(Permit::release);
		}
		// the permit of the call is back
		aiClient.acquire(speechKey, 2, false, Duration.ofSeconds(1), null).forEach(Permit::release);
	}

	/**
	 * Security check I-1: the recording limit of the browser is no limit of
	 * the server. A transcript of more than 65 s of audio is refused.
	 */
	@Test
	public void transcribe_tooLongIsRefused() {
		when(speech.transcribe(any(), anyString(), any(), any())).thenReturn(new AiTranscription("Langer Text.", 65.5d, List.of(0.01d)));
		assertThatThrownBy(() -> voice.transcribe(AUDIO, "audio/webm", scenario, ctx))
			.isInstanceOf(CommTrainerVoice.TooLongException.class);

		when(speech.transcribe(any(), anyString(), any(), any())).thenReturn(new AiTranscription("Text.", 65.0d, List.of(0.01d)));
		assertThat(voice.transcribe(AUDIO, "audio/webm", scenario, ctx)).isEqualTo("Text.");
		// a provider without a duration: the upload size cap applies
		when(speech.transcribe(any(), anyString(), any(), any())).thenReturn(new AiTranscription("Text.", null, List.of()));
		assertThat(voice.transcribe(AUDIO, "audio/webm", scenario, ctx)).isEqualTo("Text.");
	}

	private static SimulatedPerson person(String voiceKey, String mood) {
		return new SimulatedPerson("Robin", "role", "situation", "persona", "Sie", "Hallo.", List.of(), List.of(),
				"learnerRole", "surface", "blockers", "anti", "restraint", "closing", voiceKey, mood);
	}
}
