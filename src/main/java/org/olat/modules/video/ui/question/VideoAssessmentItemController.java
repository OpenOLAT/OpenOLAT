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
package org.olat.modules.video.ui.question;

import java.io.File;
import java.math.BigDecimal;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.Component;
import org.olat.core.gui.components.form.flexible.FormItem;
import org.olat.core.gui.components.progressbar.ProgressBar;
import org.olat.core.gui.components.progressbar.ProgressBar.BarColor;
import org.olat.core.gui.components.progressbar.ProgressBarFactory;
import org.olat.core.gui.components.velocity.VelocityContainer;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.control.controller.BasicController;
import org.olat.core.gui.translator.Translator;
import org.olat.core.util.Util;
import org.olat.course.nodes.CourseNode;
import org.olat.course.run.scoring.ScoreScalingHelper;
import org.olat.ims.qti21.AssessmentItemSession;
import org.olat.ims.qti21.AssessmentSessionAuditLogger;
import org.olat.ims.qti21.AssessmentTestSession;
import org.olat.ims.qti21.OutcomesAssessmentItemListener;
import org.olat.ims.qti21.QTI21DeliveryOptions;
import org.olat.ims.qti21.QTI21Service;
import org.olat.ims.qti21.manager.audit.DefaultAssessmentSessionAuditLogger;
import org.olat.ims.qti21.ui.AssessmentItemDisplayController;
import org.olat.ims.qti21.ui.QTIWorksAssessmentItemEvent;
import org.olat.ims.qti21.ui.ResponseInput;
import org.olat.modules.assessment.AssessmentEntry;
import org.olat.modules.assessment.AssessmentService;
import org.olat.modules.video.VideoManager;
import org.olat.modules.video.VideoQuestion;
import org.olat.modules.video.ui.VideoDisplayController;
import org.olat.repository.RepositoryEntry;
import org.springframework.beans.factory.annotation.Autowired;

import uk.ac.ed.ph.jqtiplus.node.result.AssessmentResult;
import uk.ac.ed.ph.jqtiplus.node.result.SessionStatus;
import uk.ac.ed.ph.jqtiplus.resolution.ResolvedAssessmentItem;
import uk.ac.ed.ph.jqtiplus.running.ItemSessionController;
import uk.ac.ed.ph.jqtiplus.state.ItemSessionState;
import uk.ac.ed.ph.jqtiplus.types.Identifier;

/**
 * 
 * Initial date: 6 déc. 2018<br>
 * @author srosse, stephane.rosse@frentix.com, http://www.frentix.com
 *
 */
public class VideoAssessmentItemController extends BasicController implements OutcomesAssessmentItemListener {
	
	private VideoAssessmentItemsDisplayController assessmentItemCtrl;
	private final AssessmentSessionAuditLogger candidateAuditLogger = new DefaultAssessmentSessionAuditLogger();
	
	// This controller's own package has no _i18n bundle: it uses VideoDisplayController's
	// (org.olat.modules.video.ui) for its own labels
	private final Translator videoTranslator;
	private final VelocityContainer mainVC;
	private final List<VideoQuestion> answerededQuestions = new ArrayList<>();
	// Each question runs in its own, isolated AssessmentTestSession (OO-9764), so a question
	// answered earlier in this viewing is no longer visible through the current candidateSession.
	// Track every question's own outcome here as soon as it is known, and aggregate from this map
	// instead of re-deriving it from the (now single-question) session on every call.
	private final Map<String, BigDecimal> answeredQuestionScores = new HashMap<>();
	
	private final RepositoryEntry entry;
	private final RepositoryEntry videoEntry;
	private final CourseNode courseNode;
	private final boolean authorMode;
	private String currentTime;
	private VideoQuestion currentQuestion;
	private List<VideoQuestion> allQuestions;
	
	@Autowired
	private QTI21Service qtiService;
	@Autowired
	private VideoManager videoManager;
	@Autowired
	private AssessmentService assessmentService;
	
	public VideoAssessmentItemController(UserRequest ureq, WindowControl wControl, RepositoryEntry videoEntry,
			RepositoryEntry entry, CourseNode courseNode, String videoElementId, boolean authorMode) {
		super(ureq, wControl);
		this.videoEntry = videoEntry;
		this.courseNode = courseNode;
		this.authorMode = authorMode;
		this.entry = entry == null ? videoEntry : entry;
		videoTranslator = Util.createPackageTranslator(VideoDisplayController.class, getLocale());
		
		mainVC = createVelocityContainer("item_wrapper");
		mainVC.contextPut("videoElementId", videoElementId);
		mainVC.contextPut("authorMode", Boolean.valueOf(authorMode));
		putInitialPanel(mainVC);
	}
	
