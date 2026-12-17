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
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

import jakarta.servlet.http.HttpServletResponse;

import org.apache.logging.log4j.Logger;
import org.olat.core.commons.fullWebApp.popup.BaseFullWebappPopupLayoutFactory;
import org.olat.core.commons.services.ai.AiFeature;
import org.olat.core.commons.services.ai.AiModule;
import org.olat.core.commons.services.ai.AiUserPreference;
import org.olat.core.commons.services.ai.AiUserPreferenceService;
import org.olat.core.commons.services.ai.conversation.manager.AiReplyCleaner;
import org.olat.core.commons.services.ai.conversation.manager.ConversationAiException;
import org.olat.core.commons.services.ai.model.AiUsageContext;
import org.olat.core.commons.services.ai.speech.AiSpeechAudio;
import org.olat.core.commons.services.ai.speech.AiSpeechException;
import org.olat.core.commons.services.ai.ui.AiConsentController;
import org.olat.core.commons.services.color.ColorService;
import org.olat.core.commons.services.color.Palette;
import org.olat.core.commons.services.color.Swatch;
import org.olat.core.commons.services.pdf.PdfModule;
import org.olat.core.commons.services.pdf.PdfOutputOptions;
import org.olat.core.commons.services.pdf.PdfService;
import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.Component;
import org.olat.core.gui.components.Window;
import org.olat.core.gui.components.chart.RadarChartComponent.Format;
import org.olat.core.gui.components.chart.RadarChartElement;
import org.olat.core.gui.components.chart.RadarSeries;
import org.olat.core.gui.components.dropdown.DropdownItem;
import org.olat.core.gui.components.dropdown.DropdownOrientation;
import org.olat.core.gui.components.form.flexible.FormItem;
import org.olat.core.gui.components.form.flexible.FormItemContainer;
import org.olat.core.gui.components.form.flexible.elements.FormLink;
import org.olat.core.gui.components.form.flexible.elements.FormToggle;
import org.olat.core.gui.components.form.flexible.elements.SingleSelection;
import org.olat.core.gui.components.form.flexible.elements.SliderElement;
import org.olat.core.gui.components.form.flexible.elements.TextAreaElement;
import org.olat.core.gui.components.form.flexible.impl.FormBasicController;
import org.olat.core.gui.components.form.flexible.impl.FormEvent;
import org.olat.core.gui.components.form.flexible.impl.elements.FormSubmit;
import org.olat.core.gui.components.htmlheader.jscss.JSAndCSSComponent;
import org.olat.core.gui.components.link.ExternalLink;
import org.olat.core.gui.components.link.ExternalLinkItem;
import org.olat.core.gui.components.link.Link;
import org.olat.core.gui.components.link.LinkFactory;
import org.olat.core.gui.components.link.LinkPopupSettings;
import org.olat.core.gui.components.util.SelectionValues;
import org.olat.core.gui.components.util.SelectionValues.SelectionValue;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowBackOffice;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.control.creator.ControllerCreator;
import org.olat.core.gui.control.generic.closablewrapper.CloseableModalController;
import org.olat.core.gui.control.winmgr.Command;
import org.olat.core.gui.control.winmgr.CommandFactory;
import org.olat.core.gui.media.MediaResource;
import org.olat.core.gui.translator.Translator;
import org.olat.core.gui.util.SyntheticUserRequest;
import org.olat.core.id.Identity;
import org.olat.core.id.Roles;
import org.olat.core.logging.Tracing;
import org.olat.core.util.Formatter;
import org.olat.core.util.StringHelper;
import org.olat.core.util.UserSession;
import org.olat.core.util.Util;
import org.olat.core.util.i18n.I18nManager;
import org.olat.core.util.prefs.Preferences;
import org.olat.modules.ModuleConfiguration;
import org.olat.modules.commtrainer.CommTrainerConfig;
import org.olat.modules.commtrainer.CommTrainerModule;
import org.olat.modules.commtrainer.CommTrainerRunContext;
import org.olat.modules.commtrainer.CommTrainerRunService;
import org.olat.modules.commtrainer.manager.CommTrainerEmailQuote;
import org.olat.modules.commtrainer.manager.CommTrainerInputValidator;
import org.olat.modules.commtrainer.manager.CommTrainerInputValidator.Limits;
import org.olat.modules.commtrainer.manager.CommTrainerInstructionCompiler;
import org.olat.modules.commtrainer.manager.CommTrainerLimits;
import org.olat.modules.commtrainer.manager.CommTrainerLimits.StartCheck;
import org.olat.modules.commtrainer.manager.CommTrainerRunTarget;
import org.olat.modules.commtrainer.manager.CommTrainerScoring;
import org.olat.modules.commtrainer.manager.CommTrainerTurnCalls;
import org.olat.modules.commtrainer.manager.CommTrainerTurnRunner;
import org.olat.modules.commtrainer.manager.CommTrainerVoice;
import org.olat.modules.commtrainer.manager.ConversationAudioPlaylist;
import org.olat.modules.commtrainer.manager.ConversationKey;
import org.olat.modules.commtrainer.manager.ConversationRuntime;
import org.olat.modules.commtrainer.manager.ConversationStore;
import org.olat.modules.commtrainer.manager.FacilitatorPolicy;
import org.olat.modules.commtrainer.manager.InstructionGeneration;
import org.olat.modules.commtrainer.manager.ScenarioResolver;
import org.olat.modules.commtrainer.manager.UserSessionConversationStore;
import org.olat.modules.commtrainer.model.CommTrainerCoachAccess;
import org.olat.modules.commtrainer.model.CommTrainerEndReason;
import org.olat.modules.commtrainer.model.CommTrainerErrors;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.model.CommTrainerPhase;
import org.olat.modules.commtrainer.model.CommTrainerRun;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerSession;
import org.olat.modules.commtrainer.model.CommTrainerSession.VoiceCheck;
import org.olat.modules.commtrainer.model.CommTrainerSpeaker;
import org.olat.modules.commtrainer.model.CommTrainerTurn;
import org.olat.modules.commtrainer.ui.CommTrainerChatView.ChartPoint;
import org.olat.modules.commtrainer.ui.CommTrainerChatView.CriteriaChart;
import org.olat.modules.commtrainer.ui.CommTrainerVoiceMapper.ConversationAudio;
import org.olat.modules.commtrainer.ui.CommTrainerVoiceMapper.UploadResult;
import org.olat.modules.forms.ui.ReportHelper;
import org.olat.repository.RepositoryEntry;
import org.olat.user.PortraitSize;
import org.olat.user.PortraitUser;
import org.olat.user.UserManager;
import org.olat.user.UserPortraitComponent;
import org.olat.user.UserPortraitFactory;
import org.olat.user.UserPortraitService;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Run view of the course element "Communication Trainer": the briefing, the chat with the
 * Simulated person, the hints of the Facilitator, the slider for the
 * intervention level, the end of the conversation and the evaluation.
 * <p>
 * The conversation state is one <code>ConversationRuntime</code> in the user
 * session, kept by a <code>UserSessionConversationStore</code>. The
 * conversation keeps the scenario it started with, see {@link #scenarioOf(ConversationRuntime)};
 * a new start plays the scenario of the course element, see
 * {@link ScenarioResolver#playable(ModuleConfiguration)}. A course element
 * without a playable scenario shows that it is not configured and starts
 * nothing. The model calls run on a virtual thread of the
 * conversation engine. When the session changes, that thread calls {@link #onSessionChanged()}: it updates the view
 * inside the lock of the window and asks for a redraw over the WebSocket.
 * While a model call runs, a poll fetches the dirty form as well, as safety
 * net: every {@link #POLL_INTERVAL_WEBSOCKET_MS} ms while the WebSocket of the
 * window is connected, every {@link #POLL_INTERVAL_MS} ms without it. Both
 * paths render from <code>session.snapshot()</code> only.
 * <p>
 * Stored run: the conversation of a participant gets a target at its start
 * ({@link CommTrainerRunTarget}). When its outcome is final, the task that
 * ended it or this view stores it as a run ({@link CommTrainerRunService}),
 * once. A discarded conversation with a Learner turn is stored when the
 * Learner starts a new one. The view shows a note if the store failed.
 * Before a start the view lists the stored runs of the Learner with an
 * evaluation (one query) and opens each read-only
 * ({@link CommTrainerStoredRunController}).
 * <p>
 * Access: guests never see the element. In a read-only course the view shows
 * the conversation of the user session, but no action starts a model call:
 * no start, no turn, no retry, no end with evaluation, no voice
 * (architecture review T20).
 * <p>
 * Scenario: a conversation plays the scenario that it started with until
 * the Learner starts a new one, also after the Author changed the
 * scenario. A new start ({@link #doStart(UserRequest)}, also after
 * {@link #doRestart(UserRequest)}) plays the scenario of the module
 * configuration of the course element.
 * <p>
 * Voice mode (optional, only when {@link CommTrainerVoice#isAvailable()}: both
 * speech features of the AI administration are on and configured):
 * a mapper of this controller takes a recorded Learner turn, the controller
 * transcribes it on the servlet thread of the upload and adds the transcript
 * as a normal Learner turn. The same mapper delivers the synthesised audio
 * of the newest reply of the Simulated person. Without voice mode the
 * controller registers no mapper and loads no script. An e-mail scenario
 * never has voice: the view hides it and the mapper handler refuses an
 * upload and a reply audio for it.
 * <p>
 * Early synthesis: when a reply of the Simulated person is stored and the
 * conversation uses voice ({@link ConversationRuntime#isVoiceUsed()}), the
 * change listener starts its synthesis on a virtual thread of the engine
 * ({@link CommTrainerVoice#execute(Runnable)}); the request of the
 * browser joins it. The conversation counts each synthesis once.
 * <p>
 * Audio switch: the switch "Audio" in the footer of the conversation is the
 * master switch of speech. Off: no spoken replies and no speech input, text
 * only. The conversation keeps the state and enforces it
 * ({@link ConversationRuntime#isAudioOn()}): no transcription, no synthesis,
 * no early synthesis. The switch is a form event, the server flips its own
 * state; the choice is the default of the next conversation in the same user
 * session ({@link #AUDIO_DEFAULT_KEY}). With audio on, the input area offers
 * "Text" or "Speech" (a button group of the form); "Text" shows the text
 * field, the script then releases the microphone.
 * <p>
 * Audio of the conversation: the recording of each spoken Learner turn and
 * the audio of each synthesised reply go to the audio store of the
 * conversation ({@link ConversationRuntime#getAudio()}). At the end, if a
 * spoken Learner turn counts, the view offers the replay of the whole
 * conversation and the download of one WAV file; both run in the browser on
 * the playlist of the voice mapper. Never for an e-mail scenario.
 * <p>
 * End while the last reply is spoken: when a turn ends the conversation with
 * a visible reply (goal, last turn) and audio is on, the view keeps the
 * conversation as it ran until the script reports that the audio of the reply
 * has ended, was stopped or cannot play, at most {@link #END_HOLD_MAX_MS}.
 * The evaluation runs meanwhile. Only the view that saw the turn running
 * waits: a new view (second window) shows the end at once, a reload asks the
 * script again. An abort hides the reply: the view shows no player, the
 * cached audio is dropped and the mapper refuses the reply audio.
 * <p>
 * Download: at the end of the conversation the button "Download PDF" sends
 * the print view ({@link CommTrainerPrintController}) to the PDF
 * service; without the PDF service the button opens the print view in a
 * window of its own and the browser prints it.
 * <p>
 * E-mail scenario: the view has no inline form. The button "Reply" below the
 * newest received e-mail ("New e-mail" if the Learner writes first) opens
 * {@link CommTrainerEmailComposeController} in a modal dialog: sender (the
 * display name of the user), recipient, the reply subject of the session
 * ({@link CommTrainerChatView#getNextSubject()}, editable) and the body with the
 * quote of the received e-mail. The dialog validates; on send the e-mail is
 * added as the chat turn is. The labels of the buttons and of the text field
 * and the length check of the chat field follow the medium of the shown
 * scenario, see {@link #updateMedium(CommTrainerChatView)}.
 *
 * Initial date: 2026-11-19<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerRunController extends FormBasicController {

	private static final Logger log = Tracing.createLoggerFor(CommTrainerRunController.class);

	/** The poll while a model call runs and the window has no WebSocket */
	static final int POLL_INTERVAL_MS = 1500;
	/**
	 * The poll while a model call runs and the WebSocket pushes the result: a
	 * safety net only. It must differ from the default poll period of the
	 * window (5000 ms): only a change of the period restarts the poller of
	 * the browser, else its period has grown by 0.5 % per tick since the page
	 * was loaded (browser check 1.12.2026: replies after 10 to 15 s).
	 */
	static final int POLL_INTERVAL_WEBSOCKET_MS = 2000;
	static final String ERROR_READ_ONLY = "error.course.readonly";
	/** No consent of the person to the AI of the course element, see {@link #aiConsent(AiUserPreference, Boolean)} */
	static final String ERROR_AI_CONSENT = "ai.consent.required";
	/** The stored scenario fails the input checks at the start of a conversation */
	static final String ERROR_SCENARIO_UNAVAILABLE = "error.scenario.unavailable";
	/** The course element has no playable scenario: the message for a Learner */
	static final String ERROR_NOT_CONFIGURED = "error.scenario.not.configured";
	/** No stored scenario: the message for a person who can fix the course */
	static final String ERROR_NOT_CONFIGURED_MISSING = "error.scenario.not.configured.missing";
	/** The stored scenario cannot be read: the message for a person who can fix the course */
	static final String ERROR_NOT_CONFIGURED_UNREADABLE = "error.scenario.not.configured.unreadable";
	/** The stored scenario fails the checks: the message for a person who can fix the course */
	static final String ERROR_NOT_CONFIGURED_INVALID = "error.scenario.not.configured.invalid";
	/** HTTP 429, not a constant of this servlet API */
	private static final int SC_TOO_MANY_REQUESTS = 429;
	static final int CHAT_INPUT_ROWS = 3;
	static final int EMAIL_INPUT_ROWS = 12;
	/** The voice mapper refuses a recording for a scenario without voice (e-mail) */
	static final String ERROR_VOICE_MEDIUM = "voice.error.medium";
	/** The voice mapper refuses a recording when the Learner switched audio off */
	static final String ERROR_AUDIO_OFF = "voice.error.audio.off";
	/** The entry of the user session: the audio choice of the last conversation */
	static final String AUDIO_DEFAULT_KEY = "commtrainer.audio";
	static final String INPUT_MODE_TEXT = "text";
	static final String INPUT_MODE_VOICE = "voice";
	/**
	 * The longest time that the view shows the conversation after its end
	 * while the last reply is spoken, see {@link #isEndHoldStart(CommTrainerPhase, CommTrainerSession.Snapshot, boolean)}
	 */
	static final long END_HOLD_MAX_MS = 60000L;
	/** The parameter and the value of the form event of the script at the end of the reply audio */
	static final String END_HOLD_PARAM = "endhold";
	static final String END_HOLD_PLAYED = "played";

	private SliderElement levelEl;
	private FormLink startLink;
	/** E-mail only: opens the dialog of the next e-mail */
	private FormLink replyLink;
	private FormLink resumeContinueLink;
	private FormLink resumeFreshLink;
	/**
	 * true from the entry into the element with a running conversation until
	 * the Learner chose to continue it or to start a new one
	 */
	private boolean resumeQuestion;
	private TextAreaElement inputEl;
	private FormSubmit sendButton;
	/** The master switch of speech in the footer of the conversation */
	private FormToggle audioEl;
	/** "Text" or "Speech": the input area with audio on */
	private SingleSelection inputModeEl;
	/** true if the Learner chose "Text" with audio on */
	private boolean textMode;
	private FormLink endLink;
	private FormLink retryLink;
	private FormLink evaluationRetryLink;
	private FormLink restartLink;
	/** The end view: the PDF of the conversation, or its print view without the PDF service */
	private Link downloadLink;
	/** The menu of the download button, only when the conversation has audio */
	private DropdownItem downloadMenu;

	/**
	 * The consent of the person to the AI of the course element, as the AI
	 * correction of the quiz asks it (<code>QuizRunController</code>, OO-9784).
	 */
	enum AiConsent {
		/** "On" in the AI settings, or "Allow once" or "Always allow" in the dialog of this view */
		GRANTED,
		/** No stored choice and no answer in this view: the dialog asks before a conversation */
		ASK,
		/** "Off" in the AI settings, or "Not now" in the dialog of this view */
		REFUSED
	}

	/** What the consent dialog continues after "Allow" */
	private enum ConsentAction {
		START,
		CONTINUE
	}

	private CloseableModalController cmc;
	private AiConsentController aiConsentCtrl;
	private ConsentAction consentAction;
	/**
	 * The answer of the consent dialog for this view, as the quiz holds it
	 * for its run: <code>TRUE</code> for "Allow once" and "Always allow",
	 * <code>FALSE</code> for "Not now", <code>null</code> without an answer.
	 * A new conversation asks again. volatile: the voice mapper reads it on a
	 * servlet thread.
	 */
	private volatile Boolean aiConsentForRun;
	/** The GUI preferences of the user session: the AI settings of the person */
	private final Preferences guiPrefs;
	private CommTrainerEmailComposeController composeCtrl;
	/** The evaluation of a stored run, read-only in the modal dialog */
	private CommTrainerRunListController runListCtrl;
	private CommTrainerShareController shareCtrl;
	private FormLink shareLink;
	/** The stored run of the shown ended conversation, found once per conversation */
	private CommTrainerRun endRun;
	private String endRunConversationId;
	private Controller assessmentSummaryCtrl;
	/** The text why no new conversation starts, <code>null</code> if one can start */
	private String attemptsExhausted;
	/** The links of the stored runs of the Learner, listed before a start */
	/** The radar charts of the evaluation, see {@link #updateCriteriaCharts(List)} */
	private final List<RadarChartElement> criteriaChartEls = new ArrayList<>();

	private final Window window;
	private final WindowBackOffice windowBackOffice;
	private final Runnable changeListener = this::onSessionChanged;
	/** The key of the conversation of this course element in the store */
	private final ConversationKey conversationKey;
	/** The scenario of the conversation in {@link #session}, read by servlet threads too */
	private volatile RunningScenario runningScenario;
	private final RepositoryEntry courseEntry;
	/** A read-only course: the view shows, but starts no model call */
	private final boolean courseReadOnly;
	/** true for an administrator, owner or coach of the course: the message names why nothing starts */
	private final boolean courseEditor;
	/** The host of the view: the course element in the course */
	private final CommTrainerRunContext runContext;
	/** true if a finished conversation counts as an attempt of the Learner, see {@link #countsAttempts} */
	private final boolean countAttempts;
	/**
	 * The scenario of the next start, shown before the start. A running
	 * session renders its own scenario, see {@link #updateView(boolean)}.
	 */
	private CommTrainerScenario scenario;
	private UserPortraitComponent personPortrait;
	/** The name in the portrait of the Simulated person */
	private String portraitPersonName;
	/** The display name of the user: the Learner in the header of an e-mail */
	private final String learnerDisplayName;
	/** volatile: the voice mapper reads it on a servlet thread */
	private volatile ConversationRuntime session;
	private boolean voiceAvailable;
	private final CommTrainerVoiceState voiceState = new CommTrainerVoiceState();
	/** The poll, visible only while a model call runs */
	private JSAndCSSComponent updateControl;
	/** false after dispose: a late call of the listener does nothing */
	private volatile boolean active = true;
	/** The medium of the labels and checks of the form, null before the first view */
	private CommTrainerMedium formMedium;
	/** The length check of the text field of the form */
	private int formLengthCheck;
	/** The phase of the last view, <code>null</code> before the first view with a conversation */
	private CommTrainerPhase shownPhase;
	/**
	 * true while the view shows the ended conversation as it ran: its last
	 * reply is spoken, see {@link #updateEndHold(ConversationRuntime, CommTrainerSession.Snapshot, boolean)}
	 */
	private boolean endHold;
	private long endHoldSince;
	/** true after the first view of this controller */
	private boolean viewShown;
	/** true while the view shows the end: the evaluation panel */
	private boolean endViewShown;
	/**
	 * Counts the changes of this view into the end view (end by the Learner,
	 * abort, goal, last turn, end of the wait for the last reply). The page
	 * moves the focus to the heading of the evaluation once per value.
	 */
	private int evaluationFocus;

	@Autowired
	private CommTrainerTurnCalls turnCalls;
	@Autowired
	private AiModule aiModule;
	@Autowired
	private AiUserPreferenceService aiUserPreferenceService;
	@Autowired
	private CommTrainerModule trainerModule;
	@Autowired
	private CommTrainerLimits trainerLimits;
	@Autowired
	private CommTrainerTurnRunner turnRunner;
	@Autowired
	private CommTrainerVoice voice;
	@Autowired
	private UserPortraitService userPortraitService;
	@Autowired
	private ColorService colorService;
	@Autowired
	private UserManager userManager;
	@Autowired
	private PdfModule pdfModule;
	@Autowired
	private PdfService pdfService;
	@Autowired
	private CommTrainerRunService runService;

	/**
	 * @param runContext The host of the view. With
	 *        {@link CommTrainerRunContext#coachPreview()} (the segment "Preview"
	 *        of the coach view) a finished conversation counts no attempt and
	 *        changes no status.
	 */
	public CommTrainerRunController(UserRequest ureq, WindowControl wControl, CommTrainerRunContext runContext) {
		super(ureq, wControl, "comm_trainer_run");
		this.runContext = runContext;
		countAttempts = countsAttempts(runContext.coachPreview(), runContext.participant(), runContext.guest(),
				runContext.readOnly(), runContext.hostPreview());
		learnerDisplayName = userManager.getUserDisplayName(getIdentity());
		courseEntry = runContext.entry();
		courseReadOnly = runContext.readOnly();
		courseEditor = runContext.coachOrAdmin();
		conversationKey = new ConversationKey(getIdentity().getKey(), courseEntry.getKey(), runContext.subIdent());
		window = getWindow();
		windowBackOffice = window == null ? null : window.getWindowBackOffice();

		UserSession usess = ureq.getUserSession();
		guiPrefs = usess.getGuiPreferences();
		String blockedKey = entryBlockKey(usess.getRoles(), turnCalls.isEnabled());
		if (blockedKey != null) {
			scenario = null;
			flc.contextPut("blockedKey", blockedKey);
		} else {
			session = store(ureq).load(conversationKey).orElse(null);
			scenario = scenarioToPlay(session, runContext.config());
		}
		if (blockedKey == null && session == null && scenario == null) {
			// no conversation and no playable scenario: nothing starts
			flc.contextPut("blockedKey", notConfiguredKey(runContext.config(), courseEditor));
		} else if (blockedKey == null) {
			// a new entry into the element with a running conversation asks first
			resumeQuestion = session != null && isResumeQuestion(session.snapshot());
			if (session != null) {
				// set before the first snapshot: a result that arrives meanwhile waits
				// for the window lock and then renders again
				session.setChangeListener(changeListener);
			}
			initVoice(ureq);
			initForm(ureq);
			if (session == null) {
				updateAssessmentSummary(ureq);
			}
			updateView(true);
		}
	}

	/**
	 * A finished conversation is an attempt of a participant of the course,
	 * as the course element "Form" counts a filled form. Not in the preview
	 * of the course or of the coach view, not for a guest and not in a
	 * read-only course.
	 *
	 * @return true if a finished conversation counts as an attempt
	 */
	static boolean countsAttempts(boolean preview, boolean participant, boolean guest, boolean courseReadOnly,
			boolean coursePreview) {
		return !preview && participant && !guest && !courseReadOnly && !coursePreview;
	}

	/**
	 * A participant with a maximum of attempts starts no new conversation
	 * once the attempts of the assessment entry reach the maximum; a running
	 * conversation finishes. A coach resets the attempts in the assessment
	 * tool. The preview of the course and of the coach view is never limited.
	 *
	 * @return The text with the numbers, <code>null</code> if a new
	 *         conversation can start
	 */
	private String attemptsExhaustedText() {
		int max = CommTrainerScoring.getMaxAttempts(runContext.config());
		if (!countAttempts || max <= 0) {
			return null;
		}
		Integer attempts = runContext.getAttempts();
		if (!CommTrainerScoring.isAttemptsExhausted(runContext.config(), attempts)) {
			return null;
		}
		return translate("attempts.exhausted", attempts.toString(), Integer.toString(max));
	}

	/**
	 * The score, passed and attempts of the participant on the start view,
	 * the summary of the other assessable course elements. Only for a
	 * participant of an assessable course element.
	 */
	private void updateAssessmentSummary(UserRequest ureq) {
		removeAsListenerAndDispose(assessmentSummaryCtrl);
		assessmentSummaryCtrl = null;
		flc.remove("assessmentSummary");
		if (!countAttempts || runContext.assessmentSummary() == null) {
			return;
		}
		assessmentSummaryCtrl = runContext.assessmentSummary().createController(ureq, getWindowControl());
		if (assessmentSummaryCtrl == null) {
			return;
		}
		listenTo(assessmentSummaryCtrl);
		flc.put("assessmentSummary", assessmentSummaryCtrl.getInitialComponent());
	}

	/**
	 * The one place where the view takes note of the end of a conversation:
	 * the run is stored if the outcome is final and no task stored it yet
	 * ({@link CommTrainerRunService#storeRun(ConversationRuntime, boolean)}).
	 * The service counts the attempt and sets the score once, whatever thread
	 * sees the end first: a redraw, a second browser tab, a new entry into
	 * the course element or a retry of the evaluation never counts again. A
	 * technical failure is no attempt. Runs on the thread of the request or,
	 * with the lock of the window, on the thread of the task that ended the
	 * conversation.
	 *
	 * @param discarding true if the Learner leaves the conversation for a new one
	 */
	private void countFinishedConversation(ConversationRuntime current, boolean discarding) {
		if (!countAttempts || current == null || current.getRunTarget() == null) {
			return;
		}
		runService.storeRun(current, discarding);
	}

	/**
	 * @param roles The roles of the user, can be <code>null</code>
	 * @param featureEnabled true if the AI feature is on and configured
	 * @return The i18n key of the text that replaces the view: guests never
	 *         use the element, and without the feature there is nothing to
	 *         do. <code>null</code> if the view can be shown.
	 */
	static String entryBlockKey(Roles roles, boolean featureEnabled) {
		if (roles == null || roles.isGuestOnly()) {
			return "error.guest";
		}
		if (!featureEnabled) {
			return CommTrainerErrors.DISABLED;
		}
		return null;
	}

	/**
	 * The message of a course element without a playable scenario
	 * ({@link ScenarioResolver#playable(ModuleConfiguration)}). A Learner
	 * gets one neutral message. An administrator, owner or coach of the
	 * course gets the case, without a text of the scenario: no stored
	 * scenario, a stored scenario that cannot be read, or one that is
	 * incomplete or fails the checks; each says to fix it in the course
	 * editor and to publish the course again.
	 *
	 * @param config The module configuration of the course element in the
	 *        run structure
	 * @param courseEditor true for an administrator, owner or coach
	 * @return The i18n key of the message
	 */
	static String notConfiguredKey(ModuleConfiguration config, boolean courseEditor) {
		if (!courseEditor) {
			return ERROR_NOT_CONFIGURED;
		}
		return switch (ScenarioResolver.resolve(config).origin()) {
			case MISSING -> ERROR_NOT_CONFIGURED_MISSING;
			case UNREADABLE -> ERROR_NOT_CONFIGURED_UNREADABLE;
			case STORED -> ERROR_NOT_CONFIGURED_INVALID;
		};
	}

	/**
	 * The check of every action that starts a model call: start, turn,
	 * retry, end with evaluation, evaluation retry, e-mail, voice upload,
	 * reply audio and its early synthesis.
	 *
	 * @param courseReadOnly true in a read-only course
	 * @param featureEnabled true if the AI feature is on and configured
	 * @param aiConsent true if the person consents to the AI, see
	 *        {@link #aiConsent(AiUserPreference, Object)}
	 * @return The i18n key of the refusal, <code>null</code> if the action
	 *         may run
	 */
	static String actionRefusalKey(boolean courseReadOnly, boolean featureEnabled, boolean aiConsent) {
		if (courseReadOnly) {
			return ERROR_READ_ONLY;
		}
		if (!featureEnabled) {
			return CommTrainerErrors.DISABLED;
		}
		if (!aiConsent) {
			return ERROR_AI_CONSENT;
		}
		return null;
	}

	/**
	 * The consent to the AI of the course element, as the quiz decides the AI
	 * correction (<code>QuizRunController.isAiCorrectionAllowed</code>): the
	 * answer of the dialog in this view first, then the stored choice. "On"
	 * grants, "Off" refuses; without a stored choice the dialog asks. The
	 * dialog opens only without a stored choice, so "Off" stays final for the
	 * view. The system default of the administrator does not decide, it only
	 * selects the primary button of the dialog.
	 *
	 * @param pref The stored choice of the person for {@link AiFeature#CommTrainer}
	 * @param runAnswer The answer of the dialog in this view, <code>null</code> without one
	 * @return The consent
	 */
	static AiConsent aiConsent(AiUserPreference pref, Boolean runAnswer) {
		if (runAnswer != null) {
			return runAnswer.booleanValue() ? AiConsent.GRANTED : AiConsent.REFUSED;
		}
		if (pref == AiUserPreference.ON) {
			return AiConsent.GRANTED;
		}
		if (pref == AiUserPreference.OFF) {
			return AiConsent.REFUSED;
		}
		return AiConsent.ASK;
	}

	/**
	 * @return The consent of the person now; the voice mapper calls it on a
	 *         servlet thread
	 */
	private AiConsent aiConsent() {
		return aiConsent(aiUserPreferenceService.get(guiPrefs, AiFeature.CommTrainer), aiConsentForRun);
	}

	/**
	 * @param pref The stored choice of the person
	 * @param runAnswer The answer of the dialog in this view
	 * @return true if "Off" in the AI settings refuses: the box names where
	 *         the person changes the choice
	 */
	static boolean isAiConsentOff(AiUserPreference pref, Boolean runAnswer) {
		return runAnswer == null && pref == AiUserPreference.OFF;
	}

	/**
	 * @return The refusal of a model call, see {@link #actionRefusalKey(boolean, boolean, boolean)}
	 */
	private String actionRefusalKey() {
		return actionRefusalKey(courseReadOnly, turnCalls.isEnabled(), aiConsent() == AiConsent.GRANTED);
	}

	/**
	 * @param webSocketConnected true if the WebSocket of the window is connected
	 * @return The poll interval while a model call runs (architecture review M6)
	 */
	static int pollInterval(boolean webSocketConnected) {
		return webSocketConnected ? POLL_INTERVAL_WEBSOCKET_MS : POLL_INTERVAL_MS;
	}

	/**
	 * The axis label of the radar chart: escaped, as the rubric overview
	 * does. The renderer removes tags, decodes the entities and escapes the
	 * JavaScript string; the chart sets the label as text.
	 */
	static String chartAxis(String label) {
		return StringHelper.escapeHtml(label);
	}

	/**
	 * Shows the refusal of an action that starts a model call. Without a
	 * stored choice and without an answer the consent dialog asks first, as
	 * before the start: the person repeats the action after "Allow". With
	 * "Off" or "Not now" the view shows the box of the consent.
	 *
	 * @return true if the action is refused
	 */
	private boolean refuseAction(UserRequest ureq) {
		String key = actionRefusalKey();
		if (key == null) {
			return false;
		}
		if (ERROR_AI_CONSENT.equals(key)) {
			askAiConsent(ureq, null);
		} else if (ERROR_READ_ONLY.equals(key)) {
			showWarning(key);
		} else {
			showError(key);
		}
		return true;
	}

	/**
	 * @param existing The session of the course element in the user session,
	 *        or <code>null</code>
	 * @param config The module configuration of the course element
	 * @return The scenario of the existing session, it keeps its scenario
	 *         until it ends; without a session, or for a session without its
	 *         scenario, the playable scenario of the course element.
	 *         <code>null</code> if the course element has none.
	 */
	static CommTrainerScenario scenarioToPlay(ConversationRuntime existing, ModuleConfiguration config) {
		if (existing != null && existing.getScenario() != null) {
			return existing.getScenario();
		}
		return ScenarioResolver.playable(config);
	}

	/**
	 * The controller keeps the scenario of the conversation that it shows,
	 * thus a render and the voice mapper do not resolve it again.
	 *
	 * @param current The conversation, not <code>null</code>
	 * @return The scenario of the conversation
	 */
	private CommTrainerScenario scenarioOf(ConversationRuntime current) {
		RunningScenario running = runningScenario;
		if (running != null && running.conversation() == current) {
			return running.scenario();
		}
		CommTrainerScenario s = scenarioToPlay(current, runContext.config());
		runningScenario = new RunningScenario(current, s);
		return s;
	}

	/**
	 * @param ureq The request
	 * @return The store of the conversations in the user session of the request
	 */
	private ConversationStore store(UserRequest ureq) {
		return new UserSessionConversationStore(ureq.getUserSession(), CommTrainerConfig.TYPE);
	}

	/**
	 * Registers the voice mapper and loads the voice script, only when the
	 * voice mode is available.
	 */
	private void initVoice(UserRequest ureq) {
		voiceAvailable = !courseReadOnly && voice.isAvailable();
		flc.contextPut("voiceAvailable", Boolean.valueOf(isVoiceFor(scenario)));
		if (voiceAvailable) {
			String voiceUrl = registerMapper(ureq, new CommTrainerVoiceMapper(getIdentity().getKey(), new VoiceHandler()));
			flc.contextPut("voiceUrl", voiceUrl);
			flc.contextPut("voiceMaxSeconds", Integer.toString(CommTrainerVoiceMapper.MAX_RECORDING_SECONDS));
			flc.put("voicejs", new JSAndCSSComponent("voicejs", new String[] { "js/openolat/commtrainervoice.js" }, null));
			// the replay and the audio download of the end view
			flc.put("replayjs", new JSAndCSSComponent("replayjs", new String[] { "js/openolat/commtrainerreplay.js" }, null));
		}
	}

	/**
	 * The voice mode needs the voice client of the instance and a scenario
	 * whose medium allows voice: never for an e-mail scenario.
	 *
	 * @param shown The scenario of the session or of the next start
	 * @return true if the view offers the voice mode for this scenario
	 */
	private boolean isVoiceFor(CommTrainerScenario shown) {
		return voiceAvailable && isVoiceAllowed(shown);
	}

	/**
	 * The fixed hints of the Facilitator are part of the conversation: they
	 * follow the language of the scenario, not the language of the user.
	 *
	 * @param shown The scenario of the session or of the next start
	 * @return The translator in the language of the scenario; the translator
	 *         of this controller if the scenario has the language of the user
	 *         or a language that this system does not offer
	 */
	private Translator scenarioTranslator(CommTrainerScenario shown) {
		return scenarioTranslator(shown, getTranslator());
	}

	/**
	 * @param translator The translator of the view
	 * @return The translator of the language of the scenario, the translator
	 *         of the view for the same or an unknown language
	 */
	static Translator scenarioTranslator(CommTrainerScenario shown, Translator translator) {
		String language = shown == null || shown.language() == null ? "" : shown.language().trim();
		if (language.isEmpty() || language.equals(translator.getLocale().getLanguage())) {
			return translator;
		}
		Locale scenarioLocale = I18nManager.getInstance().getLocaleOrNull(language);
		return scenarioLocale == null ? translator
				: Util.createPackageTranslator(CommTrainerRunController.class, scenarioLocale);
	}

	/**
	 * @param shown A scenario, can be <code>null</code>
	 * @return true if the medium of the scenario allows the voice mode
	 */
	static boolean isVoiceAllowed(CommTrainerScenario shown) {
		return shown != null && shown.medium().voiceAllowed();
	}

	@Override
	protected void initForm(FormItemContainer formLayout, Controller listener, UserRequest ureq) {
		// The poll runs only while a model call runs (see updateView). It also
		// runs with a WebSocket: a "redraw" push can get lost, and the WebSocket
		// can connect or drop after this controller was created.
		updateControl = new JSAndCSSComponent("intervall", getClass(), POLL_INTERVAL_MS);
		flc.put("updatecontrol", updateControl);

		levelEl = uifactory.addSliderElement("level", "level", formLayout);
		levelEl.setMinValue(FacilitatorPolicy.MIN_LEVEL);
		levelEl.setMaxValue(FacilitatorPolicy.MAX_LEVEL);
		levelEl.setStep(1);
		levelEl.setValue(session == null ? startLevel(scenario) : session.getLevel());
		levelEl.setDomReplacementWrapperRequired(false);
		levelEl.addActionListener(FormEvent.ONCHANGE);
		levelEl.setValueTexts(List.of(translate("level.0"), translate("level.1"), translate("level.2"),
				translate("level.3")));

		// the footer of the conversation: the master switch of speech, a toggle of the form
		audioEl = uifactory.addToggleButton("audio", null, translate("on"), translate("off"), formLayout);
		audioEl.setAriaLabel(translate("audio"));
		audioEl.setElementCssClass("o_sel_commtrainer_audio");
		audioEl.toggle(session == null ? audioDefault(ureq.getUserSession().getEntry(AUDIO_DEFAULT_KEY)) : session.isAudioOn());
		audioEl.setVisible(false);
		// the input area with audio on: a button group of the form as in the learning path list
		SelectionValues modes = new SelectionValues();
		modes.add(new SelectionValue(INPUT_MODE_TEXT, translate("input.mode.text")));
		modes.add(new SelectionValue(INPUT_MODE_VOICE, translate("input.mode.voice")));
		inputModeEl = uifactory.addButtonGroupSingleSelectHorizontal("inputMode", formLayout, modes);
		inputModeEl.setAriaLabel(translate("input.mode"));
		inputModeEl.setElementCssClass("o_sel_commtrainer_input_mode o_button_group_always_horizontal");
		inputModeEl.select(INPUT_MODE_VOICE, true);
		inputModeEl.addActionListener(FormEvent.ONCHANGE);
		inputModeEl.setVisible(false);

		startLink = uifactory.addFormLink("start", formLayout, Link.BUTTON);
		startLink.setPrimary(true);
		startLink.setElementCssClass("o_sel_commtrainer_start");

		resumeContinueLink = uifactory.addFormLink("resumeContinue", "resume.continue", null, formLayout, Link.BUTTON);
		resumeContinueLink.setPrimary(true);
		resumeContinueLink.setElementCssClass("o_sel_commtrainer_resume_continue");
		resumeFreshLink = uifactory.addFormLink("resumeFresh", "resume.fresh", null, formLayout, Link.BUTTON);
		resumeFreshLink.setElementCssClass("o_sel_commtrainer_resume_fresh");

		// e-mail only: the template shows it below the newest received e-mail,
		// the label follows the view (reply or new e-mail)
		replyLink = uifactory.addFormLink("reply", "email.reply", null, formLayout, Link.BUTTON);
		replyLink.setIconLeftCSS("o_icon o_icon-fw o_icon_reply");
		replyLink.setPrimary(true);
		replyLink.setElementCssClass("o_comm_trainer_reply");

		// the length check follows the medium and the limit of the administration, see updateMedium
		inputEl = uifactory.addTextAreaElement("input", "input", -1, CHAT_INPUT_ROWS, 60, false, false, "",
				formLayout);
		sendButton = uifactory.addFormSubmitButton("send", formLayout);
		sendButton.setElementCssClass("o_sel_commtrainer_send");
		endLink = uifactory.addFormLink("end", formLayout, Link.BUTTON);
		endLink.setElementCssClass("o_sel_commtrainer_end");
		retryLink = uifactory.addFormLink("retry", formLayout, Link.BUTTON);
		retryLink.setElementCssClass("o_sel_commtrainer_retry");
		evaluationRetryLink = uifactory.addFormLink("evaluationRetry", "evaluation.retry", null, formLayout, Link.BUTTON);
		evaluationRetryLink.setElementCssClass("o_sel_commtrainer_evaluation_retry");
		// leads back to the start view with the assessment summary and the list of the
		// conversations; a new conversation starts there
		restartLink = uifactory.addFormLink("restart", "restart.overview", null, formLayout, Link.BUTTON);
		restartLink.setElementCssClass("o_sel_commtrainer_restart");
		shareLink = uifactory.addFormLink("share", "run.share.end", null, formLayout, Link.BUTTON);
		shareLink.setIconLeftCSS("o_icon o_icon-fw o_icon_share");
		shareLink.setElementCssClass("o_sel_commtrainer_share");
		shareLink.setVisible(false);
		initDownload(formLayout);
		if (countAttempts) {
			// the runs of the Learner on the start view, in the form of this view
			runListCtrl = new CommTrainerRunListController(ureq, getWindowControl(), mainForm, getIdentity(),
					runContext);
			listenTo(runListCtrl);
			formLayout.add("runList", runListCtrl.getInitialFormItem());
		}

		initPortraits();
		initCriteriaCharts();
	}

	/**
	 * The split button of the end view, as the buttons of the assessment form
	 * (<code>AssessmentForm</code>): the primary action "Download PDF" (or
	 * "Print" without the PDF service) and a menu with "Download audio". The
	 * menu item is a plain link: the script of the replay builds the WAV file
	 * in the browser, the server is not involved.
	 */
	private void initDownload(FormItemContainer formLayout) {
		boolean pdf = pdfModule.isEnabled();
		// a link of the form component, as the print button of the evaluation
		// form report (EvaluationFormPrintSelectionController)
		downloadLink = LinkFactory.createCustomLink("download", "download", pdf ? "download.pdf" : "download.print", Link.BUTTON,
				flc.getFormItemComponent(), this);
		downloadLink.setIconLeftCSS(pdf ? "o_icon o_icon-fw o_filetype_pdf" : "o_icon o_icon-fw o_icon_print");
		downloadLink.setElementCssClass("o_sel_commtrainer_download");
		if (!pdf) {
			// the print view opens in the click: a popup blocker lets it through
			downloadLink.setPopup(new LinkPopupSettings(950, 750, "commtrainer"));
		}

		downloadMenu = uifactory.addDropdownMenu("download.more", null, null, formLayout, getTranslator());
		downloadMenu.setOrientation(DropdownOrientation.right);
		downloadMenu.setAriaLabel(translate("download.more"));
		ExternalLinkItem audioLink = uifactory.addExternalLink("download.audio", "#", null, formLayout);
		audioLink.setName(translate("download.audio"));
		audioLink.setIconLeftCSS("o_icon o_icon-fw o_icon_audio");
		audioLink.setElementCssClass("o_comm_trainer_audio_download o_sel_commtrainer_download_audio");
		if (audioLink.getComponent() instanceof ExternalLink link) {
			link.setAriaRole("menuitem");
		}
		downloadMenu.addElement(audioLink);
	}

	/**
	 * The radar charts of the evaluation, configured as the rubric overview of
	 * the evaluation forms in the portfolio (<code>RubricRadarController</code>)
	 * and the review statistics of Selectus: the values of the scale with
	 * integer labels, or the position on the scale in percent
	 * ({@link CriteriaChart}). With one series there is no legend, as in
	 * Selectus: the legend of the component has about 100 pixels and cuts a
	 * longer series name, the hint text of the template names the series. A
	 * second series (self-assessment) switches the legend on with short names.
	 * The charts follow in {@link #updateCriteriaCharts(List)}.
	 */
	private void initCriteriaCharts() {
		// The chart validates its libraries only while it is visible, and only a
		// dispatch validates. The evaluation arrives on a pool thread and the
		// poll renders the dirty components without validation: load the
		// libraries with the first render of this view. Same paths as the chart,
		// the browser loads each file once.
		flc.put("radarJs", new JSAndCSSComponent("radarJs",
				new String[] { "js/d3/d3.min.js", "js/jquery/openolat/jquery.statistics.radarchart.js" }, null));
	}

	/**
	 * The portraits of the chat rows, as the chat of the instant messaging
	 * shows them: the portrait of the Learner (picture or initials) and an
	 * initials portrait of the Simulated person in the fixed grey of OpenOlat.
	 * The card of a Learner e-mail shows the portrait of the user, as the
	 * chat does.
	 * The template renders each portrait in every row of its speaker, thus
	 * the components render without a DOM wrapper (no duplicate IDs); a
	 * change redraws the whole view anyway.
	 */
	private void initPortraits() {
		UserPortraitComponent learnerPortrait = UserPortraitFactory.createUserPortrait("learnerPortrait",
				flc.getFormItemComponent(), getLocale());
		learnerPortrait.setSize(PortraitSize.small);
		learnerPortrait.setDomReplacementWrapperRequired(false);
		learnerPortrait.setPortraitUser(userPortraitService.createPortraitUser(getLocale(), getIdentity()));

		personPortrait = UserPortraitFactory.createUserPortrait("personPortrait",
				flc.getFormItemComponent(), getLocale());
		personPortrait.setSize(PortraitSize.small);
		personPortrait.setDomReplacementWrapperRequired(false);
		updatePersonPortrait(CommTrainerChatView.simulatedPersonName(scenario));
	}

	/**
	 * Sets the initials portrait of the Simulated person, only when the name
	 * changed: another scenario has another person.
	 */
	private void updatePersonPortrait(String personName) {
		if (personPortrait == null || Objects.equals(personName, portraitPersonName)) {
			return;
		}
		personPortrait.setPortraitUser(rolePortraitUser(personName));
		portraitPersonName = personName;
	}

	/**
	 * @param name The name of a role of the scenario
	 * @return An initials portrait in the fixed grey, without identity,
	 *         picture and presence
	 */
	private PortraitUser rolePortraitUser(String name) {
		return userPortraitService.createPortraitUser(Long.valueOf(-1), Identity.STATUS_ACTIV, false,
				null, CommTrainerChatView.portraitInitials(name), CommTrainerChatView.ROLE_INITIALS_CSS, name, null);
	}

	/**
	 * The input mode and the switch "Audio" are a selection and a toggle: the
	 * form marks itself as unsaved after their click, with the warning on
	 * leaving the page. With an empty text field there is nothing to lose:
	 * no mark. A typed text that is not sent keeps it.
	 */
	@Override
	protected void markDirtinessToContainer(FormItem source, FormEvent event) {
		if (isWithoutUnsavedText(source != null && (source == inputModeEl || source == audioEl), inputEl.getValue())) {
			return;
		}
		super.markDirtinessToContainer(source, event);
	}

	/**
	 * @param footerControl true for an event of the input mode or of the
	 *        switch "Audio"
	 * @param text The value of the text field
	 * @return true if the event leaves the form clean: a footer control with
	 *         an empty text field
	 */
	static boolean isWithoutUnsavedText(boolean footerControl, String text) {
		return footerControl && !StringHelper.containsNonWhitespace(text);
	}

	@Override
	protected void formInnerEvent(UserRequest ureq, FormItem source, FormEvent event) {
		claimChangeListener();
		if (source == levelEl) {
			if (session != null) {
				session.setLevel((int) Math.round(levelEl.getValue()));
			}
			// keep the focus on the slider
			updateView(false);
		} else if (source == audioEl) {
			doSetAudio(ureq, audioEl.isOn());
		} else if (source == inputModeEl) {
			// a key of the button group, anything else is the speech input
			textMode = inputModeEl.isOneSelected() && INPUT_MODE_TEXT.equals(inputModeEl.getSelectedKey());
			updateView(true);
		} else if (source == startLink) {
			doStart(ureq);
		} else if (source == replyLink) {
			doOpenCompose(ureq);
		} else if (source == resumeContinueLink) {
			if (!askAiConsent(ureq, ConsentAction.CONTINUE)) {
				resumeQuestion = false;
			}
			updateView(true);
		} else if (source == resumeFreshLink) {
			doFreshStart(ureq);
		} else if (source == endLink) {
			doEnd(ureq);
		} else if (source == retryLink) {
			doRetry(ureq);
		} else if (source == evaluationRetryLink) {
			doRetryEvaluation(ureq);
		} else if (source == restartLink) {
			doRestart(ureq);
		} else if (source == shareLink) {
			doConfirmShare(ureq);
		} else {
			super.formInnerEvent(ureq, source, event);
		}
	}

	/**
	 * "Send" is the submit button of the form: after every form event (start,
	 * input mode, switch "Audio", slider, end, poll) the form counts as not
	 * submitted, and the button renders as unsaved (<code>FormButtonRenderer</code>).
	 * Only a typed text that is not sent is unsaved: with an empty text field
	 * each view marks the form as clean, as the test run does with its
	 * navigation (<code>AssessmentTestDisplayController</code>). Typing still
	 * marks the button and arms the warning on leaving the page, the listener
	 * of the text field does it in the browser.
	 */
	private void keepSendClean() {
		if (!StringHelper.containsNonWhitespace(inputEl.getValue())) {
			mainForm.forceSubmittedAndValid();
		}
	}

	@Override
	protected boolean validateFormLogic(UserRequest ureq) {
		boolean allOk = super.validateFormLogic(ureq);

		inputEl.clearError();
		// the e-mail is written and checked in its own dialog
		if (session != null && !scenarioOf(session).isEmailMedium()) {
			Limits limits = trainerModule.getLimits(CommTrainerMedium.CHAT);
			InputErrors errors = validateInput(limits, null, inputEl.getValue());
			if (errors.textError() != null) {
				inputEl.setErrorKey(errors.textError(), Integer.toString(limits.maxTextLength()));
				allOk = false;
			}
		}
		return allOk;
	}

	/**
	 * Checks the subject and the text of a Learner turn, both at once: the
	 * Learner sees all errors of the e-mail after one send.
	 *
	 * @param limits The limits of the medium of the scenario of the session
	 * @param subject The value of the subject field, <code>null</code> in a
	 *        chat scenario
	 * @param text The value of the text field
	 * @return The error of the subject field and the error of the text field.
	 *         A length error takes the limit as argument {0}.
	 */
	static InputErrors validateInput(Limits limits, String subject, String text) {
		return validateInput(limits, subject, text, null);
	}

	/**
	 * @param answeredText The body of the e-mail that the Learner answers,
	 *        <code>null</code> for the chat and a new e-mail: only its quoted
	 *        lines are not own text
	 * @see #validateInput(Limits, String, String)
	 */
	static InputErrors validateInput(Limits limits, String subject, String text, String answeredText) {
		return new InputErrors(CommTrainerInputValidator.validateSubject(limits, subject).orElse(null),
				CommTrainerInputValidator.validateText(limits, text, answeredText).orElse(null));
	}

	/**
	 * @param medium The medium of the scenario of the session
	 * @param subjectValue The value of the subject field
	 * @return The subject of the next Learner e-mail: the value of the
	 *         subject field. <code>null</code> in a chat scenario, it has no
	 *         subject.
	 */
	static String learnerSubject(CommTrainerMedium medium, String subjectValue) {
		return medium == CommTrainerMedium.EMAIL ? subjectValue : null;
	}

	@Override
	protected void formOK(UserRequest ureq) {
		if (session == null || scenarioOf(session).isEmailMedium()) {
			return;
		}
		if (refuseAction(ureq)) {
			updateView(true);
			return;
		}
		claimChangeListener();
		if (session.addLearnerTurn(inputEl.getValue())) {
			inputEl.setValue("");
			inputEl.clearError();
			turnRunner.submitTurn(session, turnCalls, usageContext());
		} else {
			// second send while the AI answers (double click, second browser tab):
			// no second turn, and a double click must not fill the field again
			if (isLastLearnerText(inputEl.getValue())) {
				inputEl.setValue("");
			}
			// a stale tab in another phase: the new view shows the true state
			if (session.getPhase() == CommTrainerPhase.WAITING) {
				showWarning("warning.wait");
			}
		}
		updateView(true);
	}

	/**
	 * The session has one listener. A second browser tab on the same course
	 * element takes it over; the tab with the latest Learner action claims it
	 * back, so the push reaches the tab that waits for the reply.
	 */
	private void claimChangeListener() {
		if (session != null && active) {
			session.setChangeListener(changeListener);
		}
	}

	private boolean isLastLearnerText(String text) {
		List<CommTrainerTurn> turns = session.getTurns();
		for (int i = turns.size(); i-- > 0; ) {
			CommTrainerTurn turn = turns.get(i);
			if (turn.speaker() == CommTrainerSpeaker.LEARNER) {
				return turn.text() != null && text != null && turn.text().trim().equals(text.trim());
			}
		}
		return false;
	}

	@Override
	protected void doDispose() {
		active = false;
		ConversationRuntime current = session;
		if (current != null) {
			current.clearChangeListener(changeListener);
		}
		voiceState.clearAudio();
		super.doDispose();
	}

	private void doStart(UserRequest ureq) {
		if (session == null && askAiConsent(ureq, ConsentAction.START)) {
			// the dialog asks first, "Allow" starts the conversation
		} else if (session == null && refuseAction(ureq)) {
			// switched off since this view was built, or a read-only course: no new conversation
		} else if (session == null) {
			ConversationStore store = store(ureq);
			ConversationRuntime existing = store.load(conversationKey).orElse(null);
			if (existing != null) {
				// started in another browser tab
				session = existing;
				scenario = scenarioOf(existing);
				levelEl.setValue(session.getLevel());
				session.setChangeListener(changeListener);
			} else {
				// the Author may have chosen another scenario since this view was built
				CommTrainerScenario next = scenarioToPlay(null, runContext.config());
				if (next == null) {
					flc.contextPut("blockedKey", notConfiguredKey(runContext.config(), courseEditor));
				} else if (attemptsExhaustedText() != null) {
					// a stale button: the start view says why no conversation starts
				} else if (InstructionGeneration.isStartAllowed(next, runContext.subIdent())) {
					doStartConversation(ureq, store, next);
				} else {
					// a stored scenario that fails the input checks: the element is not available
					flc.contextPut("blockedKey", ERROR_SCENARIO_UNAVAILABLE);
				}
			}
		}
		updateView(true);
	}

	private void doStartConversation(UserRequest ureq, ConversationStore store, CommTrainerScenario next) {
		ConversationRuntime started = ConversationRuntime.start(next, (int) Math.round(levelEl.getValue()),
				trainerModule.getMaxLearnerTurns(), trainerModule.getMaxRetries());
		// the conversation of a participant is stored as a run, with the access
		// of the coaches of this moment: the notice shows it, the run keeps it
		if (countAttempts) {
			started.setRunTarget(new CommTrainerRunTarget(getIdentity(), courseEntry, runContext.subIdent(),
					CommTrainerScoring.coachAccess(runContext.config())));
		}
		if (isStartAllowed(started)) {
			// the audio choice of the last conversation in this user session
			started.setAudioOn(audioDefault(ureq.getUserSession().getEntry(AUDIO_DEFAULT_KEY)));
			scenario = next;
			session = started;
			runningScenario = new RunningScenario(session, scenario);
			store.save(conversationKey, session);
			session.setChangeListener(changeListener);
			log.info("Communication Trainer session {} started [scenario={}, template={}]", session.getId(),
					ScenarioResolver.storedHash(runContext.config()),
					CommTrainerInstructionCompiler.TEMPLATE_VERSION);
		}
	}

	/**
	 * The level of the slider before the first conversation: the start value
	 * of the scenario. The Learner can change it.
	 *
	 * @param shown The scenario of the next start, can be <code>null</code>
	 * @return The level, 0 to 3
	 */
	static int startLevel(CommTrainerScenario shown) {
		if (shown == null || shown.frame() == null) {
			return FacilitatorPolicy.DEFAULT_LEVEL;
		}
		return FacilitatorPolicy.clampLevel(shown.frame().interventionLevelOrDefault());
	}

	/**
	 * The daily limits apply to a new start only, never to a running
	 * conversation. An accepted start counts at once. A refusal shows why.
	 *
	 * @param started The new conversation, not saved yet
	 * @return true if the new conversation can start
	 */
	private boolean isStartAllowed(ConversationRuntime started) {
		StartCheck check = trainerLimits.checkAndRecordStart(getIdentity(), usageContext(started));
		if (check == StartCheck.PERSON_LIMIT) {
			showWarning("error.limit.person", Integer.toString(trainerModule.getMaxConversationsPerDay()));
		} else if (check == StartCheck.INSTANCE_LIMIT) {
			showWarning("error.limit.instance");
		}
		return check == StartCheck.OK;
	}

	private void doEnd(UserRequest ureq) {
		if (session != null && refuseAction(ureq)) {
			// the end starts the evaluation call
		} else if (session != null && session.endByLearner()) {
			turnRunner.submitEvaluation(session, turnCalls, usageContext());
		}
		// the end button is gone: the view moves the focus to the heading of the evaluation
		updateView(true);
	}

	/**
	 * The switch "Audio": the conversation keeps the state and enforces it,
	 * the user session keeps it as the default of the next conversation. Off
	 * drops the cached audio of the reply; the script stops the audio and
	 * releases the microphone when the redraw has no speech controls.
	 *
	 * @param on The state of the switch after the click, a state of the
	 *        server: the request carries no value
	 */
	private void doSetAudio(UserRequest ureq, boolean on) {
		ureq.getUserSession().putEntry(AUDIO_DEFAULT_KEY, Boolean.valueOf(on));
		ConversationRuntime current = session;
		if (current != null) {
			current.setAudioOn(on);
		}
		if (!on) {
			voiceState.clearAudio();
		}
		updateView(false);
	}

	/**
	 * @param entry The entry {@link #AUDIO_DEFAULT_KEY} of the user session,
	 *        can be anything or <code>null</code>
	 * @return false only for <code>Boolean.FALSE</code>: audio is on by
	 *         default
	 */
	static boolean audioDefault(Object entry) {
		return !Boolean.FALSE.equals(entry);
	}

	/**
	 * @return The context help of the slider: the four levels, one per line,
	 *         escaped. HTML of the tooltip of the form help.
	 */
	private String levelHelp() {
		StringBuilder sb = new StringBuilder(256);
		for (int l = FacilitatorPolicy.MIN_LEVEL; l <= FacilitatorPolicy.MAX_LEVEL; l++) {
			if (sb.length() > 0) {
				sb.append("<br>");
			}
			sb.append(StringHelper.escapeHtml(translate("level." + l)));
		}
		return sb.toString();
	}

	private void doRetry(UserRequest ureq) {
		if (session != null && !refuseAction(ureq)) {
			if (session.retryLastTurn()) {
				turnRunner.submitTurn(session, turnCalls, usageContext());
			} else if (session.isRetryLimitReached()) {
				showWarning(mediumKey("error.retry.limit.turn"));
			}
		}
		updateView(true);
	}

	private void doRetryEvaluation(UserRequest ureq) {
		if (session != null && !refuseAction(ureq)) {
			if (session.retryEvaluation()) {
				turnRunner.submitEvaluation(session, turnCalls, usageContext());
			} else if (session.isRetryLimitReached()) {
				showWarning(mediumKey("error.retry.limit.evaluation"));
			}
		}
		updateView(true);
	}

	/**
	 * @param key An i18n key with an e-mail variant
	 * @return The key in the medium of the scenario of the running conversation
	 */
	private String mediumKey(String key) {
		return scenarioOf(session).isEmailMedium() ? key + ".email" : key;
	}

	private void doRestart(UserRequest ureq) {
		// only an ended conversation: a stale button of a second tab must
		// not drop a running conversation
		if (session != null && session.getPhase() == CommTrainerPhase.DONE) {
			discardSession(ureq);
			// a new conversation is a new run: the answer of the dialog does not carry over, as in the quiz
			aiConsentForRun = null;
		}
		updateView(true);
	}

	/**
	 * The answer "start a new conversation" to the question on the entry: the
	 * running conversation is dropped as "Back to the overview" drops an ended
	 * one, the view shows the briefing of the configured scenario. A model
	 * call that still runs for the dropped conversation changes only that
	 * conversation, which nobody shows any more.
	 */
	private void doFreshStart(UserRequest ureq) {
		if (resumeQuestion && session != null) {
			discardSession(ureq);
			// a new conversation is a new run: the answer of the dialog does not carry over, as in the quiz
			aiConsentForRun = null;
		}
		resumeQuestion = false;
		updateView(true);
	}

	/**
	 * Removes the session of this view from the user session and resets the
	 * view to the briefing of the configured scenario.
	 */
	private void discardSession(UserRequest ureq) {
		session.clearChangeListener(changeListener);
		// a conversation with a Learner turn that ends here is stored, before the discard
		countFinishedConversation(session, true);
		// a model call of the dropped conversation that waits for a permit gives up
		session.discard();
		// a stale tab must not remove the conversation that another tab started
		ConversationStore store = store(ureq);
		if (store.load(conversationKey).orElse(null) == session) {
			store.remove(conversationKey);
		}
		session = null;
		// the briefing before the next start shows the configured scenario
		scenario = scenarioToPlay(null, runContext.config());
		// the start view lists the run of the conversation that just ended
		if (runListCtrl != null) {
			runListCtrl.reload();
		}
		updateAssessmentSummary(ureq);
		voiceState.clearAudio();
		inputEl.setValue("");
		inputEl.clearError();
	}

	/**
	 * A conversation that runs (not ended, no evaluation, no abort) and has
	 * at least one Learner turn: the entry into the element asks whether to
	 * continue it or to start a new one. A conversation without a Learner
	 * turn has nothing to lose and continues without a question.
	 *
	 * @param snapshot The state of the session, can be <code>null</code>
	 * @return true if the entry asks
	 */
	static boolean isResumeQuestion(CommTrainerSession.Snapshot snapshot) {
		if (snapshot == null || snapshot.learnerTurnCount() < 1) {
			return false;
		}
		CommTrainerPhase phase = snapshot.phase();
		return phase == CommTrainerPhase.CONVERSATION || phase == CommTrainerPhase.WAITING
				|| phase == CommTrainerPhase.TURN_FAILED;
	}

	/**
	 * @param running The scenario of the running conversation
	 * @param configured The scenario that the element plays for a new start
	 * @return true if a new start plays another scenario than the running
	 *         conversation: the question says so
	 */
	static boolean isScenarioChanged(CommTrainerScenario running, CommTrainerScenario configured) {
		return running != null && configured != null && !Objects.equals(running, configured);
	}

	/**
	 * The text and the buttons of the question on the entry, in the wording of
	 * the medium of the running conversation.
	 */
	private void updateResume(ConversationRuntime current, CommTrainerSession.Snapshot snapshot, CommTrainerChatView view) {
		boolean ask = resumeQuestion && current != null && snapshot != null;
		resumeContinueLink.setVisible(ask);
		resumeFreshLink.setVisible(ask);
		if (!ask) {
			flc.contextRemove("resumeText");
			flc.contextRemove("resumeNote");
			return;
		}
		CommTrainerScenario running = scenarioOf(current);
		int count = snapshot.learnerTurnCount();
		String date = "";
		String time = "";
		if (!snapshot.turns().isEmpty() && snapshot.turns().get(0).time() != null) {
			Formatter formatter = Formatter.getInstance(getLocale());
			Date started = Date.from(snapshot.turns().get(0).time());
			date = formatter.formatDate(started);
			time = formatter.formatTimeShort(started);
		}
		String infoKey = view.textKey(count == 1 ? "resume.info.one" : "resume.info");
		flc.contextPut("resumeText", translate(infoKey, view.getTitle(), date, time, Integer.toString(count)));
		CommTrainerScenario configured = scenarioToPlay(null, runContext.config());
		if (isScenarioChanged(running, configured)) {
			flc.contextPut("resumeNote", translate(view.textKey("resume.scenario.changed")));
		} else {
			flc.contextRemove("resumeNote");
		}
		resumeContinueLink.setI18nKey(view.textKey("resume.continue"));
		resumeFreshLink.setI18nKey(view.textKey("resume.fresh"));
	}

	@Override
	public void event(UserRequest ureq, Component source, Event event) {
		if (source == downloadLink) {
			doDownload(ureq);
		} else if ("ONCLICK".equals(event.getCommand()) && END_HOLD_PLAYED.equals(ureq.getParameter(END_HOLD_PARAM))) {
			doEndHoldDone();
		}
		super.event(ureq, source, event);
	}

	/**
	 * The script reports that the reply audio has ended, was stopped or
	 * cannot play: the view shows the end. Untrusted and harmless: it only
	 * ends the wait of this view.
	 */
	private void doEndHoldDone() {
		if (endHold) {
			endHold = false;
			updateView(false);
		}
	}

	@Override
	protected void event(UserRequest ureq, Controller source, Event event) {
		if (source == aiConsentCtrl) {
			ConsentAction action = consentAction;
			cmc.deactivate();
			cleanUp();
			doAnswerAiConsent(ureq, event, action);
		} else if (source == composeCtrl) {
			if (event == Event.DONE_EVENT) {
				doSendEmail(ureq, composeCtrl.getSubject(), composeCtrl.getBody());
			}
			cmc.deactivate();
			cleanUp();
			// back in the view: the focus goes to the reply button (cancel) or
			// to the transcript with the sent e-mail (send), see the template
			boolean sent = event == Event.DONE_EVENT;
			updateView(!sent);
			flc.contextPut("focusTranscript", Boolean.valueOf(sent));
		} else if (source == shareCtrl) {
			if (event == Event.DONE_EVENT) {
				doShare(shareCtrl.getRunKey(), shareCtrl.getAccess());
			}
			cmc.deactivate();
			cleanUp();
			updateView(true);
		} else if (source == runListCtrl) {
			if (event == Event.CHANGED_EVENT) {
				updateAssessmentSummary(ureq);
				updateView(false);
			}
		} else if (source == cmc) {
			// the consent dialog closed with the X or with Escape counts as "Not now", as in the quiz
			boolean consentDialog = aiConsentCtrl != null;
			cleanUp();
			if (consentDialog) {
				doAnswerAiConsent(ureq, AiConsentController.DENY_EVENT, null);
			} else {
				updateView(true);
			}
		}
		super.event(ureq, source, event);
	}

	private void cleanUp() {
		removeAsListenerAndDispose(aiConsentCtrl);
		removeAsListenerAndDispose(shareCtrl);
		removeAsListenerAndDispose(composeCtrl);
		removeAsListenerAndDispose(cmc);
		aiConsentCtrl = null;
		consentAction = null;
		shareCtrl = null;
		composeCtrl = null;
		cmc = null;
	}

	/**
	 * Opens the consent dialog of the AI features (OO-9784) when the person
	 * has made no choice yet, as the quiz does before an AI correction
	 * (<code>QuizRunController.doAskAiCorrectionConsent</code>). With
	 * "Off" or after "Not now" no dialog opens: the view shows the box of the
	 * consent.
	 *
	 * @param action What "Allow" continues, <code>null</code> if the person repeats the action
	 * @return true if the action waits for the consent: no model call now
	 */
	private boolean askAiConsent(UserRequest ureq, ConsentAction action) {
		AiConsent consent = aiConsent();
		if (consent == AiConsent.GRANTED || actionRefusalKey(courseReadOnly, turnCalls.isEnabled(), true) != null) {
			// with consent, or a read-only course or the feature off: refuseAction says why
			return false;
		}
		if (consent == AiConsent.ASK && ureq instanceof SyntheticUserRequest) {
			// not an action of this person, as in the quiz: no modal dialog, the run fails closed
			aiConsentForRun = Boolean.FALSE;
		} else if (consent == AiConsent.ASK && !guardModalController(cmc)) {
			aiConsentCtrl = new AiConsentController(ureq, getWindowControl(), AiFeature.CommTrainer,
					aiModule.isUserDefaultOn(AiFeature.CommTrainer));
			listenTo(aiConsentCtrl);
			consentAction = action;
			cmc = new CloseableModalController(getWindowControl(), translate("close"),
					aiConsentCtrl.getInitialComponent(), true, aiConsentCtrl.getModalTitle());
			listenTo(cmc);
			cmc.activate();
		}
		return true;
	}

	/**
	 * "Always allow" stores ON in the AI settings. "Allow once" and "Not now"
	 * hold for this view until a new conversation, as in the quiz; after "Not
	 * now" the view shows the box of the consent.
	 *
	 * @param action What "Allow" continues, <code>null</code> for nothing
	 */
	private void doAnswerAiConsent(UserRequest ureq, Event answer, ConsentAction action) {
		boolean allowed = answer == AiConsentController.ALLOW_ALWAYS_EVENT
				|| answer == AiConsentController.ALLOW_ONCE_EVENT;
		if (answer == AiConsentController.ALLOW_ALWAYS_EVENT) {
			aiUserPreferenceService.set(guiPrefs, AiFeature.CommTrainer, AiUserPreference.ON);
		}
		aiConsentForRun = Boolean.valueOf(allowed);
		if (allowed && action == ConsentAction.START) {
			doStart(ureq);
		} else {
			if (allowed && action == ConsentAction.CONTINUE) {
				resumeQuestion = false;
			}
			updateView(true);
		}
	}

	/**
	 * The end view offers to make the run of the conversation available to
	 * the coaches, as the list of the runs does. The run is loaded again.
	 */
	private void doConfirmShare(UserRequest ureq) {
		if (guardModalController(cmc) || endRun == null) {
			return;
		}
		CommTrainerRun run = runService.getRun(endRun.getKey());
		if (run == null || !run.getIdentity().getKey().equals(getIdentity().getKey())
				|| run.getCoachAccess() == CommTrainerCoachAccess.CONVERSATION) {
			updateView(false);
			return;
		}
		shareCtrl = new CommTrainerShareController(ureq, getWindowControl(), run);
		listenTo(shareCtrl);
		cmc = new CloseableModalController(getWindowControl(), translate("close"), shareCtrl.getInitialComponent(),
				true, translate("share.title"));
		listenTo(cmc);
		cmc.activate();
	}

	private void doShare(Long runKey, CommTrainerCoachAccess access) {
		CommTrainerRun run = runService.getRun(runKey);
		CommTrainerRun widened = run == null || access == null ? null : runService.widenCoachAccess(run, access, getIdentity());
		if (widened != null) {
			endRun = widened;
			showInfo("share.done");
		}
	}

	/**
	 * The stored run of the ended conversation, for the action "Make
	 * available to coaches": one query per conversation, only in the end
	 * view of a participant.
	 */
	private CommTrainerRun endRun(ConversationRuntime current, CommTrainerChatView view) {
		if (!countAttempts || current == null || !view.isDone() || current.getRunTarget() == null) {
			return null;
		}
		if (!current.getId().equals(endRunConversationId)) {
			CommTrainerRun run = runService.getRunOfConversation(current.getId());
			endRun = run != null && run.getIdentity().getKey().equals(getIdentity().getKey()) ? run : null;
			endRunConversationId = endRun == null ? null : current.getId();
		}
		return endRun;
	}

	/**
	 * Opens the dialog of the next e-mail: the reply to the newest e-mail of
	 * the Simulated person with its quote, or a new e-mail without a quote if
	 * the Learner writes the first e-mail. Only in the phase CONVERSATION of
	 * an e-mail scenario.
	 */
	private void doOpenCompose(UserRequest ureq) {
		if (session == null || composeCtrl != null) {
			return;
		}
		if (refuseAction(ureq)) {
			updateView(true);
			return;
		}
		claimChangeListener();
		CommTrainerSession.Snapshot snapshot = session.snapshot();
		CommTrainerChatView view = CommTrainerChatView.of(scenarioOf(session), snapshot, getTranslator(), learnerDisplayName,
				scenarioTranslator(scenarioOf(session)));
		if (!view.isReplyAvailable()) {
			updateView(true);
			return;
		}

		CommTrainerTurn original = lastReceivedEmail(snapshot.turns());
		String attribution = null;
		String body = "";
		if (original != null) {
			attribution = attribution(original, view.getSimulatedPersonName());
			body = CommTrainerEmailQuote.quote(attribution, original.text());
		}
		composeCtrl = new CommTrainerEmailComposeController(ureq, getWindowControl(),
				nameWithAddress(view.getLearnerName(), view.getLearnerAddress()),
				nameWithAddress(view.getSimulatedPersonName(), view.getSimulatedPersonAddress()),
				view.getNextSubject(), body, attribution, original == null ? null : original.text());
		listenTo(composeCtrl);

		String title = translate(original == null ? "email.new" : "email.reply");
		cmc = new CloseableModalController(getWindowControl(), translate("close"), composeCtrl.getInitialComponent(),
				true, title);
		listenTo(cmc);
		cmc.activate();
	}

	/**
	 * @param turns The turns of the session
	 * @return The newest e-mail of the Simulated person with a body, or
	 *         <code>null</code> if there is none
	 */
	static CommTrainerTurn lastReceivedEmail(List<CommTrainerTurn> turns) {
		for (int i = turns.size(); i-- > 0; ) {
			CommTrainerTurn turn = turns.get(i);
			if (turn.speaker() == CommTrainerSpeaker.SIMULATED_PERSON && StringHelper.containsNonWhitespace(turn.text())) {
				return turn;
			}
		}
		return null;
	}

	/**
	 * @return The attribution line of the quote, "Am 21.11.2026 um 10:50
	 *         schrieb Nicola Graf:", without date and time when the turn has
	 *         no time
	 */
	private String attribution(CommTrainerTurn original, String personName) {
		if (original.time() == null) {
			return translate("email.quote.attribution.notime", personName);
		}
		Formatter formatter = Formatter.getInstance(getLocale());
		Date date = Date.from(original.time());
		return translate("email.quote.attribution", formatter.formatDate(date), formatter.formatTimeShort(date),
				personName);
	}

	/**
	 * Adds the e-mail of the dialog as Learner turn and starts the reply, as
	 * the send of the chat does.
	 */
	private void doSendEmail(UserRequest ureq, String subject, String body) {
		if (session == null || refuseAction(ureq)) {
			return;
		}
		claimChangeListener();
		if (session.addLearnerTurn(subject, body)) {
			turnRunner.submitTurn(session, turnCalls, usageContext());
		} else if (session.getPhase() == CommTrainerPhase.WAITING) {
			// a second send from another browser tab
			showWarning("warning.wait");
		}
	}

	private AiUsageContext usageContext() {
		return usageContext(session);
	}

	private AiUsageContext usageContext(ConversationRuntime current) {
		return CommTrainerTurnCalls.usageContext(current.getId(), getIdentity(), courseEntry, runContext.subIdent(),
				getLocale());
	}

	/**
	 * Runs on a pool thread, and by design possibly once more after the
	 * dispose of this controller. Never throws, needs no
	 * <code>UserRequest</code>.
	 */
	private void onSessionChanged() {
		try {
			if (!active || window == null || windowBackOffice == null) {
				return;
			}
			synchronized (window) {
				if (!active) {
					return;
				}
				updateView(true);
				flc.setDirty(true);
			}
			startEarlySynthesis();
			windowBackOffice.requestImmediateRender();
		} catch (Exception e) {
			log.error("Communication Trainer: cannot update the view of the course element {}", runContext.subIdent(), e);
		}
	}

	/**
	 * @param focusInput true to put the focus on the text field of the
	 *        Learner when the template renders it
	 */
	private void updateView(boolean focusInput) {
		ConversationRuntime current = session;
		countFinishedConversation(current, false);
		if (current == null && scenario == null) {
			// no conversation and no playable scenario: the course element is not configured
			flc.contextPut("blockedKey", notConfiguredKey(runContext.config(), courseEditor));
			return;
		}
		CommTrainerSession.Snapshot snapshot = current == null ? null : current.snapshot();
		// a running or ended session renders the scenario it started with
		CommTrainerScenario shown = current == null ? scenario : scenarioOf(current);
		updatePersonPortrait(CommTrainerChatView.simulatedPersonName(shown));
		CommTrainerChatView view = CommTrainerChatView.of(shown, snapshot, getTranslator(), learnerDisplayName,
				scenarioTranslator(shown));
		flc.contextPut("view", view);
		flc.contextPut("score", snapshot == null || !view.isEnded() ? null
				: CommTrainerScoreView.ofEvaluation(runContext.config(), shown.criteria(),
						snapshot.evaluation(), getTranslator()));
		attemptsExhausted = current == null ? attemptsExhaustedText() : null;
		flc.contextPut("attemptsExhausted", attemptsExhausted);
		flc.contextPut("readOnly", Boolean.valueOf(courseReadOnly));
		// the box "this course element needs AI" with "Off" or "Not now"; a read-only
		// course or the feature off: the view says why, not the consent
		boolean consentBox = actionRefusalKey(courseReadOnly, turnCalls.isEnabled(), true) == null
				&& aiConsent() == AiConsent.REFUSED;
		flc.contextPut("aiConsentBox", Boolean.valueOf(consentBox));
		flc.contextPut("aiConsentOff", Boolean.valueOf(consentBox && isAiConsentOff(
				aiUserPreferenceService.get(guiPrefs, AiFeature.CommTrainer), aiConsentForRun)));
		// the data notice: the conversation of a participant is stored as a run
		boolean stored = current == null ? countAttempts : current.getRunTarget() != null;
		flc.contextPut("evaluationStored", Boolean.valueOf(stored));
		updateAccessNotice(current, stored);
		flc.contextPut("hasRuns", Boolean.valueOf(runListCtrl != null && runListCtrl.getNumOfRuns() > 0));
		flc.contextPut("evaluationStoreFailed", Boolean.valueOf(current != null && current.isRunStoreFailed()));
		// the open or closed briefing that the Learner chose holds per conversation
		flc.contextPut("briefingKey", current == null ? "start" : current.getId());
		updateMedium(view);
		updateReply(view);
		updateResume(current, snapshot, view);
		updateActions(view);
		updateCriteriaCharts(view.getCriteriaCharts());
		boolean voice = isVoiceFor(shown);
		updateEndHold(current, snapshot, voice);
		flc.contextPut("voiceAvailable", Boolean.valueOf(voice));
		flc.contextPut("mediumKey", voice ? "channel.voice" : view.getMediumKey());
		if (voice) {
			updateVoiceReply(current, snapshot, view);
		}
		updateReplay(current, view, voice);
		updateSpeech(current, view, voice);
		// the legend of the slider: a list before the start, the context help in the footer of the conversation
		levelEl.setHelpText(view.isBriefing() ? null : levelHelp());
		flc.contextPut("focusInput", Boolean.valueOf(focusInput));
		boolean endView = view.isEnded() && !endHold;
		if (isEndViewChange(viewShown, endViewShown, endView)) {
			evaluationFocus++;
		}
		endViewShown = endView;
		viewShown = true;
		flc.contextPut("evaluationFocus", Integer.toString(evaluationFocus));
		keepSendClean();
		flc.contextPut("focusTranscript", Boolean.FALSE);
		flc.contextPut("levelIndex", Integer.valueOf((int) Math.round(levelEl.getValue())));
		if (updateControl != null) {
			// poll only while a model call runs: the Learner action that starts
			// it makes the poll visible in the same render. With a connected
			// WebSocket the push shows the result, the poll is a safety net.
			updateControl.setVisible(view.isWaiting() || view.isEvaluating());
			updateControl.setRefreshIntervall(pollInterval(windowBackOffice != null && windowBackOffice.isWebSocketConnected()));
		}
	}

	/**
	 * @param viewShown true if this controller rendered a view before
	 * @param endViewShown true if the previous view was the end view
	 * @param endView true if this view is the end view: an ended
	 *        conversation, not waiting for the last reply
	 * @return true if this view changes into the end view, by any end: the
	 *         heading of the evaluation takes the focus. Not on the first
	 *         view of an ended conversation (a new entry).
	 */
	static boolean isEndViewChange(boolean viewShown, boolean endViewShown, boolean endView) {
		return viewShown && endView && !endViewShown;
	}

	/**
	 * Starts and ends the wait of the end view while the last reply is
	 * spoken. The wait starts only in this view, when it shows the end of a
	 * turn that it saw running; it ends with the report of the script
	 * ({@link #doEndHoldDone()}), when the conversation is not ended any more
	 * (new start) or after {@link #END_HOLD_MAX_MS} at the next view.
	 */
	private void updateEndHold(ConversationRuntime current, CommTrainerSession.Snapshot snapshot, boolean voice) {
		CommTrainerPhase phase = snapshot == null ? null : snapshot.phase();
		long now = System.currentTimeMillis();
		if (isEndHoldStart(shownPhase, snapshot, voice && current != null && current.isAudioOn())) {
			endHold = true;
			endHoldSince = now;
		} else if (endHold && (!isEndPhase(phase) || now - endHoldSince > END_HOLD_MAX_MS)) {
			endHold = false;
		}
		shownPhase = phase;
		flc.contextPut("endHold", Boolean.valueOf(endHold));
		flc.contextPut("endHoldMs", Long.toString(END_HOLD_MAX_MS));
	}

	/**
	 * @param previous The phase of the previous view of this controller
	 * @param snapshot The state of the conversation now, can be <code>null</code>
	 * @param audioOn true if the conversation speaks its replies
	 * @return true if the view waits with the end for the audio of the last
	 *         reply: this view saw the turn running, the turn ended the
	 *         conversation with a visible reply (goal or last turn) and the
	 *         reply is spoken. Never after an abort (the reply is hidden) or
	 *         an end by the Learner (no new reply).
	 */
	static boolean isEndHoldStart(CommTrainerPhase previous, CommTrainerSession.Snapshot snapshot, boolean audioOn) {
		if (!audioOn || previous != CommTrainerPhase.WAITING || snapshot == null || !isEndPhase(snapshot.phase())) {
			return false;
		}
		CommTrainerEndReason reason = snapshot.endReason();
		return (reason == CommTrainerEndReason.GOAL || reason == CommTrainerEndReason.MAX_TURNS)
				&& newestReply(snapshot.turns()) != null;
	}

	private static boolean isEndPhase(CommTrainerPhase phase) {
		return phase == CommTrainerPhase.EVALUATING || phase == CommTrainerPhase.DONE;
	}

	/**
	 * @param snapshot The state of the conversation, can be <code>null</code>
	 * @return false after an abort of the Facilitator: the reply of the last
	 *         turn is hidden, no reply is spoken any more
	 */
	static boolean isReplyAudioAllowed(CommTrainerSession.Snapshot snapshot) {
		return snapshot != null && snapshot.endReason() != CommTrainerEndReason.ABORT;
	}

	/**
	 * @param turns The turns of the conversation
	 * @param turnNumber The number of a turn
	 * @return true if the conversation shows a reply of the Simulated person
	 *         with this number: only such a reply is synthesised and stored
	 */
	static boolean isVisibleReply(List<CommTrainerTurn> turns, int turnNumber) {
		for (CommTrainerTurn turn : turns) {
			if (turn.number() == turnNumber && turn.speaker() == CommTrainerSpeaker.SIMULATED_PERSON) {
				return StringHelper.containsNonWhitespace(turn.text());
			}
		}
		return false;
	}

	/**
	 * The switch "Audio" in the footer while the conversation runs, and the
	 * input area: with audio on the button group "Text" or "Speech", in
	 * "Speech" the record controls instead of the text field and the send
	 * button.
	 *
	 * @param voice true if the speech features are available for the scenario
	 */
	private void updateSpeech(ConversationRuntime current, CommTrainerChatView view, boolean voice) {
		boolean audioOn = voice && current != null && current.isAudioOn();
		audioEl.toggle(audioOn);
		audioEl.setVisible(voice && current != null && !view.isEnded());
		boolean voiceInput = audioOn && view.isConversation();
		boolean voiceMode = voiceInput && !textMode;
		inputModeEl.setVisible(voiceInput);
		inputModeEl.select(textMode ? INPUT_MODE_TEXT : INPUT_MODE_VOICE, true);
		inputEl.setVisible(inputEl.isVisible() && !voiceMode);
		sendButton.setVisible(sendButton.isVisible() && !voiceMode);
		flc.contextPut("audioOn", Boolean.valueOf(audioOn));
		flc.contextPut("voiceMode", Boolean.valueOf(voiceMode));
	}

	/**
	 * The replay and the downloads of the end view. The replay and the audio
	 * download only when a spoken Learner turn counts and its recording is in
	 * the audio store; the template then marks each turn of the transcript
	 * with the index of its part in the playlist.
	 */
	private void updateReplay(ConversationRuntime current, CommTrainerChatView view, boolean voice) {
		ConversationAudioPlaylist playlist = voice && view.isEnded() && !endHold && current != null
				? audioPlaylist(current) : ConversationAudioPlaylist.empty();
		boolean replay = playlist.hasSpokenTurn();
		flc.contextPut("replayAvailable", Boolean.valueOf(replay));
		flc.contextPut("audioPlaylist", playlist);
		if (replay) {
			flc.contextPut("audioFileName", downloadName(current) + ".wav");
		}
		downloadLink.setVisible(view.isDone());
		downloadMenu.setVisible(view.isDone() && replay);
	}

	/**
	 * @return The playlist of the audio of the conversation: the parts of
	 *         the turns that count
	 */
	private static ConversationAudioPlaylist audioPlaylist(ConversationRuntime current) {
		return ConversationAudioPlaylist.of(current.getAudio().parts(), current.getTurns());
	}

	/**
	 * Sets the labels of the buttons and of the text field, the size and the
	 * length check of the text field and the e-mail fields for the medium of
	 * the shown scenario. A new start can show a scenario in another medium,
	 * thus the form follows each view; it changes only when the medium
	 * changes.
	 */
	private void updateMedium(CommTrainerChatView view) {
		CommTrainerMedium medium = view.isEmail() ? CommTrainerMedium.EMAIL : CommTrainerMedium.CHAT;
		Limits limits = trainerModule.getLimits(medium);
		int lengthCheck = textLengthCheck(limits);
		if (medium == formMedium && lengthCheck == formLengthCheck) {
			return;
		}
		formMedium = medium;
		formLengthCheck = lengthCheck;
		inputEl.setLabel(view.textKey("input"), null);
		inputEl.setRows(inputRows(limits));
		inputEl.setNotLongerThanCheck(lengthCheck, "text.element.error.notlongerthan");
		sendButton.setI18nKey(view.textKey("send"), null);
		startLink.setI18nKey(view.textKey("start"));
		endLink.setI18nKey(view.textKey("end"));
	}

	/**
	 * The notice on storage and access, the second paragraph of the AI
	 * info box at the top: what the coaches will see of this conversation. A started conversation shows the access of
	 * its target, read at the start; the run is stored with the same value
	 * ({@link CommTrainerRunTarget#coachAccess()}). Before the start the
	 * notice shows the access that the course element sets now
	 * ({@link CommTrainerScoring#coachAccess}). Nothing for the preview: it
	 * stores no run.
	 */
	private void updateAccessNotice(ConversationRuntime current, boolean stored) {
		if (!stored) {
			flc.contextPut("accessNoticeKey", null);
			return;
		}
		CommTrainerCoachAccess access = noticeAccess(current, runContext.config());
		// the e-mail variant follows in the template (CommTrainerChatView.textKey)
		flc.contextPut("accessNoticeKey", "access.notice." + access.name());
		// one box for both notices: the access shows only in the hook of the paragraph
		flc.contextPut("accessNoticeSel", "o_sel_commtrainer_access_" + access.name().toLowerCase(Locale.ROOT));
	}

	/**
	 * @param current The conversation, <code>null</code> before the start
	 * @param config The configuration of the course element
	 * @return The access of the coaches that the notice shows: the one of the
	 *         run target of a started conversation, else the one of the
	 *         configuration
	 */
	static CommTrainerCoachAccess noticeAccess(ConversationRuntime current, ModuleConfiguration config) {
		CommTrainerRunTarget target = current == null ? null : current.getRunTarget();
		return target == null ? CommTrainerScoring.coachAccess(config) : target.coachAccess();
	}

	/**
	 * The buttons that start a model call: none in a read-only course, no
	 * retry at the retry limit.
	 */
	private void updateActions(CommTrainerChatView view) {
		boolean allowed = !courseReadOnly;
		startLink.setVisible(allowed && attemptsExhausted == null);
		// the run of the ended conversation can be made available to the coaches
		CommTrainerRun run = endRun(session, view);
		shareLink.setVisible(allowed && run != null && run.getCoachAccess() != CommTrainerCoachAccess.CONVERSATION);
		inputEl.setVisible(allowed);
		sendButton.setVisible(allowed);
		endLink.setVisible(allowed);
		retryLink.setVisible(allowed && view.isRetryAvailable());
		evaluationRetryLink.setVisible(allowed && view.isRetryAvailable());
		if (!allowed) {
			replyLink.setVisible(false);
		}
	}

	/**
	 * The button of the next e-mail: "Reply" below the newest received
	 * e-mail, "New e-mail" if the Learner writes the first e-mail. Visible
	 * only while the Learner can write ({@link CommTrainerChatView#isReplyAvailable()}).
	 */
	private void updateReply(CommTrainerChatView view) {
		boolean available = view.isReplyAvailable();
		replyLink.setVisible(available);
		if (available) {
			boolean reply = view.getLastReceivedIndex() >= 0;
			replyLink.setI18nKey(reply ? "email.reply" : "email.new");
			replyLink.setIconLeftCSS(reply ? "o_icon o_icon-fw o_icon_reply" : "o_icon o_icon-fw o_icon_mail");
		}
	}

	/**
	 * @param limits The limits of the medium
	 * @return The rows of the text field: a larger field for the e-mail
	 */
	static int inputRows(Limits limits) {
		return limits.isSubject() ? EMAIL_INPUT_ROWS : CHAT_INPUT_ROWS;
	}

	/**
	 * The length check of the chat text field counts the text as the browser
	 * sends it, a line break as two characters; the validator then counts the
	 * cleaned text. The e-mail has no such check: the validator counts the
	 * cleaned body without the quote and names the limit in its error.
	 *
	 * @param limits The limits of the medium
	 * @return The maximum length of the text field, -1 for no check
	 */
	static int textLengthCheck(Limits limits) {
		return limits.isEmail() ? -1 : limits.maxTextLength();
	}

	/**
	 * @param name The name, can be empty
	 * @param address The e-mail address, can be empty
	 * @return The plain text "name &lt;address&gt;", the name alone without an
	 *         address, the address alone without a name
	 */
	static String nameWithAddress(String name, String address) {
		boolean hasName = StringHelper.containsNonWhitespace(name);
		boolean hasAddress = StringHelper.containsNonWhitespace(address);
		if (hasName && hasAddress) {
			return name.trim() + " <" + address.trim() + ">";
		}
		if (hasAddress) {
			return address.trim();
		}
		return hasName ? name.trim() : "";
	}
	/**
	 * One series: the assessment of the Facilitator, in the first series
	 * colour of the evaluation form reports. A criterion without a level adds
	 * no point: its axis stays without a point, as the rubric overview does
	 * with a missing answer. The names are escaped as the rubric overview
	 * does; the renderer removes tags, decodes the entities and escapes the
	 * JavaScript string, the chart sets them as text.
	 * <p>
	 * A second series for the self-assessment of the Learner takes the second
	 * series colour on the same axes.
	 */
	private void updateCriteriaCharts(List<CriteriaChart> charts) {
		for (int i = 0; i < Math.max(charts.size(), criteriaChartEls.size()); i++) {
			if (i >= criteriaChartEls.size()) {
				RadarChartElement chartEl = new RadarChartElement("criteriaChart_" + i);
				chartEl.setShowLegend(false);
				flc.add(chartEl.getName(), chartEl);
				criteriaChartEls.add(chartEl);
			}
			RadarChartElement chartEl = criteriaChartEls.get(i);
			if (i >= charts.size()) {
				chartEl.setVisible(false);
				continue;
			}
			CriteriaChart chart = charts.get(i);
			chartEl.setLevels(chart.getLevels());
			chartEl.setMaxValue(chart.getMaxValue());
			chartEl.setFormat(chart.isPercent() ? Format.percent : Format.integer);
			chartEl.setAxis(chartAxes(chart));
			chartEl.setSeries(List.of(chartSeries(chart, translate("evaluation.chart.series.facilitator"), seriesColor(0))));
			chartEl.setVisible(true);
		}
	}

	/**
	 * @param chart The data of the chart
	 * @return The escaped axes, see {@link #chartAxis(String)}
	 */
	static List<String> chartAxes(CriteriaChart chart) {
		List<String> axes = new ArrayList<>(chart.points().size());
		for (ChartPoint point : chart.points()) {
			axes.add(chartAxis(point.axis()));
		}
		return axes;
	}

	/**
	 * @param chart The data of the chart
	 * @param name The name of the series, not escaped
	 * @param color The colour of the series, <code>null</code> for the default
	 * @return The series of the assessment of the Facilitator: one point per
	 *         criterion with a level, shared by the run view and the print view
	 */
	static RadarSeries chartSeries(CriteriaChart chart, String name, String color) {
		RadarSeries assessment = new RadarSeries(StringHelper.escapeHtml(name), color);
		for (ChartPoint point : chart.points()) {
			if (point.value() != null) {
				assessment.addPoint(chartAxis(point.axis()), point.value().doubleValue());
			}
		}
		return assessment;
	}

	/**
	 * @return The solid fill of the series hue of the evaluation form reports
	 *         (<code>ReportHelper</code>), <code>null</code> for the default
	 *         colours of the chart if the palette has no such hue
	 */
	private String seriesColor(int index) {
		return seriesColor(colorService, index);
	}

	static String seriesColor(ColorService colorService, int index) {
		Palette palette = colorService.getPalette();
		List<String> hues = ReportHelper.getSeriesHues();
		String hue = hues.get(index % hues.size());
		if (palette == null || !palette.getHues().contains(hue)) {
			return null;
		}
		return palette.bg(new Swatch(hue, Swatch.SOLID));
	}

	/**
	 * Marks the newest reply of the Simulated person for the audio player.
	 * The template shows the player in the row with this index.
	 */
	private void updateVoiceReply(ConversationRuntime current, CommTrainerSession.Snapshot snapshot, CommTrainerChatView view) {
		int replyIndex = -1;
		String replyKey = "";
		if (current != null && !isReplyAudioAllowed(snapshot)) {
			// an abort: no player, the cached audio of the previous reply is dropped
			voiceState.clearAudio();
		} else if (current != null && snapshot != null) {
			CommTrainerTurn reply = CommTrainerVoiceState.lastSimulatedPersonTurn(snapshot.turns());
			List<CommTrainerChatView.TurnRow> rows = view.getTurns();
			for (int i = rows.size(); i-- > 0; ) {
				if (CommTrainerChatView.TYPE_PERSON.equals(rows.get(i).type())) {
					replyIndex = i;
					break;
				}
			}
			if (reply != null && replyIndex >= 0) {
				replyKey = CommTrainerVoiceState.replyKey(current.getId(), reply.number());
			} else {
				replyIndex = -1;
			}
		}
		flc.contextPut("voiceReplyIndex", Integer.valueOf(replyIndex));
		flc.contextPut("voiceReplyKey", replyKey);
		// a failed synthesis: the reply shows the note instead of the button, also after a reload
		flc.contextPut("voiceReplyFailed", Boolean.valueOf(!replyKey.isEmpty() && voiceState.isFailed(replyKey)));
	}

	/**
	 * The check of the mapper before it reads the body of an upload.
	 */
	private UploadResult doVoiceCheck() {
		ConversationRuntime current = session;
		if (actionRefusalKey() != null) {
			return UploadResult.error(HttpServletResponse.SC_FORBIDDEN, "voice.error.busy");
		}
		if (!active || current == null) {
			return UploadResult.error(HttpServletResponse.SC_CONFLICT, "voice.error.busy");
		}
		if (!isVoiceAllowed(scenarioOf(current))) {
			return UploadResult.error(HttpServletResponse.SC_CONFLICT, ERROR_VOICE_MEDIUM);
		}
		return uploadRefusal(current.checkTranscription(System.currentTimeMillis()));
	}

	/**
	 * The voice budget belongs to the conversation, not to this view: a
	 * re-entry or a second window gets no new budget (security check I-1).
	 * With audio off the conversation accepts no recording.
	 */
	static UploadResult uploadRefusal(VoiceCheck check) {
		return switch (check) {
			case ACCEPTED -> null;
			case TOO_SOON -> UploadResult.error(SC_TOO_MANY_REQUESTS, "voice.error.too.soon");
			case BUDGET_EXHAUSTED -> UploadResult.error(SC_TOO_MANY_REQUESTS, "voice.error.budget");
			case AUDIO_OFF -> UploadResult.error(HttpServletResponse.SC_CONFLICT, ERROR_AUDIO_OFF);
			default -> UploadResult.error(HttpServletResponse.SC_CONFLICT, "voice.error.busy");
		};
	}

	/**
	 * Transcribes a recorded Learner turn and runs it as a normal Learner
	 * turn. Runs on the servlet thread of the upload, outside the lock of
	 * the window. Never logs the transcript.
	 */
	private UploadResult doVoiceUpload(byte[] audio, String contentType, boolean automatic) {
		ConversationRuntime current = session;
		if (actionRefusalKey() != null) {
			return UploadResult.error(HttpServletResponse.SC_FORBIDDEN, "voice.error.busy");
		}
		if (!active || current == null) {
			return UploadResult.error(HttpServletResponse.SC_CONFLICT, "voice.error.busy");
		}
		if (!isVoiceAllowed(scenarioOf(current))) {
			return UploadResult.error(HttpServletResponse.SC_CONFLICT, ERROR_VOICE_MEDIUM);
		}
		UploadResult refusal = uploadRefusal(current.beginTranscription(System.currentTimeMillis()));
		if (refusal != null) {
			return refusal;
		}
		try {
			String transcript;
			try {
				transcript = voice.transcribe(audio, contentType, scenarioOf(current), usageContext(current));
			} catch (ConversationAiException e) {
				// no free permit of the provider in time: no call was made
				return UploadResult.error(HttpServletResponse.SC_SERVICE_UNAVAILABLE,
						e.isBusy() ? CommTrainerErrors.BUSY : "voice.error.transcription");
			} catch (CommTrainerVoice.TooLongException e) {
				// more audio than the recording limit of the browser
				return UploadResult.error(HttpServletResponse.SC_UNPROCESSABLE_CONTENT, "voice.error.too.long");
			} catch (AiSpeechException e) {
				// the service has logged the call name and the status
				return UploadResult.error(HttpServletResponse.SC_BAD_GATEWAY, "voice.error.transcription");
			}
			transcript = AiReplyCleaner.noDashes(AiReplyCleaner.swissSpelling(transcript));
			Optional<String> error = CommTrainerInputValidator.validateText(trainerModule.getLimits(CommTrainerMedium.CHAT), transcript);
			if (error.isPresent()) {
				String key = CommTrainerInputValidator.ERROR_EMPTY.equals(error.get()) ? "voice.error.empty" : error.get();
				return UploadResult.error(HttpServletResponse.SC_UNPROCESSABLE_CONTENT, key);
			}
			// the Learner may have restarted, typed a turn or left meanwhile
			if (!active || session != current) {
				return UploadResult.error(HttpServletResponse.SC_CONFLICT, "voice.error.busy");
			}
			current.setChangeListener(changeListener);
			// the server knows that this turn is spoken; the automatic flag of the browser is a hint only.
			// The recording stays in the audio store of the conversation for the replay.
			if (!current.addSpokenLearnerTurn(transcript, automatic, audio, contentType)) {
				return UploadResult.error(HttpServletResponse.SC_CONFLICT, "voice.error.busy");
			}
			turnRunner.submitTurn(current, turnCalls, usageContext(current));
			// shows the Learner turn and the waiting row: WebSocket push, else the poll
			onSessionChanged();
			return UploadResult.ok();
		} finally {
			current.endTranscription();
		}
	}

	/**
	 * Synthesises the newest reply of the Simulated person once and keeps the
	 * audio for that reply only. Older turns and other sessions get nothing.
	 * The conversation allows one synthesis per reply: a new view of the
	 * conversation (a reload, a second window) gets no audio for a reply
	 * that was synthesised before (security check I-1).
	 */
	private AiSpeechAudio doVoiceReply(String sessionId, int turnNumber) {
		ConversationRuntime current = session;
		if (!active || current == null || !isVoiceAllowed(scenarioOf(current)) || !current.isAudioOn()
				|| actionRefusalKey() != null || !isReplyAudioAllowed(current.snapshot())) {
			return null;
		}
		String text = CommTrainerVoiceState.currentReplyText(current.getId(), current.getTurns(), sessionId, turnNumber);
		if (text == null) {
			return null;
		}
		return voiceState.replyAudio(CommTrainerVoiceState.replyKey(sessionId, turnNumber),
				replySynthesiser(current, turnNumber, text));
	}

	/**
	 * Starts the synthesis of the newest reply as soon as it is stored, before
	 * the browser asks for it: only with the voice mode, only when the
	 * conversation uses voice (the last Learner turn was spoken or a reply was
	 * synthesised before, see {@link ConversationRuntime#isVoiceUsed()}) and
	 * only when the reply is the newest turn of the Learner and the Simulated
	 * person. The synthesis runs on a virtual thread of the engine; the
	 * request of the browser joins it, the budget counts it once. Runs on the
	 * thread of the change listener, outside the window lock.
	 */
	private void startEarlySynthesis() {
		ConversationRuntime current = session;
		if (!active || !voiceAvailable || current == null || !isVoiceAllowed(scenarioOf(current))
				|| actionRefusalKey() != null || !current.isVoiceUsed()
				|| !isReplyAudioAllowed(current.snapshot())) {
			return;
		}
		CommTrainerTurn reply = newestReply(current.getTurns());
		if (reply != null) {
			voiceState.startReplyAudio(CommTrainerVoiceState.replyKey(current.getId(), reply.number()),
					replySynthesiser(current, reply.number(), reply.text()), voice::execute);
		}
	}

	/**
	 * @param turns The turns of the conversation
	 * @return The newest reply of the Simulated person if no Learner turn
	 *         follows it, else <code>null</code>: the Learner waits for the
	 *         next reply, the older one is not synthesised any more
	 */
	static CommTrainerTurn newestReply(List<CommTrainerTurn> turns) {
		for (int i = turns.size(); i-- > 0; ) {
			CommTrainerTurn turn = turns.get(i);
			if (turn.speaker() == CommTrainerSpeaker.LEARNER) {
				return null;
			}
			if (turn.speaker() == CommTrainerSpeaker.SIMULATED_PERSON) {
				return StringHelper.containsNonWhitespace(turn.text()) ? turn : null;
			}
		}
		return null;
	}

	/**
	 * The synthesis of one reply: the conversation counts it (once per reply,
	 * at most {@link CommTrainerSession#MAX_SYNTHESES}), the audio
	 * goes to the audio store of the conversation for the replay. Only a reply
	 * that the conversation shows: a reply that an abort hid is never stored
	 * as a turn, thus never synthesised, served or stored.
	 */
	private Supplier<AiSpeechAudio> replySynthesiser(ConversationRuntime current, int turnNumber, String text) {
		AiUsageContext ctx = usageContext(current);
		CommTrainerScenario s = scenarioOf(current);
		return () -> {
			if (!isVisibleReply(current.getTurns(), turnNumber) || !isReplyAudioAllowed(current.snapshot())
					|| !current.beginSynthesis(turnNumber)) {
				return null;
			}
			AiSpeechAudio audio = synthesiseReply(text, s, ctx);
			if (audio != null && audio.data() != null) {
				current.getAudio().put(turnNumber, CommTrainerSpeaker.SIMULATED_PERSON, audio.data(), audio.contentType());
			}
			return audio;
		};
	}

	/**
	 * The audio of the ended conversation for the voice mapper, on a servlet
	 * thread: only for the owner of this view (the mapper checks it), only at
	 * the end, never for an e-mail scenario and only with a spoken Learner
	 * turn that counts.
	 */
	private ConversationAudio doConversationAudio() {
		ConversationRuntime current = session;
		if (!active || current == null || !isVoiceAllowed(scenarioOf(current))) {
			return null;
		}
		CommTrainerPhase phase = current.getPhase();
		if (phase != CommTrainerPhase.EVALUATING && phase != CommTrainerPhase.DONE) {
			return null;
		}
		ConversationAudioPlaylist playlist = audioPlaylist(current);
		if (!playlist.hasSpokenTurn()) {
			return null;
		}
		return new ConversationAudio(playlist, current.getAudio(), learnerDisplayName,
				CommTrainerChatView.simulatedPersonName(scenarioOf(current)));
	}

	/**
	 * The PDF of the ended conversation, as the evaluation form exports its
	 * PDF (<code>FormParticipationListController</code>). Without the PDF
	 * service the print view opens in the window of the popup link and the
	 * browser prints it, as the member list does
	 * (<code>MembersListDisplayRunController</code>).
	 */
	private void doDownload(UserRequest ureq) {
		ConversationRuntime current = session;
		if (current == null || current.getPhase() != CommTrainerPhase.DONE) {
			updateView(true);
			return;
		}
		if (pdfModule.isEnabled()) {
			ControllerCreator creator = printCreator(current, false);
			MediaResource resource = pdfService.convert(downloadName(current), getIdentity(), creator, getWindowControl(),
					PdfOutputOptions.defaultOptions());
			Command downloadCmd = CommandFactory.createDownloadMediaResource(ureq, resource);
			getWindowControl().getWindowBackOffice().sendCommandTo(downloadCmd);
		} else {
			ControllerCreator layoutCtrlr = BaseFullWebappPopupLayoutFactory.createPrintPopupLayout(printCreator(current, true));
			openInNewBrowserWindow(ureq, layoutCtrlr, true);
		}
	}

	/**
	 * @param current The ended conversation
	 * @param printDialog true to open the print dialog of the browser
	 * @return The print view of the conversation: the same view model as
	 *         this view, rendered when the PDF service or the popup asks
	 */
	private ControllerCreator printCreator(ConversationRuntime current, boolean printDialog) {
		CommTrainerScenario shown = scenarioOf(current);
		return (lureq, lwControl) -> {
			CommTrainerSession.Snapshot snapshot = current.snapshot();
			CommTrainerChatView view = CommTrainerChatView.of(shown, snapshot, getTranslator(), learnerDisplayName,
				scenarioTranslator(shown));
			String mediumKey = isVoiceFor(shown) ? "channel.voice" : view.getMediumKey();
			CommTrainerScoreView score = CommTrainerScoreView.ofEvaluation(runContext.config(),
					shown.criteria(), snapshot.evaluation(), getTranslator());
			return new CommTrainerPrintController(lureq, lwControl, getIdentity(), view, mediumKey,
					runContext.subIdent(), runContext.longTitle(), courseEntry, conversationStart(snapshot), score,
					seriesColor(0), printDialog, true, null);
		};
	}

	/**
	 * @return The time of the first turn of the conversation, <code>null</code>
	 *         if it is not known
	 */
	private static Date conversationStart(CommTrainerSession.Snapshot snapshot) {
		if (snapshot == null || snapshot.turns().isEmpty() || snapshot.turns().get(0).time() == null) {
			return null;
		}
		return Date.from(snapshot.turns().get(0).time());
	}

	/**
	 * @return The name of the downloads of the conversation, without extension
	 */
	private String downloadName(ConversationRuntime current) {
		Date start = conversationStart(current.snapshot());
		return downloadName(runContext.shortTitle(), runContext.longTitle(), learnerDisplayName,
				start == null ? new Date() : start);
	}

	/**
	 * The name of a download, as the other course elements name theirs: the
	 * title of the course element, the name of the user and the time stamp,
	 * each made safe for a file system.
	 *
	 * @param shortTitle The short title of the course element
	 * @param longTitle The title if the short title is empty
	 * @param userName The display name of the user
	 * @param date The start of the conversation
	 * @return The name without extension: letters, digits and underscores only
	 */
	static String downloadName(String shortTitle, String longTitle, String userName, Date date) {
		String title = StringHelper.containsNonWhitespace(shortTitle) ? shortTitle : longTitle;
		StringBuilder sb = new StringBuilder(64);
		sb.append(StringHelper.transformDisplayNameToFileSystemName(title));
		if (StringHelper.containsNonWhitespace(userName)) {
			sb.append('_').append(StringHelper.transformDisplayNameToFileSystemName(userName));
		}
		sb.append('_').append(StringHelper.transformDisplayNameToFileSystemName(Formatter.formatDatetimeFilesystemSave(date)));
		return sb.toString();
	}

	/**
	 * Speaks the reply with the voice and the mood of the Simulated person of
	 * the scenario, or with the default voice of text to speech if the
	 * scenario names none.
	 */
	private AiSpeechAudio synthesiseReply(String text, CommTrainerScenario scenario, AiUsageContext ctx) {
		return voice.synthesize(text, scenario == null ? null : scenario.simulatedPerson(), ctx);
	}

	/**
	 * The scenario of one conversation.
	 */
	private record RunningScenario(ConversationRuntime conversation, CommTrainerScenario scenario) {
		//
	}

	/**
	 * The errors of a Learner turn, each for its field.
	 *
	 * @param subjectError The i18n key of the error of the subject field,
	 *        <code>null</code> if the subject is valid or the medium has none
	 * @param textError The i18n key of the error of the text field,
	 *        <code>null</code> if the text is valid
	 */
	record InputErrors(String subjectError, String textError) {

		boolean isValid() {
			return subjectError == null && textError == null;
		}
	}

	/**
	 * The bridge from the voice mapper to this controller.
	 */
	private class VoiceHandler implements CommTrainerVoiceMapper.Handler {

		@Override
		public UploadResult checkUpload() {
			return doVoiceCheck();
		}

		@Override
		public UploadResult upload(byte[] audio, String contentType, boolean automatic) {
			return doVoiceUpload(audio, contentType, automatic);
		}

		@Override
		public AiSpeechAudio replyAudio(String sessionId, int turnNumber) {
			return doVoiceReply(sessionId, turnNumber);
		}

		@Override
		public ConversationAudio conversationAudio() {
			return doConversationAudio();
		}

		@Override
		public String translate(String key) {
			// a length error of a transcript names the limit of the chat
			return CommTrainerRunController.this.translate(key, Integer.toString(trainerModule.getMaxCharsChat()));
		}
	}
}
