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

import java.util.Objects;

import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.form.flexible.FormItemContainer;
import org.olat.core.gui.components.form.flexible.impl.Form;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.control.generic.wizard.StepFormBasicController;
import org.olat.core.gui.control.generic.wizard.StepsEvent;
import org.olat.core.gui.control.generic.wizard.StepsRunContext;
import org.olat.core.util.StringHelper;
import org.olat.modules.commtrainer.CommTrainerModule;
import org.olat.modules.commtrainer.manager.ScenarioAiHelp.FileInput;
import org.olat.modules.commtrainer.manager.ScenarioAiHelp.Request;
import org.olat.modules.commtrainer.manager.ScenarioCreation.Source;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioAiController.Settings;
import org.olat.modules.commtrainer.ui.ScenarioAiGuide.Input;
import org.olat.modules.commtrainer.ui.ScenarioCreateContext.ImportCheck;
import org.olat.modules.commtrainer.ui.ScenarioCreateContext.ImportChoice;
import org.olat.modules.commtrainer.ui.ScenarioCreateContext.StepId;
import org.olat.modules.commtrainer.ui.ScenarioCreateContext.Way;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The step "Scenario" of the wizard "Create scenario": the guide of the AI
 * help ({@link CommTrainerScenarioAiController}) with the description or
 * the imported file, the questions, the proposals and "Change". The guide
 * lives in the context: "Back" and "Next" keep its list. A changed model,
 * language or medium sends the guide back to its input.
 * <p>
 * "Next" of the wizard is enabled only when the guide is complete (the AI
 * is done, the cap of the questions is reached or the Author chose "Create
 * now") and no call runs. "Next" then lets the AI write the scenario with
 * the pulse animation; the result goes into the context and the wizard goes
 * on. A failure keeps the Author here with the message; "Next" tries again.
 * An unchanged list uses the scenario of the AI again.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerCreateScenarioController extends StepFormBasicController {

	private CommTrainerScenarioAiController aiCtrl;

	private final ScenarioCreateContext context;
	/** The state of "Next" of the wizard at the last change */
	private boolean nextEnabled;
	private boolean backEnabled = true;

	@Autowired
	private CommTrainerModule trainerModule;

	public CommTrainerCreateScenarioController(UserRequest ureq, WindowControl wControl, Form rootForm,
			StepsRunContext runContext) {
		super(ureq, wControl, rootForm, runContext, LAYOUT_VERTICAL, null);
		context = (ScenarioCreateContext)getFromRunContext(ScenarioCreateContext.KEY);
		initForm(ureq);
		doStart(ureq);
		updateContext();
		nextEnabled = isNextEnabled();
		backEnabled = !context.isAiRunning();
	}

	@Override
	protected void initForm(FormItemContainer formLayout, Controller listener, UserRequest ureq) {
		setFormTitle(StepId.SCENARIO.i18nKey());
		ScenarioAiGuide guide = context.getGuide();
		Settings current = currentSettings();
		if (context.getWay() == Way.AI && guide.input() != null) {
			if (guide.input().file() != null) {
				// the guide of an earlier import
				guide.reset();
			} else if (!sameSettings(guide.input(), current)) {
				// another model, language or medium: the guide starts again at its input
				guide.toInput();
			}
		}
		aiCtrl = new CommTrainerScenarioAiController(ureq, getWindowControl(), mainForm, guide,
				context.getGuideSettings(), this::currentSettings, context.getCourseEntry(), context.getNodeIdent());
		listenTo(aiCtrl);
		formLayout.add("ai_guide", aiCtrl.getInitialFormItem());
		formLayout.add("ai_create", aiCtrl.getCreateItem());
	}

	/**
	 * An imported file starts the guide at its list: the same file goes on
	 * with its questions, another one asks the AI for the first step.
	 */
	private void doStart(UserRequest ureq) {
		if (context.getWay() != Way.IMPORT) {
			return;
		}
		Settings settings = currentSettings();
		FileInput file = fileInput();
		if (settings != null && file != null) {
			aiCtrl.doStartFromFile(ureq, settings, file);
		}
	}

	/**
	 * @return The model, the language and the medium of the guide: of the
	 *         step "Model, language, medium", or of the imported file
	 */
	private Settings currentSettings() {
		if (context.getWay() == Way.IMPORT && context.getImportChoice() == ImportChoice.COMPLETE_AI) {
			ImportCheck check = importCheck();
			if (check == null) {
				return null;
			}
			String modelName = null;
			if (context.getFileModel().isCustom()) {
				modelName = StringHelper.containsNonWhitespace(check.built().communicationModel())
						? check.built().communicationModel().strip() : context.getFileModelName();
			}
			return new Settings(context.getFileModel(), modelName, check.built().language(), check.built().medium());
		}
		return context.getSettings();
	}

	private ImportCheck importCheck() {
		if (context.getFileScenario() == null || context.getFileModel() == null || context.getFileLanguage() == null) {
			return null;
		}
		return ScenarioCreateContext.importCheck(new Source(context.getFileScenario(), context.getFileModel(),
				context.getFileLanguage(), null), trainerModule.getMaxLearnerTurns(), trainerModule.getLanguages());
	}

	/**
	 * @return The known and the missing fields of the file, or its text;
	 *         <code>null</code> without a usable file
	 */
	private FileInput fileInput() {
		if (context.getImportChoice() == ImportChoice.TEXT_AI) {
			return context.getFileText() == null ? null : FileInput.ofText(context.getFileText());
		}
		ImportCheck check = importCheck();
		return check == null || check.missing().isEmpty() ? null
				: FileInput.ofFields(check.built(), check.known(), check.missing());
	}

	private static boolean sameSettings(Input input, Settings settings) {
		return settings != null && input.modelKey().equals(settings.model().getKey())
				&& Objects.equals(input.modelName(), settings.modelName())
				&& input.language().equals(settings.language()) && input.medium() == settings.medium();
	}

	private boolean isNextEnabled() {
		return context.getGuide().isComplete() && !aiCtrl.isRunning();
	}

	private void updateContext() {
		context.setAiRunning(aiCtrl.isRunning());
		if (aiCtrl.getSettings() != null) {
			context.setGuideSettings(aiCtrl.getSettings());
		}
	}

	@Override
	protected void event(UserRequest ureq, Controller source, Event event) {
		if (source == aiCtrl) {
			updateContext();
			if (event == Event.DONE_EVENT) {
				context.setDraft(aiCtrl.getDraft(), aiCtrl.getDraftRequest());
				fireEvent(ureq, StepsEvent.STEPS_CHANGED);
				fireEvent(ureq, StepsEvent.ACTIVATE_NEXT);
			} else if (event == Event.CHANGED_EVENT) {
				// the buttons of the wizard follow the guide
				boolean next = isNextEnabled();
				boolean back = !aiCtrl.isRunning();
				if (next != nextEnabled || back != backEnabled) {
					nextEnabled = next;
					backEnabled = back;
					fireEvent(ureq, StepsEvent.STEPS_CHANGED);
				}
			}
		}
		super.event(ureq, source, event);
	}

	@Override
	protected boolean validateFormLogic(UserRequest ureq) {
		return super.validateFormLogic(ureq) && !aiCtrl.isRunning() && context.getGuide().isComplete();
	}

	/**
	 * "Next": the scenario of the AI for the current list, written again
	 * only when the list changed.
	 */
	@Override
	protected void formOK(UserRequest ureq) {
		Request request = aiCtrl.getRequest();
		if (context.getDraft() != null && request != null && request.equals(context.getDraftRequest())) {
			fireEvent(ureq, StepsEvent.ACTIVATE_NEXT);
		} else {
			context.setDraft(null, null);
			aiCtrl.doStartCreate(ureq);
		}
	}
}
