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
package org.olat.modules.commtrainer.model;

import java.text.Normalizer;
import java.util.regex.Pattern;

import org.olat.core.commons.services.ai.conversation.MarkupFilter;

/**
 * Cleans the text and the subject of a turn before the session stores
 * it. The caller checks the limits of its medium first; the session
 * cleans again, thus a stored turn is always clean.
 *
 * Initial date: 2026-11-30<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public final class CommTrainerTurnText {

	/** The most characters of the subject of an e-mail */
	public static final int MAX_SUBJECT_LENGTH = 150;

	/** CR LF, CR and the Unicode line breaks NEL, LINE SEPARATOR and PARAGRAPH SEPARATOR */
	private static final Pattern LINE_BREAK = Pattern.compile("\\r\\n|[\\r\\u0085\\u2028\\u2029]");
	/**
	 * The control characters except line feed and tab; the format characters
	 * (zero-width characters, word joiner, soft hyphen, byte order mark, the
	 * bidirectional embeddings, overrides and isolates, the tag block U+E0000
	 * to U+E007F); the variation selectors U+FE00 to U+FE0F and U+E0100 to
	 * U+E01EF. They can hide or reorder text, or split a word that a filter
	 * looks for.
	 */
	private static final Pattern REMOVED_CHARACTERS = Pattern.compile(
			"[\\p{Cc}&&[^\\n\\t]]|\\p{Cf}|[\\x{E0000}-\\x{E007F}\\x{FE00}-\\x{FE0F}\\x{E0100}-\\x{E01EF}]");
	private static final Pattern WHITESPACE_RUN = Pattern.compile("\\s+");

	private CommTrainerTurnText() {
		//
	}

	/**
	 * Cleans the text of a turn: each line break (CR LF, CR, NEL, U+2028,
	 * U+2029) becomes <code>\n</code>; the control characters except
	 * <code>\n</code> and tab, the format characters and the variation
	 * selectors are removed ({@link #REMOVED_CHARACTERS}); the text gets the
	 * normalisation form NFKC, thus full-width and other compatibility forms
	 * become the plain characters; HTML markup is removed
	 * ({@link MarkupFilter#removeMarkup(String)}). Paragraphs, empty lines,
	 * lists and indentation stay. An emoji of several emoji joined by a
	 * zero-width joiner becomes its single emoji.
	 *
	 * @param text The text, can be <code>null</code>
	 * @return The cleaned text, an empty string for <code>null</code>
	 */
	public static String cleanText(String text) {
		if (text == null) {
			return "";
		}
		String normalized = LINE_BREAK.matcher(text).replaceAll("\n");
		String visible = Normalizer.normalize(REMOVED_CHARACTERS.matcher(normalized).replaceAll(""), Normalizer.Form.NFKC);
		// NFKC can give a line break of another form
		visible = REMOVED_CHARACTERS.matcher(LINE_BREAK.matcher(visible).replaceAll("\n")).replaceAll("");
		return MarkupFilter.removeMarkup(visible);
	}

	/**
	 * Cleans the body of an e-mail: {@link #cleanText(String)}, then without
	 * whitespace and empty lines at the start and at the end.
	 *
	 * @param text The body, can be <code>null</code>
	 * @return The cleaned body, an empty string for <code>null</code>
	 */
	public static String cleanEmailBody(String text) {
		return cleanText(text).strip();
	}

	/**
	 * Cleans a subject: {@link #cleanText(String)}, then each whitespace run,
	 * line breaks included, becomes one space; no whitespace at the start
	 * and at the end. The subject is thus always one line.
	 *
	 * @param subject The subject, can be <code>null</code>
	 * @return The cleaned subject, an empty string for <code>null</code>
	 */
	public static String cleanSubject(String subject) {
		if (subject == null) {
			return "";
		}
		return WHITESPACE_RUN.matcher(cleanText(subject)).replaceAll(" ").strip();
	}
}
