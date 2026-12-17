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

import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.Test;
import org.olat.basesecurity.GroupRoles;
import org.olat.basesecurity.OrganisationService;
import org.olat.core.commons.persistence.DB;
import org.olat.core.id.Identity;
import org.olat.course.CourseFactory;
import org.olat.course.ICourse;
import org.olat.course.nodes.CommTrainerCourseNode;
import org.olat.course.nodes.CourseNode;
import org.olat.course.nodes.commtrainer.CommTrainerCourseAssessmentService;
import org.olat.group.BusinessGroup;
import org.olat.group.manager.BusinessGroupDAO;
import org.olat.group.manager.BusinessGroupRelationDAO;
import org.olat.modules.ModuleConfiguration;
import org.olat.modules.assessment.AssessmentEntry;
import org.olat.modules.assessment.AssessmentService;
import org.olat.modules.assessment.ui.AssessmentToolSecurityCallback;
import org.olat.modules.commtrainer.CommTrainerCoachRights;
import org.olat.modules.commtrainer.CommTrainerConfig;
import org.olat.modules.commtrainer.CommTrainerRunService;
import org.olat.modules.commtrainer.CommTrainerRunService.CoachRuns;
import org.olat.modules.commtrainer.communicationmodel.ActiveListeningModel;
import org.olat.modules.commtrainer.model.CommTrainerCoachAccess;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation.CriterionFeedback;
import org.olat.modules.commtrainer.model.CommTrainerRun;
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
 * Who sees which part of a run of the Communication Trainer: the Learner
 * always; a coach, an owner or an administrator only with the rights of the
 * assessment tool for the Learner and only the parts that the access of the
 * run allows. The rights are the rights of the assessment tool
 * ({@link AssessmentToolSecurityCallback}) through
 * {@link CommTrainerCourseAssessmentService#coachRights(AssessmentToolSecurityCallback)}, as
 * <code>CourseAssessmentService.createCourseNodeRunSecurityCallback</code>
 * creates them for each person.
 * <p>
 * The members: the Learner in group A, an other participant in group B, a
 * coach of the course, a coach of group A, a coach of group B and the
 * owner.
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerRunAccessTest extends OlatTestCase {

	private static final FacilitatorVerdict CONTINUE = new FacilitatorVerdict(Verdict.CONTINUE, Reason.NONE, "", "", "");
	private static final CommTrainerCoachAccess EVALUATION = CommTrainerCoachAccess.EVALUATION;
	private static final CommTrainerCoachAccess CONVERSATION = CommTrainerCoachAccess.CONVERSATION;

	@Autowired
	private DB dbInstance;
	@Autowired
	private CommTrainerRunService runService;
	@Autowired
	private CommTrainerCourseAssessmentService courseAssessment;
	@Autowired
	private AssessmentService assessmentService;
	@Autowired
	private RepositoryService repositoryService;
	@Autowired
	private OrganisationService organisationService;
	@Autowired
	private EvaluationFormManager evaluationFormManager;
	@Autowired
	private CommunicationModelForms forms;
	@Autowired
	private BusinessGroupDAO businessGroupDao;
	@Autowired
	private BusinessGroupRelationDAO businessGroupRelationDao;

	/**
	 * Every person against the runs with the three accesses and the two
	 * parts: the evaluation and the conversation with the audio.
	 */
	@Test
	public void canView_matrix() {
		Members m = members();
		CommTrainerRun privateRun = storeEvaluated(m.course(), m.learner(), 2);
		CommTrainerRun evaluationRun = widen(storeEvaluated(m.course(), m.learner(), 2), m.learner(), EVALUATION);
		CommTrainerRun conversationRun = widen(storeEvaluated(m.course(), m.learner(), 2), m.learner(), CONVERSATION);
		assertThat(privateRun.getCoachAccess()).isEqualTo(CommTrainerCoachAccess.PRIVATE);

		// the Learner: every part of every own run, without rights of the assessment tool
		for (CommTrainerRun run : List.of(privateRun, evaluationRun, conversationRun)) {
			assertThat(runService.canView(m.learner(), run, EVALUATION, null)).isTrue();
			assertThat(runService.canView(m.learner(), run, CONVERSATION, null)).isTrue();
		}

		// the owner, the coach of the course and the coach of the group of the Learner: what the run allows
		for (Viewer viewer : List.of(m.owner(), m.courseCoach(), m.coachA())) {
			assertThat(runService.canView(viewer.identity(), privateRun, EVALUATION, viewer.rights())).as(viewer.name()).isFalse();
			assertThat(runService.canView(viewer.identity(), privateRun, CONVERSATION, viewer.rights())).as(viewer.name()).isFalse();
			assertThat(runService.canView(viewer.identity(), evaluationRun, EVALUATION, viewer.rights())).as(viewer.name()).isTrue();
			assertThat(runService.canView(viewer.identity(), evaluationRun, CONVERSATION, viewer.rights())).as(viewer.name()).isFalse();
			assertThat(runService.canView(viewer.identity(), conversationRun, EVALUATION, viewer.rights())).as(viewer.name()).isTrue();
			assertThat(runService.canView(viewer.identity(), conversationRun, CONVERSATION, viewer.rights())).as(viewer.name()).isTrue();
			// without the rights nothing, also not with the access of the run
			assertThat(runService.canView(viewer.identity(), conversationRun, EVALUATION, null)).as(viewer.name()).isFalse();
		}

		// the coach of an other group and an other participant: nothing
		for (Viewer viewer : List.of(m.coachB(), m.other())) {
			for (CommTrainerRun run : List.of(privateRun, evaluationRun, conversationRun)) {
				assertThat(runService.canView(viewer.identity(), run, EVALUATION, viewer.rights())).as(viewer.name()).isFalse();
				assertThat(runService.canView(viewer.identity(), run, CONVERSATION, viewer.rights())).as(viewer.name()).isFalse();
			}
		}

		// PRIVATE is no part
		assertThat(runService.canView(m.owner().identity(), conversationRun, CommTrainerCoachAccess.PRIVATE,
				m.owner().rights())).isFalse();
	}

	/**
	 * The list of a coach holds the runs with the access evaluation or
	 * conversation, the private runs only as a number. The participant list
	 * counts the runs that the coaches see.
	 */
	@Test
	public void getCoachRuns_privateRunsOnlyCounted() {
		Members m = members();
		storeEvaluated(m.course(), m.learner(), 1);
		CommTrainerRun evaluationRun = widen(storeEvaluated(m.course(), m.learner(), 2), m.learner(), EVALUATION);
		CommTrainerRun conversationRun = widen(storeEvaluated(m.course(), m.learner(), 3), m.learner(), CONVERSATION);
		storeEvaluated(m.course(), m.other().identity(), 2);

		for (Viewer viewer : List.of(m.owner(), m.courseCoach(), m.coachA())) {
			CoachRuns runs = runService.getCoachRuns(viewer.identity(), m.learner(), m.course().entry(),
					m.course().node().getIdent(), viewer.rights());
			assertThat(runs.runs()).as(viewer.name()).containsExactlyInAnyOrder(evaluationRun, conversationRun);
			assertThat(runs.privateRuns()).as(viewer.name()).isEqualTo(1);
		}
		for (Viewer viewer : List.of(m.coachB(), m.other())) {
			CoachRuns runs = runService.getCoachRuns(viewer.identity(), m.learner(), m.course().entry(),
					m.course().node().getIdent(), viewer.rights());
			assertThat(runs.runs()).as(viewer.name()).isEmpty();
			assertThat(runs.privateRuns()).as(viewer.name()).isZero();
		}
		// without rights nothing, not even the number
		assertThat(runService.getCoachRuns(m.courseCoach().identity(), m.learner(), m.course().entry(),
				m.course().node().getIdent(), null).privateRuns()).isZero();

		Map<Long, Long> counts = runService.countCoachRuns(m.course().entry(), m.course().node().getIdent());
		assertThat(counts).containsEntry(m.learner().getKey(), 2L);
		assertThat(counts).doesNotContainKey(m.other().identity().getKey());
	}

	/**
	 * A coach with the rights of the assessment tool corrects an evaluated
	 * run that the coaches see; not a private run, not a coach of an other
	 * group, not a participant.
	 */
	@Test
	public void canCorrect() {
		Members m = members();
		CommTrainerRun privateRun = storeEvaluated(m.course(), m.learner(), 2);
		CommTrainerRun evaluationRun = widen(storeEvaluated(m.course(), m.learner(), 2), m.learner(), EVALUATION);

		for (Viewer viewer : List.of(m.owner(), m.courseCoach(), m.coachA())) {
			assertThat(runService.canCorrect(viewer.identity(), evaluationRun, viewer.rights())).as(viewer.name()).isTrue();
			assertThat(runService.canCorrect(viewer.identity(), privateRun, viewer.rights())).as(viewer.name()).isFalse();
		}
		for (Viewer viewer : List.of(m.coachB(), m.other())) {
			assertThat(runService.canCorrect(viewer.identity(), evaluationRun, viewer.rights())).as(viewer.name()).isFalse();
		}
		// the Learner without rights of the assessment tool
		assertThat(runService.canCorrect(m.learner(), evaluationRun, null)).isFalse();
	}

	/**
	 * Without a score the Learner deletes every own private run, also the
	 * best one; a run that the coaches see stays. Nobody else deletes.
	 */
	@Test
	public void deleteOwnRun_withoutScore() {
		Members m = members();
		CommTrainerRun privateRun = storeEvaluated(m.course(), m.learner(), 3);
		CommTrainerRun sharedRun = widen(storeEvaluated(m.course(), m.learner(), 1), m.learner(), EVALUATION);
		CourseNode node = m.course().node();

		assertThat(runService.canDelete(sharedRun, m.learner(), node.getIdent(), node.getModuleConfiguration())).isFalse();
		assertThat(runService.deleteOwnRun(sharedRun, m.learner(), node.getIdent(), node.getModuleConfiguration())).isFalse();
		assertThat(runService.canDelete(privateRun, m.owner().identity(), node.getIdent(), node.getModuleConfiguration())).isFalse();
		assertThat(runService.deleteOwnRun(privateRun, m.owner().identity(), node.getIdent(), node.getModuleConfiguration())).isFalse();
		assertThat(runService.deleteOwnRun(privateRun, m.other().identity(), node.getIdent(), node.getModuleConfiguration())).isFalse();
		assertThat(runService.getRun(privateRun.getKey())).isNotNull();

		Integer attempts = assessmentEntry(m.course(), m.learner()).getAttempts();
		assertThat(runService.canDelete(privateRun, m.learner(), node.getIdent(), node.getModuleConfiguration())).isTrue();
		assertThat(runService.deleteOwnRun(privateRun, m.learner(), node.getIdent(), node.getModuleConfiguration())).isTrue();
		dbInstance.commitAndCloseSession();
		assertThat(runService.getRun(privateRun.getKey())).isNull();
		assertThat(runService.getRun(sharedRun.getKey())).isNotNull();
		// the attempt stays counted
		assertThat(assessmentEntry(m.course(), m.learner()).getAttempts()).isEqualTo(attempts);
	}

	/**
	 * With a score the best run counts and stays, also when it is private (a
	 * run from before the score was on); an other private run can go.
	 */
	@Test
	public void deleteOwnRun_withScoreNotTheBestRun() {
		Members m = members();
		CommTrainerRun weak = storeEvaluated(m.course(), m.learner(), 1);
		CommTrainerRun best = storeEvaluated(m.course(), m.learner(), 3);
		assertThat(best.getCoachAccess()).isEqualTo(CommTrainerCoachAccess.PRIVATE);

		// the same course element with the score switched on later
		CourseNode scoringNode = new CommTrainerCourseNode();
		scoringNode.setIdent(m.course().node().getIdent());
		ModuleConfiguration config = scoringNode.getModuleConfiguration();
		config.putAll(m.course().node().getModuleConfiguration());
		config.setBooleanEntry(CommTrainerConfig.CONFIG_KEY_HAS_SCORE_FIELD, true);
		CommTrainerScoring.updateMinMax(config);
		assertThat(runService.getBestRun(m.learner(), m.course().entry(), scoringNode.getIdent(), config)).isEqualTo(best);

		assertThat(runService.canDelete(best, m.learner(), scoringNode.getIdent(), config)).isFalse();
		assertThat(runService.deleteOwnRun(best, m.learner(), scoringNode.getIdent(), config)).isFalse();
		assertThat(runService.canDelete(weak, m.learner(), scoringNode.getIdent(), config)).isTrue();
		assertThat(runService.deleteOwnRun(weak, m.learner(), scoringNode.getIdent(), config)).isTrue();
		dbInstance.commitAndCloseSession();
		assertThat(runService.getRun(weak.getKey())).isNull();
		assertThat(runService.getRun(best.getKey())).isNotNull();
	}

	private CommTrainerRun widen(CommTrainerRun run, Identity learner, CommTrainerCoachAccess access) {
		CommTrainerRun widened = runService.widenCoachAccess(run, access, learner);
		dbInstance.commitAndCloseSession();
		assertThat(widened).isNotNull();
		return widened;
	}

	private CommTrainerRun storeEvaluated(Course course, Identity learner, int level) {
		ConversationRuntime conversation = ConversationRuntime.start(course.scenario(), 1);
		conversation.setRunTarget(new CommTrainerRunTarget(learner, course.entry(), course.node().getIdent(),
				CommTrainerScoring.coachAccess(course.node().getModuleConfiguration())));
		for (int i = 0; i < 2; i++) {
			assertThat(conversation.addLearnerTurn("Lernende " + i)).isTrue();
			conversation.applyTurnResult("Antwort " + i, CONTINUE);
		}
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

	private AssessmentEntry assessmentEntry(Course course, Identity learner) {
		AssessmentEntry entry = assessmentService.loadAssessmentEntry(learner, course.entry(), course.node().getIdent());
		assertThat(entry).isNotNull();
		return entry;
	}

	/**
	 * The course with the members and the rights of their assessment tool.
	 */
	private Members members() {
		Identity author = JunitTestHelper.createAndPersistIdentityAsRndAuthor("ct-access-owner");
		Course course = trainerCourse(author);
		RepositoryEntry entry = course.entry();

		Identity learner = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-access-learner");
		Identity other = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-access-other");
		Identity courseCoach = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-access-coach");
		Identity coachA = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-access-coach-a");
		Identity coachB = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-access-coach-b");
		repositoryService.addRole(learner, entry, GroupRoles.participant.name());
		repositoryService.addRole(other, entry, GroupRoles.participant.name());
		repositoryService.addRole(courseCoach, entry, GroupRoles.coach.name());

		BusinessGroup groupA = businessGroupDao.createAndPersist(null, "ct-access-a", "ct-access-a", BusinessGroup.BUSINESS_TYPE,
				-1, -1, false, false, false, false, false);
		businessGroupRelationDao.addRelationToResource(groupA, entry);
		BusinessGroup groupB = businessGroupDao.createAndPersist(null, "ct-access-b", "ct-access-b", BusinessGroup.BUSINESS_TYPE,
				-1, -1, false, false, false, false, false);
		businessGroupRelationDao.addRelationToResource(groupB, entry);
		businessGroupRelationDao.addRole(learner, groupA, GroupRoles.participant.name());
		businessGroupRelationDao.addRole(coachA, groupA, GroupRoles.coach.name());
		businessGroupRelationDao.addRole(other, groupB, GroupRoles.participant.name());
		businessGroupRelationDao.addRole(coachB, groupB, GroupRoles.coach.name());
		dbInstance.commitAndCloseSession();

		// the rights as CourseAssessmentService.createCourseNodeRunSecurityCallback creates them
		Viewer owner = new Viewer("owner", author,
				courseAssessment.coachRights(new AssessmentToolSecurityCallback(true, false, true, false, false, false, null, null)));
		Viewer courseCoachViewer = new Viewer("course coach", courseCoach,
				courseAssessment.coachRights(new AssessmentToolSecurityCallback(false, false, false, true, false, false, null, null)));
		Viewer coachAViewer = new Viewer("coach of group A", coachA,
				courseAssessment.coachRights(new AssessmentToolSecurityCallback(false, false, false, false, true, false, List.of(groupA), null)));
		Viewer coachBViewer = new Viewer("coach of group B", coachB,
				courseAssessment.coachRights(new AssessmentToolSecurityCallback(false, false, false, false, true, false, List.of(groupB), null)));
		Viewer otherViewer = new Viewer("other participant", other,
				courseAssessment.coachRights(new AssessmentToolSecurityCallback(false, false, false, false, false, false, null, null)));
		return new Members(course, learner, owner, courseCoachViewer, coachAViewer, coachBViewer, otherViewer);
	}

	/**
	 * A published course with a Communication Trainer without a score, with
	 * the form of the model "Active listening" and the snapshot of its rubric.
	 */
	private Course trainerCourse(Identity author) {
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
		CourseNode rootNode = course.getEditorTreeModel().getCourseNode(course.getRunStructure().getRootNode().getIdent());
		course.getEditorTreeModel().addCourseNode(node, rootNode);
		CourseFactory.closeCourseEditSession(course.getResourceableId(), false);
		CourseFactory.publishCourse(course, RepositoryEntryStatusEnum.published, author, Locale.ENGLISH);
		dbInstance.commitAndCloseSession();

		ICourse published = CourseFactory.loadCourse(entry);
		CourseNode publishedNode = published.getRunStructure().getNode(node.getIdent());
		assertThat(publishedNode).isInstanceOf(CommTrainerCourseNode.class);
		CommTrainerScenario scenario = ScenarioResolver.resolve(publishedNode.getModuleConfiguration()).scenario();
		return new Course(entry, publishedNode, scenario);
	}

	private record Course(RepositoryEntry entry, CourseNode node, CommTrainerScenario scenario) {
		//
	}

	private record Viewer(String name, Identity identity, CommTrainerCoachRights rights) {
		//
	}

	private record Members(Course course, Identity learner, Viewer owner, Viewer courseCoach, Viewer coachA,
			Viewer coachB, Viewer other) {
		//
	}
}
