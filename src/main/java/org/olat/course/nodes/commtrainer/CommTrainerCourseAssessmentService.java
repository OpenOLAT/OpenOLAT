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
package org.olat.course.nodes.commtrainer;

import java.math.BigDecimal;
import java.util.Date;
import java.util.Objects;

import org.apache.logging.log4j.Logger;
import org.olat.basesecurity.BaseSecurity;
import org.olat.basesecurity.IdentityRef;
import org.olat.core.commons.persistence.DB;
import org.olat.core.gui.UserRequest;
import org.olat.core.gui.control.creator.ControllerCreator;
import org.olat.core.id.Identity;
import org.olat.core.id.IdentityEnvironment;
import org.olat.core.id.Roles;
import org.olat.core.logging.Tracing;
import org.olat.core.util.StringHelper;
import org.olat.course.CourseFactory;
import org.olat.course.ICourse;
import org.olat.course.assessment.AssessmentToolManager;
import org.olat.course.assessment.CourseAssessmentService;
import org.olat.course.assessment.handler.AssessmentConfig;
import org.olat.course.assessment.model.SearchAssessedIdentityParams;
import org.olat.course.assessment.ui.tool.AssessmentParticipantViewController;
import org.olat.course.assessment.ui.tool.AssessmentParticipantViewController.PanelInfo;
import org.olat.course.nodes.CommTrainerCourseNode;
import org.olat.course.nodes.CourseNode;
import org.olat.course.run.scoring.AssessmentEvaluation;
import org.olat.course.run.scoring.ScoreEvaluation;
import org.olat.course.run.scoring.ScoreScalingHelper;
import org.olat.course.run.userview.UserCourseEnvironment;
import org.olat.course.run.userview.UserCourseEnvironmentImpl;
import org.olat.modules.ModuleConfiguration;
import org.olat.modules.assessment.AssessmentEntry;
import org.olat.modules.assessment.AssessmentService;
import org.olat.modules.assessment.Role;
import org.olat.modules.assessment.model.AssessmentEntryStatus;
import org.olat.modules.assessment.ui.AssessmentToolSecurityCallback;
import org.olat.modules.commtrainer.CommTrainerCoachRights;
import org.olat.modules.commtrainer.CommTrainerRunContext;
import org.olat.modules.commtrainer.CommTrainerRunListener;
import org.olat.modules.commtrainer.CommTrainerRunService;
import org.olat.modules.commtrainer.manager.CommTrainerRunTarget;
import org.olat.modules.commtrainer.manager.CommTrainerScoring;
import org.olat.modules.commtrainer.model.CommTrainerRun;
import org.olat.modules.commtrainer.model.CommTrainerRunState;
import org.olat.modules.commtrainer.ui.CommTrainerRunController;
import org.olat.repository.RepositoryEntry;
import org.olat.repository.RepositoryEntryRef;
import org.olat.repository.RepositoryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * The bridge between the runs of the Communication Trainer and the course:
 * the assessment of the course element "Communication Trainer". It takes
 * note of the changes of the runs ({@link CommTrainerRunListener}): the end
 * of a conversation adds an attempt and the status done, an evaluated run,
 * a deleted run and a correction set the score and passed of the best run.
 * It checks the rights of a coach with the assessment tool of the course
 * ({@link #coachRights(AssessmentToolSecurityCallback)}) and creates the
 * context of the run view from the course environment
 * ({@link #createRunContext(UserCourseEnvironment, CourseNode, boolean)}).
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
@Service
public class CommTrainerCourseAssessmentService implements CommTrainerRunListener {

	private static final Logger log = Tracing.createLoggerFor(CommTrainerCourseAssessmentService.class);

	@Autowired
	private DB dbInstance;
	@Autowired
	private CommTrainerRunService runService;
	@Autowired
	private CourseAssessmentService courseAssessmentService;
	@Autowired
	private AssessmentService assessmentService;
	@Autowired
	private AssessmentToolManager assessmentToolManager;
	@Autowired
	private RepositoryService repositoryService;
	@Autowired
	private BaseSecurity securityManager;

	/**
	 * The context of the run view for a person in the course.
	 *
	 * @param userCourseEnv The course environment of the person
	 * @param courseNode The course element
	 * @param coachPreview true for the segment "Preview" of the coach view
	 * @return The context
	 */
	public CommTrainerRunContext createRunContext(UserCourseEnvironment userCourseEnv, CourseNode courseNode,
			boolean coachPreview) {
		RepositoryEntry courseEntry = userCourseEnv.getCourseEnvironment().getCourseGroupManager().getCourseEntry();
		return new CommTrainerRunContext(courseEntry, courseNode.getIdent(), courseNode.getShortTitle(),
				courseNode.getLongTitle(), courseNode.getModuleConfiguration(), userCourseEnv.isParticipant(),
				userCourseEnv.isGuestOnly(), userCourseEnv.isCourseReadOnly(), coachPreview,
				userCourseEnv.getCourseEnvironment().isPreview(), userCourseEnv.isAdmin() || userCourseEnv.isCoach(),
				() -> courseAssessmentService.getAttempts(courseNode, userCourseEnv),
				assessmentSummary(userCourseEnv, courseNode, courseEntry));
	}

	/**
	 * The score, passed and attempts of the participant on the start view,
	 * the summary of the other assessable course elements. A course element
	 * that is not assessable shows it only with a comment of the coach.
	 */
	private ControllerCreator assessmentSummary(UserCourseEnvironment userCourseEnv, CourseNode courseNode,
			RepositoryEntry courseEntry) {
		return (ureq, wControl) -> {
			AssessmentConfig assessmentConfig = courseAssessmentService.getAssessmentConfig(courseEntry, courseNode);
			AssessmentEvaluation assessmentEval = courseAssessmentService.getAssessmentEvaluation(courseNode, userCourseEnv);
			if (!assessmentConfig.isAssessable() && !hasVisibleComment(assessmentEval)) {
				return null;
			}
			return new AssessmentParticipantViewController(ureq, wControl, assessmentEval,
					assessmentConfig, null, AssessmentParticipantViewController.gradeSystem(userCourseEnv, courseNode),
					null, new PanelInfo(CommTrainerRunController.class,
							"::" + courseEntry.getKey() + "::" + courseNode.getIdent()), false, false);
		};
	}

	/**
	 * @return true if the coach wrote a comment that the participant may see:
	 *         the summary then shows it also on a course element without score
	 */
	static boolean hasVisibleComment(AssessmentEvaluation assessmentEval) {
		return assessmentEval != null && StringHelper.containsNonWhitespace(assessmentEval.getComment())
				&& (assessmentEval.getUserVisible() == null || assessmentEval.getUserVisible().booleanValue());
	}

	/**
	 * @param ureq The request of the coach
	 * @param coachCourseEnv The course environment of the coach
	 * @return The rights of the assessment tool of the coach in this course
	 */
	public CommTrainerCoachRights coachRights(UserRequest ureq, UserCourseEnvironment coachCourseEnv) {
		return coachRights(courseAssessmentService.createCourseNodeRunSecurityCallback(ureq, coachCourseEnv));
	}

	/**
	 * The participants of the assessment tool of the viewer contain the
	 * Learner: the same search as the list of the participants. The search
	 * is not narrowed with the key of the Learner: for a coach the search
	 * of the assessment tool adds the identity keys to the coached members
	 * with "or" (<code>AssessmentToolManagerImpl.appendIdentityQuery</code>),
	 * and every coach would pass.
	 *
	 * @param secCallback The rights of the viewer in the assessment tool of
	 *        the course, <code>null</code> for none
	 * @return The rights, <code>null</code> without a security callback
	 */
	public CommTrainerCoachRights coachRights(AssessmentToolSecurityCallback secCallback) {
		if (secCallback == null) {
			return null;
		}
		return (viewer, learner, courseEntryRef, subIdent) -> isAssessedBy(viewer, learner, courseEntryRef,
				subIdent, secCallback);
	}

	private boolean isAssessedBy(IdentityRef viewer, IdentityRef learner, RepositoryEntryRef courseEntryRef,
			String subIdent, AssessmentToolSecurityCallback secCallback) {
		if (secCallback == null || learner == null || courseEntryRef == null) {
			return false;
		}
		RepositoryEntry courseEntry = courseEntryRef instanceof RepositoryEntry re ? re
				: repositoryService.loadByKey(courseEntryRef.getKey());
		Identity coach = securityManager.loadIdentityByKey(viewer.getKey());
		if (courseEntry == null || coach == null) {
			return false;
		}
		SearchAssessedIdentityParams params = new SearchAssessedIdentityParams(courseEntry, subIdent, null, secCallback);
		Long learnerKey = learner.getKey();
		return assessmentToolManager.getAssessedIdentities(coach, params).stream()
				.anyMatch(identity -> learnerKey.equals(identity.getKey()));
	}

	/**
	 * The course takes note of the claimed end, once: an attempt with the
	 * status done, as the course element "Form" counts a filled form, then
	 * the score of the best run. A failed run changes nothing.
	 * <p>
	 * A conversation that ends after the course element was deleted and
	 * published (its runs are deleted then, see
	 * {@link CommTrainerCourseNode#cleanupOnDelete(ICourse)}) leaves no run
	 * behind: the run that was just stored is deleted with its folder. A
	 * conversation starts only in a course element of the published course,
	 * thus a course element that is missing at the end and a publish after
	 * the start of the conversation mean that the publish deleted it.
	 *
	 * @param run The stored run, <code>null</code> if it cannot be stored
	 */
	@Override
	public void onRunEnded(String conversationId, CommTrainerRunTarget target, CommTrainerRunState state,
			CommTrainerRun run) {
		if (!state.isAttempt() && run == null) {
			return;
		}
		try {
			CourseContext context = courseContext(target.learner(), target.courseEntry(), target.subIdent());
			if (context == null) {
				if (run != null && isPublishedSince(target.courseEntry(), run.getStart())) {
					runService.deleteRun(run);
					log.warn("Communication Trainer session {}: the course element {} was deleted from the course {} during the conversation, the run is deleted",
							conversationId, target.subIdent(), target.courseEntry().getKey());
				} else {
					log.warn("Communication Trainer session {}: the course element {} is not in the course {}, no attempt counted",
							conversationId, target.subIdent(), target.courseEntry().getKey());
				}
				return;
			}
			if (!state.isAttempt()) {
				return;
			}
			// the course stores assessment data of the participants only
			Integer attempts = courseAssessmentService.incrementAttempts(context.courseNode(), context.userCourseEnv(), Role.user);
			courseAssessmentService.updateCompletion(context.courseNode(), context.userCourseEnv(), Double.valueOf(1),
					AssessmentEntryStatus.done, Role.user);
			if (run != null && state == CommTrainerRunState.EVALUATED) {
				updateScore(context);
			}
			dbInstance.commit();
			if (attempts == null) {
				log.info("Communication Trainer session {}: no attempt counted, the person is not a participant [course={}, node={}]",
						conversationId, target.courseEntry().getKey(), target.subIdent());
			} else {
				log.info("Communication Trainer session {}: attempt counted [course={}, node={}]", conversationId,
						target.courseEntry().getKey(), target.subIdent());
			}
		} catch (Exception e) {
			log.error("Communication Trainer session {}: cannot count the attempt [course={}, node={}]", conversationId,
					target.courseEntry().getKey(), target.subIdent(), e);
			dbInstance.rollbackAndCloseSession();
		}
	}

	/**
	 * With the score on, the assessment entry gets the score of the best run
	 * that is left; without a run with points left it keeps its score and
	 * passed.
	 */
	@Override
	public void onRunDeleted(Identity learner, RepositoryEntry entry, String subIdent) {
		updateScore(learner, entry, subIdent);
	}

	@Override
	public void onRunCorrected(CommTrainerRun run) {
		updateScore(run.getIdentity(), run.getEntry(), run.getSubIdent());
	}

	/**
	 * The course element and the course of the person, also without a
	 * request: the person in the role of a participant.
	 *
	 * @return The context, <code>null</code> if the published course has no
	 *         Communication Trainer with this ident
	 */
	private CourseContext courseContext(Identity identity, RepositoryEntry courseEntry, String subIdent) {
		ICourse course = CourseFactory.loadCourse(courseEntry);
		CourseNode courseNode = course == null ? null : course.getRunStructure().getNode(subIdent);
		if (!(courseNode instanceof CommTrainerCourseNode)) {
			return null;
		}
		IdentityEnvironment identityEnv = new IdentityEnvironment(identity, Roles.userRoles());
		UserCourseEnvironment userCourseEnv = new UserCourseEnvironmentImpl(identityEnv, course.getCourseEnvironment());
		return new CourseContext(identity, courseEntry, courseNode, userCourseEnv);
	}

	/**
	 * @param start The start of the conversation
	 * @return true if the course was published after the start
	 */
	private boolean isPublishedSince(RepositoryEntry courseEntry, Date start) {
		if (start == null) {
			return false;
		}
		ICourse course = CourseFactory.loadCourse(courseEntry);
		return course != null && course.getEditorTreeModel().getLatestPublishTimestamp() > start.getTime();
	}

	private record CourseContext(Identity identity, RepositoryEntry courseEntry, CourseNode courseNode,
			UserCourseEnvironment userCourseEnv) {
		//
	}

	/**
	 * Writes the score and passed of the best run into the assessment entry
	 * of the person, by the system ({@link Role#auto}). Without the score on
	 * nothing changes. Without a run with points the score and passed of the
	 * assessment entry stay, as in the course element "Task". A worse run
	 * never lowers the score of the best run, a correction can. The method
	 * commits; a failure is logged, it never throws.
	 */
	public void updateScore(Identity identity, RepositoryEntry courseEntry, String subIdent) {
		if (identity == null || courseEntry == null || subIdent == null) {
			return;
		}
		try {
			CourseContext context = courseContext(identity, courseEntry, subIdent);
			if (context != null) {
				updateScore(context);
				dbInstance.commit();
			}
		} catch (Exception e) {
			log.error("Communication Trainer: cannot update the score [course={}, node={}, identity={}]",
					courseEntry.getKey(), subIdent, identity.getKey(), e);
			dbInstance.rollbackAndCloseSession();
		}
	}

	/**
	 * The score and passed of the best run of every person with an
	 * assessment entry, with the configuration of the course element, on the
	 * publish of the course element, as the course element "Task"
	 * (<code>GTACourseNode.updateOnPublish</code>). A score that a coach
	 * entered in the assessment form changes to the score of the best run;
	 * a person without a run with points keeps the score.
	 *
	 * @param course The course
	 * @param courseNode The published course element with the new configuration
	 * @param doer The person who publishes
	 */
	public void recalculateScores(ICourse course, CourseNode courseNode, Identity doer) {
		if (course == null || courseNode == null || !CommTrainerScoring.isScoring(courseNode.getModuleConfiguration())) {
			return;
		}
		RepositoryEntry courseEntry = course.getCourseEnvironment().getCourseGroupManager().getCourseEntry();
		for (AssessmentEntry entry : assessmentService.loadAssessmentEntriesBySubIdent(courseEntry, courseNode.getIdent())) {
			Identity identity = entry.getIdentity();
			if (identity == null) {
				continue;
			}
			IdentityEnvironment identityEnv = new IdentityEnvironment(identity, Roles.userRoles());
			UserCourseEnvironment userCourseEnv = new UserCourseEnvironmentImpl(identityEnv, course.getCourseEnvironment());
			// the course element of the publish: its configuration is the new one
			updateScore(new CourseContext(identity, courseEntry, courseNode, userCourseEnv), doer, Role.coach);
		}
		dbInstance.commitAndCloseSession();
	}

	/**
	 * The score and passed of the best run into the assessment entry, by the
	 * system. Nothing changes if they are the same already.
	 */
	private void updateScore(CourseContext context) {
		updateScore(context, null, Role.auto);
	}

	/**
	 * Without a run with points the assessment entry keeps its score and
	 * passed, as the course element "Task" keeps the score without a score of
	 * the evaluation form (<code>GTACourseNode.getScore</code>): after the
	 * deletion of the last run, and on publish for a person without a run.
	 */
	private void updateScore(CourseContext context, Identity doer, Role by) {
		ModuleConfiguration config = context.courseNode().getModuleConfiguration();
		if (!CommTrainerScoring.isScoring(config)) {
			return;
		}
		CommTrainerRun best = runService.getBestRun(context.identity(), context.courseEntry(),
				context.courseNode().getIdent(), config);
		if (best == null) {
			return;
		}
		// the best run has a score: getBestRun takes only runs with a score
		Float score = runService.getScore(best, config);
		Boolean passed = CommTrainerScoring.passed(config, score);
		AssessmentEntry entry = courseAssessmentService.getAssessmentEntry(context.courseNode(), context.userCourseEnv());
		BigDecimal currentScore = entry == null ? null : entry.getScore();
		boolean sameScore = currentScore != null
				&& currentScore.compareTo(new BigDecimal(Float.toString(score.floatValue()))) == 0;
		if (sameScore && Objects.equals(entry == null ? null : entry.getPassed(), passed)) {
			return;
		}
		BigDecimal scoreScale = ScoreScalingHelper.getScoreScale(context.courseNode());
		Float weightedScore = ScoreScalingHelper.getWeightedFloatScore(score, scoreScale);
		// a coach who hid the result keeps it hidden
		Boolean visible = entry != null && entry.getUserVisibility() != null ? entry.getUserVisibility() : Boolean.TRUE;
		ScoreEvaluation scoreEval = new ScoreEvaluation(score, weightedScore, scoreScale, null, null, null, passed,
				null, visible, null, null, null, best.getKey());
		courseAssessmentService.updateScoreEvaluation(context.courseNode(), scoreEval, context.userCourseEnv(),
				doer, false, by);
	}
}
