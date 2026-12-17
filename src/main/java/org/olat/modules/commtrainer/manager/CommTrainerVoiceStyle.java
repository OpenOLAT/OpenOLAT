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

import java.util.Locale;
import java.util.Set;

import org.olat.core.util.StringHelper;

/**
 * The voice of the Simulated person per scenario. A scenario can name a voice
 * (<code>simulatedPerson.voice</code>: <code>female</code> or
 * <code>male</code>) and a mood (<code>simulatedPerson.voiceMood</code>).
 * <p>
 * The configuration maps each voice key to a voice of the text to speech
 * model (<code>ai.comm.trainer.voice.female</code>,
 * <code>ai.comm.trainer.voice.male</code>). A scenario without a
 * voice, or with a voice key that has no configured voice, uses the default
 * voice of the text to speech feature of the AI administration.
 * <p>
 * The mood is an inline emotion tag at the start of the text, for example
 * <code>[emotion=angry]</code>. Voxtral TTS 3 reads these tags and does not
 * speak them; a model without tag support would speak the tag. The tag is
 * therefore sent only if <code>ai.comm.trainer.voice.mood.tags</code> is
 * <code>true</code> and the model is a Voxtral TTS 3 model. The values of
 * {@link #MOODS} are the emotion values that Mistral documents for Voxtral
 * TTS 3.
 *
 * Initial date: 2026-11-22<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerVoiceStyle {

	public static final String FEMALE = "female";
	public static final String MALE = "male";

	/** The models that read the emotion tags: Voxtral TTS 3 (<code>voxtral-mini-tts-3.0</code>, <code>-3-0</code>, ...) */
	public static final String MOOD_TAG_MODEL_PREFIX = "voxtral-mini-tts-3";

	/** The values of <code>simulatedPerson.voice</code> */
	public static final Set<String> VOICES = Set.of(FEMALE, MALE);

	/** The values of <code>simulatedPerson.voiceMood</code>: the emotion tags of Voxtral TTS 3 */
	public static final Set<String> MOODS = Set.of("amused", "angry", "anxious", "apologetic", "appreciative",
			"assertive", "bored", "calm", "confident", "confused", "critical", "curious", "determined", "disappointed",
			"disgusted", "excited", "frustrated", "grateful", "happy", "hopeful", "playful", "proud", "reflective",
			"resigned", "sad", "sarcastic", "skeptical", "somber", "surprised", "tense", "tired", "urgent", "warm",
			"wistful");

	private CommTrainerVoiceStyle() {
		//
	}

	/**
	 * @param voiceKey A value of <code>simulatedPerson.voice</code>
	 * @return true if the key is one of {@link #VOICES}
	 */
	public static boolean isVoice(String voiceKey) {
		return voiceKey != null && VOICES.contains(voiceKey);
	}

	/**
	 * @param mood A value of <code>simulatedPerson.voiceMood</code>
	 * @return true if the mood is one of {@link #MOODS}
	 */
	public static boolean isMood(String mood) {
		return mood != null && MOODS.contains(mood);
	}

	/**
	 * The configured voices per voice key.
	 *
	 * @param female The voice for <code>female</code>, empty for none
	 * @param male The voice for <code>male</code>, empty for none
	 * @param moodTags true if the text to speech model reads inline emotion tags
	 */
	public record Voices(String female, String male, boolean moodTags) {

		/** No voice per key, no mood tags: every scenario uses the voice of the instance */
		public static final Voices NONE = new Voices(null, null, false);

		/**
		 * @param voiceKey The voice of the scenario, may be <code>null</code>
		 * @param defaultVoice The voice of the instance
		 * @return The configured voice for the key, or the voice of the instance
		 *         if the key is unknown or has no configured voice
		 */
		public String voice(String voiceKey, String defaultVoice) {
			String voice = null;
			if (FEMALE.equals(voiceKey)) {
				voice = female;
			} else if (MALE.equals(voiceKey)) {
				voice = male;
			}
			return StringHelper.containsNonWhitespace(voice) ? voice.trim() : defaultVoice;
		}

		/**
		 * @param text The text to speak, trimmed
		 * @param mood The mood of the scenario, may be <code>null</code>
		 * @param model The text to speech model of the instance
		 * @return The text with the emotion tag in front if the mood tags are
		 *         switched on, the model reads tags (see
		 *         {@link CommTrainerVoiceStyle#readsMoodTags(String)}) and the mood
		 *         is one of {@link #MOODS}, else the text
		 */
		public String input(String text, String mood, String model) {
			if (!moodTags || !readsMoodTags(model) || !isMood(mood)) {
				return text;
			}
			return "[emotion=" + mood + "]" + text;
		}
	}

	/**
	 * Only Voxtral TTS 3 is known to read the inline emotion tags and not to
	 * speak them. Every other model would read the tag aloud, thus the switch
	 * <code>ai.comm.trainer.voice.mood.tags</code> alone is not enough.
	 *
	 * @param model The text to speech model, e.g. <code>voxtral-mini-tts-3.0</code>
	 * @return true if the model id starts with {@link #MOOD_TAG_MODEL_PREFIX}
	 */
	public static boolean readsMoodTags(String model) {
		return model != null && model.trim().toLowerCase(Locale.ROOT).startsWith(MOOD_TAG_MODEL_PREFIX);
	}
}
