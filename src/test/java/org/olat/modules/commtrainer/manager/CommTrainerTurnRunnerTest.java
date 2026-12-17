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

import static org.assertj.core.api.Assertions.assertThat;
import static org.olat.modules.commtrainer.model.CommTrainerSpeaker.FACILITATOR;
import static org.olat.modules.commtrainer.model.CommTrainerSpeaker.LEARNER;
import static org.olat.modules.commtrainer.model.CommTrainerSpeaker.SIMULATED_PERSON;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.olat.core.commons.services.ai.conversation.manager.ConversationAiClient;
import org.olat.core.commons.services.ai.conversation.manager.ConversationAiClient.Permit;
import org.olat.core.commons.services.ai.conversation.manager.ConversationAiException;
import org.olat.core.commons.services.ai.model.AiUsageContext;
import org.olat.modules.commtrainer.model.CommTrainerEndReason;
import org.olat.modules.commtrainer.model.CommTrainerErrors;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation;
import org.olat.modules.commtrainer.model.CommTrainerPhase;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerSession;
import org.olat.modules.commtrainer.model.CommTrainerTurn;
import org.olat.modules.commtrainer.model.FacilitatorVerdict;
import org.olat.modules.commtrainer.model.FacilitatorVerdict.Reason;
import org.olat.modules.commtrainer.model.FacilitatorVerdict.Verdict;