	public VideoQuestion getCurrentQuestion() {
		return currentQuestion;
	}
	
	public String getCurrentTime() {
		return currentTime;
	}

	public void setCurrentTime(String currentTime) {
		this.currentTime = currentTime;
	}

	public boolean present(UserRequest ureq, VideoQuestion question, List<VideoQuestion> allAvailableQuestions) {
		removeAsListenerAndDispose(assessmentItemCtrl);

		currentQuestion = question;
		allQuestions = new ArrayList<>(allAvailableQuestions);

		File resourceDirectory = videoManager.getQuestionDirectory(videoEntry.getOlatResource(), question);
		File resourceFile = videoManager.getQuestionFile(videoEntry.getOlatResource(), question);
		URI assessmentItemUri = resourceFile.toURI();
		ResolvedAssessmentItem resolvedAssessmentItem = qtiService
				.loadAndResolveAssessmentItem(assessmentItemUri, resourceDirectory);

		String subIdent = courseNode == null ? null : courseNode.getIdent();
		Boolean entryRoot = courseNode == null? Boolean.TRUE: Boolean.FALSE;
		AssessmentEntry assessmentEntry = assessmentService.getOrCreateAssessmentEntry(getIdentity(), null, entry, subIdent, entryRoot, videoEntry, false);
		
		QTI21DeliveryOptions options = QTI21DeliveryOptions.defaultSettings();
		options.setEnableAssessmentItemBack(question.getBegin().getTime() > 0);
		options.setEnableAssessmentItemResetHard(question.isAllowNewAttempt());
		options.setEnableAssessmentItemSkip(question.isAllowSkipping());
	
		assessmentItemCtrl = new VideoAssessmentItemsDisplayController(ureq, getWindowControl(),
				entry, subIdent, videoEntry, assessmentEntry, authorMode,
				resolvedAssessmentItem, resourceDirectory, resourceFile, question.getId(),
				options, this, candidateAuditLogger);
		if(!authorMode) {
			assessmentItemCtrl.setTimeLimit(question.getTimeLimit());
		}
		assessmentItemCtrl.setBackButtonText(videoTranslator.translate("question.button.watchAgain"));
		assessmentItemCtrl.setRetryButtonText(videoTranslator.translate("question.button.tryAgain"));
		listenTo(assessmentItemCtrl);
		
		double completion = (assessmentEntry.getCompletion() == null ? 0.0d : assessmentEntry.getCompletion().doubleValue());
		assessmentItemCtrl.updateCompletion(completion);

		mainVC.put("question", assessmentItemCtrl.getInitialComponent());
		mainVC.contextPut("disableKeyboard", question.isAllowSkipping());
		return true;
	}
	
	public AssessmentTestSession getCandidateSession() {
		return assessmentItemCtrl == null ? null : assessmentItemCtrl.getCandidateSession();
	}

	@Override
	protected void event(UserRequest ureq, Component source, Event event) {
		//
	}

	@Override
	protected void event(UserRequest ureq, Controller source, Event event) {
		if(assessmentItemCtrl == source) {
			if(event instanceof QTIWorksAssessmentItemEvent) {
				QTIWorksAssessmentItemEvent qe = (QTIWorksAssessmentItemEvent)event;
				if(QTIWorksAssessmentItemEvent.Event.back == qe.getEvent()) {
					fireEvent(ureq, Event.BACK_EVENT);
				} else if(QTIWorksAssessmentItemEvent.Event.skip == qe.getEvent()
						|| QTIWorksAssessmentItemEvent.Event.next == qe.getEvent()) {
					fireEvent(ureq, Event.DONE_EVENT);
					answerededQuestions.add(getCurrentQuestion());
				}
			}
		}
	}

