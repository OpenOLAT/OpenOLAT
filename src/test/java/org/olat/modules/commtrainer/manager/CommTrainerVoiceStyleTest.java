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
package org.olat.modules.commtrainer.manager;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.Test;
import org.olat.modules.commtrainer.manager.CommTrainerVoiceStyle.Voices;

/**
 * The mapping of the scenario voice to a voice of the model, the fallback to
 * the voice of the instance and the mood tag.
 *
 * Initial date: 2026-11-22<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerVoiceStyleTest {

	private static final String INSTANCE_VOICE = "voice_481";
	private static final String V3 = "voxtral-mini-tts-3.0";

	@Test
	public void voice_mapsKeyToConfiguredVoice() {
		Voices voices = new Voices("voice_447", " voice_3140 ", false);

		assertThat(voices.voice("female", INSTANCE_VOICE)).isEqualTo("voice_447");
		assertThat(voices.voice("male", INSTANCE_VOICE)).isEqualTo("voice_3140");
	}

	@Test
	public void voice_fallbackToInstanceVoice() {
		Voices onlyMale = new Voices(null, "voice_3140", false);
		assertThat(onlyMale.voice(null, INSTANCE_VOICE)).isEqualTo(INSTANCE_VOICE);
		assertThat(onlyMale.voice("female", INSTANCE_VOICE)).isEqualTo(INSTANCE_VOICE);
		assertThat(onlyMale.voice("Male", INSTANCE_VOICE)).isEqualTo(INSTANCE_VOICE);
		assertThat(onlyMale.voice("other", INSTANCE_VOICE)).isEqualTo(INSTANCE_VOICE);

		Voices blank = new Voices("", "   ", true);
		assertThat(blank.voice("female", INSTANCE_VOICE)).isEqualTo(INSTANCE_VOICE);
		assertThat(blank.voice("male", INSTANCE_VOICE)).isEqualTo(INSTANCE_VOICE);

		assertThat(Voices.NONE.voice("male", INSTANCE_VOICE)).isEqualTo(INSTANCE_VOICE);
	}

	@Test
	public void input_moodTagOnlyWhenEnabledAndKnown() {
		Voices tags = new Voices(null, null, true);
		assertThat(tags.input("Guten Tag.", "angry", V3)).isEqualTo("[emotion=angry]Guten Tag.");
		assertThat(tags.input("Guten Tag.", null, V3)).isEqualTo("Guten Tag.");
		assertThat(tags.input("Guten Tag.", "", V3)).isEqualTo("Guten Tag.");
		assertThat(tags.input("Guten Tag.", "Angry", V3)).isEqualTo("Guten Tag.");
		assertThat(tags.input("Guten Tag.", "angry][pace=fast", V3)).isEqualTo("Guten Tag.");

		Voices noTags = new Voices(null, null, false);
		assertThat(noTags.input("Guten Tag.", "angry", V3)).isEqualTo("Guten Tag.");
		assertThat(Voices.NONE.input("Guten Tag.", "calm", V3)).isEqualTo("Guten Tag.");
	}

	/**
	 * The switch is on by default: a model that does not read the tags must
	 * never get one, it would speak it.
	 */
	@Test
	public void input_moodTagOnlyForVoxtral3() {
		Voices tags = new Voices(null, null, true);
		assertThat(tags.input("Guten Tag.", "calm", "voxtral-mini-tts-3-0")).isEqualTo("[emotion=calm]Guten Tag.");
		assertThat(tags.input("Guten Tag.", "calm", " Voxtral-Mini-TTS-3 ")).isEqualTo("[emotion=calm]Guten Tag.");
		assertThat(tags.input("Guten Tag.", "calm", "voxtral-mini-tts-2603")).isEqualTo("Guten Tag.");
		assertThat(tags.input("Guten Tag.", "calm", "voxtral-mini-tts-latest")).isEqualTo("Guten Tag.");
		assertThat(tags.input("Guten Tag.", "calm", "nvr-tts-de-de")).isEqualTo("Guten Tag.");
		assertThat(tags.input("Guten Tag.", "calm", "chatterbox-turbo")).isEqualTo("Guten Tag.");
		assertThat(tags.input("Guten Tag.", "calm", null)).isEqualTo("Guten Tag.");

		assertThat(CommTrainerVoiceStyle.readsMoodTags(V3)).isTrue();
		assertThat(CommTrainerVoiceStyle.readsMoodTags("")).isFalse();
	}

	@Test
	public void values() {
		assertThat(CommTrainerVoiceStyle.VOICES).containsExactlyInAnyOrder("female", "male");
		assertThat(CommTrainerVoiceStyle.MOODS).hasSize(34).contains("angry", "calm", "tired", "anxious", "warm");
		assertThat(CommTrainerVoiceStyle.isVoice("male")).isTrue();
		assertThat(CommTrainerVoiceStyle.isVoice(null)).isFalse();
		assertThat(CommTrainerVoiceStyle.isMood("frustrated")).isTrue();
		assertThat(CommTrainerVoiceStyle.isMood("ecstatic")).isFalse();
		assertThat(CommTrainerVoiceStyle.isMood(null)).isFalse();
	}
}
