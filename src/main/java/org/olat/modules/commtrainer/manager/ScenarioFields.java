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

import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

/**
 * The fields of a scenario as the course editor shows them, with the limits
 * of the editor. The keys are the field keys of the view of the course
 * editor (<code>CommTrainerScenarioView</code>) and the field of a
 * {@link ScenarioFinding}. The e-mail variant of the opening line
 * (<code>emailOpeningLine</code>) has the key {@link #OPENING_LINE}: both
 * are the same field of the scenario.
 * <p>
 * The maximum lengths are about twice the longest text of the four
 * templates: room for an own scenario, and a limit for the size of the
 * instructions that the compiler builds from the fields.
 *
 * Initial date: 2026-12-09<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public final class ScenarioFields {

	/**
	 * The choice of the communication model: <code>modelKey</code> and, for a
	 * model of OpenOlat, its name <code>communicationModel</code>. The most
	 * characters are the limit of the name.
	 */
	public static final String MODEL = "model";
	/**
	 * The name of the user defined model, <code>communicationModel</code>: the
	 * Markdown file has it as a field of its own
	 */
	public static final String MODEL_NAME = "communicationModel";
	public static final String TITLE = "title";
	public static final String CONVERSATION_GOAL = "conversationGoal";
	public static final String SETTING = "setting";
	public static final String LEARNER_BRIEFING = "learnerBriefing";
	public static final String LEARNER_NAME = "learnerName";
	public static final String LEARNER_ADDRESS = "learnerAddress";
	public static final String REGISTER = "register";
	public static final String MAX_LEARNER_TURNS = "maxLearnerTurns";
	public static final String PERSON_NAME = "personName";
	public static final String PERSON_ADDRESS = "simulatedPersonAddress";
	public static final String PERSON_ROLE = "personRole";
	public static final String LEARNER_ROLE = "learnerRole";
	public static final String PERSON_SITUATION = "personSituation";
	public static final String PERSONA = "persona";
	public static final String VOICE = "voice";
	public static final String VOICE_MOOD = "voiceMood";
	public static final String OPENING_LINE = "openingLine";
	public static final String EMAIL_SUBJECT = "emailSubject";
	public static final String PERSON_SIGNATURE = "simulatedPersonSignature";
	public static final String SURFACE_TOPICS = "surfaceTopics";
	public static final String DISCLOSURE_BLOCKERS = "disclosureBlockers";
	public static final String HIDDEN_INTERESTS = "hiddenInterests";
	public static final String RESPONSE_RULES = "responseRules";
	public static final String ANTI_PATTERNS = "antiPatterns";
	public static final String RESTRAINT_RULE = "restraintRule";
	public static final String CLOSING_RULE = "closingRule";
	public static final String TOPIC_LIMITS = "topicLimits";
	public static final String SUCCESS_CONDITIONS = "successConditions";
	public static final String ABORT_CRITERIA = "abortCriteria";
	public static final String OBSERVATION_FOCUS = "observationFocus";
	public static final String STUCK_SIGNAL = "stuckSignal";
	public static final String DEVIATION_EXAMPLES = "deviationExamples";
	public static final String SUMMARY_QUESTION = "summaryQuestion";
	/** The level of the interventions of the Facilitator at the start, optional */
	public static final String INTERVENTION_LEVEL = "interventionLevel";
	/**
	 * The criteria of the evaluation. Name and levels come from the rubric of
	 * the form, see {@link ScenarioRubric}; the description of each criterion
	 * has the key {@link #criterionDescription(int)}.
	 */
	public static final String CRITERIA = "rubric";
	/** The medium, chat or e-mail */
	public static final String MEDIUM = "channel";
	public static final String LANGUAGE = "language";

	/** The fewest criteria of a communication model: fewer criteria give no radar chart */
	public static final int MIN_CRITERIA = 3;
	/**
	 * The most rows of all rubrics of a form, a limit for the size of the
	 * instructions and of the reply of the evaluation
	 */
	public static final int MAX_CRITERIA = 20;
	/** The most characters of the name of a criterion, one line */
	public static final int MAX_CRITERION_NAME_LENGTH = 100;
	/** The most characters of the text of one level of a criterion */
	public static final int MAX_LEVEL_LENGTH = 400;
	/** The most characters of the description of a criterion */
	public static final int MAX_CRITERION_DESCRIPTION_LENGTH = 600;

	/**
	 * The limits of a list field: the fewest and the most entries, the most
	 * characters of one entry
	 */
	public record ListLimit(int minEntries, int maxEntries, int maxEntryLength) {
		//
	}

	private static final Map<String, Integer> MAX_LENGTHS = Map.ofEntries(
			Map.entry(MODEL, 255),
			Map.entry(TITLE, 200),
			Map.entry(CONVERSATION_GOAL, 500),
			Map.entry(SETTING, 3000),
			Map.entry(LEARNER_BRIEFING, 2000),
			Map.entry(LEARNER_NAME, 100),
			Map.entry(LEARNER_ADDRESS, 255),
			Map.entry(PERSON_NAME, 100),
			Map.entry(PERSON_ADDRESS, 255),
			Map.entry(PERSON_ROLE, 255),
			Map.entry(LEARNER_ROLE, 255),
			Map.entry(PERSON_SITUATION, 2000),
			Map.entry(PERSONA, 1000),
			Map.entry(OPENING_LINE, 2000),
			Map.entry(EMAIL_SUBJECT, CommTrainerInputValidator.EMAIL_MAX_SUBJECT_LENGTH),
			Map.entry(PERSON_SIGNATURE, 500),
			Map.entry(SURFACE_TOPICS, 500),
			Map.entry(DISCLOSURE_BLOCKERS, 500),
			Map.entry(ANTI_PATTERNS, 1000),
			Map.entry(RESTRAINT_RULE, 1000),
			Map.entry(CLOSING_RULE, 1000),
			Map.entry(TOPIC_LIMITS, 1000),
			Map.entry(STUCK_SIGNAL, 300),
			Map.entry(DEVIATION_EXAMPLES, 500),
			Map.entry(SUMMARY_QUESTION, 300));

	private static final Map<String, ListLimit> LIST_LIMITS = Map.of(
			SUCCESS_CONDITIONS, new ListLimit(1, 10, 500),
			HIDDEN_INTERESTS, new ListLimit(0, 10, 600),
			RESPONSE_RULES, new ListLimit(1, 20, 1000),
			OBSERVATION_FOCUS, new ListLimit(0, 15, 300),
			ABORT_CRITERIA, new ListLimit(1, 10, 500));

	/**
	 * The most characters of any text of a scenario: the longest limit of a
	 * text field, a list entry, a criterion name, level or description. The
	 * input guard runs no pattern on a longer text.
	 */
	public static final int MAX_TEXT_LENGTH = IntStream.concat(
			IntStream.concat(MAX_LENGTHS.values().stream().mapToInt(Integer::intValue),
					LIST_LIMITS.values().stream().mapToInt(ListLimit::maxEntryLength)),
			IntStream.of(MAX_CRITERION_NAME_LENGTH, MAX_LEVEL_LENGTH, MAX_CRITERION_DESCRIPTION_LENGTH)).max().orElse(0);

	/** The fields that hold one line of text */
	private static final Set<String> ONE_LINE = Set.of(TITLE, LEARNER_NAME, LEARNER_ADDRESS, PERSON_NAME,
			PERSON_ADDRESS, PERSON_ROLE, LEARNER_ROLE, EMAIL_SUBJECT);

	private ScenarioFields() {
		//
	}

	/**
	 * @param field A key of a text field
	 * @return The most characters of the field, 0 for a key without a limit
	 */
	public static int maxLength(String field) {
		return MAX_LENGTHS.getOrDefault(field, 0).intValue();
	}

	/**
	 * @param field A key of a list field
	 * @return The limits of the list, <code>null</code> for another key
	 */
	public static ListLimit listLimit(String field) {
		return LIST_LIMITS.get(field);
	}

	/**
	 * @param index The position of the criterion, starting with 0
	 * @return The field key of the description of the criterion
	 */
	public static String criterionDescription(int index) {
		return CRITERIA + "." + index + ".description";
	}

	/**
	 * @param field A field key, can be <code>null</code>
	 * @return The position of the criterion of a key of
	 *         {@link #criterionDescription(int)}, -1 for another key
	 */
	public static int criterionIndex(String field) {
		if (field == null || !field.startsWith(CRITERIA + ".") || !field.endsWith(".description")) {
			return -1;
		}
		String index = field.substring(CRITERIA.length() + 1, field.length() - ".description".length());
		try {
			return Integer.parseInt(index);
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	/**
	 * The fields of the section "Evaluation and feedback" in the tab
	 * "Evaluation" of the course editor: the criteria, the description of
	 * each criterion and the guiding question of the summary. The tab
	 * "Scenario" edits all other fields.
	 *
	 * @param field A field key, can be <code>null</code>
	 * @return true for a field of the section "Evaluation and feedback"
	 */
	public static boolean isEvaluationField(String field) {
		return CRITERIA.equals(field) || SUMMARY_QUESTION.equals(field) || criterionIndex(field) >= 0;
	}

	/**
	 * @return true for a field of one line of text
	 */
	public static boolean isOneLine(String field) {
		return ONE_LINE.contains(field);
	}
}
