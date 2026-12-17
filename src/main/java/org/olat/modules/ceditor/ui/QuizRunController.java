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
package org.olat.modules.ceditor.ui;

import java.io.File;
import java.net.URI;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.olat.core.commons.persistence.DB;
import org.olat.core.commons.services.ai.AiFeature;
import org.olat.core.commons.services.ai.AiModule;
import org.olat.core.commons.services.ai.AiUserPreference;
import org.olat.core.commons.services.ai.AiUserPreferenceService;
import org.olat.core.commons.services.ai.essay.AiOverloadedException;
import org.olat.core.commons.services.ai.essay.AiRateLimitExceededException;
import org.olat.core.commons.services.ai.essay.EssayAiCorrection;
import org.olat.core.commons.services.ai.essay.EssayAiCorrectionService;
import org.olat.core.commons.services.ai.essay.EssayAiGrading;
import org.olat.core.commons.services.ai.essay.EssayAiGradingFileStore;
import org.olat.core.commons.services.ai.essay.FormativeFeedback;
import org.olat.core.commons.services.ai.ui.AiCorrectionConsentController;
import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.Component;
import org.olat.core.gui.components.form.flexible.FormItem;
import org.olat.core.gui.components.form.flexible.elements.FormLink;
import org.olat.core.gui.components.image.ImageComponent;
import org.olat.core.gui.components.link.Link;
import org.olat.core.gui.components.link.LinkFactory;
import org.olat.core.gui.components.progressbar.ProgressBar;
import org.olat.core.gui.components.progressbar.ProgressBar.BarColor;
import org.olat.core.gui.components.progressbar.ProgressBar.RenderSize;
import org.olat.core.gui.components.progressbar.ProgressBarFactory;
import org.olat.core.gui.components.velocity.VelocityContainer;
import org.olat.core.gui.components.widget.FigureWidget;
import org.olat.core.gui.components.widget.WidgetFactory;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.control.controller.BasicController;
import org.olat.core.gui.control.generic.closablewrapper.CloseableModalController;
import org.olat.core.gui.util.SyntheticUserRequest;
import org.olat.core.util.StringHelper;
import org.olat.core.util.UserSession;
import org.olat.core.util.prefs.Preferences;
import org.olat.ims.qti21.AssessmentItemSession;
import org.olat.ims.qti21.AssessmentSessionAuditLogger;
import org.olat.ims.qti21.AssessmentTestSession;
import org.olat.ims.qti21.OutcomesAssessmentItemListener;
import org.olat.ims.qti21.QTI21DeliveryOptions;
import org.olat.ims.qti21.QTI21Service;
import org.olat.ims.qti21.manager.audit.DefaultAssessmentSessionAuditLogger;
import org.olat.ims.qti21.model.QTI21QuestionType;
import org.olat.ims.qti21.ui.AssessmentItemDisplayController;
import org.olat.ims.qti21.ui.QTIWorksAssessmentItemEvent;
import org.olat.ims.qti21.ui.ResponseInput;
import org.olat.modules.assessment.AssessmentEntry;
import org.olat.modules.assessment.AssessmentService;
import org.olat.modules.assessment.model.AssessmentRunStatus;
import org.olat.modules.ceditor.PageRunElement;
import org.olat.modules.ceditor.manager.ContentEditorQti;
import org.olat.modules.ceditor.manager.EssayGenerationQuizPartSinkImpl;
import org.olat.modules.ceditor.model.QuizQuestion;
import org.olat.modules.ceditor.model.QuizSettings;
import org.olat.modules.ceditor.model.jpa.QuizPart;
import org.olat.modules.ceditor.ui.event.ChangePartEvent;
import org.olat.modules.cemedia.MediaVersion;
import org.olat.modules.cemedia.manager.MediaDAO;
import org.olat.repository.RepositoryEntry;
import org.springframework.beans.factory.annotation.Autowired;

import uk.ac.ed.ph.jqtiplus.node.item.AssessmentItem;
import uk.ac.ed.ph.jqtiplus.node.item.interaction.EndAttemptInteraction;
import uk.ac.ed.ph.jqtiplus.node.result.SessionStatus;
import uk.ac.ed.ph.jqtiplus.resolution.ResolvedAssessmentItem;
import uk.ac.ed.ph.jqtiplus.state.ItemSessionState;
import uk.ac.ed.ph.jqtiplus.types.Identifier;

/**
 * Initial date: 2024-03-11<br>
 *
 * @author cpfranger, christoph.pfranger@frentix.com, <a href="https://www.frentix.com">https://www.frentix.com</a>
 */
public class QuizRunController extends BasicController implements PageRunElement, OutcomesAssessmentItemListener {

	private final VelocityContainer mainVC;
	private AssessmentEntry assessmentEntry;
	private QuizPart quizPart;
	private final boolean editable;
	private Link startButton;
	private Link retryButton;
	private State state = State.intro;
	private AssessmentItemDisplayController assessmentItemDisplayController;
	private final AssessmentSessionAuditLogger candidateAuditLogger = new DefaultAssessmentSessionAuditLogger();
	private final RepositoryEntry entry;
	private final String subIdent;
	private int questionIndex = 0;
	private ProgressBar progressBar;
	private Map<String, Boolean> questionPassedState = new HashMap<>();
	// Question id -> key of an AI correction still running when the person left the question
	private final Map<String, Long> pendingAiCorrections = new HashMap<>();
	private QuizQuestion currentQuizQuestion;

