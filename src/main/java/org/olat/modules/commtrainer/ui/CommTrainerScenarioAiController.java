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
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Supplier;

import org.olat.core.commons.services.ai.model.AiUsageContext;
import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.form.flexible.FormItem;
import org.olat.core.gui.components.form.flexible.FormItemContainer;
import org.olat.core.gui.components.form.flexible.elements.FormLink;
import org.olat.core.gui.components.form.flexible.elements.TextAreaElement;
import org.olat.core.gui.components.form.flexible.impl.Form;
import org.olat.core.gui.components.form.flexible.impl.FormBasicController;
import org.olat.core.gui.components.form.flexible.impl.FormEvent;
import org.olat.core.gui.components.form.flexible.impl.FormLayoutContainer;
import org.olat.core.gui.components.form.flexible.impl.elements.FormLinkImpl;
import org.olat.core.gui.components.link.Link;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.util.StringHelper;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModel;
import org.olat.modules.commtrainer.manager.InstructionInputGuard;
import org.olat.modules.commtrainer.manager.ScenarioAiHelp;
import org.olat.modules.commtrainer.manager.ScenarioFinding;
import org.olat.modules.commtrainer.manager.ScenarioAiHelp.FileInput;
import org.olat.modules.commtrainer.manager.ScenarioAiHelp.HelpException;
import org.olat.modules.commtrainer.manager.ScenarioAiHelp.NextStep;
import org.olat.modules.commtrainer.manager.ScenarioAiHelp.QuestionAnswer;
import org.olat.modules.commtrainer.manager.ScenarioAiHelp.Request;
import org.olat.modules.commtrainer.manager.ScenarioAiReply.Draft;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.ui.ScenarioAiGuide.Input;
import org.olat.modules.commtrainer.ui.ScenarioAiGuide.Move;
import org.olat.modules.commtrainer.ui.ScenarioAiGuide.Step;
import org.olat.repository.RepositoryEntry;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The guide of the AI help in the step "Scenario" of the wizard "Create
 * scenario", embedded in the form of the step
 * ({@link CommTrainerCreateScenarioController}).
 * An adaptive guide ({@link ScenarioAiGuide}): the Author describes the
 * scenario and clicks "Start the AI help"; after the description and after each
 * answer the AI decides the next step ({@link ScenarioAiHelp#next}): one
 * question with a proposed answer, or done.
 * <p>
 * The dialog lists the description and every answered question with its
 * answer; the open question follows with its proposal: "Use the proposal",
 * "Another proposal", the field "Your own answer" with "Use my answer" and
 * "Proposal from my answer". "Change" opens an answered question again; a
 * changed answer discards the later questions. When the guide is complete,
 * "Next" of the wizard lets the AI write the scenario ({@link #doStartCreate}).
 * <p>
 * The wizard gives the model, the language and the medium
 * ({@link Settings}); this controller has the description and the guide.
 * It fires {@link Event#CHANGED_EVENT} when its step or its running call
 * changed, and {@link Event#DONE_EVENT} when the AI wrote the scenario
 * ({@link #getDraft()}).
 * <p>
 * The calls run on a virtual thread; while one runs, the guide shows the AI
 * pulse animation and a hidden link polls the result every
 * {@link #AI_POLL_DELAY_MS} ms (the pattern of the quiz block of the
 * content editor, <code>QuizEditorController</code>). The questions and
 * the proposals of the AI, the answers and the description are plain text,
 * escaped.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerScenarioAiController extends FormBasicController {

	/** The delay of the poll while an AI call runs */
	static final int AI_POLL_DELAY_MS = 1500;
	/** The longest wait for an AI call: its deadline is at most 90 s */
	private static final long AI_MAX_WAIT_MS = 120_000l;
	private static final String CHANGE_PREFIX = "ai_change_";

	/**
	 * The choices of the dialog for the AI help.
	 *
	 * @param model The communication model
	 * @param modelName The name of an own model, <code>null</code> else
	 * @param language The language code of the scenario
	 * @param medium The medium of the scenario
	 */
	public record Settings(CommunicationModel model, String modelName, String language, CommTrainerMedium medium) {
		//
	}

	private enum Call { NEXT, SUGGEST, CREATE }

	private TextAreaElement descriptionEl;
	private FormLink continueLink;
	private FormLayoutContainer listCont;
	private final List<FormLink> changeLinks = new ArrayList<>(ScenarioAiHelp.MAX_QUESTIONS);
	private FormLayoutContainer questionCont;
	private FormLink useProposalLink;
	private FormLink anotherProposalLink;
	private TextAreaElement answerEl;
	private FormLayoutContainer answerButtonsCont;
	private FormLink useAnswerLink;
	private FormLink draftProposalLink;
	private FormLink cancelChangeLink;
	private FormLayoutContainer laterCont;
	private FormLayoutContainer statusCont;
	private FormLayoutContainer guideButtonsCont;
	private FormLink nextQuestionLink;
	private FormLink createNowLink;
	private FormLink backToInputLink;
	private FormLayoutContainer createCont;
	private FormLink pollLink;

	private final Supplier<Settings> settingsSource;
	private final RepositoryEntry courseEntry;
	private final String nodeIdent;
	private final ScenarioAiGuide guide;
	/** The settings of the input of the guide */
	private Settings settings;
	/** true to put the focus on "Use the proposal" of a new question once */
	private boolean focusNewQuestion;

	/** The running call, at most one */
	private Call runningCall;
	private CompletableFuture<NextStep> nextFuture;
	private CompletableFuture<String> suggestFuture;
	private CompletableFuture<Draft> createFuture;
	private Request runningRequest;
	private long startedMillis;
	/** The message of the last failure and its call, <code>null</code> without one */
	private String error;
	private Call errorCall;

	private Draft draft;
	private Request draftRequest;

	@Autowired
	private ScenarioAiHelp scenarioAiHelp;

	/**
	 * @param rootForm The form of the dialog
	 * @param settingsSource Gives the model, the language and the medium of
	 *        the dialog, <code>null</code> after it marked a missing choice
	 * @param courseEntry The course, for the AI usage log
	 * @param nodeIdent The ident of the course element, for the AI usage log
	 */
	public CommTrainerScenarioAiController(UserRequest ureq, WindowControl wControl, Form rootForm,
			Supplier<Settings> settingsSource, RepositoryEntry courseEntry, String nodeIdent) {
		this(ureq, wControl, rootForm, new ScenarioAiGuide(), null, settingsSource, courseEntry, nodeIdent);
	}

	/**
	 * A guide that outlives this controller: the step "Scenario" of the
	 * wizard shows the same list again after "Back".
	 *
	 * @param rootForm The form of the dialog
	 * @param guide The guide with its input and its questions
	 * @param guideSettings The settings that the guide started with,
	 *        <code>null</code> before its start
	 * @param settingsSource Gives the model, the language and the medium of
	 *        the dialog, <code>null</code> after it marked a missing choice
	 * @param courseEntry The course, for the AI usage log
	 * @param nodeIdent The ident of the course element, for the AI usage log
	 */
	public CommTrainerScenarioAiController(UserRequest ureq, WindowControl wControl, Form rootForm,
			ScenarioAiGuide guide, Settings guideSettings, Supplier<Settings> settingsSource,
			RepositoryEntry courseEntry, String nodeIdent) {
		super(ureq, wControl, LAYOUT_VERTICAL, null, rootForm);
		this.guide = guide;
		this.settings = guide.input() == null ? null : guideSettings;
		this.settingsSource = settingsSource;
		this.courseEntry = courseEntry;
		this.nodeIdent = nodeIdent;
		initForm(ureq);
		if (guide.input() != null && guide.input().file() == null) {
			descriptionEl.setValue(guide.input().description());
		}
		if (guide.isOpen()) {
			answerEl.setValue(guide.text());
		}
		updateUI();
	}

	@Override
	protected void initForm(FormItemContainer formLayout, Controller listener, UserRequest ureq) {
		// the AI notice above the description, without provider and model
		area("ai_notice", "notice", formLayout);
		descriptionEl = uifactory.addTextAreaElement("ai_description", "scenario.ai.description",
				ScenarioAiHelp.MAX_DESCRIPTION_LENGTH, 8, -1, false, false, "", formLayout);
		descriptionEl.setElementCssClass("o_sel_commtrainer_create_ai_description");
		descriptionEl.setMandatory(true);
		descriptionEl.setHelpTextKey("scenario.ai.description.help", null);

		continueLink = uifactory.addFormLink("scenario.ai.continue", formLayout, Link.BUTTON);
		continueLink.setIconLeftCSS("o_icon o_icon-fw o_icon_ai");
		continueLink.setElementCssClass("o_sel_commtrainer_ai_continue");
		continueLink.setPrimary(true);

		// the description and the answered questions
		listCont = area("ai_list", "list", formLayout);
		for (int i = 0; i < ScenarioAiHelp.MAX_QUESTIONS; i++) {
			FormLink changeLink = uifactory.addFormLink(CHANGE_PREFIX + i, "scenario.ai.change", null, listCont,
					Link.BUTTON_XSMALL);
			changeLink.setIconLeftCSS("o_icon o_icon-fw o_icon_edit");
			changeLink.setElementCssClass("o_sel_commtrainer_ai_change");
			changeLink.setAriaLabel(translate("scenario.ai.change.aria", Integer.toString(i + 1)));
			changeLink.setUserObject(Integer.valueOf(i));
			changeLinks.add(changeLink);
		}

		// the open question
		questionCont = area("ai_question", "question", formLayout);
		useProposalLink = uifactory.addFormLink("scenario.ai.use.proposal", questionCont, Link.BUTTON);
		useProposalLink.setElementCssClass("o_sel_commtrainer_ai_use_proposal");
		useProposalLink.setPrimary(true);
		anotherProposalLink = uifactory.addFormLink("scenario.ai.another.proposal", questionCont, Link.BUTTON);
		anotherProposalLink.setIconLeftCSS("o_icon o_icon-fw o_icon_ai");
		anotherProposalLink.setElementCssClass("o_sel_commtrainer_ai_another_proposal");

		answerEl = uifactory.addTextAreaElement("ai_answer", "scenario.ai.answer", ScenarioAiHelp.MAX_ANSWER_LENGTH,
				4, -1, false, false, "", formLayout);
		answerEl.setElementCssClass("o_sel_commtrainer_ai_answer");
		answerEl.setHelpTextKey("scenario.ai.answer.help", null);

		answerButtonsCont = FormLayoutContainer.createButtonLayout("ai_answer_buttons", getTranslator());
		formLayout.add(answerButtonsCont);
		useAnswerLink = uifactory.addFormLink("scenario.ai.use.answer", answerButtonsCont, Link.BUTTON);
		useAnswerLink.setElementCssClass("o_sel_commtrainer_ai_use_answer");
		draftProposalLink = uifactory.addFormLink("scenario.ai.draft.proposal", answerButtonsCont, Link.BUTTON);
		draftProposalLink.setIconLeftCSS("o_icon o_icon-fw o_icon_ai");
		draftProposalLink.setElementCssClass("o_sel_commtrainer_ai_draft_proposal");
		cancelChangeLink = uifactory.addFormLink("scenario.ai.cancel.change", answerButtonsCont, Link.BUTTON);
		cancelChangeLink.setElementCssClass("o_sel_commtrainer_ai_cancel_change");

		// the questions after a changed one, discarded by a changed answer
		laterCont = area("ai_later", "later", formLayout);

		statusCont = area("ai_status", "status", formLayout);

		guideButtonsCont = FormLayoutContainer.createButtonLayout("ai_guide_buttons", getTranslator());
		formLayout.add(guideButtonsCont);
		nextQuestionLink = uifactory.addFormLink("scenario.ai.next.question", guideButtonsCont, Link.BUTTON);
		nextQuestionLink.setIconLeftCSS("o_icon o_icon-fw o_icon_ai");
		nextQuestionLink.setElementCssClass("o_sel_commtrainer_ai_next_question");
		createNowLink = uifactory.addFormLink("scenario.ai.create.now", guideButtonsCont, Link.BUTTON);
		createNowLink.setElementCssClass("o_sel_commtrainer_ai_create_now");
		createNowLink.setGhost(true);
		backToInputLink = uifactory.addFormLink("scenario.ai.back.description", guideButtonsCont, Link.BUTTON);
		backToInputLink.setElementCssClass("o_sel_commtrainer_ai_back_description");
		backToInputLink.setGhost(true);

		// placed by the dialog above its buttons
		createCont = FormLayoutContainer.createCustomFormLayout("ai_create", getTranslator(),
				velocity_root + "/comm_trainer_scenario_ai.html");
		createCont.setRootForm(mainForm);
		createCont.contextPut("aiArea", "create");
		pollLink = uifactory.addFormLink("ai_poll", "ai_poll", "", "", createCont, Link.NONTRANSLATED | Link.LINK_CUSTOM_CSS);
		pollLink.setElementCssClass("o_sel_commtrainer_ai_poll");
		// timer-driven link: never the warning about unsaved changes
		if (pollLink instanceof FormLinkImpl formLinkImpl) {
			formLinkImpl.getComponent().setSuppressDirtyFormWarning(true);
		}
	}

	private FormLayoutContainer area(String name, String area, FormItemContainer formLayout) {
		FormLayoutContainer cont = FormLayoutContainer.createCustomFormLayout(name, getTranslator(),
				velocity_root + "/comm_trainer_scenario_ai.html");
		cont.contextPut("aiArea", area);
		formLayout.add(cont);
		return cont;
	}

	/**
	 * @return The area of the creation with the poll: the dialog places it
	 *         above its buttons
	 */
	public FormItem getCreateItem() {
		return createCont;
	}

	/**
	 * @return true if the guide completes an imported file
	 */
	public boolean isFileMode() {
		return guide.input() != null && guide.input().file() != null;
	}

	/**
	 * @return The settings of the input of the guide, <code>null</code>
	 *         before the start
	 */
	public Settings getSettings() {
		return settings;
	}

	/**
	 * Forgets the guide of an imported file: another way or another file.
	 */
	public void resetFile() {
		if (isFileMode() && !isRunning()) {
			guide.reset();
			settings = null;
			updateUI();
		}
	}

	/**
	 * "Complete with AI help" or "Create the scenario from this text with AI
	 * help" of the import: the guide starts with the file in place of the
	 * description, at its list of questions. The same file and settings go
	 * on with their questions.
	 *
	 * @param current The model, the language and the medium
	 * @param file The known fields of the file, or its text
	 */
	public void doStartFromFile(UserRequest ureq, Settings current, FileInput file) {
		if (isRunning()) {
			return;
		}
		Input input = new Input(current.model().getKey(), current.modelName(), current.language(), current.medium(), "",
				file);
		boolean fresh = guide.start(input);
		guide.toQuestions();
		if (fresh) {
			settings = current;
			doStartNext(ureq);
		} else {
			doShow(ureq);
		}
	}

	/**
	 * @return The step of the guide
	 */
	public Step getStep() {
		return guide.step();
	}

	/**
	 * @return true if the guide is complete: the dialog shows the step
	 *         "Evaluation form" and "Create scenario with AI"
	 */
	public boolean isComplete() {
		return guide.isComplete();
	}

	/**
	 * @return true while a call of the AI runs
	 */
	public boolean isRunning() {
		return runningCall != null;
	}

	/**
	 * @return The input of the AI with the current list of the guide,
	 *         <code>null</code> before its start
	 */
	public Request getRequest() {
		return settings == null || guide.input() == null ? null : request(guide.pairs());
	}

	/**
	 * @return The scenario of the AI after {@link Event#DONE_EVENT}
	 */
	public Draft getDraft() {
		return draft;
	}

	/**
	 * @return The input of the scenario of the AI after
	 *         {@link Event#DONE_EVENT}
	 */
	public Request getDraftRequest() {
		return draftRequest;
	}

	/**
	 * @param visible true if the way of the AI help is selected
	 */
	public void setVisible(boolean visible) {
		flc.setVisible(visible);
		createCont.setVisible(visible);
		if (!visible && !isRunning() && guide.step() != Step.INPUT) {
			// another way: the guide starts again at its input, with its questions
			guide.toInput();
			updateUI();
		}
	}

	private void updateUI() {
		boolean running = isRunning();
		boolean input = guide.step() == Step.INPUT;
		boolean questions = !input;
		boolean open = questions && guide.isOpen();
		boolean changing = open && guide.isChanging();

		boolean fileMode = isFileMode();
		descriptionEl.setVisible(input && !fileMode);
		continueLink.setVisible(input && !fileMode);

		// the list ends before the open question, or with the last question
		List<QuestionAnswer> rows = guide.rows();
		int split = open ? guide.index() : rows.size();
		listCont.setVisible(questions);
		listCont.contextPut("aiDescription", guide.input() == null ? "" : guide.input().description());
		FileInput file = fileMode ? guide.input().file() : null;
		listCont.contextPut("aiFileText", Boolean.valueOf(file != null && file.isText()));
		listCont.contextPut("aiFileFields", Boolean.valueOf(file != null && !file.isText()));
		if (file != null && file.isText()) {
			listCont.contextPut("aiFileSummary", translate("scenario.ai.file.text", Integer.toString(file.sourceText().length())));
		} else if (file != null) {
			listCont.contextPut("aiFileSummary", translate("scenario.ai.file.fields", Integer.toString(file.knownFields().size())));
			listCont.contextPut("aiFileKnown", labels(file.knownFields(), file));
			listCont.contextPut("aiFileMissing", labels(file.missingFields(), file));
		}
		listCont.contextPut("aiRows", rows.subList(0, split));
		for (int i = 0; i < changeLinks.size(); i++) {
			changeLinks.get(i).setVisible(i < split && guide.isAnswered(i) && !changing && !running);
		}
		listCont.setDirty(true);

		questionCont.setVisible(open);
		answerEl.setVisible(open);
		answerButtonsCont.setVisible(open);
		cancelChangeLink.setVisible(changing);
		if (open) {
			questionCont.contextPut("aiProgress", translate("scenario.ai.progress",
					Integer.toString(guide.index() + 1), Integer.toString(ScenarioAiHelp.MAX_QUESTIONS)));
			questionCont.contextPut("aiQuestion", guide.question());
			questionCont.contextPut("aiProposal", guide.proposal());
			questionCont.contextPut("aiLaterCount", changing && guide.laterCount() > 0
					? Integer.toString(guide.laterCount()) : null);
		}
		questionCont.setDirty(true);
		useProposalLink.setFocus(open && focusNewQuestion);
		focusNewQuestion = false;

		laterCont.setVisible(changing && guide.laterCount() > 0);
		laterCont.contextPut("aiRows", changing ? rows.subList(guide.index() + 1, rows.size()) : List.of());
		laterCont.contextPut("aiLaterStart", Integer.valueOf(guide.index() + 2));
		laterCont.setDirty(true);

		statusCont.contextPut("aiRunning", Boolean.valueOf(runningCall == Call.NEXT || runningCall == Call.SUGGEST));
		statusCont.contextPut("aiWaitingLabel", translate(runningCall == Call.SUGGEST
				? "scenario.ai.waiting.proposal" : "scenario.ai.waiting.next"));
		statusCont.contextPut("aiError", errorCall == Call.NEXT || errorCall == Call.SUGGEST ? error : null);
		statusCont.contextPut("aiDiscardNote", Boolean.valueOf(input && guide.hasQuestions()));
		statusCont.contextPut("aiCompleteKey", completeKey());
		statusCont.contextPut("aiMaxQuestions", Integer.toString(ScenarioAiHelp.MAX_QUESTIONS));
		statusCont.setDirty(true);

		guideButtonsCont.setVisible(questions);
		nextQuestionLink.setVisible(questions && guide.needsNext() && !running);
		createNowLink.setVisible(questions && !guide.isComplete() && !changing);
		// an imported file: "Back" of the wizard goes to the file
		backToInputLink.setVisible(questions && !fileMode);

		createCont.contextPut("aiRunning", Boolean.valueOf(runningCall == Call.CREATE));
		createCont.contextPut("aiWaitingLabel", translate("scenario.ai.waiting.create"));
		createCont.contextPut("aiError", errorCall == Call.CREATE ? error : null);
		createCont.contextPut("aiPolling", Boolean.valueOf(running));
		createCont.contextPut("aiPollDelayMs", Integer.valueOf(AI_POLL_DELAY_MS));
		createCont.setDirty(true);

		for (FormItem item : new FormItem[] { descriptionEl, continueLink, useProposalLink, anotherProposalLink,
				answerEl, useAnswerLink, draftProposalLink, cancelChangeLink, nextQuestionLink, createNowLink,
				backToInputLink }) {
			item.setEnabled(!running);
		}
	}

	/**
	 * @return The labels of the fields as the form shows them, separated by
	 *         commas: text of OpenOlat, HTML
	 */
	private String labels(List<String> fields, FileInput file) {
		List<String> labels = new ArrayList<>(fields.size());
		for (String field : fields) {
			String label = CommTrainerInstructionsController.fieldLabel(getTranslator(), field, file.known(),
					file.known().medium());
			labels.add(label == null ? StringHelper.escapeHtml(field) : label);
		}
		return String.join(", ", labels);
	}

	/**
	 * @return The i18n key of the message of a complete guide, <code>null</code>
	 *         before
	 */
	private String completeKey() {
		if (!guide.isComplete()) {
			return null;
		}
		if (guide.isSufficient()) {
			return "scenario.ai.sufficient";
		}
		return guide.isCapReached() ? "scenario.ai.complete.cap" : "scenario.ai.complete";
	}

	@Override
	protected void formInnerEvent(UserRequest ureq, FormItem source, FormEvent event) {
		if (source == continueLink) {
			doContinue(ureq);
		} else if (source == useProposalLink) {
			doAnswer(ureq, guide.proposal());
		} else if (source == useAnswerLink) {
			if (validateAnswer(true)) {
				doAnswer(ureq, answerEl.getValue());
			}
		} else if (source == anotherProposalLink) {
			doStartSuggest(ureq, null);
		} else if (source == draftProposalLink) {
			if (validateAnswer(true)) {
				doStartSuggest(ureq, answerEl.getValue());
			}
		} else if (source == cancelChangeLink) {
			guide.cancelChange();
			doShow(ureq);
		} else if (source == nextQuestionLink) {
			if (!isRunning() && guide.needsNext()) {
				doStartNext(ureq);
			}
		} else if (source == createNowLink) {
			guide.createNow();
			doShow(ureq);
		} else if (source == backToInputLink) {
			guide.keepDraft(answerEl.getValue());
			guide.toInput();
			doShow(ureq);
		} else if (source instanceof FormLink link && link.getName().startsWith(CHANGE_PREFIX)
				&& link.getUserObject() instanceof Integer position) {
			guide.keepDraft(answerEl.getValue());
			if (!isRunning() && guide.change(position.intValue())) {
				doShow(ureq);
			}
		} else if (source == pollLink) {
			doPoll(ureq);
		}
		super.formInnerEvent(ureq, source, event);
	}

	@Override
	protected void formOK(UserRequest ureq) {
		// the dialog submits: it calls doContinue() or doStartCreate()
	}

	/**
	 * Shows the state of the guide with the answer of the open question in
	 * the field, and tells the dialog.
	 */
	private void doShow(UserRequest ureq) {
		error = null;
		errorCall = null;
		if (guide.isOpen()) {
			answerEl.setValue(guide.text());
			answerEl.clearError();
		}
		updateUI();
		fireEvent(ureq, Event.CHANGED_EVENT);
	}

	/**
	 * "Continue": the same input goes on with its questions, a new or a
	 * changed input asks the AI for the first step.
	 */
	public void doContinue(UserRequest ureq) {
		if (isRunning()) {
			return;
		}
		Settings current = settingsSource.get();
		boolean descriptionOk = validateDescription();
		if (current == null || !descriptionOk) {
			return;
		}
		Input input = new Input(current.model().getKey(), current.modelName(), current.language(), current.medium(),
				descriptionEl.getValue());
		if (guide.start(input)) {
			settings = current;
			doStartNext(ureq);
		} else {
			doShow(ureq);
		}
	}

	/**
	 * "Use the proposal" or "Use my answer": the answer goes into the guide,
	 * then the next step of the AI, the open new question or the creation.
	 */
	private void doAnswer(UserRequest ureq, String answer) {
		if (isRunning()) {
			return;
		}
		Move move = guide.answer(answer);
		if (move == Move.ASK_NEXT) {
			doStartNext(ureq);
		} else {
			doShow(ureq);
		}
	}

	/**
	 * @return true if the description is there and fits its limit
	 */
	public boolean validateDescription() {
		descriptionEl.clearError();
		String description = descriptionEl.getValue();
		if (!StringHelper.containsNonWhitespace(description)) {
			descriptionEl.setErrorKey("form.legende.mandatory");
			return false;
		}
		if (description.length() > ScenarioAiHelp.MAX_DESCRIPTION_LENGTH) {
			descriptionEl.setErrorKey("form.error.toolong", Integer.toString(ScenarioAiHelp.MAX_DESCRIPTION_LENGTH));
			return false;
		}
		return validAuthorText(descriptionEl, description);
	}

	/**
	 * A text of the Author for the AI help has no invisible character, no
	 * HTML markup and no phrase that tries to cancel the instructions.
	 *
	 * @return true if the text passes, else false with the error at the element
	 */
	private static boolean validAuthorText(TextAreaElement el, String text) {
		ScenarioFinding finding = InstructionInputGuard.checkAuthorText(text);
		if (finding != null) {
			el.setErrorKey(finding.messageKey(), finding.argsArray());
			return false;
		}
		return true;
	}

	/**
	 * @param mandatory true if the answer must not be empty
	 * @return true if the own answer fits its limit
	 */
	private boolean validateAnswer(boolean mandatory) {
		answerEl.clearError();
		String answer = answerEl.getValue();
		if (mandatory && !StringHelper.containsNonWhitespace(answer)) {
			answerEl.setErrorKey("scenario.ai.answer.empty");
			return false;
		}
		if (answer != null && answer.length() > ScenarioAiHelp.MAX_ANSWER_LENGTH) {
			answerEl.setErrorKey("form.error.toolong", Integer.toString(ScenarioAiHelp.MAX_ANSWER_LENGTH));
			return false;
		}
		return validAuthorText(answerEl, answer);
	}

	private Request request(List<QuestionAnswer> pairs) {
		Input input = guide.input();
		return new Request(settings.model(), settings.modelName(), input.language(), input.medium(),
				input.description(), pairs, getLocale().getLanguage(), getLocale().getCountry(), input.file());
	}

	private void doStartNext(UserRequest ureq) {
		Request request = request(guide.pairs());
		try {
			nextFuture = scenarioAiHelp.startNext(getIdentity(), request, usageContext());
			started(Call.NEXT, request);
		} catch (HelpException e) {
			failed(Call.NEXT, e);
		}
		updateUI();
		fireEvent(ureq, Event.CHANGED_EVENT);
	}

	/**
	 * "Another proposal" or "Proposal from my answer" for the open question.
	 * The text of the Author in the field stays.
	 *
	 * @param authorDraft The own answer as input of the proposal,
	 *        <code>null</code> for another proposal
	 */
	private void doStartSuggest(UserRequest ureq, String authorDraft) {
		if (isRunning() || !guide.isOpen()) {
			return;
		}
		Request request = request(guide.earlierPairs());
		try {
			suggestFuture = scenarioAiHelp.startSuggest(getIdentity(), request, guide.question(), guide.proposal(),
					authorDraft, usageContext());
			started(Call.SUGGEST, request);
		} catch (HelpException e) {
			failed(Call.SUGGEST, e);
		}
		updateUI();
		fireEvent(ureq, Event.CHANGED_EVENT);
	}

	/**
	 * "Create scenario with AI" of a complete guide.
	 */
	public void doStartCreate(UserRequest ureq) {
		if (isRunning() || !guide.isComplete()) {
			return;
		}
		Request request = request(guide.pairs());
		try {
			createFuture = scenarioAiHelp.startCreate(getIdentity(), request, usageContext());
			started(Call.CREATE, request);
		} catch (HelpException e) {
			failed(Call.CREATE, e);
		}
		updateUI();
		fireEvent(ureq, Event.CHANGED_EVENT);
	}

	private void started(Call call, Request request) {
		runningCall = call;
		runningRequest = request;
		startedMillis = System.currentTimeMillis();
		error = null;
		errorCall = null;
	}

	private void failed(Call call, Throwable e) {
		error = errorText(e);
		errorCall = call;
	}

	private AiUsageContext usageContext() {
		return ScenarioAiHelp.usageContext(getIdentity(), courseEntry, nodeIdent, getLocale());
	}

	/**
	 * The tick of the poll: takes the result of a finished call. A result
	 * after {@link #AI_MAX_WAIT_MS} is not used any more.
	 */
	private void doPoll(UserRequest ureq) {
		Call call = runningCall;
		if (call == null) {
			updateUI();
			return;
		}
		CompletableFuture<?> future = switch (call) {
			case NEXT -> nextFuture;
			case SUGGEST -> suggestFuture;
			case CREATE -> createFuture;
		};
		if (future == null || !future.isDone()) {
			if (System.currentTimeMillis() - startedMillis > AI_MAX_WAIT_MS) {
				clearRunning();
				error = translate("scenario.ai.error.timeout");
				errorCall = call;
			}
			updateUI();
			fireEvent(ureq, Event.CHANGED_EVENT);
			return;
		}

		Request request = runningRequest;
		clearRunning();
		try {
			switch (call) {
				case NEXT -> {
					NextStep next = (NextStep)future.join();
					if (next.done()) {
						guide.finish();
					} else {
						guide.addQuestion(next.question(), next.proposal());
						focusNewQuestion = true;
					}
					doShow(ureq);
					return;
				}
				case SUGGEST -> guide.setProposal((String)future.join());
				case CREATE -> {
					draft = (Draft)future.join();
					draftRequest = request;
					updateUI();
					fireEvent(ureq, Event.DONE_EVENT);
					return;
				}
			}
		} catch (CompletionException e) {
			failed(call, e.getCause());
		}
		updateUI();
		fireEvent(ureq, Event.CHANGED_EVENT);
	}

	private void clearRunning() {
		runningCall = null;
		runningRequest = null;
		nextFuture = null;
		suggestFuture = null;
		createFuture = null;
	}

	/**
	 * @return The message for the Author, never a text of the AI
	 */
	private String errorText(Throwable e) {
		if (!(e instanceof HelpException helpException)) {
			return translate("scenario.ai.error.failed");
		}
		return switch (helpException.getFailure()) {
			case DISABLED -> translate("error.ai.disabled");
			case LIMIT -> translate("scenario.ai.error.limit", Integer.toString(scenarioAiHelp.getMaxCallsPerDay()));
			case RUNNING -> translate("scenario.ai.error.running");
			case BUSY -> translate("error.ai.busy");
			case TIMEOUT -> translate("scenario.ai.error.timeout");
			case REFUSED -> translate("scenario.ai.error.refused");
			case TOO_LONG -> translate("scenario.ai.error.too.long");
			case FAILED -> translate("scenario.ai.error.failed");
		};
	}
}
