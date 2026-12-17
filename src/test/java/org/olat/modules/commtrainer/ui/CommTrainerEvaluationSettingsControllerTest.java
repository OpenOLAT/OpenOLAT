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
package org.olat.modules.commtrainer.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

import org.junit.Test;
import org.olat.core.gui.translator.Translator;
import org.olat.course.nodes.commtrainer.ui.CommTrainerEditController;
import org.olat.modules.ModuleConfiguration;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModels;
import org.olat.modules.commtrainer.manager.CommTrainerTestScenarios;
import org.olat.modules.commtrainer.manager.ScenarioFields;
import org.olat.modules.commtrainer.manager.ScenarioFinding;
import org.olat.modules.commtrainer.manager.ScenarioResolver;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Debriefing;
import org.olat.modules.commtrainer.model.RubricScale;
import org.olat.modules.commtrainer.ui.CommTrainerEvaluationSettingsController.CriterionSetting;
import org.olat.modules.commtrainer.ui.CommTrainerEvaluationSettingsController.RubricRow;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.Field;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.Section;

/**
 * The section "Evaluation and feedback" in the tab "Evaluation" and the tab
 * "Scenario" write the same stored scenario: each save starts from the
 * stored scenario and replaces only its own fields.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerEvaluationSettingsControllerTest {

	/**
	 * The tab "Scenario" was opened before the save of the section
	 * "Evaluation and feedback": its save keeps the stored criteria and the
	 * stored guiding question, and stores its own fields.
	 */
	@Test
	public void scenarioSave_keepsTheStoredEvaluationSettings() {
		ModuleConfiguration config = new ModuleConfiguration();
		CommTrainerScenario original = CommTrainerTestScenarios.activeListening();
		ScenarioResolver.store(config, original);
		// the draft of the tab "Scenario", taken when the tab opened
		CommTrainerScenario staleDraft = ScenarioResolver.resolve(config).scenario();

		Criterion first = original.criteria().get(0);
		CommTrainerScenario evaluationSave = CommTrainerEvaluationSettingsController.withEvaluationSettings(
				ScenarioResolver.resolve(config).scenario(),
				Map.of(first.id(), new CriterionSetting("Neue Beschreibung", !first.focus())), "Did it work?",
				new Debriefing(true, false, true));
		ScenarioResolver.store(config, evaluationSave);

		CommTrainerScenario scenarioSave = CommTrainerEvaluationSettingsController.withStoredEvaluation(
				withTitle(staleDraft, "Neuer Titel"), ScenarioResolver.resolve(config).scenario());
		ScenarioResolver.store(config, scenarioSave);

		CommTrainerScenario stored = ScenarioResolver.resolve(config).scenario();
		assertThat(stored.title()).isEqualTo("Neuer Titel");
		assertThat(stored.criteria().get(0).description()).isEqualTo("Neue Beschreibung");
		assertThat(stored.criteria().get(0).focus()).isEqualTo(!first.focus());
		assertThat(stored.facilitatorBriefing().summaryQuestion()).isEqualTo("Did it work?");
		// the blocks of the debriefing of the tab "Evaluation" stay after the save of the tab "Scenario"
		assertThat(stored.facilitatorBriefing().debriefing()).isEqualTo(new Debriefing(true, false, true));
		assertThat(stored.criteria().subList(1, stored.criteria().size()))
			.isEqualTo(original.criteria().subList(1, original.criteria().size()));
	}

	/**
	 * The section "Evaluation and feedback" was shown before the save of the
	 * tab "Scenario": its save keeps the stored fields of the tab "Scenario"
	 * and stores only its own fields.
	 */
	@Test
	public void evaluationSave_keepsTheOtherStoredFields() {
		ModuleConfiguration config = new ModuleConfiguration();
		CommTrainerScenario original = CommTrainerTestScenarios.activeListening();
		ScenarioResolver.store(config, original);

		CommTrainerScenario scenarioSave = CommTrainerEvaluationSettingsController.withStoredEvaluation(
				withTitle(original, "Neuer Titel"), ScenarioResolver.resolve(config).scenario());
		ScenarioResolver.store(config, scenarioSave);

		// the elements of the section still show the values of the original scenario, one is changed
		Criterion first = original.criteria().get(0);
		Map<String, CriterionSetting> settings = Map.of(first.id(), new CriterionSetting("Neue Beschreibung", first.focus()));
		CommTrainerScenario evaluationSave = CommTrainerEvaluationSettingsController.withEvaluationSettings(
				ScenarioResolver.resolve(config).scenario(), settings, original.facilitatorBriefing().summaryQuestion(), null);
		ScenarioResolver.store(config, evaluationSave);

		CommTrainerScenario stored = ScenarioResolver.resolve(config).scenario();
		assertThat(stored.title()).isEqualTo("Neuer Titel");
		assertThat(stored.criteria().get(0).description()).isEqualTo("Neue Beschreibung");
		assertThat(stored.facilitatorBriefing().summaryQuestion()).isEqualTo(original.facilitatorBriefing().summaryQuestion());
		assertThat(stored.simulatedPerson()).isEqualTo(original.simulatedPerson());
		assertThat(stored.facilitatorBriefing().observationFocus()).isEqualTo(original.facilitatorBriefing().observationFocus());
	}

	/**
	 * The settings follow the id of the criterion: a criterion without a
	 * setting keeps its values, a setting of an unknown criterion is not
	 * used; name and levels never change. No guiding question keeps the
	 * question of the base.
	 */
	@Test
	public void withEvaluationSettings_byIdOfTheCriterion() {
		CommTrainerScenario base = CommTrainerTestScenarios.activeListening();
		Criterion second = base.criteria().get(1);
		CommTrainerScenario changed = CommTrainerEvaluationSettingsController.withEvaluationSettings(base,
				Map.of(second.id(), new CriterionSetting("Zweite", true), "unknown", new CriterionSetting("X", true)), null, null);

		assertThat(changed.criteria()).hasSameSizeAs(base.criteria());
		assertThat(changed.criteria().get(0)).isEqualTo(base.criteria().get(0));
		Criterion edited = changed.criteria().get(1);
		assertThat(edited.description()).isEqualTo("Zweite");
		assertThat(edited.focus()).isTrue();
		assertThat(edited.name()).isEqualTo(second.name());
		assertThat(edited.levels()).isEqualTo(second.levels());
		assertThat(changed.facilitatorBriefing().summaryQuestion()).isEqualTo(base.facilitatorBriefing().summaryQuestion());
		assertThat(changed.title()).isEqualTo(base.title());

		assertThat(CommTrainerEvaluationSettingsController.withStoredEvaluation(base, null)).isEqualTo(base);
	}

	@Test
	public void ownFindings_onlyTheFieldsOfTheSection() {
		List<ScenarioFinding> findings = List.of(ScenarioFinding.of(ScenarioFields.TITLE, "a"),
				ScenarioFinding.of(ScenarioFields.criterionDescription(2), "b"),
				ScenarioFinding.of(ScenarioFields.SUMMARY_QUESTION, "c"), ScenarioFinding.of(null, "d"),
				ScenarioFinding.of(ScenarioFields.CRITERIA, "e"));
		assertThat(CommTrainerEvaluationSettingsController.ownFindings(findings)).extracting(ScenarioFinding::messageKey)
			.containsExactly("b", "c", "e");
	}

	@Test
	public void evaluationFields_andCriterionIndex() {
		assertThat(ScenarioFields.criterionIndex(ScenarioFields.criterionDescription(11))).isEqualTo(11);
		assertThat(ScenarioFields.criterionIndex("rubric.x.description")).isEqualTo(-1);
		assertThat(ScenarioFields.criterionIndex(ScenarioFields.CRITERIA)).isEqualTo(-1);
		assertThat(ScenarioFields.criterionIndex(null)).isEqualTo(-1);
		assertThat(ScenarioFields.isEvaluationField(ScenarioFields.criterionDescription(0))).isTrue();
		assertThat(ScenarioFields.isEvaluationField(ScenarioFields.SUMMARY_QUESTION)).isTrue();
		assertThat(ScenarioFields.isEvaluationField(ScenarioFields.CRITERIA)).isTrue();
		assertThat(ScenarioFields.isEvaluationField(ScenarioFields.STUCK_SIGNAL)).isFalse();
		assertThat(ScenarioFields.isEvaluationField(null)).isFalse();
	}

	/**
	 * The fields of the section get their help texts: the guiding question
	 * its own help in the chat and in the e-mail medium, the description and
	 * the focus of the criteria their help.
	 */
	@Test
	public void helpKeys_ofTheFieldsOfTheSection() throws IOException {
		Properties de = i18n("de");
		Properties en = i18n("en");
		for (CommTrainerScenario s : List.of(CommTrainerTestScenarios.activeListening(), CommTrainerTestScenarios.email())) {
			CommTrainerScenarioView view = CommTrainerScenarioView.of(s, CommunicationModels.createBuiltInModels().stream()
					.filter(m -> m.getKey().equals(s.modelKey())).findFirst().orElse(null), List.of("de"), false, Locale.GERMAN);
			Section section = view.getSections().stream()
					.filter(sec -> CommTrainerScenarioView.SECTION_EVALUATION.equals(sec.key())).findFirst().orElseThrow();
			assertThat(section.fields()).extracting(Field::key).containsExactly(ScenarioFields.CRITERIA, ScenarioFields.SUMMARY_QUESTION);
			Field question = section.fields().get(1);
			assertThat(CommTrainerScenarioFormController.helpKey(view, question, de::containsKey))
				.isEqualTo("field.summaryQuestion.help");
			for (String key : List.of(view.textKey("section.evaluation"), view.textKey("section.evaluation.hint"),
					view.textKey("field.summaryQuestion"), "field.summaryQuestion.help", "field.rubric", "field.rubric.hint",
					CommTrainerEvaluationSettingsController.CRITERION_DESCRIPTION_HELP,
					CommTrainerEvaluationSettingsController.CRITERION_FOCUS_HELP, "rubric.focus", "rubric.criterion")) {
				assertThat(de.getProperty(key)).as("de: " + key).isNotBlank();
				assertThat(en.getProperty(key)).as("en: " + key).isNotBlank();
			}
		}
	}

	/**
	 * The texts of the tab "AI prompts" and of the results of a save exist
	 * in German and English.
	 */
	@Test
	public void promptTexts_inBothLanguages() throws IOException {
		Properties de = i18n("de");
		Properties en = i18n("en");
		for (String key : List.of(CommTrainerEditController.PANE_TAB_PROMPTS, "instructions.regenerate", "instructions.none",
				"instructions.title", "instructions.hint", "instructions.state.failed", "instructions.state.missing",
				"instructions.state.outdated.scenario", "save.instructions.generated", "save.instructions.failed")) {
			assertThat(de.getProperty(key)).as("de: " + key).isNotBlank();
			assertThat(en.getProperty(key)).as("en: " + key).isNotBlank();
		}
		assertThat(de.getProperty(CommTrainerEditController.PANE_TAB_PROMPTS)).isEqualTo("KI-Prompts");
		// the texts that name the tab use its title, the content keeps its wording
		for (Object key : de.keySet()) {
			String value = de.getProperty((String)key);
			assertThat(value).as("de: " + key).doesNotContain("KI-Anweisungen");
		}
		assertThat(de.getProperty("save.instructions.failed")).contains("\u00ABKI-Prompts\u00BB")
				.contains("Anweisungen f\u00FCr die KI-Rollen");
		assertThat(en.getProperty(CommTrainerEditController.PANE_TAB_PROMPTS)).isEqualTo("AI prompts");
		assertThat(de.getProperty("instructions.state.outdated.scenario")).contains("Neu generieren");
		assertThat(en.getProperty("instructions.state.outdated.template")).contains("Regenerate").contains("{0}").contains("{1}");
	}

	/**
	 * The table of the rubric in the tab "Evaluation": one rubric without a
	 * heading; several rubrics each with a heading row, named or numbered.
	 * Each row shows its scale, the weight other than 1 and the steps with
	 * their values.
	 */
	@Test
	public void rubricRows_groupedByRubric() {
		RubricScale oneToFive = new RubricScale(RubricScale.TYPE_DISCRETE, 5, "oneToMax");
		RubricScale continuous = new RubricScale(RubricScale.TYPE_CONTINUOUS, 3, "zeroBallanced");
		Criterion k1 = criterion("K1", "Zuhoeren", List.of("nie", "selten", "oft", "immer"), "rA", "Haltung",
				RubricScale.ofLevels(4), null);
		Criterion k2 = criterion("K2", "Fragen", List.of("a", "b", "c", "d", "e"), "rB", null, oneToFive, Integer.valueOf(2));
		Criterion k3 = criterion("K3", "Ton", List.of(), "rB", null, continuous, null);

		List<RubricRow> one = CommTrainerEvaluationSettingsController.rubricRows(List.of(k1), keys());
		assertThat(one).hasSize(1);
		assertThat(one.get(0).isHeading()).isFalse();
		assertThat(one.get(0).scale()).isEqualTo("rubric.scale.discrete[4|0|3]");
		assertThat(one.get(0).steps()).containsExactly("0: nie", "1: selten", "2: oft", "3: immer");

		List<RubricRow> rows = CommTrainerEvaluationSettingsController.rubricRows(List.of(k1, k2, k3), keys());
		assertThat(rows).extracting(RubricRow::heading)
			.containsExactly("rubric.group[1|Haltung]", null, "rubric.group.unnamed[2]", null, null);
		assertThat(rows.get(3).scale()).isEqualTo("rubric.scale.discrete[5|1|5], rubric.weight[2]");
		assertThat(rows.get(3).steps()).startsWith("1: a").endsWith("5: e");
		assertThat(rows.get(4).scale()).isEqualTo("rubric.scale.continuous[-1|1]");
		assertThat(rows.get(4).steps()).isEmpty();
	}

	private static Criterion criterion(String id, String name, List<String> levels, String rubricId, String rubricName,
			RubricScale scale, Integer weight) {
		return new Criterion(id, name, "", false, levels, false, false, null, null, rubricId, rubricName, scale, weight);
	}

	/**
	 * @return A translator that returns the key with its arguments
	 */
	private static Translator keys() {
		return mock(Translator.class, invocation -> {
			if (!"translate".equals(invocation.getMethod().getName())) {
				return null;
			}
			Object[] arguments = invocation.getRawArguments();
			String[] args = arguments.length > 1 && arguments[1] instanceof String[] a ? a : new String[0];
			return arguments[0] + "[" + String.join("|", args) + "]";
		});
	}

	private static CommTrainerScenario withTitle(CommTrainerScenario s, String title) {
		return new CommTrainerScenario(s.modelKey(), s.language(), title, s.communicationModel(), s.setting(),
				s.learnerBriefing(), s.conversationGoal(), s.successConditions(), s.simulatedPerson(),
				s.facilitatorBriefing(), s.frame(), s.criteria(), s.medium(), s.email());
	}

	private static Properties i18n(String language) throws IOException {
		Properties properties = new Properties();
		try (InputStream in = CommTrainerScenarioView.class.getResourceAsStream("_i18n/LocalStrings_" + language + ".properties")) {
			assertThat(in).as("i18n file " + language).isNotNull();
			properties.load(in);
		}
		return properties;
	}
}
