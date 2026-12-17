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

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.olat.modules.commtrainer.model.CommTrainerSpeaker;
import org.olat.modules.commtrainer.model.CommTrainerTurn;

/**
 * The quote of the earlier e-mail in a Learner reply, as a mail program
 * writes it: empty lines for the text of the Learner, an attribution line
 * ("Am ... schrieb ...:") and each line of the earlier body with
 * {@link #QUOTE_PREFIX} in front.
 * <p>
 * A quote line is a line that starts with {@link #QUOTE_MARK}, also after
 * spaces. The own text of the Learner is the body without the quote lines:
 * the limits, the spelling check, the quote check of the evaluation and the
 * criteria count only this text.
 * <p>
 * {@link #compact(String, String)} removes the quote when the Learner did not
 * write between its lines: it then holds nothing of the Learner.
 * <p>
 * A quote line is verified when the text after the mark is empty or a line
 * of the e-mail that the Learner answers ({@link #isVerifiedQuoteLine(String, Set)}).
 * Any other quote line is typed by the Learner. For the model calls
 * ({@link #forModels(List, boolean)}) such a line starts with
 * {@link #UNVERIFIED_QUOTE_MARKER} instead of the mark: the model reads it as
 * text of the Learner, never as words of the Simulated person.
 *
 * Initial date: 2026-11-21<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerEmailQuote {

	/** The mark at the start of a quote line */
	public static final String QUOTE_MARK = ">";
	/** The start of each quoted line, an empty line of the original is the mark alone */
	public static final String QUOTE_PREFIX = "> ";
	/**
	 * The start of a quote line of the Learner that quotes no line of the
	 * answered e-mail, in the model calls only. The instructions of the
	 * Simulated person and of the Facilitator explain it.
	 */
	public static final String UNVERIFIED_QUOTE_MARKER = "[unverified quote]";
	/** The empty lines above the attribution line: room for the text of the Learner */
	static final String REPLY_ROOM = "\n\n";

	/** CR LF, CR and the Unicode line breaks, as the validator cleans them */
	private static final Pattern LINE_BREAK = Pattern.compile("\\r\\n|[\\r\\n\\u0085\\u2028\\u2029]");
	/** The invisible format characters, for example the zero width space: they can hide a mark or a marker */
	private static final Pattern FORMAT_CHARACTERS = Pattern.compile("\\p{Cf}");
	/** Whitespace at the start of a line, the no-break space included */
	private static final Pattern LEADING_BLANK = Pattern.compile("^[\\s\\p{Z}]+");
	/**
	 * A text of the writer that looks like {@link #UNVERIFIED_QUOTE_MARKER}:
	 * any brackets, case and separators
	 */
	private static final Pattern MARKER_LIKE = Pattern.compile(
			"\\p{Ps}?[\\s\\p{Z}]*unverified[^\\p{L}\\p{N}]{0,8}quote[\\s\\p{Z}]*\\p{Pe}?",
			Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
	/** The replacement of a text that looks like the marker: no bracket, thus no marker */
	private static final String NEUTRALISED_MARKER = "(unverified quote)";

	private CommTrainerEmailQuote() {
		//
	}

	/**
	 * @param line A line, can be <code>null</code>
	 * @return true if the line is a quote line: it starts with
	 *         {@link #QUOTE_MARK} after optional spaces
	 */
	public static boolean isQuoteLine(String line) {
		return line != null && line.stripLeading().startsWith(QUOTE_MARK);
	}

	/**
	 * The prefilled text of a reply: two empty lines for the Learner, the
	 * attribution line, then each line of the earlier body with
	 * {@link #QUOTE_PREFIX}; an empty line of the body is {@link #QUOTE_MARK}.
	 *
	 * @param attribution The attribution line, for example "Am 21.11.2026 um
	 *        10:50 schrieb Nicola Graf:"
	 * @param body The body of the earlier e-mail, can be <code>null</code>
	 * @return The prefilled text, only the empty lines without a body
	 */
	public static String quote(String attribution, String body) {
		if (body == null || body.isBlank()) {
			return REPLY_ROOM;
		}
		StringBuilder sb = new StringBuilder(body.length() + 128);
		sb.append(REPLY_ROOM).append(attribution == null ? "" : attribution.strip());
		for (String line : LINE_BREAK.split(body.strip(), -1)) {
			String content = line.stripTrailing();
			sb.append('\n').append(content.isEmpty() ? QUOTE_MARK : QUOTE_PREFIX + content);
		}
		return sb.toString();
	}

	/**
	 * Removes the quote when it is one block at the end of the text: the
	 * attribution line (when the Learner kept it) and the quote lines, after
	 * them only whitespace, and no other quote line before them (below the
	 * attribution line, when the text holds it). The Learner then did not
	 * write between the quoted lines. A quote with text of the Learner between
	 * its lines or below it (an inline reply) stays as it is. A line of the
	 * Learner above the attribution line that starts with {@link #QUOTE_MARK}
	 * is own text and does not keep the quote.
	 *
	 * @param text The text of the Learner, can be <code>null</code>
	 * @param attribution The attribution line of the prefill, can be
	 *        <code>null</code>
	 * @return The text without the trailing quote, stripped. An empty string
	 *         when the text was only the quote.
	 */
	public static String compact(String text, String attribution) {
		if (text == null) {
			return "";
		}
		List<String> lines = new ArrayList<>(List.of(LINE_BREAK.split(text, -1)));
		int end = lines.size();
		while (end > 0 && lines.get(end - 1).isBlank()) {
			end--;
		}
		int start = end;
		while (start > 0 && isQuoteLine(lines.get(start - 1))) {
			start--;
		}
		if (start == end) {
			// no quote line at the end
			return text.strip();
		}
		// a quote line above the last block is an inline reply: the Learner wrote
		// between the quoted lines. When the attribution line is in the text, only
		// quote lines below it count: a line of the Learner above it that starts
		// with the mark is own text, not a part of the quote (browser check 1.12.2026).
		int first = attributionLine(lines, start, attribution) + 1;
		for (int i = first; i < start; i++) {
			if (isQuoteLine(lines.get(i))) {
				return text.strip();
			}
		}
		if (start > 0 && attribution != null && !attribution.isBlank()
				&& lines.get(start - 1).strip().equals(attribution.strip())) {
			start--;
		}
		return String.join("\n", lines.subList(0, start)).strip();
	}

	/**
	 * @return The index of the last attribution line before <code>end</code>,
	 *         -1 if there is none or no attribution is given
	 */
	private static int attributionLine(List<String> lines, int end, String attribution) {
		if (attribution == null || attribution.isBlank()) {
			return -1;
		}
		String stripped = attribution.strip();
		for (int i = end; i-- > 0; ) {
			if (lines.get(i).strip().equals(stripped)) {
				return i;
			}
		}
		return -1;
	}

	/**
	 * @param body The body of an e-mail, can be <code>null</code>
	 * @return The body without its quote lines: the own text of the writer,
	 *         stripped. An empty string for <code>null</code>.
	 */
	public static String ownText(String body) {
		if (body == null) {
			return "";
		}
		StringBuilder sb = new StringBuilder(body.length());
		for (String line : LINE_BREAK.split(body, -1)) {
			if (!isQuoteLine(line)) {
				if (sb.length() > 0) {
					sb.append('\n');
				}
				sb.append(line);
			}
		}
		return sb.toString().strip();
	}

	/**
	 * The text of the writer that reaches the models: the body without the
	 * verified quote lines, with the classification of
	 * {@link #forModels(List, boolean)}. A quote line that the writer typed is
	 * text of the writer. The limit of the own text counts this text.
	 *
	 * @param body The body of an e-mail, can be <code>null</code>
	 * @param answeredText The body of the answered e-mail, <code>null</code>
	 *        if there is none: then every quote line is text of the writer
	 * @return The body without its verified quote lines, stripped. An empty
	 *         string for <code>null</code>.
	 */
	public static String ownText(String body, String answeredText) {
		if (body == null) {
			return "";
		}
		Set<String> answeredLines = modelAnsweredLines(answeredText);
		StringBuilder sb = new StringBuilder(body.length());
		for (String line : LINE_BREAK.split(body, -1)) {
			if (!isVerifiedForModels(line, answeredLines)) {
				if (sb.length() > 0) {
					sb.append('\n');
				}
				sb.append(line);
			}
		}
		return sb.toString().strip();
	}

	/**
	 * @param turn A turn, can be <code>null</code>
	 * @return For an e-mail turn (a turn with a subject) a copy with the own
	 *         text of {@link #ownText(String)}, else the turn itself
	 */
	public static CommTrainerTurn withOwnText(CommTrainerTurn turn) {
		if (turn == null || turn.subject() == null || turn.text() == null) {
			return turn;
		}
		return turn.withText(ownText(turn.text()));
	}

	/**
	 * @param answeredText The body of the e-mail that an e-mail answers, can
	 *        be <code>null</code>
	 * @return The stripped lines of that e-mail, <code>null</code> if there
	 *         is none
	 */
	public static Set<String> answeredLines(String answeredText) {
		if (answeredText == null) {
			return null;
		}
		Set<String> lines = new HashSet<>();
		for (String line : LINE_BREAK.split(answeredText, -1)) {
			lines.add(line.strip());
		}
		return lines;
	}

	/**
	 * @param line A quote line, see {@link #isQuoteLine(String)}
	 * @param answeredLines The lines of the answered e-mail, see
	 *        {@link #answeredLines(String)}, can be <code>null</code>
	 * @return true if the text after the mark is empty or a line of the
	 *         answered e-mail: the line quotes what the other writer wrote
	 */
	public static boolean isVerifiedQuoteLine(String line, Set<String> answeredLines) {
		if (answeredLines == null || !isQuoteLine(line)) {
			return false;
		}
		String content = line.stripLeading().substring(QUOTE_MARK.length()).strip();
		return content.isEmpty() || answeredLines.contains(content);
	}

	/**
	 * The turns for the model calls. Each Learner e-mail is answered by the
	 * last e-mail of the Simulated person before it. In its body:
	 * <ul>
	 * <li>a verified quote line (see {@link #isVerifiedQuoteLine(String, Set)})
	 * is left out for the reply and the monitor: the history holds the
	 * original e-mail. The evaluation keeps it as it is.</li>
	 * <li>any other quote line is text that the Learner typed: it starts with
	 * {@link #UNVERIFIED_QUOTE_MARKER} instead of the mark.</li>
	 * <li>a text that looks like the marker is neutralised, thus only this
	 * method writes the marker. The format characters are removed before a
	 * line is classified: they can hide a mark at the start of a line.</li>
	 * </ul>
	 * Chat turns and the turns of the other speakers stay as they are.
	 *
	 * @param turns The turns in conversation order, can be <code>null</code>
	 * @param keepVerifiedQuotes true for the evaluation, false for the reply
	 *        and the monitor
	 * @return The turns for the model, never <code>null</code>
	 */
	public static List<CommTrainerTurn> forModels(List<CommTrainerTurn> turns, boolean keepVerifiedQuotes) {
		if (turns == null) {
			return List.of();
		}
		List<CommTrainerTurn> modelTurns = new ArrayList<>(turns.size());
		String answeredText = null;
		for (CommTrainerTurn turn : turns) {
			if (turn != null && turn.speaker() == CommTrainerSpeaker.SIMULATED_PERSON) {
				answeredText = turn.text();
			} else if (turn != null && turn.speaker() == CommTrainerSpeaker.LEARNER
					&& turn.subject() != null && turn.text() != null) {
				turn = turn.withText(forModels(turn.text(), answeredText, keepVerifiedQuotes));
			}
			modelTurns.add(turn);
		}
		return modelTurns;
	}

	/**
	 * @param body The body of a Learner e-mail, not <code>null</code>
	 * @param answeredText The body of the answered e-mail, can be
	 *        <code>null</code>
	 * @param keepVerifiedQuotes true to keep the verified quote lines
	 * @return The body for the model, see {@link #forModels(List, boolean)}
	 */
	static String forModels(String body, String answeredText, boolean keepVerifiedQuotes) {
		Set<String> answeredLines = modelAnsweredLines(answeredText);
		StringBuilder sb = new StringBuilder(body.length() + 64);
		for (String rawLine : LINE_BREAK.split(body, -1)) {
			String line = FORMAT_CHARACTERS.matcher(rawLine).replaceAll("");
			String trimmed = LEADING_BLANK.matcher(line).replaceFirst("");
			String modelLine;
			if (!trimmed.startsWith(QUOTE_MARK)) {
				modelLine = neutralise(line);
			} else if (isVerifiedForModels(rawLine, answeredLines)) {
				modelLine = keepVerifiedQuotes ? rawLine : null;
			} else {
				String content = trimmed.substring(QUOTE_MARK.length()).strip();
				modelLine = UNVERIFIED_QUOTE_MARKER + " " + neutralise(content);
			}
			if (modelLine != null) {
				if (sb.length() > 0) {
					sb.append('\n');
				}
				sb.append(modelLine);
			}
		}
		return sb.toString().strip();
	}

	/**
	 * @return The lines of the answered e-mail without format characters,
	 *         <code>null</code> if there is none
	 */
	private static Set<String> modelAnsweredLines(String answeredText) {
		return answeredText == null ? null : answeredLines(FORMAT_CHARACTERS.matcher(answeredText).replaceAll(""));
	}

	/**
	 * @param rawLine A line of the body as the writer sent it
	 * @param answeredLines The lines of {@link #modelAnsweredLines(String)}
	 * @return true for a verified quote line after the removal of the format
	 *         characters and of the whitespace at the start of the line
	 */
	private static boolean isVerifiedForModels(String rawLine, Set<String> answeredLines) {
		String line = FORMAT_CHARACTERS.matcher(rawLine).replaceAll("");
		return isVerifiedQuoteLine(LEADING_BLANK.matcher(line).replaceFirst(""), answeredLines);
	}

	/**
	 * One pass is enough: the replacement has no square bracket and a match
	 * holds the whole words, thus no new marker can come up.
	 *
	 * @return The text with each part that looks like the marker replaced by
	 *         a text without square brackets
	 */
	static String neutralise(String text) {
		return MARKER_LIKE.matcher(text).replaceAll(NEUTRALISED_MARKER);
	}
}
