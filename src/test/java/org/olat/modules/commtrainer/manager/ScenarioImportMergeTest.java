/**
 * <a href="https://www.openolat.org">
 * OpenOLAT - Online Learning and Training</a><br>
 * <p>
 * Licensed under the Apache License, Version 2.0 (the "License"); <br>
 * you may not use this file except in compliance with the License.<br>
 * You may obtain a copy of the License at the
 * <a href="https://www.apache.org/licenses/LICENSE-2.0">Apache homepage</a>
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

import java.util.List;

import org.junit.Test;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario.SimulatedPerson;

/**
 * The known and the missing fields of an imported file, and the merge that
 * keeps the known fields of the file verbatim, whatever the AI wrote.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class ScenarioImportMergeTest {

	/**
	 * A blank title and a too long setting are missing; the other fields of
	 * the complete example are known. The optional choices are never missing.
	 */
	@Test
	public void knownAndMissingFields() {
		CommTrainerScenario full = CommTrainerTestScenarios.activeListening();
		assertThat(ScenarioValidator.check(full)).isEmpty();
		CommTrainerScenario file = with(full, " ", "x".repeat(ScenarioFields.maxLength(ScenarioFields.SETTING) + 1),
				full.simulatedPerson().name());

		List<ScenarioFinding> findings = ScenarioValidator.check(file);
		List<String> known = ScenarioImportMerge.knownFields(file, findings, CommTrainerMedium.CHAT);
		assertThat(known).doesNotContain(ScenarioFields.TITLE, ScenarioFields.SETTING)
				.contains(ScenarioFields.CONVERSATION_GOAL, ScenarioFields.PERSON_NAME, ScenarioFields.RESPONSE_RULES,
						ScenarioFields.REGISTER, ScenarioFields.MAX_LEARNER_TURNS);
		assertThat(ScenarioImportMerge.missingFields(known, CommTrainerMedium.CHAT))
				.containsExactly(ScenarioFields.TITLE, ScenarioFields.SETTING);

		// an e-mail scenario needs the fields of the e-mail, no voice
		List<String> missingEmail = ScenarioImportMerge.missingFields(
				ScenarioImportMerge.knownFields(file, findings, CommTrainerMedium.EMAIL), CommTrainerMedium.EMAIL);
		assertThat(missingEmail).contains(ScenarioFields.EMAIL_SUBJECT, ScenarioFields.LEARNER_ADDRESS)
				.doesNotContain(ScenarioFields.VOICE, ScenarioFields.VOICE_MOOD);
	}

	/**
	 * The AI rewrites a known field (the name of the person): the merge
	 * keeps the name of the file. The missing fields come from the AI, the
	 * model and the language from the input, the criteria from the file.
	 */
	@Test
	public void merge_keepsTheKnownFieldsOfTheFile() {
		CommTrainerScenario full = CommTrainerTestScenarios.activeListening();
		CommTrainerScenario file = with(full, " ", "", full.simulatedPerson().name());
		List<String> known = ScenarioImportMerge.knownFields(file, ScenarioValidator.check(file), CommTrainerMedium.CHAT);
		CommTrainerScenario ai = with(full, "KI-Titel", "KI-Situation", "KI Person");

		CommTrainerScenario merged = ScenarioImportMerge.merge(file, known, ai);
		assertThat(merged.title()).isEqualTo("KI-Titel");
		assertThat(merged.setting()).isEqualTo("KI-Situation");
		assertThat(merged.simulatedPerson().name()).isEqualTo(full.simulatedPerson().name());
		assertThat(merged.simulatedPerson().responseRules()).isEqualTo(file.simulatedPerson().responseRules());
		assertThat(merged.successConditions()).isEqualTo(file.successConditions());
		assertThat(merged.frame()).isEqualTo(file.frame());
		assertThat(merged.criteria()).isEqualTo(file.criteria());
		assertThat(merged.modelKey()).isEqualTo(ai.modelKey());
		assertThat(merged.language()).isEqualTo(ai.language());
		// the merged scenario passes the full check: the known fields are valid, the AI filled the others
		assertThat(ScenarioValidator.check(merged)).isEmpty();
	}

	/**
	 * The data of the known fields for the AI: only the known fields, the
	 * missing ones and the fields of the code left out.
	 */
	@Test
	public void knownFieldsJson_onlyTheKnownFields() {
		CommTrainerScenario full = CommTrainerTestScenarios.activeListening();
		CommTrainerScenario file = with(full, " ", "", full.simulatedPerson().name());
		List<String> known = ScenarioImportMerge.knownFields(file, ScenarioValidator.check(file), CommTrainerMedium.CHAT);

		String json = ScenarioAiPrompt.knownFieldsJson(ScenarioImportMerge.knownOnly(file, known));
		assertThat(json).contains(full.simulatedPerson().name(), full.conversationGoal(), "\"maxLearnerTurns\"")
				.doesNotContain("\"title\"", "\"setting\"", "\"modelKey\"", "\"criteria\"", "\"language\"");
	}

	static CommTrainerScenario with(CommTrainerScenario s, String title, String setting, String personName) {
		SimulatedPerson p = s.simulatedPerson();
		SimulatedPerson person = new SimulatedPerson(personName, p.role(), p.situation(), p.persona(), p.register(),
				p.openingLine(), p.hiddenInterests(), p.responseRules(), p.learnerRole(), p.surfaceTopics(),
				p.disclosureBlockers(), p.antiPatterns(), p.restraintRule(), p.closingRule(), p.voice(), p.voiceMood());
		return new CommTrainerScenario(s.modelKey(), s.language(), title, s.communicationModel(), setting,
				s.learnerBriefing(), s.conversationGoal(), s.successConditions(), person, s.facilitatorBriefing(),
				s.frame(), s.criteria(), s.medium(), s.email());
	}
}
