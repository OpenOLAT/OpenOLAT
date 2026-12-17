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
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.olat.core.commons.services.ai.conversation.MarkupFilter;
import org.olat.core.util.StringHelper;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModel;
import org.olat.modules.commtrainer.manager.ScenarioFields.ListLimit;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Email;
import org.olat.modules.commtrainer.model.CommTrainerScenario.FacilitatorBriefing;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Frame;
import org.olat.modules.commtrainer.model.CommTrainerScenario.ResponseRule;
import org.olat.modules.commtrainer.model.CommTrainerScenario.SimulatedPerson;

/**
 * The rules of a Communication Trainer scenario (<code>scenario-format.md</code>
 * chapter 9), separate from the parsing of the files.
 * {@link #validate(CommTrainerScenario)} lists every broken rule of the
 * format as text for the log, an empty list for a valid scenario.
 * <p>
 * {@link #check(CommTrainerScenario, int)} is the check of the course
 * editor: the rules of the format plus the limits of the editor
 * ({@link ScenarioFields}), as {@link ScenarioFinding}s with a field and a
 * translatable message. A scenario without findings also passes
 * {@link #validate(CommTrainerScenario)}.
 * {@link #checkLimits(CommTrainerScenario, Collection)} is the part of it
 * that a draft must pass to be stored: the limits, not the completeness.
 * <p>
 * The languages of the scenarios are a setting of the administration
 * (<code>CommTrainerModule#getLanguages()</code>). Only the check of new
 * input (form, import, examples) gets them, see
 * {@link #check(CommTrainerScenario, int, Collection)}: a stored scenario in
 * a language that the administrator removed later stays valid, thus a
 * published course does not break. The validator has no Spring dependency.
 *
 * Initial date: 2026-11-30<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class ScenarioValidator {

	/** The values of <code>simulatedPerson.register</code> */
	static final Set<String> REGISTERS = Set.of("Sie", "du");

	/** The key of a communication model, see <code>CommunicationModel</code> */
	private static final Pattern MODEL_KEY_PATTERN = CommunicationModel.KEY_PATTERN;
	/**
	 * A plausible e-mail address: no whitespace, one @, a dot in the domain.
	 * The pattern needs quadratic time: a text longer than
	 * {@link ScenarioFields#MAX_TEXT_LENGTH} is no address.
	 */
	private static final Pattern EMAIL_ADDRESS_PATTERN = Pattern.compile("[^\\s@<>\"]+@[^\\s@<>\"]+\\.[^\\s@<>\"]+");
	private static final Pattern LINE_BREAK = Pattern.compile("\\R");
	static final int MIN_LEARNER_TURNS = 3;
	static final int MAX_LEARNER_TURNS = 30;
	static final int MIN_EMAIL_LEARNER_TURNS = 2;
	static final int MAX_EMAIL_LEARNER_TURNS = 10;
	/** The levels 0 to 3 of a criterion without a form, of a communication model or of an imported scenario */
	static final int NUMBER_OF_LEVELS = 4;
	/** The levels of the interventions of the Facilitator, see {@link FacilitatorPolicy} */
	static final int MIN_INTERVENTION_LEVEL = FacilitatorPolicy.MIN_LEVEL;
	static final int MAX_INTERVENTION_LEVEL = FacilitatorPolicy.MAX_LEVEL;

	/** Message of a finding: the field is mandatory (core bundle) */
	public static final String MSG_MANDATORY = "form.legende.mandatory";
	/** Message of a finding: the text is too long, {0} the most characters (core bundle) */
	public static final String MSG_TOO_LONG = "form.error.toolong";
	/** Message of a finding: the number is out of range, {0} to {1} (core bundle) */
	public static final String MSG_NUMBER_RANGE = "form.error.nointeger.between";
	public static final String MSG_MODEL = "scenario.error.model";
	public static final String MSG_ONE_LINE = "scenario.error.one.line";
	public static final String MSG_LIST_MIN = "scenario.error.list.min";
	/** {0} the most entries */
	public static final String MSG_LIST_MAX = "scenario.error.list.max";
	/** {0} the line, {1} the most characters */
	public static final String MSG_ENTRY_TOO_LONG = "scenario.error.list.entry.toolong";
	public static final String MSG_EMAIL_ADDRESS = "scenario.error.email.address";
	public static final String MSG_VALUE = "scenario.error.value";
	public static final String MSG_CRITERIA = "scenario.error.criteria";
	public static final String MSG_INVALID = "scenario.error.invalid";
	/** HTML markup in a text, {0} the line or the entry, {1} the excerpt: a hard check */
	public static final String MSG_MARKUP = "scenario.error.markup";

	/** An empty person and briefing: the checks of a missing block report every field */
	private static final SimulatedPerson NO_PERSON = new SimulatedPerson(null, null, null, null, null, null, null,
			null, null, null, null, null, null, null, null, null);
	private static final FacilitatorBriefing NO_BRIEFING = new FacilitatorBriefing(null, null, null, null, null);
	private static final Email NO_EMAIL = new Email(null, null, null, null, null);

	private ScenarioValidator() {
		//
	}

	/**
	 * @return The smallest allowed <code>frame.maxLearnerTurns</code> of the
	 *         medium of the scenario
	 */
	static int minLearnerTurns(CommTrainerScenario s) {
		return s.isEmailMedium() ? MIN_EMAIL_LEARNER_TURNS : MIN_LEARNER_TURNS;
	}

	/**
	 * @return The largest allowed <code>frame.maxLearnerTurns</code> of the
	 *         medium of the scenario
	 */
	static int maxLearnerTurns(CommTrainerScenario s) {
		return s.isEmailMedium() ? MAX_EMAIL_LEARNER_TURNS : MAX_LEARNER_TURNS;
	}

	/**
	 * @param s The scenario, after the defaults of the file format
	 * @return The broken rules, empty if the scenario is valid. Never
	 *         <code>null</code>.
	 */
	public static List<String> validate(CommTrainerScenario s) {
		List<String> errors = new ArrayList<>();
		matches("modelKey", s.modelKey(), MODEL_KEY_PATTERN, errors);
		matches("language", s.language(), CommunicationModel.LANGUAGE_PATTERN, errors);
		notBlank("title", s.title(), errors);
		notBlank("communicationModel", s.communicationModel(), errors);
		notBlank("setting", s.setting(), errors);
		notBlank("learnerBriefing", s.learnerBriefing(), errors);
		notBlank("conversationGoal", s.conversationGoal(), errors);
		notBlankList("successConditions", s.successConditions(), 1, errors);

		SimulatedPerson person = s.simulatedPerson();
		if (person == null) {
			errors.add("simulatedPerson is missing");
		} else {
			notBlank("simulatedPerson.name", person.name(), errors);
			notBlank("simulatedPerson.role", person.role(), errors);
			notBlank("simulatedPerson.situation", person.situation(), errors);
			notBlank("simulatedPerson.persona", person.persona(), errors);
			// Set.of rejects a null lookup
			if (person.register() == null || !REGISTERS.contains(person.register())) {
				errors.add("simulatedPerson.register must be one of " + REGISTERS + ", is " + person.register());
			}
			notBlank("simulatedPerson.openingLine", person.openingLine(), errors);
			notBlankList("simulatedPerson.hiddenInterests", person.hiddenInterests(), 0, errors);
			notBlank("simulatedPerson.learnerRole", person.learnerRole(), errors);
			notBlank("simulatedPerson.surfaceTopics", person.surfaceTopics(), errors);
			notBlank("simulatedPerson.disclosureBlockers", person.disclosureBlockers(), errors);
			notBlank("simulatedPerson.antiPatterns", person.antiPatterns(), errors);
			notBlank("simulatedPerson.restraintRule", person.restraintRule(), errors);
			notBlank("simulatedPerson.closingRule", person.closingRule(), errors);
			validateVoice(person, errors);
			List<ResponseRule> rules = person.responseRules();
			if (rules == null || rules.isEmpty()) {
				errors.add("simulatedPerson.responseRules needs at least 1 rule");
			} else {
				for (int i = 0; i < rules.size(); i++) {
					ResponseRule rule = rules.get(i);
					String path = "simulatedPerson.responseRules[" + i + "]";
					if (rule == null) {
						errors.add(path + " is missing");
					} else {
						notBlank(path + ".id", rule.id(), errors);
						notBlank(path + ".rule", rule.rule(), errors);
					}
				}
			}
		}

		FacilitatorBriefing briefing = s.facilitatorBriefing();
		if (briefing == null) {
			errors.add("facilitatorBriefing is missing");
		} else {
			notBlankList("facilitatorBriefing.observationFocus", briefing.observationFocus(), 0, errors);
			notBlankList("facilitatorBriefing.abortCriteria", briefing.abortCriteria(), 1, errors);
			notBlank("facilitatorBriefing.stuckSignal", briefing.stuckSignal(), errors);
			notBlank("facilitatorBriefing.deviationExamples", briefing.deviationExamples(), errors);
			notBlank("facilitatorBriefing.summaryQuestion", briefing.summaryQuestion(), errors);
		}

		Frame frame = s.frame();
		if (frame == null) {
			errors.add("frame is missing");
		} else {
			notBlank("frame.topicLimits", frame.topicLimits(), errors);
			int turns = frame.maxLearnerTurns();
			int min = minLearnerTurns(s);
			int max = maxLearnerTurns(s);
			if (turns < min || turns > max) {
				errors.add("frame.maxLearnerTurns must be in " + min + " to " + max + " for the medium "
						+ s.medium().code() + ", is " + turns);
			}
			if (!isInterventionLevel(frame.interventionLevel())) {
				errors.add("frame.interventionLevel must be in " + MIN_INTERVENTION_LEVEL + " to "
						+ MAX_INTERVENTION_LEVEL + ", is " + frame.interventionLevel());
			}
		}

		validateCriteria(s.criteria(), true, errors);
		validateEmail(s, errors);
		return errors;
	}

	/**
	 * The check of the course editor with the limits of the format for
	 * <code>frame.maxLearnerTurns</code>. The course editor status uses it: a
	 * lower limit of the instance does not block the publishing, the run
	 * view caps the turns anyway.
	 *
	 * @param s The scenario, can be <code>null</code>
	 * @return The findings, empty if the scenario is valid
	 */
	public static List<ScenarioFinding> check(CommTrainerScenario s) {
		return check(s, Integer.MAX_VALUE);
	}

	/**
	 * The check of the course editor: every mandatory field, the lengths and
	 * list sizes of {@link ScenarioFields}, the number of Learner turns, the
	 * e-mail fields of an e-mail scenario and the criteria.
	 *
	 * @param s The scenario, can be <code>null</code>
	 * @param maxLearnerTurnsLimit The most Learner turns of the instance; the
	 *        limit of the format of the medium applies if it is lower
	 * @return The findings in the order of the fields, empty if the scenario
	 *         is valid. Never <code>null</code>.
	 */
	public static List<ScenarioFinding> check(CommTrainerScenario s, int maxLearnerTurnsLimit) {
		return check(s, maxLearnerTurnsLimit, null);
	}

	/**
	 * The check of new input in the course editor and of an example: the
	 * check of {@link #check(CommTrainerScenario, int)}, and the language of
	 * the scenario must be one of the languages of the scenarios.
	 *
	 * @param s The scenario, can be <code>null</code>
	 * @param maxLearnerTurnsLimit The most Learner turns of the instance
	 * @param languages The language codes of the scenarios of the instance,
	 *        <code>null</code> to accept every valid language code
	 * @return The findings in the order of the fields, empty if the scenario
	 *         is valid. Never <code>null</code>.
	 */
	public static List<ScenarioFinding> check(CommTrainerScenario s, int maxLearnerTurnsLimit, Collection<String> languages) {
		return check(s, maxLearnerTurnsLimit, languages, false);
	}

	/**
	 * The hard checks of the course editor: the rules that a draft must pass
	 * before it is stored, also when it is not complete. The lengths of the
	 * texts and of the list entries, a text of one line, the most entries of
	 * a list, the language, and the values of the choices. A missing or
	 * incomplete content is no finding here: the full check
	 * {@link #check(CommTrainerScenario, int, Collection)} reports it, the
	 * generation of the instructions fails with it and the course element
	 * cannot be published. The full check runs the same code.
	 *
	 * @param s The scenario, can be <code>null</code>
	 * @param languages The language codes of the scenarios of the instance,
	 *        <code>null</code> to accept every valid language code
	 * @return The findings in the order of the fields, empty if the draft can
	 *         be stored. Never <code>null</code>.
	 */
	public static List<ScenarioFinding> checkLimits(CommTrainerScenario s, Collection<String> languages) {
		return check(s, Integer.MAX_VALUE, languages, true);
	}

	/**
	 * @param limitsOnly true for the hard checks of
	 *        {@link #checkLimits(CommTrainerScenario, Collection)}, false for
	 *        the full check
	 */
	private static List<ScenarioFinding> check(CommTrainerScenario s, int maxLearnerTurnsLimit, Collection<String> languages,
			boolean limitsOnly) {
		List<ScenarioFinding> findings = new ArrayList<>();
		if (s == null) {
			findings.add(ScenarioFinding.of(null, MSG_INVALID));
			return findings;
		}

		if (!CommunicationModel.isLanguage(s.language())
				|| (languages != null && !languages.contains(s.language()))) {
			findings.add(ScenarioFinding.of(ScenarioFields.LANGUAGE, MSG_VALUE));
		}
		checkText(ScenarioFields.TITLE, s.title(), findings, limitsOnly);
		if (limitsOnly) {
			if (StringHelper.containsNonWhitespace(s.modelKey()) && !MODEL_KEY_PATTERN.matcher(s.modelKey()).matches()) {
				findings.add(ScenarioFinding.of(ScenarioFields.MODEL, MSG_MODEL));
			} else {
				checkText(ScenarioFields.MODEL, s.communicationModel(), findings, true);
			}
		} else if (!StringHelper.containsNonWhitespace(s.modelKey()) || !MODEL_KEY_PATTERN.matcher(s.modelKey()).matches()
				|| !StringHelper.containsNonWhitespace(s.communicationModel())) {
			findings.add(ScenarioFinding.of(ScenarioFields.MODEL, MSG_MODEL));
		} else {
			checkText(ScenarioFields.MODEL, s.communicationModel(), findings, false);
		}
		checkText(ScenarioFields.CONVERSATION_GOAL, s.conversationGoal(), findings, limitsOnly);

		checkText(ScenarioFields.SETTING, s.setting(), findings, limitsOnly);
		checkText(ScenarioFields.LEARNER_BRIEFING, s.learnerBriefing(), findings, limitsOnly);
		Email email = s.email();
		if (s.isEmailMedium()) {
			email = email == null ? NO_EMAIL : email;
			checkText(ScenarioFields.LEARNER_NAME, email.learnerName(), findings, limitsOnly);
			checkAddress(ScenarioFields.LEARNER_ADDRESS, email.learnerAddress(), findings, limitsOnly);
		} else if (email != null) {
			findings.add(ScenarioFinding.of(ScenarioFields.MEDIUM, MSG_VALUE));
		}
		SimulatedPerson person = s.simulatedPerson() == null ? NO_PERSON : s.simulatedPerson();
		if (!limitsOnly && (person.register() == null || !REGISTERS.contains(person.register()))) {
			findings.add(ScenarioFinding.of(ScenarioFields.REGISTER, MSG_MANDATORY));
		}
		Frame frame = s.frame();
		int min = minLearnerTurns(s);
		int max = Math.max(min, Math.min(maxLearnerTurns(s), maxLearnerTurnsLimit));
		if (!limitsOnly && (frame == null || frame.maxLearnerTurns() < min || frame.maxLearnerTurns() > max)) {
			findings.add(ScenarioFinding.of(ScenarioFields.MAX_LEARNER_TURNS, MSG_NUMBER_RANGE, min, max));
		}
		if (frame != null && !isInterventionLevel(frame.interventionLevel())) {
			findings.add(ScenarioFinding.of(ScenarioFields.INTERVENTION_LEVEL, MSG_VALUE));
		}

		checkText(ScenarioFields.PERSON_NAME, person.name(), findings, limitsOnly);
		if (s.isEmailMedium()) {
			checkAddress(ScenarioFields.PERSON_ADDRESS, email.simulatedPersonAddress(), findings, limitsOnly);
		}
		checkText(ScenarioFields.PERSON_ROLE, person.role(), findings, limitsOnly);
		checkText(ScenarioFields.LEARNER_ROLE, person.learnerRole(), findings, limitsOnly);
		checkText(ScenarioFields.PERSON_SITUATION, person.situation(), findings, limitsOnly);
		checkText(ScenarioFields.PERSONA, person.persona(), findings, limitsOnly);
		if (person.voice() != null && !CommTrainerVoiceStyle.isVoice(person.voice())) {
			findings.add(ScenarioFinding.of(ScenarioFields.VOICE, MSG_VALUE));
		}
		if (person.voiceMood() != null && !CommTrainerVoiceStyle.isMood(person.voiceMood())) {
			findings.add(ScenarioFinding.of(ScenarioFields.VOICE_MOOD, MSG_VALUE));
		}
		if (s.isEmailMedium()) {
			checkText(ScenarioFields.EMAIL_SUBJECT, email.subject(), findings, limitsOnly);
		}
		checkText(ScenarioFields.OPENING_LINE, person.openingLine(), findings, limitsOnly);
		if (s.isEmailMedium()) {
			checkText(ScenarioFields.PERSON_SIGNATURE, email.simulatedPersonSignature(), findings, limitsOnly);
		}
		checkText(ScenarioFields.SURFACE_TOPICS, person.surfaceTopics(), findings, limitsOnly);
		checkText(ScenarioFields.DISCLOSURE_BLOCKERS, person.disclosureBlockers(), findings, limitsOnly);
		checkList(ScenarioFields.HIDDEN_INTERESTS, person.hiddenInterests(), findings, limitsOnly);
		checkResponseRules(person.responseRules(), findings, limitsOnly);
		checkText(ScenarioFields.ANTI_PATTERNS, person.antiPatterns(), findings, limitsOnly);
		checkText(ScenarioFields.RESTRAINT_RULE, person.restraintRule(), findings, limitsOnly);
		checkText(ScenarioFields.CLOSING_RULE, person.closingRule(), findings, limitsOnly);
		checkText(ScenarioFields.TOPIC_LIMITS, frame == null ? null : frame.topicLimits(), findings, limitsOnly);

		FacilitatorBriefing briefing = s.facilitatorBriefing() == null ? NO_BRIEFING : s.facilitatorBriefing();
		checkList(ScenarioFields.SUCCESS_CONDITIONS, s.successConditions(), findings, limitsOnly);
		checkList(ScenarioFields.ABORT_CRITERIA, briefing.abortCriteria(), findings, limitsOnly);
		checkList(ScenarioFields.OBSERVATION_FOCUS, briefing.observationFocus(), findings, limitsOnly);
		checkText(ScenarioFields.STUCK_SIGNAL, briefing.stuckSignal(), findings, limitsOnly);
		checkText(ScenarioFields.DEVIATION_EXAMPLES, briefing.deviationExamples(), findings, limitsOnly);

		// name and levels come from the rubric of the form: one finding for all their rules
		if (!limitsOnly) {
			List<String> criteriaErrors = new ArrayList<>();
			validateCriteria(s.criteria(), false, criteriaErrors);
			if (!criteriaErrors.isEmpty()) {
				findings.add(ScenarioFinding.of(ScenarioFields.CRITERIA, MSG_CRITERIA));
			}
		}
		checkCriterionDescriptions(s.criteria(), findings, limitsOnly);
		checkText(ScenarioFields.SUMMARY_QUESTION, briefing.summaryQuestion(), findings, limitsOnly);

		// safety net: a rule of the format without a check above must still block the save
		if (!limitsOnly && findings.isEmpty() && !validate(s).isEmpty()) {
			findings.add(ScenarioFinding.of(null, MSG_INVALID));
		}
		return findings;
	}

	/**
	 * A mandatory text: not blank, not longer than its limit, one line for a
	 * field of one line. The hard checks leave out the blank text.
	 */
	private static void checkText(String field, String value, List<ScenarioFinding> findings, boolean limitsOnly) {
		if (!StringHelper.containsNonWhitespace(value)) {
			if (!limitsOnly) {
				findings.add(ScenarioFinding.of(field, MSG_MANDATORY));
			}
			return;
		}
		int maxLength = ScenarioFields.maxLength(field);
		if (maxLength > 0 && value.length() > maxLength) {
			findings.add(ScenarioFinding.of(field, MSG_TOO_LONG, maxLength));
		} else if (ScenarioFields.isOneLine(field) && LINE_BREAK.matcher(value).find()) {
			findings.add(ScenarioFinding.of(field, MSG_ONE_LINE));
		} else {
			checkMarkup(field, value, 0, findings);
		}
	}

	/**
	 * HTML markup is never allowed in a text of a scenario, neither as tag
	 * nor as the start of a tag ({@link MarkupFilter}): a hard check, also of
	 * {@link #checkLimits(CommTrainerScenario, Collection)}.
	 *
	 * @param position The entry of a list, starting with 1; 0 for the line in the text
	 * @return true if the text has markup: the finding is added
	 */
	private static boolean checkMarkup(String field, String value, int position, List<ScenarioFinding> findings) {
		ScenarioFinding finding = checkMarkup(field, value, position);
		if (finding == null) {
			return false;
		}
		findings.add(finding);
		return true;
	}

	/**
	 * @param field The key of the field, <code>null</code> for a text without field
	 * @param value The text, can be <code>null</code>
	 * @param position The entry of a list, starting with 1; 0 for the line in the text
	 * @return The finding of HTML markup in the text, <code>null</code> without markup
	 */
	public static ScenarioFinding checkMarkup(String field, String value, int position) {
		MarkupFilter.Match markup = MarkupFilter.find(value);
		if (markup == null) {
			return null;
		}
		int line = position;
		if (line <= 0) {
			line = 1;
			String normalized = MarkupFilter.normalize(value);
			for (int i = 0; i < markup.index(); i++) {
				if (normalized.charAt(i) == '\n') {
					line++;
				}
			}
		}
		return ScenarioFinding.of(field, MSG_MARKUP, line, InstructionInputGuard.excerpt(markup.text()));
	}

	private static void checkAddress(String field, String value, List<ScenarioFinding> findings, boolean limitsOnly) {
		int before = findings.size();
		checkText(field, value, findings, limitsOnly);
		if (!limitsOnly && findings.size() == before && !EMAIL_ADDRESS_PATTERN.matcher(value.strip()).matches()) {
			findings.add(ScenarioFinding.of(field, MSG_EMAIL_ADDRESS));
		}
	}

	/**
	 * The number of entries and the length of each entry. The finding of an
	 * entry names its line, starting with 1. The hard checks leave out the
	 * fewest entries and a blank entry.
	 */
	private static void checkList(String field, List<String> values, List<ScenarioFinding> findings, boolean limitsOnly) {
		ListLimit limit = ScenarioFields.listLimit(field);
		int size = values == null ? 0 : values.size();
		if (!limitsOnly && size < limit.minEntries()) {
			findings.add(ScenarioFinding.of(field, MSG_LIST_MIN));
			return;
		}
		if (size > limit.maxEntries()) {
			findings.add(ScenarioFinding.of(field, MSG_LIST_MAX, limit.maxEntries()));
			return;
		}
		for (int i = 0; i < size; i++) {
			String value = values.get(i);
			if (!StringHelper.containsNonWhitespace(value)) {
				if (limitsOnly) {
					continue;
				}
				findings.add(ScenarioFinding.of(field, MSG_VALUE));
				return;
			}
			if (value.length() > limit.maxEntryLength()) {
				findings.add(ScenarioFinding.of(field, MSG_ENTRY_TOO_LONG, i + 1, limit.maxEntryLength()));
				return;
			}
			if (checkMarkup(field, value, i + 1, findings)) {
				return;
			}
		}
	}

	/**
	 * The rules as a list of texts, and a unique id for each rule.
	 */
	private static void checkResponseRules(List<ResponseRule> rules, List<ScenarioFinding> findings, boolean limitsOnly) {
		List<String> texts = new ArrayList<>();
		Set<String> ids = new HashSet<>();
		boolean idsValid = true;
		if (rules != null) {
			for (ResponseRule rule : rules) {
				texts.add(rule == null ? null : rule.rule());
				idsValid &= rule == null || (StringHelper.containsNonWhitespace(rule.id()) && ids.add(rule.id()));
			}
		}
		int before = findings.size();
		checkList(ScenarioFields.RESPONSE_RULES, texts, findings, limitsOnly);
		if (!limitsOnly && findings.size() == before && !idsValid) {
			findings.add(ScenarioFinding.of(ScenarioFields.RESPONSE_RULES, MSG_VALUE));
		}
	}

	/**
	 * The optional voice and mood of the Simulated person. A missing field is
	 * valid; a set field must be one of the known values, else a typo would
	 * silently give the voice of the instance.
	 */
	private static void validateVoice(SimulatedPerson person, List<String> errors) {
		if (person.voice() != null && !CommTrainerVoiceStyle.isVoice(person.voice())) {
			errors.add("simulatedPerson.voice must be one of " + CommTrainerVoiceStyle.VOICES + ", is " + person.voice());
		}
		if (person.voiceMood() != null && !CommTrainerVoiceStyle.isMood(person.voiceMood())) {
			errors.add("simulatedPerson.voiceMood must be one of " + CommTrainerVoiceStyle.MOODS + ", is "
					+ person.voiceMood());
		}
	}

	/**
	 * An e-mail scenario needs the block <code>email</code> with all its
	 * fields. A chat scenario must not have it: a forgotten
	 * <code>medium</code> would otherwise turn an e-mail scenario into a chat
	 * without a warning.
	 */
	private static void validateEmail(CommTrainerScenario s, List<String> errors) {
		Email email = s.email();
		if (!s.isEmailMedium()) {
			if (email != null) {
				errors.add("email is only allowed with \"medium\": \"email\"");
			}
			return;
		}
		if (email == null) {
			errors.add("email is missing, it is mandatory for the medium email");
			return;
		}
		notBlank("email.subject", email.subject(), errors);
		if (email.subject() != null) {
			if (LINE_BREAK.matcher(email.subject()).find()) {
				errors.add("email.subject must be one line");
			}
			if (email.subject().strip().length() > CommTrainerInputValidator.EMAIL_MAX_SUBJECT_LENGTH) {
				errors.add("email.subject has more than " + CommTrainerInputValidator.EMAIL_MAX_SUBJECT_LENGTH + " characters");
			}
		}
		emailAddress("email.simulatedPersonAddress", email.simulatedPersonAddress(), errors);
		notBlank("email.simulatedPersonSignature", email.simulatedPersonSignature(), errors);
		notBlank("email.learnerName", email.learnerName(), errors);
		if (email.learnerName() != null && LINE_BREAK.matcher(email.learnerName()).find()) {
			errors.add("email.learnerName must be one line");
		}
		emailAddress("email.learnerAddress", email.learnerAddress(), errors);
	}

	private static void emailAddress(String path, String value, List<String> errors) {
		if (!StringHelper.containsNonWhitespace(value)) {
			errors.add(path + " is blank");
		} else if (value.length() > ScenarioFields.MAX_TEXT_LENGTH || !EMAIL_ADDRESS_PATTERN.matcher(value.strip()).matches()) {
			errors.add(path + " is not an e-mail address: " + value);
		}
	}

	/**
	 * The description of each criterion is edited in the course editor: a
	 * finding at its own field.
	 */
	private static void checkCriterionDescriptions(List<Criterion> criteria, List<ScenarioFinding> findings, boolean limitsOnly) {
		if (criteria == null) {
			return;
		}
		for (int i = 0; i < criteria.size(); i++) {
			Criterion criterion = criteria.get(i);
			if (criterion == null) {
				continue;
			}
			String field = ScenarioFields.criterionDescription(i);
			if (!StringHelper.containsNonWhitespace(criterion.description())) {
				if (!limitsOnly) {
					findings.add(ScenarioFinding.of(field, MSG_MANDATORY));
				}
			} else if (criterion.description().length() > ScenarioFields.MAX_CRITERION_DESCRIPTION_LENGTH) {
				findings.add(ScenarioFinding.of(field, MSG_TOO_LONG, ScenarioFields.MAX_CRITERION_DESCRIPTION_LENGTH));
			} else {
				checkMarkup(field, criterion.description(), 0, findings);
			}
		}
	}

	/**
	 * @param withDescription false to leave out the description of each
	 *        criterion, the course editor checks it at its own field
	 */
	private static void validateCriteria(List<Criterion> criteria, boolean withDescription, List<String> errors) {
		if (criteria == null || criteria.isEmpty()) {
			errors.add("criteria needs at least 1 criterion");
			return;
		}
		Set<String> ids = new HashSet<>();
		for (int i = 0; i < criteria.size(); i++) {
			Criterion criterion = criteria.get(i);
			String path = "criteria[" + i + "]";
			if (criterion == null) {
				errors.add(path + " is missing");
				continue;
			}
			notBlank(path + ".id", criterion.id(), errors);
			notBlank(path + ".name", criterion.name(), errors);
			if (withDescription) {
				notBlank(path + ".description", criterion.description(), errors);
			}
			if (criterion.id() != null && !ids.add(criterion.id())) {
				errors.add(path + ".id is not unique: " + criterion.id());
			}
			List<String> levels = criterion.levels();
			if (criterion.scale() == null) {
				// a criterion without a form: the levels 0 to 3, each with a text
				if (levels == null || levels.size() != NUMBER_OF_LEVELS) {
					errors.add(path + ".levels needs exactly " + NUMBER_OF_LEVELS + " texts (level 0 to 3)");
				} else {
					notBlankList(path + ".levels", levels, NUMBER_OF_LEVELS, errors);
				}
			} else if (criterion.scale().steps() < 1) {
				errors.add(path + ".scale needs at least 1 step");
			} else if (levels != null && !levels.isEmpty() && levels.size() != criterion.scale().steps()) {
				// a row of a rubric: one text per step or none
				errors.add(path + ".levels needs one text per step of the scale or none");
			}
			if (criterion.spelling() && criterion.reaction()) {
				errors.add(path + " cannot be a spelling and a reaction criterion");
			}
			validateMinFindings(path, criterion, errors);
		}
	}

	/**
	 * <code>minFindings</code> is optional and only allowed on a spelling
	 * criterion: one number per level from the lowest to the highest, from
	 * high to low, each smaller than the one before, the last one 0. Thus
	 * each number of findings has exactly one level.
	 */
	private static void validateMinFindings(String path, Criterion criterion, List<String> errors) {
		List<Integer> minimums = criterion.minFindings();
		if (minimums == null) {
			return;
		}
		if (!criterion.spelling()) {
			errors.add(path + ".minFindings is only allowed with \"spelling\": true");
			return;
		}
		int levels = criterion.getNumberOfLevels();
		if (minimums.size() != levels || minimums.contains(null)) {
			errors.add(path + ".minFindings needs exactly " + levels + " numbers, one per level");
			return;
		}
		boolean descending = true;
		for (int i = 1; i < minimums.size(); i++) {
			descending &= minimums.get(i).intValue() < minimums.get(i - 1).intValue();
		}
		if (!descending || minimums.get(levels - 1).intValue() != 0) {
			errors.add(path + ".minFindings must fall from the lowest to the highest level and end with 0, is " + minimums);
		}
	}

	/**
	 * @return true for a missing level (the default) or a level of the
	 *         Facilitator policy
	 */
	private static boolean isInterventionLevel(Integer level) {
		return level == null || (level.intValue() >= MIN_INTERVENTION_LEVEL && level.intValue() <= MAX_INTERVENTION_LEVEL);
	}

	private static void matches(String path, String value, Pattern pattern, List<String> errors) {
		if (!StringHelper.containsNonWhitespace(value)) {
			errors.add(path + " is blank");
		} else if (!pattern.matcher(value).matches()) {
			errors.add(path + " must match " + pattern.pattern() + ", is " + value);
		}
	}

	private static void notBlank(String path, String value, List<String> errors) {
		if (!StringHelper.containsNonWhitespace(value)) {
			errors.add(path + " is blank");
		}
	}

	private static void notBlankList(String path, List<String> values, int minSize, List<String> errors) {
		if (values == null) {
			errors.add(path + " is missing");
			return;
		}
		if (values.size() < minSize) {
			errors.add(path + " needs at least " + minSize + " entries");
		}
		for (int i = 0; i < values.size(); i++) {
			notBlank(path + "[" + i + "]", values.get(i), errors);
		}
	}
}
