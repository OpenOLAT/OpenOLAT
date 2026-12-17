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

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The result of a transcription. The text comes from the provider and is
 * untrusted.
 * <p>
 * {@link #isSilence()}: Whisper models write a few typical phrases for
 * silence or noise, for example "Vielen Dank." or "Untertitel im Auftrag des
 * ZDF". Measured on the frentix proxy (<code>fx-transcribe</code>,
 * 2026-11-20): 3 s of silence and 5 s of noise both gave "Vielen Dank." with
 * <code>no_speech_prob</code> 0.84 and 0.79; real speech gave 0.02. The rule
 * is conservative: a transcript counts as silence only when it is empty, or
 * when it is one of the known phrases AND the provider reports no speech in
 * every segment or the recording is very short. A real "Vielen Dank." in a
 * normal recording has a low <code>no_speech_prob</code> and passes.
 *
 * @param text The transcript, trimmed, never <code>null</code>
 * @param durationSeconds The duration of the recording that the provider
 *        reports, <code>null</code> if unknown
 * @param noSpeechProbabilities The <code>no_speech_prob</code> of each
 *        segment, empty if unknown
 *
 * Initial date: 2026-12-01<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public record AiTranscription(String text, Double durationSeconds, List<Double> noSpeechProbabilities) {

	public AiTranscription {
		text = text == null ? "" : text.trim();
		noSpeechProbabilities = noSpeechProbabilities == null ? List.of() : List.copyOf(noSpeechProbabilities);
	}

	/** A segment with at least this <code>no_speech_prob</code> has no speech */
	public static final double NO_SPEECH_THRESHOLD = 0.6;
	/** A recording shorter than this has no room for a real sentence */
	public static final double SHORT_RECORDING_SECONDS = 1.5;

	/** Normalised: lower case, no accents, no punctuation, single spaces */
	private static final Set<String> PHRASES = Set.of(
			// German
			"vielen dank", "danke", "danke schon", "dankeschon", "vielen dank fur ihre aufmerksamkeit",
			"vielen dank furs zuschauen", "danke furs zuschauen", "tschuss", "bis zum nachsten mal", "musik",
			"applaus",
			// English
			"thank you", "thanks", "thank you very much", "thank you for watching", "thanks for watching",
			"bye", "you", "music");
	/** Normalised prefixes of credit lines that Whisper learned from subtitles */
	private static final List<String> PREFIXES = List.of("untertitel", "copyright", "subtitles by", "amara org");

	private static final String SHARP_S = String.valueOf((char)0x00DF);

	/**
	 * @return true if the transcript stands for a recording without speech
	 */
	public boolean isSilence() {
		if (text.isEmpty()) {
			return true;
		}
		if (!isKnownHallucination(text)) {
			return false;
		}
		return isNoSpeech() || isShortRecording();
	}

	private boolean isNoSpeech() {
		if (noSpeechProbabilities.isEmpty()) {
			return false;
		}
		for (Double prob : noSpeechProbabilities) {
			if (prob == null || prob.doubleValue() < NO_SPEECH_THRESHOLD) {
				return false;
			}
		}
		return true;
	}

	private boolean isShortRecording() {
		return durationSeconds != null && durationSeconds.doubleValue() < SHORT_RECORDING_SECONDS;
	}

	/**
	 * @param text The transcript
	 * @return true if the text is one of the phrases that Whisper writes for
	 *         silence or noise
	 */
	public static boolean isKnownHallucination(String text) {
		String normalised = normalise(text);
		if (normalised.isEmpty()) {
			return false;
		}
		if (PHRASES.contains(normalised)) {
			return true;
		}
		for (String prefix : PREFIXES) {
			if (normalised.startsWith(prefix)) {
				return true;
			}
		}
		return false;
	}

	static String normalise(String text) {
		if (text == null) {
			return "";
		}
		String s = text.replace(SHARP_S, "ss");
		s = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
		s = s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ");
		return s.trim();
	}
}
