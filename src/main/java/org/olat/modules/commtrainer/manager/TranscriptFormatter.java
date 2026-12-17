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

import java.util.List;
import java.util.regex.Pattern;

import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.model.CommTrainerSpeaker;
import org.olat.modules.commtrainer.model.CommTrainerTurn;

/**
 * Formats the conversation as plain text transcript for the model calls of
 * the Facilitator.
 *
 * Initial date: 2026-11-19<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class TranscriptFormatter {

	/** The label of the subject line of an e-mail in the transcript */
	public static final String SUBJECT_LABEL = "Betreff:";
	/**
	 * The start of each body line of an e-mail in the transcript. A line
	 * that starts with it is always body text, never a turn header.
	 */
	public static final String BODY_LINE_PREFIX = "| ";

	/** All Unicode line breaks, thus a Learner cannot start a fake transcript line */
	private static final Pattern LINE_BREAKS = Pattern.compile("\\R+");
	/** One Unicode line break: each line of an e-mail body stays a line */
	private static final Pattern LINE_BREAK = Pattern.compile("\\R");
	/** The reply prefix of the transcript of the evaluation */
	private static final String REPLY_PREFIX = "Re: ";
	/** 2 or more reply prefixes at the start of a subject */
	private static final Pattern REPLY_PREFIX_CHAIN = Pattern.compile("^(?:re\\s*:\\s*){2,}", Pattern.CASE_INSENSITIVE);

	private TranscriptFormatter() {
		//
	}

	/**
	 * @param medium The medium of the scenario, <code>null</code> counts as
	 *        chat
	 * @return {@link #formatEmail(List, String, String)} for the e-mail,
	 *         else {@link #format(List, String, String)}
	 */
	public static String format(CommTrainerMedium medium, List<CommTrainerTurn> turns, String learnerLabel,
			String simulatedPersonLabel) {
		return format(medium, turns, learnerLabel, simulatedPersonLabel, false);
	}

	/**
	 * @param medium The medium of the scenario, <code>null</code> counts as
	 *        chat
	 * @param collapseReplyPrefixes true to show a chain of reply prefixes in
	 *        a subject as one <code>"Re: "</code>, see
	 *        {@link #collapseReplyPrefixes(String)}. Only the e-mail has a
	 *        subject.
	 * @return The transcript of the e-mail or of the chat
	 */
	public static String format(CommTrainerMedium medium, List<CommTrainerTurn> turns, String learnerLabel,
			String simulatedPersonLabel, boolean collapseReplyPrefixes) {
		if (medium == CommTrainerMedium.EMAIL) {
			return formatEmail(turns, learnerLabel, simulatedPersonLabel, collapseReplyPrefixes);
		}
		return format(turns, learnerLabel, simulatedPersonLabel);
	}

	/**
	 * The server puts <code>"Re: "</code> before the subject of each reply,
	 * thus the chain grows. For the evaluation the chain is one prefix: a
	 * model judges "Re: Re: Re:" as a careless subject.
	 *
	 * @param subject The subject, can be <code>null</code>
	 * @return The subject with 2 or more reply prefixes at its start (case
	 *         insensitive, with or without space) as one <code>"Re: "</code>,
	 *         else the subject unchanged
	 */
	public static String collapseReplyPrefixes(String subject) {
		if (subject == null) {
			return null;
		}
		return REPLY_PREFIX_CHAIN.matcher(subject).replaceFirst(REPLY_PREFIX);
	}

	/**
	 * The transcript of an e-mail exchange. Each LEARNER or SIMULATED_PERSON
	 * turn is one block of lines:
	 * <pre>
	 * [3] Lernende Person:
	 * Betreff: Re: Anfrage
	 * | Guten Tag
	 * |
	 * | Vielen Dank ...
	 * </pre>
	 * The header line <code>[&lt;number&gt;] &lt;label&gt;:</code>, the line
	 * {@link #SUBJECT_LABEL} with the subject (line breaks in the subject
	 * become one space), then each line of the body with the prefix
	 * {@link #BODY_LINE_PREFIX}; an empty body line is <code>|</code>. Thus
	 * only the header line of a turn starts with <code>[</code>: a text of
	 * the Learner can never start a turn. Whitespace at the end of a body
	 * line is removed. FACILITATOR turns are left out.
	 *
	 * @param turns The turns in conversation order
	 * @param learnerLabel The label of the Learner
	 * @param simulatedPersonLabel The label of the Simulated person
	 * @return The transcript, an empty string for an empty list
	 */
	public static String formatEmail(List<CommTrainerTurn> turns, String learnerLabel, String simulatedPersonLabel) {
		return formatEmail(turns, learnerLabel, simulatedPersonLabel, false);
	}

	/**
	 * @param collapseReplyPrefixes true to show a chain of reply prefixes as
	 *        one, see {@link #collapseReplyPrefixes(String)}
	 * @return The transcript of {@link #formatEmail(List, String, String)}
	 */
	public static String formatEmail(List<CommTrainerTurn> turns, String learnerLabel, String simulatedPersonLabel,
			boolean collapseReplyPrefixes) {
		if (turns == null || turns.isEmpty()) {
			return "";
		}

		StringBuilder sb = new StringBuilder(turns.size() * 512);
		for (CommTrainerTurn turn : turns) {
			String label = label(turn, learnerLabel, simulatedPersonLabel);
			if (label == null) {
				continue;
			}

			if (sb.length() > 0) {
				sb.append('\n');
			}
			sb.append('[').append(turn.number()).append("] ").append(label).append(":\n");
			String subject = turn.subject() == null ? "" : LINE_BREAKS.matcher(turn.subject()).replaceAll(" ").strip();
			if (collapseReplyPrefixes) {
				subject = collapseReplyPrefixes(subject);
			}
			sb.append(SUBJECT_LABEL).append(' ').append(subject);
			String body = turn.text() == null ? "" : turn.text().strip();
			for (String line : LINE_BREAK.split(body, -1)) {
				String content = line.stripTrailing();
				sb.append('\n');
				if (content.isEmpty()) {
					sb.append(BODY_LINE_PREFIX.strip());
				} else {
					sb.append(BODY_LINE_PREFIX).append(content);
				}
			}
		}
		return sb.toString();
	}

	private static String label(CommTrainerTurn turn, String learnerLabel, String simulatedPersonLabel) {
		if (turn == null) {
			return null;
		}
		if (turn.speaker() == CommTrainerSpeaker.LEARNER) {
			return learnerLabel;
		}
		if (turn.speaker() == CommTrainerSpeaker.SIMULATED_PERSON) {
			return simulatedPersonLabel;
		}
		return null;
	}

	/**
	 * One line per LEARNER or SIMULATED_PERSON turn,
	 * <code>[&lt;number&gt;] &lt;label&gt;: &lt;text&gt;</code>, lines joined
	 * with <code>\n</code>. Line breaks inside a text are replaced by one
	 * space. FACILITATOR turns are left out.
	 *
	 * @param turns The turns in conversation order
	 * @param learnerLabel The label of the Learner
	 * @param simulatedPersonLabel The label of the Simulated person
	 * @return The transcript, an empty string for an empty list
	 */
	public static String format(List<CommTrainerTurn> turns, String learnerLabel, String simulatedPersonLabel) {
		if (turns == null || turns.isEmpty()) {
			return "";
		}

		StringBuilder sb = new StringBuilder(turns.size() * 128);
		for (CommTrainerTurn turn : turns) {
			String label;
			if (turn.speaker() == CommTrainerSpeaker.LEARNER) {
				label = learnerLabel;
			} else if (turn.speaker() == CommTrainerSpeaker.SIMULATED_PERSON) {
				label = simulatedPersonLabel;
			} else {
				continue;
			}

			if (sb.length() > 0) {
				sb.append('\n');
			}
			String text = turn.text() == null ? "" : LINE_BREAKS.matcher(turn.text()).replaceAll(" ");
			sb.append('[').append(turn.number()).append("] ").append(label).append(": ").append(text);
		}
		return sb.toString();
	}
}
