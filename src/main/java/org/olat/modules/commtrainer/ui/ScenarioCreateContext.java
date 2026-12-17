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

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import org.olat.modules.commtrainer.communicationmodel.CommunicationModel;
import org.olat.modules.commtrainer.manager.ScenarioCreation;
import org.olat.modules.commtrainer.manager.ScenarioFinding;
import org.olat.modules.commtrainer.manager.ScenarioImportMerge;
import org.olat.modules.commtrainer.manager.ScenarioValidator;
import org.olat.modules.commtrainer.manager.ScenarioAiHelp.Request;
import org.olat.modules.commtrainer.manager.ScenarioAiReply.Draft;
import org.olat.modules.commtrainer.manager.ScenarioCreation.Created;
import org.olat.modules.commtrainer.manager.ScenarioCreation.Source;
import org.olat.modules.commtrainer.manager.ScenarioMarkdown.Problem;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioAiController.Settings;
import org.olat.repository.RepositoryEntry;

/**
 * The data of the wizard "Create scenario" between its steps
 * ({@link ScenarioCreateStep}), the one object in the run context under
 * {@link #KEY}. It holds what the Author chose and what the steps found:
 * the way, the read file, the example, the model, the language and the
 * medium, the guide of the AI help with the scenario of the AI, and the
 * choice of the form.
 * <p>
 * The order of the steps follows the way and, for the import, the choice
 * after the check of the file ({@link #next(StepId, Way, ImportChoice)}).
 * The wizard stores nothing before "Finish": the review step creates the
 * form if the Author chose so and puts the result here
 * ({@link #getCreated()}); the course editor then stores the scenario.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class ScenarioCreateContext {

	/** The key of the context in the run context of the wizard */
	public static final String KEY = "commtrainer.scenario.create";

	static final String FORM_PREFIX = "form_";
	static final String FORM_CREATE = "create";
	static final String FORM_CREATE_CRITERIA = "create_criteria";
	static final String FORM_LATER = "later";

	/**
	 * How a new scenario starts. Each way has a card in the step "Start".
	 */
	public enum Way {
		IMPORT("o_icon_upload"),
		EXAMPLE("o_icon_template"),
		EMPTY("o_icon_new_document"),
		AI("o_icon_ai");

		private final String iconCss;

		Way(String iconCss) {
			this.iconCss = iconCss;
		}

		String iconCss() {
			return iconCss;
		}

		String i18nKey() {
			return "scenario.create.way." + name().toLowerCase(Locale.ROOT);
		}
	}

	/**
	 * How an imported file goes on after its check.
	 */
	public enum ImportChoice {
		/** Store the file as it is, also incomplete */
		AS_IS,
		/** The AI help asks about the missing fields of the file in the format */
		COMPLETE_AI,
		/** The AI help writes the scenario from the text of a file that is not in the format */
		TEXT_AI
	}

	/**
	 * The steps of the wizard with the i18n keys of their titles.
	 */
	public enum StepId {
		START("scenario.wizard.start"),
		FILE("scenario.wizard.file"),
		EXAMPLE("scenario.wizard.example"),
		SETTINGS("scenario.wizard.settings"),
		SCENARIO("scenario.wizard.scenario"),
		FORM("scenario.wizard.form"),
		REVIEW("scenario.wizard.review");

		private final String i18nKey;

		StepId(String i18nKey) {
			this.i18nKey = i18nKey;
		}

		public String i18nKey() {
			return i18nKey;
		}
	}

	/**
	 * The fields of a read file with the full check of the course editor:
	 * its known fields and the fields that the AI writes.
	 *
	 * @param built The scenario of the file as the import creates it
	 * @param findings The findings of the full check
	 * @param known The fields with content and without finding
	 * @param missing The mandatory fields that are not known
	 */
	record ImportCheck(CommTrainerScenario built, List<ScenarioFinding> findings, List<String> known,
			List<String> missing) {
		//
	}

	private final boolean aiAvailable;
	private final boolean voiceAvailable;
	private final CommTrainerFormSelection evaluationCtrl;
	private final RepositoryEntry courseEntry;
	private final String nodeIdent;

	private Way way;

	private CommTrainerScenario fileScenario;
	private String fileText;
	private int fileTextRemoved;
	private Problem fileProblem;
	private boolean aiImportOffered;
	private CommunicationModel fileModel;
	private String fileLanguage;
	private String fileModelName;
	private ImportChoice importChoice;

	private String exampleFileName;
	private CommTrainerScenario exampleScenario;
	private CommunicationModel exampleModel;

	private Settings settings;

	private final ScenarioAiGuide guide = new ScenarioAiGuide();
	private Settings guideSettings;
	private boolean aiRunning;
	private Draft draft;
	private Request draftRequest;

	private String formChoice;
	private RepositoryEntry chosenForm;
	private RepositoryEntry searchedForm;

	private Created created;
	private RepositoryEntry createdForm;
	private List<String> aiRefusedFields;

	/**
	 * @param aiAvailable true if the AI feature of the trainer is on and configured
	 * @param voiceAvailable true if the instance offers the voice mode
	 * @param evaluationCtrl The tab "Evaluation": the form of the course
	 *        element, whether it can be replaced, and the form selection
	 * @param courseEntry The course, for the AI usage log
	 * @param nodeIdent The ident of the course element, for the AI usage log
	 */
	public ScenarioCreateContext(boolean aiAvailable, boolean voiceAvailable,
			CommTrainerFormSelection evaluationCtrl, RepositoryEntry courseEntry, String nodeIdent) {
		this.aiAvailable = aiAvailable;
		this.voiceAvailable = voiceAvailable;
		this.evaluationCtrl = evaluationCtrl;
		this.courseEntry = courseEntry;
		this.nodeIdent = nodeIdent;
	}

	/**
	 * The order of the steps.
	 *
	 * @param step The current step
	 * @param way The chosen way, <code>null</code> before
	 * @param choice The choice after the check of an imported file,
	 *        <code>null</code> for a complete file or before
	 * @return The next step, <code>null</code> after the review
	 */
	static StepId next(StepId step, Way way, ImportChoice choice) {
		return switch (step) {
			case START -> {
				if (way == null) {
					yield StepId.FORM;
				}
				yield switch (way) {
					case IMPORT -> StepId.FILE;
					case EXAMPLE -> StepId.EXAMPLE;
					case EMPTY, AI -> StepId.SETTINGS;
				};
			}
			case FILE -> {
				if (choice == ImportChoice.TEXT_AI) {
					yield StepId.SETTINGS;
				}
				yield choice == ImportChoice.COMPLETE_AI ? StepId.SCENARIO : StepId.FORM;
			}
			case SETTINGS -> way == Way.AI || (way == Way.IMPORT && choice == ImportChoice.TEXT_AI)
					? StepId.SCENARIO : StepId.FORM;
			case EXAMPLE, SCENARIO -> StepId.FORM;
			case FORM -> StepId.REVIEW;
			case REVIEW -> null;
		};
	}

	/**
	 * @param current The current step
	 * @return The next step of the current choices, <code>null</code> after
	 *         the review
	 */
	StepId next(StepId current) {
		return next(current, way, way == Way.IMPORT ? importChoice : null);
	}

	/**
	 * @param aiAvailable true if the AI feature of the trainer is on and
	 *        configured
	 * @return The ways of the cards: the AI help only with the AI feature
	 */
	static List<Way> offeredWays(boolean aiAvailable) {
		return Arrays.stream(Way.values()).filter(w -> w != Way.AI || aiAvailable).toList();
	}

	/**
	 * @param source The file with the model and the language
	 * @param maxLearnerTurns The most Learner turns of the instance
	 * @param languages The languages of the scenarios
	 * @return The check of the scenario that the import creates
	 */
	static ImportCheck importCheck(Source source, int maxLearnerTurns, List<String> languages) {
		CommTrainerScenario built = ScenarioCreation.build(source, null).scenario();
		List<ScenarioFinding> findings = ScenarioValidator.check(built, maxLearnerTurns, languages);
		List<String> known = ScenarioImportMerge.knownFields(built, findings, built.medium());
		return new ImportCheck(built, findings, known, ScenarioImportMerge.missingFields(known, built.medium()));
	}

	/**
	 * HTML markup is never stored: a field with markup is not known, the AI
	 * help writes it, and the import "as it is" and "Finish" refuse it.
	 *
	 * @param findings The findings of the full check
	 * @return The findings of markup
	 */
	static List<ScenarioFinding> markupFindings(List<ScenarioFinding> findings) {
		return findings.stream().filter(finding -> ScenarioValidator.MSG_MARKUP.equals(finding.messageKey())).toList();
	}

	/**
	 * The step "File" of a file in the format with missing fields, or with
	 * fields with HTML markup: "Complete with AI help" is preselected when it
	 * is offered. A choice of the Author stays.
	 *
	 * @param offeredChoice The choice of the Author among the offered choices, <code>null</code> without
	 * @param completeOffered true if "Complete with AI help" is a choice
	 * @return The choice to select, <code>null</code> for none
	 */
	static ImportChoice preselectedImportChoice(ImportChoice offeredChoice, boolean completeOffered) {
		if (offeredChoice == null && completeOffered) {
			return ImportChoice.COMPLETE_AI;
		}
		return offeredChoice;
	}

	/**
	 * The preselected choice of the step "Evaluation form". The form of the
	 * course element is preselected for the user defined model, or when it
	 * is the form of the chosen model and language; else it stays a choice.
	 * A model of OpenOlat preselects the first found form of the model that
	 * the Author owns, else the creation of the form of the model. A found
	 * form of another owner stays a choice: it is never preselected.
	 *
	 * @param searchedKey The choice of the form of the last search, <code>null</code> without
	 * @param currentKey The choice of the form of the course element, <code>null</code> without
	 * @param currentIsModelForm true if the form of the course element has the
	 *        reference of the form of the model and language
	 * @param ownedFoundKey The choice of the first found form of the model
	 *        that the Author owns, <code>null</code> without
	 * @param createModelForm true if the creation of the form of the model is a choice
	 * @param customModel true for the user defined model
	 * @param firstKey The first choice
	 * @return The key of the preselected choice, <code>null</code> to let the
	 *         Author choose
	 */
	static String preselectedFormChoice(String searchedKey, String currentKey, boolean currentIsModelForm,
			String ownedFoundKey, boolean createModelForm, boolean customModel, String firstKey) {
		if (searchedKey != null) {
			return searchedKey;
		}
		if (currentKey != null && (customModel || currentIsModelForm)) {
			return currentKey;
		}
		if (customModel) {
			return firstKey;
		}
		if (ownedFoundKey != null) {
			return ownedFoundKey;
		}
		if (createModelForm) {
			return FORM_CREATE;
		}
		// another form of the course element is no default for this model, nor a form of another owner
		return currentKey == null && firstKey != null && !firstKey.startsWith(FORM_PREFIX) ? firstKey : null;
	}

	/**
	 * @return true if the form has the external reference of the form of the
	 *         model in the language
	 */
	static boolean isFormOfModel(RepositoryEntry form, CommunicationModel model, String language) {
		String reference = model == null || model.isCustom() ? null : model.getFormReference(language);
		return reference != null && reference.equals(form.getExternalRef());
	}

	/**
	 * @return true if the AI help writes the scenario: the way "AI help" or
	 *         an import with the AI help
	 */
	boolean usesAi() {
		return way == Way.AI || (way == Way.IMPORT
				&& (importChoice == ImportChoice.COMPLETE_AI || importChoice == ImportChoice.TEXT_AI));
	}

	/**
	 * @return What the new scenario starts from, <code>null</code> while a
	 *         choice or the scenario of the AI is missing
	 */
	Source source() {
		if (way == null) {
			return null;
		}
		if (usesAi()) {
			return draft == null ? null
					: new Source(draft.scenario(), draftRequest.model(), draftRequest.language(), draftRequest.medium());
		}
		return switch (way) {
			case IMPORT -> fileScenario == null || fileModel == null || fileLanguage == null ? null
					: new Source(fileScenario, fileModel, fileLanguage, null);
			case EXAMPLE -> exampleScenario == null || exampleModel == null ? null
					: new Source(exampleScenario, exampleModel, exampleScenario.language(), null);
			case EMPTY -> settings == null ? null
					: new Source(null, settings.model(), settings.language(), settings.medium());
			case AI -> null;
		};
	}

	/**
	 * A new way forgets what the steps of the other ways found, but not the
	 * guide of the AI help, which keeps its list until its input changes.
	 */
	void setWay(Way way) {
		if (this.way != way) {
			this.way = way;
			importChoice = null;
			draft = null;
			draftRequest = null;
		}
	}

	/**
	 * A new file forgets the read file, its choice and the scenario of the AI.
	 */
	void resetFile() {
		fileScenario = null;
		fileText = null;
		fileTextRemoved = 0;
		fileProblem = null;
		fileModel = null;
		fileLanguage = null;
		fileModelName = null;
		importChoice = null;
		draft = null;
		draftRequest = null;
	}

	public boolean isAiAvailable() {
		return aiAvailable;
	}

	public boolean isVoiceAvailable() {
		return voiceAvailable;
	}

	public CommTrainerFormSelection getEvaluationCtrl() {
		return evaluationCtrl;
	}

	public RepositoryEntry getCourseEntry() {
		return courseEntry;
	}

	public String getNodeIdent() {
		return nodeIdent;
	}

	public Way getWay() {
		return way;
	}

	public CommTrainerScenario getFileScenario() {
		return fileScenario;
	}

	void setFileScenario(CommTrainerScenario fileScenario) {
		this.fileScenario = fileScenario;
	}

	/**
	 * @return The text of a file that breaks a rule of the format, for the AI
	 *         help, else <code>null</code>
	 */
	public String getFileText() {
		return fileText;
	}

	/**
	 * @return The rule of the format that the file of {@link #getFileText()} breaks
	 */
	public Problem getFileProblem() {
		return fileProblem;
	}

	/**
	 * @param fileText The cleaned text of the file ({@link org.olat.modules.commtrainer.manager.ScenarioAiHelp#cleanSourceText(String)})
	 * @param fileProblem The rule of the format that the file breaks
	 * @param removedPassages The number of passages that the cleaning removed
	 */
	void setFileText(String fileText, Problem fileProblem, int removedPassages) {
		this.fileText = fileText;
		this.fileProblem = fileProblem;
		this.fileTextRemoved = removedPassages;
	}

	/**
	 * @return The number of passages of the file text that the cleaning
	 *         removed: comments and phrases that try to cancel the instructions
	 */
	public int getFileTextRemoved() {
		return fileTextRemoved;
	}

	/**
	 * @return true if the AI help can complete the read file: available,
	 *         calls left at the upload
	 */
	public boolean isAiImportOffered() {
		return aiImportOffered;
	}

	void setAiImportOffered(boolean aiImportOffered) {
		this.aiImportOffered = aiImportOffered;
	}

	/**
	 * @return The model of the file, or the choice of the Author for a file
	 *         without one
	 */
	public CommunicationModel getFileModel() {
		return fileModel;
	}

	/**
	 * @return The language of the file, or the choice of the Author for a
	 *         file without one
	 */
	public String getFileLanguage() {
		return fileLanguage;
	}

	void setFileModelAndLanguage(CommunicationModel fileModel, String fileLanguage) {
		this.fileModel = fileModel;
		this.fileLanguage = fileLanguage;
	}

	/**
	 * @return The name of the user defined model for the AI help: of the
	 *         file or of the Author
	 */
	public String getFileModelName() {
		return fileModelName;
	}

	void setFileModelName(String fileModelName) {
		this.fileModelName = fileModelName;
	}

	public ImportChoice getImportChoice() {
		return importChoice;
	}

	void setImportChoice(ImportChoice importChoice) {
		if (this.importChoice != importChoice) {
			this.importChoice = importChoice;
			draft = null;
			draftRequest = null;
		}
	}

	public String getExampleFileName() {
		return exampleFileName;
	}

	void setExample(String exampleFileName, CommTrainerScenario exampleScenario, CommunicationModel exampleModel) {
		this.exampleFileName = exampleFileName;
		this.exampleScenario = exampleScenario;
		this.exampleModel = exampleModel;
	}

	/**
	 * @return The model, the language and the medium of the step "Model,
	 *         language, medium", <code>null</code> before
	 */
	public Settings getSettings() {
		return settings;
	}

	void setSettings(Settings settings) {
		this.settings = settings;
	}

	/**
	 * @return The guide of the AI help: it keeps its list when the Author
	 *         goes back and forth
	 */
	public ScenarioAiGuide getGuide() {
		return guide;
	}

	/**
	 * @return The settings that the guide started with, <code>null</code> before
	 */
	public Settings getGuideSettings() {
		return guideSettings;
	}

	void setGuideSettings(Settings guideSettings) {
		this.guideSettings = guideSettings;
	}

	/**
	 * @return true while a call of the AI runs: the step "Scenario" cannot
	 *         be left
	 */
	public boolean isAiRunning() {
		return aiRunning;
	}

	void setAiRunning(boolean aiRunning) {
		this.aiRunning = aiRunning;
	}

	public Draft getDraft() {
		return draft;
	}

	public Request getDraftRequest() {
		return draftRequest;
	}

	void setDraft(Draft draft, Request draftRequest) {
		this.draft = draft;
		this.draftRequest = draftRequest;
	}

	/**
	 * @return The key of the choice of the step "Evaluation form",
	 *         <code>null</code> for a form that cannot be replaced
	 */
	public String getFormChoice() {
		return formChoice;
	}

	/**
	 * @return The existing form of the choice, <code>null</code> for a new
	 *         form or "Select later"
	 */
	public RepositoryEntry getChosenForm() {
		return chosenForm;
	}

	void setFormChoice(String formChoice, RepositoryEntry chosenForm) {
		this.formChoice = formChoice;
		this.chosenForm = chosenForm;
	}

	public RepositoryEntry getSearchedForm() {
		return searchedForm;
	}

	void setSearchedForm(RepositoryEntry searchedForm) {
		this.searchedForm = searchedForm;
	}

	/**
	 * @return The new scenario after "Finish", <code>null</code> before
	 */
	public Created getCreated() {
		return created;
	}

	/**
	 * @return The form of the new scenario, <code>null</code> to select it later
	 */
	public RepositoryEntry getCreatedForm() {
		return createdForm;
	}

	/**
	 * @return The fields that the AI left empty, <code>null</code> if the AI
	 *         did not write the scenario
	 */
	public List<String> getAiRefusedFields() {
		return aiRefusedFields;
	}

	void setResult(Created created, RepositoryEntry createdForm, List<String> aiRefusedFields) {
		this.created = created;
		this.createdForm = createdForm;
		this.aiRefusedFields = aiRefusedFields;
	}
}