/**
 * The runner with a scripted AI service. The executor of the engine is
 * replaced by one daemon thread per task, the grace period for the
 * Facilitator verdict is 1 second. The permits of a turn come from a real
 * limiter of the engine.
 *
 * Initial date: 2026-11-19<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerTurnRunnerTest {

	private CommTrainerScenario scenario;
	private FakeAiService fake;
	private TestRunner runner;
	private AiUsageContext ctx;
	private final AtomicBoolean lockHeldInListener = new AtomicBoolean();

	@Before
	public void setUp() {
		scenario = CommTrainerTestScenarios.activeListening();
		assertThat(scenario.frame().maxLearnerTurns()).isEqualTo(6);
		fake = new FakeAiService();
		runner = new TestRunner();
		ctx = AiUsageContext.builder().usageContextType(CommTrainerTurnCalls.USAGE_CONTEXT_TYPE)
				.usageContextId("test-session").build();
	}

	@After
	public void noExceptionLeavesAPoolThread() throws InterruptedException {
		if (fake.verdictGate != null) {
			fake.verdictGate.countDown();
		}
		fake.releaseAllScripts();
		runner.joinAll();
		fake.limiter.destroy();
		assertThat(runner.uncaught).isEmpty();
	}

	@Test
	public void submitTurn_appliesReplyAndVerdict_firesChange() throws Exception {
		ConversationRuntime session = ConversationRuntime.start(scenario, 1);
		CountDownLatch changed = new CountDownLatch(1);
		session.setChangeListener(changed::countDown);
		fake.reply = "Aha.";
		fake.verdict = hint(Reason.LOST);

		assertThat(session.addLearnerTurn("Ich weiss nicht weiter.")).isTrue();
		runner.submitTurn(session, fake, ctx);

		assertThat(changed.await(5, TimeUnit.SECONDS)).isTrue();
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.CONVERSATION);
		assertThat(session.getTurns()).extracting(CommTrainerTurn::speaker)
			.containsExactly(SIMULATED_PERSON, LEARNER, SIMULATED_PERSON, FACILITATOR);
		assertThat(session.getTurns().get(2).text()).isEqualTo("Aha.");
		assertThat(fake.lastReplyFlag).isFalse();
		assertThat(fake.replyCalls.get()).isEqualTo(1);
		assertThat(fake.verdictCalls.get()).isEqualTo(1);
		assertThat(fake.evaluateCalls.get()).isZero();
		assertThat(fake.ctxSeen).isSameAs(ctx);
		// commit after the reply call
		assertThat(runner.commitCalls.get()).isEqualTo(1);
	}

	@Test
	public void submitTurn_verdictWithinGrace_isApplied() throws Exception {
		runner.graceSeconds = 10;
		ConversationRuntime session = ConversationRuntime.start(scenario, 1);
		AtomicInteger changes = new AtomicInteger();
		CountDownLatch changed = new CountDownLatch(1);
		session.setChangeListener(() -> {
			changes.incrementAndGet();
			changed.countDown();
		});
		fake.reply = "Aha.";
		fake.verdict = hint(Reason.LOST);
		fake.verdictGate = new CountDownLatch(1);

		session.addLearnerTurn("Ich weiss nicht weiter.");
		runner.submitTurn(session, fake, ctx);

		// the reply is ready, the reply task waits for the verdict
		assertThat(fake.replyReturned.await(5, TimeUnit.SECONDS)).isTrue();
		assertThat(changed.await(300, TimeUnit.MILLISECONDS)).isFalse();
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.WAITING);

		fake.verdictGate.countDown();
		assertThat(changed.await(5, TimeUnit.SECONDS)).isTrue();
		runner.joinAll();
		assertThat(changes.get()).isEqualTo(1);
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.CONVERSATION);
		assertThat(session.getTurns()).extracting(CommTrainerTurn::speaker)
			.containsExactly(SIMULATED_PERSON, LEARNER, SIMULATED_PERSON, FACILITATOR);
	}

	@Test
	public void submitTurn_simulatedPersonFails_phaseTurnFailed() throws Exception {
		ConversationRuntime session = ConversationRuntime.start(scenario, 1);
		AtomicInteger changes = listen(session);
		fake.replyFailure = new ConversationAiException("provider down");
		// a successful abort verdict is dropped with the failed reply
		fake.verdict = abort();

		session.addLearnerTurn("Guten Tag.");
		runner.submitTurn(session, fake, ctx);
		runner.joinAll();

		assertThat(fake.verdictReturned.get()).isTrue();
		assertThat(changes.get()).isEqualTo(1);
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.TURN_FAILED);
		assertThat(session.snapshot().errorKey()).isEqualTo(CommTrainerErrors.TURN_FAILED)
			.isEqualTo("error.turn.failed");
		assertThat(session.snapshot().endReason()).isNull();
		assertThat(session.getTurns()).extracting(CommTrainerTurn::speaker).containsExactly(SIMULATED_PERSON, LEARNER);
		assertThat(fake.evaluateCalls.get()).isZero();
		assertThat(runner.commitCalls.get()).isZero();
	}

	@Test
	public void submitTurn_simulatedPersonThrowsRuntimeException_phaseTurnFailed() throws Exception {
		ConversationRuntime session = ConversationRuntime.start(scenario, 1);
		AtomicInteger changes = listen(session);
		fake.replyFailure = new IllegalStateException("bug");

		session.addLearnerTurn("Guten Tag.");
		runner.submitTurn(session, fake, ctx);
		runner.joinAll();

		assertThat(changes.get()).isEqualTo(1);
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.TURN_FAILED);
		assertThat(session.snapshot().errorKey()).isEqualTo("error.turn.failed");
	}

	@Test
	public void submitTurn_simulatedPersonThrowsError_phaseTurnFailed() throws Exception {
		ConversationRuntime session = ConversationRuntime.start(scenario, 1);
		AtomicInteger changes = listen(session);
		fake.replyFailure = new Error("test error");

		session.addLearnerTurn("Guten Tag.");
		runner.submitTurn(session, fake, ctx);
		runner.joinAll();

		assertThat(changes.get()).isEqualTo(1);
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.TURN_FAILED);
		assertThat(session.snapshot().errorKey()).isEqualTo("error.turn.failed");
		// the Learner can act: retry is allowed
		assertThat(session.retryLastTurn()).isTrue();
	}

	/**
	 * A spoken turn that the monitor judges as not understood: the turn and
	 * the reply that asks back stay in the chat, marked, the Learner keeps
	 * the turn, and the next calls never see the two turns.
	 */
	@Test
	public void submitTurn_unintelligibleSpokenTurn_doesNotCount() throws Exception {
		ConversationRuntime session = ConversationRuntime.start(scenario, 1);
		fake.reply = "Wie bitte?";
		fake.verdict = unintelligible();
		assertThat(session.addSpokenLearnerTurn("Hm, hrm, das.", true)).isTrue();
		submitAndWait(session);

		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.CONVERSATION);
		assertThat(session.getLearnerTurnCount()).isZero();
		assertThat(session.getTurns()).extracting(CommTrainerTurn::speaker)
			.containsExactly(SIMULATED_PERSON, LEARNER, SIMULATED_PERSON);
		assertThat(session.getTurns()).extracting(CommTrainerTurn::isUncounted)
			.containsExactly(false, true, true);
		assertThat(session.getTurns().get(2).text()).isEqualTo("Wie bitte?");

		fake.reply = "Danke.";
		fake.verdict = cont();
		assertThat(session.addLearnerTurn("Das tut mir leid.")).isTrue();
		submitAndWait(session);

		assertThat(session.getLearnerTurnCount()).isEqualTo(1);
		assertThat(fake.turnsSeenByReply).extracting(CommTrainerTurn::text)
			.containsExactly(scenario.simulatedPerson().openingLine(), "Das tut mir leid.");
		assertThat(fake.turnsSeenByVerdict).isEqualTo(fake.turnsSeenByReply);
		assertThat(session.getModelTurns()).extracting(CommTrainerTurn::text)
			.containsExactly(scenario.simulatedPerson().openingLine(), "Das tut mir leid.", "Danke.");
	}

	/**
	 * A typed turn is never a recognition error: the verdict is CONTINUE and
	 * the turn counts.
	 */
	@Test
	public void submitTurn_unintelligibleTypedTurn_counts() throws Exception {
		ConversationRuntime session = ConversationRuntime.start(scenario, 1);
		fake.reply = "Wie bitte?";
		fake.verdict = unintelligible();
		assertThat(session.addLearnerTurn("asdf jkl")).isTrue();
		submitAndWait(session);

		assertThat(session.getLearnerTurnCount()).isEqualTo(1);
		assertThat(session.getTurns()).extracting(CommTrainerTurn::isUncounted).containsOnly(false);
		assertThat(session.getModelTurns()).hasSize(3);
	}

	/**
	 * The verdict comes after the grace period: the reply is applied with
	 * the fallback verdict and the turn counts. The late verdict is dropped
	 * as a late hint is.
	 */
	@Test
	public void submitTurn_lateUnintelligible_turnCounts() throws Exception {
		ConversationRuntime session = ConversationRuntime.start(scenario, 1);
		fake.reply = "Wie bitte?";
		fake.verdict = unintelligible();
		fake.verdictGate = new CountDownLatch(1);
		assertThat(session.addSpokenLearnerTurn("Hm, hrm.", true)).isTrue();
		CountDownLatch changed = new CountDownLatch(1);
		session.setChangeListener(changed::countDown);
		runner.submitTurn(session, fake, ctx);
		assertThat(changed.await(5, TimeUnit.SECONDS)).isTrue();
		assertThat(session.getLearnerTurnCount()).isEqualTo(1);

		fake.verdictGate.countDown();
		runner.joinAll();
		fake.verdictGate = null;
		fake.verdict = cont();
		fake.reply = "Gut.";
		assertThat(session.addLearnerTurn("Erz\u00E4hlen Sie.")).isTrue();
		submitAndWait(session);

		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.CONVERSATION);
		assertThat(session.getLearnerTurnCount()).isEqualTo(2);
		assertThat(session.getTurns()).extracting(CommTrainerTurn::isUncounted).containsOnly(false);
	}

	@Test
	public void submitTurn_slowFacilitator_usesFallbackAfterGrace() throws Exception {
		ConversationRuntime session = ConversationRuntime.start(scenario, 1);
		AtomicInteger changes = new AtomicInteger();
		CountDownLatch changed = new CountDownLatch(1);
		session.setChangeListener(() -> {
			changes.incrementAndGet();
			changed.countDown();
		});
		fake.reply = "Aha.";
		// the verdict call hangs until the test releases it, like a call that
		// waits for its own timeout; the late verdict is an abort
		fake.verdict = abort();
		fake.verdictGate = new CountDownLatch(1);

		session.addLearnerTurn("Guten Tag.");
		long start = System.nanoTime();
		runner.submitTurn(session, fake, ctx);

		assertThat(changed.await(5, TimeUnit.SECONDS)).isTrue();
		long elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
		// the verdict is still blocked: the reply came with the fallback after the grace period
		assertThat(elapsedMillis).isGreaterThanOrEqualTo(900);
		assertThat(fake.verdictReturned.get()).isFalse();
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.CONVERSATION);
		assertThat(session.getTurns()).extracting(CommTrainerTurn::speaker)
			.containsExactly(SIMULATED_PERSON, LEARNER, SIMULATED_PERSON);

		// the late verdict arrives and waits for the next Learner turn without touching the session
		fake.verdictGate.countDown();
		runner.joinAll();
		assertThat(fake.verdictReturned.get()).isTrue();
		assertThat(changes.get()).isEqualTo(1);
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.CONVERSATION);
		assertThat(session.snapshot().endReason()).isNull();
		assertThat(session.getTurns()).extracting(CommTrainerTurn::speaker)
			.containsExactly(SIMULATED_PERSON, LEARNER, SIMULATED_PERSON);
	}

	@Test
	public void submitTurn_lateAbort_endsConversationAtNextTurn() throws Exception {
		ConversationRuntime session = ConversationRuntime.start(scenario, 1);
		Semaphore changes = listenWithPermits(session);
		VerdictScript late = lateVerdictAtThirdTurn(session, changes, abort());
		late.release();
		// the verdict task of turn 3 has completed its future
		runner.joinAll();
		fake.reply = "Antwort 4";
		fake.evaluation = Optional.of(evaluation());

		session.addLearnerTurn("Vier");
		runner.submitTurn(session, fake, ctx);
		runner.joinAll();

		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.DONE);
		assertThat(session.snapshot().endReason()).isEqualTo(CommTrainerEndReason.ABORT);
		assertThat(session.snapshot().evaluation()).isNotNull();
		assertThat(fake.endReasonSeen).isEqualTo(CommTrainerEndReason.ABORT);
		// the new Learner turn gets no reply and no model call
		assertThat(fake.replyCalls.get()).isEqualTo(1);
		assertThat(fake.verdictCalls.get()).isEqualTo(1);
		assertNewTurnUnansweredThenFacilitator(session, CommTrainerTurn.CATEGORY_ABORT, "Abbruch");
		// one change for the end, one for the evaluation, all outside the session lock
		assertThat(changes.availablePermits()).isEqualTo(2);
		assertThat(lockHeldInListener.get()).isFalse();
	}

	@Test
	public void submitTurn_lateAbortDuringNextReply_hidesReplyAndEnds() throws Exception {
		ConversationRuntime session = ConversationRuntime.start(scenario, 1);
		Semaphore changes = listenWithPermits(session);
		VerdictScript late = lateVerdictAtThirdTurn(session, changes, abort());
		runner.graceSeconds = 10;
		VerdictScript fourth = VerdictScript.gated(cont());
		fake.scriptVerdict(4, fourth);
		fake.reply = "Antwort 4";
		fake.evaluation = Optional.of(evaluation());

		// the late verdict is still open: the turn starts its model calls
		session.addLearnerTurn("Vier");
		runner.submitTurn(session, fake, ctx);
		// the verdict of turn 3 completes while turn 4 waits for its own verdict
		late.release();
		// thread 0 is the turn task of turn 3, thread 1 its verdict task
		runner.joinThread(1);
		fourth.release();
		runner.joinAll();

		assertThat(fake.replyCalls.get()).isEqualTo(2);
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.DONE);
		assertThat(session.snapshot().endReason()).isEqualTo(CommTrainerEndReason.ABORT);
		assertThat(session.getTurns()).extracting(CommTrainerTurn::text).doesNotContain("Antwort 4");
		assertNewTurnUnansweredThenFacilitator(session, CommTrainerTurn.CATEGORY_ABORT, "Abbruch");
		assertThat(fake.evaluateCalls.get()).isEqualTo(1);
		assertThat(changes.availablePermits()).isEqualTo(2);
		assertThat(lockHeldInListener.get()).isFalse();
	}

	@Test
	public void submitTurn_lateGoal_endsConversationAtNextTurn() throws Exception {
		ConversationRuntime session = ConversationRuntime.start(scenario, 1);
		Semaphore changes = listenWithPermits(session);
		VerdictScript late = lateVerdictAtThirdTurn(session, changes, goal());
		late.release();
		runner.joinAll();
		fake.evaluation = Optional.of(evaluation());

		session.addLearnerTurn("Vier");
		runner.submitTurn(session, fake, ctx);
		runner.joinAll();

		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.DONE);
		assertThat(session.snapshot().endReason()).isEqualTo(CommTrainerEndReason.GOAL);
		assertThat(fake.endReasonSeen).isEqualTo(CommTrainerEndReason.GOAL);
		assertThat(fake.replyCalls.get()).isEqualTo(1);
		assertNewTurnUnansweredThenFacilitator(session, CommTrainerTurn.CATEGORY_GOAL, "");
	}

	@Test
	public void submitTurn_lateHint_isIgnored() throws Exception {
		// level 3 would show the hint in time
		ConversationRuntime session = ConversationRuntime.start(scenario, 3);
		Semaphore changes = listenWithPermits(session);
		VerdictScript late = lateVerdictAtThirdTurn(session, changes, hint(Reason.LOST));
		late.release();
		runner.joinAll();

		assertNextTurnAnsweredWithoutFacilitator(session);
	}

	@Test
	public void submitTurn_lateFrameBreakAbort_isDroppedNotLateHint() throws Exception {
		ConversationRuntime session = ConversationRuntime.start(scenario, 3);
		Semaphore changes = listenWithPermits(session);
		VerdictScript late = lateVerdictAtThirdTurn(session, changes, new FacilitatorVerdict(Verdict.ABORT,
				Reason.FRAME_BREAK, "", "Das Gespr\u00E4ch wird beendet.", "Hinweis"));
		late.release();
		runner.joinAll();

		assertNextTurnAnsweredWithoutFacilitator(session);
	}

	@Test
	public void submitTurn_lateAbortOfEndedSession_isIgnoredAndNewSessionUnaffected() throws Exception {
		ConversationRuntime session = ConversationRuntime.start(scenario, 1);
		Semaphore changes = listenWithPermits(session);
		VerdictScript late = lateVerdictAtThirdTurn(session, changes, abort());
		fake.evaluation = Optional.of(evaluation());
		assertThat(session.endByLearner()).isTrue();
		runner.submitEvaluation(session, fake, ctx);
		late.release();
		runner.joinAll();

		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.DONE);
		assertThat(session.snapshot().endReason()).isEqualTo(CommTrainerEndReason.LEARNER);
		assertThat(session.snapshot().evaluation()).isNotNull();
		assertThat(session.getTurns()).extracting(CommTrainerTurn::speaker).doesNotContain(FACILITATOR);

		// the restarted conversation is a new session without the late verdict
		ConversationRuntime restarted = ConversationRuntime.start(scenario, 1);
		play(restarted, 2);
		fake.reply = "Neue Antwort";
		restarted.addLearnerTurn("Drei");
		runner.submitTurn(restarted, fake, ctx);
		runner.joinAll();
		assertThat(restarted.getPhase()).isEqualTo(CommTrainerPhase.CONVERSATION);
		assertThat(restarted.snapshot().endReason()).isNull();
		assertThat(restarted.getTurns().get(restarted.getTurns().size() - 1).text()).isEqualTo("Neue Antwort");
	}

	@Test
	public void submitTurn_retryOfFailedTurn_noStaleVerdict() throws Exception {
		ConversationRuntime session = ConversationRuntime.start(scenario, 1);
		Semaphore changes = listenWithPermits(session);
		play(session, 2);
		// the first attempt: the reply fails, the abort verdict of this attempt comes late
		VerdictScript firstAttempt = VerdictScript.gated(abort());
		fake.scriptVerdict(3, firstAttempt);
		fake.scriptVerdict(3, VerdictScript.inTime(cont()));
		fake.replyFailure = new ConversationAiException("provider down");

		session.addLearnerTurn("Drei");
		runner.submitTurn(session, fake, ctx);
		assertThat(changes.tryAcquire(5, TimeUnit.SECONDS)).isTrue();
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.TURN_FAILED);
		firstAttempt.release();
		runner.joinAll();
		assertThat(firstAttempt.awaitReturn()).isTrue();

		// the retry has its own verdict, the abort of the failed attempt never acts
		fake.replyFailure = null;
		fake.reply = "Antwort 3";
		assertThat(session.retryLastTurn()).isTrue();
		runner.submitTurn(session, fake, ctx);
		runner.joinAll();
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.CONVERSATION);

		fake.reply = "Antwort 4";
		session.addLearnerTurn("Vier");
		runner.submitTurn(session, fake, ctx);
		runner.joinAll();

		assertThat(fake.verdictCalls.get()).isEqualTo(3);
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.CONVERSATION);
		assertThat(session.snapshot().endReason()).isNull();
		assertThat(session.getTurns()).extracting(CommTrainerTurn::text).contains("Antwort 3", "Antwort 4");
		assertThat(session.getTurns()).extracting(CommTrainerTurn::speaker).doesNotContain(FACILITATOR);
	}

	/**
	 * Plays two Learner turns in the calling thread, then Learner turn 3
	 * through the runner: the reply comes with the fallback verdict after the
	 * grace period, the scripted verdict of turn 3 stays blocked until the
	 * test releases it.
	 */
	private VerdictScript lateVerdictAtThirdTurn(ConversationRuntime session, Semaphore changes,
			FacilitatorVerdict lateVerdict) throws InterruptedException {
		play(session, 2);
		VerdictScript late = VerdictScript.gated(lateVerdict);
		fake.scriptVerdict(3, late);
		fake.reply = "Antwort 3";

		session.addLearnerTurn("Drei");
		runner.submitTurn(session, fake, ctx);

		assertThat(changes.tryAcquire(5, TimeUnit.SECONDS)).isTrue();
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.CONVERSATION);
		List<CommTrainerTurn> turns = session.getTurns();
		assertThat(turns.get(turns.size() - 1).text()).isEqualTo("Antwort 3");
		assertThat(turns).extracting(CommTrainerTurn::speaker).doesNotContain(FACILITATOR);
		return late;
	}

	private void assertNewTurnUnansweredThenFacilitator(ConversationRuntime session, String category, String text) {
		List<CommTrainerTurn> turns = session.getTurns();
		CommTrainerTurn learner = turns.get(turns.size() - 2);
		CommTrainerTurn facilitator = turns.get(turns.size() - 1);
		assertThat(learner.speaker()).isEqualTo(LEARNER);
		assertThat(learner.text()).isEqualTo("Vier");
		assertThat(facilitator.speaker()).isEqualTo(FACILITATOR);
		assertThat(facilitator.category()).isEqualTo(category);
		assertThat(facilitator.text()).isEqualTo(text);
	}

	private void assertNextTurnAnsweredWithoutFacilitator(ConversationRuntime session) throws InterruptedException {
		fake.reply = "Antwort 4";
		session.addLearnerTurn("Vier");
		runner.submitTurn(session, fake, ctx);
		runner.joinAll();

		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.CONVERSATION);
		assertThat(session.snapshot().endReason()).isNull();
		assertThat(fake.replyCalls.get()).isEqualTo(2);
		List<CommTrainerTurn> turns = session.getTurns();
		assertThat(turns.get(turns.size() - 1).text()).isEqualTo("Antwort 4");
		assertThat(turns).extracting(CommTrainerTurn::speaker).doesNotContain(FACILITATOR);
	}

	private Semaphore listenWithPermits(ConversationRuntime session) {
		Semaphore changes = new Semaphore(0);
		session.setChangeListener(() -> {
			if (Thread.holdsLock(session)) {
				lockHeldInListener.set(true);
			}
			changes.release();
		});
		return changes;
	}

	@Test
	public void submitTurn_abortVerdict_runsEvaluation() throws Exception {
		ConversationRuntime session = ConversationRuntime.start(scenario, 1);
		play(session, 2);
		AtomicInteger changes = listen(session);
		fake.reply = "Das ist eine Frechheit.";
		fake.verdict = abort();
		fake.evaluation = Optional.of(evaluation());

		session.addLearnerTurn("Dritte Runde.");
		runner.submitTurn(session, fake, ctx);
		runner.joinAll();

		assertThat(changes.get()).isEqualTo(2);
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.DONE);
		assertThat(session.snapshot().endReason()).isEqualTo(CommTrainerEndReason.ABORT);
		assertThat(session.snapshot().evaluation()).isSameAs(fake.evaluation.get());
		assertThat(fake.endReasonSeen).isEqualTo(CommTrainerEndReason.ABORT);
		assertThat(fake.evaluateCalls.get()).isEqualTo(1);
	}

	/**
	 * QA finding (third run): the closing block must reach the model for the
	 * last reply at the turn limit of an e-mail scenario (3 e-mails), not
	 * before.
	 */
	@Test
	public void submitTurn_email_thirdEmail_passesLastReplyOnlyThen() throws Exception {
		CommTrainerScenario email = CommTrainerTestScenarios.fiveSentenceArgumentation();
		assertThat(email.frame().maxLearnerTurns()).isEqualTo(3);
		ConversationRuntime session = ConversationRuntime.start(email, 1);
		fake.verdict = cont();
		fake.evaluation = Optional.of(evaluation());
		for (int i = 1; i <= 3; i++) {
			fake.reply = "Antwort " + i;
			assertThat(session.addLearnerTurn("", "E-Mail " + i)).isTrue();
			runner.submitTurn(session, fake, ctx);
			runner.joinAll();
			assertThat(fake.lastReplyFlag).as("e-mail " + i).isEqualTo(i == 3);
		}
		assertThat(session.snapshot().endReason()).isEqualTo(CommTrainerEndReason.MAX_TURNS);
	}

	/**
	 * E-mail: the monitor runs after the reply, in the turn task, with the
	 * second permit, and sees the reply as the last turn with the subject
	 * that the session gives it. No extra call, no verdict task.
	 */
	@Test
	public void submitTurn_email_verdictAfterReplySeesTheReply() throws Exception {
		ConversationRuntime session = ConversationRuntime.start(emailScenario(), 1);
		AtomicInteger changes = listen(session);
		fake.reply = "Guten Tag\n\nDanke f\u00FCr den Vorschlag.\n\nNicola Graf";
		fake.verdict = cont();

		assertThat(session.addLearnerTurn("Pilot Fokuszeit", "Guten Tag\n\nMein Vorschlag.")).isTrue();
		runner.submitTurn(session, fake, ctx);
		runner.joinAll();

		assertThat(changes.get()).isEqualTo(1);
		assertThat(fake.replyCalls.get()).isEqualTo(1);
		assertThat(fake.verdictCalls.get()).isEqualTo(1);
		assertThat(fake.replyCallsAtVerdict).isEqualTo(1);
		assertThat(runner.executeCalls.get()).isEqualTo(1);
		assertThat(fake.threadsSeen).hasSize(2).containsOnly(fake.threadsSeen.get(0));
		CommTrainerTurn stored = session.getTurns().get(2);
		CommTrainerTurn seen = fake.turnsSeenByVerdict.get(fake.turnsSeenByVerdict.size() - 1);
		assertThat(seen.speaker()).isEqualTo(SIMULATED_PERSON);
		assertThat(seen.number()).isEqualTo(stored.number()).isEqualTo(3);
		assertThat(seen.text()).isEqualTo(stored.text()).isEqualTo(fake.reply);
		assertThat(seen.subject()).isEqualTo(stored.subject()).isEqualTo("Re: Pilot Fokuszeit");
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.CONVERSATION);
		assertPermitsFree();
	}

	/**
	 * Browser check 10 (1.12.2026): the commitment that reaches the goal is
	 * in the reply to the last e-mail. The monitor sees it, the exchange ends
	 * with the goal and the evaluation gets the goal as end reason.
	 */
	@Test
	public void submitTurn_email_goalInTheLastReply_endsWithGoal() throws Exception {
		ConversationRuntime session = ConversationRuntime.start(emailScenario(), 1);
		fake.verdictOfTurns = turns -> turns.get(turns.size() - 1).text().contains("einverstanden") ? goal() : cont();
		fake.evaluation = Optional.of(evaluation());
		for (int i = 1; i <= 3; i++) {
			fake.reply = i < 3 ? "Antwort " + i : "Guten Tag\n\nIch bin mit dem Pilot einverstanden.\n\nNicola Graf";
			assertThat(session.addLearnerTurn("", "E-Mail " + i)).isTrue();
			runner.submitTurn(session, fake, ctx);
			runner.joinAll();
		}

		assertThat(session.snapshot().endReason()).isEqualTo(CommTrainerEndReason.GOAL);
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.DONE);
		assertThat(fake.endReasonSeen).isEqualTo(CommTrainerEndReason.GOAL);
		assertThat(fake.evaluateCalls.get()).isEqualTo(1);
		assertThat(session.getTurns()).extracting(CommTrainerTurn::speaker)
			.endsWith(LEARNER, SIMULATED_PERSON, FACILITATOR);
		assertThat(session.getTurns().get(session.getTurns().size() - 2).text()).contains("einverstanden");
		assertPermitsFree();
	}

	/**
	 * Decision of 10.12.2026: a goal ends an e-mail exchange from the second
	 * Learner e-mail on, not on the first one.
	 */
	@Test
	public void submitTurn_email_goalEndsFromTheSecondEmail() throws Exception {
		ConversationRuntime session = ConversationRuntime.start(emailScenario(), 1);
		fake.verdict = goal();
		fake.evaluation = Optional.of(evaluation());

		fake.reply = "Antwort 1";
		assertThat(session.addLearnerTurn("", "E-Mail 1")).isTrue();
		runner.submitTurn(session, fake, ctx);
		runner.joinAll();
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.CONVERSATION);
		assertThat(fake.lastReplyFlag).isFalse();

		fake.reply = "Antwort 2";
		assertThat(session.addLearnerTurn("", "E-Mail 2")).isTrue();
		runner.submitTurn(session, fake, ctx);
		runner.joinAll();
		assertThat(fake.lastReplyFlag).isFalse();
		assertThat(session.snapshot().endReason()).isEqualTo(CommTrainerEndReason.GOAL);
		assertThat(session.snapshot().learnerTurnCount()).isEqualTo(2);
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.DONE);
		assertThat(fake.endReasonSeen).isEqualTo(CommTrainerEndReason.GOAL);
		assertThat(session.getTurns()).extracting(CommTrainerTurn::speaker)
			.endsWith(LEARNER, SIMULATED_PERSON, FACILITATOR);
		assertPermitsFree();
	}

	/**
	 * E-mail: an abort on the Learner e-mail hides the reply, as in the
	 * chat.
	 */
	@Test
	public void submitTurn_email_abortHidesTheReply() throws Exception {
		ConversationRuntime session = ConversationRuntime.start(emailScenario(), 1);
		fake.reply = "Das ist eine Frechheit.";
		fake.verdict = abort();

		session.addLearnerTurn("", "Beleidigung");
		runner.submitTurn(session, fake, ctx);
		runner.joinAll();

		assertThat(session.snapshot().endReason()).isEqualTo(CommTrainerEndReason.ABORT);
		assertThat(session.getTurns()).extracting(CommTrainerTurn::speaker)
			.containsExactly(SIMULATED_PERSON, LEARNER, FACILITATOR);
		assertThat(session.getTurns()).extracting(CommTrainerTurn::text).doesNotContain("Das ist eine Frechheit.");
	}

	/**
	 * E-mail: the turn waits for the verdict longer than the grace period of
	 * the chat. The verdict acts on its own turn, there is no late verdict.
	 */
	@Test
	public void submitTurn_email_slowVerdictActsOnItsOwnTurn() throws Exception {
		ConversationRuntime session = ConversationRuntime.start(emailScenario(), 1);
		fake.verdict = hint(Reason.LOST);
		CountDownLatch gate = new CountDownLatch(1);
		fake.verdictGate = gate;
		Thread opener = new Thread(() -> {
			try {
				Thread.sleep(1500);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			gate.countDown();
		});
		opener.start();

		session.addLearnerTurn("", "Ich weiss nicht weiter.");
		runner.submitTurn(session, fake, ctx);
		runner.joinAll();
		opener.join();

		assertThat(session.getTurns()).extracting(CommTrainerTurn::speaker)
			.containsExactly(SIMULATED_PERSON, LEARNER, SIMULATED_PERSON, FACILITATOR);
		assertThat(session.getTurns().get(3).category()).isEqualTo(CommTrainerTurn.CATEGORY_HINT);
		assertThat(session.applyLateEndVerdict()).isFalse();
	}

	/**
	 * E-mail: a failed reply releases both permits of the turn, the monitor
	 * does not run.
	 */
	@Test
	public void submitTurn_email_replyFails_releasesBothPermits() throws Exception {
		ConversationRuntime session = ConversationRuntime.start(emailScenario(), 1);
		fake.replyFailure = new ConversationAiException("provider down");

		session.addLearnerTurn("", "Guten Tag");
		runner.submitTurn(session, fake, ctx);
		runner.joinAll();

		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.TURN_FAILED);
		assertThat(fake.verdictCalls.get()).isZero();
		assertPermitsFree();
	}

	/**
	 * All 16 permits of the limiter of the fake are free again.
	 */
	private void assertPermitsFree() {
		List<Permit> all = fake.limiter.acquire("test", 16, false, Duration.ofSeconds(1), null);
		assertThat(all).hasSize(16);
		all.forEach(Permit::release);
	}

	private static CommTrainerScenario emailScenario() {
		CommTrainerScenario email = CommTrainerTestScenarios.fiveSentenceArgumentation();
		assertThat(email.isEmailMedium()).isTrue();
		assertThat(email.frame().maxLearnerTurns()).isEqualTo(3);
		return email;
	}

	@Test
	public void submitTurn_sixthTurn_passesLastReplyAndRunsEvaluation() throws Exception {
		ConversationRuntime session = ConversationRuntime.start(scenario, 1);
		play(session, 5);
		AtomicInteger changes = listen(session);
		fake.reply = "Danke, auf Wiedersehen.";
		fake.verdict = cont();
		fake.evaluation = Optional.of(evaluation());

		session.addLearnerTurn("Sechste Runde.");
		runner.submitTurn(session, fake, ctx);
		runner.joinAll();

		assertThat(fake.lastReplyFlag).isTrue();
		assertThat(changes.get()).isEqualTo(2);
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.DONE);
		assertThat(session.snapshot().endReason()).isEqualTo(CommTrainerEndReason.MAX_TURNS);
		assertThat(session.snapshot().evaluation()).isNotNull();
		assertThat(fake.endReasonSeen).isEqualTo(CommTrainerEndReason.MAX_TURNS);
		// the evaluation sees the last reply
		assertThat(fake.turnsSeenByEvaluation).extracting(CommTrainerTurn::text).contains("Danke, auf Wiedersehen.");
		// commit after the reply call and before the evaluation call
		assertThat(runner.commitCalls.get()).isEqualTo(2);
	}

	@Test
	public void submitTurn_verdictThrows_treatedAsFallback() throws Exception {
		// a long grace period: the test shows that the wait does not use it
		runner.graceSeconds = 30;
		ConversationRuntime session = ConversationRuntime.start(scenario, 1);
		AtomicInteger changes = listen(session);
		fake.reply = "Aha.";
		fake.verdictFailure = new IllegalStateException("bug");

		session.addLearnerTurn("Guten Tag.");
		long start = System.nanoTime();
		runner.submitTurn(session, fake, ctx);
		runner.joinAll();

		// a failed verdict completes the wait at once, far below the grace period
		assertThat(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)).isLessThan(10000);
		assertThat(fake.verdictCalls.get()).isEqualTo(1);
		assertThat(changes.get()).isEqualTo(1);
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.CONVERSATION);
		assertThat(session.getTurns()).extracting(CommTrainerTurn::speaker)
			.containsExactly(SIMULATED_PERSON, LEARNER, SIMULATED_PERSON);
	}

	@Test
	public void submitTurn_verdictThrowsError_treatedAsFallback() throws Exception {
		ConversationRuntime session = ConversationRuntime.start(scenario, 1);
		AtomicInteger changes = listen(session);
		fake.reply = "Aha.";
		fake.verdictFailure = new Error("test error");

		session.addLearnerTurn("Guten Tag.");
		runner.submitTurn(session, fake, ctx);
		runner.joinAll();

		assertThat(changes.get()).isEqualTo(1);
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.CONVERSATION);
		assertThat(session.getTurns()).extracting(CommTrainerTurn::speaker)
			.containsExactly(SIMULATED_PERSON, LEARNER, SIMULATED_PERSON);
	}

	@Test
	public void submitTurn_verdictTaskRejected_replyWithFallbackVerdict() throws Exception {
		// a long grace period: the rejected verdict does not make the reply wait
		runner.graceSeconds = 30;
		ConversationRuntime session = ConversationRuntime.start(scenario, 1);
		AtomicInteger changes = listen(session);
		fake.reply = "Aha.";
		// the turn task is the first task, its verdict task the second
		runner.rejectCall = 2;

		session.addLearnerTurn("Guten Tag.");
		long start = System.nanoTime();
		runner.submitTurn(session, fake, ctx);
		runner.joinAll();

		assertThat(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)).isLessThan(10000);
		assertThat(changes.get()).isEqualTo(1);
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.CONVERSATION);
		assertThat(session.snapshot().errorKey()).isNull();
		assertThat(fake.replyCalls.get()).isEqualTo(1);
		assertThat(fake.verdictCalls.get()).isZero();
		assertThat(session.getTurns()).extracting(CommTrainerTurn::speaker)
			.containsExactly(SIMULATED_PERSON, LEARNER, SIMULATED_PERSON);
	}

	@Test
	public void submitTurn_turnTaskRejected_turnFailed() throws Exception {
		ConversationRuntime session = ConversationRuntime.start(scenario, 1);
		AtomicInteger changes = listen(session);
		fake.verdict = abort();
		runner.rejectCall = 1;

		session.addLearnerTurn("Guten Tag.");
		runner.submitTurn(session, fake, ctx);
		runner.joinAll();

		assertThat(changes.get()).isEqualTo(1);
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.TURN_FAILED);
		assertThat(session.snapshot().errorKey()).isEqualTo("error.turn.failed");
		assertThat(fake.replyCalls.get()).isZero();
		assertThat(fake.verdictCalls.get()).isZero();
		assertThat(session.getTurns()).extracting(CommTrainerTurn::speaker).containsExactly(SIMULATED_PERSON, LEARNER);
	}

	@Test
	public void endDuringReplyStartsOneEvaluation() throws Exception {
		// a second tab ends the conversation right after the reply was applied
		// and before the turn task looks at the phase
		AtomicBoolean secondTab = new AtomicBoolean();
		ConversationRuntime session = new ConversationRuntime(new CommTrainerSession(scenario, 1)) {
			@Override
			public synchronized boolean applyTurnResult(String reply, FacilitatorVerdict verdict,
					Future<FacilitatorVerdict> pendingVerdict) {
				boolean ended = super.applyTurnResult(reply, verdict, pendingVerdict);
				if (secondTab.get() && endByLearner()) {
					runner.submitEvaluation(this, fake, ctx);
				}
				return ended;
			}
		};
		play(session, 2);
		secondTab.set(true);
		fake.reply = "Antwort 3";
		fake.verdict = cont();
		fake.evaluation = Optional.of(evaluation());

		session.addLearnerTurn("Drei");
		runner.submitTurn(session, fake, ctx);
		runner.joinAll();

		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.DONE);
		assertThat(session.snapshot().endReason()).isEqualTo(CommTrainerEndReason.LEARNER);
		assertThat(fake.evaluateCalls.get()).isEqualTo(1);
	}

	@Test
	public void busyTurnShowsBusyKey() throws Exception {
		ConversationRuntime session = ConversationRuntime.start(scenario, 1);
		AtomicInteger changes = listen(session);
		fake.permitsBusy = true;

		session.addLearnerTurn("Guten Tag.");
		runner.submitTurn(session, fake, ctx);
		runner.joinAll();

		assertThat(changes.get()).isEqualTo(1);
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.TURN_FAILED);
		assertThat(session.snapshot().errorKey()).isEqualTo(CommTrainerErrors.BUSY).isEqualTo("error.ai.busy");
		assertThat(fake.replyCalls.get()).isZero();
		assertThat(fake.verdictCalls.get()).isZero();
	}

	@Test
	public void rateLimitOfTheReplyShowsBusyKey() throws Exception {
		ConversationRuntime session = ConversationRuntime.start(scenario, 1);
		AtomicInteger changes = listen(session);
		fake.replyFailure = ConversationAiException.busy("rate limit", null);

		session.addLearnerTurn("Guten Tag.");
		runner.submitTurn(session, fake, ctx);
		runner.joinAll();

		assertThat(changes.get()).isEqualTo(1);
		assertThat(session.snapshot().errorKey()).isEqualTo(CommTrainerErrors.BUSY);
		// both permits are free again
		assertThat(fake.limiter.acquire("test", 16, false, Duration.ofMillis(100), () -> false)).hasSize(16);
	}

	@Test
	public void busyEvaluationShowsBusyKey() throws Exception {
		ConversationRuntime session = endedSession();
		AtomicInteger changes = listen(session);
		fake.evaluateFailure = ConversationAiException.busy("no permit", null);

		runner.submitEvaluation(session, fake, ctx);
		runner.joinAll();

		assertThat(changes.get()).isEqualTo(1);
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.DONE);
		assertThat(session.snapshot().errorKey()).isEqualTo(CommTrainerErrors.BUSY);
		assertThat(session.retryEvaluation()).isTrue();
	}

	@Test
	public void featureOffFailsTurnWithoutCall() throws Exception {
		ConversationRuntime session = ConversationRuntime.start(scenario, 1);
		AtomicInteger changes = listen(session);
		fake.available = false;

		session.addLearnerTurn("Guten Tag.");
		runner.submitTurn(session, fake, ctx);
		runner.joinAll();

		assertThat(changes.get()).isEqualTo(1);
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.TURN_FAILED);
		assertThat(session.snapshot().errorKey()).isEqualTo(CommTrainerErrors.DISABLED).isEqualTo("error.ai.disabled");
		assertThat(fake.replyCalls.get()).isZero();
		assertThat(fake.verdictCalls.get()).isZero();
		assertThat(runner.executeCalls.get()).isZero();

		// the retry of the Learner: same text, still no call
		assertThat(session.retryLastTurn()).isTrue();
		runner.submitTurn(session, fake, ctx);
		assertThat(session.snapshot().errorKey()).isEqualTo(CommTrainerErrors.DISABLED);
		assertThat(runner.executeCalls.get()).isZero();
	}

	@Test
	public void featureOffFailsEvaluationWithoutCall() throws Exception {
		ConversationRuntime session = endedSession();
		AtomicInteger changes = listen(session);
		fake.available = false;

		runner.submitEvaluation(session, fake, ctx);

		assertThat(changes.get()).isEqualTo(1);
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.DONE);
		assertThat(session.snapshot().errorKey()).isEqualTo(CommTrainerErrors.DISABLED);
		assertThat(fake.evaluateCalls.get()).isZero();
		assertThat(runner.executeCalls.get()).isZero();
	}

	@Test
	public void discardedConversationGivesUp() throws Exception {
		ConversationRuntime session = ConversationRuntime.start(scenario, 1);
		// all permits of the provider are taken
		List<Permit> taken = fake.limiter.acquire("test", 16, false, Duration.ofSeconds(1), () -> false);

		session.addLearnerTurn("Guten Tag.");
		runner.submitTurn(session, fake, ctx);
		session.discard();
		long start = System.nanoTime();
		runner.joinAll();

		assertThat(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)).isLessThan(3000L);
		assertThat(fake.replyCalls.get()).isZero();
		assertThat(fake.verdictCalls.get()).isZero();
		taken.forEach(Permit::release);
		// the discarded turn took no permit
		assertThat(fake.limiter.acquire("test", 16, false, Duration.ofMillis(100), () -> false)).hasSize(16);
	}

	@Test
	public void submitTurn_listenerThrowsError_evaluationStillRuns() throws Exception {
		ConversationRuntime session = ConversationRuntime.start(scenario, 1);
		play(session, 2);
		AtomicInteger changes = new AtomicInteger();
		session.setChangeListener(() -> {
			if (changes.incrementAndGet() == 1) {
				throw new Error("listener error");
			}
		});
		fake.reply = "Nein.";
		fake.verdict = abort();
		fake.evaluation = Optional.of(evaluation());

		session.addLearnerTurn("Dritte Runde.");
		runner.submitTurn(session, fake, ctx);
		runner.joinAll();

		assertThat(changes.get()).isEqualTo(2);
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.DONE);
		assertThat(session.snapshot().evaluation()).isNotNull();
	}

	@Test
	public void submitEvaluation_presentResult_appliesEvaluation() throws Exception {
		ConversationRuntime session = endedSession();
		AtomicInteger changes = listen(session);
		fake.evaluation = Optional.of(evaluation());

		runner.submitEvaluation(session, fake, ctx);
		runner.joinAll();

		assertThat(changes.get()).isEqualTo(1);
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.DONE);
		assertThat(session.snapshot().evaluation()).isSameAs(fake.evaluation.get());
		assertThat(session.snapshot().errorKey()).isNull();
		assertThat(fake.endReasonSeen).isEqualTo(CommTrainerEndReason.LEARNER);
		assertThat(fake.ctxSeen).isSameAs(ctx);
	}

	@Test
	public void submitEvaluation_emptyResult_failsEvaluation() throws Exception {
		ConversationRuntime session = endedSession();
		AtomicInteger changes = listen(session);
		fake.evaluation = Optional.empty();

		runner.submitEvaluation(session, fake, ctx);
		runner.joinAll();

		assertEvaluationFailed(session, changes);
	}

	@Test
	public void submitEvaluation_serviceThrowsRuntimeException_failsEvaluation() throws Exception {
		ConversationRuntime session = endedSession();
		AtomicInteger changes = listen(session);
		fake.evaluateFailure = new IllegalStateException("bug");

		runner.submitEvaluation(session, fake, ctx);
		runner.joinAll();

		assertEvaluationFailed(session, changes);
	}

	@Test
	public void submitEvaluation_serviceThrowsError_failsEvaluation() throws Exception {
		ConversationRuntime session = endedSession();
		AtomicInteger changes = listen(session);
		fake.evaluateFailure = new Error("test error");

		runner.submitEvaluation(session, fake, ctx);
		runner.joinAll();

		assertEvaluationFailed(session, changes);
		// the Learner can act: retry is allowed
		assertThat(session.retryEvaluation()).isTrue();
	}

	@Test
	public void submitEvaluation_rejected_failsEvaluation() throws Exception {
		ConversationRuntime session = endedSession();
		AtomicInteger changes = listen(session);
		runner.rejectCall = 1;

		runner.submitEvaluation(session, fake, ctx);
		runner.joinAll();

		assertEvaluationFailed(session, changes);
		assertThat(fake.evaluateCalls.get()).isZero();
	}

	@Test
	public void doesNotUseSharedAiPool() throws Exception {
		ConversationAiClient client = new ConversationAiClient(null, null, 16) {
			@Override
			protected void closeDbSession() {
				// no database in this test
			}
		};
		try {
			CommTrainerTurnRunner realRunner = realRunner(client);
			ConversationRuntime session = ConversationRuntime.start(scenario, 1);
			CountDownLatch changed = new CountDownLatch(1);
			session.setChangeListener(changed::countDown);
			fake.reply = "Aha.";
			fake.verdict = cont();

			session.addLearnerTurn("Guten Tag.");
			realRunner.submitTurn(session, fake, ctx);

			assertThat(changed.await(5, TimeUnit.SECONDS)).isTrue();
			assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.CONVERSATION);
			// reply and verdict ran on the virtual threads of the engine, not on a pool of the task executor
			assertThat(fake.threadsSeen).hasSize(2).allSatisfy(thread -> {
				assertThat(thread.isVirtual()).isTrue();
				assertThat(thread.getName()).startsWith("conversation-ai-call-");
			});
			assertThat(realRunner.facilitatorGraceSeconds()).isEqualTo(CommTrainerTurnRunner.FACILITATOR_GRACE_SECONDS)
				.isEqualTo(5);
		} finally {
			client.destroy();
		}
	}

	@Test
	public void execute_rejectedAfterShutdown_turnFailed() {
		ConversationAiClient client = new ConversationAiClient(null, null, 16);
		client.destroy();
		CommTrainerTurnRunner realRunner = realRunner(client);
		ConversationRuntime session = ConversationRuntime.start(scenario, 1);
		AtomicInteger changes = listen(session);

		session.addLearnerTurn("Guten Tag.");
		realRunner.submitTurn(session, fake, ctx);

		assertThat(changes.get()).isEqualTo(1);
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.TURN_FAILED);
		assertThat(session.snapshot().errorKey()).isEqualTo("error.turn.failed");
		assertThat(fake.replyCalls.get()).isZero();
	}

	/**
	 * @return The runner with the real <code>execute</code>, without the
	 *         database commit
	 */
	private CommTrainerTurnRunner realRunner(ConversationAiClient client) {
		return new CommTrainerTurnRunner(client) {
			@Override
			protected void commitDb() {
				// no database in this test
			}
		};
	}

	private void assertEvaluationFailed(ConversationRuntime session, AtomicInteger changes) {
		assertThat(changes.get()).isEqualTo(1);
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.DONE);
		assertThat(session.snapshot().evaluation()).isNull();
		assertThat(session.snapshot().errorKey()).isEqualTo(CommTrainerErrors.EVALUATION)
			.isEqualTo("evaluation.error");
	}

	/**
	 * @return A session with two Learner turns, ended by the Learner, in the
	 *         phase EVALUATING
	 */
	private ConversationRuntime endedSession() {
		ConversationRuntime session = ConversationRuntime.start(scenario, 1);
		play(session, 2);
		assertThat(session.endByLearner()).isTrue();
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.EVALUATING);
		return session;
	}

	private static AtomicInteger listen(ConversationRuntime session) {
		AtomicInteger changes = new AtomicInteger();
		session.setChangeListener(changes::incrementAndGet);
		return changes;
	}

	/**
	 * Plays the given number of Learner turns in the calling thread, each with
	 * a reply and a CONTINUE verdict.
	 */
	private static void play(ConversationRuntime session, int learnerTurns) {
		for (int i = 0; i < learnerTurns; i++) {
			assertThat(session.addLearnerTurn("Lernende " + i)).isTrue();
			session.applyTurnResult("Antwort " + i, cont());
		}
		assertThat(session.getPhase()).isEqualTo(CommTrainerPhase.CONVERSATION);
	}

	private static FacilitatorVerdict hint(Reason reason) {
		return new FacilitatorVerdict(Verdict.HINT, reason, "K2", "Erkl\u00E4rung", "Hinweis");
	}

	private static FacilitatorVerdict abort() {
		return new FacilitatorVerdict(Verdict.ABORT, Reason.ABORT_CRITERION, "", "Abbruch", "");
	}

	private static FacilitatorVerdict goal() {
		return new FacilitatorVerdict(Verdict.GOAL, Reason.GOAL_REACHED, "", "Ziel erreicht", "");
	}

	private static FacilitatorVerdict cont() {
		return new FacilitatorVerdict(Verdict.CONTINUE, Reason.NONE, "", "", "");
	}

	private static FacilitatorVerdict unintelligible() {
		return new FacilitatorVerdict(Verdict.UNINTELLIGIBLE, Reason.NONE, "", "Nicht verst\u00E4ndlich.", "");
	}

	/**
	 * Submits the last Learner turn and waits until the task has applied it.
	 */
	private void submitAndWait(ConversationRuntime session) throws InterruptedException {
		CountDownLatch changed = new CountDownLatch(1);
		session.setChangeListener(changed::countDown);
		runner.submitTurn(session, fake, ctx);
		assertThat(changed.await(5, TimeUnit.SECONDS)).isTrue();
		runner.joinAll();
	}

	private static CommTrainerEvaluation evaluation() {
		return new CommTrainerEvaluation("", List.of(), "", "");
	}

	/**
	 * Runs each task on a new daemon thread, records exceptions that leave a
	 * task and can reject the n-th call of <code>execute</code>.
	 */
	private static class TestRunner extends CommTrainerTurnRunner {

		private final List<Thread> threads = new CopyOnWriteArrayList<>();
		private final List<Throwable> uncaught = new CopyOnWriteArrayList<>();
		private final AtomicInteger executeCalls = new AtomicInteger();
		private final AtomicInteger commitCalls = new AtomicInteger();
		private volatile int rejectCall = -1;
		private volatile int graceSeconds = 1;

		TestRunner() {
			super(null);
		}

		@Override
		protected void execute(Runnable task) {
			if (executeCalls.incrementAndGet() == rejectCall) {
				throw new RejectedExecutionException("test rejection");
			}
			Thread thread = new Thread(task, "commtrainer-test-" + executeCalls.get());
			thread.setDaemon(true);
			thread.setUncaughtExceptionHandler((t, e) -> uncaught.add(e));
			threads.add(thread);
			thread.start();
		}

		@Override
		protected int facilitatorGraceSeconds() {
			return graceSeconds;
		}

		@Override
		protected void commitDb() {
			commitCalls.incrementAndGet();
		}

		void joinThread(int index) throws InterruptedException {
			Thread thread = threads.get(index);
			thread.join(10000);
			assertThat(thread.isAlive()).isFalse();
		}

		/**
		 * Joins all threads, also the ones that a task starts while the
		 * test waits.
		 */
		void joinAll() throws InterruptedException {
			for (int i = 0; i < threads.size(); i++) {
				Thread thread = threads.get(i);
				thread.join(10000);
				assertThat(thread.isAlive()).isFalse();
			}
		}
	}

	/**
	 * The three model calls with scripted results.
	 */
	private static class FakeAiService implements TurnCalls {

		private volatile String reply = "Antwort";
		private volatile Throwable replyFailure;
		private volatile FacilitatorVerdict verdict = FacilitatorVerdict.fallback();
		private volatile Throwable verdictFailure;
		private volatile CountDownLatch verdictGate;
		private volatile Optional<CommTrainerEvaluation> evaluation = Optional.empty();
		private volatile Throwable evaluateFailure;
		/** If set, the verdict of the turns that the monitor sees */
		private volatile Function<List<CommTrainerTurn>,FacilitatorVerdict> verdictOfTurns;
		private volatile List<CommTrainerTurn> turnsSeenByVerdict;
		private volatile List<CommTrainerTurn> turnsSeenByReply;
		private volatile int replyCallsAtVerdict = -1;

		private final Map<Integer,Queue<VerdictScript>> verdictScripts = new ConcurrentHashMap<>();
		private final List<VerdictScript> usedScripts = new CopyOnWriteArrayList<>();

		private final AtomicInteger replyCalls = new AtomicInteger();
		private final AtomicInteger verdictCalls = new AtomicInteger();
		private final AtomicInteger evaluateCalls = new AtomicInteger();
		private final AtomicBoolean verdictReturned = new AtomicBoolean();
		private final CountDownLatch replyReturned = new CountDownLatch(1);
		private volatile boolean lastReplyFlag;
		private volatile CommTrainerEndReason endReasonSeen;
		private volatile List<CommTrainerTurn> turnsSeenByEvaluation;
		private volatile AiUsageContext ctxSeen;
		private final List<Thread> threadsSeen = new CopyOnWriteArrayList<>();
		private volatile boolean available = true;
		private volatile boolean permitsBusy;
		/** A real limiter of the engine, 16 permits for the provider "test" */
		private final ConversationAiClient limiter = new ConversationAiClient(null, null, 16);

		@Override
		public boolean isAvailable() {
			return available;
		}

		@Override
		public List<Permit> acquireTurnPermits(ConversationRuntime conversation) {
			if (permitsBusy) {
				throw ConversationAiException.busy("no permit", null);
			}
			return limiter.acquire("test", 2, false, Duration.ofSeconds(10), conversation::isDiscarded);
		}

		@Override
		public String reply(ConversationRuntime conversation, List<CommTrainerTurn> turns, boolean lastReply,
				AiUsageContext context, Permit permit) {
			assertThat(permit).isNotNull();
			replyCalls.incrementAndGet();
			threadsSeen.add(Thread.currentThread());
			lastReplyFlag = lastReply;
			turnsSeenByReply = turns;
			ctxSeen = context;
			throwIfSet(replyFailure);
			replyReturned.countDown();
			return reply;
		}

		/**
		 * The next verdict call for the given Learner turn uses this script.
		 * Calls without a script use the fields of the fake.
		 */
		void scriptVerdict(int learnerTurn, VerdictScript script) {
			verdictScripts.computeIfAbsent(Integer.valueOf(learnerTurn), k -> new ConcurrentLinkedQueue<>()).add(script);
		}

		void releaseAllScripts() {
			for (Queue<VerdictScript> queue : verdictScripts.values()) {
				for (VerdictScript script : queue) {
					script.release();
				}
			}
			for (VerdictScript script : usedScripts) {
				script.release();
			}
		}

		@Override
		public FacilitatorVerdict monitor(ConversationRuntime conversation, List<CommTrainerTurn> turns,
				AiUsageContext context, Permit permit) {
			assertThat(permit).isNotNull();
			verdictCalls.incrementAndGet();
			threadsSeen.add(Thread.currentThread());
			turnsSeenByVerdict = turns;
			replyCallsAtVerdict = replyCalls.get();
			Function<List<CommTrainerTurn>,FacilitatorVerdict> ofTurns = verdictOfTurns;
			if (ofTurns != null) {
				return ofTurns.apply(turns);
			}
			int learnerTurn = (int)turns.stream().filter(t -> t.speaker() == LEARNER).count();
			Queue<VerdictScript> queue = verdictScripts.get(Integer.valueOf(learnerTurn));
			VerdictScript script = queue == null ? null : queue.poll();
			if (script != null) {
				usedScripts.add(script);
				return script.run();
			}
			CountDownLatch gate = verdictGate;
			if (gate != null) {
				try {
					gate.await(10, TimeUnit.SECONDS);
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
			}
			throwIfSet(verdictFailure);
			verdictReturned.set(true);
			return verdict;
		}

		@Override
		public Optional<CommTrainerEvaluation> evaluate(ConversationRuntime conversation, AiUsageContext context) {
			evaluateCalls.incrementAndGet();
			List<CommTrainerTurn> turns = conversation.getTurns();
			CommTrainerEndReason endReason = conversation.snapshot().endReason();
			endReasonSeen = endReason;
			turnsSeenByEvaluation = turns;
			ctxSeen = context;
			throwIfSet(evaluateFailure);
			return evaluation;
		}

		private static void throwIfSet(Throwable failure) {
			if (failure instanceof RuntimeException runtimeException) {
				throw runtimeException;
			}
			if (failure instanceof Error error) {
				throw error;
			}
		}
	}

	/**
	 * One scripted verdict call: waits for the gate if there is one, then
	 * returns the verdict.
	 */
	private static class VerdictScript {

		private final FacilitatorVerdict verdict;
		private final CountDownLatch gate;
		private final CountDownLatch returned = new CountDownLatch(1);

		private VerdictScript(FacilitatorVerdict verdict, boolean gated) {
			this.verdict = verdict;
			this.gate = gated ? new CountDownLatch(1) : null;
		}

		static VerdictScript gated(FacilitatorVerdict verdict) {
			return new VerdictScript(verdict, true);
		}

		static VerdictScript inTime(FacilitatorVerdict verdict) {
			return new VerdictScript(verdict, false);
		}

		void release() {
			if (gate != null) {
				gate.countDown();
			}
		}

		boolean awaitReturn() throws InterruptedException {
			return returned.await(5, TimeUnit.SECONDS);
		}

		FacilitatorVerdict run() {
			if (gate != null) {
				try {
					gate.await(10, TimeUnit.SECONDS);
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
			}
			returned.countDown();
			return verdict;
		}
	}
}
