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
package org.olat.core.commons.services.ai.conversation.manager;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.olat.core.commons.services.ai.conversation.MarkupFilter;

/**
 * Cleans the text of a model reply before Java uses it: removes the
 * reasoning block of thinking models, applies the Swiss spelling, removes
 * HTML markup from a text that a person sees, and finds the JSON object in
 * a reply with a code fence or text around it.
 *
 * Initial date: 2026-11-19<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class AiReplyCleaner {

	/**
	 * The most characters of a model text that is parsed as JSON. An
	 * evaluation with 4096 output tokens has about 16'000 characters.
	 */
	public static final int MAX_JSON_TEXT_LENGTH = 65536;

	/** One reasoning block at the start of the text, with the white space after it */
	private static final Pattern LEADING_THINK_BLOCK = Pattern.compile("^\\s*<think>.*?</think>\\s*",
			Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
	private static final Pattern THINK_OPEN = Pattern.compile("<think>", Pattern.CASE_INSENSITIVE);
	private static final Pattern THINK_CLOSE = Pattern.compile("</think>", Pattern.CASE_INSENSITIVE);
	private static final String THINK_OPEN_TAG = "<think>";
	/** The German sharp s, U+00DF, written as number to keep the source ASCII */
	private static final String SHARP_S = String.valueOf((char)0x00DF);
	/** The German capital sharp s, U+1E9E, written as number to keep the source ASCII */
	private static final String CAPITAL_SHARP_S = String.valueOf((char)0x1E9E);
	/** The en dash, U+2013, written as number to keep the source ASCII */
	private static final String EN_DASH = String.valueOf((char)0x2013);
	/** The em dash, U+2014, written as number to keep the source ASCII */
	private static final String EM_DASH = String.valueOf((char)0x2014);
	/** An en or em dash between spaces, a comma before it is kept once */
	private static final Pattern SPACED_DASH = Pattern.compile(",?[ \\t]+[\\u2013\\u2014][ \\t]+");
	/** One e-mail header line at the start of the text, with its line break */
	private static final Pattern LEADING_HEADER_LINE = Pattern.compile(
			"[ \\t]*(?:\\*\\*)?(?:betreff|subject|von|from|an|to|cc)(?:\\*\\*)?[ \\t]*:[^\\r\\n]*(?:\\R|$)",
			Pattern.CASE_INSENSITIVE);

	private AiReplyCleaner() {
		//
	}

	/**
	 * Removes the reasoning of a thinking model, then trims:
	 * <ul>
	 * <li>each <code>&lt;think&gt;...&lt;/think&gt;</code> block at the start
	 * of the text (case insensitive, across lines). A block later in the text
	 * stays: it is text, for example two Learner texts quoted by the
	 * model,</li>
	 * <li>the text start up to the first <code>&lt;/think&gt;</code> without an
	 * opening tag before it, but only when it is not inside a JSON object:
	 * the curly braces before it are balanced,</li>
	 * <li>the whole rest when it starts with an opening
	 * <code>&lt;think&gt;</code> without a closing tag (a reply cut off during
	 * the reasoning).</li>
	 * </ul>
	 * A lone tag inside a JSON value, for example a Learner text quoted by the
	 * model, stays unchanged.
	 *
	 * @param text The model text
	 * @return The text without reasoning, an empty string for <code>null</code>
	 */
	public static String stripReasoning(String text) {
		if (text == null) {
			return "";
		}

		String stripped = text;
		for (Matcher blockMatcher = LEADING_THINK_BLOCK.matcher(stripped); blockMatcher.find();
				blockMatcher = LEADING_THINK_BLOCK.matcher(stripped)) {
			stripped = stripped.substring(blockMatcher.end());
		}
		Matcher closeMatcher = THINK_CLOSE.matcher(stripped);
		if (closeMatcher.find()) {
			String before = stripped.substring(0, closeMatcher.start());
			if (!THINK_OPEN.matcher(before).find() && braceDepth(before) == 0) {
				stripped = stripped.substring(closeMatcher.end());
			}
		}
		stripped = stripped.trim();
		if (stripped.regionMatches(true, 0, THINK_OPEN_TAG, 0, THINK_OPEN_TAG.length())) {
			stripped = "";
		}
		return stripped;
	}

	/**
	 * @return The number of opening minus the number of closing curly braces
	 */
	private static int braceDepth(String text) {
		int depth = 0;
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (c == '{') {
				depth++;
			} else if (c == '}') {
				depth--;
			}
		}
		return depth;
	}

	/**
	 * @param text The model text
	 * @return The text with each sharp s replaced by <code>ss</code> and each
	 *         capital sharp s by <code>SS</code>, an empty string for
	 *         <code>null</code>
	 */
	public static String swissSpelling(String text) {
		if (text == null) {
			return "";
		}
		return text.replace(SHARP_S, "ss").replace(CAPITAL_SHARP_S, "SS");
	}

	/**
	 * Models write the German dash (Gedankenstrich) as en dash or em dash. The
	 * texts of OpenOlat use no dashes: a dash between spaces becomes a comma, a
	 * dash without spaces a hyphen.
	 *
	 * @param text The model text
	 * @return The text without en dash (U+2013) and em dash (U+2014), an empty
	 *         string for <code>null</code>
	 */
	public static String noDashes(String text) {
		if (text == null) {
			return "";
		}
		return SPACED_DASH.matcher(text).replaceAll(", ").replace(EN_DASH, "-").replace(EM_DASH, "-");
	}

	/**
	 * The server sets the subject of an e-mail of the Simulated person. A
	 * model can still start the body with header lines. This removes the
	 * lines at the start of the text that start with "Betreff:", "Subject:",
	 * "Von:", "From:", "An:", "To:" or "Cc:" (case insensitive), and the
	 * empty lines after them. A header word later in the text stays.
	 *
	 * @param text The cleaned body of an e-mail
	 * @return The body without header lines at the start, an empty string
	 *         for <code>null</code>
	 */
	public static String stripEmailHeaderLines(String text) {
		if (text == null) {
			return "";
		}
		String stripped = text.strip();
		for (Matcher m = LEADING_HEADER_LINE.matcher(stripped); m.lookingAt(); m = LEADING_HEADER_LINE.matcher(stripped)) {
			stripped = stripped.substring(m.end()).strip();
		}
		return stripped;
	}

	/**
	 * The text of a reply that a person sees. Model output is untrusted: its
	 * HTML markup is removed without a message, no entity is decoded
	 * ({@link MarkupFilter#removeMarkup(String)}).
	 *
	 * @param text The model text
	 * @return <code>noDashes(swissSpelling(stripReasoning(text)))</code>
	 *         without HTML markup
	 */
	public static String clean(String text) {
		return MarkupFilter.removeMarkup(cleanJson(text));
	}

	/**
	 * The text of a reply before the JSON object is taken from it: the
	 * caller removes the markup from each value that a person sees.
	 */
	private static String cleanJson(String text) {
		return noDashes(swissSpelling(stripReasoning(text)));
	}

	/**
	 * Applies {@link #clean(String)} without the markup removal and returns
	 * the text from the first
	 * <code>{</code> to the last <code>}</code>. This removes a Markdown code
	 * fence and any text around the JSON. The result is not validated as JSON.
	 * Model output is untrusted: a text longer than
	 * {@link #MAX_JSON_TEXT_LENGTH} characters is not parsed at all, the
	 * caller fails closed.
	 *
	 * @param text The model text
	 * @return The JSON object text, empty when the text is too long, or when
	 *         there is no <code>{</code> or no <code>}</code> after it
	 */
	public static Optional<String> extractJsonObject(String text) {
		if (text == null || text.length() > MAX_JSON_TEXT_LENGTH) {
			return Optional.empty();
		}
		String cleaned = cleanJson(text);
		int start = cleaned.indexOf('{');
		int end = cleaned.lastIndexOf('}');
		if (start < 0 || end < start) {
			return Optional.empty();
		}
		return Optional.of(cleaned.substring(start, end + 1));
	}
}
