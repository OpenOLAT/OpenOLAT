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

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.form.flexible.FormItemContainer;
import org.olat.core.gui.components.form.flexible.elements.SingleSelection;
import org.olat.core.gui.components.util.SelectionValues;
import org.olat.core.gui.components.util.SelectionValues.SelectionValue;
import org.olat.core.gui.components.form.flexible.impl.Form;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.control.generic.wizard.StepFormBasicController;
import org.olat.core.gui.control.generic.wizard.StepsEvent;
import org.olat.core.gui.control.generic.wizard.StepsRunContext;
import org.olat.core.util.StringHelper;
import org.olat.modules.commtrainer.CommTrainerModule;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModel;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModels;
import org.olat.modules.commtrainer.manager.ScenarioExamples;
import org.olat.modules.commtrainer.manager.ScenarioExamples.ExampleDescriptor;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.ui.ScenarioCreateContext.StepId;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The step "Example" of the wizard "Create scenario": the usable examples
 * whose model is enabled and whose language is a language of the scenarios,
 * as cards next to each other that wrap in reading order. Each card has the
 * title, the model, the language, the medium and the goal of the
 * conversation, shortened. The texts are content of the administrator:
 * plain text.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerCreateExampleController extends StepFormBasicController {

	/** The most characters of the goal on a card */
	static final int MAX_GOAL_LENGTH = 160;

	private SingleSelection exampleEl;

	private final ScenarioCreateContext context;
	/** The scenarios of the examples by file name */
	private final Map<String, CommTrainerScenario> scenarios = new HashMap<>();

	@Autowired
	private CommTrainerModule trainerModule;
	@Autowired
	private ScenarioExamples scenarioExamples;
	@Autowired
	private CommunicationModels communicationModels;

	public CommTrainerCreateExampleController(UserRequest ureq, WindowControl wControl, Form rootForm,
			StepsRunContext runContext) {
		super(ureq, wControl, rootForm, runContext, LAYOUT_VERTICAL, null);
		context = (ScenarioCreateContext)getFromRunContext(ScenarioCreateContext.KEY);
		initForm(ureq);
	}

	@Override
	protected void initForm(FormItemContainer formLayout, Controller listener, UserRequest ureq) {
		setFormTitle(StepId.EXAMPLE.i18nKey());

		List<String> modelKeys = communicationModels.getEnabledModelKeys();
		List<String> languages = trainerModule.getLanguages();
		SelectionValues exampleSV = new SelectionValues();
		for (ExampleDescriptor example : scenarioExamples.list()) {
			if (!example.usable() || !modelKeys.contains(example.modelKey()) || !languages.contains(example.language())) {
				continue;
			}
			Optional<CommTrainerScenario> loaded = scenarioExamples.load(example.fileName());
			if (loaded.isEmpty()) {
				continue;
			}
			scenarios.put(example.fileName(), loaded.get());
			CommunicationModel model = communicationModels.getModel(example.modelKey());
			String description = translate("scenario.create.example.info", model.getName(getLocale()),
					CommTrainerScenarioView.languageName(example.language(), getLocale()), mediumName(example.medium()))
					+ ". " + shorten(loaded.get().conversationGoal(), MAX_GOAL_LENGTH);
			exampleSV.add(new SelectionValue(example.fileName(), example.title(), description));
		}

		if (exampleSV.isEmpty()) {
			setFormWarning("scenario.create.example.none");
			return;
		}
		exampleEl = uifactory.addCardSingleSelectHorizontal("example", "scenario.create.example", formLayout, exampleSV);
		exampleEl.setElementCssClass("o_sel_commtrainer_create_example");
		exampleEl.setEscapeHtml(true);
		exampleEl.setMandatory(true);
		exampleEl.setFocus(true);
		String selected = context.getExampleFileName();
		if (selected != null && exampleSV.containsKey(selected)) {
			exampleEl.select(selected, true);
		}
	}

	/**
	 * @param text A text, <code>null</code> allowed
	 * @param maxLength The most characters
	 * @return The text, shortened at a word with an ellipsis if it is longer
	 */
	static String shorten(String text, int maxLength) {
		if (!StringHelper.containsNonWhitespace(text)) {
			return "";
		}
		String stripped = text.strip().replaceAll("\\s+", " ");
		if (stripped.length() <= maxLength) {
			return stripped;
		}
		int cut = stripped.lastIndexOf(' ', maxLength - 1);
		return stripped.substring(0, cut > maxLength / 2 ? cut : maxLength - 1) + "…";
	}

	private String mediumName(CommTrainerMedium medium) {
		if (medium == CommTrainerMedium.EMAIL) {
			return translate("channel.email");
		}
		return translate(context.isVoiceAvailable() ? "channel.voice" : "channel.text");
	}

	@Override
	protected boolean validateFormLogic(UserRequest ureq) {
		boolean allOk = super.validateFormLogic(ureq);
		if (exampleEl == null) {
			return false;
		}
		exampleEl.clearError();
		if (!exampleEl.isOneSelected()) {
			exampleEl.setErrorKey("form.legende.mandatory");
			allOk = false;
		}
		return allOk;
	}

	@Override
	protected void formOK(UserRequest ureq) {
		String fileName = exampleEl.getSelectedKey();
		CommTrainerScenario scenario = scenarios.get(fileName);
		CommunicationModel model = scenario == null ? null : communicationModels.getModel(scenario.modelKey());
		if (model == null) {
			exampleEl.setErrorKey("form.legende.mandatory");
			return;
		}
		context.setExample(fileName, scenario, model);
		fireEvent(ureq, StepsEvent.ACTIVATE_NEXT);
	}
}
