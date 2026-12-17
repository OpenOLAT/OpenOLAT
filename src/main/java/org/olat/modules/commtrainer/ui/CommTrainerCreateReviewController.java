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

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.form.flexible.FormItemContainer;
import org.olat.core.gui.components.form.flexible.impl.Form;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.control.generic.wizard.StepFormBasicController;
import org.olat.core.gui.control.generic.wizard.StepsEvent;
import org.olat.core.gui.control.generic.wizard.StepsRunContext;
import org.olat.core.util.StringHelper;
import org.olat.modules.commtrainer.CommTrainerModule;
import org.olat.modules.commtrainer.manager.CommunicationModelForms;
import org.olat.modules.commtrainer.manager.ScenarioCreation;
import org.olat.modules.commtrainer.manager.ScenarioFields;
import org.olat.modules.commtrainer.manager.ScenarioFinding;
import org.olat.modules.commtrainer.manager.ScenarioRubric;
import org.olat.modules.commtrainer.manager.ScenarioValidator;
import org.olat.modules.commtrainer.manager.ScenarioCreation.Created;
import org.olat.modules.commtrainer.manager.ScenarioCreation.Source;
import org.olat.modules.commtrainer.manager.ScenarioRubric.RubricCriterion;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.ChoiceField;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.Entry;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.Field;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.ListField;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.Option;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.RubricField;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.Section;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.TextField;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.ValueField;
import org.olat.modules.commtrainer.ui.ScenarioCreateContext.StepId;
import org.olat.repository.RepositoryEntry;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The step "Review" of the wizard "Create scenario": a read-only overview
 * of what "Finish" stores. The way and the form of the evaluation, the
 * findings of the full check of an incomplete scenario, then the fields in
 * the sections of the tab "Scenario"; a long text shows its beginning and
 * opens to the full text. All texts of the scenario are escaped.
 * <p>
 * "Finish" creates the form if the Author chose so, builds the scenario
 * with the rubric of the form ({@link ScenarioCreation}) and puts it into
 * the context; the course editor stores it. A form that cannot be created
 * keeps the Author here with the message.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerCreateReviewController extends StepFormBasicController {

	/** Longer texts show their beginning and open to the full text */
	static final int MAX_PREVIEW_LENGTH = 240;

	/**
	 * A field of the review.
	 *
	 * @param label The label, text of OpenOlat
	 * @param html The value, escaped HTML with line breaks
	 * @param previewHtml The beginning of a long value, escaped, <code>null</code> for a short one
	 * @param entriesHtml The entries of a list, escaped, <code>null</code> for a single value
	 */
	public record ReviewRow(String label, String html, String previewHtml, List<String> entriesHtml) {
		//
	}

	/**
	 * @param title The title of the section, text of OpenOlat
	 * @param rows The fields
	 */
	public record ReviewSection(String title, List<ReviewRow> rows) {
		//
	}

	private final ScenarioCreateContext context;
	/** The message of HTML markup in the scenario: "Finish" refuses it */
	private String markupError;

	@Autowired
	private CommTrainerModule trainerModule;
	@Autowired
	private CommunicationModelForms communicationModelForms;

	public CommTrainerCreateReviewController(UserRequest ureq, WindowControl wControl, Form rootForm,
			StepsRunContext runContext) {
		super(ureq, wControl, rootForm, runContext, LAYOUT_CUSTOM, "comm_trainer_scenario_review");
		context = (ScenarioCreateContext)getFromRunContext(ScenarioCreateContext.KEY);
		initForm(ureq);
	}

	@Override
	protected void initForm(FormItemContainer formLayout, Controller listener, UserRequest ureq) {
		flc.contextPut("reviewTitle", translate(StepId.REVIEW.i18nKey()));
		Source source = context.source();
		if (source == null) {
			return;
		}
		flc.contextPut("way", translate(context.getWay().i18nKey()));
		flc.contextPut("form", formText());

		CommTrainerScenario built = ScenarioCreation.build(source, existingRubric()).scenario();
		List<ScenarioFinding> findings = ScenarioValidator.check(built, trainerModule.getMaxLearnerTurns(),
				trainerModule.getLanguages()).stream()
				// the criteria come from the form on "Finish"
				.filter(finding -> !ScenarioFields.CRITERIA.equals(finding.field()))
				.toList();
		if (!findings.isEmpty()) {
			flc.contextPut("incomplete", translate("scenario.review.incomplete", findingLabels(built, findings)));
		}
		List<ScenarioFinding> markup = ScenarioCreateContext.markupFindings(findings);
		markupError = markup.isEmpty() ? null : translate("scenario.review.markup", findingLabels(built, markup));
		flc.contextPut("markup", markupError);

		CommTrainerScenarioView view = CommTrainerScenarioView.of(built, source.model(), trainerModule.getLanguages(),
				context.isVoiceAvailable(), getLocale());
		flc.contextPut("sections", sections(view, this::translate));
		flc.contextPut("showAll", translate("scenario.review.show.all"));
	}

	/**
	 * @return The rubric of an existing form of the choice, else <code>null</code>
	 */
	private List<RubricCriterion> existingRubric() {
		RepositoryEntry form = context.getChosenForm();
		if (form == null) {
			return null;
		}
		ScenarioRubric.Reading reading = communicationModelForms.readRubric(form);
		return reading.isUsable() ? reading.criteria() : null;
	}

	/**
	 * @return The form of the evaluation as "Finish" uses it: plain text
	 */
	private String formText() {
		String choice = context.getFormChoice();
		RepositoryEntry form = context.getChosenForm();
		if (choice == null || form != null) {
			return form == null ? translate("scenario.create.form.later") : form.getDisplayname();
		}
		return switch (choice) {
			case ScenarioCreateContext.FORM_CREATE -> translate("scenario.review.form.create");
			case ScenarioCreateContext.FORM_CREATE_CRITERIA -> translate("scenario.review.form.criteria");
			default -> translate("scenario.create.form.later");
		};
	}

	private String findingLabels(CommTrainerScenario built, List<ScenarioFinding> findings) {
		Set<String> labels = new LinkedHashSet<>();
		for (ScenarioFinding finding : findings) {
			String label = CommTrainerInstructionsController.fieldLabel(getTranslator(), finding.field(), built,
					built.medium());
			labels.add(label == null ? translate("scenario.import.other") : label);
		}
		return String.join(", ", labels);
	}

	/**
	 * @param view The view of the scenario
	 * @param translate The translation of an i18n key
	 * @return The sections of the tab "Scenario" with their fields; the
	 *         voice only where the form shows it
	 */
	static List<ReviewSection> sections(CommTrainerScenarioView view, Function<String, String> translate) {
		List<ReviewSection> sections = new ArrayList<>();
		for (Section section : CommTrainerScenarioFormController.formSections(view)) {
			List<ReviewRow> rows = new ArrayList<>();
			for (Field field : section.fields()) {
				boolean voiceField = ScenarioFields.VOICE.equals(field.key()) || ScenarioFields.VOICE_MOOD.equals(field.key());
				if (voiceField && !view.isVoiceAvailable()) {
					continue;
				}
				ReviewRow row = row(view, field, translate);
				if (row != null) {
					rows.add(row);
				}
			}
			sections.add(new ReviewSection(translate.apply(view.textKey("section." + section.key())), rows));
		}
		return sections;
	}

	private static ReviewRow row(CommTrainerScenarioView view, Field field, Function<String, String> translate) {
		String label = translate.apply(view.textKey("field." + field.key()));
		return switch (field) {
			case TextField text -> text(label, text.value());
			case ListField list -> new ReviewRow(label, null, null,
					list.entries().stream().map(Entry::text).map(CommTrainerCreateReviewController::escape).toList());
			case ChoiceField choice -> text(label, choice.options().stream()
					.filter(Option::selected)
					.map(option -> option.i18nKey() == null ? option.text() : translate.apply(option.i18nKey()))
					// an empty scenario has a selected option without a text
					.map(text -> text == null ? "" : text)
					.findFirst().orElse(""));
			case ValueField value -> text(label, StringHelper.containsNonWhitespace(value.code())
					? translate.apply(value.i18nKey()) + " (" + value.code() + ")" : translate.apply(value.i18nKey()));
			case RubricField rubric -> text(label, rubric.criteria() == null ? ""
					: String.join(", ", rubric.criteria().stream().map(Criterion::name).toList()));
		};
	}

	/**
	 * @param label The label
	 * @param value A plain text of the scenario
	 * @return The row with the escaped text, and the escaped beginning of a long text
	 */
	static ReviewRow text(String label, String value) {
		String plain = value == null ? "" : value.strip();
		String preview = plain.length() > MAX_PREVIEW_LENGTH
				? escape(CommTrainerCreateExampleController.shorten(plain, MAX_PREVIEW_LENGTH)) : null;
		return new ReviewRow(label, escape(plain), preview, null);
	}

	private static String escape(String text) {
		return text == null ? "" : StringHelper.escapeHtml(text).replace("\n", "<br>");
	}

	@Override
	protected boolean validateFormLogic(UserRequest ureq) {
		if (markupError != null) {
			// HTML markup is never stored
			getWindowControl().setError(markupError);
			return false;
		}
		return super.validateFormLogic(ureq) && context.source() != null;
	}

	/**
	 * "Finish": creates the form if the Author chose so, then builds the
	 * scenario with the rubric of the form.
	 */
	@Override
	protected void formOK(UserRequest ureq) {
		Source source = context.source();
		RepositoryEntry form = context.getChosenForm();
		String choice = context.getFormChoice();
		if (ScenarioCreateContext.FORM_CREATE.equals(choice)) {
			form = communicationModelForms.createForm(source.model(), source.language(), getIdentity(),
					context.getEvaluationCtrl().formOrganisation(), getLocale());
		} else if (ScenarioCreateContext.FORM_CREATE_CRITERIA.equals(choice)) {
			form = createFormFromCriteria(source.scenario(), source.language());
		}
		if (form == null && choice != null && !ScenarioCreateContext.FORM_LATER.equals(choice)) {
			showError("scenario.create.form.create.error");
			return;
		}

		List<RubricCriterion> rubric = null;
		if (form != null) {
			ScenarioRubric.Reading reading = communicationModelForms.readRubric(form);
			rubric = reading.isUsable() ? reading.criteria() : null;
		}
		Created created = ScenarioCreation.build(source, rubric);
		List<String> refusedFields = context.usesAi() && context.getDraft() != null
				? context.getDraft().refusedFields() : null;
		context.setResult(created, form, refusedFields);
		fireEvent(ureq, StepsEvent.INFORM_FINISHED);
	}

	/**
	 * @return A new form with the criteria of the file or the example,
	 *         <code>null</code> if the criteria fail the checks of a form
	 */
	private RepositoryEntry createFormFromCriteria(CommTrainerScenario scenario, String language) {
		List<Criterion> criteria = scenario == null ? List.of() : scenario.criteria();
		if (criteria == null || criteria.isEmpty() || !CommunicationModelForms.checkCriteria(criteria).isEmpty()) {
			return null;
		}
		String title = StringHelper.containsNonWhitespace(scenario.title())
				? translate("evaluation.form.name", scenario.title())
				: translate("evaluation.form.name.default");
		return communicationModelForms.createForm(getIdentity(), title, criteria,
				context.getEvaluationCtrl().formOrganisation(), language, getLocale());
	}
}
