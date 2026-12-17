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
package org.olat.modules.commtrainer.manager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import org.junit.Test;
import org.olat.basesecurity.GroupRoles;
import org.olat.basesecurity.OrganisationService;
import org.olat.core.commons.persistence.DB;
import org.olat.core.id.Identity;
import org.olat.core.id.IdentityEnvironment;
import org.olat.core.id.Roles;
import org.olat.course.CourseFactory;
import org.olat.course.ICourse;
import org.olat.course.assessment.CourseAssessmentService;
import org.olat.course.nodes.CommTrainerCourseNode;
import org.olat.course.nodes.CourseNode;
import org.olat.course.nodes.commtrainer.CommTrainerCourseAssessmentService;
import org.olat.course.run.scoring.ScoreEvaluation;
import org.olat.course.run.userview.UserCourseEnvironment;
import org.olat.course.run.userview.UserCourseEnvironmentImpl;
import org.olat.modules.ModuleConfiguration;
import org.olat.modules.assessment.AssessmentEntry;
import org.olat.modules.assessment.AssessmentService;
import org.olat.modules.assessment.Role;
import org.olat.modules.commtrainer.CommTrainerConfig;
import org.olat.modules.commtrainer.CommTrainerRunService;
import org.olat.modules.commtrainer.communicationmodel.ActiveListeningModel;
import org.olat.modules.commtrainer.model.CommTrainerCoachAccess;
import org.olat.modules.commtrainer.model.CommTrainerErrors;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation.CriterionFeedback;
import org.olat.modules.commtrainer.model.CommTrainerRun;
import org.olat.modules.commtrainer.model.CommTrainerRunState;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.FacilitatorVerdict;
import org.olat.modules.commtrainer.model.FacilitatorVerdict.Reason;
import org.olat.modules.commtrainer.model.FacilitatorVerdict.Verdict;
import org.olat.modules.forms.EvaluationFormManager;
import org.olat.repository.RepositoryEntry;
import org.olat.repository.RepositoryEntryStatusEnum;
import org.olat.repository.RepositoryService;
import org.olat.test.JunitTestHelper;
import org.olat.test.OlatTestCase;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The score of the Communication Trainer in a published course: the best
 * evaluated run counts and goes into the assessment entry of the
 * participant, by the system. A worse later run, a run without evaluation
 * and a failed evaluation never lower it. The correction of a coach counts
 * before the points of the AI. The participant widens the access of the
 * coaches to a run, only upward.
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerRunScoreTest extends OlatTestCase {

	private static final FacilitatorVerdict CONTINUE = new FacilitatorVerdict(Verdict.CONTINUE, Reason.NONE, "", "", "");

	@Autowired
	private DB dbInstance;
	@Autowired
	private CommTrainerRunService runService;
	@Autowired
	private CommTrainerCourseAssessmentService courseAssessment;
	@Autowired
	private AssessmentService assessmentService;
	@Autowired
	private CourseAssessmentService courseAssessmentService;
	@Autowired
	private RepositoryService repositoryService;
	@Autowired
	private OrganisationService organisationService;
	@Autowired
	private EvaluationFormManager evaluationFormManager;
	@Autowired
	private CommunicationModelForms forms;

	/**
	 * The first evaluated run counts the attempt and sets the score; a better
	 * run raises it, a worse later run keeps it. The cut value gives passed.
	 */
	@Test
	public void storeRun_bestRunCounts() {
		Identity learner = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-score-1");
		Course course = scoringCourse(learner, config -> {
			config.setBooleanEntry(CommTrainerConfig.CONFIG_KEY_HAS_PASSED_FIELD, true);
			config.set(CommTrainerConfig.CONFIG_KEY_PASSED_CUT_VALUE, Float.valueOf(12));
		});
		// 6 criteria of 0 to 3
		assertThat(course.node().getModuleConfiguration().get(CommTrainerConfig.CONFIG_KEY_SCORE_MAX)).isEqualTo(18f);

		CommTrainerRun first = storeEvaluated(course, learner, 1);
		assertThat(first.getCoachAccess()).isEqualTo(CommTrainerCoachAccess.EVALUATION);
		AssessmentEntry afterFirst = assessmentEntry(course, learner);
		assertThat(afterFirst.getAttempts()).isEqualTo(1);
		assertThat(afterFirst.getScore()).isEqualByComparingTo("6");
		assertThat(afterFirst.getPassed()).isFalse();
		assertThat(afterFirst.getUserVisibility()).isTrue();
		assertThat(afterFirst.getLastModified()).isNotNull();

		CommTrainerRun better = storeEvaluated(course, learner, 3);
		AssessmentEntry afterBetter = assessmentEntry(course, learner);
		assertThat(afterBetter.getAttempts()).isEqualTo(2);
		assertThat(afterBetter.getScore()).isEqualByComparingTo("18");
		assertThat(afterBetter.getPassed()).isTrue();

		storeEvaluated(course, learner, 0);
		AssessmentEntry afterWorse = assessmentEntry(course, learner);
		assertThat(afterWorse.getAttempts()).isEqualTo(3);
		assertThat(afterWorse.getScore()).isEqualByComparingTo("18");
		assertThat(afterWorse.getPassed()).isTrue();

		CommTrainerRun best = runService.getBestRun(learner, course.entry(), course.node().getIdent(), course.node().getModuleConfiguration());
		assertThat(best).isEqualTo(better);
		assertThat(runService.getScore(best, course.node().getModuleConfiguration())).isEqualTo(18f);
		assertThat(runService.getEffectivePoints(best)).isEqualByComparingTo("18");
	}

	/**
	 * A conversation too short for an evaluation counts an attempt without
	 * score; a failed evaluation counts nothing and changes nothing.
	 */
	@Test
	public void storeRun_withoutEvaluationNoScore() {
		Identity learner = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-score-2");
		Course course = scoringCourse(learner, null);

		ConversationRuntime tooShort = conversation(course, learner, 1);
		tooShort.endByLearner();
		assertThat(runService.storeRun(tooShort, false)).isNotNull();
		dbInstance.commitAndCloseSession();
		AssessmentEntry afterTooShort = assessmentEntry(course, learner);
		assertThat(afterTooShort.getAttempts()).isEqualTo(1);
		assertThat(afterTooShort.getScore()).isNull();

		storeEvaluated(course, learner, 2);
		// no repetition of the evaluation: the failure is final
		ConversationRuntime failed = ConversationRuntime.start(course.scenario(), 1, 100, 0);
		failed.setRunTarget(new CommTrainerRunTarget(learner, course.entry(), course.node().getIdent(),
				CommTrainerScoring.coachAccess(course.node().getModuleConfiguration())));
		for (int i = 0; i < 2; i++) {
			assertThat(failed.addLearnerTurn("Lernende " + i)).isTrue();
			failed.applyTurnResult("Antwort " + i, CONTINUE);
		}
		assertThat(failed.endByLearner()).isTrue();
		failed.failEvaluation(CommTrainerErrors.EVALUATION);
		assertThat(runService.storeRun(failed, false)).isNotNull();
		dbInstance.commitAndCloseSession();

		AssessmentEntry afterFailed = assessmentEntry(course, learner);
		assertThat(afterFailed.getAttempts()).isEqualTo(2);
		assertThat(afterFailed.getScore()).isEqualByComparingTo("12");
		// no cut value, no passed
		assertThat(afterFailed.getPassed()).isNull();
	}

	/**
	 * The correction of a coach counts before the points of the AI, also
	 * downward; the best run follows it. Removing the correction gives the
	 * points of the AI again. A value outside of the range of the rubric is
	 * refused.
	 */
	@Test
	public void setCorrection_recalculatesTheScore() {
		Identity learner = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-score-3");
		Identity coach = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-score-4");
		Course course = scoringCourse(learner, null);
		CommTrainerRun low = storeEvaluated(course, learner, 1);
		CommTrainerRun high = storeEvaluated(course, learner, 2);
		assertThat(assessmentEntry(course, learner).getScore()).isEqualByComparingTo("12");

		CommTrainerRun corrected = runService.setCorrection(high, new BigDecimal("3"), coach);
		dbInstance.commitAndCloseSession();
		assertThat(corrected.getCorrectedPoints()).isEqualByComparingTo("3");
		assertThat(corrected.getCorrectedBy()).isEqualTo(coach);
		assertThat(corrected.getCorrectedDate()).isNotNull();
		// the AI points stay
		assertThat(corrected.getPoints()).isEqualByComparingTo("12");
		assertThat(runService.getEffectivePoints(corrected)).isEqualByComparingTo("3");
		// the other run is now the best
		assertThat(runService.getBestRun(learner, course.entry(), course.node().getIdent(), course.node().getModuleConfiguration())).isEqualTo(low);
		assertThat(assessmentEntry(course, learner).getScore()).isEqualByComparingTo("6");

		runService.setCorrection(low, new BigDecimal("17.5"), coach);
		dbInstance.commitAndCloseSession();
		assertThat(assessmentEntry(course, learner).getScore()).isEqualByComparingTo("17.5");

		CommTrainerRun removed = runService.setCorrection(low, null, coach);
		dbInstance.commitAndCloseSession();
		assertThat(removed.getCorrectedPoints()).isNull();
		assertThat(removed.getCorrectedBy()).isNull();
		assertThat(removed.getCorrectedDate()).isNull();
		assertThat(assessmentEntry(course, learner).getScore()).isEqualByComparingTo("6");

		assertThatThrownBy(() -> runService.setCorrection(low, new BigDecimal("19"), coach))
			.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> runService.setCorrection(low, new BigDecimal("-1"), coach))
			.isInstanceOf(IllegalArgumentException.class);
	}

	/**
	 * Deleting a run computes the score of the other runs again: the score
	 * and passed follow the best run that is left. Without a run with points
	 * left the assessment entry keeps its score and passed, as on publish and
	 * as in the course element "Task".
	 */
	@Test
	public void deleteRun_recalculatesTheScore() {
		Identity learner = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-score-5");
		Course course = scoringCourse(learner, config -> {
			config.setBooleanEntry(CommTrainerConfig.CONFIG_KEY_HAS_PASSED_FIELD, true);
			config.set(CommTrainerConfig.CONFIG_KEY_PASSED_CUT_VALUE, Float.valueOf(12));
		});
		CommTrainerRun low = storeEvaluated(course, learner, 1);
		CommTrainerRun middle = storeEvaluated(course, learner, 2);
		CommTrainerRun high = storeEvaluated(course, learner, 3);
		AssessmentEntry withAll = assessmentEntry(course, learner);
		assertThat(withAll.getScore()).isEqualByComparingTo("18");
		assertThat(withAll.getPassed()).isTrue();

		// the best run that is left counts, also below the cut value
		runService.deleteRun(high);
		dbInstance.commitAndCloseSession();
		assertThat(runService.getRun(high.getKey())).isNull();
		AssessmentEntry withoutHigh = assessmentEntry(course, learner);
		assertThat(withoutHigh.getScore()).isEqualByComparingTo("12");
		assertThat(withoutHigh.getPassed()).isTrue();

		runService.deleteRun(middle);
		dbInstance.commitAndCloseSession();
		AssessmentEntry withLow = assessmentEntry(course, learner);
		assertThat(withLow.getScore()).isEqualByComparingTo("6");
		assertThat(withLow.getPassed()).isFalse();

		// the last run: score and passed stay
		runService.deleteRun(low);
		dbInstance.commitAndCloseSession();
		assertThat(runService.getBestRun(learner, course.entry(), course.node().getIdent(), course.node().getModuleConfiguration())).isNull();
		AssessmentEntry withoutRun = assessmentEntry(course, learner);
		assertThat(withoutRun.getScore()).isEqualByComparingTo("6");
		assertThat(withoutRun.getPassed()).isFalse();
	}

	/**
	 * The last run of a person with a score that a coach entered: the
	 * deletion keeps the entered score.
	 */
	@Test
	public void deleteRun_lastRun_keepsTheEnteredScore() {
		Identity learner = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-score-5b");
		Identity coach = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-score-5b-coach");
		Course course = scoringCourse(learner, null);
		CommTrainerRun run = storeEvaluated(course, learner, 1);
		setManualScore(course, learner, coach, 10f);

		runService.deleteRun(run);
		dbInstance.commitAndCloseSession();
		assertThat(assessmentEntry(course, learner).getScore()).isEqualByComparingTo("10");
	}

	/**
	 * The resetting of the data of a participant deletes the runs and resets
	 * score, passed and attempts of the assessment entry.
	 */
	@Test
	public void resetUserData_resetsTheAssessment() {
		Identity learner = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-score-6");
		Course course = scoringCourse(learner, null);
		storeEvaluated(course, learner, 2);
		assertThat(assessmentEntry(course, learner).getScore()).isEqualByComparingTo("12");

		ICourse loaded = CourseFactory.loadCourse(course.entry());
		UserCourseEnvironment userCourseEnv = new UserCourseEnvironmentImpl(
				new IdentityEnvironment(learner, Roles.userRoles()), loaded.getCourseEnvironment());
		course.node().resetUserData(userCourseEnv, learner, Role.coach);
		dbInstance.commitAndCloseSession();

		assertThat(runService.getRuns(learner, course.entry(), course.node().getIdent())).isEmpty();
		AssessmentEntry reset = assessmentEntry(course, learner);
		assertThat(reset.getScore()).isNull();
		assertThat(reset.getPassed()).isNull();
		assertThat(reset.getAttempts()).isZero();
	}

	/**
	 * Only the participant widens the access to a run, only upward. The
	 * setting of the course element applies to new runs only.
	 */
	@Test
	public void widenCoachAccess_onlyUpwardAndOnlyTheParticipant() {
		Identity learner = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-score-7");
		Identity coach = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-score-8");
		Course course = scoringCourse(learner, null);
		CommTrainerRun run = storeEvaluated(course, learner, 2);
		assertThat(run.getCoachAccess()).isEqualTo(CommTrainerCoachAccess.EVALUATION);

		assertThat(runService.widenCoachAccess(run, CommTrainerCoachAccess.CONVERSATION, coach)).isNull();
		assertThat(runService.widenCoachAccess(run, CommTrainerCoachAccess.PRIVATE, learner)).isNull();
		assertThat(runService.widenCoachAccess(run, CommTrainerCoachAccess.EVALUATION, learner)).isNull();

		CommTrainerRun widened = runService.widenCoachAccess(run, CommTrainerCoachAccess.CONVERSATION, learner);
		dbInstance.commitAndCloseSession();
		assertThat(widened.getCoachAccess()).isEqualTo(CommTrainerCoachAccess.CONVERSATION);
		CommTrainerRun reloaded = runService.getRun(run.getKey());
		assertThat(reloaded.getCoachAccess()).isEqualTo(CommTrainerCoachAccess.CONVERSATION);
		assertThat(reloaded.getAccessWidenedBy()).isEqualTo(learner);
		assertThat(reloaded.getAccessWidenedDate()).isNotNull();
		assertThat(runService.widenCoachAccess(run, CommTrainerCoachAccess.EVALUATION, learner)).isNull();
	}

	/**
	 * The run keeps the access of the coaches that the conversation read at
	 * its start, also if the course element sets another access at the end:
	 * here the start read gave "Conversation", the published course element
	 * sets "Evaluation" when the run is stored. Same for every stored outcome.
	 */
	@Test
	public void storeRun_coachAccessOfTheStart() {
		Identity learner = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-score-access");
		Course course = scoringCourse(learner, null);
		assertThat(CommTrainerScoring.coachAccess(course.node().getModuleConfiguration()))
			.isEqualTo(CommTrainerCoachAccess.EVALUATION);

		ConversationRuntime evaluated = conversation(course, learner, 2, CommTrainerCoachAccess.CONVERSATION);
		assertThat(evaluated.endByLearner()).isTrue();
		List<CriterionFeedback> feedback = evaluated.getScenario().criteria().stream()
				.map(c -> new CriterionFeedback(c.id(), c.name(), Integer.valueOf(1), "", "a", "", null, "", "", false))
				.toList();
		evaluated.applyEvaluation(new CommTrainerEvaluation("Gut.", feedback, "Fragen.", ""));
		CommTrainerRun evaluatedRun = runService.storeRun(evaluated, false);

		ConversationRuntime tooShort = conversation(course, learner, 1, CommTrainerCoachAccess.CONVERSATION);
		tooShort.endByLearner();
		CommTrainerRun tooShortRun = runService.storeRun(tooShort, false);

		ConversationRuntime discarded = conversation(course, learner, 1, CommTrainerCoachAccess.CONVERSATION);
		CommTrainerRun discardedRun = runService.storeRun(discarded, true);
		dbInstance.commitAndCloseSession();

		assertThat(List.of(evaluatedRun, tooShortRun, discardedRun))
			.extracting(CommTrainerRun::getState)
			.containsExactly(CommTrainerRunState.EVALUATED, CommTrainerRunState.TOO_SHORT, CommTrainerRunState.DISCARDED);
		for (CommTrainerRun run : List.of(evaluatedRun, tooShortRun, discardedRun)) {
			assertThat(runService.getRun(run.getKey()).getCoachAccess()).isEqualTo(CommTrainerCoachAccess.CONVERSATION);
		}
	}

	/**
	 * A score that a coach enters in the assessment form stays until the
	 * next calculation from the runs, as in the course element "Task": the
	 * next evaluated run sets the score of the best run again, also below
	 * the entered score.
	 */
	@Test
	public void manualScore_nextRunReplacesIt() {
		Identity learner = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-score-manual-1");
		Identity coach = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-score-manual-coach");
		Course course = scoringCourse(learner, null);
		storeEvaluated(course, learner, 1);
		assertThat(assessmentEntry(course, learner).getScore()).isEqualByComparingTo("6");

		setManualScore(course, learner, coach, 10f);
		assertThat(assessmentEntry(course, learner).getScore()).isEqualByComparingTo("10");

		storeEvaluated(course, learner, 0);
		assertThat(assessmentEntry(course, learner).getScore()).isEqualByComparingTo("6");
	}

	/**
	 * The publish of the course element calculates the score of every
	 * participant again, as the course element "Task" does: an entered score
	 * changes to the score of the best run; a participant without a run with
	 * points keeps the entered score.
	 */
	@Test
	public void recalculateScores_onPublish() {
		Identity learner = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-score-publish-1");
		Identity other = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-score-publish-2");
		Identity coach = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-score-publish-coach");
		Course course = scoringCourse(learner, null);
		repositoryService.addRole(other, course.entry(), GroupRoles.participant.name());
		dbInstance.commitAndCloseSession();
		storeEvaluated(course, learner, 1);
		setManualScore(course, learner, coach, 10f);
		setManualScore(course, other, coach, 5f);

		ICourse loaded = CourseFactory.loadCourse(course.entry());
		courseAssessment.recalculateScores(loaded, loaded.getRunStructure().getNode(course.node().getIdent()), coach);

		assertThat(assessmentEntry(course, learner).getScore()).isEqualByComparingTo("6");
		assertThat(assessmentEntry(course, other).getScore()).isEqualByComparingTo("5");
	}

	/**
	 * The score as a coach enters it in the assessment form.
	 */
	private void setManualScore(Course course, Identity learner, Identity coach, float score) {
		ICourse loaded = CourseFactory.loadCourse(course.entry());
		UserCourseEnvironment userCourseEnv = new UserCourseEnvironmentImpl(
				new IdentityEnvironment(learner, Roles.userRoles()), loaded.getCourseEnvironment());
		ScoreEvaluation scoreEval = new ScoreEvaluation(Float.valueOf(score), null, null, null, null, null, null,
				null, Boolean.TRUE, null, null, null, null);
		courseAssessmentService.updateScoreEvaluation(course.node(), scoreEval, userCourseEnv, coach, false, Role.coach);
		dbInstance.commitAndCloseSession();
	}

	private CommTrainerRun storeEvaluated(Course course, Identity learner, int level) {
		ConversationRuntime conversation = conversation(course, learner, 2);
		assertThat(conversation.endByLearner()).isTrue();
		List<CriterionFeedback> feedback = conversation.getScenario().criteria().stream()
				.map(c -> new CriterionFeedback(c.id(), c.name(), Integer.valueOf(level), "", "a", "", null, "", "", false))
				.toList();
		conversation.applyEvaluation(new CommTrainerEvaluation("Gut.", feedback, "Fragen.", ""));
		CommTrainerRun run = runService.storeRun(conversation, false);
		dbInstance.commitAndCloseSession();
		assertThat(run).isNotNull();
		return run;
	}

	private ConversationRuntime conversation(Course course, Identity learner, int learnerTurns) {
		return conversation(course, learner, learnerTurns,
				CommTrainerScoring.coachAccess(course.node().getModuleConfiguration()));
	}

	/**
	 * @param coachAccess The access of the coaches as the start of the conversation read it
	 */
	private ConversationRuntime conversation(Course course, Identity learner, int learnerTurns,
			CommTrainerCoachAccess coachAccess) {
		ConversationRuntime conversation = ConversationRuntime.start(course.scenario(), 1);
		conversation.setRunTarget(new CommTrainerRunTarget(learner, course.entry(), course.node().getIdent(),
				coachAccess));
		for (int i = 0; i < learnerTurns; i++) {
			assertThat(conversation.addLearnerTurn("Lernende " + i)).isTrue();
			conversation.applyTurnResult("Antwort " + i, CONTINUE);
		}
		return conversation;
	}

	private AssessmentEntry assessmentEntry(Course course, Identity learner) {
		AssessmentEntry entry = assessmentService.loadAssessmentEntry(learner, course.entry(), course.node().getIdent());
		assertThat(entry).isNotNull();
		return entry;
	}

	/**
	 * A published course with a Communication Trainer with the score on: the
	 * form of the model "Active listening", the snapshot of its rubric, the
	 * generated instructions. The learner is a participant.
	 */
	private Course scoringCourse(Identity learner, Consumer<ModuleConfiguration> settings) {
		Identity author = JunitTestHelper.createAndPersistIdentityAsRndAuthor("ct-score-author");
		RepositoryEntry form = forms.createForm(new ActiveListeningModel(), "de", author,
				organisationService.getDefaultOrganisation(), Locale.GERMAN);
		dbInstance.commitAndCloseSession();
		ScenarioRubric.Reading reading = ScenarioRubric.read(evaluationFormManager.loadForm(form));

		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(author);
		ICourse course = CourseFactory.loadCourse(entry);
		dbInstance.commit();
		CourseFactory.openCourseEditSession(course.getResourceableId());
		// the course element type is off without an AI provider: the instance directly
		CourseNode node = new CommTrainerCourseNode();
		node.setShortTitle("Training");
		ModuleConfiguration config = node.getModuleConfiguration();
		ScenarioRubric.storeSnapshot(config, CommTrainerTestScenarios.activeListening(), form.getSoftkey(), reading);
		config.setBooleanEntry(CommTrainerConfig.CONFIG_KEY_HAS_SCORE_FIELD, true);
		if (settings != null) {
			settings.accept(config);
		}
		CommTrainerScoring.updateMinMax(config);
		CourseNode rootNode = course.getEditorTreeModel().getCourseNode(course.getRunStructure().getRootNode().getIdent());
		course.getEditorTreeModel().addCourseNode(node, rootNode);
		CourseFactory.closeCourseEditSession(course.getResourceableId(), false);
		CourseFactory.publishCourse(course, RepositoryEntryStatusEnum.published, author, Locale.ENGLISH);
		repositoryService.addRole(learner, entry, GroupRoles.participant.name());
		dbInstance.commitAndCloseSession();

		ICourse published = CourseFactory.loadCourse(entry);
		CourseNode publishedNode = published.getRunStructure().getNode(node.getIdent());
		assertThat(publishedNode).isInstanceOf(CommTrainerCourseNode.class);
		CommTrainerScenario scenario = ScenarioResolver.resolve(publishedNode.getModuleConfiguration()).scenario();
		assertThat(ScenarioRubric.hasRubricData(scenario)).isTrue();
		return new Course(entry, publishedNode, scenario);
	}

	private record Course(RepositoryEntry entry, CourseNode node, CommTrainerScenario scenario) {
		//
	}
}