	/** Poll cadence for essay AI correction (matches {@link #updateQuizUI()},
	 *  which sets {@code aiCorrectionPollDelayMs} to the same value). */
	private static final int AI_CORRECTION_POLL_DELAY_MS = 2000;
	/** Async AI correction — per-question state. Reset on each new question. */
	private Long aiCorrectionKey;
	/** Maximum poll attempts before the UI gives up. Derived once per
	 *  controller instance from the admin-configured
	 *  {@link AiModule#getEssayGradingTimeoutSeconds()}, rounded up to the
	 *  next full poll tick so the UI never gives up before the server-side
	 *  grading timeout does. */
	private final int maxPollAttempts;
	/** Poll attempt at which the UI switches from the generic "waiting"
	 *  message to a "taking longer than usual" hint (≈ 10 s at the 2-s
	 *  cadence), while grading is still PENDING/RUNNING. */
	private static final int SLOW_GRADING_HINT_POLL_ATTEMPTS = 5;
	/** Poll attempt at which the UI switches to the "several minutes" hint
	 *  for genuinely long waits (≈ 60 s at the 2-s cadence), while grading
	 *  is still PENDING/RUNNING. */
	private static final int LONG_GRADING_HINT_POLL_ATTEMPTS = 30;
	/** Generation poll cadence (matches QuizEditorController for parity). */
	private static final int AI_GEN_POLL_DELAY_MS = 3000;
	private static final int MAX_AI_GEN_POLL_ATTEMPTS = 90;
	private Link aiGenerationPollLink;
	private int aiGenerationPollAttempts = 0;
	private boolean aiGenerationPollTimedOut = false;
	/** Threshold (inclusive) above which an AI-graded essay counts as
	 *  passed in the final quiz summary. Aligned with the assessment-bucket
	 *  boundaries (50 = "mittelmässig" and above). */
	private static final int AI_CORRECTION_PASS_THRESHOLD_PERCENT = 50;
	private int aiCorrectionPollAttempts = 0;
	/** Hidden link clicked by a JS setTimeout to re-dispatch a poll. */
	private Link aiCorrectionPollLink;
	/** Question identifier the in-flight AI correction belongs to. We snapshot
	 *  it at trigger time because by the time the polling tick runs the
	 *  current quiz question may have advanced. */
	private String aiCorrectionForQuestionId;
	/** Flattened view map rendered by quiz_run.html when feedback is ready. */
	private Map<String, Object> aiCorrectionFeedbackView;
	private String aiCorrectionError;
	private boolean aiCorrectionVisible;
	/** Set once {@link #SLOW_GRADING_HINT_POLL_ATTEMPTS} is crossed while
	 *  grading is still PENDING/RUNNING, to switch the overlay message. */
	private boolean aiCorrectionSlowHint;
	/** Set once {@link #LONG_GRADING_HINT_POLL_ATTEMPTS} is crossed while
	 *  grading is still PENDING/RUNNING, to switch the overlay message. */
	private boolean aiCorrectionLongHint;

	/**
	 * The consent dialog of the AI correction and its decision for this run.
	 * {@code null} means "not asked yet", so the stored preference of the person
	 * decides. The decision fails closed: it is set to {@code FALSE} before the
	 * dialog opens and when a synthetic request rebuilds a run that would have
	 * asked. The three buttons of the dialog overwrite it with the answer of the
	 * person.
	 */
	private AiCorrectionConsentController aiConsentCtrl;
	private CloseableModalController cmc;
	private Boolean aiCorrectionAllowedForRun;
	/**
	 * The GUI preferences of the session. Kept as a field so that the scan for a
	 * stored preference, the write of "Always allow" and the gate of every answer
	 * work on one and the same Preferences object of this session.
	 */
	private final Preferences guiPrefs;

	@Autowired
	private ContentEditorQti contentEditorQti;
	@Autowired
	private QTI21Service qtiService;
	@Autowired
	private AssessmentService assessmentService;
	@Autowired
	private MediaDAO mediaDAO;
	@Autowired
	private EssayAiGradingFileStore essayAiGradingFileStore;
	@Autowired
	private EssayAiCorrectionService essayAiCorrectionService;
	@Autowired
	private AiModule aiModule;
	@Autowired
	private AiUserPreferenceService aiUserPreferenceService;
	@Autowired
	private DB db;

	public QuizRunController(UserRequest ureq, WindowControl wControl, QuizPart quizPart, boolean editable,
							 RepositoryEntry entry, String subIdent) {
		super(ureq, wControl);
		this.quizPart = quizPart;
		UserSession usess = ureq.getUserSession();
		this.guiPrefs = usess == null ? null : usess.getGuiPreferences();
		questionIndex = 0;
		this.editable = editable;
		this.entry = entry;
		this.subIdent = StringHelper.containsNonWhitespace(subIdent) ? subIdent + "_" + quizPart.getId() : "";
		this.maxPollAttempts = (int) Math.ceil(aiModule.getEssayGradingTimeoutSeconds() * 1000.0 / AI_CORRECTION_POLL_DELAY_MS);

		if (this.entry != null && StringHelper.containsNonWhitespace(this.subIdent)) {
			assessmentEntry = assessmentService.getOrCreateAssessmentEntry(getIdentity(), null, entry,
					this.subIdent, Boolean.FALSE, entry, false);
		}

		mainVC = createVelocityContainer("quiz_run");
		mainVC.setElementCssClass("o_quiz_run_element_css_class");
		setBlockLayoutClass(quizPart.getSettings());
		putInitialPanel(mainVC);

		AssessmentRunStatus runStatus = assessmentEntry != null ? assessmentEntry.getCurrentRunStatus() : null;
		if (runStatus != null) {
			switch (runStatus) {
				case running -> doStart(ureq);
				case done -> {
					initQuestionPassedStates();
					doShowResult(ureq);
				}
				default -> updateUI(ureq);
			}
		} else {
			updateUI(ureq);
		}
	}

	private void initQuestionPassedStates() {
		questionPassedState = new HashMap<>();
		// Build a lookup of question id -> whether it uses manual grading so
		// essays (etc.) are not falsely marked as failed on resume (they always
		// score 0 since there is no automatic correctness check).
		Map<String, Boolean> manualIds = new HashMap<>();
		List<QuizQuestion> configured = quizPart.getSettings().getQuestions();
		if (configured != null) {
			for (QuizQuestion q : configured) {
				if (q != null && StringHelper.containsNonWhitespace(q.getId())) {
					manualIds.put(q.getId(), isManuallyGradedType(q));
				}
			}
		}
		AssessmentTestSession lastSession = qtiService.getResumableAssessmentItemsSession(getIdentity(),
				null, entry, subIdent, entry, false);
		if (lastSession != null) {
			List<AssessmentItemSession> itemSessions = qtiService.getAssessmentItemSessions(lastSession);
			for (AssessmentItemSession itemSession : itemSessions) {
				int score = itemSession.getScore() != null ? itemSession.getScore().intValue() : 0;
				// The external reference holds the quiz question id, the same key
				// as outcomes(...) and the AI correction use (OO-9938).
				String itemId = StringHelper.containsNonWhitespace(itemSession.getExternalRefIdentifier())
						? itemSession.getExternalRefIdentifier() : itemSession.getAssessmentItemIdentifier();
				if (StringHelper.containsNonWhitespace(itemId)) {
					boolean manual = Boolean.TRUE.equals(manualIds.get(itemId));
					boolean passed = manual || score > 0;
					if (manual) {
						// An AI-corrected essay counts with its AI score, like
						// during the run.
						FormativeFeedback feedback = essayAiCorrectionService
								.getLatestFeedback(itemSession.getKey(), getIdentity());
						if (feedback != null) {
							passed = isAiPassed(feedback);
						}
					}
					questionPassedState.put(itemId, passed);
				}
			}
		}
	}

