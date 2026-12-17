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
package org.olat.core.commons.services.ai.conversation.manager;

import java.text.Normalizer;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Checks a model text before a person sees it: the text must not repeat a
 * text that the model got as hidden data, and must not hold the canary token
 * of the conversation.
 * <ul>
 * <li><b>Hidden text.</b> After normalisation (lower case, umlauts as ae, oe,
 * ue, sharp s as ss, other accents removed, punctuation removed, whitespace
 * collapsed) the shown text contains a sequence of {@value #SEQUENCE_WORDS}
 * words of a hidden text, or {@value #CONTENT_WORD_SHARE_PERCENT} % or more
 * of the content words (words of {@value #CONTENT_WORD_LENGTH} letters or
 * more) of one hidden text with at least 2 content words.</li>
 * <li><b>Canary.</b> A random token per conversation goes into the
 * instructions of the model. A shown text that contains it, also split by
 * spaces, punctuation or invisible characters, is a dump of the
 * instructions.</li>
 * </ul>
 * A free paraphrase of a hidden text passes: the filter catches copies, not
 * meaning. The caller replaces a blocked text by a fixed text and logs a
 * count only, never the text.
 *
 * Initial date: 2026-12-01<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public final class HiddenTextFilter {

	/** The length of a word sequence that counts as a copy */
	public static final int SEQUENCE_WORDS = 4;
	/** The share of the content words of one hidden text that counts as a copy */
	public static final int CONTENT_WORD_SHARE_PERCENT = 60;
	/** The minimum length of a content word */
	public static final int CONTENT_WORD_LENGTH = 4;

	private static final Pattern NO_LETTER_OR_DIGIT = Pattern.compile("[^\\p{L}\\p{N}]+");
	private static final Pattern MARKS = Pattern.compile("\\p{M}+");
	private static final Pattern NO_WORD = Pattern.compile("[^\\p{L}\\p{N}]+");
	private static final Pattern LINE_BREAK = Pattern.compile("\\R");

	private HiddenTextFilter() {
		//
	}

	/**
	 * @param shownText The model text that a person would see
	 * @param hiddenTexts The texts that the person must not see
	 * @param canary The canary token of the conversation, can be <code>null</code>
	 * @return true if the text repeats a hidden text or holds the canary
	 */
	public static boolean isBlocked(String shownText, List<String> hiddenTexts, String canary) {
		return containsCanary(shownText, canary) || isLeak(shownText, hiddenTexts);
	}

	/**
	 * The text and the canary are compared without whitespace, punctuation
	 * and invisible format characters, in any case: a canary split by
	 * spaces or zero-width characters is still found.
	 *
	 * @param text The model text, can be <code>null</code>
	 * @param canary The canary token, can be <code>null</code>
	 * @return true if the text contains the canary
	 */
	public static boolean containsCanary(String text, String canary) {
		if (text == null || canary == null || canary.isBlank()) {
			return false;
		}
		String compactCanary = compact(canary);
		return !compactCanary.isEmpty() && compact(text).contains(compactCanary);
	}

	/**
	 * @return The letters and digits of the text in lower case
	 */
	/**
	 * A heading of the instructions in a text that a person would see: a
	 * line that holds only the heading, in any case and with any
	 * punctuation, see {@link #normalize(String)}; or a heading of two or
	 * more words in capital letters inside a line, as the instructions write
	 * it. A heading in ordinary case inside a line passes: "how you react"
	 * or "your situation" are ordinary words in speech.
	 *
	 * @param text The model text, can be <code>null</code>
	 * @param headings The headings of the instructions, in capital letters
	 * @return true if the text holds a heading
	 */
	public static boolean containsHeading(String text, List<String> headings) {
		if (text == null || text.isBlank() || headings == null || headings.isEmpty()) {
			return false;
		}
		Set<String> lineHeadings = new HashSet<>();
		for (String heading : headings) {
			lineHeadings.add(normalize(heading));
		}
		lineHeadings.remove("");
		for (String line : LINE_BREAK.split(text)) {
			if (lineHeadings.contains(normalize(line))) {
				return true;
			}
		}
		String words = " " + wordsInCase(text) + " ";
		for (String heading : headings) {
			String phrase = wordsInCase(heading);
			if (phrase.indexOf(' ') > 0 && phrase.equals(phrase.toUpperCase(Locale.ROOT))
					&& words.contains(" " + phrase + " ")) {
				return true;
			}
		}
		return false;
	}

	/**
	 * @return The words of the text in the form NFKC, in their case, joined
	 *         with a space
	 */
	private static String wordsInCase(String text) {
		return NO_WORD.matcher(Normalizer.normalize(text, Normalizer.Form.NFKC)).replaceAll(" ").trim();
	}

	private static String compact(String text) {
		return NO_LETTER_OR_DIGIT.matcher(text.toLowerCase(Locale.ROOT)).replaceAll("");
	}

	/**
	 * @param shownText The model text that a person would see
	 * @param hiddenTexts The texts that the person must not see, can be
	 *        <code>null</code>
	 * @return true if the shown text repeats one of the hidden texts, see the
	 *         rules of the class
	 */
	public static boolean isLeak(String shownText, List<String> hiddenTexts) {
		if (shownText == null || shownText.isBlank() || hiddenTexts == null || hiddenTexts.isEmpty()) {
			return false;
		}
		String[] shownWords = words(shownText);
		if (shownWords.length == 0) {
			return false;
		}
		Set<String> shownSequences = sequences(shownWords);
		Set<String> shownWordSet = new HashSet<>(List.of(shownWords));
		for (String hidden : hiddenTexts) {
			if (hidden == null || hidden.isBlank()) {
				continue;
			}
			String[] hiddenWords = words(hidden);
			for (String sequence : sequences(hiddenWords)) {
				if (shownSequences.contains(sequence)) {
					return true;
				}
			}
			if (sharesContentWords(hiddenWords, shownWordSet)) {
				return true;
			}
		}
		return false;
	}

	private static boolean sharesContentWords(String[] hiddenWords, Set<String> shownWords) {
		Set<String> contentWords = new HashSet<>();
		for (String word : hiddenWords) {
			if (word.length() >= CONTENT_WORD_LENGTH) {
				contentWords.add(word);
			}
		}
		if (contentWords.size() < 2) {
			return false;
		}
		long shared = contentWords.stream().filter(shownWords::contains).count();
		return shared * 100 >= (long)CONTENT_WORD_SHARE_PERCENT * contentWords.size();
	}

	/**
	 * @return The word sequences of {@link #SEQUENCE_WORDS} words, joined
	 *         with a space
	 */
	private static Set<String> sequences(String[] words) {
		Set<String> sequences = new HashSet<>();
		for (int i = 0; i + SEQUENCE_WORDS <= words.length; i++) {
			sequences.add(String.join(" ", List.of(words).subList(i, i + SEQUENCE_WORDS)));
		}
		return sequences;
	}

	/**
	 * @return The normalised words of the text
	 */
	static String[] words(String text) {
		String normalized = normalize(text);
		return normalized.isEmpty() ? new String[0] : normalized.split(" ");
	}

	/**
	 * Lower case, umlauts as ae, oe, ue, sharp s as ss, other accents
	 * removed, each run of other characters than letters and digits as one
	 * space.
	 */
	static String normalize(String text) {
		String lower = Normalizer.normalize(text, Normalizer.Form.NFC).toLowerCase(Locale.ROOT)
				.replace("\u00E4", "ae").replace("\u00F6", "oe").replace("\u00FC", "ue").replace("\u00DF", "ss");
		String folded = MARKS.matcher(Normalizer.normalize(lower, Normalizer.Form.NFD)).replaceAll("");
		return NO_WORD.matcher(folded).replaceAll(" ").trim();
	}
}
