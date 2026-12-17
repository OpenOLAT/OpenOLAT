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
package org.olat.modules.commtrainer.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

import org.junit.Test;
import org.olat.core.gui.components.form.flexible.FormItem;
import org.olat.core.gui.components.form.flexible.impl.FormLayoutContainer;
import org.olat.core.gui.components.form.flexible.impl.FormSection;
import org.olat.core.gui.components.form.flexible.impl.elements.StaticTextElementImpl;
import org.olat.course.nodes.commtrainer.ui.CommTrainerEditController;
import org.olat.modules.ModuleConfiguration;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModel;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModels;
import org.olat.modules.commtrainer.communicationmodel.CustomCommunicationModel;
import org.olat.modules.commtrainer.manager.CommTrainerTestScenarios;
import org.olat.modules.commtrainer.manager.InstructionGeneration;
import org.olat.modules.commtrainer.manager.ScenarioDefaults;
import org.olat.modules.commtrainer.manager.ScenarioExamples;
import org.olat.modules.commtrainer.manager.ScenarioFields;
import org.olat.modules.commtrainer.manager.ScenarioFinding;
import org.olat.modules.commtrainer.manager.ScenarioResolver;
import org.olat.modules.commtrainer.manager.ScenarioRubric;
import org.olat.modules.commtrainer.manager.ScenarioValidator;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioFormController.SectionStates;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.RubricField;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.Section;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.TextField;

