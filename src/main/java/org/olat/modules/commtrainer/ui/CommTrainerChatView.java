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
package org.olat.modules.commtrainer.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.olat.core.gui.translator.Translator;
import org.olat.core.util.StringHelper;
import org.olat.modules.commtrainer.manager.CommTrainerEmailQuote;
import org.olat.modules.commtrainer.manager.CommTrainerEvaluationParser;
import org.olat.modules.commtrainer.model.CommTrainerEndReason;
import org.olat.modules.commtrainer.model.CommTrainerErrors;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.model.CommTrainerPhase;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerSession;
import org.olat.modules.commtrainer.model.CommTrainerSpeaker;
import org.olat.modules.commtrainer.model.CommTrainerTurn;
import org.olat.modules.commtrainer.model.RubricScale;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation.CriterionFeedback;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation.Quote;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Email;

/**
 * The immutable view of the run controller of the course element "Communication Trainer".
 * Built from the scenario and one snapshot of the session, thus the request
 * thread and the pool thread of the turn runner render the same consistent
 * state.
 * <p>
 * All texts are plain text: the template escapes every one of them. The view
 * translates only i18n keys with numbers or with plain text arguments; the
 * template escapes the result as a whole.
 * <p>
 * E-mail scenario ({@link #isEmail()}): each row of the Learner and of the
 * Simulated person has an {@link EmailHeader} (sender, recipient, subject),
 * the text keeps its line breaks. {@link #getNextSubject()} is the subject
 * that the field of the next Learner e-mail shows first. The chat rows have no
 * header and render as before. The texts that name the conversation take
 * their e-mail variant with {@link #textKey(String)}. The header names the
 * Learner with the display name of the user and the card of a Learner e-mail
 * shows the portrait of the user, as the chat does. The AI roles keep the
 * role name of the scenario. The body of an e-mail renders in blocks
 * ({@link TurnRow#getBodyParts()}): a quote of an earlier e-mail as quote.
 *
 * Initial date: 2026-11-19<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerChatView {

	public static final String TYPE_PERSON = "person";
	public static final String TYPE_ME = "me";
	public static final String TYPE_HINT = "hint";
	/** The fixed hint of a frame break: the Facilitator gave no own text */
	public static final String TYPE_FRAME = "frame";
	public static final String TYPE_ABORT = "abort";
	public static final String TYPE_GOAL = "goal";
	/**
	 * The colour of the initials of a role of the scenario: the Simulated
	 * person, and the Learner in the card of an e-mail. The fixed grey of
	 * OpenOlat for persons without an own colour (guest, unknown user). Thus a
	 * role never has the colour of a real user.
	 */
	public static final String ROLE_INITIALS_CSS = "o_user_initials_grey";
	/** The initials of a name without a letter, as for an unknown user */
	static final String UNKNOWN_INITIALS = "?";
	/** A radar chart needs at least three axes with a value */
	public static final int MIN_RATED_CRITERIA = 3;
	/**
	 * Up to this number of criteria the evaluation has one radar chart, with
	 * more criteria one chart per rubric
	 */
	public static final int MAX_CRITERIA_ONE_CHART = 12;
	/**
	 * A chart of criteria with the same scale of whole values from 0 to this
	 * value shows the values; any other chart shows the position on the
	 * scale in percent
	 */
	static final int MAX_CHART_VALUE = 10;
	/** The suffix of the i18n key variant of an e-mail scenario */
	public static final String EMAIL_KEY_SUFFIX = ".email";
	/** The characters that end a sentence of the Facilitator */
	private static final String SENTENCE_END = ".!?";
	/**
	 * The i18n keys whose text names the conversation ("Gespraech") or one
	 * turn ("Beitrag"): each has a variant with {@link #EMAIL_KEY_SUFFIX} for
	 * the e-mail exchange, see {@link #textKey(String)}. One set for the run
	 * view and for the tab "Scenario" of the course editor
	 * ({@link CommTrainerScenarioView#textKey(String)}).
	 */
	public static final Set<String> EMAIL_VARIANT_KEYS = Set.of(
			// run view
			"end", "evaluation.evidence.withdrawn", "evaluation.not.observable", "evaluation.pending", "evaluation.quote",
			"evaluation.quote.unverified", "evaluation.reaction.late", "evaluation.reaction.withdrawn", "evaluation.too.short",
			"goal", "input",
			"access.notice.CONVERSATION", "access.notice.EVALUATION", "access.notice.PRIVATE", "ai.notice", "preview.notice", "send", "start", "thinking", "transcript.end",
			"transcript.title",
			"resume.continue", "resume.fresh", "resume.info", "resume.info.one", "resume.scenario.changed",
			// tab "Scenario" of the course editor
			"field.closingRule", "field.closingRule.help", "field.conversationGoal", "field.conversationGoal.help",
			"field.language", "field.maxLearnerTurns", "field.maxLearnerTurns.help",
			"instructions.evaluation", "instructions.monitor", "section.evaluation.hint", "section.facilitation",
			"section.facilitation.hint", "section.goal.hint", "section.medium.hint", "section.model.hint",
			"visibility.before", "visibility.during");

	private final CommTrainerPhase phase;
	private final boolean tooShort;
	private final CommTrainerMedium medium;
	private final String learnerName;
	/** The label of the Learner in the chat rows and in the quote bubbles of the evaluation */
	private final String learnerLabel;
	private final String learnerAddress;
	private final String simulatedPersonAddress;
	private final String nextSubject;
	private final String title;
	private final String communicationModel;
	private final String setting;
	private final String learnerBriefing;
	private final String goal;
	private final String simulatedPersonName;
	private final String turnCounter;
	private final List<TurnRow> turns;
	private final String errorText;
	private final boolean retryAvailable;
	private final String endText;
	private final String earlyAbortText;
	private final boolean evaluationAvailable;
	private final String summary;
	private final String simulatedPersonView;
	private final String nextTask;
	private final List<CriterionRow> criteria;
	private final List<CriteriaChart> criteriaCharts;

	private CommTrainerChatView(CommTrainerScenario scenario, CommTrainerSession.Snapshot snapshot, Translator translator,
			String learnerDisplayName, Translator scenarioTranslator) {
		phase = snapshot == null ? null : snapshot.phase();
		tooShort = snapshot != null && snapshot.tooShort();
		title = text(scenario.title());
		communicationModel = text(scenario.communicationModel());
		setting = text(scenario.setting());
		learnerBriefing = text(scenario.learnerBriefing());
		goal = text(scenario.conversationGoal());
		simulatedPersonName = simulatedPersonName(scenario);
		medium = scenario.medium();
		Email email = scenario.isEmailMedium() ? scenario.email() : null;
		// the e-mail header shows the real name of the user, as the chat shows the
		// portrait of the user; the AI roles keep the role name of the scenario
		learnerName = StringHelper.containsNonWhitespace(learnerDisplayName) && email != null
				? learnerDisplayName.trim() : emailLearnerName(scenario);
		learnerLabel = translator.translate("role.learner");
		learnerAddress = email == null ? "" : text(email.learnerAddress());
		simulatedPersonAddress = email == null ? "" : text(email.simulatedPersonAddress());
		nextSubject = email == null || snapshot == null ? "" : text(CommTrainerSession.nextLearnerSubject(snapshot.turns()));

		if (snapshot == null) {
			turnCounter = "";
			turns = List.of();
			errorText = "";
			retryAvailable = false;
			endText = "";
			earlyAbortText = "";
			evaluationAvailable = false;
			summary = "";
			simulatedPersonView = "";
			nextTask = "";
			criteria = List.of();
			criteriaCharts = List.of();
		} else {
			turnCounter = turnCounter(snapshot, medium, translator);
			EmailParties parties = email == null ? null
					: new EmailParties(learnerName, learnerAddress, simulatedPersonName, simulatedPersonAddress);
			turns = turnRows(snapshot.turns(), simulatedPersonName, parties, translator,
					scenarioTranslator == null ? translator : scenarioTranslator);
			errorText = errorText(snapshot, medium, translator);
			retryAvailable = !snapshot.retryLimitReached();
			endText = endText(snapshot.endReason(), medium, translator);
			earlyAbortText = earlyAbortText(snapshot, translator);
			CommTrainerEvaluation evaluation = snapshot.evaluation();
			evaluationAvailable = evaluation != null;
			summary = evaluation == null ? "" : text(evaluation.summary());
			simulatedPersonView = evaluation == null ? "" : text(evaluation.simulatedPersonView());
			nextTask = evaluation == null ? "" : text(evaluation.nextTask());
			Map<String,Criterion> scenarioCriteria = criteriaById(scenario);
			criteria = evaluation == null ? List.of()
					: criterionRows(evaluation.criteria(), scenarioCriteria, snapshot.turns(), medium, translator);
			criteriaCharts = evaluation == null ? List.of()
					: CriteriaChart.of(evaluation.criteria(), scenarioCriteria, translator);
		}
	}

	/**
	 * @param scenario The scenario, not <code>null</code>
	 * @param snapshot The state of the session, <code>null</code> for the
	 *        briefing before the conversation starts
	 * @param translator The translator of the run controller
	 * @return The view
	 */
	public static CommTrainerChatView of(CommTrainerScenario scenario, CommTrainerSession.Snapshot snapshot, Translator translator) {
		return new CommTrainerChatView(scenario, snapshot, translator, null, null);
	}

	/**
	 * @param learnerDisplayName The display name of the user, the Learner in
	 *        the header of an e-mail. <code>null</code> or blank for the role
	 *        name of the scenario. Only for the display.
	 * @return The view
	 */
	public static CommTrainerChatView of(CommTrainerScenario scenario, CommTrainerSession.Snapshot snapshot, Translator translator,
			String learnerDisplayName) {
		return new CommTrainerChatView(scenario, snapshot, translator, learnerDisplayName, null);
	}

	/**
	 * @param scenarioTranslator The translator in the language of the
	 *        scenario, for the fixed hints of the Facilitator: they are part
	 *        of the conversation and follow its language, not the language
	 *        of the user interface. <code>null</code> for the translator of
	 *        the run controller.
	 * @return The view
	 */
	public static CommTrainerChatView of(CommTrainerScenario scenario, CommTrainerSession.Snapshot snapshot, Translator translator,
			String learnerDisplayName, Translator scenarioTranslator) {
		return new CommTrainerChatView(scenario, snapshot, translator, learnerDisplayName, scenarioTranslator);
	}

	/**
	 * @return The i18n key of the medium of the scenario, shown above the
	 *         task: <code>channel.text</code> or <code>channel.email</code>
	 */
	public String getMediumKey() {
		return medium == CommTrainerMedium.EMAIL ? "channel.email" : "channel.text";
	}

	/**
	 * @return true if the Learner can write the next e-mail now: an e-mail
	 *         scenario in the phase CONVERSATION. Not while the reply is
	 *         pending and not after the end.
	 */
	public boolean isReplyAvailable() {
		return isEmail() && phase == CommTrainerPhase.CONVERSATION;
	}

	/**
	 * @return The index in {@link #getTurns()} of the newest e-mail of the
	 *         Simulated person, -1 if there is none: then the Learner writes
	 *         the first e-mail (button "New e-mail")
	 */
	public int getLastReceivedIndex() {
		for (int i = turns.size(); i-- > 0; ) {
			TurnRow row = turns.get(i);
			if (row.isPerson() && row.isEmail()) {
				return i;
			}
		}
		return -1;
	}

	public boolean isBriefing() {
		return phase == null;
	}

	public boolean isConversation() {
		return phase == CommTrainerPhase.CONVERSATION;
	}

	public boolean isWaiting() {
		return phase == CommTrainerPhase.WAITING;
	}

	public boolean isTurnFailed() {
		return phase == CommTrainerPhase.TURN_FAILED;
	}

	public boolean isEvaluating() {
		return phase == CommTrainerPhase.EVALUATING;
	}

	public boolean isDone() {
		return phase == CommTrainerPhase.DONE;
	}

	/**
	 * @return true after the end of the conversation: the transcript shows
	 *         its end line
	 */
	public boolean isEnded() {
		return phase == CommTrainerPhase.EVALUATING || phase == CommTrainerPhase.DONE;
	}

	public boolean isTooShort() {
		return tooShort;
	}

	/**
	 * @return The medium of the shown scenario, "chat" or "email"
	 */
	public String getMedium() {
		return medium.code();
	}

	/**
	 * @return true for an e-mail scenario: the turns are e-mails with a
	 *         header, see {@link TurnRow#getEmail()}, and never with voice
	 */
	public boolean isEmail() {
		return medium == CommTrainerMedium.EMAIL;
	}

	/**
	 * The i18n key of a text that names the conversation, in the medium of
	 * the scenario. The template translates with it, for example
	 * <code>$r.translate($view.textKey("start"))</code>.
	 *
	 * @param key An i18n key of the run view
	 * @return In an e-mail scenario the e-mail variant
	 *         (<code>key.email</code>) of a key of
	 *         {@link #EMAIL_VARIANT_KEYS}, else the key itself
	 */
	public String textKey(String key) {
		return textKey(medium, key);
	}

	/**
	 * @param medium The medium of the scenario, <code>null</code> counts as
	 *        chat
	 * @param key An i18n key of the run view
	 * @return The e-mail variant of a key of {@link #EMAIL_VARIANT_KEYS} for
	 *         the e-mail medium, else the key itself
	 */
	static String textKey(CommTrainerMedium medium, String key) {
		if (medium == CommTrainerMedium.EMAIL && key != null && EMAIL_VARIANT_KEYS.contains(key)) {
			return key + EMAIL_KEY_SUFFIX;
		}
		return key;
	}

	/**
	 * @return The name of the Learner in the header of an e-mail (a role or a
	 *         function), an empty string in a chat scenario
	 */
	public String getLearnerName() {
		return learnerName;
	}

	/**
	 * @return The label of the Learner above the own chat rows and the quote
	 *         bubbles of the evaluation, as the chat rows name the Learner
	 */
	public String getLearnerLabel() {
		return learnerLabel;
	}

	/**
	 * @return The e-mail address of the Learner, an empty string in a chat
	 *         scenario
	 */
	public String getLearnerAddress() {
		return learnerAddress;
	}

	/**
	 * @return The e-mail address of the Simulated person, an empty string in
	 *         a chat scenario
	 */
	public String getSimulatedPersonAddress() {
		return simulatedPersonAddress;
	}

	/**
	 * @return The subject that the field of the next Learner e-mail shows
	 *         first: "Re: " and the subject of the last e-mail. An empty
	 *         string in a chat scenario and before the start.
	 */
	public String getNextSubject() {
		return nextSubject;
	}

	public String getTitle() {
		return title;
	}

	public String getCommunicationModel() {
		return communicationModel;
	}

	public String getSetting() {
		return setting;
	}

	public String getLearnerBriefing() {
		return learnerBriefing;
	}

	public String getGoal() {
		return goal;
	}

	public String getSimulatedPersonName() {
		return simulatedPersonName;
	}


	public String getTurnCounter() {
		return turnCounter;
	}

	public List<TurnRow> getTurns() {
		return turns;
	}

	public String getErrorText() {
		return errorText;
	}

	/**
	 * @return false at the retry limit of a failed turn or of a failed
	 *         evaluation: the view offers no retry
	 */
	public boolean isRetryAvailable() {
		return retryAvailable;
	}

	public String getEndText() {
		return endText;
	}

	/**
	 * @return The note of the end view after an abort that came too early for
	 *         an evaluation: the reason of the abort as the Facilitator wrote
	 *         it. An empty string in all other cases, then the note "too
	 *         short" applies.
	 */
	public String getEarlyAbortText() {
		return earlyAbortText;
	}

	/**
	 * @return The summary of the Facilitator, an empty string if the
	 *         scenario has no summary or the evaluation has none
	 */
	public String getSummary() {
		return summary;
	}

	/**
	 * @return How the conversation came across to the Simulated person, an
	 *         empty string if the scenario has no such block
	 */
	public String getSimulatedPersonView() {
		return simulatedPersonView;
	}

	/**
	 * @return The task for the next conversation, an empty string if the
	 *         scenario has no such block
	 */
	public String getNextTask() {
		return nextTask;
	}

	public boolean isEvaluationAvailable() {
		return evaluationAvailable;
	}

	/**
	 * @return true if the evaluation has a conclusion: how the conversation
	 *         came across to the Simulated person, or the task for the next
	 *         conversation. The end view shows the conclusion in its own
	 *         panel, never an empty one.
	 */
	public boolean isConclusionAvailable() {
		return !simulatedPersonView.isEmpty() || !nextTask.isEmpty();
	}

	public List<CriterionRow> getCriteria() {
		return criteria;
	}

	/**
	 * @return The radar charts above the criteria, see
	 *         {@link CriteriaChart#of(List, Map, Translator)}: empty without an
	 *         evaluation or without a chart with
	 *         {@link #MIN_RATED_CRITERIA} rated criteria
	 */
	public List<CriteriaChart> getCriteriaCharts() {
		return criteriaCharts;
	}

	/**
	 * @return The criteria of the scenario by their id
	 */
	private static Map<String,Criterion> criteriaById(CommTrainerScenario scenario) {
		Map<String,Criterion> map = new HashMap<>();
		if (scenario.criteria() != null) {
			for (Criterion criterion : scenario.criteria()) {
				if (criterion != null && criterion.id() != null) {
					map.putIfAbsent(criterion.id(), criterion);
				}
			}
		}
		return map;
	}

	/**
	 * @return The scale of the criterion of a feedback: the scale of the
	 *         criterion of the scenario, the levels of the feedback if the
	 *         scenario has no such criterion
	 */
	static RubricScale scaleOf(CriterionFeedback feedback, Map<String,Criterion> scenarioCriteria) {
		Criterion criterion = scenarioCriteria.get(feedback.criterionId());
		return criterion == null ? RubricScale.ofLevels(4) : criterion.scaleOrDefault();
	}

	/**
	 * @return The trimmed name of the Simulated person, an empty string if the
	 *         scenario has none
	 */
	static String simulatedPersonName(CommTrainerScenario scenario) {
		return scenario == null || scenario.simulatedPerson() == null ? "" : text(scenario.simulatedPerson().name());
	}

	/**
	 * @return The trimmed sender name of the Learner in an e-mail scenario (a
	 *         role or a function), an empty string in a chat scenario or if
	 *         the scenario has none
	 */
	static String emailLearnerName(CommTrainerScenario scenario) {
		if (scenario == null || !scenario.isEmailMedium() || scenario.email() == null) {
			return "";
		}
		return text(scenario.email().learnerName());
	}

	/**
	 * The initials of a name with the rule of the OpenOlat user initials: the
	 * first letter of the first name and the first letter of the last name.
	 * The Simulated person has one name field, thus the first word counts as
	 * the first name and the last word as the last name. A name of one word
	 * gives one letter. A word starts at its first letter: "(Robin" gives "R".
	 * A word without a letter does not count.
	 * <p>
	 * The portrait renders the initials as HTML without escaping: the result
	 * has letters only.
	 *
	 * @param name The name, can be <code>null</code>
	 * @return The initials in upper case, an empty string for a name without
	 *         a letter
	 */
	static String initials(String name) {
		if (name == null) {
			return "";
		}
		String first = null;
		String last = null;
		for (String word : name.split("[\\s\\p{Z}]+")) {
			String letter = firstLetter(word);
			if (letter != null) {
				if (first == null) {
					first = letter;
				} else {
					last = letter;
				}
			}
		}
		if (first == null) {
			return "";
		}
		String initials = last == null ? first : first + last;
		return initials.toUpperCase(Locale.ROOT);
	}

	/**
	 * @return The initials for the portrait: {@link #initials(String)}, or
	 *         "?" for a name without a letter, as OpenOlat shows an unknown
	 *         user
	 */
	static String portraitInitials(String name) {
		String initials = initials(name);
		return initials.isEmpty() ? UNKNOWN_INITIALS : initials;
	}

	private static String firstLetter(String word) {
		for (int i = 0; i < word.length(); ) {
			int codePoint = word.codePointAt(i);
			if (Character.isLetter(codePoint)) {
				return new String(Character.toChars(codePoint));
			}
			i += Character.charCount(codePoint);
		}
		return null;
	}

	/**
	 * The counter names the Learner turns that are sent, in every phase: "3
	 * of 6" while the Learner writes the fourth turn and after the end of a
	 * conversation with three turns alike.
	 */
	private static String turnCounter(CommTrainerSession.Snapshot snapshot, CommTrainerMedium medium, Translator translator) {
		String key = medium == CommTrainerMedium.EMAIL ? "turn.counter.email" : "turn.counter";
		return translator.translate(key, Integer.toString(snapshot.learnerTurnCount()),
				Integer.toString(snapshot.maxLearnerTurns()));
	}

	/**
	 * One row per turn. A turn with a blank text has no row: the Facilitator
	 * turn of an abort or a goal can be blank, the end text then explains the
	 * end. Exception: a Facilitator hint with a blank text is the frame hint
	 * of the FacilitatorPolicy or the generic hint of the hidden-text filter
	 * and shows a fixed text.
	 * <p>
	 * In an e-mail scenario the rows of the Learner and of the Simulated
	 * person have the header of the e-mail; the text keeps its line breaks.
	 *
	 * @param parties The names and addresses of an e-mail scenario,
	 *        <code>null</code> for the chat
	 */
	private static List<TurnRow> turnRows(List<CommTrainerTurn> turns, String personName, EmailParties parties,
			Translator translator, Translator scenarioTranslator) {
		List<TurnRow> rows = new ArrayList<>(turns.size());
		String learnerLabel = translator.translate("role.learner");
		String facilitatorLabel = translator.translate("role.facilitator");
		// the e-mail that the next Learner e-mail answers: only its lines are a quote
		String lastPersonText = null;
		for (CommTrainerTurn turn : turns) {
			if (turn == null || turn.speaker() == null) {
				continue;
			}
			if (!StringHelper.containsNonWhitespace(turn.text())) {
				if (turn.speaker() == CommTrainerSpeaker.FACILITATOR && CommTrainerTurn.CATEGORY_HINT.equals(turn.category())) {
					rows.add(new TurnRow(TYPE_FRAME, facilitatorLabel, scenarioTranslator.translate("hint.frame", personName)));
				} else if (turn.speaker() == CommTrainerSpeaker.FACILITATOR
						&& CommTrainerTurn.CATEGORY_HINT_GENERIC.equals(turn.category())) {
					// the hidden-text filter blocked the hint of the model
					rows.add(new TurnRow(TYPE_HINT, facilitatorLabel, scenarioTranslator.translate("hint.generic", personName)));
				}
				continue;
			}
			if (turn.speaker() == CommTrainerSpeaker.LEARNER) {
				EmailHeader header = parties == null ? null : new EmailHeader(parties.learnerName(),
						parties.learnerAddress(), parties.personName(), parties.personAddress(), text(turn.subject()));
				rows.add(new TurnRow(TYPE_ME, learnerLabel, text(turn.text()), header, lastPersonText, turn.isUncounted(),
						turn.number()));
			} else if (turn.speaker() == CommTrainerSpeaker.SIMULATED_PERSON) {
				EmailHeader header = parties == null ? null : new EmailHeader(parties.personName(),
						parties.personAddress(), parties.learnerName(), parties.learnerAddress(), text(turn.subject()));
				rows.add(new TurnRow(TYPE_PERSON, personName, text(turn.text()), header, null, turn.isUncounted(), turn.number()));
				lastPersonText = turn.text();
			} else {
				rows.add(new TurnRow(facilitatorType(turn.category()), facilitatorLabel, text(turn.text())));
			}
		}
		return List.copyOf(rows);
	}

	private static String facilitatorType(String category) {
		if (CommTrainerTurn.CATEGORY_ABORT.equals(category)) {
			return TYPE_ABORT;
		}
		if (CommTrainerTurn.CATEGORY_GOAL.equals(category)) {
			return TYPE_GOAL;
		}
		return TYPE_HINT;
	}

	/**
	 * The error text of a failed turn or of a failed evaluation: the text of
	 * the stored key if it is a key of the turn runner for the phase
	 * ({@link CommTrainerErrors}), else the general text of the
	 * phase. Thus only fixed texts reach the page, never an unknown key or
	 * the message of an exception. At the retry limit the text says that no
	 * retry is left, in the medium of the scenario.
	 */
	private static String errorText(CommTrainerSession.Snapshot snapshot, CommTrainerMedium medium,
			Translator translator) {
		String key = snapshot.errorKey();
		boolean email = medium == CommTrainerMedium.EMAIL;
		if (snapshot.phase() == CommTrainerPhase.TURN_FAILED) {
			if (snapshot.retryLimitReached()) {
				return translator.translate(email ? "error.retry.limit.turn.email" : "error.retry.limit.turn");
			}
			return translator.translate(CommTrainerErrors.isTurnError(key) ? key : CommTrainerErrors.TURN_FAILED);
		}
		if (snapshot.phase() == CommTrainerPhase.DONE && snapshot.evaluation() == null && !snapshot.tooShort()) {
			if (snapshot.retryLimitReached()) {
				return translator.translate(email ? "error.retry.limit.evaluation.email" : "error.retry.limit.evaluation");
			}
			return translator.translate(CommTrainerErrors.isEvaluationError(key) ? key : CommTrainerErrors.EVALUATION);
		}
		return "";
	}

	/**
	 * An abort on a Learner turn before
	 * <code>CommTrainerSession.MIN_LEARNER_TURNS_FOR_EVALUATION</code> ends the
	 * conversation without an evaluation. The end view then names the reason
	 * of the abort, the text of the last abort turn of the Facilitator, not
	 * "too short".
	 *
	 * @return The note, an empty string if the conversation was not ended by
	 *         such an abort
	 */
	static String earlyAbortText(CommTrainerSession.Snapshot snapshot, Translator translator) {
		if (!snapshot.tooShort() || snapshot.endReason() != CommTrainerEndReason.ABORT) {
			return "";
		}
		String explanation = "";
		List<CommTrainerTurn> turns = snapshot.turns();
		for (int i = turns.size(); i-- > 0; ) {
			CommTrainerTurn turn = turns.get(i);
			if (turn != null && turn.speaker() == CommTrainerSpeaker.FACILITATOR
					&& CommTrainerTurn.CATEGORY_ABORT.equals(turn.category())) {
				explanation = text(turn.text());
				break;
			}
		}
		if (explanation.isEmpty()) {
			return translator.translate("evaluation.aborted.early.noreason");
		}
		if (SENTENCE_END.indexOf(explanation.charAt(explanation.length() - 1)) < 0) {
			explanation = explanation + ".";
		}
		return translator.translate("evaluation.aborted.early", explanation);
	}

	/**
	 * A fixed text for each end reason. The text of the Facilitator, if any,
	 * is the last row of the conversation.
	 */
	private static String endText(CommTrainerEndReason reason, CommTrainerMedium medium, Translator translator) {
		if (reason == null) {
			return "";
		}
		if (medium == CommTrainerMedium.EMAIL) {
			return switch (reason) {
				case GOAL -> translator.translate("end.goal.email");
				case ABORT -> translator.translate("end.abort.email");
				case LEARNER -> translator.translate("end.learner.email");
				case MAX_TURNS -> translator.translate("end.max.turns.email");
			};
		}
		return switch (reason) {
			case GOAL -> translator.translate("end.goal");
			case ABORT -> translator.translate("end.abort");
			case LEARNER -> translator.translate("end.learner");
			case MAX_TURNS -> translator.translate("end.max.turns");
		};
	}

	/**
	 * The Learner sees no turn numbers, only the counter of the own turns.
	 * Thus a quote names the own turn: the first Learner turn is 1, the
	 * second 2, independent of the global turn number of the transcript. A
	 * turn that does not count has no ordinal, as the counter does not count
	 * it: the label of a quote and the counter name the same turn.
	 *
	 * @return The map from the global turn number of a counted Learner turn to
	 *         its ordinal among the counted Learner turns, starting at 1
	 */
	static Map<Integer,Integer> learnerOrdinals(List<CommTrainerTurn> turns) {
		Map<Integer,Integer> ordinals = new HashMap<>();
		if (turns == null) {
			return ordinals;
		}
		int ordinal = 0;
		for (CommTrainerTurn turn : turns) {
			if (turn != null && turn.speaker() == CommTrainerSpeaker.LEARNER && !turn.isUncounted()) {
				ordinals.putIfAbsent(Integer.valueOf(turn.number()), Integer.valueOf(++ordinal));
			}
		}
		return ordinals;
	}

	/**
	 * A withdrawn level of a reaction criterion has one of two texts: the
	 * event came only after the last Learner turn (no chance to react), or
	 * no quote after the event supports the level.
	 */
	/**
	 * @return The text key of a withdrawn level: of a reaction criterion
	 *         without a chance or without evidence after the event, of
	 *         another criterion without a verified quote
	 */
	static String withdrawnKey(CriterionFeedback feedback, List<CommTrainerTurn> turns) {
		if (!feedback.reaction()) {
			return "evaluation.evidence.withdrawn";
		}
		return CommTrainerEvaluationParser.eventAfterLastLearnerTurn(feedback, turns)
				? "evaluation.reaction.late" : "evaluation.reaction.withdrawn";
	}

	private static List<CriterionRow> criterionRows(List<CriterionFeedback> feedbacks,
			Map<String,Criterion> scenarioCriteria, List<CommTrainerTurn> turns, CommTrainerMedium medium,
			Translator translator) {
		Map<Integer,Integer> learnerOrdinals = learnerOrdinals(turns);
		List<CriterionRow> rows = new ArrayList<>(feedbacks.size());
		for (CriterionFeedback feedback : feedbacks) {
			if (feedback == null) {
				continue;
			}
			String levelLine;
			String levelNote = "";
			if (feedback.levelWithdrawn()) {
				String key = withdrawnKey(feedback, turns);
				levelLine = translator.translate(textKey(medium, key));
			} else if (feedback.level() == null) {
				levelLine = translator.translate(textKey(medium, "evaluation.not.observable"));
			} else {
				levelLine = levelLine(feedback, scaleOf(feedback, scenarioCriteria), translator);
			}
			if (feedback.spelling() && feedback.level() != null && !feedback.levelWithdrawn()) {
				// the parser sets the level of a spelling criterion from the number of its verified findings
				levelNote = translator.translate("evaluation.spelling.count", Integer.toString(feedback.findings().size()));
			}

			List<QuoteRow> quotes = new ArrayList<>(feedback.quotes().size());
			for (Quote q : feedback.quotes()) {
				String quoteText = text(q.text());
				if (quoteText.isEmpty()) {
					continue;
				}
				boolean verified = q.verified();
				Integer learnerTurn = q.turn() == null ? null : learnerOrdinals.get(q.turn());
				String label = verified && learnerTurn != null
						? translator.translate(textKey(medium, "evaluation.quote"), learnerTurn.toString())
						: "";
				quotes.add(new QuoteRow(quoteText, label, verified));
			}
			List<FindingRow> findings = feedback.findings().stream()
					.map(finding -> new FindingRow(text(finding.wrong()), text(finding.correct())))
					.toList();

			QuoteRow first = quotes.isEmpty() ? null : quotes.get(0);
			rows.add(new CriterionRow(text(feedback.criterionName()), levelLine, text(feedback.assessment()),
					first == null ? "" : first.text(),
					text(feedback.suggestion()), text(feedback.betterWording()), quotes, findings, levelNote));
		}
		return List.copyOf(rows);
	}

	/**
	 * @param feedback A feedback with a level
	 * @param scale The scale of the criterion
	 * @return The value of the level on the scale of the criterion, with the
	 *         range of the scale and the text of the level if it has one
	 */
	static String levelLine(CriterionFeedback feedback, RubricScale scale, Translator translator) {
		int level = feedback.level().intValue();
		Double value = scale.value(level);
		String shown = value == null ? Integer.toString(level) : RubricScale.format(value.doubleValue());
		String min = RubricScale.format(scale.min());
		String max = RubricScale.format(scale.max());
		if (StringHelper.containsNonWhitespace(feedback.levelText())) {
			return translator.translate("evaluation.level", shown, min, max, text(feedback.levelText()));
		}
		return translator.translate("evaluation.level.only", shown, min, max);
	}

	/**
	 * @return The trimmed text, an empty string for <code>null</code> or a
	 *         blank text. The template tests a text with <code>#if</code>, an
	 *         empty string renders no block.
	 */
	private static String text(String value) {
		return StringHelper.containsNonWhitespace(value) ? value.trim() : "";
	}

	/**
	 * The names and addresses of an e-mail scenario.
	 */
	private record EmailParties(String learnerName, String learnerAddress, String personName, String personAddress) {
		//
	}

	/**
	 * The header of one e-mail. All values are plain text, never
	 * <code>null</code>; the template escapes them.
	 *
	 * @param senderName The name of the sender ("Von")
	 * @param senderAddress The e-mail address of the sender
	 * @param recipientName The name of the recipient ("An")
	 * @param recipientAddress The e-mail address of the recipient
	 * @param subject The subject ("Betreff")
	 */
	public record EmailHeader(String senderName, String senderAddress, String recipientName, String recipientAddress,
			String subject) {

		public String getSenderName() {
			return senderName;
		}

		public String getSenderAddress() {
			return senderAddress;
		}

		public String getRecipientName() {
			return recipientName;
		}

		public String getRecipientAddress() {
			return recipientAddress;
		}

		public String getSubject() {
			return subject;
		}
	}

	/**
	 * One row of the conversation.
	 *
	 * @param type <code>person</code>, <code>me</code>, <code>hint</code>,
	 *        <code>frame</code>, <code>abort</code> or <code>goal</code>
	 * @param label The visible name of the speaker
	 * @param text The plain text of the turn. The body of an e-mail keeps its
	 *        line breaks <code>\n</code>.
	 * @param email The header of the e-mail of a <code>person</code> or
	 *        <code>me</code> row in an e-mail scenario, else
	 *        <code>null</code>
	 * @param uncounted true for a spoken Learner turn that was not
	 *        understood and for the reply that asks back: the row says that
	 *        it does not count
	 * @param number The number of the turn of a <code>person</code> or
	 *        <code>me</code> row, 0 for a Facilitator row. The replay of the
	 *        audio finds the row of a turn by this number.
	 */
	public record TurnRow(String type, String label, String text, EmailHeader email, String quotedText, boolean uncounted,
			int number) {

		/**
		 * A row without turn number.
		 */
		public TurnRow(String type, String label, String text, EmailHeader email, String quotedText, boolean uncounted) {
			this(type, label, text, email, quotedText, uncounted, 0);
		}

		/**
		 * A counted row.
		 */
		public TurnRow(String type, String label, String text, EmailHeader email, String quotedText) {
			this(type, label, text, email, quotedText, false);
		}

		/**
		 * A row without e-mail header: a chat row or a Facilitator row.
		 */
		public TurnRow(String type, String label, String text) {
			this(type, label, text, null, null);
		}

		/**
		 * A row that quotes no earlier e-mail.
		 */
		public TurnRow(String type, String label, String text, EmailHeader email) {
			this(type, label, text, email, null);
		}

		public String getType() {
			return type;
		}

		public int getNumber() {
			return number;
		}

		/**
		 * @return true if the turn of the row does not count
		 */
		public boolean isUncounted() {
			return uncounted;
		}

		/**
		 * @return The header of the e-mail, <code>null</code> for a chat row
		 *         and a Facilitator row
		 */
		public EmailHeader getEmail() {
			return email;
		}

		/**
		 * @return true if the row is an e-mail with a header
		 */
		public boolean isEmail() {
			return email != null;
		}

		/**
		 * @return true for a row of the Simulated person: the row shows the
		 *         initials portrait of the Simulated person
		 */
		public boolean isPerson() {
			return TYPE_PERSON.equals(type);
		}

		/**
		 * @return true for a row of the Learner: the row shows the portrait
		 *         of the Learner
		 */
		public boolean isMe() {
			return TYPE_ME.equals(type);
		}

		/**
		 * @return true for a row of the Facilitator (hint, frame hint, abort
		 *         or goal): the row is a message box, without a portrait
		 */
		public boolean isFacilitator() {
			return !isPerson() && !isMe();
		}

		/**
		 * The message box of a Facilitator row. The <code>_with_icon</code>
		 * boxes of OpenOlat show their standard icon; the label of the row
		 * names the Facilitator.
		 * <p>
		 * The turn stores only its category, not the reason of the verdict.
		 * Thus a hint for a missed focus criterion and a normal hint share
		 * the box "important" (owner decision 1.12.2026: not the tip box).
		 *
		 * @return The CSS classes of the message box, an empty string for the
		 *         rows of the Simulated person and the Learner
		 */
		public String getBoxCss() {
			if (type == null) {
				return "";
			}
			return switch (type) {
				case TYPE_HINT -> "o_important_with_icon";
				case TYPE_FRAME -> "o_warning_with_icon";
				case TYPE_ABORT -> "o_error_with_icon";
				case TYPE_GOAL -> "o_success_with_icon";
				default -> "";
			};
		}

		public String getLabel() {
			return label;
		}

		public String getText() {
			return text;
		}

		/**
		 * @return The body of an e-mail in blocks: each run of lines of the
		 *         quoted earlier e-mail is one quote block, the other lines
		 *         are text blocks. Plain text, the template escapes it.
		 */
		public List<BodyPart> getBodyParts() {
			return bodyParts(text, quotedText);
		}
	}

	/**
	 * The blocks of an e-mail body. A block holds no empty line at its start
	 * or end: a text block in <code>pre-wrap</code> swallows a trailing line
	 * break, thus the empty lines before a quote disappeared while the ones
	 * after it showed (browser check 1.12.2026). The empty lines between two
	 * blocks become the gap of the second block, which the template shows as
	 * one space of a line.
	 * <p>
	 * A quote line is a line that starts with "&gt;" and holds, after the
	 * mark, a line of the quoted earlier e-mail or nothing. Any other line
	 * that starts with "&gt;" is own text of the writer (browser check
	 * 1.12.2026).
	 *
	 * @param text The body of an e-mail, can be <code>null</code>
	 * @param quotedText The body of the earlier e-mail that this e-mail
	 *        answers, <code>null</code> if it quotes none
	 * @return The blocks of the body in order, empty for a blank body
	 */
	static List<BodyPart> bodyParts(String text, String quotedText) {
		if (!StringHelper.containsNonWhitespace(text)) {
			return List.of();
		}
		Set<String> quotedLines = CommTrainerEmailQuote.answeredLines(quotedText);
		List<BodyPart> parts = new ArrayList<>();
		List<String> block = new ArrayList<>();
		boolean quote = false;
		boolean gap = false;
		int emptyLines = 0;
		for (String line : text.split("\n", -1)) {
			if (line.isBlank()) {
				emptyLines++;
				continue;
			}
			boolean quoteLine = CommTrainerEmailQuote.isVerifiedQuoteLine(line, quotedLines);
			if (quoteLine != quote && !block.isEmpty()) {
				parts.add(new BodyPart(quote, String.join("\n", block), gap));
				block.clear();
				gap = emptyLines > 0;
			} else if (block.isEmpty()) {
				// empty lines at the start of the body are no gap
				gap = false;
			} else {
				for (int i = 0; i < emptyLines; i++) {
					block.add("");
				}
			}
			emptyLines = 0;
			quote = quoteLine;
			block.add(line);
		}
		if (!block.isEmpty()) {
			parts.add(new BodyPart(quote, String.join("\n", block), gap));
		}
		return List.copyOf(parts);
	}

	/**
	 * One block of the body of an e-mail.
	 *
	 * @param quote true for a run of quote lines of an earlier e-mail
	 * @param text The plain text of the block with its line breaks, no empty
	 *        line at its start or end
	 * @param gap true if empty lines separate the block from the block before
	 */
	public record BodyPart(boolean quote, String text, boolean gap) {

		public boolean isQuote() {
			return quote;
		}

		public String getText() {
			return text;
		}

		public boolean isGap() {
			return gap;
		}
	}

	/**
	 * The evaluation of one criterion. The text fields are never
	 * <code>null</code>, blank fields are empty strings.
	 *
	 * @param name The name of the criterion
	 * @param levelLine The level with its level text, or "not observable"
	 * @param assessment The assessment
	 * @param quote The first quote, verified or not
	 * @param suggestion The improvement suggestion
	 * @param betterWording The alternative wording
	 * @param quotes All quotes, 0 to 2, each with its label and whether it is
	 *        verified
	 * @param findings The verified spelling findings of a spelling criterion,
	 *        else empty
	 */
	public record CriterionRow(String name, String levelLine, String assessment, String quote,
			String suggestion, String betterWording, List<QuoteRow> quotes,
			List<FindingRow> findings, String levelNote) {

		public CriterionRow {
			quotes = quotes == null ? List.of() : List.copyOf(quotes);
			findings = findings == null ? List.of() : List.copyOf(findings);
			levelNote = levelNote == null ? "" : levelNote;
		}

		/**
		 * @return A note under the level line: for a spelling criterion with a
		 *         level, how Java derived the level. Else an empty string.
		 */
		public String getLevelNote() {
			return levelNote;
		}

		public List<QuoteRow> getQuotes() {
			return quotes;
		}

		public List<FindingRow> getFindings() {
			return findings;
		}

		public String getName() {
			return name;
		}

		public String getLevelLine() {
			return levelLine;
		}

		public String getAssessment() {
			return assessment;
		}

		public String getQuote() {
			return quote;
		}

		public String getSuggestion() {
			return suggestion;
		}

		public String getBetterWording() {
			return betterWording;
		}
	}

	/**
	 * One quote of a criterion. Plain text, the template escapes it.
	 *
	 * @param text The quote
	 * @param label The reference to the Learner's own turn of a verified
	 *        quote, else empty
	 * @param verified true if Java found the quote in a Learner turn
	 */
	public record QuoteRow(String text, String label, boolean verified) {

		public String getText() {
			return text;
		}

		public String getLabel() {
			return label;
		}

		public boolean isVerified() {
			return verified;
		}
	}

	/**
	 * One verified spelling finding. Plain text, the template escapes it.
	 *
	 * @param wrong The wrong form as the Learner wrote it
	 * @param correct The correct form
	 */
	public record FindingRow(String wrong, String correct) {

		public String getWrong() {
			return wrong;
		}

		public String getCorrect() {
			return correct;
		}
	}

	/**
	 * The data of a radar chart above the evaluation: one axis per criterion
	 * in the order of the evaluation, which is the order of the scenario, and
	 * the assessment of the Facilitator as the value. Criteria with the same
	 * scale of whole values from 0 to at most {@link CommTrainerChatView#MAX_CHART_VALUE}
	 * show the value of the scale. Any other chart shows the position of the
	 * value on the scale of its criterion, from 0 (lowest value) to 1
	 * (highest value), in percent. A criterion that was not observable keeps
	 * its axis but has no value: the chart draws no point there, never 0.
	 * <p>
	 * The chart has one series today, the assessment of the Facilitator. The
	 * concept foresees a second series for the self-assessment of the
	 * Learner on the same axes.
	 *
	 * @param title The plain text title of the chart, the name of its rubric if
	 *        the evaluation has one chart per rubric
	 * @param points The axes with their values, in the order of the scenario
	 * @param maxValue The value of the outer ring
	 * @param percent true if the values are positions on the scale, from 0 to 1
	 */
	public record CriteriaChart(String title, List<ChartPoint> points, double maxValue, boolean percent) {

		public CriteriaChart {
			points = List.copyOf(points);
		}

		/**
		 * One chart for up to {@link CommTrainerChatView#MAX_CRITERIA_ONE_CHART}
		 * criteria, else one chart per rubric. A chart needs
		 * {@link CommTrainerChatView#MIN_RATED_CRITERIA} criteria with a level.
		 * The axis label is the name of the criterion, else its id. If two
		 * labels of a chart are equal, all its axes take the id: the chart
		 * matches a value to its axis by the label.
		 *
		 * @param feedbacks The criteria of the evaluation
		 * @param scenarioCriteria The criteria of the scenario by id, for the
		 *        scale and the rubric
		 * @return The charts, empty if no chart has enough rated criteria
		 */
		static List<CriteriaChart> of(List<CriterionFeedback> feedbacks, Map<String,Criterion> scenarioCriteria,
				Translator translator) {
			if (feedbacks == null) {
				return List.of();
			}
			List<CriterionFeedback> valid = feedbacks.stream()
					.filter(feedback -> feedback != null && StringHelper.containsNonWhitespace(axisLabel(feedback)))
					.toList();
			if (valid.size() <= MAX_CRITERIA_ONE_CHART) {
				CriteriaChart chart = chart(translator.translate("evaluation.chart.title"), valid, scenarioCriteria);
				return chart == null ? List.of() : List.of(chart);
			}

			Map<String,List<CriterionFeedback>> byRubric = new LinkedHashMap<>();
			Map<String,String> names = new HashMap<>();
			for (CriterionFeedback feedback : valid) {
				Criterion criterion = scenarioCriteria.get(feedback.criterionId());
				String rubricId = criterion == null || criterion.rubricId() == null ? "" : criterion.rubricId();
				List<CriterionFeedback> rubric = byRubric.get(rubricId);
				if (rubric == null) {
					rubric = new ArrayList<>();
					byRubric.put(rubricId, rubric);
				}
				rubric.add(feedback);
				if (criterion != null && StringHelper.containsNonWhitespace(criterion.rubricName())) {
					names.putIfAbsent(rubricId, criterion.rubricName().trim());
				}
			}
			List<CriteriaChart> charts = new ArrayList<>(byRubric.size());
			int number = 0;
			for (Map.Entry<String,List<CriterionFeedback>> rubric : byRubric.entrySet()) {
				number++;
				String name = names.get(rubric.getKey());
				String title = name == null
						? translator.translate("evaluation.chart.title.number", Integer.toString(number))
						: translator.translate("evaluation.chart.title.rubric", name);
				CriteriaChart chart = chart(title, rubric.getValue(), scenarioCriteria);
				if (chart != null) {
					charts.add(chart);
				}
			}
			return List.copyOf(charts);
		}

		private static CriteriaChart chart(String title, List<CriterionFeedback> feedbacks,
				Map<String,Criterion> scenarioCriteria) {
			long rated = feedbacks.stream().filter(feedback -> feedback.level() != null).count();
			if (rated < MIN_RATED_CRITERIA) {
				return null;
			}

			List<String> labels = feedbacks.stream().map(CriteriaChart::axisLabel).toList();
			if (labels.stream().distinct().count() < labels.size()) {
				labels = feedbacks.stream().map(feedback -> text(feedback.criterionId())).toList();
			}
			List<RubricScale> scales = feedbacks.stream().map(feedback -> scaleOf(feedback, scenarioCriteria)).toList();
			RubricScale shared = sharedScale(scales);
			boolean percent = shared == null;
			List<ChartPoint> points = new ArrayList<>(feedbacks.size());
			for (int i = 0; i < feedbacks.size(); i++) {
				Integer level = feedbacks.get(i).level();
				Double value = null;
				if (level != null) {
					value = percent ? position(scales.get(i), level.intValue()) : scales.get(i).value(level.intValue());
				}
				points.add(new ChartPoint(labels.get(i), value));
			}
			return new CriteriaChart(title, points, percent ? 1.0d : shared.max(), percent);
		}

		/**
		 * @return The scale of all criteria if they have the same discrete
		 *         scale of whole values from 0 to at most
		 *         {@link CommTrainerChatView#MAX_CHART_VALUE}, else
		 *         <code>null</code>
		 */
		static RubricScale sharedScale(List<RubricScale> scales) {
			if (scales.isEmpty()) {
				return null;
			}
			RubricScale first = scales.get(0);
			if (first.isContinuous() || first.min() < 0 || first.max() > MAX_CHART_VALUE || first.max() < 1
					|| first.values().stream().anyMatch(v -> v.doubleValue() != Math.rint(v.doubleValue()))) {
				return null;
			}
			List<Double> values = first.values();
			for (RubricScale scale : scales) {
				if (scale.isContinuous() || !values.equals(scale.values())) {
					return null;
				}
			}
			return first;
		}

		/**
		 * @return The position of the level on the scale, 0 for the lowest
		 *         value and 1 for the highest
		 */
		static Double position(RubricScale scale, int level) {
			Double value = scale.value(level);
			double range = scale.max() - scale.min();
			if (value == null) {
				return null;
			}
			return range <= 0 ? Double.valueOf(1) : Double.valueOf((value.doubleValue() - scale.min()) / range);
		}

		private static String axisLabel(CriterionFeedback feedback) {
			String name = text(feedback.criterionName());
			return name.isEmpty() ? text(feedback.criterionId()) : name;
		}

		public String getTitle() {
			return title;
		}

		public List<ChartPoint> getPoints() {
			return points;
		}

		public double getMaxValue() {
			return maxValue;
		}

		/**
		 * @return true if the chart shows positions on the scale in percent
		 */
		public boolean isPercent() {
			return percent;
		}

		/**
		 * @return The number of rings: one per whole value, four for percent
		 */
		public int getLevels() {
			return percent ? 4 : (int)Math.round(maxValue);
		}

		/**
		 * @return true if at least one criterion was not observable: the
		 *         template explains the axis without a point
		 */
		public boolean isNotObservable() {
			return points.stream().anyMatch(point -> point.value() == null);
		}
	}

	/**
	 * One axis of the radar chart.
	 *
	 * @param axis The plain text label of the axis
	 * @param value The value of the chart, <code>null</code> if the criterion
	 *        was not observable
	 */
	public record ChartPoint(String axis, Double value) {
		//
	}
}
