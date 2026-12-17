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

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.Test;
import org.olat.course.nodes.commtrainer.ui.CommTrainerEditController;
import org.olat.modules.commtrainer.communicationmodel.ActiveListeningModel;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModel;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModels;
import org.olat.modules.commtrainer.communicationmodel.CustomCommunicationModel;
import org.olat.modules.commtrainer.communicationmodel.NonviolentCommunicationModel;
import org.olat.modules.commtrainer.manager.CommTrainerTestScenarios;
import org.olat.modules.commtrainer.manager.ScenarioCreation.Source;
import org.olat.modules.commtrainer.manager.ScenarioFields;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.ui.ScenarioCreateContext.ImportCheck;
import org.olat.modules.commtrainer.ui.ScenarioCreateContext.Way;
import org.olat.repository.RepositoryEntry;

/**
 * The wizard "Create scenario" and the empty state of the tab "Scenario":
 * the ways, the check of an imported file, the form choice, the texts in
 * German and English, and the templates. The order of the steps is in
 * {@link ScenarioCreateContextTest}.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerScenarioCreateControllerTest {

	/**
	 * The ways in the order of the cards; each has a title and a
	 * description in both languages.
	 */
	@Test
	public void ways_haveTextsInBothLanguages() throws IOException {
		assertThat(Way.values()).containsExactly(Way.IMPORT, Way.EXAMPLE, Way.EMPTY, Way.AI);
		Properties de = i18n("de");
		Properties en = i18n("en");
		for (Way way : Way.values()) {
			for (String key : List.of(way.i18nKey(), way.i18nKey() + ".desc")) {
				assertThat(de.getProperty(key)).as("de: " + key).isNotBlank();
				assertThat(en.getProperty(key)).as("en: " + key).isNotBlank();
			}
		}
	}

	/**
	 * The way of the AI help is offered only when the AI feature of the
	 * trainer is on and configured.
	 */
	@Test
	public void offeredWays_aiOnlyWithTheFeature() {
		assertThat(ScenarioCreateContext.offeredWays(false)).containsExactly(Way.IMPORT, Way.EXAMPLE, Way.EMPTY);
		assertThat(ScenarioCreateContext.offeredWays(true)).containsExactly(Way.IMPORT, Way.EXAMPLE, Way.EMPTY,
				Way.AI);
	}

	/**
	 * The check of an imported file: a blank title is missing, the other
	 * fields of the example are known; a complete file has nothing for the
	 * AI help.
	 */
	@Test
	public void importCheck_knownAndMissingFields() {
		CommTrainerScenario full = CommTrainerTestScenarios.activeListening();
		CommunicationModel model = CommunicationModels.createBuiltInModels().stream()
				.filter(m -> m.getKey().equals(full.modelKey())).findFirst().orElseThrow();
		ImportCheck complete = ScenarioCreateContext.importCheck(new Source(full, model, "de", null), 15,
				List.of("de"));
		assertThat(complete.findings()).isEmpty();
		assertThat(complete.missing()).isEmpty();

		CommTrainerScenario untitled = new CommTrainerScenario(full.modelKey(), full.language(), " ",
				full.communicationModel(), full.setting(), full.learnerBriefing(), full.conversationGoal(),
				full.successConditions(), full.simulatedPerson(), full.facilitatorBriefing(), full.frame(), full.criteria(),
				full.medium(), full.email());
		ImportCheck incomplete = ScenarioCreateContext.importCheck(new Source(untitled, model, "de", null),
				15, List.of("de"));
		assertThat(incomplete.missing()).containsExactly(ScenarioFields.TITLE);
		assertThat(incomplete.known()).contains(ScenarioFields.PERSON_NAME).doesNotContain(ScenarioFields.TITLE);
	}

	@Test
	public void aiTexts_inBothLanguages() throws IOException {
		Properties de = i18n("de");
		Properties en = i18n("en");
		List<String> keys = List.of("scenario.ai.another.proposal", "scenario.ai.answer", "scenario.ai.answer.empty",
				"scenario.ai.answer.help", "scenario.ai.back.description", "scenario.ai.cancel.change",
				"scenario.ai.change", "scenario.ai.change.aria", "scenario.ai.complete", "scenario.ai.complete.cap",
				"scenario.ai.continue", "scenario.ai.create.now", "scenario.ai.description",
				"scenario.ai.description.help", "scenario.ai.done", "scenario.ai.draft.proposal", "scenario.ai.error.failed",
				"scenario.ai.error.limit", "scenario.ai.error.refused", "scenario.ai.error.running",
				"scenario.ai.error.timeout", "scenario.ai.error.too.long", "scenario.ai.input.discarded",
				"scenario.ai.later.discarded", "scenario.ai.next.question", "scenario.ai.notice", "scenario.ai.progress",
				"scenario.ai.proposal", "scenario.ai.refused", "scenario.ai.submit", "scenario.ai.sufficient",
				"scenario.ai.unanswered", "scenario.ai.use.answer", "scenario.ai.use.proposal",
				"scenario.ai.waiting.create", "scenario.ai.waiting.next", "scenario.ai.waiting.proposal",
				"field.communicationModel", "error.ai.busy", "error.ai.disabled", "admin.max.scenario.help.per.day",
				"admin.max.scenario.help.per.day.help", "scenario.ai.file.fields",
				"scenario.ai.file.missing", "scenario.ai.file.text", "scenario.import.as.is", "scenario.import.complete.ai",
				"scenario.import.incomplete", "scenario.import.incomplete.ai", "scenario.import.not.format",
				"scenario.import.notice", "scenario.import.other", "scenario.import.text.ai", "scenario.import.text.ai.desc",
				"scenario.import.text.too.long", "scenario.import.as.is.desc", "scenario.import.choice",
				"scenario.import.complete", "scenario.review.incomplete", "scenario.review.form.create",
				"scenario.review.form.criteria", "scenario.review.show.all", "scenario.wizard.start", "scenario.wizard.file",
				"scenario.wizard.example", "scenario.wizard.settings", "scenario.wizard.scenario", "scenario.wizard.form",
				"scenario.wizard.review");
		for (String key : keys) {
			assertThat(de.getProperty(key)).as("de: " + key).isNotBlank();
			assertThat(en.getProperty(key)).as("en: " + key).isNotBlank();
		}
		for (String key : List.of("scenario.ai.error.limit", "scenario.ai.refused", "scenario.ai.progress",
				"scenario.ai.change.aria", "scenario.ai.complete.cap", "scenario.ai.later.discarded",
				"scenario.import.text.too.long", "scenario.ai.file.text", "scenario.import.incomplete")) {
			assertThat(de.getProperty(key)).as(key).contains("{0}");
			assertThat(en.getProperty(key)).as(key).contains("{0}");
		}
		// the AI notices of the wizard are generic: no provider, no model, no argument
		for (String key : List.of("scenario.ai.notice", "scenario.import.notice")) {
			assertThat(de.getProperty(key)).as(key).doesNotContain("{0}", "{1}").contains("KI");
			assertThat(en.getProperty(key)).as(key).doesNotContain("{0}", "{1}").contains("AI-generated");
		}
		// the removed keys of the earlier guide
		for (String key : List.of("scenario.ai.next", "scenario.ai.back", "scenario.ai.summary.desc", "scenario.ai.summary.unanswered",
				"scenario.ai.back.import")) {
			assertThat(de.getProperty(key)).as(key).isNull();
			assertThat(en.getProperty(key)).as(key).isNull();
		}
		// one German label for one action: "Weiter" is the button "Next" of the wizard
		assertThat(de.values()).doesNotContain("Weiter");
		// the guide points to "Next" of the wizard
		for (String key : List.of("scenario.ai.complete", "scenario.ai.complete.cap", "scenario.ai.sufficient")) {
			assertThat(en.getProperty(key)).as(key).contains("\"Next\"");
			assertThat(de.getProperty(key)).as(key).contains("\u00ABWeiter\u00BB");
		}
	}

	/**
	 * The template of the AI help: the AI pulse animation while a call runs,
	 * the questions and proposals of the AI, the answers and the description
	 * escaped, the buttons of the question, the notes about discarded
	 * answers, the poll link only in the area "create".
	 */
	@Test
	public void aiTemplate_pulseEscapedQuestionsAndPoll() throws IOException {
		String template;
		try (InputStream in = CommTrainerScenarioAiController.class.getResourceAsStream("_content/comm_trainer_scenario_ai.html")) {
			assertThat(in).isNotNull();
			template = new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
		assertThat(template).contains("#parse(\"/org/olat/core/commons/services/ai/ui/_content/ai_pulse_icon.html\")",
				"o_ai_pulse_active", "$r.escapeHtml($aiQuestion)", "$r.escapeHtml($aiProposal)",
				"$r.escapeHtml($row.question())", "$r.escapeHtml($row.answer())", "$r.escapeHtml($aiDescription)",
				"$r.escapeHtml($aiProgress)", "$r.escapeHtml($aiError)", "$r.render(\"ai_poll\")",
				"$r.render(\"scenario.ai.use.proposal\")", "$r.render(\"scenario.ai.another.proposal\")",
				"$r.render(\"ai_change_$foreach.index\")", "scenario.ai.later.discarded", "scenario.ai.input.discarded",
				"o_sel_commtrainer_ai_poll", "role=\"status\"", "$r.escapeHtml($aiFileSummary)");
		assertThat(template).doesNotContain("o_icon_busy", "o_icon_spinner");
		// every text of the AI, of the Author and of a message is escaped
		Matcher variable = Pattern.compile("\\$(aiQuestion|aiProposal|aiDescription|aiProgress|aiError|row\\.question\\(\\)|row\\.answer\\(\\))")
				.matcher(template);
		int count = 0;
		while (variable.find()) {
			String before = template.substring(Math.max(0, variable.start() - 14), variable.start());
			boolean escaped = before.endsWith("$r.escapeHtml(");
			boolean condition = before.endsWith("#if(") || before.endsWith("#elseif(") || before.endsWith("isNotEmpty(");
			assertThat(escaped || condition).as("escaped: " + variable.group()).isTrue();
			count++;
		}
		assertThat(count).isGreaterThanOrEqualTo(9);
	}

	@Test
	public void dialogTexts_inBothLanguages() throws IOException {
		Properties de = i18n("de");
		Properties en = i18n("en");
		List<String> keys = List.of("scenario.create", "scenario.create.desc", "scenario.create.way",
				"scenario.create.submit", "scenario.create.example", "scenario.create.example.info",
				"scenario.create.example.none", "scenario.create.file.title", "scenario.create.form",
				"scenario.create.form.choice", "scenario.create.form.create", "scenario.create.form.create.desc",
				"scenario.create.form.create.error", "scenario.create.form.create.example",
				"scenario.create.form.create.file", "scenario.create.form.current", "scenario.create.form.info",
				"scenario.create.form.later", "scenario.create.form.later.desc",
				"scenario.create.form.none", "scenario.create.form.none.search", "scenario.create.form.search",
				"scenario.empty", "scenario.empty.hint", "markdown.import.file", "field.model", "field.language",
				"field.channel");
		for (String key : keys) {
			assertThat(de.getProperty(key)).as("de: " + key).isNotBlank();
			assertThat(en.getProperty(key)).as("en: " + key).isNotBlank();
		}
		assertThat(en.getProperty("scenario.create.form.none")).startsWith("No suitable form was found.");
		assertThat(de.getProperty("scenario.create.example.info")).contains("{0}", "{1}", "{2}");
		assertThat(de.getProperty("scenario.create.form.info")).contains("{0}", "{1}");
	}

	/**
	 * The tab "Scenario" renders the form of a stored scenario, else the
	 * empty state with "Create scenario".
	 */
	@Test
	public void editTemplate_rendersFormOrEmptyState() throws IOException {
		String template;
		try (InputStream in = CommTrainerEditController.class.getResourceAsStream("_content/comm_trainer_edit.html")) {
			assertThat(in).isNotNull();
			template = new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
		assertThat(template).contains("$r.render(\"scenarioForm\")", "$r.render(\"emptyState\")");
		assertThat(template.indexOf("scenarioForm")).isLessThan(template.indexOf("emptyState"));
	}

	/**
	 * The template of the review: every text of the scenario is escaped in
	 * Java, the texts of OpenOlat are rendered as they are; a long text opens
	 * to the full text.
	 */
	@Test
	public void reviewTemplate_rowsAndDetails() throws IOException {
		String template;
		try (InputStream in = CommTrainerCreateReviewController.class.getResourceAsStream("_content/comm_trainer_scenario_review.html")) {
			assertThat(in).isNotNull();
			template = new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
		assertThat(template).contains("<legend>$reviewTitle</legend>", "$r.escapeHtml($way)", "$r.escapeHtml($form)",
				"<details>", "<summary>$row.previewHtml()", "$row.html()", "$entry", "o_sel_commtrainer_review_incomplete");
	}

	private static Properties i18n(String language) throws IOException {
		Properties properties = new Properties();
		try (InputStream in = CommTrainerScenarioView.class.getResourceAsStream("_i18n/LocalStrings_" + language + ".properties")) {
			assertThat(in).as("i18n file " + language).isNotNull();
			properties.load(in);
		}
		return properties;
	}
	/**
	 * The defect of the measured case: a new scenario with the model
	 * "Nonviolent communication" kept the form of active listening of the
	 * course element. Another form of the course element stays a choice but
	 * is no longer preselected: the found form of the model, else the
	 * creation of the form of the model, else no preselection.
	 */
	@Test
	public void preselectedFormChoice_formOfTheModel() {
		String create = ScenarioCreateContext.FORM_CREATE;
		// another form of the course element, the model has a found form
		assertThat(ScenarioCreateContext.preselectedFormChoice(null, "form_1", false, "form_2", true, false,
				"form_2")).isEqualTo("form_2");
		// another form of the course element, no found form: the creation of the form of the model
		assertThat(ScenarioCreateContext.preselectedFormChoice(null, "form_1", false, null, true, false,
				"form_1")).isEqualTo(create);
		// another form of the course element, nothing to create: the Author chooses
		assertThat(ScenarioCreateContext.preselectedFormChoice(null, "form_1", false, null, false, false,
				"form_1")).isNull();
		// the form of the course element is the form of the model: it stays
		assertThat(ScenarioCreateContext.preselectedFormChoice(null, "form_1", true, "form_2", true, false,
				"form_2")).isEqualTo("form_1");
		// the form of the last search wins
		assertThat(ScenarioCreateContext.preselectedFormChoice("form_3", "form_1", true, "form_2", true, false,
				"form_2")).isEqualTo("form_3");
		// no form of the course element: the first choice, as before
		assertThat(ScenarioCreateContext.preselectedFormChoice(null, null, false, null, false, false,
				"later")).isEqualTo("later");
	}

	/**
	 * The user defined model has no form of its own: the form of the course
	 * element stays preselected.
	 */
	@Test
	public void preselectedFormChoice_customModelKeepsTheForm() {
		assertThat(ScenarioCreateContext.preselectedFormChoice(null, "form_1", false, null, false, true,
				"form_1")).isEqualTo("form_1");
		assertThat(ScenarioCreateContext.preselectedFormChoice(null, null, false, null, false, true,
				"create_criteria")).isEqualTo("create_criteria");
	}

	/**
	 * A form is the form of a model when its external reference is the
	 * reference of the model in the language.
	 */
	@Test
	public void isFormOfModel_byExternalReference() {
		CommunicationModel listening = model(ActiveListeningModel.KEY);
		CommunicationModel nonviolent = model(NonviolentCommunicationModel.KEY);
		String reference = listening.getFormReference("de");
		assertThat(reference).isNotBlank();
		RepositoryEntry form = new RepositoryEntry();
		form.setExternalRef(reference);
		assertThat(ScenarioCreateContext.isFormOfModel(form, listening, "de")).isTrue();
		assertThat(ScenarioCreateContext.isFormOfModel(form, nonviolent, "de")).isFalse();
		assertThat(ScenarioCreateContext.isFormOfModel(form, model(CustomCommunicationModel.KEY), "de")).isFalse();
		assertThat(ScenarioCreateContext.isFormOfModel(new RepositoryEntry(), listening, "de")).isFalse();
	}

	private static CommunicationModel model(String key) {
		return CommunicationModels.createBuiltInModels().stream().filter(m -> m.getKey().equals(key)).findFirst().orElseThrow();
	}
}