	private void setBlockLayoutClass(QuizSettings quizSettings) {
		mainVC.contextPut("blockLayoutClass", BlockLayoutClassFactory.buildClass(quizSettings, false));
	}

	private void updateUI(UserRequest ureq) {
		mainVC.contextPut("state", state.name());

		switch (state) {
			case intro -> updateIntroUI(ureq);
			case quiz -> updateQuizUI();
			case result -> updateResultUI(ureq);
		}
	}

	private void updateIntroUI(UserRequest ureq) {
		updateImage(ureq);

		mainVC.contextPut("quizOutcomeClass", "");
		String rawTitle = quizPart.getSettings().getTitle();
		// The partial states are author information only: the run view treats
		// them like a normal quiz, with the marker removed from the title.
		String aiState = EssayGenerationQuizPartSinkImpl.getAiState(rawTitle);
		String displayTitle = EssayGenerationQuizPartSinkImpl.stripAiMarker(rawTitle);
		if ("generating".equals(aiState) && aiGenerationPollTimedOut) {
			// Client-side poll cap reached: render the stalled hint without the
			// poll link so the JS interval self-clears. The job may still finish
			// server-side; reloading the page resumes polling.
			aiState = "stalled";
		}
		boolean aiBusy = "generating".equals(aiState) || "stalled".equals(aiState);
		// A failed generation leaves the quiz without questions — starting it
		// would be a silent no-op, so hide the button in that state.
		boolean failedEmpty = "failed".equals(aiState)
				&& quizPart.getSettings().getQuestions().isEmpty();
		mainVC.contextPut("aiState", aiState);
		mainVC.contextPut("title", displayTitle);
		mainVC.contextPut("description", substituteVariables(quizPart.getSettings().getDescription()));
		startButton = LinkFactory.createButton("quiz.start", mainVC, this);
		startButton.setIconLeftCSS("o_icon o_icon-fw o_icon_play");
		startButton.setPrimary(true);
		startButton.setEnabled(!editable && !aiBusy && !failedEmpty);
		startButton.setVisible(!aiBusy && !failedEmpty);
		startButton.setTitle("quiz.start");
		startButton.setAriaLabel("quiz.start");
		mainVC.put("quiz.start", startButton);

		// Generation-state polling: while the marker is still on the title,
		// re-fetch the QuizPart from DB on every tick and re-render so the
		// page editor preview reflects completion as soon as the async job
		// finishes. Idempotent — once the marker is gone the link is dropped
		// from the DOM and the JS interval auto-clears.
		if ("generating".equals(aiState)) {
			if (aiGenerationPollLink == null) {
				aiGenerationPollLink = LinkFactory.createCustomLink(
						"ai.generation.poll", "ai.generation.poll", "",
						Link.NONTRANSLATED | Link.LINK_CUSTOM_CSS, mainVC, this);
				aiGenerationPollLink.setCustomDisplayText("");
				aiGenerationPollLink.setElementCssClass("o_ai_generation_poll");
				// The link is "clicked" by a JS timer, not the user — it must
				// never trigger the unsaved-form-data warning of a form the
				// user has open at the same time (e.g. the import dialog).
				aiGenerationPollLink.setSuppressDirtyFormWarning(true);
			}
			mainVC.contextPut("aiGenerationPollDelayMs", Integer.valueOf(AI_GEN_POLL_DELAY_MS));
		} else {
			mainVC.contextPut("aiGenerationPollDelayMs", Integer.valueOf(0));
		}
	}

	private void updateImage(UserRequest ureq) {
		if (quizPart.getBackgroundImageMedia() != null && quizPart.getBackgroundImageMediaVersion() != null) {
			MediaVersion updatedMediaVersion = mediaDAO.loadVersionByKey(quizPart.getBackgroundImageMediaVersion().getKey());
			if (mainVC.getComponent("image") == null) {
				mainVC.put("image", ComponentsFactory.getImageComponent(ureq, updatedMediaVersion));
			} else if (mainVC.getComponent("image") instanceof ImageComponent existingImageComponent) {
				String existingPath = existingImageComponent.getMedia().getRelPath();
				if (!existingPath.endsWith(updatedMediaVersion.getRootFilename())) {
					mainVC.put("image", ComponentsFactory.getImageComponent(ureq, updatedMediaVersion));
				}
			}
		}
	}

	private void updateQuizUI() {
		mainVC.contextPut("questionNumber", questionIndex + 1);
		mainVC.contextPut("questionIndex", questionIndex);
		mainVC.contextPut("numberOfQuestions", getNumberOfQuestions());

		updateProgressBar();
		ProgressBarFactory.setValue(progressBar, questionIndex + 1, BarColor.neutral);

		// AI correction state → template flags. Only one of the three blocks
		// is rendered at a time (overlay while pending, feedback on done,
		// error on timeout/fail). All three stay empty for manual essays.
		mainVC.contextPut("aiCorrectionVisible", aiCorrectionVisible);
		mainVC.contextPut("aiCorrectionFeedback", aiCorrectionFeedbackView);
		mainVC.contextPut("aiCorrectionError", aiCorrectionError);
		mainVC.contextPut("aiCorrectionSlowHint", aiCorrectionSlowHint);
		mainVC.contextPut("aiCorrectionLongHint", aiCorrectionLongHint);
		mainVC.contextPut("aiCorrectionWaitingLabel", translate(aiCorrectionLongHint
				? "ai.essay.correction.longrunning" : aiCorrectionSlowHint
				? "ai.essay.correction.stillrunning" : "ai.essay.correction.waiting"));
		if (aiCorrectionVisible) {
			if (aiCorrectionPollLink == null) {
				aiCorrectionPollLink = LinkFactory.createCustomLink(
						"ai.correction.poll", "ai.correction.poll", "",
						Link.NONTRANSLATED | Link.LINK_CUSTOM_CSS, mainVC, this);
				aiCorrectionPollLink.setCustomDisplayText("");
				aiCorrectionPollLink.setElementCssClass("o_essay_ai_correction_poll");
				// Timer-driven link — must not trigger the dirty-form warning.
				aiCorrectionPollLink.setSuppressDirtyFormWarning(true);
			}
			mainVC.contextPut("aiCorrectionPollDelayMs", Integer.valueOf(AI_CORRECTION_POLL_DELAY_MS));
		} else {
			mainVC.contextPut("aiCorrectionPollDelayMs", Integer.valueOf(0));
		}
	}

