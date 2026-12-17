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
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

import org.apache.logging.log4j.Logger;
import org.olat.core.logging.Tracing;
import org.olat.core.util.StringHelper;

/**
 * The state of one Communication Trainer conversation: the data that a
 * database could store. It holds no runtime object (no future, no listener,
 * no policy) and the id of its scenario, never the scenario. The running
 * conversation is a <code>ConversationRuntime</code>: it owns this state,
 * guards it with its lock, applies the FacilitatorPolicy and keeps the late
 * verdict and the listener of the view.
 * <p>
 * Not thread-safe: only its <code>ConversationRuntime</code> reads and
 * changes it, inside the lock of the runtime.
 * <p>
 * Every state change checks the phase first. A call in the wrong phase
 * changes nothing. This blocks a second Learner turn while the AI answers
 * and a late result after the conversation has ended.
 * <p>
 * E-mail scenario: each LEARNER and SIMULATED_PERSON turn has a subject. The
 * session sets the subjects with one fixed rule, see
 * {@link #replySubject(String)}:
 * <ul>
 * <li>the first e-mail (the opening line) has the subject of the scenario,</li>
 * <li>a Learner e-mail has the subject that the Learner sent. The UI
 * prefills it with {@link #nextLearnerSubject()}, the reply subject of the
 * last e-mail,</li>
 * <li>a reply of the Simulated person has the reply subject of the Learner
 * e-mail that it answers. The server builds it, never the model.</li>
 * </ul>
 * A chat turn has no subject.
 * <p>
 * Limits of the administration, fixed at the start: the most Learner turns
 * (the smaller value of the scenario and of the administration) and the most
 * retries of a failed turn and of a failed evaluation. A failure because the
 * provider is busy or the feature is switched off costs nothing and counts
 * as no retry.
 * <p>
 * Voice budget of the conversation, fixed constants (security check of
 * 1 Dec 2026, I-1): a transcription only in the phase of a Learner turn, one
 * at a time, at least {@link #MIN_UPLOAD_INTERVAL_MS} between two,
 * {@link #MAX_TRANSCRIPTIONS_PER_TURN} for one Learner turn and
 * {@link #MAX_TRANSCRIPTIONS} for the conversation; one synthesis per reply
 * of the Simulated person and {@link #MAX_SYNTHESES} for the conversation.
 * The budget belongs to the conversation: a new view of it (a re-entry, a
 * second window) gets no new budget.
 * <p>
 * Uncounted turns: a spoken Learner turn that the Facilitator monitor judged
 * as not understood (a speech recognition artefact) does not count, see
 * {@link FacilitatorAction.Type#NOT_COUNTED}. The turn and the reply that
 * asks back stay in the chat with the category
 * {@link CommTrainerTurn#CATEGORY_UNCOUNTED}; they use up no Learner
 * turn, no model sees them again ({@link #withoutUncounted(List)}) and they
 * do not count for the goal and the last turn. At most
 * {@link #MAX_UNCOUNTED_TURNS} turns of a conversation do not count, a
 * further such turn counts. Each Learner turn, counted or not, opens a new
 * transcription budget of {@link #MAX_TRANSCRIPTIONS_PER_TURN}; the budgets
 * of the conversation ({@link #MAX_TRANSCRIPTIONS}, {@link #MAX_SYNTHESES})
 * do not change, the reply that asks back uses one synthesis.
 * <p>
 * Audio: the Learner can switch speech off for the conversation (the switch
 * "Audio" of the run view). Without audio the conversation accepts no
 * transcription ({@link VoiceCheck#AUDIO_OFF}) and starts no synthesis, also
 * no early synthesis ({@link #isVoiceUsed()}); the replay of the end only
 * depends on the spoken turns that count. On by default.
 *
 * Initial date: 2026-11-19<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerSession {

	private static final Logger log = Tracing.createLoggerFor(CommTrainerSession.class);

	public static final int MIN_LEARNER_TURNS_FOR_EVALUATION = 2;
	/** The length of the canary token, hexadecimal characters */
	public static final int CANARY_LENGTH = 12;
	/** The prefix of a reply subject */
	public static final String REPLY_PREFIX = "Re: ";
	/** Transcriptions for one Learner turn: the first try and 2 more */
	public static final int MAX_TRANSCRIPTIONS_PER_TURN = 3;
	/** Transcriptions of one conversation */
	public static final int MAX_TRANSCRIPTIONS = 40;
	/** Syntheses of one conversation: one per reply, the opening line and 30 replies */
	public static final int MAX_SYNTHESES = 31;
	/** The shortest time between two uploads of a recording */
	public static final long MIN_UPLOAD_INTERVAL_MS = 2000L;
	/** Spoken Learner turns that do not count, per conversation: the abuse limit */
	public static final int MAX_UNCOUNTED_TURNS = 5;

	/**
	 * The decision on a transcription of a recorded Learner turn.
	 */
	public enum VoiceCheck {
		ACCEPTED,
		/** The phase allows no Learner turn */
		WRONG_PHASE,
		/** A transcription runs */
		BUSY,
		/** The last upload was less than {@link #MIN_UPLOAD_INTERVAL_MS} ago */
		TOO_SOON,
		/** The budget of the Learner turn or of the conversation is used */
		BUDGET_EXHAUSTED,
		/** The Learner switched audio off: speech is not used in this conversation */
		AUDIO_OFF
	}

	/** The reply prefixes at the start of a subject, any case */
	private static final Pattern LEADING_REPLY_PREFIXES = Pattern.compile("^(?:re\\s*:\\s*)+", Pattern.CASE_INSENSITIVE);

	private final String id;
	/**
	 * The canary token of the conversation: in the instructions of the
	 * models, never in a text that the Learner sees
	 */
	private final String canary;
	private final boolean email;
	private final int maxLearnerTurns;
	private final int maxRetries;
	private final List<CommTrainerTurn> turns = new ArrayList<>();

	private int level;
	private CommTrainerPhase phase;
	private CommTrainerEndReason endReason;
	private int lastTurnNumber;
	private int learnerTurnCount;
	private boolean hintOnPreviousLearnerTurn;
	private CommTrainerEvaluation evaluation;
	private String errorKey;
	private boolean tooShort;
	/** The counted retries of the last Learner turn */
	private int turnRetries;
	/** The counted retries of the evaluation */
	private int evaluationRetries;
	/** true while a recording is transcribed */
	private boolean transcribing;
	/** The time of the last accepted upload, -1 before the first */
	private long lastUploadMillis = -1L;
	/** The Learner turn count of {@link #turnTranscriptions} */
	private int transcriptionTurn = -1;
	/** The transcriptions for the next Learner turn */
	private int turnTranscriptions;
	/** The transcriptions of the conversation */
	private int transcriptions;
	/** The number of the last synthesised reply, 0 before the first */
	private int lastSynthesisedTurn;
	/** The syntheses of the conversation */
	private int syntheses;
	/** true if the last Learner turn came through the voice upload */
	private boolean lastLearnerTurnSpoken;
	/**
	 * true if the browser marked the last Learner turn as recorded in the
	 * automatic mode. Untrusted: it only adds a hint to the instruction of
	 * the Simulated person.
	 */
	private boolean lastLearnerTurnAutomatic;
	/** The Learner turns that did not count */
	private int uncountedTurns;
	/** false if the Learner switched speech off: no transcription, no synthesis */
	private boolean audioOn = true;

	/**
	 * @param scenario The scenario, not <code>null</code>. The session keeps
	 *        its id, its medium, its opening line and its most Learner turns.
	 * @param level The slider level, the caller clamps it
	 */
	public CommTrainerSession(CommTrainerScenario scenario, int level) {
		this(scenario, level, Integer.MAX_VALUE, Integer.MAX_VALUE);
	}

	/**
	 * @param scenario The scenario, not <code>null</code>. The session keeps
	 *        its id, its medium, its opening line and its most Learner turns.
	 * @param level The slider level, the caller clamps it
	 * @param maxLearnerTurnsCap The most Learner turns of the administration:
	 *        the session uses the smaller value of the scenario and this one
	 * @param maxRetries The most retries of a failed turn and of a failed
	 *        evaluation
	 */
	public CommTrainerSession(CommTrainerScenario scenario, int level, int maxLearnerTurnsCap, int maxRetries) {
		Objects.requireNonNull(scenario, "scenario");
		this.id = UUID.randomUUID().toString();
		this.canary = UUID.randomUUID().toString().replace("-", "").substring(0, CANARY_LENGTH);
		this.email = scenario.isEmailMedium();
		this.maxLearnerTurns = Math.max(1, Math.min(scenario.frame().maxLearnerTurns(), maxLearnerTurnsCap));
		this.maxRetries = Math.max(0, maxRetries);
		this.level = level;
		String openingSubject = email && scenario.email() != null
				? CommTrainerTurnText.cleanSubject(scenario.email().subject())
				: null;
		addNumberedTurn(CommTrainerSpeaker.SIMULATED_PERSON, scenario.simulatedPerson().openingLine(), openingSubject);
		this.phase = CommTrainerPhase.CONVERSATION;
	}

	/**
	 * The rule of the reply subject: one <code>"Re: "</code> before the
	 * subject. The reply prefixes at the start of the subject (any case, with
	 * or without space) become this one prefix, as a mail program does:
	 * "Anfrage" and "Re: Re: Anfrage" both give "Re: Anfrage". A prefix later
	 * in the subject stays. If the result is longer than
	 * {@link CommTrainerTurnText#MAX_SUBJECT_LENGTH}, the subject
	 * stays as it is: a prefilled subject is always valid.
	 *
	 * @param subject The subject of the e-mail that is answered
	 * @return The subject of the reply, never <code>null</code>
	 */
	public static String replySubject(String subject) {
		String cleaned = CommTrainerTurnText.cleanSubject(subject);
		String base = LEADING_REPLY_PREFIXES.matcher(cleaned).replaceFirst("").strip();
		if (base.isEmpty()) {
			return REPLY_PREFIX.strip();
		}
		String reply = REPLY_PREFIX + base;
		return reply.length() > CommTrainerTurnText.MAX_SUBJECT_LENGTH ? cleaned : reply;
	}

	/**
	 * @param turns The turns in conversation order
	 * @return The reply subject of the last turn with a subject, see
	 *         {@link #replySubject(String)}. <code>null</code> if no turn has
	 *         a subject: a chat scenario.
	 */
	public static String nextLearnerSubject(List<CommTrainerTurn> turns) {
		if (turns != null) {
			for (int i = turns.size(); i-- > 0; ) {
				CommTrainerTurn turn = turns.get(i);
				if (turn != null && turn.subject() != null) {
					return replySubject(turn.subject());
				}
			}
		}
		return null;
	}

	/**
	 * @return The subject that the UI prefills for the next Learner e-mail:
	 *         <code>"Re: "</code> and the subject of the last e-mail.
	 *         <code>null</code> in a chat scenario.
	 */
	public String nextLearnerSubject() {
		return email ? nextLearnerSubject(turns) : null;
	}

	public String getId() {
		return id;
	}

	/**
	 * @return The canary token of the conversation: 12 hexadecimal
	 *         characters for the instructions of the models. A model text
	 *         with this token is a dump of the instructions.
	 */
	public String getCanary() {
		return canary;
	}

	/**
	 * @return true for an e-mail exchange
	 */
	public boolean isEmail() {
		return email;
	}

	public CommTrainerPhase getPhase() {
		return phase;
	}

	public int getLevel() {
		return level;
	}

	/**
	 * @param level The slider level, the caller clamps it. Applies to the
	 *        next turn result.
	 */
	public void setLevel(int level) {
		this.level = level;
	}

	/**
	 * @return An immutable copy of the turns
	 */
	public List<CommTrainerTurn> getTurns() {
		return List.copyOf(turns);
	}

	public int getLearnerTurnCount() {
		return learnerTurnCount;
	}

	/**
	 * @return The spoken Learner turns that did not count
	 */
	public int getUncountedTurnCount() {
		return uncountedTurns;
	}

	/**
	 * @return true if the last Learner turn came through the voice upload
	 */
	public boolean isLastLearnerTurnSpoken() {
		return lastLearnerTurnSpoken;
	}

	/**
	 * @return true if the browser marked the last Learner turn as recorded in
	 *         the automatic mode. Untrusted information.
	 */
	public boolean isLastLearnerTurnAutomatic() {
		return lastLearnerTurnAutomatic;
	}

	/**
	 * The conversation uses voice when the last Learner turn was spoken or
	 * when a reply of this conversation was synthesised before: a browser
	 * with the voice mode asked for its audio. Only server state counts.
	 *
	 * @return true if the next reply may be synthesised before the browser
	 *         asks for it
	 */
	public boolean isVoiceUsed() {
		return !email && audioOn && (lastLearnerTurnSpoken || syntheses > 0);
	}

	/**
	 * @return false if the Learner switched speech off for this conversation
	 */
	public boolean isAudioOn() {
		return audioOn;
	}

	/**
	 * @param audioOn false: no transcription and no synthesis from now on.
	 *        The spoken turns and the audio that exist stay.
	 */
	public void setAudioOn(boolean audioOn) {
		this.audioOn = audioOn;
	}

	/**
	 * @return true if the last Learner turn may stay uncounted: it waits for
	 *         its reply, it came through the voice upload and the conversation
	 *         has fewer than {@link #MAX_UNCOUNTED_TURNS} uncounted turns
	 */
	public boolean canLeaveLastLearnerTurnUncounted() {
		return phase == CommTrainerPhase.WAITING && lastLearnerTurnSpoken && !email
				&& uncountedTurns < MAX_UNCOUNTED_TURNS;
	}

	/**
	 * @return The turns that the models see: without the uncounted turns
	 */
	public List<CommTrainerTurn> getModelTurns() {
		return withoutUncounted(turns);
	}

	/**
	 * @param turns The turns, can be <code>null</code>
	 * @return An immutable copy of the turns without the uncounted LEARNER
	 *         and SIMULATED_PERSON turns
	 */
	public static List<CommTrainerTurn> withoutUncounted(List<CommTrainerTurn> turns) {
		if (turns == null) {
			return List.of();
		}
		return turns.stream().filter(turn -> turn != null && !turn.isUncounted()).toList();
	}

	/**
	 * @return true if the Facilitator showed a hint after the previous
	 *         Learner turn
	 */
	public boolean isHintOnPreviousLearnerTurn() {
		return hintOnPreviousLearnerTurn;
	}

	/**
	 * @return true if the Learner has used the maximum number of turns of the
	 *         scenario
	 */
	public boolean isLastLearnerTurn() {
		return learnerTurnCount >= maxLearnerTurns;
	}

	/**
	 * @return One consistent, immutable state for the UI
	 */
	public Snapshot snapshot() {
		return new Snapshot(phase, endReason, level, turns, learnerTurnCount, maxLearnerTurns,
				evaluation, errorKey, tooShort, isRetryLimitReached());
	}

	/**
	 * Adds a Learner turn without subject. In an e-mail scenario the turn
	 * gets the prefilled subject, see {@link #addLearnerTurn(String, String)}.
	 *
	 * @param text The text of the Learner
	 * @return true if the turn was added and the phase is now WAITING. false
	 *         with no change if the phase is not CONVERSATION or the text is
	 *         blank.
	 */
	public boolean addLearnerTurn(String text) {
		return addLearnerTurn(null, text);
	}

	/**
	 * Adds a Learner turn. The caller validates the subject and the text
	 * first with <code>CommTrainerInputValidator</code>. The session stores the
	 * cleaned text (<code>CommTrainerTurnText.cleanText</code>, for an
	 * e-mail <code>cleanEmailBody</code>) and the cleaned subject.
	 *
	 * @param subject The subject of the e-mail of the Learner. Ignored in a
	 *        chat scenario. In an e-mail scenario a blank subject takes the
	 *        prefilled subject {@link #nextLearnerSubject()}.
	 * @param text The text of the Learner, the body of the e-mail
	 * @return true if the turn was added and the phase is now WAITING. false
	 *         with no change if the phase is not CONVERSATION or the text is
	 *         blank.
	 */
	public boolean addLearnerTurn(String subject, String text) {
		return addLearnerTurn(subject, text, false, false);
	}

	/**
	 * Adds the transcript of a recorded Learner turn. Only in a chat
	 * scenario.
	 *
	 * @param text The transcript
	 * @param automatic true if the browser marked the recording as made in
	 *        the automatic mode. Untrusted: it only adds a hint to the
	 *        instruction of the Simulated person.
	 * @return true if the turn was added and the phase is now WAITING
	 */
	public boolean addSpokenLearnerTurn(String text, boolean automatic) {
		if (email) {
			return false;
		}
		return addLearnerTurn(null, text, true, automatic);
	}

	private boolean addLearnerTurn(String subject, String text, boolean spoken, boolean automatic) {
		String cleaned = email ? CommTrainerTurnText.cleanEmailBody(text) : CommTrainerTurnText.cleanText(text);
		if (phase != CommTrainerPhase.CONVERSATION || !StringHelper.containsNonWhitespace(cleaned)) {
			return false;
		}
		String learnerSubject = null;
		if (email) {
			learnerSubject = CommTrainerTurnText.cleanSubject(subject);
			if (learnerSubject.isEmpty()) {
				learnerSubject = nextLearnerSubject(turns);
			}
		}
		addNumberedTurn(CommTrainerSpeaker.LEARNER, cleaned, learnerSubject);
		learnerTurnCount++;
		lastLearnerTurnSpoken = spoken;
		lastLearnerTurnAutomatic = spoken && automatic;
		turnRetries = 0;
		phase = CommTrainerPhase.WAITING;
		errorKey = null;
		return true;
	}

	/**
	 * Applies the reply of the Simulated person and the action that the
	 * FacilitatorPolicy decided on the verdict of this turn. No change unless
	 * the phase is WAITING.
	 *
	 * @param reply The reply of the Simulated person, <code>null</code> is
	 *        stored as an empty string
	 * @param action The action, <code>null</code> counts as no action
	 * @return true if the conversation goes on (phase CONVERSATION), false if
	 *         it has ended or the phase was not WAITING
	 */
	public boolean applyReply(String reply, FacilitatorAction action) {
		if (phase != CommTrainerPhase.WAITING) {
			return false;
		}

		String replyText = reply == null ? "" : reply;
		FacilitatorAction a = action == null ? FacilitatorAction.none() : action;
		if (a.type() == FacilitatorAction.Type.NOT_COUNTED) {
			if (canLeaveLastLearnerTurnUncounted()) {
				leaveLastLearnerTurnUncounted(replyText);
				return true;
			}
			// typed, e-mail or above the limit: the turn counts
			a = FacilitatorAction.none();
		}
		switch (a.type()) {
			case END_ABORT -> {
				log.info("Communication Trainer session {}: the Facilitator aborts, the reply with {} characters is hidden",
						id, replyText.length());
				addFacilitatorTurn(a.text(), CommTrainerTurn.CATEGORY_ABORT);
				end(CommTrainerEndReason.ABORT);
				return false;
			}
			case END_GOAL -> {
				addReplyTurn(replyText);
				addFacilitatorTurn(a.text(), CommTrainerTurn.CATEGORY_GOAL);
				end(CommTrainerEndReason.GOAL);
				return false;
			}
			default -> {
				// SHOW_HINT, NONE and any future type: the conversation never stays in WAITING
				addReplyTurn(replyText);
				boolean lastTurn = isLastLearnerTurn();
				boolean showHint = a.type() == FacilitatorAction.Type.SHOW_HINT && !lastTurn;
				if (showHint) {
					addFacilitatorTurn(a.text(), a.generic()
							? CommTrainerTurn.CATEGORY_HINT_GENERIC : CommTrainerTurn.CATEGORY_HINT);
				}
				hintOnPreviousLearnerTurn = showHint;
				if (lastTurn) {
					end(CommTrainerEndReason.MAX_TURNS);
					return false;
				}
				phase = CommTrainerPhase.CONVERSATION;
				return true;
			}
		}
	}

	/**
	 * The last Learner turn and the reply that asks back stay in the chat
	 * with the category {@link CommTrainerTurn#CATEGORY_UNCOUNTED}.
	 * The Learner turn is given back, the hint state of the previous Learner
	 * turn stays: the next Learner turn takes the place of this one.
	 */
	private void leaveLastLearnerTurnUncounted(String replyText) {
		for (int i = turns.size(); i-- > 0; ) {
			CommTrainerTurn turn = turns.get(i);
			if (turn.speaker() == CommTrainerSpeaker.LEARNER) {
				turns.set(i, turn.withCategory(CommTrainerTurn.CATEGORY_UNCOUNTED));
				break;
			}
		}
		learnerTurnCount--;
		uncountedTurns++;
		lastTurnNumber++;
		turns.add(new CommTrainerTurn(lastTurnNumber, CommTrainerSpeaker.SIMULATED_PERSON, replyText,
				CommTrainerTurn.CATEGORY_UNCOUNTED, null, Instant.now()));
		log.info("Communication Trainer session {}: a spoken Learner turn was not understood and does not count ({} of {})",
				id, uncountedTurns, MAX_UNCOUNTED_TURNS);
		phase = CommTrainerPhase.CONVERSATION;
	}

	/**
	 * Applies the action of a late verdict of the previous Learner turn. Only
	 * in WAITING, thus after the next Learner turn and before its reply. An
	 * abort or a goal ends the conversation: the new Learner turn gets no
	 * reply. Any other action changes nothing.
	 *
	 * @param action The action that the FacilitatorPolicy decided on the late
	 *        verdict
	 * @return true if the conversation has ended. The phase is then
	 *         EVALUATING, or DONE if it was too short.
	 */
	public boolean applyLateAction(FacilitatorAction action) {
		if (phase != CommTrainerPhase.WAITING || action == null) {
			return false;
		}
		if (action.type() == FacilitatorAction.Type.END_ABORT) {
			log.info("Communication Trainer session {}: a late Facilitator verdict aborts before Learner turn {} is answered",
					id, learnerTurnCount);
			addFacilitatorTurn(action.text(), CommTrainerTurn.CATEGORY_ABORT);
			end(CommTrainerEndReason.ABORT);
			return true;
		}
		if (action.type() == FacilitatorAction.Type.END_GOAL) {
			log.info("Communication Trainer session {}: a late Facilitator verdict reports the goal before Learner turn {} is answered",
					id, learnerTurnCount);
			addFacilitatorTurn(action.text(), CommTrainerTurn.CATEGORY_GOAL);
			end(CommTrainerEndReason.GOAL);
			return true;
		}
		return false;
	}

	/**
	 * The model calls of the last Learner turn failed. Only in WAITING.
	 *
	 * @param errorKey The i18n key of the error
	 */
	public void failTurn(String errorKey) {
		if (phase != CommTrainerPhase.WAITING) {
			return;
		}
		phase = CommTrainerPhase.TURN_FAILED;
		this.errorKey = errorKey;
	}

	/**
	 * Sends the last Learner turn again. The Learner turn stays in the
	 * conversation. A retry after a failure that cost a model call counts;
	 * after the most retries the Learner can only end the conversation.
	 *
	 * @return true if the phase was TURN_FAILED and is now WAITING, false
	 *         without a change in another phase or at the retry limit
	 */
	public boolean retryLastTurn() {
		if (phase != CommTrainerPhase.TURN_FAILED) {
			return false;
		}
		if (isCountedFailure(errorKey)) {
			if (turnRetries >= maxRetries) {
				return false;
			}
			turnRetries++;
		}
		phase = CommTrainerPhase.WAITING;
		errorKey = null;
		return true;
	}

	/**
	 * The Learner ends the conversation. Allowed in CONVERSATION and
	 * TURN_FAILED, else no change. Clears the error key of a failed turn.
	 *
	 * @return true if the phase is now EVALUATING and the caller must start
	 *         the evaluation. false if the call was not allowed, or if the
	 *         conversation was too short and the phase is now DONE.
	 */
	public boolean endByLearner() {
		if (phase != CommTrainerPhase.CONVERSATION && phase != CommTrainerPhase.TURN_FAILED) {
			return false;
		}
		errorKey = null;
		end(CommTrainerEndReason.LEARNER);
		return phase == CommTrainerPhase.EVALUATING;
	}

	/**
	 * Only in EVALUATING. Phase DONE, evaluation set, error key cleared.
	 *
	 * @param e The evaluation, not <code>null</code>. Use
	 *        <code>failEvaluation</code> if there is no evaluation.
	 */
	public void applyEvaluation(CommTrainerEvaluation e) {
		Objects.requireNonNull(e, "evaluation");
		if (phase != CommTrainerPhase.EVALUATING) {
			return;
		}
		evaluation = e;
		errorKey = null;
		phase = CommTrainerPhase.DONE;
	}

	/**
	 * Only in EVALUATING. Phase DONE, error key set, no evaluation.
	 *
	 * @param errorKey The i18n key of the error
	 */
	public void failEvaluation(String errorKey) {
		if (phase != CommTrainerPhase.EVALUATING) {
			return;
		}
		evaluation = null;
		this.errorKey = errorKey;
		phase = CommTrainerPhase.DONE;
	}

	/**
	 * A retry after a failure that cost a model call counts.
	 *
	 * @return true if the evaluation failed before and the phase is now
	 *         EVALUATING again. The caller starts the evaluation. false at
	 *         the retry limit.
	 */
	public boolean retryEvaluation() {
		if (phase != CommTrainerPhase.DONE || evaluation != null || tooShort) {
			return false;
		}
		if (isCountedFailure(errorKey)) {
			if (evaluationRetries >= maxRetries) {
				return false;
			}
			evaluationRetries++;
		}
		phase = CommTrainerPhase.EVALUATING;
		errorKey = null;
		return true;
	}

	/**
	 * @return true if the last failure of a turn or of the evaluation allows
	 *         no further retry
	 */
	public boolean isRetryLimitReached() {
		if (!isCountedFailure(errorKey)) {
			return false;
		}
		if (phase == CommTrainerPhase.TURN_FAILED) {
			return turnRetries >= maxRetries;
		}
		if (phase == CommTrainerPhase.DONE && evaluation == null && !tooShort) {
			return evaluationRetries >= maxRetries;
		}
		return false;
	}

	/**
	 * @return false for a failure that cost no model call: the provider was
	 *         busy or the feature is switched off
	 */
	private static boolean isCountedFailure(String errorKey) {
		return !CommTrainerErrors.BUSY.equals(errorKey) && !CommTrainerErrors.DISABLED.equals(errorKey);
	}

	/**
	 * Checks a transcription without a change.
	 *
	 * @param nowMillis The current time
	 * @return The decision
	 */
	public VoiceCheck checkTranscription(long nowMillis) {
		if (!audioOn) {
			return VoiceCheck.AUDIO_OFF;
		}
		if (phase != CommTrainerPhase.CONVERSATION) {
			return VoiceCheck.WRONG_PHASE;
		}
		if (transcribing) {
			return VoiceCheck.BUSY;
		}
		if (lastUploadMillis >= 0 && nowMillis - lastUploadMillis < MIN_UPLOAD_INTERVAL_MS) {
			return VoiceCheck.TOO_SOON;
		}
		int forTurn = transcriptionTurn == transcriptionTurnKey() ? turnTranscriptions : 0;
		if (forTurn >= MAX_TRANSCRIPTIONS_PER_TURN || transcriptions >= MAX_TRANSCRIPTIONS) {
			return VoiceCheck.BUDGET_EXHAUSTED;
		}
		return VoiceCheck.ACCEPTED;
	}

	/**
	 * Starts and counts a transcription if {@link #checkTranscription(long)}
	 * accepts it. The caller calls {@link #endTranscription()} in a
	 * <code>finally</code> block when this method returns ACCEPTED.
	 *
	 * @param nowMillis The current time
	 * @return The decision
	 */
	public VoiceCheck beginTranscription(long nowMillis) {
		VoiceCheck check = checkTranscription(nowMillis);
		if (check == VoiceCheck.ACCEPTED) {
			transcribing = true;
			lastUploadMillis = nowMillis;
			if (transcriptionTurn != transcriptionTurnKey()) {
				transcriptionTurn = transcriptionTurnKey();
				turnTranscriptions = 0;
			}
			turnTranscriptions++;
			transcriptions++;
		}
		return check;
	}

	public void endTranscription() {
		transcribing = false;
	}

	/**
	 * The key of the transcription budget of the next Learner turn. It
	 * changes with each Learner turn, also with one that does not count: the
	 * Learner who repeats a turn that was not understood gets a new budget.
	 */
	private int transcriptionTurnKey() {
		return learnerTurnCount + uncountedTurns;
	}

	/**
	 * Counts the synthesis of a reply: once per reply, never an older reply
	 * again, at most {@link #MAX_SYNTHESES} per conversation, never without
	 * audio.
	 *
	 * @param turnNumber The number of the reply turn
	 * @return true if the reply may be synthesised now
	 */
	public boolean beginSynthesis(int turnNumber) {
		if (!audioOn || turnNumber <= lastSynthesisedTurn || syntheses >= MAX_SYNTHESES) {
			return false;
		}
		lastSynthesisedTurn = turnNumber;
		syntheses++;
		return true;
	}

	/**
	 * @return true if the conversation has a hint of the Facilitator: a
	 *         FACILITATOR turn of a hint category, also the fixed frame hint
	 *         and the generic hint with an empty text
	 */
	public boolean hasFacilitatorHint() {
		for (CommTrainerTurn turn : turns) {
			if (turn.speaker() == CommTrainerSpeaker.FACILITATOR && CommTrainerTurn.isHint(turn.category())) {
				return true;
			}
		}
		return false;
	}

	private void addNumberedTurn(CommTrainerSpeaker speaker, String text, String subject) {
		lastTurnNumber++;
		turns.add(new CommTrainerTurn(lastTurnNumber, speaker, text, null, subject, Instant.now()));
	}

	/**
	 * Adds the reply of the Simulated person. In an e-mail scenario its
	 * subject is the reply subject of the last Learner e-mail.
	 */
	private void addReplyTurn(String text) {
		String subject = null;
		if (email) {
			subject = replySubject(lastLearnerSubject());
		}
		addNumberedTurn(CommTrainerSpeaker.SIMULATED_PERSON, text, subject);
	}

	/**
	 * @return The subject of the last LEARNER turn, <code>null</code> if
	 *         there is none
	 */
	private String lastLearnerSubject() {
		for (int i = turns.size(); i-- > 0; ) {
			CommTrainerTurn turn = turns.get(i);
			if (turn.speaker() == CommTrainerSpeaker.LEARNER) {
				return turn.subject();
			}
		}
		return null;
	}

	private void addFacilitatorTurn(String text, String category) {
		turns.add(new CommTrainerTurn(lastTurnNumber, CommTrainerSpeaker.FACILITATOR, text, category));
	}

	/**
	 * Ends the conversation. With enough Learner turns the phase is
	 * EVALUATING, else DONE and too short.
	 */
	private void end(CommTrainerEndReason reason) {
		endReason = reason;
		hintOnPreviousLearnerTurn = false;
		if (learnerTurnCount >= MIN_LEARNER_TURNS_FOR_EVALUATION) {
			phase = CommTrainerPhase.EVALUATING;
		} else {
			phase = CommTrainerPhase.DONE;
			tooShort = true;
		}
	}

	/**
	 * One consistent, immutable state of the session.
	 *
	 * @param phase The phase
	 * @param endReason Why the conversation ended, <code>null</code> while it
	 *        runs
	 * @param level The slider level
	 * @param turns An immutable copy of the turns
	 * @param learnerTurnCount The number of Learner turns
	 * @param maxLearnerTurns The maximum number of Learner turns of the
	 *        scenario
	 * @param evaluation The evaluation, or <code>null</code>
	 * @param errorKey The i18n key of the last error, or <code>null</code>
	 * @param tooShort true if the conversation ended with too few Learner
	 *        turns for an evaluation
	 * @param retryLimitReached true if the failed turn or the failed
	 *        evaluation allows no further retry
	 */
	public record Snapshot(CommTrainerPhase phase, CommTrainerEndReason endReason, int level, List<CommTrainerTurn> turns,
			int learnerTurnCount, int maxLearnerTurns, CommTrainerEvaluation evaluation, String errorKey,
			boolean tooShort, boolean retryLimitReached) {

		public Snapshot {
			turns = turns == null ? List.of() : List.copyOf(turns);
		}

		/**
		 * A snapshot below the retry limit.
		 */
		public Snapshot(CommTrainerPhase phase, CommTrainerEndReason endReason, int level, List<CommTrainerTurn> turns,
				int learnerTurnCount, int maxLearnerTurns, CommTrainerEvaluation evaluation, String errorKey,
				boolean tooShort) {
			this(phase, endReason, level, turns, learnerTurnCount, maxLearnerTurns, evaluation, errorKey, tooShort, false);
		}
	}
}
