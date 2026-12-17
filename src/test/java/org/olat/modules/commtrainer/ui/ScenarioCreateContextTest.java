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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.junit.Test;
import org.mockito.Mockito;
import org.olat.core.gui.components.form.flexible.impl.Form;
import org.olat.core.gui.control.generic.wizard.DefaultStepsRunContext;
import org.olat.core.gui.control.generic.wizard.PrevNextFinishConfig;
import org.olat.core.gui.control.generic.wizard.StepsRunContext;
import org.olat.modules.commtrainer.communicationmodel.ActiveListeningModel;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModel;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModels;
import org.olat.modules.commtrainer.manager.CommTrainerTestScenarios;
import org.olat.modules.commtrainer.manager.ScenarioAiHelp.Request;
import org.olat.modules.commtrainer.manager.ScenarioAiReply.Draft;
import org.olat.modules.commtrainer.manager.ScenarioCreation.Source;
import org.olat.modules.commtrainer.manager.ScenarioFields;
import org.olat.modules.commtrainer.manager.ScenarioFinding;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.ui.CommTrainerCreateReviewController.ReviewRow;
import org.olat.modules.commtrainer.ui.CommTrainerCreateReviewController.ReviewSection;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioAiController.Settings;
import org.olat.modules.commtrainer.ui.ScenarioAiGuide.Input;
import org.olat.modules.commtrainer.ui.ScenarioCreateContext.ImportCheck;
import org.olat.modules.commtrainer.ui.ScenarioCreateContext.ImportChoice;
import org.olat.modules.commtrainer.ui.ScenarioCreateContext.StepId;
import org.olat.modules.commtrainer.ui.ScenarioCreateContext.Way;

