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

import java.util.Comparator;

import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.form.flexible.FormItem;
import org.olat.core.gui.components.form.flexible.FormItemContainer;
import org.olat.core.gui.components.form.flexible.elements.SingleSelection;
import org.olat.core.gui.components.form.flexible.elements.TextElement;
import org.olat.core.gui.components.form.flexible.impl.Form;
import org.olat.core.gui.components.form.flexible.impl.FormEvent;
import org.olat.core.gui.components.util.SelectionValues;
import org.olat.core.gui.components.util.SelectionValues.SelectionValue;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.control.generic.wizard.StepFormBasicController;
import org.olat.core.gui.control.generic.wizard.StepsEvent;
import org.olat.core.gui.control.generic.wizard.StepsRunContext;
import org.olat.modules.commtrainer.CommTrainerModule;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModel;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModels;
import org.olat.modules.commtrainer.manager.ScenarioAiHelp;
import org.olat.modules.commtrainer.manager.ScenarioFinding;
import org.olat.modules.commtrainer.manager.ScenarioValidator;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioAiController.Settings;
import org.olat.modules.commtrainer.ui.ScenarioCreateContext.StepId;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The step "Model, language, medium" of the wizard "Create scenario" for
 * the ways "Empty scenario" and "AI help", and for the text of an imported
 * file with the AI help: the enabled models as cards with the user defined
 * model last, the language and the medium. The AI help needs the name of a
 * user defined model; the empty scenario takes it in the form. For the text
 * of a file the step shows the note with the AI provider: "Next" sends the
 * text to the AI.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerCreateSettingsController extends StepFormBasicController {

	private SingleSelection modelEl;
	private TextElement modelNameEl;
	private SingleSelection languageEl;
	private SingleSelection mediumEl;

	private final ScenarioCreateContext context;

	@Autowired
	private CommTrainerModule trainerModule;
	@Autowired
	private CommunicationModels communicationModels;

	public CommTrainerCreateSettingsController(UserRequest ureq, WindowControl wControl, Form rootForm,
			StepsRunContext runContext) {
		super(ureq, wControl, rootForm, runContext, LAYOUT_VERTICAL, null);
		context = (ScenarioCreateContext)getFromRunContext(ScenarioCreateContext.KEY);
		initForm(ureq);
		updateUI();
	}

	@Override
	protected void initForm(FormItemContainer formLayout, Controller listener, UserRequest ureq) {
		setFormTitle(StepId.SETTINGS.i18nKey());
		if (context.getWay() == ScenarioCreateContext.Way.IMPORT) {
			// the AI notice in the info box with the AI icon, as on the run view
			uifactory.addStaticTextElement("import_notice", null, aiNoticeBox(translate("scenario.import.notice")),
					formLayout);
		}
		Settings settings = context.getSettings();

		SelectionValues modelSV = new SelectionValues();
		communicationModels.getEnabledModels().stream()
				.sorted(Comparator.comparing(CommunicationModel::isCustom))
				.forEach(model -> modelSV.add(new SelectionValue(model.getKey(), model.getName(getLocale()),
						model.getDescription(getLocale()))));
		modelEl = uifactory.addCardSingleSelectHorizontal("model", "field.model", formLayout, modelSV);
		modelEl.setElementCssClass("o_sel_commtrainer_create_model");
		modelEl.setEscapeHtml(true);
		modelEl.setMandatory(true);
		modelEl.addActionListener(FormEvent.ONCHANGE);
		modelEl.setFocus(true);
		if (settings != null && modelSV.containsKey(settings.model().getKey())) {
			modelEl.select(settings.model().getKey(), true);
		}

		// the name of an own model, only for the AI help: the other ways take it from the form
		String modelName = settings == null || settings.modelName() == null ? "" : settings.modelName();
		modelNameEl = uifactory.addTextElement("model_name", "field.communicationModel", ScenarioAiHelp.MAX_MODEL_NAME_LENGTH,
				modelName, formLayout);
		modelNameEl.setElementCssClass("o_sel_commtrainer_create_model_name");
		modelNameEl.setMandatory(true);

		SelectionValues languageSV = new SelectionValues();
		for (String language : trainerModule.getLanguages()) {
			languageSV.add(SelectionValues.entry(language, CommTrainerScenarioView.languageName(language, getLocale())));
		}
		languageEl = uifactory.addDropdownSingleselect("language", "field.language", formLayout, languageSV.keys(),
				languageSV.values());
		languageEl.setElementCssClass("o_sel_commtrainer_create_language");
		languageEl.setEscapeHtml(true);
		languageEl.setMandatory(true);
		String userLanguage = getLocale().getLanguage();
		String language = settings != null ? settings.language()
				: languageSV.containsKey(userLanguage) ? userLanguage : languageSV.keys()[0];
		if (languageSV.containsKey(language)) {
			languageEl.select(language, true);
		}

		SelectionValues mediumSV = new SelectionValues();
		mediumSV.add(new SelectionValue(CommTrainerMedium.CHAT.code(), mediumName(CommTrainerMedium.CHAT), null,
				"o_icon o_icon_chats", null, true));
		mediumSV.add(new SelectionValue(CommTrainerMedium.EMAIL.code(), mediumName(CommTrainerMedium.EMAIL), null,
				"o_icon o_icon_mail", null, true));
		mediumEl = uifactory.addCardSingleSelectHorizontal("medium", "field.channel", formLayout, mediumSV);
		mediumEl.setElementCssClass("o_sel_commtrainer_create_medium");
		mediumEl.setEscapeHtml(true);
		CommTrainerMedium medium = settings != null && settings.medium() != null ? settings.medium() : CommTrainerMedium.CHAT;
		mediumEl.select(medium.code(), true);
	}

	private String mediumName(CommTrainerMedium medium) {
		if (medium == CommTrainerMedium.EMAIL) {
			return translate("channel.email");
		}
		return translate(context.isVoiceAvailable() ? "channel.voice" : "channel.text");
	}

	private void updateUI() {
		CommunicationModel model = selectedModel();
		modelNameEl.setVisible(context.usesAi() && model != null && model.isCustom());
	}

	private CommunicationModel selectedModel() {
		return modelEl.isOneSelected() ? communicationModels.getModel(modelEl.getSelectedKey()) : null;
	}

	@Override
	protected void formInnerEvent(UserRequest ureq, FormItem source, FormEvent event) {
		if (source == modelEl) {
			updateUI();
		}
		super.formInnerEvent(ureq, source, event);
	}

	@Override
	protected boolean validateFormLogic(UserRequest ureq) {
		boolean allOk = super.validateFormLogic(ureq);
		modelEl.clearError();
		modelNameEl.clearError();
		languageEl.clearError();
		if (selectedModel() == null) {
			modelEl.setErrorKey("form.legende.mandatory");
			allOk = false;
		}
		if (!languageEl.isOneSelected()) {
			languageEl.setErrorKey("form.legende.mandatory");
			allOk = false;
		}
		if (modelNameEl.isVisible()) {
			String modelName = modelNameEl.getValue() == null ? "" : modelNameEl.getValue().strip();
			if (modelName.isEmpty()) {
				modelNameEl.setErrorKey("form.legende.mandatory");
				allOk = false;
			} else if (modelName.length() > ScenarioAiHelp.MAX_MODEL_NAME_LENGTH) {
				modelNameEl.setErrorKey("form.error.toolong", Integer.toString(ScenarioAiHelp.MAX_MODEL_NAME_LENGTH));
				allOk = false;
			} else if (ScenarioValidator.checkMarkup(null, modelName, 0) instanceof ScenarioFinding markup) {
				modelNameEl.setErrorKey(markup.messageKey(), markup.argsArray());
				allOk = false;
			}
		}
		return allOk;
	}

	@Override
	protected void formOK(UserRequest ureq) {
		CommunicationModel model = selectedModel();
		String modelName = modelNameEl.isVisible() ? modelNameEl.getValue().strip() : null;
		CommTrainerMedium medium = mediumEl.isOneSelected() ? CommTrainerMedium.fromCode(mediumEl.getSelectedKey())
				: CommTrainerMedium.CHAT;
		context.setSettings(new Settings(model, modelName, languageEl.getSelectedKey(), medium));
		fireEvent(ureq, StepsEvent.ACTIVATE_NEXT);
	}

	/**
	 * @param text The translated notice, HTML
	 * @return The notice in the info box with the AI icon of the run view
	 *         (<code>comm_trainer_run.html</code>)
	 */
	static String aiNoticeBox(String text) {
		return "<div class=\"o_info o_block_with_icon_left o_sel_commtrainer_ai_notice\"><i class=\"o_icon o_icon-lg o_icon_ai\" aria-hidden=\"true\"></i><div>"
				+ text + "</div></div>";
	}
}
