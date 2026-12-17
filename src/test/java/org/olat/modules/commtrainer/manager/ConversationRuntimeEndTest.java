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
package org.olat.modules.commtrainer.manager;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.Test;
import org.olat.modules.commtrainer.model.CommTrainerEndReason;
import org.olat.modules.commtrainer.model.CommTrainerErrors;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation;
import org.olat.modules.commtrainer.model.CommTrainerPhase;
import org.olat.modules.commtrainer.model.CommTrainerRunState;
import org.olat.modules.commtrainer.model.FacilitatorVerdict;
import org.olat.modules.commtrainer.model.FacilitatorVerdict.Reason;
import org.olat.modules.commtrainer.model.FacilitatorVerdict.Verdict;

/**
 * The end of a conversation is claimed once, when its outcome is final, with
 * the state of its run: evaluated, too short, discarded or failed. The
 * attempt of a claimed end is claimed once, and never for a failure. A
 * running conversation has no end, a discarded one never ends. Plain unit
 * test.
 *
 * Initial date: 2026-12-13<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class ConversationRuntimeEndTest {

	private static final FacilitatorVerdict CONTINUE = new FacilitatorVerdict(Verdict.CONTINUE, Reason.NONE, "", "", "");
	private static final CommTrainerEvaluation EVALUATION = new CommTrainerEvaluation("Gut.", List.of(), "", "");

	private static ConversationRuntime start() {
		return ConversationRuntime.start(CommTrainerTestScenarios.activeListening(), 1);
	}

	private static void turn(ConversationRuntime conversation, int i, FacilitatorVerdict verdict) {
		assertThat(conversation.addLearnerTurn("Lernende " + i)).isTrue();
		conversation.applyTurnResult("Antwort " + i, verdict);
	}

	@Test
	public void claimEnd_runningConversationNever() {
		ConversationRuntime conversation = start();
		assertThat(conversation.claimEnd(false)).isNull();
		turn(conversation, 0, CONTINUE);
		assertThat(conversation.getPhase()).isEqualTo(CommTrainerPhase.CONVERSATION);
		assertThat(conversation.claimEnd(false)).isNull();
		assertThat(conversation.getEndState()).isNull();
	}

	/**
	 * The Learner ends: the outcome is final with the evaluation, not while
	 * the evaluation runs and not after a failed evaluation that allows a
	 * retry. Claimed once: the run is stored and the attempt counted once.
	 */
	@Test
	public void claimEnd_learner_evaluated() {
		ConversationRuntime conversation = start();
		turn(conversation, 0, CONTINUE);
		turn(conversation, 1, CONTINUE);
		assertThat(conversation.endByLearner()).isTrue();
		assertThat(conversation.getPhase()).isEqualTo(CommTrainerPhase.EVALUATING);
		assertThat(conversation.claimEnd(false)).isNull();

		conversation.failEvaluation(CommTrainerErrors.EVALUATION);
		assertThat(conversation.claimEnd(false)).isNull();
		assertThat(conversation.retryEvaluation()).isTrue();
		assertThat(conversation.claimEnd(false)).isNull();
		conversation.applyEvaluation(EVALUATION);

		assertThat(conversation.claimEnd(false)).isEqualTo(CommTrainerRunState.EVALUATED);
		assertThat(conversation.claimEnd(false)).isNull();
		assertThat(conversation.getEndState()).isEqualTo(CommTrainerRunState.EVALUATED);
		assertThat(conversation.getEndState().isAttempt()).isTrue();
	}

	/**
	 * A conversation too short for an evaluation is final at once and counts
	 * as an attempt.
	 */
	@Test
	public void claimEnd_tooShort() {
		ConversationRuntime conversation = start();
		turn(conversation, 0, CONTINUE);
		assertThat(conversation.endByLearner()).isFalse();
		assertThat(conversation.snapshot().tooShort()).isTrue();
		assertThat(conversation.claimEnd(false)).isEqualTo(CommTrainerRunState.TOO_SHORT);
		assertThat(conversation.claimEnd(false)).isNull();
		assertThat(conversation.getEndState().isAttempt()).isTrue();
	}

	@Test
	public void claimEnd_turnLimit() {
		ConversationRuntime conversation = start();
		int max = conversation.snapshot().maxLearnerTurns();
		for (int i = 0; i < max; i++) {
			assertThat(conversation.claimEnd(false)).isNull();
			turn(conversation, i, CONTINUE);
		}
		assertThat(conversation.snapshot().endReason()).isEqualTo(CommTrainerEndReason.MAX_TURNS);
		assertThat(conversation.claimEnd(false)).isNull();
		conversation.applyEvaluation(EVALUATION);
		assertThat(conversation.claimEnd(false)).isEqualTo(CommTrainerRunState.EVALUATED);
	}

	@Test
	public void claimEnd_goal() {
		ConversationRuntime conversation = start();
		FacilitatorVerdict goal = new FacilitatorVerdict(Verdict.GOAL, Reason.GOAL_REACHED, "", "Ziel erreicht", "");
		int i = 0;
		while (conversation.snapshot().endReason() == null && i < conversation.snapshot().maxLearnerTurns()) {
			turn(conversation, i++, goal);
		}
		assertThat(conversation.snapshot().endReason()).isEqualTo(CommTrainerEndReason.GOAL);
		conversation.applyEvaluation(EVALUATION);
		assertThat(conversation.claimEnd(false)).isEqualTo(CommTrainerRunState.EVALUATED);
		assertThat(conversation.claimEnd(false)).isNull();
	}

	/**
	 * A failed evaluation after the last retry is final: the run is stored
	 * as failed and counts no attempt.
	 */
	@Test
	public void claimEnd_failedAfterTheLastRetry() {
		ConversationRuntime conversation = ConversationRuntime.start(CommTrainerTestScenarios.activeListening(), 1, 100, 0);
		turn(conversation, 0, CONTINUE);
		turn(conversation, 1, CONTINUE);
		assertThat(conversation.endByLearner()).isTrue();
		conversation.failEvaluation(CommTrainerErrors.EVALUATION);
		assertThat(conversation.snapshot().retryLimitReached()).isTrue();

		assertThat(conversation.claimEnd(false)).isEqualTo(CommTrainerRunState.FAILED);
		assertThat(conversation.getEndState().isAttempt()).isFalse();
	}

	/**
	 * A new start drops the conversation: with a Learner turn the run is
	 * stored as discarded and counts as an attempt, without one nothing is
	 * stored. A failed evaluation that the Learner leaves is a failure.
	 */
	@Test
	public void claimEnd_discarding() {
		ConversationRuntime running = start();
		turn(running, 0, CONTINUE);
		assertThat(running.claimEnd(true)).isEqualTo(CommTrainerRunState.DISCARDED);
		assertThat(running.getEndState().isAttempt()).isTrue();

		ConversationRuntime empty = start();
		assertThat(empty.claimEnd(true)).isNull();
		assertThat(empty.getEndState()).isNull();

		ConversationRuntime failed = start();
		turn(failed, 0, CONTINUE);
		turn(failed, 1, CONTINUE);
		failed.endByLearner();
		failed.failEvaluation(CommTrainerErrors.EVALUATION);
		assertThat(failed.claimEnd(false)).isNull();
		assertThat(failed.claimEnd(true)).isEqualTo(CommTrainerRunState.FAILED);
		assertThat(failed.getEndState().isAttempt()).isFalse();
	}

	/**
	 * The logout or the timeout discards the conversation: it never ends,
	 * also not when it ends afterwards.
	 */
	@Test
	public void claimEnd_discardedNever() {
		ConversationRuntime running = start();
		turn(running, 0, CONTINUE);
		turn(running, 1, CONTINUE);
		running.discard();
		running.endByLearner();
		assertThat(running.claimEnd(false)).isNull();
		assertThat(running.claimEnd(true)).isNull();

		ConversationRuntime ended = start();
		turn(ended, 0, CONTINUE);
		ended.endByLearner();
		ended.discard();
		assertThat(ended.claimEnd(false)).isNull();
	}
}
