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
package org.olat.modules.commtrainer.model;

import java.time.Instant;

/**
 * One turn of a Communication Trainer conversation.
 * <p>
 * LEARNER and SIMULATED_PERSON turns have the numbers 1, 2, 3 in order. A
 * FACILITATOR turn has the number of the last numbered turn. The caller
 * assigns the numbers.
 *
 * @param number The turn number
 * @param speaker The speaker
 * @param text The text of the turn. In an e-mail scenario the body of the
 *        e-mail, with line breaks <code>\n</code>.
 * @param category <code>null</code> for LEARNER and SIMULATED_PERSON turns,
 *        or <code>uncounted</code> for a spoken Learner turn that was not
 *        understood and for the reply that asks back;
 *        <code>hint</code>, <code>hint-generic</code>, <code>abort</code> or
 *        <code>goal</code> for FACILITATOR turns
 * @param subject The subject of the e-mail of a LEARNER or SIMULATED_PERSON
 *        turn in an e-mail scenario, one line. <code>null</code> in a chat
 *        scenario and for FACILITATOR turns.
 * @param time When the session added the turn, <code>null</code> if not
 *        known. Only for the display (the line before a quoted e-mail and
 *        the start of a running conversation), never sent to a model.
 *
 * Initial date: 2026-11-19<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public record CommTrainerTurn(int number, CommTrainerSpeaker speaker, String text, String category, String subject,
		Instant time) {

	public static final String CATEGORY_HINT = "hint";
	/** The generic hint without text: the hidden-text filter blocked the model text */
	public static final String CATEGORY_HINT_GENERIC = "hint-generic";
	public static final String CATEGORY_ABORT = "abort";
	public static final String CATEGORY_GOAL = "goal";
	/**
	 * A spoken Learner turn that the Facilitator monitor judged as not
	 * understood, and the reply of the Simulated person that asks back. Both
	 * stay in the chat and are never sent to a model again.
	 */
	public static final String CATEGORY_UNCOUNTED = "uncounted";

	/**
	 * @param category The category of a FACILITATOR turn, can be <code>null</code>
	 * @return true for a hint: a hint with a model text, the frame hint or the
	 *         generic hint
	 */
	public static boolean isHint(String category) {
		return CATEGORY_HINT.equals(category) || CATEGORY_HINT_GENERIC.equals(category);
	}

	/**
	 * @return true for a LEARNER or SIMULATED_PERSON turn that does not count,
	 *         see {@link #CATEGORY_UNCOUNTED}
	 */
	public boolean isUncounted() {
		return CATEGORY_UNCOUNTED.equals(category) && speaker != CommTrainerSpeaker.FACILITATOR;
	}

	/**
	 * A turn without time.
	 */
	public CommTrainerTurn(int number, CommTrainerSpeaker speaker, String text, String category, String subject) {
		this(number, speaker, text, category, subject, null);
	}

	/**
	 * A turn without subject: a chat turn or a FACILITATOR turn.
	 */
	public CommTrainerTurn(int number, CommTrainerSpeaker speaker, String text, String category) {
		this(number, speaker, text, category, null, null);
	}

	/**
	 * @param newText The new text
	 * @return A copy of this turn with another text
	 */
	public CommTrainerTurn withText(String newText) {
		return new CommTrainerTurn(number, speaker, newText, category, subject, time);
	}

	/**
	 * @param newCategory The new category
	 * @return A copy of this turn with another category
	 */
	public CommTrainerTurn withCategory(String newCategory) {
		return new CommTrainerTurn(number, speaker, text, newCategory, subject, time);
	}
}