	@Override
	public void outcomes(String resultIdentifier, AssessmentTestSession candidateSession, Float score, Boolean pass, SessionStatus sessionStatus) {
		// Record the current question's own outcome using the score just computed in-memory by jqtiplus
		// (the score/sessionStatus parameters), not a fresh DB read of the item session: re-querying
		// qtiService.getAssessmentItemSessions(candidateSession) here can see the item's score column
		// before it is flushed, silently dropping the question's contribution.
		VideoQuestion currentVideoQuestion = getCurrentQuestion();
		if(currentVideoQuestion != null) {
			String currentIdentifier = currentVideoQuestion.getAssessmentItemIdentifier();
			Double questionScore = currentVideoQuestion.getMaxScore();
			if(score != null && questionScore != null
					&& Math.abs(score.doubleValue() - questionScore.doubleValue()) < 0.00001) {
				answeredQuestionScores.put(currentIdentifier, BigDecimal.valueOf(score.doubleValue()));
			} else if(score == null && (questionScore == null || questionScore.doubleValue() == 0.0d)) {
				List<AssessmentItemSession> itemSessions = qtiService.getAssessmentItemSessions(candidateSession);
				for(AssessmentItemSession itemSession : itemSessions) {
					if(currentIdentifier.equals(itemSession.getAssessmentItemIdentifier())) {
						ItemSessionState sessionState = qtiService.loadItemSessionState(candidateSession, itemSession);
						if(sessionState != null && sessionState.isResponded()) {
							answeredQuestionScores.putIfAbsent(currentIdentifier, BigDecimal.ZERO);
						}
						break;
					}
				}
			}
		}

		String subIdent = courseNode == null ? null : courseNode.getIdent();
		Boolean entryRoot = courseNode == null? Boolean.TRUE: Boolean.FALSE;
		AssessmentEntry assessmentEntry = assessmentService
				.getOrCreateAssessmentEntry(getIdentity(), null, entry, subIdent, entryRoot, videoEntry, false);

		int itemsCompleted = 0;
		BigDecimal totalScore = BigDecimal.ZERO;
		
		for(VideoQuestion videoQuestion: allQuestions) {
			String assessmentItemIdentifier = videoQuestion.getAssessmentItemIdentifier();
			BigDecimal questionScoreAchieved = answeredQuestionScores.get(assessmentItemIdentifier);
			if(questionScoreAchieved != null) {
				itemsCompleted++;
				totalScore = totalScore.add(questionScoreAchieved);
			}
		}
		
		assessmentEntry.setScore(totalScore);
		if(courseNode != null) {
			BigDecimal scoreScale = ScoreScalingHelper.getScoreScale(courseNode);
			BigDecimal weightedScore = ScoreScalingHelper.getWeightedScore(totalScore, scoreScale);
			assessmentEntry.setWeightedScore(weightedScore);
			assessmentEntry.setScoreScale(scoreScale);
		}
		
		double completion;
		if(itemsCompleted == 0) {
			completion = 0.0d;
		} else {
			completion = (double)itemsCompleted / allQuestions.size();
			if(completion > 100.0d) {
				completion = 100.0d;
			}
		}

		assessmentEntry.setCompletion(completion);
		if(assessmentItemCtrl != null) {
			assessmentItemCtrl.updateCompletion(completion);
		}
		assessmentService.updateAssessmentEntry(assessmentEntry);
	}
	
	private class VideoAssessmentItemsDisplayController extends AssessmentItemDisplayController {

		private AssessmentResult assessmentResult;
		private ProgressBar completionBar;
		
		public VideoAssessmentItemsDisplayController(UserRequest ureq, WindowControl wControl,
				RepositoryEntry entry, String subIdent, RepositoryEntry testEntry, AssessmentEntry assessmentEntry, boolean authorMode,
				ResolvedAssessmentItem resolvedAssessmentItem, File fUnzippedDirRoot, File itemFile, String videoQuestionId,
				QTI21DeliveryOptions deliveryOptions, OutcomesAssessmentItemListener outcomesListener,
				AssessmentSessionAuditLogger candidateAuditLogger) {
			super(ureq, wControl, entry, subIdent, testEntry, assessmentEntry, authorMode,
					resolvedAssessmentItem, fUnzippedDirRoot, itemFile, videoQuestionId,
					deliveryOptions, outcomesListener, candidateAuditLogger);
			if(!authorMode) {
				completionBar = ProgressBarFactory.createProgressBar("completion", mainVC, getLocale());
				completionBar.setMax(1);
			}
		}
		
		public void setTimeLimit(long seconds) {
			qtiWorksCtrl.setTimeLimit(seconds);
		}
		
