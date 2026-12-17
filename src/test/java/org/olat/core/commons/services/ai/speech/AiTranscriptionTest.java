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
package org.olat.core.commons.services.ai.speech;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.Test;

/**
 * The silence rule of a transcription: Whisper models write a known phrase
 * for a recording without speech. Moved from the voice mode of the
 * Communication Trainer.
 *
 * Initial date: 2026-12-01<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class AiTranscriptionTest {

	private static final List<Double> NO_SPEECH = List.of(Double.valueOf(0.84d));
	private static final List<Double> SPEECH = List.of(Double.valueOf(0.02d));

	@Test
	public void empty_isSilence() {
		assertThat(new AiTranscription(null, null, null).isSilence()).isTrue();
		assertThat(new AiTranscription("  ", Double.valueOf(5.0d), SPEECH).isSilence()).isTrue();
	}

	@Test
	public void measuredSilence_isSilence() {
		// 3 s of silence and 5 s of noise on fx-transcribe, 2026-11-20
		assertThat(new AiTranscription("Vielen Dank.", Double.valueOf(3.0d), NO_SPEECH).isSilence()).isTrue();
		assertThat(new AiTranscription("Vielen Dank.", Double.valueOf(5.0d), List.of(Double.valueOf(0.79d))).isSilence()).isTrue();
	}

	@Test
	public void knownPhrases_withNoSpeech() {
		for (String text : new String[] { "Vielen Dank!", "danke.", "Danke sch" + (char)0x00F6 + "n.",
				"Untertitel im Auftrag des ZDF, 2017", "Untertitel der Amara.org-Community", "Thank you.",
				"Thanks for watching!", "Thank you for watching.", "[Musik]", "*Applaus*", "Tsch" + (char)0x00FC + "ss!",
				"Copyright WDR 2021", "you" }) {
			assertThat(new AiTranscription(text, Double.valueOf(4.0d), NO_SPEECH).isSilence()).as(text).isTrue();
		}
	}

	@Test
	public void knownPhrase_inNormalRecordingWithSpeech_passes() {
		assertThat(new AiTranscription("Vielen Dank.", Double.valueOf(2.4d), SPEECH).isSilence()).isFalse();
		assertThat(new AiTranscription("Thank you.", Double.valueOf(1.8d), SPEECH).isSilence()).isFalse();
	}

	@Test
	public void knownPhrase_withoutProviderData_passes() {
		assertThat(new AiTranscription("Vielen Dank.", null, null).isSilence()).isFalse();
		assertThat(new AiTranscription("Vielen Dank.", null, List.of()).isSilence()).isFalse();
	}

	@Test
	public void knownPhrase_veryShortRecording_isSilence() {
		assertThat(new AiTranscription("Vielen Dank.", Double.valueOf(1.2d), SPEECH).isSilence()).isTrue();
		assertThat(new AiTranscription("Vielen Dank.", Double.valueOf(1.5d), SPEECH).isSilence()).isFalse();
	}

	@Test
	public void realSentence_withNoSpeech_passes() {
		assertThat(new AiTranscription("Vielen Dank, dass Sie so offen mit mir sprechen.",
				Double.valueOf(3.0d), NO_SPEECH).isSilence()).isFalse();
		assertThat(new AiTranscription("Ich verstehe, dass Sie sich ungerecht behandelt f" + (char)0x00FC + "hlen.",
				Double.valueOf(0.9d), NO_SPEECH).isSilence()).isFalse();
	}

	@Test
	public void noSpeech_needsEverySegment() {
		List<Double> mixed = List.of(Double.valueOf(0.9d), Double.valueOf(0.1d));
		assertThat(new AiTranscription("Vielen Dank.", Double.valueOf(4.0d), mixed).isSilence()).isFalse();
		List<Double> all = List.of(Double.valueOf(0.6d), Double.valueOf(0.95d));
		assertThat(new AiTranscription("Vielen Dank.", Double.valueOf(4.0d), all).isSilence()).isTrue();
	}

	@Test
	public void text_trimmedNeverNull() {
		assertThat(new AiTranscription(null, null, null).text()).isEmpty();
		assertThat(new AiTranscription("  Guten Tag. ", null, null).text()).isEqualTo("Guten Tag.");
		assertThat(new AiTranscription("a", null, null).noSpeechProbabilities()).isEmpty();
	}

	@Test
	public void normalise() {
		assertThat(AiTranscription.normalise("  Danke sch" + (char)0x00F6 + "n!!  ")).isEqualTo("danke schon");
		assertThat(AiTranscription.normalise("Gr" + (char)0x00FC + (char)0x00DF + "e")).isEqualTo("grusse");
		assertThat(AiTranscription.normalise(null)).isEmpty();
	}
}
