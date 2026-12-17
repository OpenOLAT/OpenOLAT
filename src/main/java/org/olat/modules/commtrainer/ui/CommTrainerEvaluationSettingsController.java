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
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.form.flexible.FormItem;
import org.olat.core.gui.components.form.flexible.FormItemContainer;
import org.olat.core.gui.components.form.flexible.elements.MultipleSelectionElement;
import org.olat.core.gui.components.form.flexible.elements.TextAreaElement;
import org.olat.core.gui.components.form.flexible.impl.FormBasicController;
import org.olat.core.gui.components.form.flexible.impl.FormLayoutContainer;
import org.olat.core.gui.components.form.flexible.impl.FormSection;
import org.olat.core.gui.components.util.SelectionValues;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.translator.Translator;
import org.olat.core.util.StringHelper;
import org.olat.modules.ModuleConfiguration;
import org.olat.modules.commtrainer.CommTrainerModule;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModels;
import org.olat.modules.commtrainer.manager.InstructionGeneration;
import org.olat.modules.commtrainer.manager.ScenarioDefaults;
import org.olat.modules.commtrainer.manager.ScenarioFields;
import org.olat.modules.commtrainer.manager.ScenarioFinding;
import org.olat.modules.commtrainer.manager.ScenarioResolver;
import org.olat.modules.commtrainer.manager.ScenarioValidator;
import org.olat.modules.commtrainer.manager.InstructionGeneration.Result;
import org.olat.modules.commtrainer.manager.ScenarioResolver.ResolvedScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.RubricScale;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Debriefing;
import org.olat.modules.commtrainer.model.CommTrainerScenario.FacilitatorBriefing;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.Field;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.RubricField;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.Section;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.TextField;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The section "Evaluation and feedback" of the scenario in the tab
 * "Evaluation" of the course editor, below the form selection: the rubric of
 * the form read-only, the description and the focus of each criterion, and
 * the guiding question of the summary ({@link ScenarioFields#isEvaluationField(String)}).
 * The edit controller shows it only for a stored scenario with a usable form.
 * <p>
 * The section is a collapsible {@link FormSection}, collapsed when the
 * controller starts, with its own "Save". "Save" starts from the stored
 * scenario and replaces only the fields of this section
 * ({@link #withEvaluationSettings(CommTrainerScenario, Map, String)}): the
 * tab "Scenario" writes the other fields of the same scenario. As in the tab
 * "Scenario", the hard checks of the fields of this section block the save
 * ({@link ScenarioValidator#checkLimits(CommTrainerScenario, java.util.Collection)}),
 * the store generates the instructions
 * ({@link ScenarioResolver#store(ModuleConfiguration, CommTrainerScenario)}),
 * a finding of the content is marked at its field and expands the section.
 * The findings of the stored scenario are marked also when the section
 * starts, after a reload and after "Regenerate" ({@link #showFindings()}).
 * The save fires {@link Event#CHANGED_EVENT}.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerEvaluationSettingsController extends FormBasicController {

	static final String CRITERION_DESCRIPTION_HELP = "field.criterion.description.help";
	static final String CRITERION_FOCUS_HELP = "field.criterion.focus.help";
	private static final String FOCUS_ON = "on";
	static final String BLOCK_SUMMARY = "summary";
	static final String BLOCK_PERSON_VIEW = "view";
	static final String BLOCK_NEXT_TASK = "task";

	/**
	 * The settings of one criterion in this section.
	 *
	 * @param description The description of the criterion
	 * @param focus true for a focus criterion
	 */
	public record CriterionSetting(String description, boolean focus) {
		//
	}

	/** The elements of one criterion, by the id of the criterion */
	private record CriterionEls(String id, TextAreaElement descriptionEl, MultipleSelectionElement focusEl) {
		//
	}

	private final ModuleConfiguration config;
	/** The stored scenario that the section shows */
	private CommTrainerScenario scenario;
	private CommTrainerScenarioView view;
	private FormSection sectionEl;
	private TextAreaElement summaryQuestionEl;
	private MultipleSelectionElement blocksEl;
	private final List<CriterionEls> criterionEls = new ArrayList<>();
	/** The elements by field key of {@link ScenarioFields}, for the findings, in the order of the form */
	private final Map<String, FormItem> fieldEls = new LinkedHashMap<>();
	/** The state of the section across a rebuild: collapsed at the start */
	private boolean collapsed = true;

	@Autowired
	private CommTrainerModule trainerModule;
	@Autowired
	private CommunicationModels communicationModels;

	/**
	 * @param config The module configuration of a course element with a
	 *        stored scenario, written by "Save"
	 */
	public CommTrainerEvaluationSettingsController(UserRequest ureq, WindowControl wControl, ModuleConfiguration config) {
		super(ureq, wControl, LAYOUT_BAREBONE);
		this.config = config;
		this.scenario = storedScenario();
		initForm(ureq);
		showFindings();
	}

	/**
	 * @return The stored scenario with all its blocks, <code>null</code>
	 *         without a readable one
	 */
	private CommTrainerScenario storedScenario() {
		ResolvedScenario resolved = ScenarioResolver.resolve(config);
		return resolved.isAvailable() ? ScenarioDefaults.complete(resolved.scenario(), null) : null;
	}

	@Override
	protected void initForm(FormItemContainer formLayout, Controller listener, UserRequest ureq) {
		criterionEls.clear();
		fieldEls.clear();
		summaryQuestionEl = null;
		blocksEl = null;
		sectionEl = null;
		if (scenario == null) {
			return;
		}

		view = CommTrainerScenarioView.of(scenario, communicationModels.getModel(scenario.modelKey()),
				trainerModule.getLanguages(), false, getLocale());
		Section section = view.getSections().stream()
				.filter(s -> CommTrainerScenarioView.SECTION_EVALUATION.equals(s.key()))
				.findFirst().orElse(null);
		if (section == null) {
			return;
		}

		sectionEl = uifactory.addFormSection("sec_evaluation", translate(view.textKey("section.evaluation")), formLayout,
				FormSection.Level.TITLE);
		sectionEl.setCollapsible(true);
		sectionEl.setCollapsed(collapsed);
		sectionEl.setElementCssClass("o_sel_commtrainer_section_evaluation");

		FormLayoutContainer cont = addSectionLayout("sec_evaluation_0", sectionEl);
		cont.setFormInfo(translate(view.textKey("section.evaluation.hint")));
		int part = 0;
		for (Field field : section.fields()) {
			if (field instanceof RubricField rubric) {
				initRubric(rubric);
				// the fields after the table go into a new container without title
				part++;
				cont = addSectionLayout("sec_evaluation_" + part, sectionEl);
			} else if (field instanceof TextField text && ScenarioFields.SUMMARY_QUESTION.equals(text.key())) {
				initSummaryQuestion(cont, text);
			}
		}
		initBlocks(cont);

		FormLayoutContainer saveCont = addSectionLayout("sec_evaluation_save", sectionEl);
		FormLayoutContainer buttonsCont = uifactory.addButtonsFormLayout("buttons", null, saveCont);
		uifactory.addFormSubmitButton("save", buttonsCont);
	}

	/**
	 * A layout of the fields in the section: over the full width of the
	 * section, the section itself renders no label column.
	 */
	private FormLayoutContainer addSectionLayout(String name, FormSection section) {
		FormLayoutContainer cont = uifactory.addDefaultFormLayout(name, null, section);
		cont.setFormLayout("nolayout");
		return cont;
	}

	/**
	 * The rubrics are a read-only table over the full width of the section:
	 * name, scale, weight and step texts come from the form
	 * ({@link #rubricRows(List, Translator)}). Below, each criterion has its
	 * description and its focus.
	 */
	private void initRubric(RubricField field) {
		List<Criterion> criteria = field.criteria() == null ? List.of() : field.criteria();
		String page = velocity_root + "/comm_trainer_rubric.html";
		FormLayoutContainer rubricCont = uifactory.addCustomFormLayout("f_" + field.key(), null, page, sectionEl);
		rubricCont.setFormLayout("nolayout");
		rubricCont.contextPut("rows", rubricRows(criteria, getTranslator()));
		rubricCont.contextPut("visibilityKey", view.visibilityKey(field.visibility()));

		FormLayoutContainer settingsCont = addSectionLayout("f_" + field.key() + "_settings", sectionEl);
		for (int i = 0; i < criteria.size(); i++) {
			Criterion criterion = criteria.get(i);
			if (criterion == null || criterion.id() == null) {
				// the check of the scenario reports it, the criterion has no settings here
				continue;
			}
			String description = criterion.description() == null ? "" : criterion.description();
			TextAreaElement descriptionEl = addTextArea("f_criterion_" + i, null,
					ScenarioFields.MAX_CRITERION_DESCRIPTION_LENGTH, description, settingsCont);
			descriptionEl.setLabel("field.criterion.description", new String[] { StringHelper.escapeHtml(criterion.name()) });
			descriptionEl.setMandatory(true);
			descriptionEl.setElementCssClass("o_sel_commtrainer_criterion_description");
			descriptionEl.setHelpTextKey(CRITERION_DESCRIPTION_HELP, null);
			fieldEls.put(ScenarioFields.criterionDescription(i), descriptionEl);

			// the label carries the help: a single check box without text, named by the label
			MultipleSelectionElement focusEl = uifactory.addCheckboxesHorizontal("f_criterion_focus_" + i, "rubric.focus",
					settingsCont, new String[] { FOCUS_ON }, new String[] { null });
			focusEl.setHelpTextKey(CRITERION_FOCUS_HELP, null);
			focusEl.select(FOCUS_ON, criterion.focus());
			criterionEls.add(new CriterionEls(criterion.id(), descriptionEl, focusEl));
		}
	}

	/**
	 * One row of the table of the rubrics: a heading row of a rubric, or a
	 * criterion. Plain texts, the template escapes them.
	 *
	 * @param heading The name of the rubric for a heading row, else <code>null</code>
	 * @param name The name of the criterion, the start label of the row
	 * @param endLabel The end label of the row, an empty string without one
	 * @param scale The scale and the weight of the criterion
	 * @param steps The step texts with their values, empty without texts
	 */
	public record RubricRow(String heading, String name, String endLabel, String scale, List<String> steps) {

		public boolean isHeading() {
			return heading != null;
		}
	}

	/**
	 * @param criteria The criteria of the scenario in their order
	 * @return The rows of the table: with more than one rubric each rubric
	 *         starts with a heading row
	 */
	static List<RubricRow> rubricRows(List<Criterion> criteria, Translator translator) {
		long rubrics = criteria.stream().filter(c -> c != null).map(Criterion::rubricId).distinct().count();
		List<RubricRow> rows = new ArrayList<>(criteria.size() + 4);
		String rubricId = null;
		int rubricNumber = 0;
		for (Criterion criterion : criteria) {
			if (criterion == null) {
				continue;
			}
			if (rubrics > 1 && (rubricNumber == 0 || !Objects.equals(rubricId, criterion.rubricId()))) {
				rubricId = criterion.rubricId();
				rubricNumber++;
				String heading = StringHelper.containsNonWhitespace(criterion.rubricName())
						? translator.translate("rubric.group", Integer.toString(rubricNumber), criterion.rubricName().strip())
						: translator.translate("rubric.group.unnamed", Integer.toString(rubricNumber));
				rows.add(new RubricRow(heading, null, null, null, List.of()));
			}
			RubricScale scale = criterion.scaleOrDefault();
			String scaleText = scale.isContinuous()
					? translator.translate("rubric.scale.continuous", RubricScale.format(scale.min()), RubricScale.format(scale.max()))
					: translator.translate("rubric.scale.discrete", Integer.toString(scale.steps()),
							RubricScale.format(scale.min()), RubricScale.format(scale.max()));
			if (criterion.weightOrDefault() != 1) {
				scaleText = scaleText + ", " + translator.translate("rubric.weight", Integer.toString(criterion.weightOrDefault()));
			}
			List<String> steps = new ArrayList<>();
			if (criterion.hasLevelTexts()) {
				for (int level = 0; level < criterion.getNumberOfLevels(); level++) {
					String text = criterion.levelText(level);
					Double value = scale.value(level);
					if (text != null && value != null) {
						steps.add(RubricScale.format(value.doubleValue()) + ": " + text);
					}
				}
			}
			rows.add(new RubricRow(null, criterion.name() == null ? "" : criterion.name(),
					criterion.endLabel() == null ? "" : criterion.endLabel(), scaleText, steps));
		}
		return List.copyOf(rows);
	}

	private void initSummaryQuestion(FormLayoutContainer cont, TextField field) {
		String value = field.value() == null ? "" : field.value();
		summaryQuestionEl = addTextArea("f_" + field.key(), view.textKey("field." + field.key()),
				ScenarioFields.maxLength(ScenarioFields.SUMMARY_QUESTION), value, cont);
		summaryQuestionEl.setMandatory(true);
		summaryQuestionEl.setElementCssClass("o_sel_commtrainer_summary_question");
		String visibilityKey = view.visibilityKey(field.visibility());
		if (visibilityKey != null) {
			summaryQuestionEl.setExampleKey(visibilityKey, null);
		}
		String helpKey = CommTrainerScenarioFormController.helpKey(view, field,
				key -> getTranslator().translate(key, null, 0, true) != null);
		if (helpKey != null) {
			summaryQuestionEl.setHelpTextKey(helpKey, null);
		}
		fieldEls.put(ScenarioFields.SUMMARY_QUESTION, summaryQuestionEl);
	}

	/**
	 * The fixed texts of the debriefing besides the criteria: the summary,
	 * how it came across to the Simulated person and the task for the next
	 * conversation. All three are on by default.
	 */
	private void initBlocks(FormLayoutContainer cont) {
		SelectionValues blocksSV = new SelectionValues();
		blocksSV.add(SelectionValues.entry(BLOCK_SUMMARY, translate("evaluation.block.summary")));
		blocksSV.add(SelectionValues.entry(BLOCK_PERSON_VIEW, translate("evaluation.block.view")));
		blocksSV.add(SelectionValues.entry(BLOCK_NEXT_TASK, translate(view.textKey("evaluation.block.task"))));
		blocksEl = uifactory.addCheckboxesVertical("f_debriefing", "evaluation.blocks", cont, blocksSV.keys(),
				blocksSV.values(), 1);
		blocksEl.setElementCssClass("o_sel_commtrainer_debriefing");
		Debriefing debriefing = scenario.facilitatorBriefing() == null ? Debriefing.ALL
				: scenario.facilitatorBriefing().debriefingOrDefault();
		blocksEl.select(BLOCK_SUMMARY, debriefing.summary());
		blocksEl.select(BLOCK_PERSON_VIEW, debriefing.simulatedPersonView());
		blocksEl.select(BLOCK_NEXT_TASK, debriefing.nextTask());
	}

	private TextAreaElement addTextArea(String name, String label, int maxLength, String value, FormItemContainer cont) {
		return uifactory.addTextAreaElement(name, label, maxLength, CommTrainerScenarioFormController.textAreaRows(value),
				-1, false, false, value, cont);
	}

	/**
	 * Shows the stored scenario again, for example after "Update from form"
	 * or after a save in the tab "Scenario", with its findings. The section
	 * keeps its state, a section with a finding is expanded.
	 */
	public void reload(UserRequest ureq) {
		if (sectionEl != null) {
			collapsed = sectionEl.isCollapsed();
		}
		scenario = storedScenario();
		flc.removeAll();
		initForm(flc, this, ureq);
		showFindings();
	}

	/**
	 * Marks the findings of the instructions of the stored scenario at the
	 * fields of this section, for example after "Regenerate". A section with
	 * a marked field is expanded, the first marked field gets the focus.
	 */
	public void showFindings() {
		markFindings(ownFindings(InstructionGeneration.status(config).findings()), false);
		showErrors();
	}

	/**
	 * Expands the section and puts the focus on the field.
	 *
	 * @param field A field key of {@link ScenarioFields}
	 */
	public void focusField(String field) {
		if (sectionEl == null) {
			return;
		}
		sectionEl.setCollapsed(false);
		FormItem el = fieldEls.get(field);
		if (el != null && el.isVisible()) {
			el.setFocus(true);
		}
	}

	@Override
	protected boolean validateFormLogic(UserRequest ureq) {
		boolean allOk = super.validateFormLogic(ureq);
		for (FormItem el : fieldEls.values()) {
			el.clearError();
		}
		CommTrainerScenario stored = storedScenario();
		if (stored == null) {
			// formOK shows the error
			return allOk;
		}
		// only the hard checks of the fields of this section block the save
		List<ScenarioFinding> findings = ownFindings(ScenarioValidator.checkLimits(apply(stored),
				CommTrainerScenarioFormController.allowedLanguages(trainerModule.getLanguages(), stored)));
		markFindings(findings, true);
		showErrors();
		return allOk && findings.isEmpty();
	}

	/**
	 * Stores the settings of this section into the stored scenario and
	 * generates the instructions. The findings of a failed generation in this
	 * section are marked at their fields after the rebuild.
	 */
	@Override
	protected void formOK(UserRequest ureq) {
		CommTrainerScenario stored = storedScenario();
		if (stored == null) {
			showError("config.scenario.error");
			return;
		}
		Result result = ScenarioResolver.store(config, apply(stored));
		reload(ureq);
		markFindings(ownFindings(result.findings()), false);
		showErrors();
		if (result.isGenerated()) {
			showInfo("save.instructions.generated");
		} else {
			showWarning("save.instructions.failed");
		}
		fireEvent(ureq, Event.CHANGED_EVENT);
	}

	/**
	 * @param stored The stored scenario
	 * @return The stored scenario with the values of the elements of this
	 *         section
	 */
	private CommTrainerScenario apply(CommTrainerScenario stored) {
		Map<String, CriterionSetting> settings = new HashMap<>();
		for (CriterionEls els : criterionEls) {
			String description = els.descriptionEl().getValue() == null ? "" : els.descriptionEl().getValue().strip();
			settings.put(els.id(), new CriterionSetting(description, els.focusEl().isKeySelected(FOCUS_ON)));
		}
		String summaryQuestion = null;
		if (summaryQuestionEl != null) {
			summaryQuestion = summaryQuestionEl.getValue() == null ? "" : summaryQuestionEl.getValue().strip();
		}
		Debriefing debriefing = null;
		if (blocksEl != null) {
			debriefing = new Debriefing(blocksEl.isKeySelected(BLOCK_SUMMARY), blocksEl.isKeySelected(BLOCK_PERSON_VIEW),
					blocksEl.isKeySelected(BLOCK_NEXT_TASK));
		}
		return withEvaluationSettings(stored, settings, summaryQuestion, debriefing);
	}

	/**
	 * The writer of this section: replaces the description and the focus of
	 * the criteria with the same id, the guiding question of the summary and
	 * the blocks of the debriefing. All other fields stay as in the base.
	 *
	 * @param base The scenario to change, normally the stored scenario
	 * @param settings The settings by id of the criterion
	 * @param summaryQuestion The guiding question, <code>null</code> to keep it
	 * @param debriefing The blocks of the debriefing, <code>null</code> to keep them
	 * @return The changed scenario
	 */
	static CommTrainerScenario withEvaluationSettings(CommTrainerScenario base, Map<String, CriterionSetting> settings,
			String summaryQuestion, Debriefing debriefing) {
		List<Criterion> criteria = base.criteria();
		if (criteria != null) {
			List<Criterion> edited = new ArrayList<>(criteria.size());
			for (Criterion c : criteria) {
				CriterionSetting setting = c == null || c.id() == null ? null : settings.get(c.id());
				if (setting == null) {
					edited.add(c);
				} else {
					edited.add(c.withSettings(setting.description(), setting.focus()));
				}
			}
			criteria = edited;
		}
		String question = summaryQuestion;
		if (question == null && base.facilitatorBriefing() != null) {
			question = base.facilitatorBriefing().summaryQuestion();
		}
		Debriefing blocks = debriefing;
		if (blocks == null && base.facilitatorBriefing() != null) {
			blocks = base.facilitatorBriefing().debriefing();
		}
		return withEvaluation(base, criteria, question, blocks);
	}

	/**
	 * The writer of the tab "Scenario": the criteria, the guiding question of
	 * the summary and the blocks of the debriefing come from the stored
	 * scenario, all other fields from the scenario of the form.
	 *
	 * @param formScenario The scenario of the form of the tab "Scenario"
	 * @param stored The stored scenario, <code>null</code> without one
	 * @return The scenario to store
	 */
	static CommTrainerScenario withStoredEvaluation(CommTrainerScenario formScenario, CommTrainerScenario stored) {
		if (stored == null) {
			return formScenario;
		}
		FacilitatorBriefing b = stored.facilitatorBriefing();
		return withEvaluation(formScenario, stored.criteria(), b == null ? null : b.summaryQuestion(),
				b == null ? null : b.debriefing());
	}

	private static CommTrainerScenario withEvaluation(CommTrainerScenario s, List<Criterion> criteria, String summaryQuestion,
			Debriefing debriefing) {
		FacilitatorBriefing b = s.facilitatorBriefing();
		FacilitatorBriefing briefing = b == null
				? new FacilitatorBriefing(List.of(), List.of(), null, null, summaryQuestion, debriefing)
				: new FacilitatorBriefing(b.observationFocus(), b.abortCriteria(), b.stuckSignal(), b.deviationExamples(),
						summaryQuestion, debriefing);
		return new CommTrainerScenario(s.modelKey(), s.language(), s.title(), s.communicationModel(), s.setting(),
				s.learnerBriefing(), s.conversationGoal(), s.successConditions(), s.simulatedPerson(), briefing, s.frame(),
				criteria, s.medium(), s.email());
	}

	/**
	 * @return The findings of the fields of this section
	 */
	static List<ScenarioFinding> ownFindings(List<ScenarioFinding> findings) {
		return findings.stream().filter(f -> ScenarioFields.isEvaluationField(f.field())).toList();
	}

	/**
	 * Marks each finding at its field: the first finding of a field is the
	 * one to fix first.
	 *
	 * @param showOthers true to show a finding without a shown field, for
	 *        example of the criteria of the form, as an error message
	 */
	private void markFindings(List<ScenarioFinding> findings, boolean showOthers) {
		Set<String> marked = new HashSet<>();
		Set<String> shown = new HashSet<>();
		for (ScenarioFinding finding : findings) {
			FormItem el = finding.field() == null ? null : fieldEls.get(finding.field());
			if (el != null && el.isVisible()) {
				if (marked.add(finding.field())) {
					el.setErrorKey(finding.messageKey(), finding.argsArray());
				}
			} else if (showOthers && shown.add(finding.messageKey())) {
				showError(finding.messageKey(), finding.argsArray());
			}
		}
	}

	/**
	 * Expands the section with a field that has an error, also when the
	 * Author collapsed it, and puts the focus on the first field with an error.
	 */
	private void showErrors() {
		if (sectionEl != null) {
			CommTrainerScenarioFormController.showErrors(List.of(sectionEl), fieldEls.values());
		}
	}
}