/**
 * The flow of the wizard "Create scenario" without GUI: the steps of each
 * way and of each outcome of an import, "Next" of the step "Scenario" only
 * with a complete guide, the source of the new scenario, and no result
 * before "Finish".
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class ScenarioCreateContextTest {

	@Test
	public void steps_perWay() {
		assertThat(steps(Way.EXAMPLE, null)).containsExactly(StepId.START, StepId.EXAMPLE, StepId.FORM, StepId.REVIEW);
		assertThat(steps(Way.EMPTY, null)).containsExactly(StepId.START, StepId.SETTINGS, StepId.FORM, StepId.REVIEW);
		assertThat(steps(Way.AI, null)).containsExactly(StepId.START, StepId.SETTINGS, StepId.SCENARIO, StepId.FORM,
				StepId.REVIEW);
		// before the choice of a way: the steps that every way has
		assertThat(steps(null, null)).containsExactly(StepId.START, StepId.FORM, StepId.REVIEW);
	}

	@Test
	public void steps_perImportOutcome() {
		// a complete file, or an incomplete one imported as it is
		assertThat(steps(Way.IMPORT, null)).containsExactly(StepId.START, StepId.FILE, StepId.FORM, StepId.REVIEW);
		assertThat(steps(Way.IMPORT, ImportChoice.AS_IS)).containsExactly(StepId.START, StepId.FILE, StepId.FORM,
				StepId.REVIEW);
		// missing fields with the AI help: the file gives the model, the language and the medium
		assertThat(steps(Way.IMPORT, ImportChoice.COMPLETE_AI)).containsExactly(StepId.START, StepId.FILE,
				StepId.SCENARIO, StepId.FORM, StepId.REVIEW);
		// a file that is not in the format: the Author chooses them first
		assertThat(steps(Way.IMPORT, ImportChoice.TEXT_AI)).containsExactly(StepId.START, StepId.FILE,
				StepId.SETTINGS, StepId.SCENARIO, StepId.FORM, StepId.REVIEW);
	}

	/**
	 * The choice of an import counts only for the way "Import".
	 */
	@Test
	public void importChoice_onlyForTheImport() {
		ScenarioCreateContext context = context();
		context.setWay(Way.IMPORT);
		context.setImportChoice(ImportChoice.TEXT_AI);
		assertThat(context.next(StepId.FILE)).isEqualTo(StepId.SETTINGS);
		assertThat(context.usesAi()).isTrue();
		// another way forgets the choice
		context.setWay(Way.EMPTY);
		assertThat(context.getImportChoice()).isNull();
		assertThat(context.next(StepId.SETTINGS)).isEqualTo(StepId.FORM);
		assertThat(context.usesAi()).isFalse();
	}

	/**
	 * "Next" of the step "Scenario" only with a complete guide and without
	 * a running call; "Back" not while a call runs.
	 */
	@Test
	public void scenarioStep_nextOnlyWhenTheGuideIsComplete() {
		ScenarioCreateContext context = context();
		context.setWay(Way.AI);
		ScenarioAiGuide guide = context.getGuide();
		guide.start(new Input("ActiveListening", null, "de", CommTrainerMedium.CHAT, "Ein Gespräch am Schalter."));
		guide.toQuestions();
		guide.addQuestion("Wer?", "Frau Huber.");
		assertButtons(ScenarioCreateStep.buttons(StepId.SCENARIO, context), true, false, false);

		// the AI is done
		guide.answer("Frau Huber.");
		guide.finish();
		assertThat(guide.isComplete()).isTrue();
		assertButtons(ScenarioCreateStep.buttons(StepId.SCENARIO, context), true, true, false);

		// a running call blocks both
		context.setAiRunning(true);
		assertButtons(ScenarioCreateStep.buttons(StepId.SCENARIO, context), false, false, false);
		context.setAiRunning(false);

		// "Create now" stops asking
		ScenarioCreateContext other = context();
		other.setWay(Way.AI);
		other.getGuide().start(new Input("ActiveListening", null, "de", CommTrainerMedium.CHAT, "Ein Gespräch."));
		other.getGuide().toQuestions();
		other.getGuide().addQuestion("Wer?", "Frau Huber.");
		other.getGuide().createNow();
		assertButtons(ScenarioCreateStep.buttons(StepId.SCENARIO, other), true, true, false);

		assertButtons(ScenarioCreateStep.buttons(StepId.START, context), false, true, false);
		assertButtons(ScenarioCreateStep.buttons(StepId.FORM, context), true, true, false);
		assertButtons(ScenarioCreateStep.buttons(StepId.REVIEW, context), true, false, true);
	}

	/**
	 * The source of the new scenario per way; nothing before the choices,
	 * nothing of the AI before its scenario.
	 */
	@Test
	public void source_perWay() {
		CommunicationModel model = model();
		ScenarioCreateContext context = context();
		assertThat(context.source()).isNull();

		context.setWay(Way.EMPTY);
		assertThat(context.source()).isNull();
		context.setSettings(new Settings(model, null, "de", CommTrainerMedium.EMAIL));
		assertThat(context.source()).isEqualTo(new Source(null, model, "de", CommTrainerMedium.EMAIL));

		CommTrainerScenario example = CommTrainerTestScenarios.activeListening();
		context.setWay(Way.EXAMPLE);
		context.setExample("example.md", example, model);
		assertThat(context.source()).isEqualTo(new Source(example, model, example.language(), null));

		context.setWay(Way.IMPORT);
		context.setFileScenario(example);
		assertThat(context.source()).isNull();
		context.setFileModelAndLanguage(model, "de");
		assertThat(context.source()).isEqualTo(new Source(example, model, "de", null));

		// with the AI help: the scenario of the AI, with the input of its request
		context.setImportChoice(ImportChoice.COMPLETE_AI);
		assertThat(context.source()).isNull();
		Request request = new Request(model, null, "de", CommTrainerMedium.CHAT, "", List.of(), "de", null);
		context.setDraft(new Draft(example, List.of()), request);
		assertThat(context.source()).isEqualTo(new Source(example, model, "de", CommTrainerMedium.CHAT));
		// another choice forgets the scenario of the AI
		context.setImportChoice(ImportChoice.AS_IS);
		assertThat(context.getDraft()).isNull();
	}

	/**
	 * The wizard stores nothing on its way: the result exists only after
	 * the review set it on "Finish", and a new file forgets the old one.
	 */
	@Test
	public void noResultBeforeFinish() {
		ScenarioCreateContext context = context();
		context.setWay(Way.EMPTY);
		context.setSettings(new Settings(model(), null, "de", CommTrainerMedium.CHAT));
		context.setFormChoice(ScenarioCreateContext.FORM_CREATE, null);
		assertThat(context.getCreated()).isNull();
		assertThat(context.getCreatedForm()).isNull();

		context.setWay(Way.IMPORT);
		context.setFileScenario(CommTrainerTestScenarios.activeListening());
		context.setFileModelAndLanguage(model(), "de");
		context.resetFile();
		assertThat(context.getFileScenario()).isNull();
		assertThat(context.source()).isNull();
	}

	/**
	 * The review shows the six sections of the tab "Scenario" with escaped
	 * texts; the voice only with the voice mode; a long text gets its
	 * beginning.
	 */
	@Test
	public void review_sectionsAndEscapedTexts() {
		CommTrainerScenario scenario = CommTrainerTestScenarios.activeListening();
		CommTrainerScenarioView view = CommTrainerScenarioView.of(scenario, model(), List.of("de"), false, Locale.GERMAN);
		List<ReviewSection> sections = CommTrainerCreateReviewController.sections(view, key -> key);
		assertThat(sections).extracting(ReviewSection::title).containsExactly("section.model", "section.scenario",
				"section.medium", "section.person", "section.goal", "section.facilitation");
		assertThat(sections).flatExtracting(ReviewSection::rows).extracting(ReviewRow::label)
				.contains("field.title", "field.personName", "field.responseRules")
				.doesNotContain("field.voice", "field.voiceMood", "field.rubric");
		CommTrainerScenarioView voiceView = CommTrainerScenarioView.of(scenario, model(), List.of("de"), true, Locale.GERMAN);
		assertThat(CommTrainerCreateReviewController.sections(voiceView, key -> key)).flatExtracting(ReviewSection::rows)
				.extracting(ReviewRow::label).contains("field.voice");

		ReviewRow row = CommTrainerCreateReviewController.text("Titel", "<b>Huber</b> & Co\nZeile 2");
		assertThat(row.html()).isEqualTo("&lt;b&gt;Huber&lt;/b&gt; &amp; Co<br>Zeile 2");
		assertThat(row.previewHtml()).isNull();
		ReviewRow longRow = CommTrainerCreateReviewController.text("Situation", "Wort <i> ".repeat(60));
		assertThat(longRow.previewHtml()).endsWith("&hellip;").doesNotContain("<i>")
				.hasSizeLessThan(longRow.html().length());
		assertThat(CommTrainerCreateExampleController.shorten("Ein kurzes Ziel.", 160)).isEqualTo("Ein kurzes Ziel.");
		assertThat(CommTrainerCreateExampleController.shorten("eins zwei drei vier", 12)).isEqualTo("eins zwei\u2026");
	}

	/**
	 * The form of the wizard is multipart from its first step: the file of
	 * the import is in a later step, after the form tag is rendered.
	 */
	@Test
	public void prepare_multipartFromTheFirstStep() {
		Form form = Mockito.mock(Form.class);
		StepsRunContext runContext = new DefaultStepsRunContext();
		ScenarioCreateContext context = context();
		ScenarioCreateStep.prepare(form, runContext, context);
		Mockito.verify(form).setMultipartEnabled(true);
		assertThat(runContext.get(ScenarioCreateContext.KEY)).isSameAs(context);
	}

	private static List<StepId> steps(Way way, ImportChoice choice) {
		List<StepId> steps = new ArrayList<>();
		for (StepId step = StepId.START; step != null; step = ScenarioCreateContext.next(step, way, choice)) {
			steps.add(step);
		}
		return steps;
	}

	private static void assertButtons(PrevNextFinishConfig config, boolean back, boolean next, boolean finish) {
		assertThat(config.isBackIsEnabled()).as("back").isEqualTo(back);
		assertThat(config.isNextIsEnabled()).as("next").isEqualTo(next);
		assertThat(config.isFinishIsEnabled()).as("finish").isEqualTo(finish);
	}

	private static ScenarioCreateContext context() {
		return new ScenarioCreateContext(true, false, null, null, null);
	}

	private static CommunicationModel model() {
		return CommunicationModels.createBuiltInModels().stream().filter(m -> m.getKey().equals(ActiveListeningModel.KEY))
				.findFirst().orElseThrow();
	}

	/**
	 * A found form of the model is preselected only when the Author owns it.
	 * A form of another owner stays a choice: with only such forms the
	 * creation of the form of the model is preselected, else nothing.
	 */
	@Test
	public void preselectedFormChoice_onlyOwnForms() {
		String create = ScenarioCreateContext.FORM_CREATE;
		// an own found form (the caller passes the first found form only if the Author owns it)
		assertThat(ScenarioCreateContext.preselectedFormChoice(null, null, false, "form_2", true, false, "form_2"))
				.isEqualTo("form_2");
		// only forms of other owners: the creation of the form of the model
		assertThat(ScenarioCreateContext.preselectedFormChoice(null, null, false, null, true, false, "form_7"))
				.isEqualTo(create);
		// only forms of other owners and nothing to create: the Author chooses
		assertThat(ScenarioCreateContext.preselectedFormChoice(null, null, false, null, false, false, "form_7"))
				.isNull();
		// a first choice that is no form stays the default
		assertThat(ScenarioCreateContext.preselectedFormChoice(null, null, false, null, false, false, "later"))
				.isEqualTo("later");
	}

	/**
	 * A field of the file with HTML markup is not known: the AI help writes
	 * it, the import "as it is" and Finish refuse it.
	 */
	@Test
	public void importCheck_markupFieldIsNotKnown() {
		CommTrainerScenario full = CommTrainerTestScenarios.activeListening();
		CommunicationModel model = CommunicationModels.createBuiltInModels().stream()
				.filter(m -> m.getKey().equals(full.modelKey())).findFirst().orElseThrow();
		CommTrainerScenario tagged = new CommTrainerScenario(full.modelKey(), full.language(), "Titel <b>fett</b>",
				full.communicationModel(), full.setting(), full.learnerBriefing(), full.conversationGoal(),
				full.successConditions(), full.simulatedPerson(), full.facilitatorBriefing(), full.frame(), full.criteria(),
				full.medium(), full.email());
		ImportCheck check = ScenarioCreateContext.importCheck(new Source(tagged, model, "de", null), 15, List.of("de"));
		assertThat(ScenarioCreateContext.markupFindings(check.findings())).extracting(ScenarioFinding::field)
				.containsExactly(ScenarioFields.TITLE);
		assertThat(check.known()).doesNotContain(ScenarioFields.TITLE).contains(ScenarioFields.SETTING);
		assertThat(check.missing()).containsExactly(ScenarioFields.TITLE);
		assertThat(ScenarioCreateContext.markupFindings(ScenarioCreateContext.importCheck(
				new Source(full, model, "de", null), 15, List.of("de")).findings())).isEmpty();
	}

	/**
	 * An incomplete file in the format: "Complete with AI help" is
	 * preselected when it is offered, and the context holds it: the steps
	 * follow without a click. A choice of the Author stays.
	 */
	@Test
	public void preselectedImportChoice_completeWithAiHelp() {
		assertThat(ScenarioCreateContext.preselectedImportChoice(null, true)).isEqualTo(ImportChoice.COMPLETE_AI);
		assertThat(ScenarioCreateContext.preselectedImportChoice(ImportChoice.AS_IS, true)).isEqualTo(ImportChoice.AS_IS);
		// the AI help is not offered: no choice as today
		assertThat(ScenarioCreateContext.preselectedImportChoice(null, false)).isNull();
		assertThat(ScenarioCreateContext.preselectedImportChoice(ImportChoice.TEXT_AI, false)).isEqualTo(ImportChoice.TEXT_AI);

		ScenarioCreateContext context = context();
		context.setWay(Way.IMPORT);
		context.setImportChoice(ScenarioCreateContext.preselectedImportChoice(context.getImportChoice(), true));
		assertThat(context.next(StepId.FILE)).isEqualTo(StepId.SCENARIO);
		assertThat(context.usesAi()).isTrue();
	}
}
