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

import java.util.Date;
import java.util.List;

import jakarta.servlet.http.HttpServletResponse;

import org.olat.core.commons.fullWebApp.popup.BaseFullWebappPopupLayoutFactory;
import org.olat.core.commons.services.ai.speech.AiSpeechAudio;
import org.olat.core.commons.services.color.ColorService;
import org.olat.core.commons.services.pdf.PdfModule;
import org.olat.core.commons.services.pdf.PdfOutputOptions;
import org.olat.core.commons.services.pdf.PdfService;
import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.Component;
import org.olat.core.gui.components.chart.RadarChartComponent;
import org.olat.core.gui.components.chart.RadarChartComponent.Format;
import org.olat.core.gui.components.htmlheader.jscss.JSAndCSSComponent;
import org.olat.core.gui.components.link.Link;
import org.olat.core.gui.components.link.LinkFactory;
import org.olat.core.gui.components.link.LinkPopupSettings;
import org.olat.core.gui.components.velocity.VelocityContainer;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.control.controller.BasicController;
import org.olat.core.gui.control.creator.ControllerCreator;
import org.olat.core.gui.control.winmgr.Command;
import org.olat.core.gui.control.winmgr.CommandFactory;
import org.olat.core.gui.media.MediaResource;
import org.olat.core.gui.translator.Translator;
import org.olat.core.id.Identity;
import org.olat.core.util.StringHelper;
import org.olat.modules.commtrainer.CommTrainerCoachRights;
import org.olat.modules.commtrainer.CommTrainerRunContext;
import org.olat.modules.commtrainer.CommTrainerRunService;
import org.olat.modules.commtrainer.manager.CommTrainerScoring;
import org.olat.modules.commtrainer.manager.ConversationAudioPlaylist;
import org.olat.modules.commtrainer.manager.ConversationAudioStore;
import org.olat.modules.commtrainer.model.CommTrainerCoachAccess;
import org.olat.modules.commtrainer.model.CommTrainerErrors;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation;
import org.olat.modules.commtrainer.model.CommTrainerPhase;
import org.olat.modules.commtrainer.model.CommTrainerRun;
import org.olat.modules.commtrainer.model.CommTrainerRunState;
import org.olat.modules.commtrainer.model.CommTrainerRunTurn;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerSession;
import org.olat.modules.commtrainer.model.CommTrainerTurn;
import org.olat.modules.commtrainer.ui.CommTrainerChatView.CriteriaChart;
import org.olat.modules.commtrainer.ui.CommTrainerVoiceMapper.ConversationAudio;
import org.olat.modules.commtrainer.ui.CommTrainerVoiceMapper.UploadResult;
import org.olat.repository.RepositoryEntry;
import org.olat.user.PortraitSize;
import org.olat.user.UserManager;
import org.olat.user.UserPortraitComponent;
import org.olat.user.UserPortraitFactory;
import org.olat.user.UserPortraitService;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The detail of a stored run, read-only, in a modal dialog: for the Learner
 * and for a coach, the same way the Learner saw it at the end. The view
 * model comes from the run only: the copy of the played scenario, the stored
 * turns and the stored evaluation
 * ({@link #snapshot(CommTrainerRun, CommTrainerScenario, CommTrainerEvaluation, List)}).
 * A later change of the scenario or of the form changes nothing here.
 * <ul>
 * <li>The conversation, turn by turn, with the replay of the recordings of
 * the Learner and of the generated voice: for the Learner, and for a coach
 * only with the access {@link CommTrainerCoachAccess#CONVERSATION}. The
 * audio comes through a mapper of the viewer that checks the access on
 * every request and serves only the parts of the playlist of the run.</li>
 * <li>The evaluation with the score, the chart, the criteria and the fixed
 * blocks; for a run without evaluation the reason.</li>
 * <li>For a coach with the score on: the correction of the points. After
 * the save the score block shows the corrected points.</li>
 * <li>The print or PDF of the run as the end view offers it
 * ({@link CommTrainerPrintController}), with the same parts as this
 * view: without the conversation part only the evaluation.</li>
 * </ul>
 * Without the conversation part the view gets no turn at all: the transcript
 * is not hidden, it is not loaded.
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerStoredRunController extends BasicController {

	private Link printLink;
	private VelocityContainer mainVC;
	private CommTrainerCorrectionController correctionCtrl;

	/** The host of the run: the course element in the course */
	private final CommTrainerRunContext runContext;
	private CommTrainerRun run;
	private CommTrainerScenario scenario;
	private CommTrainerChatView view;
	private String reason;
	private boolean conversationPart;
	private String learnerName;

	@Autowired
	private PdfModule pdfModule;
	@Autowired
	private PdfService pdfService;
	@Autowired
	private UserManager userManager;
	@Autowired
	private ColorService colorService;
	@Autowired
	private CommTrainerRunService runService;
	@Autowired
	private UserPortraitService userPortraitService;

	/**
	 * @param run The run, checked by the caller for the evaluation part
	 * @param runContext The host of the run, its configuration sets the score
	 * @param coachRights The rights of a coach, in a course the rights of the
	 *        assessment tool, <code>null</code> for the Learner
	 * @param correction true to offer the correction of the points to a coach
	 */
	public CommTrainerStoredRunController(UserRequest ureq, WindowControl wControl, CommTrainerRun run,
			CommTrainerRunContext runContext, CommTrainerCoachRights coachRights, boolean correction) {
		super(ureq, wControl);
		this.run = run;
		this.runContext = runContext;

		mainVC = createVelocityContainer("comm_trainer_stored_run");
		// every chapter open, no toggle, as the print: the dialog has no script for the toggles
		mainVC.contextPut("print", Boolean.TRUE);
		mainVC.contextPut("storedRun", Boolean.TRUE);
		mainVC.contextPut("briefingKey", "stored");

		boolean evaluationPart = runService.canView(getIdentity(), run, CommTrainerCoachAccess.EVALUATION, coachRights);
		scenario = evaluationPart ? runService.getScenario(run) : null;
		if (!evaluationPart || scenario == null) {
			mainVC.contextPut("missing", Boolean.TRUE);
			putInitialPanel(mainVC);
			return;
		}
		conversationPart = runService.canView(getIdentity(), run, CommTrainerCoachAccess.CONVERSATION, coachRights);
		boolean ownRun = run.getIdentity().getKey().equals(getIdentity().getKey());
		CommTrainerEvaluation evaluation = run.getState() == CommTrainerRunState.EVALUATED ? runService.getEvaluation(run) : null;
		List<CommTrainerRunTurn> turns = conversationPart ? runService.getTurns(run) : List.of();
		learnerName = userManager.getUserDisplayName(run.getIdentity());

		CommTrainerSession.Snapshot snapshot = snapshot(run, scenario, evaluation, turns);
		view = CommTrainerChatView.of(scenario, snapshot, getTranslator(), learnerName,
				CommTrainerRunController.scenarioTranslator(scenario, getTranslator()));
		mainVC.contextPut("view", view);
		mainVC.contextPut("showConversation", Boolean.valueOf(conversationPart));
		mainVC.contextPut("conversationNotShared", Boolean.valueOf(!conversationPart && !ownRun));
		updateScore();
		reason = reason(run, evaluation, view, getTranslator());
		mainVC.contextPut("reason", reason);

		if (conversationPart) {
			initPortraits(mainVC, run.getIdentity(), CommTrainerChatView.simulatedPersonName(scenario));
			initReplay(ureq, mainVC, run, turns, learnerName, CommTrainerChatView.simulatedPersonName(scenario), coachRights);
		}
		initCharts(mainVC, view);
		initPrint();

		if (correction && evaluation != null && CommTrainerScoring.isScoring(runContext.config())
				&& runService.canCorrect(getIdentity(), run, coachRights)) {
			correctionCtrl = new CommTrainerCorrectionController(ureq, getWindowControl(), run, runContext.config(),
					scenario.criteria(), coachRights);
			listenTo(correctionCtrl);
			mainVC.put("correction", correctionCtrl.getInitialComponent());
		}
		putInitialPanel(mainVC);
	}

	/**
	 * The score block of the run, with its corrected points if a coach
	 * corrected them.
	 */
	private void updateScore() {
		mainVC.contextPut("score", CommTrainerScoreView.ofRun(runContext.config(), run,
				scenario.criteria(), getTranslator()));
	}

	/**
	 * The print button as in the end view: the PDF with the PDF service,
	 * else the print view in a popup that opens in the click, so a popup
	 * blocker lets it through.
	 */
	private void initPrint() {
		boolean pdf = pdfModule.isEnabled();
		printLink = LinkFactory.createCustomLink("download", "download", pdf ? "download.pdf" : "download.print",
				Link.BUTTON, mainVC, this);
		printLink.setIconLeftCSS(pdf ? "o_icon o_icon-fw o_filetype_pdf" : "o_icon o_icon-fw o_icon_print");
		printLink.setElementCssClass("o_sel_commtrainer_download");
		if (!pdf) {
			printLink.setPopup(new LinkPopupSettings(950, 750, "commtrainer"));
		}
	}

	/**
	 * The stored run view and the archive of the runs
	 * ({@link CommTrainerRunArchive}) give the same note.
	 *
	 * @return The note for a run without evaluation, <code>null</code> for an evaluated run
	 */
	static String reason(CommTrainerRun run, CommTrainerEvaluation evaluation, CommTrainerChatView view,
			Translator translator) {
		if (evaluation != null) {
			return null;
		}
		return switch (run.getState()) {
			case TOO_SHORT -> StringHelper.containsNonWhitespace(view.getEarlyAbortText())
					? view.getEarlyAbortText() : translator.translate(view.textKey("evaluation.too.short"));
			case DISCARDED -> translator.translate("run.reason.discarded");
			case FAILED -> translator.translate("run.reason.failed");
			case EVALUATED -> translator.translate("stored.evaluation.missing");
		};
	}

	private void initPortraits(VelocityContainer mainVC, Identity learner, String personName) {
		UserPortraitComponent learnerPortrait = UserPortraitFactory.createUserPortrait("learnerPortrait", mainVC, getLocale());
		learnerPortrait.setSize(PortraitSize.small);
		learnerPortrait.setDomReplacementWrapperRequired(false);
		learnerPortrait.setPortraitUser(userPortraitService.createPortraitUser(getLocale(), learner));
		UserPortraitComponent personPortrait = UserPortraitFactory.createUserPortrait("personPortrait", mainVC, getLocale());
		personPortrait.setSize(PortraitSize.small);
		personPortrait.setDomReplacementWrapperRequired(false);
		personPortrait.setPortraitUser(userPortraitService.createPortraitUser(Long.valueOf(-1), Identity.STATUS_ACTIV, false,
				null, CommTrainerChatView.portraitInitials(personName), CommTrainerChatView.ROLE_INITIALS_CSS, personName, null));
	}

	/**
	 * The replay of the stored audio: only with a spoken Learner turn that
	 * counts, as in the end view. The mapper belongs to the viewer and
	 * checks the access to the conversation on every request.
	 */
	private void initReplay(UserRequest ureq, VelocityContainer mainVC, CommTrainerRun run, List<CommTrainerRunTurn> turns,
			String learnerName, String personName, CommTrainerCoachRights coachRights) {
		List<CommTrainerTurn> conversation = turns.stream().map(CommTrainerRunTurn::toTurn).toList();
		ConversationAudioPlaylist playlist = ConversationAudioPlaylist.of(runService.getAudio(run).parts(), conversation);
		boolean replay = playlist.hasSpokenTurn();
		mainVC.contextPut("replayAvailable", Boolean.valueOf(replay));
		mainVC.contextPut("audioPlaylist", playlist);
		if (replay) {
			StoredRunAudio handler = new StoredRunAudio(runService, getIdentity(), run.getKey(), coachRights,
					learnerName, personName, getTranslator());
			String voiceUrl = registerMapper(ureq, new CommTrainerVoiceMapper(getIdentity().getKey(), handler));
			mainVC.contextPut("voiceUrl", voiceUrl);
			mainVC.put("replayjs", new JSAndCSSComponent("replayjs", new String[] { "js/openolat/commtrainerreplay.js" }, null));
		}
	}

	private void initCharts(VelocityContainer mainVC, CommTrainerChatView view) {
		List<CriteriaChart> charts = view.getCriteriaCharts();
		String chartColor = CommTrainerRunController.seriesColor(colorService, 0);
		for (int i = 0; i < charts.size(); i++) {
			CriteriaChart chart = charts.get(i);
			RadarChartComponent chartCmp = new RadarChartComponent("criteriaChart_" + i);
			chartCmp.setLevels(chart.getLevels());
			chartCmp.setMaxValue(chart.getMaxValue());
			chartCmp.setFormat(chart.isPercent() ? Format.percent : Format.integer);
			chartCmp.setShowLegend(false);
			chartCmp.setAxis(CommTrainerRunController.chartAxes(chart));
			chartCmp.setSeries(List.of(CommTrainerRunController.chartSeries(chart,
					translate("evaluation.chart.series.facilitator"), chartColor)));
			mainVC.put(chartCmp.getComponentName(), chartCmp);
		}
		if (!charts.isEmpty()) {
			mainVC.put("radarJs", new JSAndCSSComponent("radarJs",
					new String[] { "js/d3/d3.min.js", "js/jquery/openolat/jquery.statistics.radarchart.js" }, null));
		}
	}

	/**
	 * The state of the ended conversation of a run, as the end view renders
	 * it: phase DONE, the end reason, the stored turns and the stored
	 * evaluation.
	 *
	 * @param run The run
	 * @param scenario The copy of the scenario of the run
	 * @param evaluation The evaluation of the run, can be <code>null</code>
	 * @param turns The turns of the run in their order, empty without the conversation part
	 * @return The snapshot
	 */
	static CommTrainerSession.Snapshot snapshot(CommTrainerRun run, CommTrainerScenario scenario,
			CommTrainerEvaluation evaluation, List<CommTrainerRunTurn> turns) {
		List<CommTrainerTurn> conversation = turns.stream().map(CommTrainerRunTurn::toTurn).toList();
		int maxLearnerTurns = scenario.frame() == null ? 0 : scenario.frame().maxLearnerTurns();
		String errorKey = run.getState() == CommTrainerRunState.FAILED ? CommTrainerErrors.EVALUATION : null;
		return new CommTrainerSession.Snapshot(CommTrainerPhase.DONE, run.getEndReason(), 0, conversation,
				run.getLearnerTurns(), maxLearnerTurns, evaluation, errorKey, run.getState() == CommTrainerRunState.TOO_SHORT);
	}

	@Override
	protected void event(UserRequest ureq, Component source, Event event) {
		if (source == printLink) {
			doPrint(ureq);
		}
	}

	@Override
	protected void event(UserRequest ureq, Controller source, Event event) {
		if (source == correctionCtrl && event == Event.CHANGED_EVENT) {
			run = correctionCtrl.getRun();
			updateScore();
			fireEvent(ureq, Event.CHANGED_EVENT);
		}
		super.event(ureq, source, event);
	}

	/**
	 * The PDF or the print view of the run, as the end view does it
	 * (<code>CommTrainerRunController.doDownload</code>).
	 */
	private void doPrint(UserRequest ureq) {
		if (pdfModule.isEnabled()) {
			MediaResource resource = pdfService.convert(downloadName(), getIdentity(), printCreator(false),
					getWindowControl(), PdfOutputOptions.defaultOptions());
			Command downloadCmd = CommandFactory.createDownloadMediaResource(ureq, resource);
			getWindowControl().getWindowBackOffice().sendCommandTo(downloadCmd);
		} else {
			ControllerCreator layoutCtrlr = BaseFullWebappPopupLayoutFactory.createPrintPopupLayout(printCreator(true));
			openInNewBrowserWindow(ureq, layoutCtrlr, true);
		}
	}

	/**
	 * @return The print view with the parts of this view: the same view
	 *         model, without turns if the viewer has no access to the
	 *         conversation, and the score with the corrected points
	 */
	private ControllerCreator printCreator(boolean printDialog) {
		CommTrainerChatView printView = view;
		String printReason = reason;
		boolean printConversation = conversationPart;
		CommTrainerRun printRun = run;
		// the entry of the host, not the one of the run: the print view is built in a later
		// request, and the resource of the entry of a loaded run is a proxy without a session
		RepositoryEntry printEntry = runContext.entry();
		CommTrainerScoreView score = CommTrainerScoreView.ofRun(runContext.config(), printRun,
				scenario.criteria(), getTranslator());
		String mediumKey = runService.getAudio(printRun).parts().isEmpty() ? printView.getMediumKey() : "channel.voice";
		String chartColor = CommTrainerRunController.seriesColor(colorService, 0);
		return (lureq, lwControl) -> new CommTrainerPrintController(lureq, lwControl, printRun.getIdentity(),
				printView, mediumKey, runContext.subIdent(), runContext.longTitle(), printEntry,
				printRun.getStart(), score, chartColor,
				printDialog, printConversation, printReason);
	}

	private String downloadName() {
		Date start = run.getStart() == null ? new Date() : run.getStart();
		return CommTrainerRunController.downloadName(runContext.shortTitle(), runContext.longTitle(),
				learnerName, start);
	}

	/**
	 * The audio of a stored run for the voice mapper: only the playlist and
	 * its parts, no upload and no synthesis. The run and the access are
	 * loaded again on every request.
	 */
	static class StoredRunAudio implements CommTrainerVoiceMapper.Handler {

		private final CommTrainerRunService runService;
		private final Identity viewer;
		private final Long runKey;
		private final CommTrainerCoachRights coachRights;
		private final String learnerTitle;
		private final String personTitle;
		private final Translator translator;

		StoredRunAudio(CommTrainerRunService runService, Identity viewer, Long runKey,
				CommTrainerCoachRights coachRights, String learnerTitle, String personTitle,
				Translator translator) {
			this.runService = runService;
			this.viewer = viewer;
			this.runKey = runKey;
			this.coachRights = coachRights;
			this.learnerTitle = learnerTitle;
			this.personTitle = personTitle;
			this.translator = translator;
		}

		@Override
		public UploadResult checkUpload() {
			return UploadResult.error(HttpServletResponse.SC_FORBIDDEN, null);
		}

		@Override
		public UploadResult upload(byte[] audio, String contentType, boolean automatic) {
			return UploadResult.error(HttpServletResponse.SC_FORBIDDEN, null);
		}

		@Override
		public AiSpeechAudio replyAudio(String sessionId, int turnNumber) {
			return null;
		}

		@Override
		public ConversationAudio conversationAudio() {
			CommTrainerRun run = runService.getRun(runKey);
			if (!runService.canView(viewer, run, CommTrainerCoachAccess.CONVERSATION, coachRights)) {
				return null;
			}
			ConversationAudioStore store = runService.getAudio(run);
			List<CommTrainerTurn> turns = runService.getTurns(run).stream().map(CommTrainerRunTurn::toTurn).toList();
			return new ConversationAudio(ConversationAudioPlaylist.of(store.parts(), turns), store, learnerTitle, personTitle);
		}

		@Override
		public String translate(String key) {
			return translator.translate(key);
		}
	}
}
