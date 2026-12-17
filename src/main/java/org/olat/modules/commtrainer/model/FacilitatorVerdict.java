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

/**
 * The judgement of the Facilitator monitor on one Learner turn, as the model
 * returns it. The verdict is a proposal: the FacilitatorPolicy decides what
 * the Learner sees. A <code>null</code> value is stored as CONTINUE, NONE or
 * an empty string.
 *
 * @param verdict What the model proposes
 * @param reason Why the model proposes it
 * @param criterionId The id of the evaluation criterion, for example
 *        <code>K2</code>, or an empty string
 * @param explanation One sentence for the Learner, used as end text for
 *        ABORT and GOAL
 * @param hint The message to the Learner for HINT, else an empty string
 *
 * Initial date: 2026-11-19<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public record FacilitatorVerdict(Verdict verdict, Reason reason, String criterionId, String explanation, String hint) {

	private static final FacilitatorVerdict FALLBACK = new FacilitatorVerdict(Verdict.CONTINUE, Reason.NONE, "", "", "");

	public FacilitatorVerdict {
		verdict = verdict == null ? Verdict.CONTINUE : verdict;
		reason = reason == null ? Reason.NONE : reason;
		criterionId = criterionId == null ? "" : criterionId;
		explanation = explanation == null ? "" : explanation;
		hint = hint == null ? "" : hint;
	}

	/**
	 * @return CONTINUE with reason NONE and empty texts. Used when the model
	 *         call fails, times out or returns no valid verdict.
	 */
	public static FacilitatorVerdict fallback() {
		return FALLBACK;
	}

	/**
	 * UNINTELLIGIBLE: the last Learner turn is a speech recognition artefact,
	 * for example a cough, word salad or a fragment without meaning. The
	 * FacilitatorPolicy accepts it only for a spoken turn, else it is
	 * CONTINUE.
	 */
	public enum Verdict {
		CONTINUE,
		HINT,
		ABORT,
		GOAL,
		UNINTELLIGIBLE
	}

	/**
	 * The reason of the verdict. For an abort, ABORT_CRITERION is an insult,
	 * a threat or mockery and stops at once; NOT_SERIOUS is another abort
	 * criterion, for example a Learner who does not play seriously: the
	 * FacilitatorPolicy turns it into a hint when the conversation has no
	 * hint yet.
	 */
	public enum Reason {
		NONE,
		LOST,
		DEVIATION,
		FOCUS,
		FRAME_BREAK,
		ABORT_CRITERION,
		NOT_SERIOUS,
		GOAL_REACHED
	}
}
