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
import static org.assertj.core.api.Assertions.tuple;

import java.util.Collections;
import java.util.List;

import org.junit.Test;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Email;
import org.olat.modules.commtrainer.model.CommTrainerScenario.FacilitatorBriefing;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Frame;
import org.olat.modules.commtrainer.model.CommTrainerScenario.SimulatedPerson;

/**
 * The rules of <code>scenario-format.md</code> chapter 9, separate from the
 * parsing of the files.
 *
 * Initial date: 2026-11-30<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class ScenarioValidatorTest {


	@Test
	public void validate_defaultScenarioHasNoError() {
		assertThat(ScenarioValidator.validate(CommTrainerTestScenarios.activeListening())).isEmpty();
	}

	@Test
	public void validate_modelKeyAndRegister() {
		CommTrainerScenario s = CommTrainerTestScenarios.activeListening();
		CommTrainerScenario wrong = new CommTrainerScenario("Active Listening", "en", s.title(),
				s.communicationModel(), s.setting(), s.learnerBriefing(), s.conversationGoal(), s.successConditions(),
				withRegister(s.simulatedPerson(), "Ihr"), s.facilitatorBriefing(), s.frame(), s.criteria(), s.medium(), s.email());
		assertThat(ScenarioValidator.validate(wrong)).hasSize(2)
			.anySatisfy(e -> assertThat(e).startsWith("modelKey must match"))
			.anySatisfy(e -> assertThat(e).startsWith("simulatedPerson.register must be one of"));
	}

	/**
	 * The model key and the e-mail address of a stored scenario of an
	 * imported course can be long: no stack overflow, no quadratic time.
	 */
	@Test
	public void validate_longModelKeyAndAddress() {
		CommTrainerScenario s = CommTrainerTestScenarios.activeListening();
		for (String key : List.of("Ab", "ActiveListening", "Custom", "A1", "A" + "b".repeat(39))) {
			assertThat(ScenarioValidator.validate(withModelKey(s, key))).as(key).isEmpty();
		}
		for (String key : List.of("A", "a", "active.listening", "aktivesZuhoeren", "1A", "A b", "Ab\n", "A-b",
				"A" + "b".repeat(40))) {
			assertThat(ScenarioValidator.validate(withModelKey(s, key))).as(key).singleElement()
				.satisfies(e -> assertThat(e).startsWith("modelKey must match"));
		}
		long start = System.nanoTime();
		assertThat(ScenarioValidator.validate(withModelKey(s, "A" + "b".repeat(100_000)))).hasSize(1);

		CommTrainerScenario email = CommTrainerTestScenarios.email();
		Email e = email.email();
		Email longAddress = new Email(e.subject(), "a@" + "b.".repeat(50_000) + "\"", e.simulatedPersonSignature(),
				e.learnerName(), e.learnerAddress());
		assertThat(ScenarioValidator.validate(withMedium(email, email.medium(), longAddress, email.frame())))
			.singleElement().satisfies(m -> assertThat(m).startsWith("email.simulatedPersonAddress is not an e-mail address"));
		assertThat((System.nanoTime() - start) / 1_000_000L).isLessThan(1000);
	}

	@Test
	public void validate_instructionFieldsAreMandatory() {
		CommTrainerScenario s = CommTrainerTestScenarios.activeListening();
		SimulatedPerson p = s.simulatedPerson();
		SimulatedPerson person = new SimulatedPerson(p.name(), p.role(), p.situation(), p.persona(), p.register(),
				p.openingLine(), p.hiddenInterests(), p.responseRules(), null, " ", null, null, null, null, null, null);
		FacilitatorBriefing b = s.facilitatorBriefing();
		FacilitatorBriefing briefing = new FacilitatorBriefing(b.observationFocus(), b.abortCriteria(), null, "", null);
		CommTrainerScenario missing = new CommTrainerScenario(null, s.language(), s.title(), s.communicationModel(),
				s.setting(), s.learnerBriefing(), s.conversationGoal(), s.successConditions(), person, briefing,
				s.frame(), s.criteria(), s.medium(), s.email());
		assertThat(ScenarioValidator.validate(missing)).containsExactlyInAnyOrder(
				"modelKey is blank",
				"simulatedPerson.learnerRole is blank",
				"simulatedPerson.surfaceTopics is blank",
				"simulatedPerson.disclosureBlockers is blank",
				"simulatedPerson.antiPatterns is blank",
				"simulatedPerson.restraintRule is blank",
				"simulatedPerson.closingRule is blank",
				"facilitatorBriefing.stuckSignal is blank",
				"facilitatorBriefing.deviationExamples is blank",
				"facilitatorBriefing.summaryQuestion is blank");
	}

	@Test
	public void validate_minFindingsAndReaction() {
		CommTrainerScenario s = CommTrainerTestScenarios.activeListening();
		List<String> levels = List.of("0", "1", "2", "3");
		assertThat(ScenarioValidator.validate(withCriteria(s,
				new Criterion("K1", "n", "d", false, levels, true, false, List.of(5, 3, 1, 0)),
				new Criterion("K2", "n", "d", false, levels, true, false, null),
				new Criterion("K3", "n", "d", false, levels, false, true, null)))).isEmpty();
		assertThat(ScenarioValidator.validate(withCriteria(s,
				new Criterion("K1", "n", "d", false, levels, false, false, List.of(7, 4, 1, 0)),
				new Criterion("K2", "n", "d", false, levels, true, false, List.of(7, 4, 1)),
				new Criterion("K3", "n", "d", false, levels, true, false, List.of(7, 4, 4, 0)),
				new Criterion("K4", "n", "d", false, levels, true, false, List.of(7, 4, 2, 1)),
				new Criterion("K5", "n", "d", false, levels, true, true, null))))
			.containsExactly(
				"criteria[0].minFindings is only allowed with \"spelling\": true",
				"criteria[1].minFindings needs exactly 4 numbers, one per level",
				"criteria[2].minFindings must fall from the lowest to the highest level and end with 0, is [7, 4, 4, 0]",
				"criteria[3].minFindings must fall from the lowest to the highest level and end with 0, is [7, 4, 2, 1]",
				"criteria[4] cannot be a spelling and a reaction criterion");
	}

	@Test
	public void validate_emailNeedsTheEmailBlock() {
		CommTrainerScenario s = CommTrainerTestScenarios.email();
		assertThat(ScenarioValidator.validate(s)).isEmpty();
		assertThat(ScenarioValidator.validate(withMedium(s, CommTrainerMedium.EMAIL, null, s.frame())))
			.containsExactly("email is missing, it is mandatory for the medium email");
		// a chat scenario must not have the block
		CommTrainerScenario chat = CommTrainerTestScenarios.activeListening();
		assertThat(ScenarioValidator.validate(withMedium(chat, CommTrainerMedium.CHAT, s.email(), chat.frame())))
			.containsExactly("email is only allowed with \"medium\": \"email\"");
		// a missing medium is the chat
		assertThat(withMedium(chat, null, null, chat.frame()).medium()).isEqualTo(CommTrainerMedium.CHAT);
	}

	@Test
	public void validate_emailFields() {
		CommTrainerScenario s = CommTrainerTestScenarios.email();
		Email blank = new Email(" ", null, "", null, "  ");
		assertThat(ScenarioValidator.validate(withMedium(s, CommTrainerMedium.EMAIL, blank, s.frame())))
			.containsExactlyInAnyOrder("email.subject is blank", "email.simulatedPersonAddress is blank",
					"email.simulatedPersonSignature is blank", "email.learnerName is blank", "email.learnerAddress is blank");

		Email wrong = new Email("Zeile 1\nZeile 2", "kim.muster", "Gruss", "Kunden\ndienst", "a b@example.ch");
		assertThat(ScenarioValidator.validate(withMedium(s, CommTrainerMedium.EMAIL, wrong, s.frame())))
			.containsExactlyInAnyOrder("email.subject must be one line",
					"email.simulatedPersonAddress is not an e-mail address: kim.muster",
					"email.learnerName must be one line",
					"email.learnerAddress is not an e-mail address: a b@example.ch");

		Email longSubject = new Email("s".repeat(151), "kim@example.ch", "Gruss", "Kundendienst", "kd@example.ch");
		assertThat(ScenarioValidator.validate(withMedium(s, CommTrainerMedium.EMAIL, longSubject, s.frame())))
			.containsExactly("email.subject has more than 150 characters");
	}

	@Test
	public void validate_maxLearnerTurnsPerMedium() {
		CommTrainerScenario email = CommTrainerTestScenarios.email();
		assertThat(ScenarioValidator.validate(withTurns(email, 2))).isEmpty();
		assertThat(ScenarioValidator.validate(withTurns(email, 10))).isEmpty();
		assertThat(ScenarioValidator.validate(withTurns(email, 1)))
			.containsExactly("frame.maxLearnerTurns must be in 2 to 10 for the medium email, is 1");
		assertThat(ScenarioValidator.validate(withTurns(email, 11)))
			.containsExactly("frame.maxLearnerTurns must be in 2 to 10 for the medium email, is 11");

		CommTrainerScenario chat = CommTrainerTestScenarios.activeListening();
		assertThat(ScenarioValidator.validate(withTurns(chat, 3))).isEmpty();
		assertThat(ScenarioValidator.validate(withTurns(chat, 30))).isEmpty();
		assertThat(ScenarioValidator.validate(withTurns(chat, 2)))
			.containsExactly("frame.maxLearnerTurns must be in 3 to 30 for the medium chat, is 2");
	}

	@Test
	public void validate_eightCriteriaAreAllowed() {
		CommTrainerScenario chat = CommTrainerTestScenarios.activeListening();
		CommTrainerScenario email = CommTrainerTestScenarios.email();
		CommTrainerScenario chatWithEight = new CommTrainerScenario(chat.modelKey(), chat.language(), chat.title(),
				chat.communicationModel(), chat.setting(), chat.learnerBriefing(), chat.conversationGoal(),
				chat.successConditions(), chat.simulatedPerson(), chat.facilitatorBriefing(), chat.frame(),
				email.criteria(), chat.medium(), chat.email());
		assertThat(ScenarioValidator.validate(chatWithEight)).isEmpty();
	}

	@Test
	public void validate_voiceAndMood() {
		CommTrainerScenario s = CommTrainerTestScenarios.activeListening();
		assertThat(ScenarioValidator.validate(withPerson(s, withVoice(s.simulatedPerson(), "male", "angry"))))
			.isEmpty();
		assertThat(ScenarioValidator.validate(withPerson(s, withVoice(s.simulatedPerson(), "female", null))))
			.isEmpty();
		assertThat(ScenarioValidator.validate(withPerson(s, withVoice(s.simulatedPerson(), null, "calm"))))
			.isEmpty();

		assertThat(ScenarioValidator.validate(withPerson(s, withVoice(s.simulatedPerson(), "Male", "wuetend"))))
			.hasSize(2)
			.anySatisfy(e -> assertThat(e).startsWith("simulatedPerson.voice must be one of").endsWith("is Male"))
			.anySatisfy(e -> assertThat(e).startsWith("simulatedPerson.voiceMood must be one of").endsWith("is wuetend"));
		assertThat(ScenarioValidator.validate(withPerson(s, withVoice(s.simulatedPerson(), "", " "))))
			.hasSize(2);
	}

	private static CommTrainerScenario withCriteria(CommTrainerScenario s, Criterion... criteria) {
		return new CommTrainerScenario(s.modelKey(), s.language(), s.title(), s.communicationModel(), s.setting(),
				s.learnerBriefing(), s.conversationGoal(), s.successConditions(), s.simulatedPerson(),
				s.facilitatorBriefing(), s.frame(), List.of(criteria), s.medium(), s.email());
	}

	private static CommTrainerScenario withModelKey(CommTrainerScenario s, String modelKey) {
		return new CommTrainerScenario(modelKey, s.language(), s.title(), s.communicationModel(), s.setting(),
				s.learnerBriefing(), s.conversationGoal(), s.successConditions(), s.simulatedPerson(),
				s.facilitatorBriefing(), s.frame(), s.criteria(), s.medium(), s.email());
	}

	/**
	 * The hard checks of "Save": the empty scenario of both media passes, the
	 * full check reports the empty fields.
	 */
	@Test
	public void checkLimits_emptyScenarioPasses() {
		for (CommTrainerMedium medium : CommTrainerMedium.values()) {
			CommTrainerScenario empty = ScenarioDefaults.empty("de", medium);
			assertThat(ScenarioValidator.checkLimits(empty, List.of("de", "en"))).as(medium.name()).isEmpty();
			assertThat(ScenarioValidator.check(empty)).as(medium.name())
					.extracting(ScenarioFinding::messageKey).contains(ScenarioValidator.MSG_MANDATORY);
		}
		assertThat(ScenarioValidator.checkLimits(CommTrainerTestScenarios.activeListening(), List.of("de"))).isEmpty();
	}

	/**
	 * Content findings (the number of turns, a missing register) do not stop
	 * "Save"; a text that is too long, a list with too many entries and a
	 * language of no scenario do.
	 */
	@Test
	public void checkLimits_onlyLimitsAreHard() {
		CommTrainerScenario s = CommTrainerTestScenarios.activeListening();
		CommTrainerScenario turns = withTurns(s, 100);
		assertThat(ScenarioValidator.check(turns)).isNotEmpty();
		assertThat(ScenarioValidator.checkLimits(turns, List.of("de"))).isEmpty();
		CommTrainerScenario noRegister = withPerson(s, withRegister(s.simulatedPerson(), null));
		assertThat(ScenarioValidator.check(noRegister)).isNotEmpty();
		assertThat(ScenarioValidator.checkLimits(noRegister, List.of("de"))).isEmpty();

		CommTrainerScenario longTitle = new CommTrainerScenario(s.modelKey(), s.language(), "x".repeat(201),
				s.communicationModel(), s.setting(), s.learnerBriefing(), s.conversationGoal(), s.successConditions(),
				s.simulatedPerson(), s.facilitatorBriefing(), s.frame(), s.criteria(), s.medium(), s.email());
		assertThat(ScenarioValidator.checkLimits(longTitle, List.of("de")))
				.extracting(ScenarioFinding::field, ScenarioFinding::messageKey)
				.containsExactly(tuple(ScenarioFields.TITLE, ScenarioValidator.MSG_TOO_LONG));

		SimulatedPerson p = s.simulatedPerson();
		List<String> interests = Collections.nCopies(ScenarioFields.listLimit(ScenarioFields.HIDDEN_INTERESTS).maxEntries() + 1, "Interesse");
		CommTrainerScenario manyInterests = withPerson(s, new SimulatedPerson(p.name(), p.role(), p.situation(),
				p.persona(), p.register(), p.openingLine(), interests, p.responseRules(), p.learnerRole(),
				p.surfaceTopics(), p.disclosureBlockers(), p.antiPatterns(), p.restraintRule(), p.closingRule(),
				p.voice(), p.voiceMood()));
		assertThat(ScenarioValidator.checkLimits(manyInterests, List.of("de")))
				.extracting(ScenarioFinding::messageKey).containsExactly(ScenarioValidator.MSG_LIST_MAX);

		assertThat(ScenarioValidator.checkLimits(s, List.of("en"))).extracting(ScenarioFinding::field)
				.containsExactly(ScenarioFields.LANGUAGE);
	}

	private static CommTrainerScenario withPerson(CommTrainerScenario s, SimulatedPerson person) {
		return new CommTrainerScenario(s.modelKey(), s.language(), s.title(), s.communicationModel(), s.setting(),
				s.learnerBriefing(), s.conversationGoal(), s.successConditions(), person,
				s.facilitatorBriefing(), s.frame(), s.criteria(), s.medium(), s.email());
	}

	private static SimulatedPerson withVoice(SimulatedPerson p, String voice, String voiceMood) {
		return new SimulatedPerson(p.name(), p.role(), p.situation(), p.persona(), p.register(), p.openingLine(),
				p.hiddenInterests(), p.responseRules(), p.learnerRole(), p.surfaceTopics(), p.disclosureBlockers(),
				p.antiPatterns(), p.restraintRule(), p.closingRule(), voice, voiceMood);
	}

	private static CommTrainerScenario withMedium(CommTrainerScenario s, CommTrainerMedium medium, Email email, Frame frame) {
		return new CommTrainerScenario(s.modelKey(), s.language(), s.title(), s.communicationModel(), s.setting(),
				s.learnerBriefing(), s.conversationGoal(), s.successConditions(), s.simulatedPerson(),
				s.facilitatorBriefing(), frame, s.criteria(), medium, email);
	}

	private static CommTrainerScenario withTurns(CommTrainerScenario s, int maxLearnerTurns) {
		return withMedium(s, s.medium(), s.email(), new Frame(s.frame().topicLimits(), maxLearnerTurns, s.frame().interventionLevel()));
	}

	private static SimulatedPerson withRegister(SimulatedPerson p, String register) {
		return new SimulatedPerson(p.name(), p.role(), p.situation(), p.persona(), register, p.openingLine(),
				p.hiddenInterests(), p.responseRules(), p.learnerRole(), p.surfaceTopics(), p.disclosureBlockers(),
				p.antiPatterns(), p.restraintRule(), p.closingRule(), p.voice(), p.voiceMood());
	}

	/**
	 * HTML markup is a hard check: it blocks the save like a length violation.
	 */
	@Test
	public void checkLimits_markup() {
		CommTrainerScenario s = CommTrainerTestScenarios.activeListening();
		CommTrainerScenario title = ScenarioImportMergeTest.with(s, "Titel <b>", s.setting(), s.simulatedPerson().name());
		assertThat(ScenarioValidator.checkLimits(title, List.of("de"))).containsExactly(
				ScenarioFinding.of(ScenarioFields.TITLE, ScenarioValidator.MSG_MARKUP, 1, "&lt;b&gt;"));
		CommTrainerScenario fullWidth = ScenarioImportMergeTest.with(s, s.title(), "Zeile 1\nZeile \uFF1Ci\uFF1E2",
				s.simulatedPerson().name());
		assertThat(ScenarioValidator.checkLimits(fullWidth, List.of("de"))).containsExactly(
				ScenarioFinding.of(ScenarioFields.SETTING, ScenarioValidator.MSG_MARKUP, 2, "&lt;i&gt;"));

		SimulatedPerson p = s.simulatedPerson();
		CommTrainerScenario interests = withPerson(s, new SimulatedPerson(p.name(), p.role(), p.situation(),
				p.persona(), p.register(), p.openingLine(), List.of("3 < 5", "<script>x"), p.responseRules(),
				p.learnerRole(), p.surfaceTopics(), p.disclosureBlockers(), p.antiPatterns(), p.restraintRule(),
				p.closingRule(), p.voice(), p.voiceMood()));
		assertThat(ScenarioValidator.checkLimits(interests, List.of("de"))).containsExactly(
				ScenarioFinding.of(ScenarioFields.HIDDEN_INTERESTS, ScenarioValidator.MSG_MARKUP, 2, "&lt;script&gt;"));

		// no markup: a comparison, umlauts, an emoji
		CommTrainerScenario plain = ScenarioImportMergeTest.with(s, "3 < 5 und a < b", "Gr\u00FCsse \uD83D\uDE00",
				s.simulatedPerson().name());
		assertThat(ScenarioValidator.checkLimits(plain, List.of("de"))).isEmpty();
	}
}
