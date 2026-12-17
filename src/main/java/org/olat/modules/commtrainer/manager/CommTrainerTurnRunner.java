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
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.apache.logging.log4j.Logger;
import org.olat.core.commons.persistence.DBFactory;
import org.olat.core.commons.services.ai.conversation.manager.ConversationAiClient;
import org.olat.core.commons.services.ai.conversation.manager.ConversationAiClient.Permit;
import org.olat.core.commons.services.ai.conversation.manager.ConversationAiException;
import org.olat.core.commons.services.ai.model.AiUsageContext;
import org.olat.core.logging.Tracing;
import org.olat.modules.commtrainer.CommTrainerRunService;
import org.olat.modules.commtrainer.model.CommTrainerErrors;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation;
import org.olat.modules.commtrainer.model.CommTrainerPhase;
import org.olat.modules.commtrainer.model.CommTrainerSession;
import org.olat.modules.commtrainer.model.CommTrainerSpeaker;
import org.olat.modules.commtrainer.model.CommTrainerTurn;
import org.olat.modules.commtrainer.model.FacilitatorVerdict;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Runs the model calls of a Communication Trainer conversation on the
 * virtual threads of the engine ({@link ConversationAiClient#execute(Runnable)})
 * and applies the results to the conversation. No task uses a pool of the
 * task executor, thus a hanging provider never blocks the other AI features.
 * <p>
 * One Learner turn starts one turn task. It takes the two permits of the
 * turn together. In the chat it then starts the verdict of the Facilitator
 * monitor as a task of its own and runs the reply of the Simulated person
 * itself. When the reply is ready, the turn task waits at most
 * {@link #FACILITATOR_GRACE_SECONDS} for the verdict, then it uses the
 * fallback verdict. The verdict task never touches the conversation. The
 * conversation keeps the future of a late verdict for the next Learner turn:
 * at the start of that turn and again before its reply is applied, a late
 * abort or goal ends the conversation and the new turn gets no reply. A late
 * hint is dropped.
 * <p>
 * In the e-mail the turn task runs the reply first and then the verdict on
 * the transcript with the reply, with the second permit: the reply of the
 * Simulated person can complete the goal, and the monitor sees it in the same
 * turn, also after the last e-mail. The reply and the verdict are applied
 * together, thus an abort hides the reply as in the chat. The e-mail has no
 * late verdict.
 * <p>
 * The reply and the monitor see the turns without the Learner turns that did
 * not count and their replies ({@link ConversationRuntime#getModelTurns()}).
 * <p>
 * If the reply ends the conversation, the turn task runs the
 * evaluation in the same thread. Only the call that ended the conversation
 * starts the evaluation: a second browser tab that ends it at the same time
 * starts its own, and the turn task starts none.
 * <p>
 * Before a turn and before an evaluation the runner checks that the feature
 * is available: a feature switched off during a conversation fails the turn
 * or the evaluation with {@link CommTrainerErrors#DISABLED} and
 * starts no call. A busy provider (no permit within the deadline of the
 * reply, or HTTP 429) fails with {@link CommTrainerErrors#BUSY}.
 * <p>
 * No exception leaves a task. Every task leaves the conversation in a phase
 * the Learner can act from and calls <code>fireChanged()</code>. If the
 * verdict task cannot start, the fallback verdict applies: a Facilitator
 * failure is never an error for the Learner. If the turn task or the
 * evaluation task cannot start, the calling thread fails the turn or the
 * evaluation.
 * <p>
 * The engine commits and closes the database session of each task at its
 * end. The turn task also commits after the reply call and before the
 * chained evaluation, thus the AI usage log row of a call does not hold a
 * transaction open during the wait for the verdict or during the evaluation
 * call. When the outcome of a conversation is final (evaluated, too short,
 * failed after the last retry), the task stores the run on its thread, in a
 * transaction of its own ({@link CommTrainerRunService#storeRun(ConversationRuntime, boolean)}),
 * before the view is told.
 *
 * Initial date: 2026-11-19<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
@Service
public class CommTrainerTurnRunner {

	private static final Logger log = Tracing.createLoggerFor(CommTrainerTurnRunner.class);

	public static final int FACILITATOR_GRACE_SECONDS = 5;

	private final ConversationAiClient aiClient;
	@Autowired
	private CommTrainerRunService runService;

	@Autowired
	public CommTrainerTurnRunner(ConversationAiClient aiClient) {
		this.aiClient = aiClient;
	}

	/**
	 * Starts the model calls of the last Learner turn. The caller has called
	 * <code>addLearnerTurn</code> or <code>retryLastTurn</code> before, the
	 * phase is WAITING. Returns at once.
	 *
	 * @param conversation The conversation
	 * @param calls The model calls of the caller
	 * @param ctx The usage context of the AI usage log
	 */
	public void submitTurn(ConversationRuntime conversation, TurnCalls calls, AiUsageContext ctx) {
		if (!calls.isAvailable()) {
			log.info("Communication Trainer session {}: the AI feature is off, the turn fails without a model call", conversation.getId());
			failTurnAndFire(conversation, CommTrainerErrors.DISABLED);
			return;
		}
		if (conversation.applyLateEndVerdict()) {
			// the late verdict of the previous Learner turn ends the conversation,
			// the new turn needs no model call
			fireChanged(conversation);
			if (conversation.getPhase() == CommTrainerPhase.EVALUATING) {
				submitEvaluation(conversation, calls, ctx);
			}
			return;
		}

		// the turns that do not count are never sent to a model again
		List<CommTrainerTurn> turns = conversation.getModelTurns();
		boolean lastReply = conversation.isLastLearnerTurn();
		if (!submit(() -> runTurn(conversation, calls, turns, lastReply, ctx), conversation, "turn")) {
			failTurnAndFire(conversation, CommTrainerErrors.TURN_FAILED);
		}
	}

	/**
	 * Starts the evaluation. The caller has called <code>endByLearner</code>
	 * or <code>retryEvaluation</code> before, the phase is EVALUATING.
	 * Returns at once.
	 *
	 * @param conversation The conversation
	 * @param calls The model calls of the caller
	 * @param ctx The usage context of the AI usage log
	 */
	public void submitEvaluation(ConversationRuntime conversation, TurnCalls calls, AiUsageContext ctx) {
		if (!calls.isAvailable()) {
			log.info("Communication Trainer session {}: the AI feature is off, the evaluation fails without a model call", conversation.getId());
			failEvaluationAndFire(conversation, CommTrainerErrors.DISABLED);
		} else if (!submit(() -> runEvaluation(conversation, calls, ctx), conversation, "evaluation")) {
			failEvaluationAndFire(conversation, CommTrainerErrors.EVALUATION);
		}
	}

	/**
	 * Test seam. Runs the task on a virtual thread of the engine.
	 *
	 * @param task The task
	 * @throws java.util.concurrent.RejectedExecutionException If the engine
	 *         does not accept the task
	 */
	protected void execute(Runnable task) {
		aiClient.execute(task);
	}

	/**
	 * Test seam.
	 *
	 * @return The time in seconds that the reply waits for the verdict
	 */
	protected int facilitatorGraceSeconds() {
		return FACILITATOR_GRACE_SECONDS;
	}

	/**
	 * Test seam. Commits and closes the database session of the thread.
	 */
	protected void commitDb() {
		DBFactory.getInstance().commitAndCloseSession();
	}

	/**
	 * Test seam. Stores the run of a conversation with a final outcome on
	 * this thread, see {@link CommTrainerRunService#storeRun(ConversationRuntime, boolean)}.
	 * The AI usage log row of the last call is committed first: a failed
	 * store rolls back its own work only.
	 */
	protected void storeRun(ConversationRuntime conversation) {
		if (runService != null && conversation.getRunTarget() != null) {
			commitDbSafely(conversation);
			runService.storeRun(conversation, false);
		}
	}

	/**
	 * @return true if the engine accepted the task
	 */
	private boolean submit(Runnable task, ConversationRuntime conversation, String taskName) {
		try {
			execute(task);
			return true;
		} catch (Exception e) {
			log.warn("Communication Trainer session {}: cannot start the {} task", conversation.getId(), taskName, e);
			return false;
		}
	}

	private void failTurnAndFire(ConversationRuntime conversation, String errorKey) {
		try {
			conversation.failTurn(errorKey);
		} finally {
			fireChanged(conversation);
		}
	}

	private void failEvaluationAndFire(ConversationRuntime conversation, String errorKey) {
		try {
			conversation.failEvaluation(errorKey);
		} finally {
			fireChanged(conversation);
		}
	}

	/**
	 * @return The error key of a failed call: busy or the given key
	 */
	private static String errorKey(ConversationAiException e, String otherwise) {
		return e.isBusy() ? CommTrainerErrors.BUSY : otherwise;
	}

	/**
	 * The verdict task of the chat. It completes the future and never touches
	 * the session.
	 */
	private void runVerdict(ConversationRuntime conversation, TurnCalls calls, List<CommTrainerTurn> turns,
			AiUsageContext ctx, Permit permit, CompletableFuture<FacilitatorVerdict> verdictFuture) {
		verdictFuture.complete(verdict(conversation, calls, turns, ctx, permit));
	}

	/**
	 * The verdict of the monitor. Releases the permit.
	 *
	 * @return The verdict, the fallback verdict on any failure. Never throws.
	 */
	private FacilitatorVerdict verdict(ConversationRuntime conversation, TurnCalls calls, List<CommTrainerTurn> turns,
			AiUsageContext ctx, Permit permit) {
		try {
			FacilitatorVerdict verdict = calls.monitor(conversation, turns, ctx, permit);
			return verdict == null ? FacilitatorVerdict.fallback() : verdict;
		} catch (Throwable e) {
			log.error("Communication Trainer session {}: the Facilitator verdict failed", conversation.getId(), e);
			return FacilitatorVerdict.fallback();
		} finally {
			permit.release();
		}
	}

	/**
	 * The turn task. It takes the two permits, runs the reply and the verdict
	 * (at the same time in the chat, one after the other in the e-mail),
	 * applies the reply and the verdict, and runs the evaluation if this turn
	 * ended the conversation.
	 */
	private void runTurn(ConversationRuntime conversation, TurnCalls calls, List<CommTrainerTurn> turns,
			boolean lastReply, AiUsageContext ctx) {
		List<Permit> permits;
		try {
			permits = calls.acquireTurnPermits(conversation);
		} catch (ConversationAiException e) {
			if (!conversation.isDiscarded()) {
				log.info("Communication Trainer session {}: no free call for the turn ({})", conversation.getId(),
						e.isBusy() ? "busy" : "failed");
			}
			failTurnAndFire(conversation, errorKey(e, CommTrainerErrors.TURN_FAILED));
			return;
		} catch (Throwable e) {
			log.error("Communication Trainer session {}: the permits of the turn failed", conversation.getId(), e);
			failTurnAndFire(conversation, CommTrainerErrors.TURN_FAILED);
			return;
		}

		Permit replyPermit = permits.get(0);
		Permit verdictPermit = permits.get(1);
		boolean email = conversation.isEmail();
		boolean evaluate = false;
		try {
			evaluate = email
					? replyThenVerdict(conversation, calls, turns, lastReply, ctx, replyPermit, verdictPermit)
					: replyAndVerdict(conversation, calls, turns, lastReply, ctx, replyPermit, verdictPermit);
		} catch (ConversationAiException e) {
			// the calls have logged the details
			log.info("Communication Trainer session {}: the Simulated person reply failed", conversation.getId());
			conversation.failTurn(errorKey(e, CommTrainerErrors.TURN_FAILED));
		} catch (Throwable e) {
			log.error("Communication Trainer session {}: the reply task failed", conversation.getId(), e);
			conversation.failTurn(CommTrainerErrors.TURN_FAILED);
		} finally {
			replyPermit.release();
			if (email) {
				// no verdict task holds it: a failed reply leaves it unused
				verdictPermit.release();
			}
		}
		fireChanged(conversation);

		if (evaluate) {
			commitDbSafely(conversation);
			runEvaluation(conversation, calls, ctx);
		}
	}

	/**
	 * The chat: the verdict task runs at the same time as the reply. The
	 * reply waits at most the grace period for the verdict; a late verdict
	 * acts on the next Learner turn.
	 *
	 * @return true if the caller must run the evaluation
	 */
	private boolean replyAndVerdict(ConversationRuntime conversation, TurnCalls calls, List<CommTrainerTurn> turns,
			boolean lastReply, AiUsageContext ctx, Permit replyPermit, Permit verdictPermit) {
		CompletableFuture<FacilitatorVerdict> verdictFuture = new CompletableFuture<>();
		if (!submit(() -> runVerdict(conversation, calls, turns, ctx, verdictPermit, verdictFuture), conversation, "verdict")) {
			verdictPermit.release();
			verdictFuture.complete(FacilitatorVerdict.fallback());
		}

		String reply = calls.reply(conversation, turns, lastReply, ctx, replyPermit);
		replyPermit.release();
		commitDbSafely(conversation);
		FacilitatorVerdict verdict = awaitVerdict(conversation, verdictFuture);
		if (conversation.applyLateEndVerdict()) {
			// the late verdict of the previous Learner turn has arrived meanwhile
			log.info("Communication Trainer session {}: a late Facilitator verdict ended the conversation, the reply with {} characters is hidden",
					conversation.getId(), reply == null ? 0 : reply.length());
			return conversation.getPhase() == CommTrainerPhase.EVALUATING;
		}
		if (verdict == null) {
			return conversation.applyTurnResult(reply, FacilitatorVerdict.fallback(), verdictFuture);
		}
		return conversation.applyTurnResult(reply, verdict);
	}

	/**
	 * The e-mail: the monitor runs after the reply, on the turns with the
	 * reply as the last turn. The reply of the Simulated person can complete
	 * the goal, for example with a commitment; the monitor sees it in the same
	 * turn, also after the last e-mail. No extra call: the verdict uses the
	 * second permit of the turn. The reply and the verdict are applied
	 * together, as in the chat: an abort hides the reply. There is no late
	 * verdict: the turn waits for the verdict or its fallback.
	 *
	 * @return true if the caller must run the evaluation
	 */
	private boolean replyThenVerdict(ConversationRuntime conversation, TurnCalls calls, List<CommTrainerTurn> turns,
			boolean lastReply, AiUsageContext ctx, Permit replyPermit, Permit verdictPermit) {
		String reply = calls.reply(conversation, turns, lastReply, ctx, replyPermit);
		replyPermit.release();
		commitDbSafely(conversation);
		FacilitatorVerdict verdict = verdict(conversation, calls, withReply(turns, reply), ctx, verdictPermit);
		return conversation.applyTurnResult(reply, verdict);
	}

	/**
	 * @param turns The turns at the start of the Learner turn, the last
	 *        LEARNER turn is an e-mail
	 * @param reply The reply of the Simulated person
	 * @return The turns and the reply as the next turn, with the reply
	 *         subject of the last Learner e-mail, as the session adds it
	 */
	static List<CommTrainerTurn> withReply(List<CommTrainerTurn> turns, String reply) {
		int number = 0;
		String learnerSubject = null;
		for (CommTrainerTurn turn : turns) {
			number = Math.max(number, turn.number());
			if (turn.speaker() == CommTrainerSpeaker.LEARNER) {
				learnerSubject = turn.subject();
			}
		}
		String subject = learnerSubject == null ? null : CommTrainerSession.replySubject(learnerSubject);
		List<CommTrainerTurn> withReply = new ArrayList<>(turns);
		withReply.add(new CommTrainerTurn(number + 1, CommTrainerSpeaker.SIMULATED_PERSON,
				reply == null ? "" : reply, null, subject));
		return withReply;
	}

	/**
	 * Commits the AI usage log of the last call. Only logs on a failure.
	 */
	private void commitDbSafely(ConversationRuntime conversation) {
		try {
			commitDb();
		} catch (Exception e) {
			log.warn("Communication Trainer session {}: cannot commit the database session", conversation.getId(), e);
		}
	}

	/**
	 * Waits at most the grace period for the verdict.
	 *
	 * @return The verdict, <code>null</code> on a timeout, the fallback
	 *         verdict on any other failure
	 */
	private FacilitatorVerdict awaitVerdict(ConversationRuntime conversation, CompletableFuture<FacilitatorVerdict> verdictFuture) {
		try {
			FacilitatorVerdict verdict = verdictFuture.get(facilitatorGraceSeconds(), TimeUnit.SECONDS);
			return verdict == null ? FacilitatorVerdict.fallback() : verdict;
		} catch (TimeoutException e) {
			log.info("Communication Trainer session {}: no Facilitator verdict after {} s, the fallback verdict applies, a late abort or goal acts on the next turn",
					conversation.getId(), facilitatorGraceSeconds());
			return null;
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			log.info("Communication Trainer session {}: interrupted while waiting for the Facilitator verdict, the fallback verdict applies",
					conversation.getId());
		} catch (Exception e) {
			log.info("Communication Trainer session {}: the Facilitator verdict failed, the fallback verdict applies",
					conversation.getId(), e);
		}
		return FacilitatorVerdict.fallback();
	}

	/**
	 * The evaluation, as a task of its own or at the end of the turn task.
	 */
	private void runEvaluation(ConversationRuntime conversation, TurnCalls calls, AiUsageContext ctx) {
		if (conversation.isDiscarded()) {
			// nobody shows the conversation any more: no paid call
			return;
		}
		try {
			Optional<CommTrainerEvaluation> evaluation = calls.evaluate(conversation, ctx);
			if (evaluation != null && evaluation.isPresent()) {
				conversation.applyEvaluation(evaluation.get());
			} else {
				// the calls have logged the details
				log.info("Communication Trainer session {}: no evaluation", conversation.getId());
				conversation.failEvaluation(CommTrainerErrors.EVALUATION);
			}
		} catch (ConversationAiException e) {
			log.info("Communication Trainer session {}: no evaluation ({})", conversation.getId(), e.isBusy() ? "busy" : "failed");
			conversation.failEvaluation(errorKey(e, CommTrainerErrors.EVALUATION));
		} catch (Throwable e) {
			log.error("Communication Trainer session {}: the evaluation task failed", conversation.getId(), e);
			conversation.failEvaluation(CommTrainerErrors.EVALUATION);
		}
		fireChanged(conversation);
	}

	/**
	 * <code>fireChanged()</code> of the session catches the exceptions of the
	 * listener, but not an <code>Error</code>.
	 */
	/**
	 * Stores the run of a final outcome, then tells the view: the view shows
	 * a failed store at once.
	 */
	private void fireChanged(ConversationRuntime conversation) {
		try {
			storeRun(conversation);
		} catch (Throwable e) {
			log.error("Communication Trainer session {}: the store of the run failed", conversation.getId(), e);
		}
		try {
			conversation.fireChanged();
		} catch (Throwable e) {
			log.error("Communication Trainer session {}: the change listener failed", conversation.getId(), e);
		}
	}
}
