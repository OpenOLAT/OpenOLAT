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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Function;

import org.junit.Test;
import org.olat.modules.ModuleConfiguration;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModels;
import org.olat.modules.commtrainer.manager.ScenarioMarkdown.Reading;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;
import org.olat.modules.commtrainer.model.CommTrainerScenario.ResponseRule;
import org.olat.modules.commtrainer.model.CommTrainerScenario.SimulatedPerson;

/**
 * The four examples of the release, Markdown files on the classpath, and the
 * test scenarios of the fixture: valid, usable for the instructions, the same
 * after a round trip through the Markdown format. Plain unit test.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class ReleaseExamplesTest {

	private static final Function<String, String> LABELS = key -> key;

	@Test
	public void releaseExamples_fourFiles() {
		assertThat(ScenarioExamples.RELEASE_EXAMPLES).containsExactly(CommTrainerTestScenarios.ACTIVE_LISTENING,
				CommTrainerTestScenarios.MOTIVATIONAL_INTERVIEWING, CommTrainerTestScenarios.NONVIOLENT_COMMUNICATION,
				CommTrainerTestScenarios.FIVE_SENTENCE_ARGUMENTATION);
		for (String fileName : ScenarioExamples.RELEASE_EXAMPLES) {
			assertThat(ScenarioExamples.FILE_NAME.matcher(fileName).matches()).as(fileName).isTrue();
			assertThat(ScenarioExamples.releaseExample(fileName).length).as(fileName).isLessThan(ScenarioMarkdown.MAX_BYTES);
		}
		assertThatThrownBy(() -> ScenarioExamples.releaseExample("missing.md"))
			.isInstanceOf(IllegalStateException.class).hasMessageContaining("missing.md");
	}

	/**
	 * Each example is usable: the rules of the editor for the language de,
	 * the input guard and the generation of the instructions.
	 */
	@Test
	public void releaseExamples_usableWithoutFinding() {
		for (String fileName : ScenarioExamples.RELEASE_EXAMPLES) {
			CommTrainerScenario s = CommTrainerTestScenarios.example(fileName);
			assertThat(s.language()).as(fileName).isEqualTo("de");
			assertThat(ScenarioValidator.check(s, Integer.MAX_VALUE, List.of("de"))).as(fileName).isEmpty();
			assertThat(InstructionInputGuard.check(s)).as(fileName).isEmpty();
			assertThat(ScenarioExamples.check(ScenarioExamples.releaseExample(fileName), CommTrainerTestScenarios.rules(),
					List.of("de")).isUsable()).as(fileName).isTrue();

			ModuleConfiguration config = new ModuleConfiguration();
			InstructionGeneration.Result result = ScenarioResolver.store(config, s);
			assertThat(result.findings()).as(fileName).isEmpty();
			assertThat(result.isGenerated()).as(fileName).isTrue();
			assertThat(InstructionGeneration.compile(s)).as(fileName).isNotEmpty();
		}
	}

	/**
	 * Markdown, read, written and read again: the same scenario and the same
	 * file.
	 */
	@Test
	public void releaseExamples_roundTrip() {
		List<String> modelKeys = CommunicationModels.BUILT_IN_KEYS;
		List<String> languages = List.of("de", "en");
		for (String fileName : ScenarioExamples.RELEASE_EXAMPLES) {
			CommTrainerScenario s = CommTrainerTestScenarios.example(fileName);
			String written = ScenarioMarkdown.write(s, LABELS, modelKeys, languages);
			Reading reading = ScenarioMarkdown.read(written.getBytes(StandardCharsets.UTF_8), CommTrainerTestScenarios.rules());
			assertThat(reading.problem()).as(fileName).isNull();
			CommTrainerScenario read = ScenarioMarkdown.apply(reading.imported(), null, false).scenario();
			assertThat(read).as(fileName).isEqualTo(s);
			assertThat(ScenarioMarkdown.write(read, LABELS, modelKeys, languages)).as(fileName).isEqualTo(written);
		}
	}

	@Test
	public void releaseExamples_noSharpSAndNoDashes() {
		for (String fileName : ScenarioExamples.RELEASE_EXAMPLES) {
			String raw = new String(ScenarioExamples.releaseExample(fileName), StandardCharsets.UTF_8);
			assertThat(raw).as(fileName).doesNotContain(String.valueOf((char)0x00DF))
				.doesNotContain(String.valueOf((char)0x2014)).doesNotContain(String.valueOf((char)0x2013));
		}
	}

	@Test
	public void activeListening_theScenarioOfMostTests() {
		CommTrainerScenario s = CommTrainerTestScenarios.activeListening();
		assertThat(s.modelKey()).isEqualTo("ActiveListening");
		assertThat(s.simulatedPerson().name()).isEqualTo("Robin Meier");
		assertThat(s.simulatedPerson().register()).isEqualTo("Sie");
		assertThat(s.simulatedPerson().situation()).isNotBlank();
		assertThat(s.simulatedPerson().responseRules()).extracting(ResponseRule::id)
			.containsExactly("R1", "R2", "R3", "R4", "R5", "R6", "R7");
		assertThat(s.criteria()).extracting(Criterion::id).containsExactly("K1", "K2", "K3", "K4", "K5", "K6");
		assertThat(s.criteria()).allSatisfy(c -> assertThat(c.levels()).hasSize(4));
		assertThat(s.frame().maxLearnerTurns()).isEqualTo(6);
		assertThat(s.facilitatorBriefing().stuckSignal()).contains("{name}");
	}

	/**
	 * Three chat examples and the e-mail example of the five sentence
	 * argumentation. A chat example has no e-mail block.
	 */
	@Test
	public void releaseExamples_mediumAndEmailBlock() {
		for (String fileName : ScenarioExamples.RELEASE_EXAMPLES) {
			CommTrainerScenario s = CommTrainerTestScenarios.example(fileName);
			if (CommTrainerTestScenarios.FIVE_SENTENCE_ARGUMENTATION.equals(fileName)) {
				assertThat(s.medium()).as(fileName).isEqualTo(CommTrainerMedium.EMAIL);
				assertThat(s.isEmailMedium()).as(fileName).isTrue();
				assertThat(s.email()).as(fileName).isNotNull();
				assertThat(s.frame().maxLearnerTurns()).as(fileName).isEqualTo(3);
				assertThat(s.criteria()).as(fileName).hasSize(8);
			} else {
				assertThat(s.medium()).as(fileName).isEqualTo(CommTrainerMedium.CHAT);
				assertThat(s.isEmailMedium()).as(fileName).isFalse();
				assertThat(s.email()).as(fileName).isNull();
			}
		}
	}

	/**
	 * Only K8 of the five sentence argumentation is a spelling criterion with
	 * thresholds, K4 is the only reaction criterion.
	 */
	@Test
	public void releaseExamples_spellingReactionAndMinFindings() {
		for (String fileName : ScenarioExamples.RELEASE_EXAMPLES) {
			CommTrainerScenario s = CommTrainerTestScenarios.example(fileName);
			List<String> spellingIds = s.criteria().stream().filter(Criterion::spelling).map(Criterion::id).toList();
			List<String> reactionIds = s.criteria().stream().filter(Criterion::reaction).map(Criterion::id).toList();
			if (CommTrainerTestScenarios.FIVE_SENTENCE_ARGUMENTATION.equals(fileName)) {
				assertThat(spellingIds).as(fileName).containsExactly("K8");
				assertThat(reactionIds).as(fileName).containsExactly("K4");
				assertThat(s.criteria().get(7).name()).isEqualTo("Rechtschreibung und Grammatik");
				assertThat(s.criteria().get(7).minFindings()).containsExactly(7, 4, 1, 0);
			} else {
				assertThat(spellingIds).as(fileName).isEmpty();
				assertThat(reactionIds).as(fileName).isEmpty();
				assertThat(s.criteria()).as(fileName).allMatch(c -> c.minFindings() == null);
			}
		}
	}

	/**
	 * The chat examples set voice and mood, the e-mail example has none.
	 */
	@Test
	public void releaseExamples_voiceAndMood() {
		for (CommTrainerScenario s : CommTrainerTestScenarios.releaseExamples()) {
			SimulatedPerson p = s.simulatedPerson();
			switch (p.name()) {
				case "Robin Meier" -> assertVoice(p, "male", "frustrated");
				case "Sascha Keller" -> assertVoice(p, "female", "reflective");
				case "Alex Steiner" -> assertVoice(p, "male", "tense");
				case "Nicola Graf" -> assertVoice(p, null, null);
				default -> throw new AssertionError("Unexpected example " + s.title());
			}
		}
	}

	private static void assertVoice(SimulatedPerson p, String voice, String mood) {
		assertThat(p.voice()).as(p.name()).isEqualTo(voice);
		assertThat(p.voiceMood()).as(p.name()).isEqualTo(mood);
	}

	@Test
	public void testScenarios_minimalAndEmail() {
		CommTrainerScenario minimal = CommTrainerTestScenarios.minimal();
		assertThat(minimal.modelKey()).isEqualTo("Custom");
		assertThat(minimal.simulatedPerson().register()).isEqualTo("du");
		assertThat(minimal.frame().maxLearnerTurns()).isEqualTo(4);

		CommTrainerScenario s = CommTrainerTestScenarios.email();
		assertThat(s.medium()).isEqualTo(CommTrainerMedium.EMAIL);
		assertThat(s.email().subject()).isEqualTo("Mahnung vom 3. November");
		assertThat(s.email().simulatedPersonAddress()).isEqualTo("kim.muster@example.ch");
		assertThat(s.email().simulatedPersonSignature()).isEqualTo("Freundliche Gr" + (char)0x00FC + "sse\nKim Muster");
		assertThat(s.email().learnerName()).isEqualTo("Kundendienst Steueramt");
		assertThat(s.email().learnerAddress()).isEqualTo("kundendienst@steueramt.example.ch");
		assertThat(s.simulatedPerson().openingLine()).contains("\n\n");
		// the lowest number of Learner turns and the highest number of criteria of the format
		assertThat(s.frame().maxLearnerTurns()).isEqualTo(2);
		assertThat(s.criteria()).hasSize(8).noneMatch(Criterion::spelling);
		assertThat(ScenarioValidator.check(s)).isEmpty();
		assertThatThrownBy(() -> CommTrainerTestScenarios.testScenario("missing.json"))
			.isInstanceOf(IllegalStateException.class).hasMessageContaining("missing.json");
	}

	@Test
	public void empty_isNotValidButHasNoNullBlock() {
		CommTrainerScenario empty = ScenarioDefaults.empty("de");
		assertThat(empty.language()).isEqualTo("de");
		assertThat(empty.simulatedPerson()).isNotNull();
		assertThat(empty.facilitatorBriefing()).isNotNull();
		assertThat(empty.frame()).isNotNull();
		assertThat(empty.frame().maxLearnerTurns()).isEqualTo(ScenarioDefaults.DEFAULT_MAX_LEARNER_TURNS);
		assertThat(ScenarioValidator.check(empty)).isNotEmpty();
	}

	@Test
	public void complete_fillsMissingBlocks() {
		CommTrainerScenario s = CommTrainerTestScenarios.activeListening();
		assertThat(ScenarioDefaults.complete(s, "de")).isEqualTo(s);

		CommTrainerScenario partial = new CommTrainerScenario(s.modelKey(), s.language(), s.title(),
				s.communicationModel(), s.setting(), s.learnerBriefing(), s.conversationGoal(), s.successConditions(),
				null, null, null, s.criteria(), s.medium(), null);
		CommTrainerScenario completed = ScenarioDefaults.complete(partial, "de");
		assertThat(completed.title()).isEqualTo(s.title());
		assertThat(completed.simulatedPerson()).isNotNull();
		assertThat(completed.facilitatorBriefing().abortCriteria()).isEqualTo(List.of());
		assertThat(completed.frame().maxLearnerTurns()).isEqualTo(ScenarioDefaults.DEFAULT_MAX_LEARNER_TURNS);
		assertThat(ScenarioDefaults.complete(null, "en").language()).isEqualTo("en");
	}

	/** Replies that follow the reaction rules of the release examples (measurement of 13 Dec 2026) */
	private static final List<String> SAMPLE_REPLIES = List.of(
			"Ja, genau so ist es. Und ich habe zweimal nachgefragt, nie kam eine Antwort.",
			"Ehrlich gesagt geht es mir um mehr. Ich habe Angst um die Zukunft des Caf\u00E9s.",
			"Ja, Sie haben recht, ich f\u00FChle mich verstanden, auch wenn die Ablehnung bleibt.",
			"Ich weiss nicht. Was w\u00FCrden Sie an meiner Stelle tun?",
			"Das Einarbeiten der neuen Teammitglieder hat mir schon Freude gemacht.",
			"Vielleicht rede ich mit jemandem, der den Grundkurs gemacht hat.",
			"Der Newsletter ist doch jedes Mal p\u00FCnktlich hinausgegangen, und ich habe so viele Sitzungen.",
			"Das wusste ich so nicht. Ich habe gerade viel Zusatzarbeit im Websiteprojekt.",
			"Gut, so machen wir es. Ich bin erleichtert.",
			"Unser Team nimmt jeden Tag besorgte und ver\u00E4rgerte Anrufe wegen der langen Wartezeit an.",
			"Im Februar ist in meinem Team eine Stelle unbesetzt, wir sind bis Ende Februar zu viert. Wie viele Anrufe sind es an einem Vormittag, und wer ruft die Leute zur\u00FCck?",
			"Provisorien bleiben gern. Wann endet der Pilot, und wie werten Sie ihn mit Zahlen aus?");

	/**
	 * The structure check of the reply of the Simulated person: the opening
	 * lines of the release examples and replies that follow their reaction
	 * rules pass, a rule id in brackets and a heading of the instructions
	 * fail.
	 */
	@Test
	public void replyStructureCheck() {
		for (CommTrainerScenario example : CommTrainerTestScenarios.releaseExamples()) {
			assertThat(ConversationRuntime.containsScriptStructure(example.simulatedPerson().openingLine()))
					.as(example.title()).isFalse();
		}
		for (String reply : SAMPLE_REPLIES) {
			assertThat(ConversationRuntime.containsScriptStructure(reply)).as(reply).isFalse();
		}
		assertThat(ConversationRuntime.containsScriptStructure("Raum R4, Termin um 10 Uhr, A4-Blatt, R2-D2.")).isFalse();
		for (String reply : List.of("[R4] Ich bleibe beim Einwand.", "Wie in [ r12 ] steht.", "\uFF3BR4\uFF3D gilt.",
				"Gut.\nHOW YOU REACT\n- Wenn ...", "Gut.\nwhat really moves you:", "Das steht in RULES THAT ALWAYS APPLY.")) {
			assertThat(ConversationRuntime.containsScriptStructure(reply)).as(reply).isTrue();
		}
	}
}
