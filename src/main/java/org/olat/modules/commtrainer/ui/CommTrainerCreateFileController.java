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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.form.flexible.FormItem;
import org.olat.core.gui.components.form.flexible.FormItemContainer;
import org.olat.core.gui.components.form.flexible.elements.FileElement;
import org.olat.core.gui.components.form.flexible.elements.SingleSelection;
import org.olat.core.gui.components.form.flexible.elements.StaticTextElement;
import org.olat.core.gui.components.form.flexible.elements.TextElement;
import org.olat.core.gui.components.form.flexible.impl.Form;
import org.olat.core.gui.components.form.flexible.impl.FormEvent;
import org.olat.core.gui.components.form.flexible.impl.elements.SingleSelectionImpl;
import org.olat.core.gui.components.util.SelectionValues;
import org.olat.core.gui.components.util.SelectionValues.SelectionValue;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.control.generic.wizard.StepFormBasicController;
import org.olat.core.gui.control.generic.wizard.StepsEvent;
import org.olat.core.gui.control.generic.wizard.StepsRunContext;
import org.olat.core.util.StringHelper;
import org.olat.modules.commtrainer.CommTrainerModule;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModel;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModels;
import org.olat.modules.commtrainer.communicationmodel.CustomCommunicationModel;
import org.olat.modules.commtrainer.manager.ScenarioAiHelp;
import org.olat.modules.commtrainer.manager.ScenarioFinding;
import org.olat.modules.commtrainer.manager.ScenarioMarkdown;
import org.olat.modules.commtrainer.manager.ScenarioValidator;
import org.olat.modules.commtrainer.manager.ScenarioAiHelp.SourceText;
import org.olat.modules.commtrainer.manager.ScenarioCreation.Source;
import org.olat.modules.commtrainer.manager.ScenarioMarkdown.ImportRules;
import org.olat.modules.commtrainer.manager.ScenarioMarkdown.Problem;
import org.olat.modules.commtrainer.manager.ScenarioMarkdown.Reading;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioUpload.Upload;
import org.olat.modules.commtrainer.ui.ScenarioCreateContext.ImportCheck;
import org.olat.modules.commtrainer.ui.ScenarioCreateContext.ImportChoice;
import org.olat.modules.commtrainer.ui.ScenarioCreateContext.StepId;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The step "File" of the way "Import": the upload of a Markdown file and
 * the result of its check. A file without a model or a language gets these
 * choices here, because the check needs them.
 * <ul>
 * <li>A complete file goes on to the form of the evaluation.</li>
 * <li>A file in the format with missing or invalid fields lists them; with
 * the AI help available and calls left the Author chooses "Complete with AI
 * help" or "Import as it is". The AI help asks only about the missing
 * fields and keeps the known fields of the file.</li>
 * <li>A file that breaks a rule of the format but no limit of the upload
 * offers "Create the scenario from this text with AI help": its text, at
 * most {@link ScenarioAiHelp#MAX_SOURCE_LENGTH} characters, takes the place
 * of the description.</li>
 * </ul>
 * The cards of the AI help carry the note with the AI provider: the file
 * goes to the AI only after the Author chose such a card and clicked
 * "Next".
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerCreateFileController extends StepFormBasicController {

	private FileElement fileEl;
	private StaticTextElement fileTitleEl;
	private SingleSelection modelEl;
	private SingleSelection languageEl;
	private StaticTextElement noteEl;
	private SingleSelection choiceEl;
	private TextElement modelNameEl;

	private final ScenarioCreateContext context;

	@Autowired
	private CommTrainerModule trainerModule;
	@Autowired
	private CommunicationModels communicationModels;
	@Autowired
	private ScenarioAiHelp scenarioAiHelp;

	public CommTrainerCreateFileController(UserRequest ureq, WindowControl wControl, Form rootForm,
			StepsRunContext runContext) {
		super(ureq, wControl, rootForm, runContext, LAYOUT_VERTICAL, null);
		context = (ScenarioCreateContext)getFromRunContext(ScenarioCreateContext.KEY);
		initForm(ureq);
		updateUI();
	}

	@Override
	protected void initForm(FormItemContainer formLayout, Controller listener, UserRequest ureq) {
		setFormTitle(StepId.FILE.i18nKey());

		fileEl = uifactory.addFileElement(getWindowControl(), getIdentity(), "file", "markdown.import.file", formLayout);
		CommTrainerScenarioUpload.configure(fileEl);
		fileEl.addActionListener(FormEvent.ONCHANGE);
		fileEl.setFocus(true);
		fileTitleEl = uifactory.addStaticTextElement("file_title", "scenario.create.file.title", "", formLayout);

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

		SelectionValues languageSV = new SelectionValues();
		for (String language : trainerModule.getLanguages()) {
			languageSV.add(SelectionValues.entry(language, CommTrainerScenarioView.languageName(language, getLocale())));
		}
		languageEl = uifactory.addDropdownSingleselect("language", "field.language", formLayout, languageSV.keys(),
				languageSV.values());
		languageEl.setElementCssClass("o_sel_commtrainer_create_language");
		languageEl.setEscapeHtml(true);
		languageEl.setMandatory(true);
		languageEl.addActionListener(FormEvent.ONCHANGE);

		noteEl = uifactory.addStaticTextElement("import_note", null, "", formLayout);
		noteEl.setElementCssClass("o_sel_commtrainer_import_note");

		choiceEl = uifactory.addCardSingleSelectHorizontal("import_choice", "scenario.import.choice", formLayout,
				new SelectionValues());
		choiceEl.setElementCssClass("o_sel_commtrainer_import_choice");
		choiceEl.setEscapeHtml(false);
		choiceEl.setMandatory(true);
		choiceEl.addActionListener(FormEvent.ONCHANGE);

		modelNameEl = uifactory.addTextElement("model_name", "field.communicationModel", ScenarioAiHelp.MAX_MODEL_NAME_LENGTH,
				context.getFileModelName() == null ? "" : context.getFileModelName(), formLayout);
		modelNameEl.setElementCssClass("o_sel_commtrainer_create_model_name");
		modelNameEl.setMandatory(true);
	}

	/**
	 * Shows the read file from the context: also after "Back".
	 */
	private void updateUI() {
		CommTrainerScenario file = context.getFileScenario();
		boolean read = file != null;
		fileTitleEl.setVisible(read);
		fileTitleEl.setValue(read ? StringHelper.escapeHtml(file.title()) : "");

		boolean needsModel = read && file.modelKey() == null;
		boolean needsLanguage = read && file.language() == null;
		modelEl.setVisible(needsModel);
		languageEl.setVisible(needsLanguage);
		if (needsModel && context.getFileModel() != null && modelEl.containsKey(context.getFileModel().getKey())) {
			modelEl.select(context.getFileModel().getKey(), true);
		}
		if (needsLanguage && context.getFileLanguage() != null && languageEl.containsKey(context.getFileLanguage())) {
			languageEl.select(context.getFileLanguage(), true);
		}

		ImportCheck check = importCheck();
		String text = context.getFileText();
		boolean textOffer = text != null;
		boolean textUsable = textOffer && text.length() <= ScenarioAiHelp.MAX_SOURCE_LENGTH;
		boolean completeOffer = check != null && context.isAiImportOffered() && !check.missing().isEmpty();
		updateNote(check, completeOffer, textOffer, textUsable);

		SelectionValues choiceSV = new SelectionValues();
		// the AI notice in the cards of the AI help: the card carries the AI icon
		String notice = translate("scenario.import.notice");
		if (completeOffer) {
			choiceSV.add(new SelectionValue(ImportChoice.COMPLETE_AI.name(), translate("scenario.import.complete.ai"),
					notice, "o_icon o_icon_ai", null, true));
			choiceSV.add(new SelectionValue(ImportChoice.AS_IS.name(), translate("scenario.import.as.is"),
					translate("scenario.import.as.is.desc"), "o_icon o_icon_upload", null, true));
		} else if (textUsable) {
			choiceSV.add(new SelectionValue(ImportChoice.TEXT_AI.name(), translate("scenario.import.text.ai"),
					notice, "o_icon o_icon_ai", null, true));
		}
		if (choiceEl instanceof SingleSelectionImpl cards) {
			cards.setKeysAndValuesAndEnableCardStyle(choiceSV.keys(), choiceSV.values(), choiceSV.descriptions(),
					choiceSV.icons(), null, null, false, null);
		}
		choiceEl.setVisible(!choiceSV.isEmpty());
		ImportChoice offered = context.getImportChoice();
		if (offered != null && !choiceSV.containsKey(offered.name())) {
			offered = null;
		}
		ImportChoice choice = ScenarioCreateContext.preselectedImportChoice(offered, completeOffer);
		if (choice != offered) {
			// the context holds the preselection: the steps and "Next" follow it without a click
			context.setImportChoice(choice);
		} else {
			choice = context.getImportChoice();
		}
		if (choice != null && choiceSV.containsKey(choice.name())) {
			choiceEl.select(choice.name(), true);
		}

		boolean fileWithoutName = completeOffer && choice == ImportChoice.COMPLETE_AI
				&& CustomCommunicationModel.KEY.equals(check.built().modelKey())
				&& !StringHelper.containsNonWhitespace(check.built().communicationModel());
		modelNameEl.setVisible(fileWithoutName);
	}


	/**
	 * @return The check of the read file, <code>null</code> while the model
	 *         or the language is not known
	 */
	private ImportCheck importCheck() {
		CommTrainerScenario file = context.getFileScenario();
		if (file == null || context.getFileModel() == null || context.getFileLanguage() == null) {
			return null;
		}
		return ScenarioCreateContext.importCheck(new Source(file, context.getFileModel(), context.getFileLanguage(), null),
				trainerModule.getMaxLearnerTurns(), trainerModule.getLanguages());
	}

	/**
	 * The note of the import: complete, the missing or invalid fields of a
	 * file in the format, or the rule of the format that the file breaks.
	 */
	private void updateNote(ImportCheck check, boolean completeOffer, boolean textOffer, boolean textUsable) {
		String note = null;
		String css = "o_warning";
		if (textOffer) {
			Problem problem = context.getFileProblem();
			note = translate("scenario.import.not.format", translate(problem.messageKey(), problem.argsArray()));
			if (context.getFileTextRemoved() > 0) {
				note += " " + translate("scenario.import.text.removed", Integer.toString(context.getFileTextRemoved()));
			}
			if (textUsable) {
				note += " " + translate("scenario.import.text.ai.desc");
			} else {
				note += " " + translate("scenario.import.text.too.long", Integer.toString(context.getFileText().length()),
						Integer.toString(ScenarioAiHelp.MAX_SOURCE_LENGTH));
			}
		} else if (check != null && !check.findings().isEmpty()) {
			note = translate("scenario.import.incomplete", findingLabels(check));
			if (completeOffer) {
				note += " " + translate("scenario.import.incomplete.ai");
			}
		} else if (check != null) {
			note = translate("scenario.import.complete");
			css = "o_info";
		}
		noteEl.setValue(note == null ? "" : "<div class=\"" + css + "\">" + note + "</div>");
		noteEl.setVisible(note != null);
	}

	/**
	 * @return The labels of the fields with a finding, once each: text of
	 *         OpenOlat, HTML
	 */
	private String findingLabels(ImportCheck check) {
		Set<String> labels = new LinkedHashSet<>();
		for (ScenarioFinding finding : check.findings()) {
			String label = CommTrainerInstructionsController.fieldLabel(getTranslator(), finding.field(), check.built(),
					check.built().medium());
			labels.add(label == null ? translate("scenario.import.other") : label);
		}
		return String.join(", ", labels);
	}

	@Override
	protected void formInnerEvent(UserRequest ureq, FormItem source, FormEvent event) {
		if (source == fileEl) {
			doReadFile();
			fireEvent(ureq, StepsEvent.STEPS_CHANGED);
		} else if (source == modelEl || source == languageEl) {
			doChooseModelAndLanguage();
			fireEvent(ureq, StepsEvent.STEPS_CHANGED);
		} else if (source == choiceEl) {
			context.setImportChoice(choiceEl.isOneSelected() ? ImportChoice.valueOf(choiceEl.getSelectedKey()) : null);
			updateUI();
			fireEvent(ureq, StepsEvent.STEPS_CHANGED);
		}
		super.formInnerEvent(ureq, source, event);
	}

	/**
	 * Reads the uploaded file with the enabled models and the languages of
	 * the scenarios. A refused file shows the line and the rule at the field.
	 */
	private void doReadFile() {
		if (!fileEl.isUploadSuccess()) {
			return;
		}
		context.resetFile();
		fileEl.clearError();
		ImportRules rules = ImportRules.of(communicationModels.getModels(), communicationModels.getEnabledModels(),
				trainerModule.getLanguages());
		Upload upload = CommTrainerScenarioUpload.read(fileEl, rules);
		Reading reading = upload.reading();
		boolean aiOffered = context.isAiAvailable() && scenarioAiHelp.hasCallsLeft(getIdentity());
		context.setAiImportOffered(aiOffered);
		if (reading.problem() == null) {
			CommTrainerScenario file = ScenarioMarkdown.apply(reading.imported(), null, false).scenario();
			context.setFileScenario(file);
			CommunicationModel model = file.modelKey() == null ? null : communicationModels.getModel(file.modelKey());
			// a file without a language: the language of the Author, which the dropdown shows
			String language = file.language();
			if (language == null) {
				List<String> languages = trainerModule.getLanguages();
				String userLanguage = getLocale().getLanguage();
				language = languages.contains(userLanguage) ? userLanguage : languages.get(0);
			}
			context.setFileModelAndLanguage(model, language);
			if (StringHelper.containsNonWhitespace(file.communicationModel())) {
				context.setFileModelName(file.communicationModel().strip());
			}
		} else if (aiOffered && StringHelper.containsNonWhitespace(upload.text())) {
			// a rule of the format, no limit of the upload: the AI help can use the text
			SourceText source = ScenarioAiHelp.cleanSourceText(upload.text());
			context.setFileText(source.text(), reading.problem(), source.removedPassages());
		} else {
			fileEl.setErrorKey(reading.problem().messageKey(), reading.problem().argsArray());
		}
		updateUI();
	}

	/**
	 * The model and the language for a file without them.
	 */
	private void doChooseModelAndLanguage() {
		CommTrainerScenario file = context.getFileScenario();
		if (file == null) {
			return;
		}
		CommunicationModel model = file.modelKey() != null ? context.getFileModel()
				: modelEl.isOneSelected() ? communicationModels.getModel(modelEl.getSelectedKey()) : null;
		String language = file.language() != null ? file.language()
				: languageEl.isOneSelected() ? languageEl.getSelectedKey() : null;
		context.setFileModelAndLanguage(model, language);
		context.setImportChoice(null);
		updateUI();
	}

	@Override
	protected boolean validateFormLogic(UserRequest ureq) {
		boolean allOk = super.validateFormLogic(ureq);
		modelEl.clearError();
		languageEl.clearError();
		choiceEl.clearError();
		modelNameEl.clearError();

		CommTrainerScenario file = context.getFileScenario();
		if (file == null && context.getFileText() == null) {
			if (fileEl.getErrorText() == null) {
				fileEl.setErrorKey("form.legende.mandatory");
			}
			return false;
		}
		if (file != null && context.getFileModel() == null) {
			modelEl.setErrorKey("form.legende.mandatory");
			allOk = false;
		}
		if (file != null && context.getFileLanguage() == null) {
			languageEl.setErrorKey("form.legende.mandatory");
			allOk = false;
		}
		if (choiceEl.isVisible() && !choiceEl.isOneSelected()) {
			choiceEl.setErrorKey("form.legende.mandatory");
			allOk = false;
		} else if (context.getFileText() != null && !choiceEl.isVisible()) {
			// a text that is too long: nothing to import, nothing for the AI help
			allOk = false;
		}
		if (modelNameEl.isVisible()) {
			allOk &= validModelName() != null;
		}
		allOk &= validMarkup();
		return allOk;
	}

	/**
	 * HTML markup of the file is never stored: the import "as it is" is
	 * refused, the AI help writes the fields with markup.
	 *
	 * @return false with the error at the file if the file would be imported
	 *         as it is with markup
	 */
	private boolean validMarkup() {
		ImportCheck check = importCheck();
		if (check == null) {
			return true;
		}
		ImportChoice choice = choiceEl.isVisible() && choiceEl.isOneSelected()
				? ImportChoice.valueOf(choiceEl.getSelectedKey()) : null;
		List<ScenarioFinding> markup = ScenarioCreateContext.markupFindings(check.findings());
		if (markup.isEmpty() || choice == ImportChoice.COMPLETE_AI) {
			return true;
		}
		fileEl.setErrorKey(choiceEl.isVisible() ? "scenario.import.markup.ai" : "scenario.import.markup",
				findingLabels(new ImportCheck(check.built(), markup, check.known(), check.missing())));
		return false;
	}

	/**
	 * @return The name of the own model of the field, <code>null</code> with
	 *         its error if it is missing or too long
	 */
	private String validModelName() {
		String modelName = modelNameEl.getValue() == null ? "" : modelNameEl.getValue().strip();
		if (modelName.isEmpty()) {
			modelNameEl.setErrorKey("form.legende.mandatory");
			return null;
		} else if (modelName.length() > ScenarioAiHelp.MAX_MODEL_NAME_LENGTH) {
			modelNameEl.setErrorKey("form.error.toolong", Integer.toString(ScenarioAiHelp.MAX_MODEL_NAME_LENGTH));
			return null;
		} else if (ScenarioValidator.checkMarkup(null, modelName, 0) instanceof ScenarioFinding markup) {
			modelNameEl.setErrorKey(markup.messageKey(), markup.argsArray());
			return null;
		}
		return modelName;
	}

	@Override
	protected void formOK(UserRequest ureq) {
		ImportChoice choice = choiceEl.isVisible() && choiceEl.isOneSelected()
				? ImportChoice.valueOf(choiceEl.getSelectedKey()) : null;
		if (choice == null) {
			// a complete file, or an incomplete one without the AI help: as it is
			ImportCheck check = importCheck();
			choice = check != null && !check.findings().isEmpty() ? ImportChoice.AS_IS : null;
		}
		context.setImportChoice(choice);
		if (modelNameEl.isVisible()) {
			context.setFileModelName(validModelName());
		}
		fireEvent(ureq, StepsEvent.STEPS_CHANGED);
		fireEvent(ureq, StepsEvent.ACTIVATE_NEXT);
	}
}
