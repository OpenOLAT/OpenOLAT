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
package org.olat.modules.commtrainer.ui;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.form.flexible.FormItemContainer;
import org.olat.core.gui.components.form.flexible.elements.IntegerElement;
import org.olat.core.gui.components.form.flexible.elements.MultipleSelectionElement;
import org.olat.core.gui.components.form.flexible.elements.TextElement;
import org.olat.core.gui.components.form.flexible.impl.FormBasicController;
import org.olat.core.gui.components.form.flexible.impl.FormLayoutContainer;
import org.olat.core.gui.components.util.SelectionValues;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.util.StringHelper;
import org.olat.modules.commtrainer.CommTrainerModule;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModel;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModels;
import org.olat.modules.commtrainer.manager.CommTrainerInputValidator;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Administration of the Communication Trainer, in the administration under
 * "Modules": the limits of the length of a Learner turn, the Learner turns
 * of a conversation, the new conversations per day of one person and of the
 * whole instance, and the retries; the languages of the scenarios; the
 * enabled communication models. One "Save" stores these settings. The
 * examples of scenarios follow in their own part
 * ({@link CommTrainerExamplesAdminController}), each action there applies at
 * once. The switch, the provider and the model of the feature are in the AI
 * administration.
 * <p>
 * The languages are a choice of the languages in which a communication
 * model has criteria and of the configured languages, plus a text field
 * for further language codes: an administrator can add a language without
 * criteria.
 *
 * Initial date: 2026-12-01<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerAdminController extends FormBasicController {

	/** The most Learner turns that a scenario can have */
	private static final int MAX_LEARNER_TURNS = 30;
	private static final int MAX_RETRIES = 10;
	private static final int MAX_PER_DAY = 100000;
	private static final int MAX_PER_DAY_INSTANCE = 10000000;

	/**
	 * The language codes of the field "Further languages".
	 *
	 * @param codes The valid codes in lower case, each once, in their order
	 * @param invalid The entries that are no language code
	 */
	record FurtherLanguages(List<String> codes, List<String> invalid) {
		//
	}

	private IntegerElement maxCharsChatEl;
	private IntegerElement maxCharsEmailEl;
	private IntegerElement maxLearnerTurnsEl;
	private IntegerElement maxConversationsPerDayEl;
	private IntegerElement maxConversationsPerDayInstanceEl;
	private IntegerElement maxScenarioHelpPerDayEl;
	private IntegerElement maxRetriesEl;
	private MultipleSelectionElement languagesEl;
	private TextElement furtherLanguagesEl;
	private MultipleSelectionElement modelsEl;
	/** The options of the languages in their order */
	private List<String> offeredLanguages = List.of();

	private CommTrainerExamplesAdminController examplesCtrl;

	@Autowired
	private CommTrainerModule trainerModule;
	@Autowired
	private CommunicationModels communicationModels;

	public CommTrainerAdminController(UserRequest ureq, WindowControl wControl) {
		super(ureq, wControl, LAYOUT_BAREBONE);
		initForm(ureq);
	}

	@Override
	protected void initForm(FormItemContainer formLayout, Controller listener, UserRequest ureq) {
		FormLayoutContainer limitsCont = uifactory.addDefaultFormLayout("limits", null, formLayout);
		limitsCont.setFormTitle(translate("admin.title"));
		limitsCont.setFormDescription(translate("admin.description"));

		maxCharsChatEl = integerElement("admin.max.chars.chat", trainerModule.getMaxCharsChat(), 1,
				CommTrainerInputValidator.EMAIL_MAX_TOTAL_LENGTH, limitsCont);
		maxCharsEmailEl = integerElement("admin.max.chars.email", trainerModule.getMaxCharsEmail(), 1,
				CommTrainerInputValidator.EMAIL_MAX_TOTAL_LENGTH, limitsCont);
		maxLearnerTurnsEl = integerElement("admin.max.learner.turns", trainerModule.getMaxLearnerTurns(), 1,
				MAX_LEARNER_TURNS, limitsCont);
		maxLearnerTurnsEl.setHelpTextKey("admin.max.learner.turns.help", null);
		maxConversationsPerDayEl = integerElement("admin.max.conversations.per.day", trainerModule.getMaxConversationsPerDay(), 0,
				MAX_PER_DAY, limitsCont);
		maxConversationsPerDayEl.setHelpTextKey("admin.max.per.day.help", null);
		maxConversationsPerDayInstanceEl = integerElement("admin.max.conversations.per.day.instance",
				trainerModule.getMaxConversationsPerDayInstance(), 0, MAX_PER_DAY_INSTANCE, limitsCont);
		maxConversationsPerDayInstanceEl.setHelpTextKey("admin.max.per.day.help", null);
		maxRetriesEl = integerElement("admin.max.retries", trainerModule.getMaxRetries(), 0, MAX_RETRIES, limitsCont);
		maxRetriesEl.setHelpTextKey("admin.max.retries.help", null);
		maxScenarioHelpPerDayEl = integerElement("admin.max.scenario.help.per.day", trainerModule.getMaxScenarioHelpPerDay(),
				0, MAX_PER_DAY, limitsCont);
		maxScenarioHelpPerDayEl.setHelpTextKey("admin.max.scenario.help.per.day.help", null);

		FormLayoutContainer languagesCont = uifactory.addDefaultFormLayout("languages", null, formLayout);
		languagesCont.setFormTitle(translate("admin.languages.title"));
		languagesEl = uifactory.addCheckboxesVertical("admin.languages", "admin.languages", languagesCont,
				new String[0], new String[0], 2);
		languagesEl.setElementCssClass("o_sel_commtrainer_admin_languages");
		languagesEl.setHelpTextKey("admin.languages.help", null);
		languagesEl.setMandatory(true);
		updateLanguages();
		furtherLanguagesEl = uifactory.addTextElement("admin.languages.further", "admin.languages.further", 200, "",
				languagesCont);
		furtherLanguagesEl.setElementCssClass("o_sel_commtrainer_admin_languages_further");
		furtherLanguagesEl.setHelpTextKey("admin.languages.further.help", null);
		furtherLanguagesEl.setExampleKey("admin.languages.further.example", null);

		FormLayoutContainer modelsCont = uifactory.addDefaultFormLayout("models", null, formLayout);
		modelsCont.setFormTitle(translate("admin.models.title"));
		SelectionValues modelSV = new SelectionValues();
		for (CommunicationModel model : communicationModels.getModels()) {
			modelSV.add(SelectionValues.entry(model.getKey(), model.getName(getLocale()) + " (" + model.getKey() + ")"));
		}
		modelsEl = uifactory.addCheckboxesVertical("admin.models", "admin.models", modelsCont, modelSV.keys(),
				modelSV.values(), 1);
		modelsEl.setElementCssClass("o_sel_commtrainer_admin_models");
		modelsEl.setEscapeHtml(true);
		modelsEl.setHelpTextKey("admin.models.help", null);
		modelsEl.setMandatory(true);
		for (String key : communicationModels.getEnabledModelKeys()) {
			modelsEl.select(key, true);
		}

		FormLayoutContainer buttonsCont = uifactory.addButtonsFormLayout("buttons", null, modelsCont);
		uifactory.addFormSubmitButton("save", buttonsCont);

		examplesCtrl = new CommTrainerExamplesAdminController(ureq, getWindowControl(), mainForm);
		listenTo(examplesCtrl);
		formLayout.add("examples", examplesCtrl.getInitialFormItem());
	}

	private IntegerElement integerElement(String name, int value, int min, int max, FormItemContainer formLayout) {
		IntegerElement el = uifactory.addIntegerElement(name, name, value, formLayout);
		el.setElementCssClass("o_sel_" + name.replace('.', '_'));
		el.setMandatory(true);
		el.setDisplaySize(8);
		el.setMinValueCheck(min, null);
		el.setMaxValueCheck(max, null);
		return el;
	}

	/**
	 * The options of the languages with the configured languages selected.
	 */
	private void updateLanguages() {
		List<String> configured = trainerModule.getLanguages();
		offeredLanguages = offeredLanguages(configured, communicationModels.getModels());
		SelectionValues languageSV = new SelectionValues();
		for (String language : offeredLanguages) {
			languageSV.add(SelectionValues.entry(language, CommTrainerScenarioView.languageName(language, getLocale())));
		}
		languagesEl.setKeysAndValues(languageSV.keys(), languageSV.values());
		languagesEl.setEscapeHtml(true);
		for (String language : configured) {
			languagesEl.select(language, true);
		}
	}

	/**
	 * @param configured The configured languages in their order
	 * @param models All communication models
	 * @return The configured languages in their order, then the other
	 *         languages in which a model has criteria, by code
	 */
	static List<String> offeredLanguages(List<String> configured, List<CommunicationModel> models) {
		List<String> languages = new ArrayList<>(configured);
		TreeSet<String> withCriteria = new TreeSet<>();
		for (String language : Locale.getISOLanguages()) {
			if (CommunicationModel.isLanguage(language) && models.stream().anyMatch(m -> m.hasCriteria(language))) {
				withCriteria.add(language);
			}
		}
		withCriteria.removeAll(configured);
		languages.addAll(withCriteria);
		return languages;
	}

	/**
	 * @param value The comma separated language codes of the field, can be
	 *        <code>null</code>
	 * @return The codes in lower case without blanks, each once, and the
	 *         entries that are no language code
	 */
	static FurtherLanguages parseFurtherLanguages(String value) {
		List<String> codes = new ArrayList<>();
		List<String> invalid = new ArrayList<>();
		if (value != null) {
			for (String entry : value.split(",")) {
				String code = entry.strip().toLowerCase(Locale.ROOT);
				if (code.isEmpty()) {
					continue;
				}
				if (!CommunicationModel.isLanguage(code)) {
					invalid.add(entry.strip());
				} else if (!codes.contains(code)) {
					codes.add(code);
				}
			}
		}
		return new FurtherLanguages(codes, invalid);
	}

	/**
	 * @param offered The offered languages in their order
	 * @param selected The selected languages
	 * @param further The further languages
	 * @return The selected languages in the order of the offered languages,
	 *         then the further languages, each once
	 */
	static List<String> languagesToSave(List<String> offered, Collection<String> selected, List<String> further) {
		List<String> languages = new ArrayList<>();
		for (String language : offered) {
			if (selected.contains(language)) {
				languages.add(language);
			}
		}
		for (String language : further) {
			if (!languages.contains(language)) {
				languages.add(language);
			}
		}
		return languages;
	}

	@Override
	protected boolean validateFormLogic(UserRequest ureq) {
		boolean allOk = super.validateFormLogic(ureq);
		for (IntegerElement el : new IntegerElement[] { maxCharsChatEl, maxCharsEmailEl, maxLearnerTurnsEl,
				maxConversationsPerDayEl, maxConversationsPerDayInstanceEl, maxRetriesEl, maxScenarioHelpPerDayEl }) {
			el.clearError();
			allOk &= el.validateIntValue();
		}

		languagesEl.clearError();
		furtherLanguagesEl.clearError();
		FurtherLanguages further = parseFurtherLanguages(furtherLanguagesEl.getValue());
		List<String> languages = languagesToSave(offeredLanguages, languagesEl.getSelectedKeys(),
				further.codes());
		if (!further.invalid().isEmpty()) {
			String invalid = String.join(", ", further.invalid().stream().map(StringHelper::escapeHtml).toList());
			furtherLanguagesEl.setErrorKey("admin.languages.error.invalid", invalid);
			allOk = false;
		} else if (languages.isEmpty()) {
			languagesEl.setErrorKey("admin.languages.error.none");
			allOk = false;
		} else if (languages.size() > CommTrainerModule.MAX_LANGUAGES) {
			languagesEl.setErrorKey("admin.languages.error.max", Integer.toString(CommTrainerModule.MAX_LANGUAGES));
			allOk = false;
		}

		modelsEl.clearError();
		if (modelsEl.getSelectedKeys().isEmpty()) {
			modelsEl.setErrorKey("admin.models.error.none");
			allOk = false;
		}
		return allOk;
	}

	@Override
	protected void formOK(UserRequest ureq) {
		trainerModule.setMaxCharsChat(maxCharsChatEl.getIntValue());
		trainerModule.setMaxCharsEmail(maxCharsEmailEl.getIntValue());
		trainerModule.setMaxLearnerTurns(maxLearnerTurnsEl.getIntValue());
		trainerModule.setMaxConversationsPerDay(maxConversationsPerDayEl.getIntValue());
		trainerModule.setMaxConversationsPerDayInstance(maxConversationsPerDayInstanceEl.getIntValue());
		trainerModule.setMaxRetries(maxRetriesEl.getIntValue());
		trainerModule.setMaxScenarioHelpPerDay(maxScenarioHelpPerDayEl.getIntValue());
		// the cost limits leave a trace, as the AI administration does (security check M-12)
		logAudit("Communication Trainer limits changed: maxCharsChat=" + trainerModule.getMaxCharsChat()
				+ ", maxCharsEmail=" + trainerModule.getMaxCharsEmail()
				+ ", maxLearnerTurns=" + trainerModule.getMaxLearnerTurns()
				+ ", maxConversationsPerDay=" + trainerModule.getMaxConversationsPerDay()
				+ ", maxConversationsPerDayInstance=" + trainerModule.getMaxConversationsPerDayInstance()
				+ ", maxRetries=" + trainerModule.getMaxRetries()
				+ ", maxScenarioHelpPerDay=" + trainerModule.getMaxScenarioHelpPerDay());

		List<String> languages = languagesToSave(offeredLanguages, languagesEl.getSelectedKeys(),
				parseFurtherLanguages(furtherLanguagesEl.getValue()).codes());
		if (!languages.equals(trainerModule.getLanguages()) && trainerModule.setLanguages(languages)) {
			logAudit("Communication Trainer languages changed: " + String.join(",", trainerModule.getLanguages()));
		}
		furtherLanguagesEl.setValue("");
		updateLanguages();

		List<String> modelKeys = List.copyOf(modelsEl.getSelectedKeys());
		if (!new TreeSet<>(modelKeys).equals(new TreeSet<>(communicationModels.getEnabledModelKeys()))
				&& communicationModels.setEnabledModels(modelKeys)) {
			logAudit("Communication Trainer communication models changed: "
					+ String.join(",", communicationModels.getEnabledModelKeys()));
		}

		// the languages and the models decide which examples are usable
		examplesCtrl.loadModel();
		showInfo("admin.saved");
	}
}