	private void updateProgressBar() {
		if (progressBar == null) {
			progressBar = ProgressBarFactory.createProgressBar("progressBar", mainVC, getLocale());
			progressBar.setMax(getNumberOfQuestions());
			progressBar.setRenderSize(RenderSize.small);
			progressBar.setAriaHidden(true);
		}
	}

	private void updateResultUI(UserRequest ureq) {
		updateImage(ureq);
		mainVC.contextPut("quizOutcomeClass", "");
		mainVC.contextPut("title", EssayGenerationQuizPartSinkImpl.stripAiMarker(quizPart.getSettings().getTitle()));
		retryButton = LinkFactory.createButton("quiz.retry", mainVC, this);
		retryButton.setIconLeftCSS("o_icon o_icon-fw o_icon_retry");
		retryButton.setPrimary(true);
		retryButton.setTitle("quiz.retry");
		retryButton.setAriaLabel("quiz.retry");
		updateProgressBar();
		ProgressBarFactory.setValue(progressBar, getNumberOfPassedQuestions(), BarColor.neutral);
		
		FigureWidget figures = WidgetFactory.createFigureWidget("quiz.figures", mainVC, translate("quiz.your.result"), "o_icon_score");
		figures.setValue(String.valueOf(getNumberOfPassedQuestions()));
		figures.setDesc(translate("quiz.figures.desc", String.valueOf(getNumberOfQuestions())));
		figures.setAdditionalComp(progressBar);
		figures.setAdditionalCssClass("o_widget_progress");
	}

	private String substituteVariables(String text) {
		if (!StringHelper.containsNonWhitespace(text)) {
			return text;
		}
		return text.replace("$numberOfQuestions", "" + getNumberOfQuestions());
	}

	int getNumberOfQuestions() {
		List<QuizQuestion> quizQuestions = quizPart.getSettings().getQuestions();
		if (quizQuestions == null) {
			return 0;
		}
		return quizQuestions.size();
	}

	int getNumberOfPassedQuestions() {
		int nbOfPassedQuestions = 0;
		for (String key : questionPassedState.keySet()) {
			if (questionPassedState.get(key)) {
				nbOfPassedQuestions++;
			}
		}
		return nbOfPassedQuestions;
	}

	@Override
	protected void event(UserRequest ureq, Controller source, Event event) {
		if (event instanceof ChangePartEvent changePartEvent) {
			if (changePartEvent.getElement() instanceof QuizPart updatedQuizPart) {
				quizPart = updatedQuizPart;
				setBlockLayoutClass(quizPart.getSettings());
				// The part changed, the run starts over: ask again.
				aiCorrectionAllowedForRun = null;
				reset();
				updateUI(ureq);
			}
		} else if (aiConsentCtrl == source) {
			cmc.deactivate();
			cleanUp();
			if (event == AiCorrectionConsentController.ALLOW_ALWAYS_EVENT) {
				aiUserPreferenceService.set(guiPrefs, AiFeature.EssayGrading, AiUserPreference.ON);
				aiCorrectionAllowedForRun = Boolean.TRUE;
			} else if (event == AiCorrectionConsentController.ALLOW_ONCE_EVENT) {
				aiCorrectionAllowedForRun = Boolean.TRUE;
			} else {
				aiCorrectionAllowedForRun = Boolean.FALSE;
			}
		} else if (cmc == source) {
			// Closed with the X or with Escape: counts as "Not now".
			aiCorrectionAllowedForRun = Boolean.FALSE;
			cleanUp();
		} else if (assessmentItemDisplayController == source) {
			if (event instanceof QTIWorksAssessmentItemEvent qtiWorksAssessmentItemEvent) {
				if (QTIWorksAssessmentItemEvent.Event.next.name().equals(qtiWorksAssessmentItemEvent.getCommand())) {
					doNext(ureq);
				} else if (QTIWorksAssessmentItemEvent.Event.showSolution.name().equals(qtiWorksAssessmentItemEvent.getCommand())) {
					mainVC.contextPut("quizOutcomeClass", "o_correct");
				}
			}
		}
	}

	@Override
	protected void event(UserRequest ureq, Component source, Event event) {
		if (startButton == source) {
			updateRunStatus(AssessmentRunStatus.running);
			doStart(ureq);
			updateUI(ureq);
		} else if (retryButton == source) {
			// A retry is a new run: the consent of the previous run does not carry over.
			aiCorrectionAllowedForRun = null;
			reset();
			doStart(ureq);
			updateUI(ureq);
		} else if (aiCorrectionPollLink != null && source == aiCorrectionPollLink) {
			doPollAiCorrection();
		} else if (aiGenerationPollLink != null && source == aiGenerationPollLink) {
			doPollAiGeneration(ureq);
		}
	}

	/**
	 * Generation poll tick — re-fetches the QuizPart from DB and re-renders
	 * if the {@code [AI:generating]} marker is still on its title. Stops at
	 * {@link #MAX_AI_GEN_POLL_ATTEMPTS} as a defensive client-side cap.
	 * Mirrors the pattern in {@link QuizEditorController}.
	 */
	private void doPollAiGeneration(UserRequest ureq) {
		aiGenerationPollAttempts++;
		QuizPart fresh = db.getCurrentEntityManager().find(QuizPart.class, quizPart.getKey());
		if (fresh != null) {
			quizPart = fresh;
		}
		String rawTitle = quizPart.getSettings().getTitle();
		boolean stillGenerating = rawTitle != null
				&& rawTitle.startsWith(EssayGenerationQuizPartSinkImpl.GENERATING_TITLE_MARKER);
		if (stillGenerating && aiGenerationPollAttempts >= MAX_AI_GEN_POLL_ATTEMPTS) {
			// Client-side cap: stop polling but don't fake a failure — the job
			// may legitimately still be running on the batch queue. The stalled
			// state renders without the poll link, so the JS interval clears.
			aiGenerationPollTimedOut = true;
			updateUI(ureq);
			mainVC.setDirty(true);
		} else if (stillGenerating) {
			// Suppress repaint — interval keeps firing on its own schedule.
			mainVC.setDirty(false);
		} else {
			updateUI(ureq);
			mainVC.setDirty(true);
		}
	}

