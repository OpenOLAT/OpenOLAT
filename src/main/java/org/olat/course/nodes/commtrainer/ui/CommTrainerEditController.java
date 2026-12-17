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
 * frentix GmbH, http://www.frentix.com
 * <p>
 */
package org.olat.course.nodes.commtrainer.ui;

import java.util.List;

import org.apache.logging.log4j.Logger;
import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.Component;
import org.olat.core.gui.components.emptystate.EmptyState;
import org.olat.core.gui.components.emptystate.EmptyStateConfig;
import org.olat.core.gui.components.emptystate.EmptyStateFactory;
import org.olat.core.gui.components.tabbedpane.TabbedPane;
import org.olat.core.gui.components.velocity.VelocityContainer;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.control.generic.tabbable.ActivateableTabbableDefaultController;
import org.olat.core.gui.control.generic.wizard.Step;
import org.olat.core.gui.control.generic.wizard.StepRunnerCallback;
import org.olat.core.gui.control.generic.wizard.StepsMainRunController;
import org.olat.core.gui.control.generic.wizard.StepsRunContext;
import org.olat.core.util.Util;
import org.olat.core.logging.Tracing;
import org.olat.course.editor.NodeEditController;
import org.olat.modules.ModuleConfiguration;
import org.olat.modules.commtrainer.manager.CommTrainerScoring;
import org.olat.modules.commtrainer.manager.CommTrainerVoice;
import org.olat.modules.commtrainer.manager.ScenarioAiHelp;
import org.olat.modules.commtrainer.manager.ScenarioCreation.Created;
import org.olat.modules.commtrainer.manager.ScenarioFields;
import org.olat.modules.commtrainer.manager.ScenarioResolver;
import org.olat.modules.commtrainer.manager.ScenarioResolver.ResolvedScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.ui.CommTrainerEvaluationSettingsController;
import org.olat.modules.commtrainer.ui.CommTrainerInstructionsController;
import org.olat.modules.commtrainer.ui.CommTrainerRunController;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioFormController;
import org.olat.modules.commtrainer.ui.ScenarioCreateContext;
import org.olat.modules.commtrainer.ui.ScenarioCreateStep;
import org.olat.repository.RepositoryEntry;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Course editor of the course element "Communication Trainer", four tabs:
 * <ul>
 * <li>"Scenario": the stored scenario of the course element
 * ({@link ScenarioResolver}) as an editable form
 * ({@link CommTrainerScenarioFormController}). A course element without a
 * scenario, or with a stored scenario that cannot be read, shows an empty
 * state with "Create scenario".</li>
 * <li>"Evaluation": the form with the rubric
 * ({@link CommTrainerEvaluationConfigController}) and, for a stored scenario
 * with a usable form, below it the section "Evaluation and feedback"
 * ({@link CommTrainerEvaluationSettingsController}).</li>
 * <li>"Grading": the score from the rubric, the access of the coaches to
 * the runs and the maximum number of attempts
 * ({@link CommTrainerScoreConfigController}).</li>
 * <li>"AI prompts": the state of the instructions of the AI roles, the
 * findings, "Regenerate" and the instructions
 * ({@link CommTrainerInstructionsController}).</li>
 * </ul>
 * "Create scenario" and "New scenario" of the form open the wizard
 * "Create scenario" ({@link ScenarioCreateStep}); on "Finish" its scenario
 * is stored with
 * {@link ScenarioResolver#store(ModuleConfiguration, CommTrainerScenario)}
 * and its form is selected through the tab "Evaluation"
 * ({@link CommTrainerEvaluationConfigController#selectForm(UserRequest, RepositoryEntry)}),
 * the same path as a selection there.
 * <p>
 * The tab "Scenario" and the section "Evaluation and feedback" write the
 * same stored scenario, each only its own fields; each save starts from the
 * stored scenario. After each store this controller shows the stored state
 * in the other tabs: the section "Evaluation and feedback" and the tab "AI
 * prompts" are updated.
 * <p>
 * The controllers get the module configuration. When one changes the
 * configuration, it fires {@link Event#CHANGED_EVENT}; this controller then
 * fires {@link NodeEditController#NODECONFIG_CHANGED_EVENT}, which saves the
 * course editor tree.
 *
 * Initial date: 2026-11-19<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerEditController extends ActivateableTabbableDefaultController {

	private static final Logger log = Tracing.createLoggerFor(CommTrainerEditController.class);

	public static final String PANE_TAB_CONFIG = "pane.tab.config";
	public static final String PANE_TAB_EVALUATION = "pane.tab.evaluation";
	public static final String PANE_TAB_PROMPTS = "pane.tab.prompts";
	public static final String PANE_TAB_SCORE = "pane.tab.score";
	private static final String[] paneKeys = { PANE_TAB_CONFIG, PANE_TAB_EVALUATION, PANE_TAB_SCORE, PANE_TAB_PROMPTS };

	private TabbedPane tabPane;
	private final VelocityContainer configVC;
	private final VelocityContainer evaluationVC;
	private EmptyState emptyState;
	private CommTrainerScenarioFormController scenarioCtrl;
	private final CommTrainerEvaluationConfigController evaluationCtrl;
	private CommTrainerEvaluationSettingsController evaluationSettingsCtrl;
	private final CommTrainerInstructionsController instructionsCtrl;
	private final CommTrainerScoreConfigController scoreCtrl;
	private StepsMainRunController createWizard;
	private final ModuleConfiguration config;
	private final RepositoryEntry courseEntry;
	private final String nodeIdent;

	@Autowired
	private CommTrainerVoice voice;
	@Autowired
	private ScenarioAiHelp scenarioAiHelp;

	/**
	 * @param config The module configuration of the course element in the
	 *        course editor
	 * @param courseEntry The course
	 * @param nodeIdent The ident of the course element
	 */
	public CommTrainerEditController(UserRequest ureq, WindowControl wControl, ModuleConfiguration config,
			RepositoryEntry courseEntry, String nodeIdent) {
		super(ureq, wControl);
		// the texts of the trainer are in the bundle of the module
		setTranslator(Util.createPackageTranslator(CommTrainerRunController.class, getLocale(), getTranslator()));
		this.config = config;
		this.courseEntry = courseEntry;
		this.nodeIdent = nodeIdent;

		configVC = createVelocityContainer("comm_trainer_edit");
		evaluationCtrl = new CommTrainerEvaluationConfigController(ureq, wControl, config, courseEntry);
		listenTo(evaluationCtrl);
		evaluationVC = createVelocityContainer("comm_trainer_evaluation_tab");
		evaluationVC.put("evaluationConfig", evaluationCtrl.getInitialComponent());
		instructionsCtrl = new CommTrainerInstructionsController(ureq, wControl, config);
		listenTo(instructionsCtrl);
		scoreCtrl = new CommTrainerScoreConfigController(ureq, wControl, config);
		listenTo(scoreCtrl);
		updateScenarioUI(ureq);
		updateEvaluationSettings(ureq);
	}

	/**
	 * Shows the section "Evaluation and feedback" below the form selection
	 * for a stored scenario with a usable form, with the stored values; else
	 * removes it.
	 */
	private void updateEvaluationSettings(UserRequest ureq) {
		boolean show = evaluationCtrl.isFormUsable() && ScenarioResolver.resolve(config).isAvailable();
		if (!show) {
			if (evaluationSettingsCtrl != null) {
				evaluationVC.remove("evaluationSettings");
				removeAsListenerAndDispose(evaluationSettingsCtrl);
				evaluationSettingsCtrl = null;
			}
		} else if (evaluationSettingsCtrl == null) {
			evaluationSettingsCtrl = new CommTrainerEvaluationSettingsController(ureq, getWindowControl(), config);
			listenTo(evaluationSettingsCtrl);
			evaluationVC.put("evaluationSettings", evaluationSettingsCtrl.getInitialComponent());
		} else {
			evaluationSettingsCtrl.reload(ureq);
		}
	}

	/**
	 * Shows the form of the stored scenario, or the empty state without a
	 * readable scenario.
	 */
	private void updateScenarioUI(UserRequest ureq) {
		removeAsListenerAndDispose(scenarioCtrl);
		scenarioCtrl = null;
		configVC.remove("scenarioForm");
		configVC.remove("emptyState");
		emptyState = null;

		ResolvedScenario resolved = ScenarioResolver.resolve(config);
		if (!resolved.isAvailable()) {
			EmptyStateConfig emptyConfig = EmptyStateConfig.builder()
					.withIconCss("o_icon_chats")
					.withMessageTranslated(translate("scenario.empty"))
					.withHintTranslated(translate(resolved.origin() == ScenarioResolver.Origin.UNREADABLE
							? "config.scenario.error" : "scenario.empty.hint"))
					.withPrimaryButton("o_icon_add o_sel_commtrainer_scenario_create", "scenario.create", null)
					.build();
			emptyState = EmptyStateFactory.create("emptyState", configVC, this, emptyConfig);
			return;
		}
		try {
			scenarioCtrl = new CommTrainerScenarioFormController(ureq, getWindowControl(), config, resolved.scenario(),
					voice.isAvailable());
			listenTo(scenarioCtrl);
			configVC.put("scenarioForm", scenarioCtrl.getInitialComponent());
		} catch (RuntimeException e) {
			log.error("Communication Trainer scenario cannot be shown in the course editor", e);
		}
	}

	@Override
	public void addTabs(TabbedPane tabbedPane) {
		tabPane = tabbedPane;
		tabbedPane.addTab(translate(PANE_TAB_CONFIG), "o_sel_commtrainer_configuration", configVC);
		tabbedPane.addTab(translate(PANE_TAB_EVALUATION), "o_sel_commtrainer_evaluation", evaluationVC);
		tabbedPane.addTab(translate(PANE_TAB_SCORE), "o_sel_commtrainer_score", scoreCtrl.getInitialComponent());
		tabbedPane.addTab(translate(PANE_TAB_PROMPTS), "o_sel_commtrainer_prompts", instructionsCtrl.getInitialComponent());
	}

	@Override
	public String[] getPaneKeys() {
		return paneKeys;
	}

	@Override
	public TabbedPane getTabbedPane() {
		return tabPane;
	}

	@Override
	protected void event(UserRequest ureq, Component source, Event event) {
		if (source == emptyState && event instanceof EmptyState.PrimaryEvent) {
			doOpenCreate(ureq);
		}
	}

	@Override
	protected void event(UserRequest ureq, Controller source, Event event) {
		if (source == scenarioCtrl) {
			if (event == Event.CHANGED_EVENT) {
				// the medium can change the texts of the section "Evaluation and feedback"
				updateEvaluationSettings(ureq);
				instructionsCtrl.update();
				updateScore();
				fireEvent(ureq, NodeEditController.NODECONFIG_CHANGED_EVENT);
			} else if (event == CommTrainerScenarioFormController.NEW_SCENARIO_EVENT) {
				doOpenCreate(ureq);
			}
		} else if (source == evaluationCtrl && event == Event.CHANGED_EVENT) {
			// a new form or a new snapshot of its rubric: a new minimum and maximum of the score
			updateEvaluationSettings(ureq);
			instructionsCtrl.update();
			updateScore();
			fireEvent(ureq, NodeEditController.NODECONFIG_CHANGED_EVENT);
		} else if (source == scoreCtrl && event == Event.CHANGED_EVENT) {
			fireEvent(ureq, NodeEditController.NODECONFIG_CHANGED_EVENT);
		} else if (source == evaluationSettingsCtrl && event == Event.CHANGED_EVENT) {
			instructionsCtrl.update();
			fireEvent(ureq, NodeEditController.NODECONFIG_CHANGED_EVENT);
		} else if (source == instructionsCtrl) {
			if (event instanceof CommTrainerInstructionsController.ShowFieldEvent showEvent) {
				doShowField(ureq, showEvent.getField());
			} else if (event == Event.CHANGED_EVENT) {
				// "Regenerate": the findings of a failed generation are marked at their fields
				doShowFindings();
				fireEvent(ureq, NodeEditController.NODECONFIG_CHANGED_EVENT);
			}
		} else if (source == createWizard) {
			if (event == Event.CANCELLED_EVENT || event == Event.CHANGED_EVENT || event == Event.DONE_EVENT) {
				getWindowControl().pop();
				cleanUp();
			}
		}
		super.event(ureq, source, event);
	}

	/**
	 * Marks the findings of the stored scenario at the fields of both tabs.
	 */
	private void doShowFindings() {
		if (scenarioCtrl != null) {
			scenarioCtrl.showFindings();
		}
		if (evaluationSettingsCtrl != null) {
			evaluationSettingsCtrl.showFindings();
		}
	}

	/**
	 * A new rubric gives a new minimum and maximum of the score, as a new
	 * form in the course element "Task". The scores in the assessment
	 * entries stay until the next run of the person or a correction.
	 */
	private void updateScore() {
		CommTrainerScoring.updateMinMax(config);
		scoreCtrl.reload();
	}

	private void cleanUp() {
		removeAsListenerAndDispose(createWizard);
		createWizard = null;
	}

	/**
	 * Opens the tab of the field of a finding and puts the focus on the
	 * field: the fields of the section "Evaluation and feedback" are in the
	 * tab "Evaluation", all others in the tab "Scenario".
	 *
	 * @param field A field key of {@link ScenarioFields}
	 */
	private void doShowField(UserRequest ureq, String field) {
		if (tabPane == null) {
			return;
		}
		if (ScenarioFields.isEvaluationField(field)) {
			if (evaluationSettingsCtrl != null) {
				evaluationSettingsCtrl.focusField(field);
			}
			tabPane.setSelectedPane(ureq, tabPane.indexOfTab(evaluationVC));
		} else {
			if (scenarioCtrl != null) {
				scenarioCtrl.focusField(field);
			}
			tabPane.setSelectedPane(ureq, tabPane.indexOfTab(configVC));
		}
	}

	private void doOpenCreate(UserRequest ureq) {
		if (guardModalController(createWizard)) {
			return;
		}
		ScenarioCreateContext context = new ScenarioCreateContext(scenarioAiHelp.isAvailable(), voice.isAvailable(),
				evaluationCtrl, courseEntry, nodeIdent);
		// nothing is stored before "Finish"; "Cancel" discards the context
		createWizard = new StepsMainRunController(ureq, getWindowControl(), ScenarioCreateStep.start(ureq, context),
				new FinishCallback(), null, translate("scenario.create"), "o_sel_commtrainer_create_wizard");
		createWizard.getRunContext().put(ScenarioCreateContext.KEY, context);
		listenTo(createWizard);
		getWindowControl().pushAsModalDialog(createWizard.getInitialComponent());
	}

	/**
	 * Stores the new scenario, which generates its instructions, then
	 * selects its form through the tab "Evaluation": the reference and the
	 * snapshot of the rubric, which stores the
	 * scenario again. The form of the scenario shows the result, for a
	 * scenario of the AI help with the note that the AI wrote it; the section
	 * "Evaluation and feedback" shows the new criteria with their findings.
	 *
	 * @param aiRefusedFields The fields that the AI help left empty,
	 *        <code>null</code> if the AI did not write the scenario
	 */
	private void doCreate(UserRequest ureq, Created created, RepositoryEntry form, List<String> aiRefusedFields) {
		ScenarioResolver.store(config, created.scenario());
		if (form != null) {
			evaluationCtrl.selectForm(ureq, form);
		}
		updateScenarioUI(ureq);
		if (scenarioCtrl != null) {
			scenarioCtrl.showCreated(created.ignoredCriteria(), aiRefusedFields);
		}
		// the section "Evaluation and feedback" marks its findings when it starts or reloads
		updateEvaluationSettings(ureq);
		instructionsCtrl.update();
		updateScore();
		fireEvent(ureq, NodeEditController.NODECONFIG_CHANGED_EVENT);
	}

	/**
	 * "Finish" of the wizard: stores the scenario of the context.
	 */
	private class FinishCallback implements StepRunnerCallback {

		@Override
		public Step execute(UserRequest ureq, WindowControl wControl, StepsRunContext runContext) {
			ScenarioCreateContext context = (ScenarioCreateContext)runContext.get(ScenarioCreateContext.KEY);
			Created created = context == null ? null : context.getCreated();
			if (created == null) {
				return StepsMainRunController.DONE_UNCHANGED;
			}
			doCreate(ureq, created, context.getCreatedForm(), context.getAiRefusedFields());
			return StepsMainRunController.DONE_MODIFIED;
		}
	}
}
