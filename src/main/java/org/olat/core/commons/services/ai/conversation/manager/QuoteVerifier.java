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
 * frentix GmbH, https://www.frentix.com
 * <p>
 */
package org.olat.core.commons.services.ai.conversation.manager;

import java.text.DateFormatSymbols;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Checks a quote of a model against the texts that a person wrote: a quote
 * that the person did not write is never shown as verified. The caller gives
 * the texts as {@link Passage}s, for example the Learner turns of a
 * conversation, and the quotes as {@link Quote}s. Extracted from the
 * evaluation parser of the Communication Trainer, which keeps the parsing and
 * the spelling findings.
 *
 * Initial date: 2026-11-30<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class QuoteVerifier {

	/** The word limit of one quote, as in the instruction of the evaluation */
	public static final int QUOTE_MAX_WORDS = 25;
	/** The most words of a salutation line or of one line of the closing block of an e-mail */
	public static final int EMAIL_FRAME_LINE_MAX_WORDS = 5;
	/** One Unicode line break */
	private static final Pattern LINE_BREAK = Pattern.compile("\\R");
	private static final Pattern WHITESPACE = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);
	/** A hyphen, or a comma before whitespace or at the end */
	private static final Pattern DASH_OR_COMMA = Pattern.compile("-|,(?=\\s|$)");
	/**
	 * The marks of the e-mail transcript in a quote: the label "Betreff:" at
	 * the start, and a "|" at the start of a line or between whitespace
	 */
	private static final Pattern TRANSCRIPT_MARKS = Pattern.compile(
			"^\\s*betreff\\s*:|(?:^|(?<=\\s))\\|(?=\\s|$)", Pattern.CASE_INSENSITIVE | Pattern.MULTILINE);
	/**
	 * The quote marks removed around a quote: straight double and single
	 * quote, the guillemets U+00AB, U+00BB, U+2039, U+203A and the typographic
	 * quote marks U+201A, U+201C, U+201D, U+201E, U+2018, U+2019. Written as
	 * numbers to keep the source ASCII.
	 */
	private static final String QUOTE_MARKS = new String(new char[] {
			'"', '\'', (char)0x00AB, (char)0x00BB, (char)0x2039, (char)0x203A,
			(char)0x201A, (char)0x201C, (char)0x201D, (char)0x201E, (char)0x2018, (char)0x2019 });
	private static final String THREE_DOTS = "...";
	/** The ellipsis U+2026 */
	private static final String ELLIPSIS = String.valueOf((char)0x2026);
	/** The characters that end a sentence in a quote */
	private static final String SENTENCE_END_MARKS = ".!?";
	/** The characters after a sentence end that still belong to the sentence: quote marks and brackets */
	private static final String SENTENCE_CLOSING_MARKS = QUOTE_MARKS + ")]";
	/** The typographic apostrophe U+2019, compared as straight apostrophe */
	private static final char TYPOGRAPHIC_APOSTROPHE = (char)0x2019;
	/**
	 * The vowels of a word, upper and lower case, with the umlauts U+00C4,
	 * U+00D6, U+00DC, U+00E4, U+00F6 and U+00FC. A word without a vowel
	 * before a period is an abbreviation, for example "bzw." or "Nr.".
	 */
	private static final String VOWELS = "AEIOUYaeiouy" + new String(new char[] {
			(char)0x00C4, (char)0x00D6, (char)0x00DC, (char)0x00E4, (char)0x00F6, (char)0x00FC });
	/** The day of a date before a period, for example "2." in "2. M&auml;rz" */
	private static final Pattern DAY_NUMBER = Pattern.compile("\\d{1,2}");
	/**
	 * The month names in lower case, full and short, in German, English,
	 * French and Italian, from the locale data of Java: a number before a
	 * month name is a date, its period ends no sentence.
	 */
	private static final Set<String> MONTH_NAMES = monthNames();

	private QuoteVerifier() {
		//
	}

	private static Set<String> monthNames() {
		Set<String> names = new HashSet<>();
		for (Locale locale : List.of(Locale.GERMAN, Locale.ENGLISH, Locale.FRENCH, Locale.ITALIAN)) {
			DateFormatSymbols symbols = DateFormatSymbols.getInstance(locale);
			for (String[] months : List.of(symbols.getMonths(), symbols.getShortMonths())) {
				for (String month : months) {
					String name = stripNonWordCharacters(month).toLowerCase(Locale.ROOT);
					if (!name.isEmpty()) {
						names.add(name);
					}
				}
			}
		}
		return Set.copyOf(names);
	}

	/**
	 * One text that a quote can come from.
	 *
	 * @param number The number of the text, for example the turn number
	 * @param text The text, an e-mail without the quote of an earlier e-mail
	 * @param subject The subject of an e-mail, <code>null</code> for a chat turn
	 */
	public record Passage(int number, String text, String subject) {
		//
	}

	/**
	 * A quote of the model, or the result of the check.
	 *
	 * @param text The quote
	 * @param turn The number of the passage that the model names, or that
	 *        contains the verified quote; <code>null</code> if not known
	 * @param verified true if a passage contains the quote
	 */
	public record Quote(String text, Integer turn, boolean verified) {
		//
	}

	/**
	 * Checks the quotes of one criterion against the passages. Both texts
	 * are compared in lower case, with the Swiss spelling, with the
	 * typographic apostrophe as straight apostrophe and with each whitespace
	 * run as one space. The quote marks and a leading or trailing ellipsis
	 * (<code>...</code> or U+2026) around the quote are removed. The quote is
	 * verified when a passage contains it: first the passage that the model
	 * names, then the other passages in their order. In
	 * the second case, <code>turn</code> is corrected. A quote that is not
	 * verified has the turn <code>null</code> and keeps the text of the model.
	 * A blank quote is not verified.
	 * <p>
	 * A verified quote gets the text of the Learner passage without the quote
	 * marks of the model, each whitespace run as one space, without the
	 * salutation line of an e-mail at its start, see
	 * {@link #withoutSalutationLine(String, Passage)}, and at most
	 * {@link #QUOTE_MAX_WORDS} words, see {@link #limitWords(String)}. A
	 * second quote with the same passage as a verified quote before it is dropped.
	 * <p>
	 * E-mail scenario: the quote can come from the text (the body) or from
	 * the subject of a passage. A quote that goes over a line break of
	 * the body is found, because each whitespace run counts as one space. A
	 * quote with the marks of the e-mail transcript is tried a second time
	 * without them, see {@link #quoteVariants(String)}. A quote that goes from
	 * the subject into the body is not verified.
	 *
	 * @param quotes The quotes of the model
	 * @param passages The passages, an e-mail with its own text only
	 * @return The checked quotes, in the order of the model
	 */
	public static List<Quote> verifyQuotes(List<Quote> quotes, List<Passage> passages) {
		List<Quote> verifiedQuotes = new ArrayList<>(quotes.size());
		Set<String> verifiedPassages = new HashSet<>();
		for (Quote quote : quotes) {
			Quote verified = verifyQuote(quote, passages);
			if (!verified.verified() || verifiedPassages.add(normalizeText(verified.text()))) {
				verifiedQuotes.add(verified);
			}
		}
		return verifiedQuotes;
	}

	static Quote verifyQuote(Quote quote, List<Passage> passages) {
		for (String passage : quotePassages(quote.text())) {
			String normalized = normalizeText(passage);
			if (normalized.isEmpty()) {
				continue;
			}
			Integer turn = findTurn(passages, quote.turn(), normalized);
			if (turn != null) {
				String text = WHITESPACE.matcher(passage).replaceAll(" ").trim();
				return new Quote(limitWords(withoutSalutationLine(text, passageWithNumber(passages, turn))), turn, true);
			}
		}
		return new Quote(quote.text(), null, false);
	}

	private static Passage passageWithNumber(List<Passage> passages, Integer number) {
		for (Passage passage : passages) {
			if (number != null && passage.number() == number.intValue()) {
				return passage;
			}
		}
		return null;
	}

	/**
	 * QA finding (fourth run): the quote "Hallo Nicola Ich verstehe nicht
	 * ganz, wo das Problem ist" joined the salutation line of an e-mail and
	 * the first line of its body into a sentence that the Learner did not
	 * write. A verified quote of an e-mail that starts with the whole
	 * salutation line (a first line of at most {@link #EMAIL_FRAME_LINE_MAX_WORDS}
	 * words) and goes on after it
	 * starts after the salutation line. The rest is a part of the verified
	 * quote, thus still a passage of the Learner. A quote of a chat turn, a
	 * quote of the salutation line alone and a quote over other line breaks
	 * stay as they are.
	 *
	 * @param quote The verified quote, each whitespace run as one space
	 * @param turn The LEARNER turn that contains the quote, can be <code>null</code>
	 * @return The quote without the salutation line, else the quote unchanged
	 */
	static String withoutSalutationLine(String quote, Passage turn) {
		if (turn == null || turn.subject() == null || turn.text() == null) {
			return quote;
		}
		List<String> lines = LINE_BREAK.splitAsStream(turn.text()).filter(line -> !line.isBlank()).toList();
		if (lines.size() < 2 || wordCount(lines.get(0)) > EMAIL_FRAME_LINE_MAX_WORDS) {
			return quote;
		}
		String salutation = normalizeText(lines.get(0));
		String normalizedQuote = normalizeText(quote);
		if (!normalizedQuote.startsWith(salutation + " ")) {
			return quote;
		}
		String[] words = WHITESPACE.split(quote.trim());
		int salutationWords = wordCount(lines.get(0));
		if (salutationWords >= words.length) {
			return quote;
		}
		String rest = String.join(" ", Arrays.copyOfRange(words, salutationWords, words.length));
		// only when the words map one to one, else the quote stays as it is
		return normalizeText(rest).equals(normalizedQuote.substring(salutation.length() + 1)) ? rest : quote;
	}

	/**
	 * The quote without the quote marks and the ellipsis around it, and the
	 * same text without the marks of the e-mail transcript: the body line
	 * prefix <code>"| "</code> (a model can copy it when a quote goes over a
	 * line break) and the label <code>"Betreff:"</code> at the start.
	 *
	 * @return The two passages in this order, not normalized, can be empty
	 */
	private static List<String> quotePassages(String rawQuote) {
		String stripped = stripQuote(rawQuote);
		return List.of(stripped, stripQuote(TRANSCRIPT_MARKS.matcher(stripped).replaceAll(" ")));
	}

	/**
	 * The normalized quote, and for a quote with the marks of the e-mail
	 * transcript a second variant without them, see
	 * {@link #quotePassages(String)}. The second variant is tried only when
	 * the first is not found.
	 *
	 * @return The variants to try in this order, without empty variants
	 */
	static List<String> quoteVariants(String rawQuote) {
		List<String> variants = new ArrayList<>(2);
		for (String passage : quotePassages(rawQuote)) {
			String variant = normalizeText(passage);
			if (!variant.isEmpty() && !variants.contains(variant)) {
				variants.add(variant);
			}
		}
		return variants;
	}

	/**
	 * Keeps a quote within {@link #QUOTE_MAX_WORDS} words. A longer quote is
	 * cut after its last whole sentence within the limit. If its first
	 * sentence alone is longer, the quote is cut after the limit and gets an
	 * ellipsis (U+2026). The result is the start of the quote, thus still a
	 * passage of the Learner. The period of a date, an ordinal number or an
	 * abbreviation ends no sentence, see {@link #endsSentence(String, String)}.
	 *
	 * @param quote The quote with each whitespace run as one space
	 * @return The quote, shortened if needed
	 */
	static String limitWords(String quote) {
		String[] words = WHITESPACE.split(quote.trim());
		if (words.length <= QUOTE_MAX_WORDS) {
			return quote;
		}
		int sentenceEnd = 0;
		for (int i = 0; i < QUOTE_MAX_WORDS; i++) {
			// the quote has more words than the limit: word i + 1 exists
			if (endsSentence(words[i], words[i + 1])) {
				sentenceEnd = i + 1;
			}
		}
		if (sentenceEnd > 0) {
			return String.join(" ", Arrays.copyOf(words, sentenceEnd));
		}
		return String.join(" ", Arrays.copyOf(words, QUOTE_MAX_WORDS)) + " " + ELLIPSIS;
	}

	/**
	 * A word ends a sentence if it ends with ".", "!" or "?", also before
	 * quote marks or a closing bracket. A period ends no sentence
	 * <ul>
	 * <li>after an abbreviation: one letter ("z." and "B." of "z. B."),
	 * letters with a period inside ("z.B.", "d.h.") or letters without a
	 * vowel ("bzw.", "Nr.", "Fr."),</li>
	 * <li>before a word that starts with a lower case letter or a digit
	 * ("bzw. am", "2. und 3. M&auml;rz"),</li>
	 * <li>after a day number of 1 or 2 digits before a month name ("am 2.
	 * M&auml;rz"), see {@link #MONTH_NAMES}.</li>
	 * </ul>
	 * A time such as "13.30" has no period at its end and ends no sentence.
	 *
	 * @param word The word
	 * @param nextWord The word after it, can be <code>null</code>
	 * @return true if the sentence ends after the word
	 */
	static boolean endsSentence(String word, String nextWord) {
		int end = word.length();
		while (end > 0 && SENTENCE_CLOSING_MARKS.indexOf(word.charAt(end - 1)) >= 0) {
			end--;
		}
		if (end == 0 || SENTENCE_END_MARKS.indexOf(word.charAt(end - 1)) < 0) {
			return false;
		}
		if (word.charAt(end - 1) != '.') {
			return true;
		}
		String core = stripLeadingMarks(word.substring(0, end - 1));
		if (isAbbreviation(core)) {
			return false;
		}
		if (nextWord != null) {
			String next = stripLeadingMarks(nextWord);
			if (!next.isEmpty() && (Character.isLowerCase(next.codePointAt(0)) || Character.isDigit(next.codePointAt(0)))) {
				return false;
			}
			if (DAY_NUMBER.matcher(core).matches()
					&& MONTH_NAMES.contains(stripNonWordCharacters(next).toLowerCase(Locale.ROOT))) {
				return false;
			}
		}
		return true;
	}

	/**
	 * @param core A word without the period at its end
	 * @return true for one letter, for letters with a period inside, and for
	 *         letters without a vowel
	 */
	private static boolean isAbbreviation(String core) {
		if (core.isEmpty() || !core.codePoints().allMatch(c -> Character.isLetter(c) || c == '.')) {
			return false;
		}
		if (core.indexOf('.') >= 0 || core.codePointCount(0, core.length()) == 1) {
			return true;
		}
		return core.chars().noneMatch(c -> VOWELS.indexOf(c) >= 0);
	}

	/**
	 * @return The word without the quote marks and the opening brackets at its start
	 */
	private static String stripLeadingMarks(String word) {
		int start = 0;
		while (start < word.length() && (QUOTE_MARKS.indexOf(word.charAt(start)) >= 0
				|| word.charAt(start) == '(' || word.charAt(start) == '[')) {
			start++;
		}
		return word.substring(start);
	}

	/**
	 * @return The text without the characters at its start and at its end
	 *         that are no letter and no digit
	 */
	public static String stripNonWordCharacters(String text) {
		int start = 0;
		int end = text.length();
		while (start < end && !Character.isLetterOrDigit(text.charAt(start))) {
			start++;
		}
		while (end > start && !Character.isLetterOrDigit(text.charAt(end - 1))) {
			end--;
		}
		return text.substring(start, end);
	}

	public static int wordCount(String text) {
		String trimmed = text.trim();
		return trimmed.isEmpty() ? 0 : WHITESPACE.split(trimmed).length;
	}

	/**
	 * @return The turn named by the model if that LEARNER turn contains the
	 *         quote, else the first LEARNER turn that contains it, else
	 *         <code>null</code>
	 */
	private static Integer findTurn(List<Passage> passages, Integer givenTurn, String quote) {
		if (givenTurn != null && containsQuote(passages, givenTurn.intValue(), quote)) {
			return givenTurn;
		}
		for (Passage passage : passages) {
			if (turnContains(passage, quote)) {
				return Integer.valueOf(passage.number());
			}
		}
		return null;
	}

	private static boolean containsQuote(List<Passage> passages, int number, String quote) {
		for (Passage passage : passages) {
			if (passage.number() == number && turnContains(passage, quote)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * @return true if the text or the subject of the turn contains the
	 *         normalized quote. The text is compared with each whitespace run
	 *         as one space, thus a quote can go over a line break.
	 */
	private static boolean turnContains(Passage turn, String quote) {
		return normalizeText(turn.text()).contains(quote)
				|| (turn.subject() != null && normalizeText(turn.subject()).contains(quote));
	}

	/**
	 * Removes whitespace, the quote marks of {@link #QUOTE_MARKS} and an
	 * ellipsis at the start and at the end of the quote, until nothing changes.
	 */
	private static String stripQuote(String quote) {
		if (quote == null) {
			return "";
		}
		String stripped = quote;
		String previous;
		do {
			previous = stripped;
			stripped = stripQuoteMarks(stripped);
			if (stripped.startsWith(THREE_DOTS)) {
				stripped = stripped.substring(THREE_DOTS.length());
			} else if (stripped.startsWith(ELLIPSIS)) {
				stripped = stripped.substring(ELLIPSIS.length());
			}
			if (stripped.endsWith(THREE_DOTS)) {
				stripped = stripped.substring(0, stripped.length() - THREE_DOTS.length());
			} else if (stripped.endsWith(ELLIPSIS)) {
				stripped = stripped.substring(0, stripped.length() - ELLIPSIS.length());
			}
		} while (!stripped.equals(previous));
		return stripped;
	}

	public static String stripQuoteMarks(String text) {
		int start = 0;
		int end = text.length();
		while (start < end && isQuoteMarkOrWhitespace(text.charAt(start))) {
			start++;
		}
		while (end > start && isQuoteMarkOrWhitespace(text.charAt(end - 1))) {
			end--;
		}
		return text.substring(start, end);
	}

	private static boolean isQuoteMarkOrWhitespace(char c) {
		return QUOTE_MARKS.indexOf(c) >= 0 || Character.isWhitespace(c) || Character.isSpaceChar(c);
	}

	/**
	 * Lower case first, then the Swiss spelling: the capital sharp s becomes
	 * a small sharp s in lower case and then <code>ss</code>. Dashes as in
	 * {@link AiReplyCleaner#noDashes(String)}, because the model text of the
	 * quote went through it and the Learner text did not. Then every dash and
	 * every comma before whitespace is a space: the dash removal made a comma
	 * or a hyphen of a spaced dash, thus a quote that starts or ends at a dash
	 * still matches (final review M3). The umlauts fold to ae, oe and ue: the
	 * Learner can type "fuer", the model writes the umlaut.
	 */
	public static String normalizeText(String text) {
		if (text == null) {
			return "";
		}
		String normalized = AiReplyCleaner.noDashes(AiReplyCleaner.swissSpelling(text.toLowerCase(Locale.ROOT)))
				.replace(TYPOGRAPHIC_APOSTROPHE, '\'')
				.replace("\u00E4", "ae").replace("\u00F6", "oe").replace("\u00FC", "ue");
		normalized = DASH_OR_COMMA.matcher(normalized).replaceAll(" ");
		return WHITESPACE.matcher(normalized).replaceAll(" ").trim();
	}
}