/**
 * The editable scenario form of the course editor: every finding of the
 * check has a field of the form, every message has a text, and the form can
 * show an empty scenario.
 *
 * Initial date: 2026-12-09<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerScenarioFormControllerTest {


	/**
	 * Each key of {@link ScenarioFields} is a field of the form of a chat or
	 * of an e-mail scenario, thus the form can mark each finding at its field.
	 */
	@Test
	public void everyFieldKey_isAFieldOfTheForm() throws IllegalAccessException {
		Set<String> formKeys = new HashSet<>();
		CommTrainerScenario custom = ScenarioRubric.withCriteria(ScenarioDefaults.empty("de"), List.of());
		custom = new CommTrainerScenario(CustomCommunicationModel.KEY, "de", "", "Eigenes Modell", "", "", "", List.of(),
				custom.simulatedPerson(), custom.facilitatorBriefing(), custom.frame(), List.of(), custom.medium(), null);
		for (CommTrainerScenario s : List.of(CommTrainerTestScenarios.activeListening(), CommTrainerTestScenarios.email(), custom)) {
			CommTrainerScenarioView view = CommTrainerScenarioView.of(s, model(s.modelKey()), List.of("de"), true, Locale.GERMAN);
			for (Section section : view.getSections()) {
				section.fields().forEach(f -> formKeys.add(CommTrainerScenarioFormController.fieldKey(f.key())));
			}
		}
		List<String> fieldKeys = new ArrayList<>();
		for (Field constant : ScenarioFields.class.getFields()) {
			if (Modifier.isStatic(constant.getModifiers()) && constant.getType() == String.class) {
				fieldKeys.add((String) constant.get(null));
			}
		}
		// the name of the user defined model is a field of its own, the check reports it at the model
		fieldKeys.remove(ScenarioFields.MODEL_NAME);
		assertThat(fieldKeys).hasSizeGreaterThan(30);
		assertThat(formKeys).containsAll(fieldKeys);
		assertThat(CommTrainerScenarioFormController.fieldKey(ScenarioFields.MODEL_NAME)).isEqualTo(ScenarioFields.MODEL);
	}

	private static CommunicationModel model(String key) {
		return CommunicationModels.createBuiltInModels().stream().filter(m -> m.getKey().equals(key)).findFirst().orElse(null);
	}

	@Test
	public void fieldKey_emailOpeningLineIsTheOpeningLine() {
		assertThat(CommTrainerScenarioFormController.fieldKey(CommTrainerScenarioView.FIELD_EMAIL_OPENING_LINE))
			.isEqualTo(ScenarioFields.OPENING_LINE);
		assertThat(CommTrainerScenarioFormController.fieldKey("title")).isEqualTo(ScenarioFields.TITLE);
	}

	@Test
	public void emptyScenario_hasAView() {
		CommTrainerScenario empty = ScenarioRubric.withCriteria(ScenarioDefaults.empty("de"), CommTrainerTestScenarios.activeListening().criteria());
		CommTrainerScenarioView view = CommTrainerScenarioView.of(empty, null, List.of("de"), false, Locale.GERMAN);
		assertThat(view.getSections()).isNotEmpty();
	}

	@Test
	public void hasContent() {
		assertThat(CommTrainerScenarioFormController.hasContent(CommTrainerTestScenarios.activeListening())).isTrue();
		CommTrainerScenario empty = ScenarioRubric.withCriteria(ScenarioDefaults.empty("de"), CommTrainerTestScenarios.activeListening().criteria());
		assertThat(CommTrainerScenarioFormController.hasContent(empty)).isFalse();
	}

	/**
	 * Every message of a finding and every new text of the form exists in
	 * German and English. The messages of the core bundle are left out.
	 */
	@Test
	public void messagesAndTexts_inBothLanguages() throws IOException {
		Properties de = i18n("de");
		Properties en = i18n("en");
		List<String> keys = List.of(ScenarioValidator.MSG_MODEL, ScenarioValidator.MSG_ONE_LINE,
				ScenarioValidator.MSG_LIST_MIN, ScenarioValidator.MSG_LIST_MAX, ScenarioValidator.MSG_ENTRY_TOO_LONG,
				ScenarioValidator.MSG_EMAIL_ADDRESS, ScenarioValidator.MSG_VALUE, ScenarioValidator.MSG_CRITERIA,
				ScenarioValidator.MSG_INVALID, "config.scenario.intro", "config.scenario.invalid",
				"config.scenario.invalid.short", "config.scenario.missing", "config.scenario.missing.short",
				"error.scenario.not.configured", "field.list.example", ScenarioExamples.MSG_FILE_NAME,
				ScenarioExamples.MSG_TOO_MANY, ScenarioExamples.MSG_UNREADABLE, "scenario.new", "scenario.new.confirm",
				"scenario.create", "scenario.create.submit", "scenario.create.done", "scenario.create.incomplete",
				"scenario.create.ignored", "scenario.empty", "scenario.empty.hint", "scenario.create.form.none",
				"scenario.create.incomplete.evaluation", "save.instructions.generated",
				"save.instructions.failed", "config.scenario.invalid.evaluation", "config.instructions.missing",
				"config.instructions.missing.evaluation", "config.instructions.outdated");
		for (String key : List.of("field.modelKey", "markdown.import", "markdown.import.submit", "template.apply", "template.apply.confirm", "template.empty", "template.option",
				"template.select", "field.scenarioId", "config.scenario.unknown",
				"config.scenario.unknown.short")) {
			assertThat(de.getProperty(key)).as("de: " + key).isNull();
			assertThat(en.getProperty(key)).as("en: " + key).isNull();
		}
		for (String key : keys) {
			assertThat(de.getProperty(key)).as("de: " + key).isNotBlank();
			assertThat(en.getProperty(key)).as("en: " + key).isNotBlank();
		}
		assertThat(de.getProperty(ScenarioValidator.MSG_ENTRY_TOO_LONG)).contains("{0}").contains("{1}");
	}

	/**
	 * Every message of the rubric of the form and every text of the tab
	 * "Evaluation" exists in German and English, with the arguments of the
	 * message.
	 */
	@Test
	public void rubricMessagesAndTexts_inBothLanguages() throws IOException, IllegalAccessException {
		Properties de = i18n("de");
		Properties en = i18n("en");
		Map<String, Integer> keys = new LinkedHashMap<>();
		for (Field constant : ScenarioRubric.class.getFields()) {
			if (Modifier.isStatic(constant.getModifiers()) && constant.getName().startsWith("MSG_")) {
				keys.put((String) constant.get(null), Integer.valueOf(0));
			}
		}
		keys.put(ScenarioRubric.MSG_CRITERIA_MAX, Integer.valueOf(2));
		keys.put(ScenarioRubric.MSG_LABEL, Integer.valueOf(1));
		keys.put(ScenarioRubric.MSG_LABEL_TOO_LONG, Integer.valueOf(2));
		keys.put(ScenarioRubric.MSG_LEVEL_TOO_LONG, Integer.valueOf(3));
		keys.put(ScenarioRubric.MSG_ID, Integer.valueOf(1));
		keys.put(ScenarioRubric.MSG_MARKUP, Integer.valueOf(2));
		assertThat(keys).hasSize(8);
		for (String key : List.of("config.form.changed", "config.form.deleted", "config.form.missing", "config.form.unusable")) {
			keys.put(key, Integer.valueOf(0));
			keys.put(key + ".short", Integer.valueOf(0));
		}
		for (String key : List.of("evaluation.form.changed", "evaluation.form.create.criteria",
				"evaluation.form.create.error", "evaluation.form.criteria", "evaluation.form.deleted", "evaluation.form.intro", "evaluation.form.name.default",
				"evaluation.form.none.hint", "evaluation.form.title", "evaluation.form.unusable", "evaluation.form.update",
				"evaluation.form.updated", "field.rubric.hint", CommTrainerEditController.PANE_TAB_EVALUATION)) {
			keys.put(key, Integer.valueOf(0));
		}
		keys.put("evaluation.form.name", Integer.valueOf(1));
		keys.put("field.criterion.description", Integer.valueOf(1));

		for (Map.Entry<String, Integer> key : keys.entrySet()) {
			for (Properties texts : List.of(de, en)) {
				String text = texts.getProperty(key.getKey());
				assertThat(text).as(key.getKey()).isNotBlank();
				for (int i = 0; i < key.getValue().intValue(); i++) {
					assertThat(text).as(key.getKey()).contains("{" + i + "}");
				}
			}
		}
		// any type of rubric fits: no error names a type, the rows of all rubrics count together
		assertThat(de.getProperty("rubric.error.type")).isNull();
		assertThat(de.getProperty(ScenarioRubric.MSG_CRITERIA_MAX)).contains("Rubriken");
		assertThat(en.getProperty(ScenarioValidator.MSG_LIST_MAX)).contains("{0}");
	}

	/**
	 * The tab "Scenario" shows six sections of the view: the section
	 * "Evaluation and feedback" is in the tab "Evaluation".
	 */
	@Test
	public void formSections_withoutTheSectionOfTheEvaluation() {
		for (CommTrainerScenario s : List.of(CommTrainerTestScenarios.activeListening(), CommTrainerTestScenarios.email())) {
			CommTrainerScenarioView view = CommTrainerScenarioView.of(s, model(s.modelKey()), List.of("de"), true, Locale.GERMAN);
			assertThat(view.getSections()).hasSize(7);
			assertThat(CommTrainerScenarioFormController.formSections(view)).extracting(Section::key).containsExactly(
					CommTrainerScenarioView.SECTION_MODEL, CommTrainerScenarioView.SECTION_SCENARIO,
					CommTrainerScenarioView.SECTION_MEDIUM, CommTrainerScenarioView.SECTION_PERSON,
					CommTrainerScenarioView.SECTION_GOAL, CommTrainerScenarioView.SECTION_FACILITATION);
			// no field of the tab "Evaluation" is a field of the tab "Scenario", and the other way round
			for (Section section : view.getSections()) {
				boolean evaluation = CommTrainerScenarioView.SECTION_EVALUATION.equals(section.key());
				for (CommTrainerScenarioView.Field field : section.fields()) {
					assertThat(ScenarioFields.isEvaluationField(CommTrainerScenarioFormController.fieldKey(field.key())))
						.as(field.key()).isEqualTo(evaluation);
				}
			}
		}
	}

	/**
	 * A new form shows only the first section expanded, the section of the
	 * learning objective and the communication model.
	 */
	@Test
	public void sectionStates_onlyFirstSectionExpandedAtStart() {
		CommTrainerScenarioView view = CommTrainerScenarioView.of(CommTrainerTestScenarios.activeListening(),
				model(CommTrainerTestScenarios.activeListening().modelKey()), List.of("de"), true, Locale.GERMAN);
		List<Section> sections = CommTrainerScenarioFormController.formSections(view);
		assertThat(sections).hasSize(6);
		assertThat(sections.get(0).key()).isEqualTo(CommTrainerScenarioView.SECTION_MODEL);

		SectionStates states = new SectionStates();
		for (int i = 0; i < sections.size(); i++) {
			assertThat(states.isCollapsed(sections.get(i).key(), i == 0)).as(sections.get(i).key()).isEqualTo(i > 0);
		}
	}

	/**
	 * A rebuild keeps the state of each section within the life of the
	 * controller; a new controller starts again with the first section.
	 */
	@Test
	public void sectionStates_keptAcrossRebuild() {
		SectionStates states = new SectionStates();
		states.remember(CommTrainerScenarioView.SECTION_MODEL, true);
		states.remember(CommTrainerScenarioView.SECTION_PERSON, false);
		states.remember(CommTrainerScenarioView.SECTION_GOAL, true);

		assertThat(states.isCollapsed(CommTrainerScenarioView.SECTION_MODEL, true)).isTrue();
		assertThat(states.isCollapsed(CommTrainerScenarioView.SECTION_PERSON, false)).isFalse();
		assertThat(states.isCollapsed(CommTrainerScenarioView.SECTION_GOAL, false)).isTrue();
		// a section without a state keeps the start state
		assertThat(states.isCollapsed(CommTrainerScenarioView.SECTION_EVALUATION, false)).isTrue();

		SectionStates newStates = new SectionStates();
		assertThat(newStates.isCollapsed(CommTrainerScenarioView.SECTION_MODEL, true)).isFalse();
		assertThat(newStates.isCollapsed(CommTrainerScenarioView.SECTION_PERSON, false)).isTrue();
	}

	/**
	 * A section is expanded when a field in it, also in a nested layout, has
	 * an error.
	 */
	@Test
	public void hasError_findsTheErrorOfANestedField() {
		StaticTextElementImpl field = new StaticTextElementImpl("field", "value");
		FormLayoutContainer cont = container(Map.of("field", field, "other", new StaticTextElementImpl("other", "value")));
		FormSection section = mock(FormSection.class);
		when(section.getFormComponents()).thenReturn(Map.of("cont", cont));
		assertThat(CommTrainerScenarioFormController.hasError(section)).isFalse();

		field.setErrorKey("form.legende.mandatory");
		assertThat(CommTrainerScenarioFormController.hasError(section)).isTrue();
		field.clearError();
		assertThat(CommTrainerScenarioFormController.hasError(section)).isFalse();
	}

	/**
	 * Each field of the tab "Scenario" is in exactly one section of the tab,
	 * thus the section that a finding of the field expands is known; the
	 * fields of the tab "Evaluation" are in no section of the tab.
	 */
	@Test
	public void sectionOfField_eachFieldInOneSection() {
		for (CommTrainerScenario s : List.of(CommTrainerTestScenarios.activeListening(), CommTrainerTestScenarios.email())) {
			CommTrainerScenarioView view = CommTrainerScenarioView.of(s, model(s.modelKey()), List.of("de"), true, Locale.GERMAN);
			Map<String, List<String>> sections = sectionsOfFields(view);
			assertThat(sections).isNotEmpty();
			sections.forEach((field, keys) -> assertThat(keys).as(field).hasSize(1));
			assertThat(sections.get(ScenarioFields.TITLE)).containsExactly(CommTrainerScenarioView.SECTION_MODEL);
			assertThat(sections.get(ScenarioFields.PERSON_NAME)).containsExactly(CommTrainerScenarioView.SECTION_PERSON);
			assertThat(sections).doesNotContainKey(ScenarioFields.SUMMARY_QUESTION);
		}
	}

	/**
	 * A stored incomplete scenario, as the form opens on it, after the
	 * creation and after "Regenerate": each finding of the instructions is a
	 * field of a section of the tab "Scenario" or of the tab "Evaluation",
	 * thus each finding is marked and its section expanded.
	 */
	@Test
	public void storedIncompleteScenario_findingsInSections() {
		CommTrainerScenario incomplete = ScenarioRubric.withCriteria(ScenarioDefaults.empty("de"),
				CommTrainerTestScenarios.activeListening().criteria());
		ModuleConfiguration config = new ModuleConfiguration();
		ScenarioResolver.store(config, incomplete);
		List<ScenarioFinding> findings = InstructionGeneration.status(config).findings();
		assertThat(findings).isNotEmpty();

		CommTrainerScenarioView view = CommTrainerScenarioView.of(ScenarioDefaults.complete(incomplete, null),
				model(incomplete.modelKey()), List.of("de"), true, Locale.GERMAN);
		Map<String, List<String>> sections = sectionsOfFields(view);
		int inScenarioTab = 0;
		for (ScenarioFinding finding : findings) {
			assertThat(finding.field()).as(finding.messageKey()).isNotNull();
			if (!ScenarioFields.isEvaluationField(finding.field())) {
				assertThat(sections.get(CommTrainerScenarioFormController.fieldKey(finding.field()))).as(finding.field()).hasSize(1);
				inScenarioTab++;
			}
		}
		assertThat(inScenarioTab).isPositive();
	}

	/**
	 * @return The keys of the sections of the tab "Scenario" by field key
	 */
	private static Map<String, List<String>> sectionsOfFields(CommTrainerScenarioView view) {
		Map<String, List<String>> sections = new HashMap<>();
		for (Section section : CommTrainerScenarioFormController.formSections(view)) {
			for (CommTrainerScenarioView.Field field : section.fields()) {
				String fieldKey = CommTrainerScenarioFormController.fieldKey(field.key());
				List<String> keys = sections.getOrDefault(fieldKey, new ArrayList<>());
				keys.add(section.key());
				sections.put(fieldKey, keys);
			}
		}
		return sections;
	}

	/**
	 * The errors of a validation, of a save or of the stored findings: a
	 * section with an error is expanded, also one that the Author collapsed
	 * again, a section without an error keeps its state, and the first
	 * visible field with an error gets the focus.
	 */
	@Test
	public void showErrors_expandsSectionsWithErrorsAndFocusesTheFirst() {
		StaticTextElementImpl hidden = new StaticTextElementImpl("hidden", "value");
		StaticTextElementImpl ok = new StaticTextElementImpl("ok", "value");
		StaticTextElementImpl first = new StaticTextElementImpl("first", "value");
		StaticTextElementImpl second = new StaticTextElementImpl("second", "value");
		hidden.setVisible(false);
		hidden.setErrorKey("form.legende.mandatory");
		first.setErrorKey("form.legende.mandatory");
		second.setErrorKey("form.legende.mandatory");
		ok.setFocus(true);

		FormSection collapsedWithError = section(true, Map.of("cont", container(Map.of("first", first))));
		FormSection collapsedWithout = section(true, Map.of("ok", ok));
		FormSection expandedWithError = section(false, Map.of("second", second));
		List<FormSection> sections = List.of(collapsedWithError, collapsedWithout, expandedWithError);
		List<FormItem> fields = List.of(hidden, ok, first, second);

		assertThat(CommTrainerScenarioFormController.showErrors(sections, fields)).isSameAs(first);
		verify(collapsedWithError).setCollapsed(false);
		verify(collapsedWithout, never()).setCollapsed(false);
		verify(expandedWithError, never()).setCollapsed(false);
		assertThat(first.hasFocus()).isTrue();
		assertThat(ok.hasFocus()).isFalse();
		assertThat(second.hasFocus()).isFalse();
		assertThat(hidden.hasFocus()).isFalse();

		// the Author collapsed the section again: the next validation opens it again
		assertThat(CommTrainerScenarioFormController.showErrors(sections, fields)).isSameAs(first);
		verify(collapsedWithError, times(2)).setCollapsed(false);

		// without an error, no section changes and no field has the focus
		first.clearError();
		second.clearError();
		assertThat(CommTrainerScenarioFormController.showErrors(sections, fields)).isNull();
		verify(collapsedWithError, times(2)).setCollapsed(false);
		assertThat(first.hasFocus()).isFalse();
	}

	private static FormSection section(boolean collapsed, Map<String, FormItem> items) {
		FormSection section = mock(FormSection.class);
		when(section.isCollapsed()).thenReturn(Boolean.valueOf(collapsed));
		when(section.getFormComponents()).thenReturn(items);
		return section;
	}

	private static FormLayoutContainer container(Map<String, FormItem> items) {
		FormLayoutContainer cont = mock(FormLayoutContainer.class);
		when(cont.getFormComponents()).thenReturn(items);
		return cont;
	}

	/**
	 * Every field of the view with a help text in the bundle gets it, in the
	 * chat and in the e-mail medium: the e-mail variant where the bundle has
	 * one. An English text part without an own help keeps the general help.
	 * Each help text of the bundle belongs to a field.
	 */
	@Test
	public void helpKeys_everyFieldWithAHelpTextGetsIt() throws IOException {
		Properties de = i18n("de");
		Properties en = i18n("en");
		Set<String> used = new HashSet<>();
		for (CommTrainerScenario s : List.of(CommTrainerTestScenarios.activeListening(), CommTrainerTestScenarios.email())) {
			CommTrainerScenarioView view = CommTrainerScenarioView.of(s, model(s.modelKey()), List.of("de"), true, Locale.GERMAN);
			for (Section section : view.getSections()) {
				for (CommTrainerScenarioView.Field field : section.fields()) {
					if (field instanceof RubricField) {
						continue;
					}
					String helpKey = CommTrainerScenarioFormController.helpKey(view, field, de::containsKey);
					String ownKey = "field." + field.key() + ".help";
					String emailKey = ownKey + CommTrainerChatView.EMAIL_KEY_SUFFIX;
					if (view.isEmail() && de.containsKey(emailKey)) {
						assertThat(helpKey).as(field.key()).isEqualTo(emailKey);
					} else if (de.containsKey(ownKey)) {
						assertThat(helpKey).as(field.key()).isEqualTo(ownKey);
					} else if (field instanceof TextField text && text.instructionText()) {
						assertThat(helpKey).as(field.key()).isEqualTo(CommTrainerScenarioFormController.INSTRUCTION_TEXT_HELP);
					} else {
						assertThat(helpKey).as(field.key()).isNull();
					}
					if (helpKey != null) {
						used.add(helpKey);
						assertThat(en.getProperty(helpKey)).as("en: " + helpKey).isNotBlank();
					}
				}
			}
		}
		// the settings of the criteria in the section "Evaluation and feedback" of the tab "Evaluation"
		used.add(CommTrainerEvaluationSettingsController.CRITERION_DESCRIPTION_HELP);
		used.add(CommTrainerEvaluationSettingsController.CRITERION_FOCUS_HELP);
		// every English text part has an own help, the general help is the fallback
		assertThat(used).doesNotContain(CommTrainerScenarioFormController.INSTRUCTION_TEXT_HELP);
		used.add(CommTrainerScenarioFormController.INSTRUCTION_TEXT_HELP);

		Set<String> helpKeys = new HashSet<>();
		for (String key : de.stringPropertyNames()) {
			if (key.startsWith("field.") && (key.endsWith(".help") || key.endsWith(".help.email"))) {
				helpKeys.add(key);
			}
		}
		// the 35 help texts of the fields and the general help of the English text parts
		assertThat(helpKeys).hasSize(36);
		assertThat(used).containsExactlyInAnyOrderElementsOf(helpKeys);
		// the specific help replaces the general help of the English text parts
		CommTrainerScenarioView chat = CommTrainerScenarioView.of(CommTrainerTestScenarios.activeListening(),
				model(CommTrainerTestScenarios.activeListening().modelKey()), List.of("de"), true, Locale.GERMAN);
		TextField learnerRole = (TextField) chat.getSections().stream().flatMap(sec -> sec.fields().stream())
				.filter(f -> "learnerRole".equals(f.key())).findFirst().orElseThrow();
		assertThat(learnerRole.instructionText()).isTrue();
		assertThat(CommTrainerScenarioFormController.helpKey(chat, learnerRole, de::containsKey)).isEqualTo("field.learnerRole.help");
		assertThat(CommTrainerScenarioFormController.helpKey(chat, learnerRole, key -> false))
			.isEqualTo(CommTrainerScenarioFormController.INSTRUCTION_TEXT_HELP);
	}

	/**
	 * The help texts in German use the gender braces of OpenOlat for the
	 * facilitator and no other braces: the gender rule rewrites every brace
	 * after a letter, a placeholder would not show.
	 */
	@Test
	public void helpTexts_onlyGenderBraces() throws IOException {
		for (Properties texts : List.of(i18n("de"), i18n("en"))) {
			for (String key : texts.stringPropertyNames()) {
				if (key.startsWith("field.") && key.contains(".help")) {
					String text = texts.getProperty(key).replace("Dozent{in}", "");
					assertThat(text).as(key).doesNotContain("{").doesNotContain("}").doesNotContain("\u2014");
				}
			}
		}
		assertThat(i18n("de").getProperty("field.abortCriteria.help")).contains("die Dozent{in}");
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
