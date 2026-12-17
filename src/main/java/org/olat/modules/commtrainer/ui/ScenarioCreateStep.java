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

import java.util.EnumMap;
import java.util.Map;

import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.form.flexible.impl.Form;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.control.generic.wizard.BasicStep;
import org.olat.core.gui.control.generic.wizard.PrevNextFinishConfig;
import org.olat.core.gui.control.generic.wizard.Step;
import org.olat.core.gui.control.generic.wizard.StepFormController;
import org.olat.core.gui.control.generic.wizard.StepsRunContext;
import org.olat.modules.commtrainer.ui.ScenarioCreateContext.StepId;

/**
 * A step of the wizard "Create scenario". The steps after the start depend
 * on the choices: {@link #nextStep()} asks the context
 * ({@link ScenarioCreateContext#next(StepId)}), and a step controller fires
 * <code>StepsEvent.STEPS_CHANGED</code> when a choice changes the order, as
 * the wizard "Copy course" does.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class ScenarioCreateStep extends BasicStep {

	private final StepId id;
	private final ScenarioCreateContext context;
	private final Map<StepId, ScenarioCreateStep> steps;

	private ScenarioCreateStep(UserRequest ureq, StepId id, ScenarioCreateContext context,
			Map<StepId, ScenarioCreateStep> steps) {
		super(ureq);
		this.id = id;
		this.context = context;
		this.steps = steps;
		setI18nTitleAndDescr(id.i18nKey(), null);
	}

	/**
	 * @return The step "Start" of a new wizard, with all steps behind it
	 */
	public static Step start(UserRequest ureq, ScenarioCreateContext context) {
		Map<StepId, ScenarioCreateStep> steps = new EnumMap<>(StepId.class);
		for (StepId stepId : StepId.values()) {
			steps.put(stepId, new ScenarioCreateStep(ureq, stepId, context, steps));
		}
		return steps.get(StepId.START);
	}

	public StepId getId() {
		return id;
	}

	@Override
	public Step nextStep() {
		StepId next = context.next(id);
		return next == null ? Step.NOSTEP : steps.get(next);
	}

	/**
	 * The step "Scenario" goes on only with a complete guide and without a
	 * running call; the review finishes.
	 */
	@Override
	public PrevNextFinishConfig getInitialPrevNextFinishConfig() {
		return buttons(id, context);
	}

	/**
	 * @param id A step
	 * @param context The context of the wizard
	 * @return The buttons of the wizard that the step enables
	 */
	static PrevNextFinishConfig buttons(StepId id, ScenarioCreateContext context) {
		return switch (id) {
			case START -> PrevNextFinishConfig.NEXT;
			case REVIEW -> PrevNextFinishConfig.BACK_FINISH;
			case SCENARIO -> new PrevNextFinishConfig(!context.isAiRunning(),
					context.getGuide().isComplete() && !context.isAiRunning(), false);
			default -> PrevNextFinishConfig.BACK_NEXT;
		};
	}

	@Override
	public StepFormController getStepController(UserRequest ureq, WindowControl wControl, StepsRunContext runContext,
			Form form) {
		prepare(form, runContext, context);
		return switch (id) {
			case START -> new CommTrainerCreateStartController(ureq, wControl, form, runContext);
			case FILE -> new CommTrainerCreateFileController(ureq, wControl, form, runContext);
			case EXAMPLE -> new CommTrainerCreateExampleController(ureq, wControl, form, runContext);
			case SETTINGS -> new CommTrainerCreateSettingsController(ureq, wControl, form, runContext);
			case SCENARIO -> new CommTrainerCreateScenarioController(ureq, wControl, form, runContext);
			case FORM -> new CommTrainerCreateFormController(ureq, wControl, form, runContext);
			case REVIEW -> new CommTrainerCreateReviewController(ureq, wControl, form, runContext);
		};
	}

	/**
	 * Before each step: the context in the run context, and the form of the
	 * wizard as multipart. The form tag renders once with the first step,
	 * but the file of the import is in a later step: without multipart from
	 * the start the upload never reaches the server. The wizard "Bulk
	 * assessment" does the same.
	 */
	static void prepare(Form form, StepsRunContext runContext, ScenarioCreateContext context) {
		form.setMultipartEnabled(true);
		runContext.put(ScenarioCreateContext.KEY, context);
	}
}
