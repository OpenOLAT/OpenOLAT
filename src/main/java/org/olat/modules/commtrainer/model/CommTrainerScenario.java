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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Immutable description of one Communication Trainer scenario: the key of its
 * communication model, the briefing for the Learner, the Simulated person, the Facilitator briefing, the frame of the
 * conversation and the evaluation criteria. A course element stores its
 * scenario as JSON, see <code>ScenarioJson</code>; the examples are Markdown
 * files, see <code>ScenarioMarkdown</code>. A scenario has no id: the course
 * element that stores it is its identity.
 * <p>
 * <code>medium</code> is the chat (default, also for a missing field) or the
 * e-mail exchange. Only an e-mail scenario has the block <code>email</code>.
 * <p>
 * Reading ignores exactly one field that is not part of the format: the
 * block <code>feedback</code>, the structure of the evaluation that an
 * earlier prototype stored with the scenario. The course element sets the
 * texts of the evaluation now. Every other unknown field is an error.
 *
 * Initial date: 2026-11-19<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
@JsonIgnoreProperties(value = { "feedback" })
public record CommTrainerScenario(String modelKey, String language, String title, String communicationModel,
		String setting, String learnerBriefing, String conversationGoal, List<String> successConditions,
		SimulatedPerson simulatedPerson, FacilitatorBriefing facilitatorBriefing, Frame frame,
		List<Criterion> criteria, CommTrainerMedium medium, Email email) {

	public CommTrainerScenario {
		successConditions = unmodifiable(successConditions);
		criteria = unmodifiable(criteria);
		medium = medium == null ? CommTrainerMedium.CHAT : medium;
	}

	/**
	 * @return true for an e-mail scenario
	 */
	@JsonIgnore
	public boolean isEmailMedium() {
		return medium == CommTrainerMedium.EMAIL;
	}

	/**
	 * The fields of an e-mail scenario. The name of the Simulated person in
	 * the header of a message is <code>simulatedPerson.name</code>.
	 *
	 * @param subject The subject of the first e-mail, the
	 *        <code>openingLine</code> of the Simulated person. One line.
	 * @param simulatedPersonAddress The e-mail address of the Simulated
	 *        person, shown as sender of its e-mails and as recipient of the
	 *        e-mails of the Learner
	 * @param simulatedPersonSignature The closing and the signature at the end
	 *        of each e-mail of the Simulated person, with line breaks, for
	 *        example "Gruss\nKim Muster"
	 * @param learnerName The name shown for the Learner in the header, a role
	 *        or a function, for example "Kundendienst Steueramt"
	 * @param learnerAddress The e-mail address of the Learner in the header
	 */
	public record Email(String subject, String simulatedPersonAddress, String simulatedPersonSignature,
			String learnerName, String learnerAddress) {
		//
	}

	/**
	 * @return An unmodifiable copy of the list, null for null. Null elements
	 *         are kept, so the loader can report them.
	 */
	static <T> List<T> unmodifiable(List<T> list) {
		return list == null ? null : Collections.unmodifiableList(new ArrayList<>(list));
	}

	/**
	 * The person the AI plays. <code>situation</code> is written for the
	 * Simulated person, <code>setting</code> of the scenario for the Learner.
	 * <p>
	 * The fields from <code>learnerRole</code> to <code>closingRule</code> are
	 * English parts of the instruction of the Simulated person: they hold the
	 * text that depends on the communication model and the scenario. They can
	 * contain the placeholder <code>{name}</code> for the name of the person.
	 * <p>
	 * <code>voice</code> (optional) is the voice of the voice mode:
	 * <code>female</code> or <code>male</code>. <code>voiceMood</code>
	 * (optional) is the mood of that voice for the whole conversation, an
	 * emotion of the text to speech model, for example <code>angry</code>. See
	 * <code>CommTrainerVoiceStyle</code>. Without these fields the voice of the
	 * instance speaks without a mood.
	 */
	public record SimulatedPerson(String name, String role, String situation, String persona, String register,
			String openingLine, List<String> hiddenInterests, List<ResponseRule> responseRules,
			String learnerRole, String surfaceTopics, String disclosureBlockers, String antiPatterns,
			String restraintRule, String closingRule, String voice, String voiceMood) {

		public SimulatedPerson {
			hiddenInterests = unmodifiable(hiddenInterests);
			responseRules = unmodifiable(responseRules);
		}
	}

	public record ResponseRule(String id, String rule) {
		//
	}

	/**
	 * The fields of the Facilitator. <code>stuckSignal</code>,
	 * <code>deviationExamples</code> and <code>summaryQuestion</code> are
	 * English parts of the instructions of the Facilitator monitor and the
	 * evaluation. They can contain the placeholder <code>{name}</code> for the
	 * name of the Simulated person.
	 * <p>
	 * <code>debriefing</code> (optional) says which fixed blocks the
	 * evaluation writes besides the criteria. <code>null</code> means all of
	 * them, see {@link Debriefing#ALL}.
	 */
	public record FacilitatorBriefing(List<String> observationFocus, List<String> abortCriteria, String stuckSignal,
			String deviationExamples, String summaryQuestion, Debriefing debriefing) {

		public FacilitatorBriefing {
			observationFocus = unmodifiable(observationFocus);
			abortCriteria = unmodifiable(abortCriteria);
		}

		/**
		 * A briefing with all blocks of the debriefing.
		 */
		public FacilitatorBriefing(List<String> observationFocus, List<String> abortCriteria, String stuckSignal,
				String deviationExamples, String summaryQuestion) {
			this(observationFocus, abortCriteria, stuckSignal, deviationExamples, summaryQuestion, null);
		}

		/**
		 * @return The blocks of the debriefing, all of them without a setting
		 */
		public Debriefing debriefingOrDefault() {
			return debriefing == null ? Debriefing.ALL : debriefing;
		}

		/**
		 * @return The briefing with other blocks of the debriefing
		 */
		public FacilitatorBriefing withDebriefing(Debriefing blocks) {
			return new FacilitatorBriefing(observationFocus, abortCriteria, stuckSignal, deviationExamples,
					summaryQuestion, blocks);
		}
	}

	/**
	 * The fixed blocks of the debriefing that the evaluation writes besides
	 * the criteria. The course editor switches each one on and off in the
	 * tab "Evaluation".
	 *
	 * @param summary The summary, the answer to the key question
	 * @param simulatedPersonView How the conversation came across to the
	 *        Simulated person, in the first person
	 * @param nextTask The task for the next conversation
	 */
	public record Debriefing(boolean summary, boolean simulatedPersonView, boolean nextTask) {

		/** All blocks, the default */
		public static final Debriefing ALL = new Debriefing(true, true, true);
	}

	/**
	 * The frame of the conversation. <code>interventionLevel</code>
	 * (optional) is the level of the interventions of the Facilitator at the
	 * start of a conversation, 0 to 3; the Learner can change it during the
	 * conversation. <code>null</code> means {@link #DEFAULT_INTERVENTION_LEVEL}:
	 * a scenario from before the field keeps its JSON and its hash.
	 */
	public record Frame(String topicLimits, int maxLearnerTurns, Integer interventionLevel) {

		/** The level of a scenario without <code>interventionLevel</code> */
		public static final int DEFAULT_INTERVENTION_LEVEL = 2;

		/**
		 * @return <code>interventionLevel</code>, or
		 *         {@link #DEFAULT_INTERVENTION_LEVEL} if it is not set
		 */
		public int interventionLevelOrDefault() {
			return interventionLevel == null ? DEFAULT_INTERVENTION_LEVEL : interventionLevel.intValue();
		}
	}

	/**
	 * One evaluation criterion: one row of a rubric of the form. The level
	 * texts follow the order of the values of the scale, from the lowest to
	 * the highest value, see {@link RubricScale}.
	 * <p>
	 * A criterion of a communication model or of an imported scenario has no
	 * form: it has exactly 4 level texts and no scale, the levels 0 to 3 are
	 * its values ({@link #scaleOrDefault()}). A criterion of a rubric has the
	 * scale, the weight and the rubric of its row, and one level text per
	 * step or none: a continuous slider and a rubric without step labels have
	 * none, the instructions name the ends of the scale.
	 * <p>
	 * <code>spelling</code> (optional, default <code>false</code>) marks a
	 * criterion about spelling, grammar and punctuation: the evaluation
	 * returns its errors as findings, Java checks each finding against the
	 * Learner text and sets the level from the number of verified findings,
	 * see {@link #levelForFindings(int)}.
	 * <p>
	 * <code>reaction</code> (optional, default <code>false</code>) marks a
	 * criterion about a reaction of the Learner to an objection, a question or
	 * a feeling of the Simulated person: a level above the lowest needs a
	 * verified quote from a Learner turn after the turn of the event.
	 * <p>
	 * <code>minFindings</code> (optional, only for a spelling criterion) holds
	 * the smallest number of findings for each level from the lowest to the
	 * highest, for example <code>[7, 4, 1, 0]</code> for 4 levels.
	 * <code>null</code> means the default, see {@link #levelForFindings(int)}.
	 *
	 * @param endLabel The label of the right end of the row, <code>null</code>
	 *        for a row with one label
	 * @param rubricId The id of the rubric of the row, <code>null</code>
	 *        without a form
	 * @param rubricName The name of the rubric as the form editor shows it,
	 *        <code>null</code> for a rubric without name and for the rubric
	 *        that the trainer creates
	 * @param scale The scale of the row, <code>null</code> without a form
	 * @param weight The weight of the row for the points, <code>null</code> for 1
	 */
	public record Criterion(String id, String name, String description, boolean focus, List<String> levels,
			boolean spelling, boolean reaction, List<Integer> minFindings, String endLabel, String rubricId,
			String rubricName, RubricScale scale, Integer weight) {

		/**
		 * The default of <code>minFindings</code> for 4 levels: more than 6
		 * findings is level 0, 4 to 6 level 1, 1 to 3 level 2, none level 3
		 */
		public static final List<Integer> DEFAULT_MIN_FINDINGS = List.of(7, 4, 1, 0);

		public Criterion {
			levels = unmodifiable(levels);
			minFindings = unmodifiable(minFindings);
		}

		/**
		 * A criterion without a form.
		 */
		public Criterion(String id, String name, String description, boolean focus, List<String> levels,
				boolean spelling, boolean reaction, List<Integer> minFindings) {
			this(id, name, description, focus, levels, spelling, reaction, minFindings, null, null, null, null, null);
		}

		/**
		 * @return The criterion with the settings that the course editor edits
		 */
		public Criterion withSettings(String newDescription, boolean newFocus) {
			return new Criterion(id, name, newDescription, newFocus, levels, spelling, reaction, minFindings, endLabel,
					rubricId, rubricName, scale, weight);
		}

		/**
		 * @return The criterion with another id
		 */
		public Criterion withId(String newId) {
			return new Criterion(newId, name, description, focus, levels, spelling, reaction, minFindings, endLabel,
					rubricId, rubricName, scale, weight);
		}

		/**
		 * @return The scale of the row, the levels 0 to n - 1 for a criterion
		 *         without a form
		 */
		public RubricScale scaleOrDefault() {
			if (scale != null) {
				return scale;
			}
			return RubricScale.ofLevels(levels == null || levels.isEmpty() ? 4 : levels.size());
		}

		/**
		 * @return The number of levels
		 */
		@JsonIgnore
		public int getNumberOfLevels() {
			return scaleOrDefault().steps();
		}

		/**
		 * @return The weight, 1 without one
		 */
		public int weightOrDefault() {
			return weight == null ? 1 : weight.intValue();
		}

		/**
		 * @return The text of a level, <code>null</code> if the criterion has
		 *         no text for it
		 */
		public String levelText(int level) {
			if (levels == null || level < 0 || level >= levels.size()) {
				return null;
			}
			String text = levels.get(level);
			return text == null || text.isBlank() ? null : text;
		}

		/**
		 * @return true if the criterion has a text for at least one level
		 */
		@JsonIgnore
		public boolean hasLevelTexts() {
			return levels != null && levels.stream().anyMatch(text -> text != null && !text.isBlank());
		}

		/**
		 * @return The level for a number of verified findings of a spelling
		 *         criterion, from the lowest (many findings) to the highest
		 *         (none)
		 */
		public int levelForFindings(int findings) {
			int highest = getNumberOfLevels() - 1;
			if (minFindings != null && minFindings.size() == highest + 1) {
				for (int level = 0; level < minFindings.size(); level++) {
					Integer minimum = minFindings.get(level);
					if (minimum != null && findings >= minimum.intValue()) {
						return level;
					}
				}
				return highest;
			}
			// the default bands of 4 levels, spread over the levels of the scale
			int band = DEFAULT_MIN_FINDINGS.size() - 1;
			for (int i = 0; i < DEFAULT_MIN_FINDINGS.size(); i++) {
				if (findings >= DEFAULT_MIN_FINDINGS.get(i).intValue()) {
					band = i;
					break;
				}
			}
			return (int) Math.round(band * highest / (double) (DEFAULT_MIN_FINDINGS.size() - 1));
		}
	}
}