	/**
	 * Poll tick — invoked by the hidden {@code poll} link which is
	 * re-clicked via a JS {@code setTimeout} on every render while the
	 * overlay is visible. Stops after {@link #maxPollAttempts} ticks,
	 * derived from the admin-configured
	 * {@link AiModule#getEssayGradingTimeoutSeconds()} so the client-side
	 * cap always covers the actual server-side grading timeout.
	 */
	private void doPollAiCorrection() {
		if (aiCorrectionKey == null) {
			return;
		}
		aiCorrectionPollAttempts++;
		EssayAiCorrectionService.CorrectionStatusView status = essayAiCorrectionService.getStatus(aiCorrectionKey, getIdentity());
		boolean stateChanged = true;
		if (status == null || status.status() == null) {
			// Correction vanished — treat as failed, drop overlay with an error message.
			aiCorrectionError = translate("ai.essay.correction.failed");
			finishAiCorrection();
		} else {
			switch (status.status()) {
				case DONE -> {
					FormativeFeedback feedback = essayAiCorrectionService.parseFeedback(status.feedbackJson());
					aiCorrectionFeedbackView = AiEssayFeedbackViewFlattener.flatten(feedback, getTranslator());
					if (aiCorrectionFeedbackView == null) {
						aiCorrectionError = translate("ai.essay.correction.failed");
					} else {
						applyAiScoreToPassedState(feedback);
					}
					finishAiCorrection();
				}
				case FAILED -> {
					aiCorrectionError = translate("ai.essay.correction.failed");
					finishAiCorrection();
				}
				case TIMEOUT -> {
					aiCorrectionError = translate("ai.essay.correction.timeout");
					finishAiCorrection();
				}
				case PENDING, RUNNING -> {
					if (aiCorrectionPollAttempts >= maxPollAttempts) {
						aiCorrectionError = translate("ai.essay.correction.timeout");
						finishAiCorrection();
					} else if (!aiCorrectionLongHint && aiCorrectionPollAttempts >= LONG_GRADING_HINT_POLL_ATTEMPTS) {
						// Crossing the long-grading threshold: allow this one
						// re-render to swap the overlay message, then fall
						// back to suppressing repaints below.
						aiCorrectionLongHint = true;
					} else if (!aiCorrectionSlowHint && aiCorrectionPollAttempts >= SLOW_GRADING_HINT_POLL_ATTEMPTS) {
						// Crossing the slow-grading threshold: allow this one
						// re-render to swap the overlay message, then fall
						// back to suppressing repaints below.
						aiCorrectionSlowHint = true;
					} else {
						// Still running — no observable state change. Skip
						// re-render so the SVG animation in the overlay does
						// not restart on every poll tick.
						stateChanged = false;
					}
				}
			}
		}
		if (stateChanged) {
			updateQuizUI();
		} else {
			// Suppress the otherwise-default repaint that the click event
			// triggers. The browser-side setInterval keeps firing on its own
			// schedule, independent of server-driven re-renders.
			mainVC.setDirty(false);
		}
	}

	/**
	 * Translate the AI-grader's self-estimated score percent into the quiz
	 * summary's passed/failed state for the question that produced the
	 * grading. ≥ {@link #AI_CORRECTION_PASS_THRESHOLD_PERCENT}% → passed,
	 * otherwise failed. {@link FormativeFeedback.Type#REJECTED} and
	 * {@link FormativeFeedback.Type#REFUSED_LONG} (pre-filter rejections)
	 * count as failed.
	 */
	private void applyAiScoreToPassedState(FormativeFeedback feedback) {
		if (aiCorrectionForQuestionId == null) {
			return;
		}
		questionPassedState.put(aiCorrectionForQuestionId, isAiPassed(feedback));
	}

	private static boolean isAiPassed(FormativeFeedback feedback) {
		return feedback != null && feedback.type() == FormativeFeedback.Type.OK
				&& feedback.suggestion() != null
				&& feedback.suggestion().estimatedScorePercent() >= AI_CORRECTION_PASS_THRESHOLD_PERCENT;
	}

	private void finishAiCorrection() {
		aiCorrectionKey = null;
		aiCorrectionVisible = false;
		aiCorrectionPollAttempts = 0;
		aiCorrectionSlowHint = false;
		aiCorrectionLongHint = false;
	}

	/**
	 * Reset the AI-correction overlay state when moving to a fresh
	 * question. The feedback view from a prior question must not leak
	 * into the current one.
	 */
	private void resetAiCorrectionState() {
		aiCorrectionKey = null;
		aiCorrectionForQuestionId = null;
		aiCorrectionPollAttempts = 0;
		aiCorrectionVisible = false;
		aiCorrectionFeedbackView = null;
		aiCorrectionError = null;
		aiCorrectionSlowHint = false;
		aiCorrectionLongHint = false;
	}

