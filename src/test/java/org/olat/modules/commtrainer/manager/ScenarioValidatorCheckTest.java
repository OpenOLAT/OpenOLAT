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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Test;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Email;
import org.olat.modules.commtrainer.model.CommTrainerScenario.FacilitatorBriefing;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Frame;
import org.olat.modules.commtrainer.model.CommTrainerScenario.ResponseRule;
import org.olat.modules.commtrainer.model.CommTrainerScenario.SimulatedPerson;

/**
 * The check of the course editor: findings with field, message key and
 * arguments.
 *
 * Initial date: 2026-12-09<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class ScenarioValidatorCheckTest {


	@Test
	public void check_releaseExamplesHaveNoFinding() {
		for (String fileName : ScenarioExamples.RELEASE_EXAMPLES) {
			CommTrainerScenario example = CommTrainerTestScenarios.example(fileName);
			assertThat(ScenarioValidator.check(example)).as(fileName).isEmpty();
			assertThat(ScenarioValidator.check(example, 15)).as(fileName).isEmpty();
		}
		assertThat(ScenarioValidator.check(CommTrainerTestScenarios.email())).isEmpty();
	}

	@Test
	public void check_nullScenario() {
		assertThat(ScenarioValidator.check(null))
			.containsExactly(ScenarioFinding.of(null, ScenarioValidator.MSG_INVALID));
	}

	@Test
	public void check_emptyScenarioNamesEveryMandatoryField() {
		CommTrainerScenario empty = ScenarioRubric.withCriteria(ScenarioDefaults.empty("de"), CommTrainerTestScenarios.activeListening().criteria());
		List<ScenarioFinding> findings = ScenarioValidator.check(empty);
		assertThat(findings).extracting(ScenarioFinding::field).containsExactly(
				ScenarioFields.TITLE, ScenarioFields.MODEL, ScenarioFields.CONVERSATION_GOAL, ScenarioFields.SETTING,
				ScenarioFields.LEARNER_BRIEFING, ScenarioFields.REGISTER, ScenarioFields.PERSON_NAME,
				ScenarioFields.PERSON_ROLE, ScenarioFields.LEARNER_ROLE, ScenarioFields.PERSON_SITUATION,
				ScenarioFields.PERSONA, ScenarioFields.OPENING_LINE, ScenarioFields.SURFACE_TOPICS,
				ScenarioFields.DISCLOSURE_BLOCKERS, ScenarioFields.RESPONSE_RULES, ScenarioFields.ANTI_PATTERNS,
				ScenarioFields.RESTRAINT_RULE, ScenarioFields.CLOSING_RULE, ScenarioFields.TOPIC_LIMITS,
				ScenarioFields.SUCCESS_CONDITIONS, ScenarioFields.ABORT_CRITERIA, ScenarioFields.STUCK_SIGNAL,
				ScenarioFields.DEVIATION_EXAMPLES, ScenarioFields.SUMMARY_QUESTION);
		assertThat(findings).filteredOn(f -> ScenarioFields.TITLE.equals(f.field())).singleElement()
			.isEqualTo(ScenarioFinding.of(ScenarioFields.TITLE, ScenarioValidator.MSG_MANDATORY));
		assertThat(findings).filteredOn(f -> ScenarioFields.MODEL.equals(f.field())).singleElement()
			.extracting(ScenarioFinding::messageKey).isEqualTo(ScenarioValidator.MSG_MODEL);
		assertThat(findings).filteredOn(f -> ScenarioFields.SUCCESS_CONDITIONS.equals(f.field())).singleElement()
			.extracting(ScenarioFinding::messageKey).isEqualTo(ScenarioValidator.MSG_LIST_MIN);
	}

	@Test
	public void check_maxLengthAndOneLine() {
		CommTrainerScenario s = CommTrainerTestScenarios.activeListening();
		String tooLong = "x".repeat(ScenarioFields.maxLength(ScenarioFields.TITLE) + 1);
		assertThat(ScenarioValidator.check(withTitle(s, tooLong))).containsExactly(
				ScenarioFinding.of(ScenarioFields.TITLE, ScenarioValidator.MSG_TOO_LONG, ScenarioFields.maxLength(ScenarioFields.TITLE)));
		assertThat(ScenarioValidator.check(withTitle(s, "Zeile 1\nZeile 2"))).containsExactly(
				ScenarioFinding.of(ScenarioFields.TITLE, ScenarioValidator.MSG_ONE_LINE));
		assertThat(ScenarioFields.maxLength(ScenarioFields.SETTING)).isGreaterThan(s.setting().length());
	}

	@Test
	public void check_listSizeAndEntryLength() {
		CommTrainerScenario s = CommTrainerTestScenarios.activeListening();
		List<String> eleven = Collections.nCopies(11, "Bedingung");
		assertThat(ScenarioValidator.check(withSuccessConditions(s, eleven))).containsExactly(
				ScenarioFinding.of(ScenarioFields.SUCCESS_CONDITIONS, ScenarioValidator.MSG_LIST_MAX, 10));

		List<String> longEntry = new ArrayList<>(List.of("Kurz", "x".repeat(501)));
		assertThat(ScenarioValidator.check(withSuccessConditions(s, longEntry))).containsExactly(
				ScenarioFinding.of(ScenarioFields.SUCCESS_CONDITIONS, ScenarioValidator.MSG_ENTRY_TOO_LONG, 2, 500));

		assertThat(ScenarioValidator.check(withSuccessConditions(s, List.of()))).containsExactly(
				ScenarioFinding.of(ScenarioFields.SUCCESS_CONDITIONS, ScenarioValidator.MSG_LIST_MIN));
		ScenarioFinding finding = ScenarioValidator.check(withSuccessConditions(s, longEntry)).get(0);
		assertThat(finding.argsArray()).containsExactly("2", "500");
	}

	@Test
	public void check_responseRuleIdsUnique() {
		CommTrainerScenario s = CommTrainerTestScenarios.activeListening();
		List<ResponseRule> rules = List.of(new ResponseRule("R1", "Eins"), new ResponseRule("R1", "Zwei"));
		assertThat(ScenarioValidator.check(withRules(s, rules))).containsExactly(
				ScenarioFinding.of(ScenarioFields.RESPONSE_RULES, ScenarioValidator.MSG_VALUE));
	}

	@Test
	public void check_learnerTurnsBetweenMinimumAndInstanceLimit() {
		CommTrainerScenario s = CommTrainerTestScenarios.activeListening();
		assertThat(ScenarioValidator.check(withTurns(s, 2), 15)).containsExactly(
				ScenarioFinding.of(ScenarioFields.MAX_LEARNER_TURNS, ScenarioValidator.MSG_NUMBER_RANGE,
						ScenarioValidator.MIN_LEARNER_TURNS, 15));
		assertThat(ScenarioValidator.check(withTurns(s, 15), 15)).isEmpty();
		assertThat(ScenarioValidator.check(withTurns(s, 16), 15)).hasSize(1);
		// the status check of the course editor uses the limit of the format
		assertThat(ScenarioValidator.check(withTurns(s, 16))).isEmpty();
		assertThat(ScenarioValidator.check(withTurns(s, ScenarioValidator.MAX_LEARNER_TURNS + 1))).hasSize(1);

		// the e-mail exchange keeps its own, lower limit
		CommTrainerScenario email = CommTrainerTestScenarios.email();
		assertThat(ScenarioValidator.check(withTurns(email, 11), 15)).containsExactly(
				ScenarioFinding.of(ScenarioFields.MAX_LEARNER_TURNS, ScenarioValidator.MSG_NUMBER_RANGE,
						ScenarioValidator.MIN_EMAIL_LEARNER_TURNS, ScenarioValidator.MAX_EMAIL_LEARNER_TURNS));
		// an instance limit under the minimum keeps the minimum valid
		assertThat(ScenarioValidator.check(withTurns(s, ScenarioValidator.MIN_LEARNER_TURNS), 1)).isEmpty();
	}

	@Test
	public void check_emailFieldsMandatoryForEmail() {
		CommTrainerScenario email = CommTrainerTestScenarios.email();
		CommTrainerScenario blank = withEmail(email, CommTrainerMedium.EMAIL, new Email(" ", "", "", "", "no address"));
		assertThat(ScenarioValidator.check(blank)).containsExactly(
				ScenarioFinding.of(ScenarioFields.LEARNER_NAME, ScenarioValidator.MSG_MANDATORY),
				ScenarioFinding.of(ScenarioFields.LEARNER_ADDRESS, ScenarioValidator.MSG_EMAIL_ADDRESS),
				ScenarioFinding.of(ScenarioFields.PERSON_ADDRESS, ScenarioValidator.MSG_MANDATORY),
				ScenarioFinding.of(ScenarioFields.EMAIL_SUBJECT, ScenarioValidator.MSG_MANDATORY),
				ScenarioFinding.of(ScenarioFields.PERSON_SIGNATURE, ScenarioValidator.MSG_MANDATORY));
		// a missing block: the same findings
		assertThat(ScenarioValidator.check(withEmail(email, CommTrainerMedium.EMAIL, null)))
			.extracting(ScenarioFinding::field).containsExactly(ScenarioFields.LEARNER_NAME, ScenarioFields.LEARNER_ADDRESS,
					ScenarioFields.PERSON_ADDRESS, ScenarioFields.EMAIL_SUBJECT, ScenarioFields.PERSON_SIGNATURE);
		// a chat has no e-mail block
		CommTrainerScenario chat = CommTrainerTestScenarios.activeListening();
		assertThat(ScenarioValidator.check(withEmail(chat, CommTrainerMedium.CHAT, email.email()))).containsExactly(
				ScenarioFinding.of(ScenarioFields.MEDIUM, ScenarioValidator.MSG_VALUE));
	}

	@Test
	public void check_criteriaOneFinding() {
		CommTrainerScenario s = CommTrainerTestScenarios.activeListening();
		Criterion c = s.criteria().get(0);
		Criterion broken = new Criterion(c.id(), c.name(), c.description(), c.focus(), List.of("nur eine Stufe"),
				c.spelling(), c.reaction(), c.minFindings());
		CommTrainerScenario wrong = new CommTrainerScenario(s.modelKey(), s.language(), s.title(),
				s.communicationModel(), s.setting(), s.learnerBriefing(), s.conversationGoal(), s.successConditions(),
				s.simulatedPerson(), s.facilitatorBriefing(), s.frame(), List.of(broken), s.medium(), s.email());
		assertThat(ScenarioValidator.check(wrong)).containsExactly(
				ScenarioFinding.of(ScenarioFields.CRITERIA, ScenarioValidator.MSG_CRITERIA));
	}

	/**
	 * The description of a criterion is edited in the course editor: a
	 * finding at its own field. Name and levels come from the rubric.
	 */
	@Test
	public void check_criterionDescription() {
		CommTrainerScenario s = CommTrainerTestScenarios.activeListening();
		List<Criterion> criteria = new ArrayList<>(s.criteria());
		Criterion first = criteria.get(0);
		Criterion third = criteria.get(2);
		criteria.set(0, new Criterion(first.id(), first.name(), " ", first.focus(), first.levels(), false, false, null));
		criteria.set(2, new Criterion(third.id(), third.name(), "d".repeat(ScenarioFields.MAX_CRITERION_DESCRIPTION_LENGTH + 1),
				third.focus(), third.levels(), false, false, null));
		CommTrainerScenario wrong = ScenarioRubric.withCriteria(s, criteria);
		assertThat(ScenarioValidator.check(wrong)).containsExactly(
				ScenarioFinding.of(ScenarioFields.criterionDescription(0), ScenarioValidator.MSG_MANDATORY),
				ScenarioFinding.of(ScenarioFields.criterionDescription(2), ScenarioValidator.MSG_TOO_LONG,
						ScenarioFields.MAX_CRITERION_DESCRIPTION_LENGTH));
		// the rules of the format still need the description
		assertThat(ScenarioValidator.validate(wrong)).anyMatch(error -> error.contains("criteria[0].description"));
	}

	@Test
	public void check_voiceAndMood() {
		CommTrainerScenario s = CommTrainerTestScenarios.activeListening();
		SimulatedPerson p = s.simulatedPerson();
		SimulatedPerson person = new SimulatedPerson(p.name(), p.role(), p.situation(), p.persona(), p.register(),
				p.openingLine(), p.hiddenInterests(), p.responseRules(), p.learnerRole(), p.surfaceTopics(),
				p.disclosureBlockers(), p.antiPatterns(), p.restraintRule(), p.closingRule(), "robot", "ecstatic");
		assertThat(ScenarioValidator.check(withPerson(s, person))).containsExactly(
				ScenarioFinding.of(ScenarioFields.VOICE, ScenarioValidator.MSG_VALUE),
				ScenarioFinding.of(ScenarioFields.VOICE_MOOD, ScenarioValidator.MSG_VALUE));
	}

	/**
	 * A scenario without findings plays: it also passes the rules of the
	 * format.
	 */
	@Test
	public void check_noFindingMeansValid() {
		CommTrainerScenario s = withTurns(CommTrainerTestScenarios.activeListening(), 15);
		assertThat(ScenarioValidator.check(s, 15)).isEmpty();
		assertThat(ScenarioValidator.validate(s)).isEmpty();
	}

	private static CommTrainerScenario withTitle(CommTrainerScenario s, String title) {
		return ScenarioResolverTest.changedTitle(s, title);
	}

	private static CommTrainerScenario withSuccessConditions(CommTrainerScenario s, List<String> conditions) {
		return new CommTrainerScenario(s.modelKey(), s.language(), s.title(), s.communicationModel(), s.setting(),
				s.learnerBriefing(), s.conversationGoal(), conditions, s.simulatedPerson(), s.facilitatorBriefing(),
				s.frame(), s.criteria(), s.medium(), s.email());
	}

	private static CommTrainerScenario withTurns(CommTrainerScenario s, int turns) {
		return new CommTrainerScenario(s.modelKey(), s.language(), s.title(), s.communicationModel(), s.setting(),
				s.learnerBriefing(), s.conversationGoal(), s.successConditions(), s.simulatedPerson(),
				s.facilitatorBriefing(), new Frame(s.frame().topicLimits(), turns, s.frame().interventionLevel()), s.criteria(), s.medium(), s.email());
	}

	private static CommTrainerScenario withEmail(CommTrainerScenario s, CommTrainerMedium medium, Email email) {
		return new CommTrainerScenario(s.modelKey(), s.language(), s.title(), s.communicationModel(), s.setting(),
				s.learnerBriefing(), s.conversationGoal(), s.successConditions(), s.simulatedPerson(),
				s.facilitatorBriefing(), s.frame(), s.criteria(), medium, email);
	}

	private static CommTrainerScenario withRules(CommTrainerScenario s, List<ResponseRule> rules) {
		SimulatedPerson p = s.simulatedPerson();
		return withPerson(s, new SimulatedPerson(p.name(), p.role(), p.situation(), p.persona(), p.register(),
				p.openingLine(), p.hiddenInterests(), rules, p.learnerRole(), p.surfaceTopics(), p.disclosureBlockers(),
				p.antiPatterns(), p.restraintRule(), p.closingRule(), p.voice(), p.voiceMood()));
	}

	private static CommTrainerScenario withPerson(CommTrainerScenario s, SimulatedPerson person) {
		FacilitatorBriefing b = s.facilitatorBriefing();
		return new CommTrainerScenario(s.modelKey(), s.language(), s.title(), s.communicationModel(), s.setting(),
				s.learnerBriefing(), s.conversationGoal(), s.successConditions(), person, b, s.frame(), s.criteria(),
				s.medium(), s.email());
	}

	/**
	 * The start value of the interventions is optional: a scenario without
	 * it uses the default level of the Facilitator policy.
	 */
	@Test
	public void check_interventionLevelRange() {
		CommTrainerScenario s = CommTrainerTestScenarios.activeListening();
		for (Integer level : Arrays.asList(null, 0, 1, 2, 3)) {
			assertThat(ScenarioValidator.check(withLevel(s, level), 15)).as("level " + level)
				.extracting(ScenarioFinding::field).doesNotContain(ScenarioFields.INTERVENTION_LEVEL);
			assertThat(ScenarioValidator.validate(withLevel(s, level))).as("level " + level).isEmpty();
		}
		for (Integer level : List.of(-1, 4)) {
			assertThat(ScenarioValidator.check(withLevel(s, level), 15)).as("level " + level)
				.containsExactly(ScenarioFinding.of(ScenarioFields.INTERVENTION_LEVEL, ScenarioValidator.MSG_VALUE));
			assertThat(ScenarioValidator.validate(withLevel(s, level))).as("level " + level).isNotEmpty();
		}
	}

	private static CommTrainerScenario withLevel(CommTrainerScenario s, Integer level) {
		return new CommTrainerScenario(s.modelKey(), s.language(), s.title(), s.communicationModel(), s.setting(),
				s.learnerBriefing(), s.conversationGoal(), s.successConditions(), s.simulatedPerson(),
				s.facilitatorBriefing(), new Frame(s.frame().topicLimits(), 15, level), s.criteria(), s.medium(), s.email());
	}
}