		public void setBackButtonText(String text) {
			qtiWorksCtrl.setBackButtonText(text);
		}

		public void setRetryButtonText(String text) {
			qtiWorksCtrl.setRetryButtonText(text);
		}

		public void updateCompletion(double completion) {
			if(completionBar != null) {
				ProgressBarFactory.setValue(completionBar, (float)completion, BarColor.neutral);
			}
		}
		
		@Override
		protected ItemSessionState loadItemSessionState() {
			if (candidateSession.isAuthorMode()) {
				return new ItemSessionState();
			}
			ItemSessionState itemSessionState = qtiService.loadItemSessionState(candidateSession, itemSession);
			if(itemSessionState == null) {
				itemSessionState = new ItemSessionState();
			}
			return itemSessionState;
		}

		@Override
		protected AssessmentTestSession initOrResumeAssessmentTestSession(RepositoryEntry courseEntry, String subIdent, RepositoryEntry testEntry,
				AssessmentEntry assessmentEntry, boolean author) {
			// OO-9764: never resume a prior session. Each video quiz question must start fresh every time
			// it is shown, independent of earlier answers in this or an earlier viewing of the video.
			candidateSession = qtiService.createAssessmentTestSession(getIdentity(), null, assessmentEntry, courseEntry, subIdent, testEntry, null, author);
			return candidateSession;
		}

		@Override
		protected ItemSessionController enterSession(UserRequest ureq) {
			File assessmentResultFile = qtiService.getAssessmentResultFile(candidateSession);
			if(assessmentResultFile.exists()) {
				assessmentResult = qtiService.getAssessmentResult(candidateSession);
			}
			return super.enterSession(ureq);
		}

		@Override
		public void handleResponses(UserRequest ureq, Map<Identifier, ResponseInput> stringResponseMap,
									Map<Identifier,ResponseInput> fileResponseMap, String candidateComment,
									FormItem source) {
			super.handleResponses(ureq, stringResponseMap, fileResponseMap, candidateComment, null);

			// This single-item controller runs with maxAttempts=10 (see createNewItemSessionStateAndController),
			// so jqtiplus never auto-closes the item session after a response: without this, the interaction
			// and "Submit answer" stay live until the (now-stopped) timer would otherwise have ended it via
			// timesUp -> next() -> endItem(). Freeze the item to read-only immediately instead (OO-9764).
			ItemSessionState itemSessionState = itemSessionController.getItemSessionState();
			if(!itemSessionState.isEnded()) {
				itemSessionController.endItem(ureq.getRequestTimestamp());
			}

			// Question answered: stop the timer instead of leaving it enabled to reset and restart
			// on the next server round-trip (e.g. when the "Continue" feedback view renders)
			setTimeLimit(0);
		}
		
		@Override
		public void handleResetSoft(UserRequest ureq) {
			super.handleResetSoft(ureq);
			// "Try again" reopens the question: re-arm the timer with a fresh, full time budget
			// instead of leaving it disabled from the previous submit (OO-9764)
			if(!authorMode) {
				setTimeLimit(currentQuestion.getTimeLimit());
			}
		}

		@Override
		public void handleResetHard(UserRequest ureq) {
			super.handleResetHard(ureq);
			// "Try again" reopens the question: re-arm the timer with a fresh, full time budget
			// instead of leaving it disabled from the previous submit (OO-9764)
			if(!authorMode) {
				setTimeLimit(currentQuestion.getTimeLimit());
			}
		}

		@Override
	    protected AssessmentResult updateSessionFinishedStatus(UserRequest ureq) {
	        // we don't close the candidate session
	        return computeAndRecordItemAssessmentResult(ureq);
	    }

		@Override
		public AssessmentResult computeItemAssessmentResult(UserRequest ureq) {
	    	String baseUrl = "http://localhost:8080/olat";
	        final URI sessionIdentifierSourceId = URI.create(baseUrl);
	        final String sessionIdentifier = "itemsession/" + (candidateSession == null ? "sdfj" : candidateSession.getKey());
	        if(assessmentResult == null) {
	        	assessmentResult = itemSessionController.computeAssessmentResult(ureq.getRequestTimestamp(), sessionIdentifier, sessionIdentifierSourceId);
	        	return assessmentResult;
	        }
	        return itemSessionController.computeAssessmentResult(assessmentResult, ureq.getRequestTimestamp());
	    }
	}
}