	/**
	 * Called after the learner submits a response. If the current
	 * question is an essay backed by an {@link EssayAiGrading} row we
	 * trigger the async AI correction job and show the overlay. Manual
	 * essay items (no grading row) fall through to the legacy
	 * "Awaiting correction" behaviour unchanged.
	 */
	private void triggerAiCorrectionIfEssay(String studentAnswer) {
		if (currentQuizQuestion == null) {
			logDebug("AI correction skipped: currentQuizQuestion is null");
			return;
		}
		if (!isManuallyGradedType(currentQuizQuestion)) {
			logDebug("AI correction skipped: type " + currentQuizQuestion.getType() + " is not manually graded");
			return;
		}
		QTI21QuestionType type = QTI21QuestionType.safeValueOf(currentQuizQuestion.getType());
		if (type != QTI21QuestionType.essay) {
			logDebug("AI correction skipped: type " + type + " is not essay");
			return;
		}
		if (!StringHelper.containsNonWhitespace(studentAnswer)) {
			// Empty answer → no AI grading possible. The default "passed=true"
			// fallback applied by outcomes(...) for manually-graded items would
			// otherwise inflate the quiz summary. Downgrade the entry now so
			// the final score reflects reality.
			if (StringHelper.containsNonWhitespace(currentQuizQuestion.getId())) {
				questionPassedState.put(currentQuizQuestion.getId(), Boolean.FALSE);
			}
			logDebug("AI correction skipped: empty studentAnswer");
			return;
		}
		ContentEditorQti.QuizQuestionStorageInfo storageInfo =
				contentEditorQti.getStorageInfo(quizPart, currentQuizQuestion);
		if (storageInfo == null || storageInfo.questionDirectory() == null) {
			logDebug("AI correction skipped: no question storage info for "
					+ currentQuizQuestion.getId());
			return;
		}
		EssayAiGrading grading = essayAiGradingFileStore.load(storageInfo.questionDirectory());
		if (grading == null) {
			logDebug("AI correction skipped: no ai-grading.json next to QTI item for assessmentItemIdentifier="
					+ currentQuizQuestion.getId()
					+ " (quiz may have been generated before the file-store refactor — regenerate to enable AI correction)");
			return;
		}
		if (!isAiCorrectionAllowed()) {
			// Not allowed by the consent dialog of this run or by the preference
			// of the person. The essay behaves like a manually corrected essay:
			// no correction row, no overlay, no error card.
			logDebug("AI correction skipped: not allowed for identity " + getIdentity().getKey()
					+ " (run decision " + aiCorrectionAllowedForRun + ")");
			return;
		}
		Long itemSessionKey = null;
		if (assessmentItemDisplayController instanceof QuizAssessmentItemDisplayController quizCtrl) {
			itemSessionKey = quizCtrl.getItemSessionKey();
		}
		try {
			aiCorrectionKey = essayAiCorrectionService.submit(quizPart.getStoragePath(),
					currentQuizQuestion.getId(), studentAnswer, itemSessionKey, getIdentity());
			if (aiCorrectionKey == null) {
				// The defensive guard of the service refused the correction.
				// Behave like a manual essay, do not open the polling overlay.
				logDebug("AI correction refused by the service guard for assessmentItemIdentifier="
						+ currentQuizQuestion.getId());
				return;
			}
			aiCorrectionForQuestionId = currentQuizQuestion.getId();
			aiCorrectionPollAttempts = 0;
			aiCorrectionVisible = true;
			getWindowControl().announce(translate("ai.essay.correction.waiting"));
			aiCorrectionFeedbackView = null;
			aiCorrectionError = null;
			logInfo("AI correction " + aiCorrectionKey
					+ " submitted for assessmentItemIdentifier=" + currentQuizQuestion.getId());
		} catch (AiOverloadedException ol) {
			logInfo("Essay AI correction refused (overload): " + ol.getMessage());
			aiCorrectionError = translate("ai.essay.correction.overloaded");
			aiCorrectionVisible = false;
		} catch (AiRateLimitExceededException rl) {
			logInfo("Essay AI correction throttled: " + rl.getMessage());
			aiCorrectionError = translate("ai.essay.feedback.error.ratelimit");
			aiCorrectionVisible = false;
		} catch (Exception e) {
			logError("Failed to submit essay AI correction job", e);
			aiCorrectionError = translate("ai.essay.correction.failed");
			aiCorrectionVisible = false;
		}
		updateQuizUI();
		mainVC.setDirty(true);
	}

	private void reset() {
		updateRunStatus(AssessmentRunStatus.notStarted);
		updateCompletion(0.0);
		if (entry != null && StringHelper.containsNonWhitespace(subIdent)) {
			qtiService.deleteAssessmentTestSession(List.of(getIdentity()), entry, entry, subIdent);
		}
		removeAsListenerAndDispose(assessmentItemDisplayController);
		assessmentItemDisplayController = null;
		currentQuizQuestion = null;
		questionIndex = 0;
		questionPassedState.clear();
		pendingAiCorrections.clear();
		state = State.intro;
	}

	private void doStart(UserRequest ureq) {
		List<QuizQuestion> questions = quizPart.getSettings().getQuestions();
		if (questions.isEmpty()) {
			return;
		}

		state = State.quiz;

		initQuestionIndex(questions);
		doShowQuestion(ureq, questions.get(questionIndex));
		doAskAiCorrectionConsent(ureq, questions);
	}

	/**
	 * Opens the AI consent dialog on top of the already rendered first question
	 * when this quiz has at least one essay question with an
	 * {@code ai-grading.json} and the person has not made a choice yet. A stored
	 * ON or OFF runs the quiz without a dialog. Runs in the event phase only.
	 */
	private void doAskAiCorrectionConsent(UserRequest ureq, List<QuizQuestion> questions) {
		if (aiCorrectionAllowedForRun != null || aiConsentCtrl != null
				|| !aiUserPreferenceService.isFeatureAvailable(AiFeature.EssayGrading)
				|| aiUserPreferenceService.hasPreference(guiPrefs, AiFeature.EssayGrading)
				|| !hasAiGradedEssayQuestion(questions)) {
			return;
		}
		if (ureq instanceof SyntheticUserRequest) {
			// Rebuilt by a cluster event, not by an action of this person: never push a modal
			// here. The person cannot answer, so this run fails closed. The next start or
			// retry asks again.
			aiCorrectionAllowedForRun = Boolean.FALSE;
			return;
		}

		aiConsentCtrl = new AiCorrectionConsentController(ureq, getWindowControl(),
				aiModule.isUserDefaultOn(AiFeature.EssayGrading));
		listenTo(aiConsentCtrl);

		cmc = new CloseableModalController(getWindowControl(), translate("close"),
				aiConsentCtrl.getInitialComponent(), true, aiConsentCtrl.getModalTitle());
		listenTo(cmc);
		// An answer dispatched behind the open dialog must not be corrected by the AI.
		// The three buttons of the dialog overwrite this with the answer of the person.
		aiCorrectionAllowedForRun = Boolean.FALSE;
		cmc.activate();
	}

	/**
	 * @param questions the questions of this quiz
	 * @return true: at least one essay question carries an {@code ai-grading.json}
	 */
	private boolean hasAiGradedEssayQuestion(List<QuizQuestion> questions) {
		for (QuizQuestion question : questions) {
			if (question == null
					|| QTI21QuestionType.safeValueOf(question.getType()) != QTI21QuestionType.essay) {
				continue;
			}
			ContentEditorQti.QuizQuestionStorageInfo storageInfo =
					contentEditorQti.getStorageInfo(quizPart, question);
			if (storageInfo != null && storageInfo.questionDirectory() != null
					&& essayAiGradingFileStore.load(storageInfo.questionDirectory()) != null) {
				return true;
			}
		}
		return false;
	}

