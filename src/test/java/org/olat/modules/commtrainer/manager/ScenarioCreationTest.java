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
import java.util.List;

import org.junit.Test;
import org.olat.modules.commtrainer.communicationmodel.ActiveListeningModel;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModel;
import org.olat.modules.commtrainer.communicationmodel.CustomCommunicationModel;
import org.olat.modules.commtrainer.manager.ScenarioCreation.Created;
import org.olat.modules.commtrainer.manager.ScenarioCreation.Source;
import org.olat.modules.commtrainer.manager.ScenarioRubric.RubricCriterion;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;

/**
 * The new scenario of the dialog "Create scenario": model, language, medium,
 * name of the model and criteria from the file, the example or the empty
 * scenario, with and without the rubric of a form.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class ScenarioCreationTest {

	private final CommunicationModel activeListening = new ActiveListeningModel();
	private final CommunicationModel custom = new CustomCommunicationModel();

	/**
	 * The empty scenario gets the model, the language, the medium, the name
	 * of the model in the language and the criteria of the model.
	 */
	@Test
	public void empty_withModelLanguageAndMedium() {
		Created created = ScenarioCreation.build(new Source(null, activeListening, "en", CommTrainerMedium.EMAIL), null);
		CommTrainerScenario s = created.scenario();
		assertThat(s.modelKey()).isEqualTo(ActiveListeningModel.KEY);
		assertThat(s.language()).isEqualTo("en");
		assertThat(s.medium()).isEqualTo(CommTrainerMedium.EMAIL);
		assertThat(s.email()).isNotNull();
		assertThat(s.communicationModel()).isEqualTo(activeListening.getInstructionName("en")).isNotBlank();
		assertThat(s.criteria()).extracting(Criterion::name)
				.containsExactlyElementsOf(activeListening.getCriteria("en").stream().map(Criterion::name).toList());
		assertThat(created.ignoredCriteria()).isEmpty();

		CommTrainerScenario chat = ScenarioCreation.build(new Source(null, activeListening, "de", null), null).scenario();
		assertThat(chat.medium()).isEqualTo(CommTrainerMedium.CHAT);
		assertThat(chat.email()).isNull();
	}

	/**
	 * The empty scenario passes the hard checks, so the course editor stores
	 * it at once; the content checks report the empty fields.
	 */
	@Test
	public void empty_passesTheHardChecksOnly() {
		for (CommTrainerMedium medium : CommTrainerMedium.values()) {
			CommTrainerScenario s = ScenarioCreation.build(new Source(null, activeListening, "de", medium), null).scenario();
			assertThat(ScenarioValidator.checkLimits(s, List.of("de"))).as(medium.name()).isEmpty();
			assertThat(ScenarioValidator.check(s)).as(medium.name()).isNotEmpty();
		}
	}

	/**
	 * A model of OpenOlat replaces the name of the model of the file with its
	 * name in the language of the scenario.
	 */
	@Test
	public void file_modelOfOpenOlatGivesTheName() {
		CommTrainerScenario file = withModelName(CommTrainerTestScenarios.activeListening(), "Irgendein Name");
		CommTrainerScenario s = ScenarioCreation.build(new Source(file, activeListening, "de", null), null).scenario();
		assertThat(s.communicationModel()).isEqualTo(activeListening.getInstructionName("de"));
		assertThat(s.title()).isEqualTo(file.title());
		assertThat(s.criteria()).isEqualTo(file.criteria());
	}

	/**
	 * The user defined model keeps the name of the file and its criteria.
	 */
	@Test
	public void file_customKeepsTheNameAndTheCriteria() {
		CommTrainerScenario file = withModelName(CommTrainerTestScenarios.activeListening(), "Harvard-Konzept");
		CommTrainerScenario s = ScenarioCreation.build(new Source(file, custom, "de", null), null).scenario();
		assertThat(s.modelKey()).isEqualTo(CustomCommunicationModel.KEY);
		assertThat(s.communicationModel()).isEqualTo("Harvard-Konzept");
		assertThat(s.criteria()).isEqualTo(file.criteria());

		CommTrainerScenario empty = ScenarioCreation.build(new Source(null, custom, "de", null), null).scenario();
		assertThat(empty.communicationModel()).isNull();
	}

	/**
	 * With a form, the criteria are the rubric with the settings of the
	 * criteria of the same name of the file; the criteria of the file that
	 * the rubric does not have are reported.
	 */
	@Test
	public void file_rubricWithTheSettingsOfTheFile() {
		CommTrainerScenario file = CommTrainerTestScenarios.activeListening();
		List<Criterion> rubricCriteria = new ArrayList<>(file.criteria());
		Criterion removed = rubricCriteria.remove(rubricCriteria.size() - 1);
		List<RubricCriterion> rubric = rubric(rubricCriteria);

		Created created = ScenarioCreation.build(new Source(file, activeListening, "de", null), rubric);
		List<Criterion> criteria = created.scenario().criteria();
		assertThat(criteria).extracting(Criterion::name).containsExactlyElementsOf(rubric.stream().map(RubricCriterion::name).toList());
		assertThat(criteria).extracting(Criterion::id).containsExactlyElementsOf(rubric.stream().map(RubricCriterion::id).toList());
		assertThat(criteria.get(0).description()).isEqualTo(file.criteria().get(0).description());
		assertThat(created.ignoredCriteria()).containsExactly(removed.name());
	}

	/**
	 * The empty scenario with a form takes the settings from the criteria of
	 * the model and reports nothing.
	 */
	@Test
	public void empty_rubricWithTheSettingsOfTheModel() {
		List<RubricCriterion> rubric = rubric(activeListening.getCriteria("de"));
		Created created = ScenarioCreation.build(new Source(null, activeListening, "de", null), rubric);
		assertThat(created.scenario().criteria()).extracting(Criterion::description)
				.containsExactlyElementsOf(activeListening.getCriteria("de").stream().map(Criterion::description).toList());
		assertThat(created.ignoredCriteria()).isEmpty();
	}

	@Test
	public void unmatchedNames_ignoresCaseAndSpaces() {
		List<Criterion> own = CommTrainerTestScenarios.activeListening().criteria();
		List<RubricCriterion> rubric = new ArrayList<>(rubric(own));
		RubricCriterion first = rubric.get(0);
		rubric.set(0, new RubricCriterion(first.id(), "  " + first.name().toUpperCase() + " ", first.levels()));
		assertThat(CommunicationModelForms.unmatchedNames(rubric, own)).isEmpty();
		assertThat(CommunicationModelForms.unmatchedNames(rubric.subList(1, rubric.size()), own))
				.containsExactly(own.get(0).name());
	}

	private static List<RubricCriterion> rubric(List<Criterion> criteria) {
		return ScenarioRubric.read(RubricFormBuilder.build(criteria)).criteria();
	}

	private static CommTrainerScenario withModelName(CommTrainerScenario s, String name) {
		return new CommTrainerScenario(s.modelKey(), s.language(), s.title(), name, s.setting(), s.learnerBriefing(),
				s.conversationGoal(), s.successConditions(), s.simulatedPerson(), s.facilitatorBriefing(), s.frame(),
				s.criteria(), s.medium(), s.email());
	}
}
