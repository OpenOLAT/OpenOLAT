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

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.regex.Pattern;

import org.apache.logging.log4j.Logger;
import org.olat.core.commons.services.ai.conversation.MarkupFilter;
import org.olat.core.commons.services.ai.conversation.manager.HiddenTextFilter;
import org.olat.core.gui.control.Disposable;
import org.olat.core.logging.Tracing;
import org.olat.modules.commtrainer.model.CommTrainerErrors;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation;
import org.olat.modules.commtrainer.model.CommTrainerPhase;
import org.olat.modules.commtrainer.model.CommTrainerRunState;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerSession;
import org.olat.modules.commtrainer.model.CommTrainerSpeaker;
import org.olat.modules.commtrainer.model.CommTrainerTurn;
import org.olat.modules.commtrainer.model.FacilitatorAction;
import org.olat.modules.commtrainer.model.FacilitatorVerdict;
import org.olat.modules.commtrainer.model.CommTrainerScenario.ResponseRule;
import org.olat.modules.commtrainer.model.CommTrainerScenario.SimulatedPerson;
import org.olat.modules.commtrainer.model.CommTrainerSession.VoiceCheck;

/**
 * One running Communication Trainer conversation: its state
 * ({@link CommTrainerSession}) and the objects that are no state, the
 * listener of the view and the verdict of the Facilitator monitor that missed
 * the reply of its turn. The runtime applies the {@link FacilitatorPolicy} to
 * each verdict. A database store of the MVP stores the state only; a
 * conversation that comes back from such a store gets a new runtime without a
 * late verdict.
 * <p>
 * The request thread and the pool thread of the turn runner use the same
 * object. All public methods are <code>synchronized</code> on this object,
 * except <code>fireChanged()</code>: it reads the listener inside the lock and
 * runs it outside the lock, so the listener can take the window lock without
 * a lock order problem. The UI reads the state with <code>snapshot()</code>,
 * one consistent and immutable copy.
 * <p>
 * A verdict of the Facilitator monitor that arrives after the reply of its
 * turn acts one turn late: the runtime keeps it until the next reply is
 * applied. If it has arrived by then with an abort or a goal,
 * <code>applyLateEndVerdict()</code> ends the conversation before the next
 * Learner turn is answered. A late hint is dropped, and so is a late
 * verdict that a spoken turn was not understood: that turn counts.
 * <p>
 * Hidden-text filter: every model text passes the runtime before it enters
 * the state, thus the runtime screens it. A reply with the canary token of
 * the conversation, or with the structure of the instructions (a rule id
 * or a heading, see {@link #containsScriptStructure(String)}), fails the
 * turn with {@link CommTrainerErrors#REPLY_HIDDEN}. A Facilitator text that
 * repeats a hidden interest or a reaction rule of the scenario, or holds the
 * canary, is replaced, see {@link FacilitatorPolicy#screen(FacilitatorAction, List, String)}.
 * An evaluation with the canary in a model text fails with
 * {@link CommTrainerErrors#EVALUATION_HIDDEN}; the evaluation may
 * name the hidden interests by design. The log names the count only.
 * <p>
 * Audio: the runtime holds the {@link ConversationAudioStore} of the
 * conversation, the recordings of the spoken Learner turns and the audio of
 * the replies. It lives as long as the conversation: {@link #discard()}
 * (new start) and {@link #dispose()} (end of the user session, the store of
 * the user session disposes its entries) delete it.
 *
 * Initial date: 2026-11-30<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class ConversationRuntime implements Disposable {

	private static final Logger log = Tracing.createLoggerFor(ConversationRuntime.class);

	/** A rule id in brackets, as the instructions of the Simulated person write it ("- [R1] ...") */
	private static final Pattern RULE_ID = Pattern.compile("\\[\\s*+" + ScenarioLines.RULE_ID_PREFIX
			+ "\\s*+\\d{1,3}+\\s*+\\]", Pattern.CASE_INSENSITIVE);

	private final CommTrainerSession state;
	/** The start of the conversation */
	private final Date start = new Date();
	/**
	 * The scenario that the conversation started with, <code>null</code> for a
	 * runtime built from a state alone. The scenario of a course element can
	 * change in the meantime; the conversation keeps this one.
	 */
	private final CommTrainerScenario scenario;
	/** The hidden interests and reaction rules of the scenario: the Learner never sees them in a Facilitator text */
	private final List<String> hiddenTexts;
	private Runnable changeListener;
	/** The verdict of the previous Learner turn that missed its reply, or <code>null</code> */
	private Future<FacilitatorVerdict> lateVerdict;
	/** The Learner turn count of the turn that <code>lateVerdict</code> judges */
	private int lateVerdictLearnerTurn;
	/** true after the view dropped the conversation: queued model calls give up */
	private volatile boolean discarded;
	/** The audio of the conversation, thread safe */
	private final ConversationAudioStore audio;
	/** Where the run is stored, <code>null</code> to store nothing (preview, guest, not a participant) */
	private CommTrainerRunTarget runTarget;
	private boolean runStoreFailed;
	/** true after the end of the conversation was claimed, see {@link #claimEnd(boolean)} */
	private boolean endClaimed;
	/** The state of the run of the claimed end, <code>null</code> before */
	private CommTrainerRunState endState;

	/**
	 * @param state The state of the conversation, not <code>null</code>. Only
	 *        this runtime changes it from now on.
	 */
	public ConversationRuntime(CommTrainerSession state) {
		this(state, List.of());
	}

	/**
	 * @param state The state of the conversation, not <code>null</code>. Only
	 *        this runtime changes it from now on.
	 * @param hiddenTexts The texts of the scenario that the Learner must not
	 *        see in a Facilitator text, see {@link #hiddenTexts(CommTrainerScenario)}
	 */
	public ConversationRuntime(CommTrainerSession state, List<String> hiddenTexts) {
		this(state, hiddenTexts, new TempConversationAudioStore());
	}

	/**
	 * @param state The state of the conversation, not <code>null</code>
	 * @param hiddenTexts The texts of the scenario that the Learner must not
	 *        see in a Facilitator text
	 * @param audio The store of the audio of this conversation, not
	 *        <code>null</code>: the temporary store, or the store of a stored
	 *        conversation
	 */
	public ConversationRuntime(CommTrainerSession state, List<String> hiddenTexts, ConversationAudioStore audio) {
		this(state, hiddenTexts, audio, null);
	}

	private ConversationRuntime(CommTrainerSession state, List<String> hiddenTexts, ConversationAudioStore audio,
			CommTrainerScenario scenario) {
		this.state = Objects.requireNonNull(state, "state");
		this.scenario = scenario;
		this.hiddenTexts = hiddenTexts == null ? List.of() : List.copyOf(hiddenTexts);
		this.audio = Objects.requireNonNull(audio, "audio");
	}

	/**
	 * @return The audio of this conversation
	 */
	public ConversationAudioStore getAudio() {
		return audio;
	}

	/**
	 * @return The start of the conversation
	 */
	public Date getStart() {
		return new Date(start.getTime());
	}

	/**
	 * The structure of the instructions that a person never says: a rule id
	 * in brackets as the instructions write it ("[R4]", also with spaces or
	 * in full-width form), or a heading of the instructions, see
	 * {@link HiddenTextFilter#containsHeading(String, List)}. A bare "R4"
	 * passes: it is an ordinary token ("Raum R4").
	 *
	 * @param reply The reply of the Simulated person, can be <code>null</code>
	 * @return true if the reply holds a rule id or a heading
	 */
	static boolean containsScriptStructure(String reply) {
		if (reply == null || reply.isBlank()) {
			return false;
		}
		return RULE_ID.matcher(MarkupFilter.normalize(reply)).find()
				|| HiddenTextFilter.containsHeading(reply, InstructionInputGuard.INSTRUCTION_HEADINGS);
	}

	/**
	 * @param scenario The scenario, can be <code>null</code>
	 * @return The hidden interests and the reaction rules of the Simulated
	 *         person, without blank texts
	 */
	public static List<String> hiddenTexts(CommTrainerScenario scenario) {
		SimulatedPerson person = scenario == null ? null : scenario.simulatedPerson();
		if (person == null) {
			return List.of();
		}
		List<String> texts = new ArrayList<>();
		if (person.hiddenInterests() != null) {
			person.hiddenInterests().stream().filter(Objects::nonNull).filter(t -> !t.isBlank()).forEach(texts::add);
		}
		if (person.responseRules() != null) {
			person.responseRules().stream().filter(Objects::nonNull).map(ResponseRule::rule)
				.filter(Objects::nonNull).filter(t -> !t.isBlank()).forEach(texts::add);
		}
		return texts;
	}

	/**
	 * @param scenario The scenario, not <code>null</code>
	 * @param level The slider level, clamped to the range of the
	 *        FacilitatorPolicy
	 * @return A new conversation with the opening line of the scenario
	 */
	public static ConversationRuntime start(CommTrainerScenario scenario, int level) {
		return new ConversationRuntime(new CommTrainerSession(scenario, FacilitatorPolicy.clampLevel(level)),
				hiddenTexts(scenario), new TempConversationAudioStore(), scenario);
	}

	/**
	 * @param scenario The scenario, not <code>null</code>
	 * @param level The slider level, clamped to the range of the
	 *        FacilitatorPolicy
	 * @param maxLearnerTurnsCap The most Learner turns of the administration
	 * @param maxRetries The most retries of a failed turn and of a failed
	 *        evaluation
	 * @return A new conversation with the opening line of the scenario and
	 *         the limits of the administration
	 */
	public static ConversationRuntime start(CommTrainerScenario scenario, int level, int maxLearnerTurnsCap, int maxRetries) {
		return new ConversationRuntime(new CommTrainerSession(scenario, FacilitatorPolicy.clampLevel(level),
				maxLearnerTurnsCap, maxRetries), hiddenTexts(scenario), new TempConversationAudioStore(), scenario);
	}

	/**
	 * @return The scenario that the conversation started with,
	 *         <code>null</code> for a runtime built from a state alone
	 */
	public CommTrainerScenario getScenario() {
		return scenario;
	}

	public synchronized String getId() {
		return state.getId();
	}

	/**
	 * @return The canary token of the conversation, for the instructions of
	 *         the models
	 */
	public synchronized String getCanary() {
		return state.getCanary();
	}

	/**
	 * @return true for an e-mail scenario
	 */
	public synchronized boolean isEmail() {
		return state.isEmail();
	}

	public synchronized CommTrainerPhase getPhase() {
		return state.getPhase();
	}

	public synchronized int getLevel() {
		return state.getLevel();
	}

	/**
	 * @param level The slider level, clamped to the range of the
	 *        FacilitatorPolicy. Applies to the next turn result.
	 */
	public synchronized void setLevel(int level) {
		state.setLevel(FacilitatorPolicy.clampLevel(level));
	}

	/**
	 * @return An immutable copy of the turns
	 */
	public synchronized List<CommTrainerTurn> getTurns() {
		return state.getTurns();
	}

	/**
	 * @return The turns that the models see, without the turns that do not
	 *         count, see {@link CommTrainerSession#getModelTurns()}
	 */
	public synchronized List<CommTrainerTurn> getModelTurns() {
		return state.getModelTurns();
	}

	/**
	 * @see CommTrainerSession#isLastLearnerTurnSpoken()
	 */
	public synchronized boolean isLastLearnerTurnSpoken() {
		return state.isLastLearnerTurnSpoken();
	}

	/**
	 * @see CommTrainerSession#isLastLearnerTurnAutomatic()
	 */
	public synchronized boolean isLastLearnerTurnAutomatic() {
		return state.isLastLearnerTurnAutomatic();
	}

	public synchronized int getLearnerTurnCount() {
		return state.getLearnerTurnCount();
	}

	/**
	 * @return true if the Learner has used the maximum number of turns of the
	 *         scenario
	 */
	public synchronized boolean isLastLearnerTurn() {
		return state.isLastLearnerTurn();
	}

	/**
	 * @return The subject that the UI prefills for the next Learner e-mail,
	 *         <code>null</code> in a chat scenario
	 */
	public synchronized String nextLearnerSubject() {
		return state.nextLearnerSubject();
	}

	/**
	 * @return One consistent, immutable state for the UI
	 */
	public synchronized CommTrainerSession.Snapshot snapshot() {
		return state.snapshot();
	}

	/**
	 * @see CommTrainerSession#addLearnerTurn(String)
	 */
	public synchronized boolean addLearnerTurn(String text) {
		return state.addLearnerTurn(text);
	}

	/**
	 * @see CommTrainerSession#addLearnerTurn(String, String)
	 */
	public synchronized boolean addLearnerTurn(String subject, String text) {
		return state.addLearnerTurn(subject, text);
	}

	/**
	 * @see CommTrainerSession#addSpokenLearnerTurn(String, boolean)
	 */
	public synchronized boolean addSpokenLearnerTurn(String text, boolean automatic) {
		return state.addSpokenLearnerTurn(text, automatic);
	}

	/**
	 * Adds the transcript of a recording as Learner turn and keeps the
	 * recording as the audio of that turn. The recording is written outside
	 * the lock; a refused write does not undo the turn.
	 *
	 * @param text The transcript
	 * @param automatic See {@link #addSpokenLearnerTurn(String, boolean)}
	 * @param recording The uploaded recording, its type checked by its first bytes
	 * @param contentType The type of the recording without parameters
	 * @return true if the turn was added
	 */
	public boolean addSpokenLearnerTurn(String text, boolean automatic, byte[] recording, String contentType) {
		int turnNumber;
		synchronized (this) {
			if (!state.addSpokenLearnerTurn(text, automatic)) {
				return false;
			}
			List<CommTrainerTurn> turns = state.getTurns();
			turnNumber = turns.get(turns.size() - 1).number();
		}
		audio.put(turnNumber, CommTrainerSpeaker.LEARNER, recording, contentType);
		return true;
	}

	/**
	 * @see CommTrainerSession#isVoiceUsed()
	 */
	public synchronized boolean isVoiceUsed() {
		return state.isVoiceUsed();
	}

	/**
	 * @see CommTrainerSession#isAudioOn()
	 */
	public synchronized boolean isAudioOn() {
		return state.isAudioOn();
	}

	/**
	 * @see CommTrainerSession#setAudioOn(boolean)
	 */
	public synchronized void setAudioOn(boolean audioOn) {
		state.setAudioOn(audioOn);
	}

	/**
	 * Applies the reply of the Simulated person and the verdict of the
	 * Facilitator monitor to the conversation. No change unless the phase is
	 * WAITING.
	 *
	 * @param reply The reply of the Simulated person, <code>null</code> is
	 *        stored as an empty string
	 * @param verdict The verdict, <code>null</code> counts as the fallback
	 *        verdict
	 * @return true if this call ended the conversation and the caller must
	 *         start the evaluation, see
	 *         {@link #applyTurnResult(String, FacilitatorVerdict, Future)}
	 */
	public synchronized boolean applyTurnResult(String reply, FacilitatorVerdict verdict) {
		return applyTurnResult(reply, verdict, null);
	}

	/**
	 * Applies the reply of the Simulated person and the verdict of the
	 * Facilitator monitor to the conversation. No change unless the phase is
	 * WAITING. Drops the late verdict of the previous Learner turn.
	 *
	 * @param reply The reply of the Simulated person, <code>null</code> is
	 *        stored as an empty string
	 * @param verdict The verdict, <code>null</code> counts as the fallback
	 *        verdict
	 * @param pendingVerdict The verdict of this turn if it did not arrive in
	 *        time, else <code>null</code>. Kept for the next Learner turn if
	 *        the conversation goes on.
	 * @return true if this call ended the conversation and the caller must
	 *         start the evaluation (phase EVALUATING). Only this value
	 *         decides: a second browser tab can end the conversation right
	 *         after this call, then the phase is EVALUATING too, but that
	 *         tab starts the evaluation.
	 */
	public synchronized boolean applyTurnResult(String reply, FacilitatorVerdict verdict,
			Future<FacilitatorVerdict> pendingVerdict) {
		if (state.getPhase() != CommTrainerPhase.WAITING) {
			return false;
		}
		lateVerdict = null;
		if (HiddenTextFilter.containsCanary(reply, state.getCanary()) || containsScriptStructure(reply)) {
			logBlocked("reply");
			state.failTurn(CommTrainerErrors.REPLY_HIDDEN);
			return false;
		}

		FacilitatorVerdict v = verdict == null ? FacilitatorVerdict.fallback() : verdict;
		FacilitatorAction action = screen(FacilitatorPolicy.decide(v, state.getLevel(), state.getLearnerTurnCount(),
				state.isHintOnPreviousLearnerTurn(), state.hasFacilitatorHint(), state.canLeaveLastLearnerTurnUncounted(),
				lastLearnerText(state.getTurns()), FacilitatorPolicy.minLearnerTurnsForGoal(state.isEmail())));
		if (state.applyReply(reply, action)) {
			lateVerdict = pendingVerdict;
			lateVerdictLearnerTurn = state.getLearnerTurnCount();
			return false;
		}
		return state.getPhase() == CommTrainerPhase.EVALUATING;
	}

	/**
	 * Applies the late verdict of the previous Learner turn. Only in WAITING,
	 * thus after the next Learner turn and before its reply. An abort or a
	 * goal ends the conversation: the new Learner turn gets no reply. The
	 * rules of the FacilitatorPolicy apply with the Learner turn count of the
	 * judged turn. A hint, an abort that the FacilitatorPolicy turns into a
	 * hint (a frame break, or another abort criterion without a hint before
	 * it) and a failed verdict are dropped. A verdict that has not arrived yet
	 * stays for a later call until the reply of the new turn is applied.
	 * <p>
	 * Does not run the change listener, the caller fires the change.
	 *
	 * @return true if the conversation has ended. The phase is then
	 *         EVALUATING, or DONE if it was too short.
	 */
	public synchronized boolean applyLateEndVerdict() {
		if (state.getPhase() != CommTrainerPhase.WAITING || lateVerdict == null || !lateVerdict.isDone()) {
			return false;
		}

		Future<FacilitatorVerdict> future = lateVerdict;
		int judgedLearnerTurn = lateVerdictLearnerTurn;
		lateVerdict = null;
		FacilitatorVerdict verdict = doneValue(future);
		if (verdict == null || judgedLearnerTurn >= state.getLearnerTurnCount()) {
			return false;
		}

		FacilitatorAction action = screen(FacilitatorPolicy.decide(verdict, state.getLevel(), judgedLearnerTurn, false,
				state.hasFacilitatorHint(), false, null, FacilitatorPolicy.minLearnerTurnsForGoal(state.isEmail())));
		return state.applyLateAction(action);
	}

	/**
	 * @param turns The turns of the conversation
	 * @return The text of the newest Learner turn, <code>null</code> if there
	 *         is none: the turn that the verdict judges
	 */
	static String lastLearnerText(List<CommTrainerTurn> turns) {
		for (int i = turns.size(); i-- > 0; ) {
			CommTrainerTurn turn = turns.get(i);
			if (turn.speaker() == CommTrainerSpeaker.LEARNER) {
				return turn.text();
			}
		}
		return null;
	}

	/**
	 * @return The action after the hidden-text filter, see
	 *         {@link FacilitatorPolicy#screen(FacilitatorAction, List, String)}
	 */
	private FacilitatorAction screen(FacilitatorAction action) {
		FacilitatorAction screened = FacilitatorPolicy.screen(action, hiddenTexts, state.getCanary());
		if (screened != action) {
			logBlocked("Facilitator text");
		}
		return screened;
	}

	/**
	 * The log names the conversation and the kind of the text, never the text.
	 */
	private void logBlocked(String kind) {
		log.info("Communication Trainer session {}: the hidden-text filter blocked 1 {}", state.getId(), kind);
	}

	/**
	 * @return The value of a completed future, <code>null</code> if it failed
	 *         or was cancelled
	 */
	private static FacilitatorVerdict doneValue(Future<FacilitatorVerdict> future) {
		try {
			return future.get();
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (ExecutionException | CancellationException e) {
			// a failed verdict counts as no verdict
		}
		return null;
	}

	/**
	 * @see CommTrainerSession#checkTranscription(long)
	 */
	public synchronized VoiceCheck checkTranscription(long nowMillis) {
		return state.checkTranscription(nowMillis);
	}

	/**
	 * @see CommTrainerSession#beginTranscription(long)
	 */
	public synchronized VoiceCheck beginTranscription(long nowMillis) {
		return state.beginTranscription(nowMillis);
	}

	/**
	 * @see CommTrainerSession#endTranscription()
	 */
	public synchronized void endTranscription() {
		state.endTranscription();
	}

	/**
	 * @see CommTrainerSession#beginSynthesis(int)
	 */
	public synchronized boolean beginSynthesis(int turnNumber) {
		return state.beginSynthesis(turnNumber);
	}

	/**
	 * @see CommTrainerSession#failTurn(String)
	 */
	public synchronized void failTurn(String errorKey) {
		state.failTurn(errorKey);
	}

	/**
	 * @see CommTrainerSession#retryLastTurn()
	 */
	public synchronized boolean retryLastTurn() {
		return state.retryLastTurn();
	}

	/**
	 * @see CommTrainerSession#endByLearner()
	 */
	public synchronized boolean endByLearner() {
		boolean ended = state.getPhase() == CommTrainerPhase.CONVERSATION
				|| state.getPhase() == CommTrainerPhase.TURN_FAILED;
		boolean evaluate = state.endByLearner();
		if (ended) {
			lateVerdict = null;
		}
		return evaluate;
	}

	/**
	 * An evaluation with the canary token in a model text fails with
	 * {@link CommTrainerErrors#EVALUATION_HIDDEN}.
	 *
	 * @see CommTrainerSession#applyEvaluation(CommTrainerEvaluation)
	 */
	public synchronized void applyEvaluation(CommTrainerEvaluation e) {
		Objects.requireNonNull(e, "evaluation");
		String canary = state.getCanary();
		if (e.modelTexts().stream().anyMatch(text -> HiddenTextFilter.containsCanary(text, canary))) {
			logBlocked("evaluation");
			state.failEvaluation(CommTrainerErrors.EVALUATION_HIDDEN);
			return;
		}
		state.applyEvaluation(e);
	}

	/**
	 * @param target Where the run of this conversation is stored,
	 *        <code>null</code> to store nothing
	 */
	public synchronized void setRunTarget(CommTrainerRunTarget target) {
		this.runTarget = target;
	}

	/**
	 * @return Where the run of this conversation is stored, <code>null</code>
	 *         to store nothing
	 */
	public synchronized CommTrainerRunTarget getRunTarget() {
		return runTarget;
	}

	/**
	 * The end of a conversation is claimed once, when its outcome is final:
	 * the run is stored once with this state, whatever thread sees the end
	 * first (the evaluation task, a redraw, a second browser tab, a new start).
	 * <ul>
	 * <li>An evaluated conversation: {@link CommTrainerRunState#EVALUATED}.</li>
	 * <li>A conversation with too few Learner turns: {@link CommTrainerRunState#TOO_SHORT}.</li>
	 * <li>A failed evaluation or turn after the last retry, or dropped by a
	 * new start: {@link CommTrainerRunState#FAILED}. A failure that allows a
	 * retry is not final.</li>
	 * <li>A running conversation with at least one Learner turn, dropped by
	 * a new start: {@link CommTrainerRunState#DISCARDED}. Without a Learner
	 * turn nothing happened: no run.</li>
	 * </ul>
	 *
	 * @param discarding true if the view drops the conversation right after
	 *        this call, see {@link #discard()}
	 * @return The state of the run once, <code>null</code> if the outcome is
	 *         not final, was claimed before, or the conversation was discarded
	 */
	public synchronized CommTrainerRunState claimEnd(boolean discarding) {
		if (endClaimed || discarded) {
			return null;
		}
		CommTrainerRunState runState = endState(state.snapshot(), discarding);
		if (runState != null) {
			endClaimed = true;
			endState = runState;
		}
		return runState;
	}

	private static CommTrainerRunState endState(CommTrainerSession.Snapshot snapshot, boolean discarding) {
		CommTrainerPhase phase = snapshot.phase();
		if (phase == CommTrainerPhase.DONE) {
			if (snapshot.tooShort()) {
				return CommTrainerRunState.TOO_SHORT;
			}
			if (snapshot.evaluation() != null) {
				return CommTrainerRunState.EVALUATED;
			}
			return discarding || snapshot.retryLimitReached() ? CommTrainerRunState.FAILED : null;
		}
		if (phase == CommTrainerPhase.TURN_FAILED && (discarding || snapshot.retryLimitReached())) {
			return CommTrainerRunState.FAILED;
		}
		if (discarding && snapshot.learnerTurnCount() > 0) {
			return CommTrainerRunState.DISCARDED;
		}
		return null;
	}

	/**
	 * @return The state of the claimed end, <code>null</code> before the end was claimed
	 */
	public synchronized CommTrainerRunState getEndState() {
		return endState;
	}

	/**
	 * @param failed true if the run could not be stored
	 */
	public synchronized void setRunStoreFailed(boolean failed) {
		this.runStoreFailed = failed;
	}

	/**
	 * @return true if the run could not be stored: the view says so
	 */
	public synchronized boolean isRunStoreFailed() {
		return runStoreFailed;
	}

	/**
	 * @see CommTrainerSession#failEvaluation(String)
	 */
	public synchronized void failEvaluation(String errorKey) {
		state.failEvaluation(errorKey);
	}

	/**
	 * @see CommTrainerSession#retryEvaluation()
	 */
	public synchronized boolean retryEvaluation() {
		return state.retryEvaluation();
	}

	/**
	 * @see CommTrainerSession#isRetryLimitReached()
	 */
	public synchronized boolean isRetryLimitReached() {
		return state.isRetryLimitReached();
	}

	/**
	 * The view dropped this conversation (new start). A model call that still
	 * waits for a permit gives up; a running call ends normally and changes
	 * only this conversation, which nobody shows any more. The audio of the
	 * conversation is deleted, a later part is not stored.
	 */
	public void discard() {
		discarded = true;
		audio.delete();
	}

	/**
	 * The end of the user session: as {@link #discard()}.
	 */
	@Override
	public void dispose() {
		discard();
	}

	/**
	 * @return true if the view dropped this conversation
	 */
	public boolean isDiscarded() {
		return discarded;
	}

	/**
	 * @param listener Replaces the current listener, <code>null</code>
	 *        removes it
	 */
	public synchronized void setChangeListener(Runnable listener) {
		this.changeListener = listener;
	}

	/**
	 * Removes the listener only if it is the same object as
	 * <code>expected</code>. A disposed controller thus never removes the
	 * listener of a newer controller for the same conversation.
	 *
	 * @param expected The listener to remove
	 */
	public synchronized void clearChangeListener(Runnable expected) {
		if (changeListener == expected) {
			changeListener = null;
		}
	}

	/**
	 * Runs the change listener outside the lock of this runtime. Catches and
	 * logs every exception of the listener. No listener: no action.
	 */
	public void fireChanged() {
		Runnable listener;
		String id;
		synchronized (this) {
			listener = changeListener;
			id = state.getId();
		}
		if (listener == null) {
			return;
		}
		try {
			listener.run();
		} catch (Exception e) {
			log.error("Communication Trainer session {}: the change listener failed", id, e);
		}
	}
}