	/**
	 * @return true: the AI correction may run for the answer of this person. The
	 *         decision of the consent dialog wins for this run, otherwise the
	 *         stored preference and the system default decide.
	 */
	private boolean isAiCorrectionAllowed() {
		if (aiCorrectionAllowedForRun != null) {
			return aiCorrectionAllowedForRun.booleanValue();
		}
		return aiUserPreferenceService.isActive(guiPrefs, AiFeature.EssayGrading);
	}

	private void cleanUp() {
		removeAsListenerAndDispose(cmc);
		removeAsListenerAndDispose(aiConsentCtrl);
		cmc = null;
		aiConsentCtrl = null;
	}

	private void initQuestionIndex(List<QuizQuestion> questions) {
		if (questions.isEmpty()) {
			return;
		}
		double completion = getCompletion();
		questionIndex = Math.min((int) Math.round(completion * questions.size()), questions.size() - 1);
	}

	private double getCompletion() {
		if (assessmentEntry == null || assessmentEntry.getCompletion() == null) {
			return 0.0d;
		}
		return assessmentEntry.getCompletion();
	}

	private void updateCompletion(Double completion) {
		if (assessmentEntry == null) {
			return;
		}
		assessmentEntry.setCompletion(completion);
		assessmentService.updateAssessmentEntry(assessmentEntry);
	}

	private void updateRunStatus(AssessmentRunStatus runStatus) {
		if (assessmentEntry == null) {
			return;
		}
		assessmentEntry.setCurrentRunStatus(runStatus);
		assessmentService.updateAssessmentEntry(assessmentEntry);
	}

	private void doNext(UserRequest ureq) {
		if (aiCorrectionKey != null && aiCorrectionForQuestionId != null) {
			// The person moves on before the AI result arrived: the poll stops
			// here. The essay does not count until the result says so, the
			// summary reads it at the end (OO-9938).
			pendingAiCorrections.put(aiCorrectionForQuestionId, aiCorrectionKey);
			questionPassedState.put(aiCorrectionForQuestionId, Boolean.FALSE);
		}
		List<QuizQuestion> questions = quizPart.getSettings().getQuestions();
		if ((questionIndex + 1) < questions.size()) {
			questionIndex++;
			updateCompletion((double) questionIndex / questions.size());
			doShowQuestion(ureq, questions.get(questionIndex));
		} else {
			updateCompletion(1.0);
			updateRunStatus(AssessmentRunStatus.done);
			doShowResult(ureq);
		}
	}

	private void doShowQuestion(UserRequest ureq, QuizQuestion quizQuestion) {
		currentQuizQuestion = quizQuestion;
		mainVC.contextPut("quizOutcomeClass", "");
		resetAiCorrectionState();
		updateUI(ureq);

		ContentEditorQti.QuizQuestionStorageInfo storageInfo = contentEditorQti.getStorageInfo(quizPart, quizQuestion);
		URI assessmentItemUri = storageInfo.questionFile().toURI();
		ResolvedAssessmentItem resolvedAssessmentItem = qtiService.loadAndResolveAssessmentItem(assessmentItemUri,
				storageInfo.questionDirectory());
		if (resolvedAssessmentItem == null || resolvedAssessmentItem.getItemLookup() == null ||
				resolvedAssessmentItem.getItemLookup().extractIfSuccessful() == null) {
			showError(translate("error.header") + ": " + assessmentItemUri);
			return;
		}

		AssessmentItem assessmentItem = resolvedAssessmentItem.getItemLookup().getRootNodeHolder().getRootNode();
		if (!assessmentItem.getIdentifier().equals(quizQuestion.getId())) {
			assessmentItem.setIdentifier(quizQuestion.getId());
		}

		QTI21DeliveryOptions deliveryOptions = QTI21DeliveryOptions.defaultSettings();
		deliveryOptions.setPageMode(true);
		deliveryOptions.setLastQuestion(questionIndex >= (getNumberOfQuestions() - 1));
		assessmentItemDisplayController = new QuizAssessmentItemDisplayController(ureq, getWindowControl(),
				resolvedAssessmentItem, storageInfo.questionDirectory(), storageInfo.questionFile(),
				quizQuestion.getId(), deliveryOptions);
		listenTo(assessmentItemDisplayController);
		mainVC.put("question", assessmentItemDisplayController.getInitialComponent());
	}

	private void doShowResult(UserRequest ureq) {
		applyPendingAiCorrections();
		state = State.result;
		updateUI(ureq);
	}

	/**
	 * Reads the AI corrections that were still running when the person left
	 * their question. A finished correction counts with its score, one that
	 * is still running or failed does not count.
	 */
	private void applyPendingAiCorrections() {
		for (Map.Entry<String, Long> pending : pendingAiCorrections.entrySet()) {
			EssayAiCorrectionService.CorrectionStatusView status = essayAiCorrectionService
					.getStatus(pending.getValue(), getIdentity());
			if (status != null && status.status() == EssayAiCorrection.Status.DONE) {
				FormativeFeedback feedback = essayAiCorrectionService.parseFeedback(status.feedbackJson());
				questionPassedState.put(pending.getKey(), isAiPassed(feedback));
			}
		}
		pendingAiCorrections.clear();
	}

	@Override
	public Component getComponent() {
		return getInitialComponent();
	}

	@Override
	public boolean validate(UserRequest ureq, List<ValidationMessage> messages) {
		return false;
	}

