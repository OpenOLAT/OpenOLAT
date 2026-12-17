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
package org.olat.core.commons.services.ai.conversation;

import java.text.Normalizer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The one rule for HTML and XML markup in the texts of a conversation: in
 * the texts that people enter (refused there) and in the texts of the
 * learner and of the model (removed without a message). The rule compares
 * the text in the normalisation form NFKC, thus the full-width form of a tag
 * counts too.
 * <ul>
 * <li>{@link #TAG}: a tag, a comment or a processing instruction, also with
 * white space after the <code>&lt;</code>.</li>
 * <li>{@link #OPEN_TAG}: the start of a tag without its end:
 * <code>&lt;</code> directly before a letter, <code>!</code> or
 * <code>?</code>, or <code>&lt;/</code> before a letter.</li>
 * </ul>
 * A lone <code>&lt;</code> passes: "3 &lt; 5", "a &lt; b", "x &lt;3". The
 * quantifiers are bounded or possessive: each pattern needs linear time.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public final class MarkupFilter {

	private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.MULTILINE;

	/** HTML and XML tags, comments and processing instructions, also "&lt; b&gt;" */
	public static final Pattern TAG = Pattern.compile("<\\s*+/?\\s*+[a-z!?][^<>\\n]{0,200}+>", FLAGS);
	/**
	 * The start of a tag without its end: "&lt;" directly before a letter,
	 * "!" or "?", or "&lt;/" before a letter. "a &lt; b", "x &lt;3" and
	 * "&lt; 5" pass.
	 */
	public static final Pattern OPEN_TAG = Pattern.compile("<(?:[\\p{L}!?]|/\\s*+\\p{L})[^<>\\n]{0,20}+", FLAGS);
	/** The "&lt;" of an {@link #OPEN_TAG}, without the text after it */
	private static final Pattern TAG_START = Pattern.compile("<(?=[\\p{L}!?]|/\\s*+\\p{L})", FLAGS);
	/** The passes that remove nested tags, "&lt;&lt;b&gt;b&gt;" needs two */
	private static final int MAX_PASSES = 5;

	/**
	 * The first markup of a text.
	 *
	 * @param index The index of the markup in the normalised text
	 * @param text The markup
	 */
	public record Match(int index, String text) {
		//
	}

	private MarkupFilter() {
		//
	}

	/**
	 * @param text The text, can be <code>null</code>
	 * @return The text in the normalisation form NFKC, <code>null</code> for
	 *         <code>null</code>
	 */
	public static String normalize(String text) {
		return text == null ? null : Normalizer.normalize(text, Normalizer.Form.NFKC);
	}

	/**
	 * @param text The text, can be <code>null</code>
	 * @return The first markup of the text in the form NFKC, a tag before an
	 *         open tag; <code>null</code> without markup
	 */
	public static Match find(String text) {
		if (text == null || text.isEmpty()) {
			return null;
		}
		String normalized = normalize(text);
		for (Pattern pattern : new Pattern[] { TAG, OPEN_TAG }) {
			Matcher m = pattern.matcher(normalized);
			if (m.find()) {
				return new Match(m.start(), m.group());
			}
		}
		return null;
	}

	/**
	 * @param text The text, can be <code>null</code>
	 * @return true if the text in the form NFKC holds a tag or the start of a tag
	 */
	public static boolean containsMarkup(String text) {
		return find(text) != null;
	}

	/**
	 * Removes the markup of a text without a message, for the texts of the
	 * learner and of the model. A text without markup stays as it is. A text
	 * with markup is returned in the form NFKC: its tags are removed, the
	 * "&lt;" of each open tag too ("&lt;script" becomes "script"). No entity
	 * is decoded.
	 *
	 * @param text The text, can be <code>null</code>
	 * @return The text without markup, <code>null</code> for <code>null</code>
	 */
	public static String removeMarkup(String text) {
		if (!containsMarkup(text)) {
			return text;
		}
		String cleaned = normalize(text);
		for (int i = 0; i < MAX_PASSES && TAG.matcher(cleaned).find(); i++) {
			cleaned = TAG.matcher(cleaned).replaceAll("");
		}
		cleaned = TAG_START.matcher(cleaned).replaceAll("");
		if (containsMarkup(cleaned)) {
			// deeper nesting than the passes: no angle bracket stays
			cleaned = cleaned.replace("<", "").replace(">", "");
		}
		return cleaned;
	}
}