	@Override
	public void outcomes(String resultIdentifier, AssessmentTestSession candidateSession, Float score, Boolean pass,
						 SessionStatus sessionStatus) {
		if (sessionStatus.equals(SessionStatus.FINAL)) {
			if (StringHelper.containsNonWhitespace(resultIdentifier)) {
				updateRunStatus(AssessmentRunStatus.running);
				// The result identifier is the identifier of the assessment item
				// in the QTI XML. It differs from the quiz question id, which the
				// AI correction and the empty-answer check use. Key every entry by
				// the quiz question id so they override this one (OO-9938).
				String questionId = currentQuizQuestion != null
						&& StringHelper.containsNonWhitespace(currentQuizQuestion.getId())
						? currentQuizQuestion.getId() : resultIdentifier;
				if (isManuallyGradedType(currentQuizQuestion)) {
					// Essay / upload / drawing items have no auto-scoring. Any
					// submitted response is valid and must NOT be rendered as
					// "wrong". We treat the submission as passed so progress
					// counters and the "show solution" flow behave correctly.
					// Only a fallback: outcomes(...) fires again on "Continue"
					// (next) and must not overwrite the AI score or the
					// empty-answer state set after the submit (OO-9938).
					questionPassedState.putIfAbsent(questionId, Boolean.TRUE);
					mainVC.contextPut("quizOutcomeClass", "o_submitted");
				} else {
					boolean passed = score != null && score >= 1;
					questionPassedState.put(questionId, passed);
					mainVC.contextPut("quizOutcomeClass", passed ? "o_correct" : "o_incorrect");
				}
			}
		}
	}

	/**
	 * True for question types that have no automatic correctness check
	 * (essay, upload, drawing). The learner's submission can only be graded
	 * manually or via AI grading — the zero-score outcome must not be
	 * rendered as "wrong".
	 */
	private static boolean isManuallyGradedType(QuizQuestion quizQuestion) {
		if (quizQuestion == null || !StringHelper.containsNonWhitespace(quizQuestion.getType())) {
			return false;
		}
		return QTI21QuestionType.safeValueOf(quizQuestion.getType()).isManuallyGradedType();
	}

	private enum State {
		intro,
		quiz,
		result
	}

	private class QuizAssessmentItemDisplayController extends AssessmentItemDisplayController {

		public QuizAssessmentItemDisplayController(UserRequest ureq, WindowControl wControl,
												   ResolvedAssessmentItem resolvedAssessmentItem, File fUnzippedDirRoot,
												   File itemFile, String externalRefIdentifier,
												   QTI21DeliveryOptions deliveryOptions) {
			super(ureq, wControl, entry, subIdent, entry, assessmentEntry, false, resolvedAssessmentItem,
					fUnzippedDirRoot, itemFile, externalRefIdentifier, deliveryOptions,
					QuizRunController.this, candidateAuditLogger);
		}

		@Override
		protected AssessmentTestSession initOrResumeAssessmentTestSession(RepositoryEntry courseEntry, String subIdent,
																		  RepositoryEntry referenceEntry,
																		  AssessmentEntry assessmentEntry,
																		  boolean authorMode) {
			if (courseEntry == null || !StringHelper.containsNonWhitespace(subIdent)) {
				candidateSession = qtiService.createInMemoryAssessmentTestSession(getIdentity());
				return candidateSession;
			}

			AssessmentTestSession lastSession = qtiService.getResumableAssessmentItemsSession(getIdentity(),
					null, courseEntry, subIdent, entry, authorMode);
			if (lastSession == null) {
				candidateSession = qtiService.createAssessmentTestSession(getIdentity(), null,
						assessmentEntry, courseEntry, subIdent, entry, null, authorMode);
				return candidateSession;
			}
			return lastSession;
		}

		@Override
		protected ItemSessionState loadItemSessionState() {
			ItemSessionState itemSessionState = qtiService.loadItemSessionState(candidateSession, itemSession);
			if (itemSessionState == null) {
				itemSessionState = new ItemSessionState();
			}
			return itemSessionState;
		}

		@Override
		public void handleResponses(UserRequest ureq, Map<Identifier, ResponseInput> stringResponseMap, Map<Identifier,
				ResponseInput> fileResponseMap, String candidateComment, FormItem source) {
			// Snapshot the student's free-text answer BEFORE calling super: the
			// QTI engine does not keep the raw pre-binding strings after
			// response processing. Only essays send a StringInput — other types
			// (MC, upload, ...) produce no answer here.
			String essayAnswer = extractEssayAnswer(stringResponseMap);
			if (!isEndAttemptSubmit(source) && currentQuizQuestion != null
					&& StringHelper.containsNonWhitespace(currentQuizQuestion.getId())) {
				// A new answer replaces the state of the previous one.
				questionPassedState.remove(currentQuizQuestion.getId());
			}
			super.handleResponses(ureq, stringResponseMap, fileResponseMap, candidateComment, source);
			if (isEndAttemptSubmit(source)) {
				// The hint button (or any other endAttemptInteraction) submits the
				// form as a response too. The learner did not answer the question,
				// the AI correction must not start (OO-9786).
				logDebug("AI correction skipped: endAttemptInteraction submit");
				return;
			}
			// Kick off the async AI correction job (if the question is an essay
			// backed by an EssayAiGrading row) AFTER super has persisted the
			// item session — we need its key for provenance on the usage log.
			triggerAiCorrectionIfEssay(essayAnswer);
		}

		Long getItemSessionKey() {
			return itemSession == null ? null : itemSession.getKey();
		}
	}

	/**
	 * @param source The form item which submitted the responses
	 * @return true if the submit comes from the button of an endAttemptInteraction
	 * 		(the hint button, for example) and not from the submit button of the item
	 */
	private static boolean isEndAttemptSubmit(FormItem source) {
		return source instanceof FormLink link && link.getUserObject() instanceof EndAttemptInteraction;
	}

	/**
	 * Extract the learner's free-text essay answer from the QTI string
	 * response map. Essays use a single {@code RESPONSE} identifier; if
	 * more than one string response is present we concatenate them with
	 * a newline separator. Returns {@code null} if the map is empty or
	 * carries no non-blank strings (e.g. non-essay interactions).
	 */
	private static String extractEssayAnswer(Map<Identifier, ResponseInput> stringResponseMap) {
		if (stringResponseMap == null || stringResponseMap.isEmpty()) {
			return null;
		}
		StringBuilder sb = new StringBuilder();
		for (Map.Entry<Identifier, ResponseInput> entry : stringResponseMap.entrySet()) {
			if (entry.getValue() instanceof ResponseInput.StringInput si) {
				String[] data = si.getResponseData();
				if (data != null) {
					for (String piece : data) {
						if (StringHelper.containsNonWhitespace(piece)) {
							if (sb.length() > 0) sb.append('\n');
							sb.append(piece);
						}
					}
				}
			}
		}
		String joined = sb.toString().trim();
		return joined.isEmpty() ? null : joined;
	}
}
