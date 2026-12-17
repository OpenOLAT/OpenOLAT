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

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import org.junit.Test;
import org.olat.basesecurity.GroupRoles;
import org.olat.basesecurity.OrganisationService;
import org.olat.core.commons.persistence.DB;
import org.olat.core.id.Identity;
import org.olat.core.id.IdentityEnvironment;
import org.olat.core.id.Roles;
import org.olat.course.CourseFactory;
import org.olat.course.ICourse;
import org.olat.course.nodes.CommTrainerCourseNode;
import org.olat.course.nodes.CourseNode;
import org.olat.course.run.userview.UserCourseEnvironment;
import org.olat.course.run.userview.UserCourseEnvironmentImpl;
import org.olat.modules.ModuleConfiguration;
import org.olat.modules.assessment.AssessmentEntry;
import org.olat.modules.assessment.AssessmentService;
import org.olat.modules.assessment.Role;
import org.olat.modules.commtrainer.CommTrainerConfig;
import org.olat.modules.commtrainer.CommTrainerRunService;
import org.olat.modules.commtrainer.communicationmodel.ActiveListeningModel;
import org.olat.modules.commtrainer.manager.CommTrainerRunStorage;
import org.olat.modules.commtrainer.manager.CommTrainerRunTarget;
import org.olat.modules.commtrainer.manager.CommTrainerScoring;
import org.olat.modules.commtrainer.manager.CommTrainerTestScenarios;
import org.olat.modules.commtrainer.manager.CommunicationModelForms;
import org.olat.modules.commtrainer.manager.ConversationRuntime;
import org.olat.modules.commtrainer.manager.ScenarioResolver;
import org.olat.modules.commtrainer.manager.ScenarioRubric;
import org.olat.modules.commtrainer.model.CommTrainerCoachAccess;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation.CriterionFeedback;
import org.olat.modules.commtrainer.model.CommTrainerRun;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerSpeaker;
import org.olat.modules.commtrainer.model.CommTrainerTurn;
import org.olat.modules.commtrainer.model.FacilitatorVerdict;
import org.olat.modules.commtrainer.model.FacilitatorVerdict.Reason;
import org.olat.modules.commtrainer.model.FacilitatorVerdict.Verdict;
import org.olat.modules.forms.EvaluationFormManager;
import org.olat.repository.ErrorList;
import org.olat.repository.RepositoryEntry;
import org.olat.repository.RepositoryEntryStatusEnum;
import org.olat.repository.RepositoryService;
import org.olat.repository.handlers.RepositoryHandler;
import org.olat.repository.handlers.RepositoryHandlerFactory;
import org.olat.resource.references.Reference;
import org.olat.resource.references.ReferenceManager;
import org.olat.test.JunitTestHelper;
import org.olat.test.OlatTestCase;
import org.olat.user.UserLifecycleManager;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The deletion of the data of the Communication Trainer in every direction:
 * one run, the reset of the data of a participant, the course element, the
 * course, the person and the form of the evaluation. A deleted run takes its
 * turns and its folder (<code>bcroot/commtrainer/runs/&lt;bucket&gt;/&lt;key&gt;</code>)
 * with it; nothing of it stays behind.
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerDeletionTest extends OlatTestCase {

	private static final FacilitatorVerdict CONTINUE = new FacilitatorVerdict(Verdict.CONTINUE, Reason.NONE, "", "", "");
	private static final byte[] AUDIO = new byte[] { 1, 2, 3, 4 };

	@Autowired
	private DB dbInstance;
	@Autowired
	private CommTrainerRunService runService;
	@Autowired
	private CommTrainerRunStorage runStorage;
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
	private ReferenceManager referenceManager;
	@Autowired
	private UserLifecycleManager userLifecycleManager;

	/**
	 * The folder of a run is bound to the run: derived from its key, outside
	 * of the folder of the course, created with the run.
	 */
	@Test
	public void storeRun_folderOfTheRun() {
		Identity learner = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-del-1");
		Course course = trainerCourse(learner);
		CommTrainerRun run = storeRun(course, learner, 2, CommTrainerCoachAccess.PRIVATE);

		Path folder = runStorage.getRunFolder(run);
		assertThat(folder).isEqualTo(runStorage.getRunsRoot()
				.resolve(String.format("%03d", Long.valueOf(run.getKey().longValue() % 1000))).resolve(run.getKey().toString()));
		assertThat(folder.toString()).doesNotContain("/course/");
		assertThat(Files.isDirectory(folder)).isTrue();
		assertThat(runService.getAudio(run).parts()).hasSize(1);
	}

	/**
	 * The participant deletes an own private run that is not the best run:
	 * the row, the turns and the folder go, the attempts and the score of the
	 * assessment entry stay. The best run cannot be deleted.
	 */
	@Test
	public void deleteOwnRun_rowTurnsAndFolderGo() {
		Identity learner = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-del-2");
		Course course = trainerCourse(learner);
		CommTrainerRun weak = storeRun(course, learner, 1, CommTrainerCoachAccess.PRIVATE);
		CommTrainerRun best = storeRun(course, learner, 3, CommTrainerCoachAccess.PRIVATE);
		Path weakFolder = runStorage.getRunFolder(weak);
		Path bestFolder = runStorage.getRunFolder(best);
		assertThat(Files.isDirectory(weakFolder)).isTrue();
		AssessmentEntry before = assessmentEntry(course, learner);
		assertThat(before.getAttempts()).isEqualTo(2);
		assertThat(before.getScore()).isEqualByComparingTo("18");

		ModuleConfiguration config = course.node().getModuleConfiguration();
		assertThat(runService.deleteOwnRun(best, learner, course.node().getIdent(), config)).isFalse();
		assertThat(runService.deleteOwnRun(weak, learner, course.node().getIdent(), config)).isTrue();
		dbInstance.commitAndCloseSession();

		assertThat(runService.getRun(weak.getKey())).isNull();
		assertThat(runService.getTurns(weak)).isEmpty();
		assertThat(Files.exists(weakFolder)).isFalse();
		assertThat(runService.getRun(best.getKey())).isNotNull();
		assertThat(Files.isDirectory(bestFolder)).isTrue();
		AssessmentEntry after = assessmentEntry(course, learner);
		assertThat(after.getAttempts()).isEqualTo(2);
		assertThat(after.getScore()).isEqualByComparingTo("18");
	}

	/**
	 * The deletion of one run by the service deletes the folder too.
	 */
	@Test
	public void deleteRun_folderGoes() {
		Identity learner = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-del-3");
		Course course = trainerCourse(learner);
		CommTrainerRun run = storeRun(course, learner, 2, CommTrainerCoachAccess.EVALUATION);
		Path folder = runStorage.getRunFolder(run);

		runService.deleteRun(run);
		dbInstance.commitAndCloseSession();

		assertThat(runService.getRun(run.getKey())).isNull();
		assertThat(Files.exists(folder)).isFalse();
	}

	/**
	 * The reset of the data of a participant deletes the runs and the
	 * folders of this participant in this course element, the runs of the
	 * other participant stay.
	 */
	@Test
	public void resetUserData_runsAndFoldersOfTheParticipant() {
		Identity learner = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-del-4");
		Identity other = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-del-4b");
		Course course = trainerCourse(learner, other);
		CommTrainerRun run = storeRun(course, learner, 2, CommTrainerCoachAccess.EVALUATION);
		CommTrainerRun otherRun = storeRun(course, other, 2, CommTrainerCoachAccess.EVALUATION);

		ICourse loaded = CourseFactory.loadCourse(course.entry());
		UserCourseEnvironment userCourseEnv = new UserCourseEnvironmentImpl(
				new IdentityEnvironment(learner, Roles.userRoles()), loaded.getCourseEnvironment());
		course.node().resetUserData(userCourseEnv, learner, Role.coach);
		dbInstance.commitAndCloseSession();

		assertThat(runService.getRun(run.getKey())).isNull();
		assertThat(Files.exists(runStorage.getRunFolder(run))).isFalse();
		assertThat(runService.getRun(otherRun.getKey())).isNotNull();
		assertThat(Files.isDirectory(runStorage.getRunFolder(otherRun))).isTrue();
		AssessmentEntry reset = assessmentEntry(course, learner);
		assertThat(reset.getScore()).isNull();
		assertThat(reset.getAttempts()).isZero();
	}

	/**
	 * The publish registers the reference to the form. The course element
	 * deleted in the editor and published: the runs, their folders and the
	 * reference to the form are gone.
	 */
	@Test
	public void deleteCourseElement_runsFoldersAndReference() {
		Identity learner = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-del-5");
		Course course = trainerCourse(learner);
		CommTrainerRun run = storeRun(course, learner, 2, CommTrainerCoachAccess.EVALUATION);
		assertThat(formReferences(course)).hasSize(1);

		deleteCourseElementAndPublish(course);

		assertThat(runService.getRun(run.getKey())).isNull();
		assertThat(runService.getRuns(learner, course.entry(), course.node().getIdent())).isEmpty();
		assertThat(Files.exists(runStorage.getRunFolder(run))).isFalse();
		assertThat(formReferences(course)).isEmpty();
	}

	/**
	 * A conversation that ends after its course element was deleted and
	 * published leaves no run and no folder behind.
	 */
	@Test
	public void deleteCourseElement_duringAConversation() {
		Identity learner = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-del-6");
		Course course = trainerCourse(learner);
		ConversationRuntime conversation = conversation(course, learner, 2, CommTrainerCoachAccess.EVALUATION);

		deleteCourseElementAndPublish(course);
		CommTrainerRun run = endAndStore(conversation, 2);

		assertThat(run).isNotNull();
		assertThat(runService.getRun(run.getKey())).isNull();
		assertThat(Files.exists(runStorage.getRunFolder(run))).isFalse();
	}

	/**
	 * The course in the trash keeps the runs and their folders, the restore
	 * shows them again. The permanent deletion deletes the runs and the folders.
	 */
	@Test
	public void deleteCourse_trashKeepsPermanentDeletes() {
		Identity learner = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-del-7");
		Identity admin = JunitTestHelper.createAndPersistIdentityAsRndAdmin("ct-del-7-admin");
		Course course = trainerCourse(learner);
		CommTrainerRun run = storeRun(course, learner, 2, CommTrainerCoachAccess.EVALUATION);
		Path folder = runStorage.getRunFolder(run);

		repositoryService.deleteSoftly(course.entry(), admin, false, false);
		dbInstance.commitAndCloseSession();
		assertThat(runService.getRun(run.getKey())).isNotNull();
		assertThat(Files.isDirectory(folder)).isTrue();

		RepositoryEntry restored = repositoryService.restoreRepositoryEntry(course.entry(), admin);
		dbInstance.commitAndCloseSession();
		assertThat(runService.getRuns(learner, restored, course.node().getIdent())).extracting(CommTrainerRun::getKey)
			.containsExactly(run.getKey());

		repositoryService.deleteSoftly(restored, admin, false, false);
		dbInstance.commitAndCloseSession();
		ErrorList errors = repositoryService.deletePermanently(restored, admin, Roles.administratorRoles(), Locale.ENGLISH);
		dbInstance.commitAndCloseSession();
		assertThat(errors.hasErrors()).isFalse();
		assertThat(runService.getRun(run.getKey())).isNull();
		assertThat(Files.exists(folder)).isFalse();
	}

	/**
	 * The deletion of a person deletes the runs and the folders of the
	 * person, the runs of the other participant stay.
	 */
	@Test
	public void deleteIdentity_runsAndFolders() {
		Identity learner = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-del-8");
		Identity other = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-del-8b");
		Course course = trainerCourse(learner, other);
		CommTrainerRun run = storeRun(course, learner, 2, CommTrainerCoachAccess.EVALUATION);
		CommTrainerRun secondRun = storeRun(course, learner, 1, CommTrainerCoachAccess.PRIVATE);
		CommTrainerRun otherRun = storeRun(course, other, 2, CommTrainerCoachAccess.EVALUATION);

		assertThat(userLifecycleManager.deleteIdentity(learner, null)).isTrue();
		dbInstance.commitAndCloseSession();

		assertThat(runService.getRun(run.getKey())).isNull();
		assertThat(runService.getRun(secondRun.getKey())).isNull();
		assertThat(Files.exists(runStorage.getRunFolder(run))).isFalse();
		assertThat(Files.exists(runStorage.getRunFolder(secondRun))).isFalse();
		assertThat(runService.getRun(otherRun.getKey())).isNotNull();
		assertThat(Files.isDirectory(runStorage.getRunFolder(otherRun))).isTrue();
	}

	/**
	 * The deletion of a coach who corrected the run of another person
	 * removes the coach from the run, the corrected points stay. The
	 * deletion of the participant who widened the access of the run removes
	 * the participant with the run. No foreign key blocks a deletion.
	 */
	@Test
	public void deleteIdentity_coachOfACorrection() {
		Identity learner = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-del-9");
		Identity coach = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-del-9-coach");
		Course course = trainerCourse(learner);
		CommTrainerRun run = storeRun(course, learner, 2, CommTrainerCoachAccess.EVALUATION);
		assertThat(runService.setCorrection(run, new BigDecimal("10"), coach)).isNotNull();
		assertThat(runService.widenCoachAccess(run, CommTrainerCoachAccess.CONVERSATION, learner)).isNotNull();
		dbInstance.commitAndCloseSession();

		assertThat(userLifecycleManager.deleteIdentity(coach, null)).isTrue();
		dbInstance.commitAndCloseSession();

		CommTrainerRun kept = runService.getRun(run.getKey());
		assertThat(kept).isNotNull();
		assertThat(kept.getCorrectedBy()).isNull();
		assertThat(kept.getCorrectedPoints()).isEqualByComparingTo("10");
		assertThat(kept.getCorrectedDate()).isNotNull();
		assertThat(Files.isDirectory(runStorage.getRunFolder(run))).isTrue();

		assertThat(userLifecycleManager.deleteIdentity(learner, null)).isTrue();
		dbInstance.commitAndCloseSession();
		assertThat(runService.getRun(run.getKey())).isNull();
		assertThat(Files.exists(runStorage.getRunFolder(run))).isFalse();
	}

	/**
	 * The form of a course element cannot be deleted: the standard message
	 * of a referenced learning resource names the course.
	 */
	@Test
	public void deleteForm_refusedWhileReferenced() {
		Identity learner = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-del-10");
		Identity admin = JunitTestHelper.createAndPersistIdentityAsRndAdmin("ct-del-10-admin");
		Course course = trainerCourse(learner);
		RepositoryEntry form = course.form();

		RepositoryHandler handler = RepositoryHandlerFactory.getInstance().getRepositoryHandler(form);
		ErrorList errors = new ErrorList();
		assertThat(handler.readyToDelete(form, admin, Roles.administratorRoles(), Locale.ENGLISH, errors)).isFalse();
		assertThat(errors.getFirstError()).contains(course.entry().getDisplayname());

		deleteCourseElementAndPublish(course);
		ErrorList afterErrors = new ErrorList();
		assertThat(handler.readyToDelete(form, admin, Roles.administratorRoles(), Locale.ENGLISH, afterErrors)).isTrue();
	}

	private List<Reference> formReferences(Course course) {
		ICourse loaded = CourseFactory.loadCourse(course.entry());
		return referenceManager.getReferences(loaded).stream()
				.filter(ref -> course.node().getIdent().equals(ref.getUserdata()))
				.filter(ref -> ref.getTarget().getKey().equals(course.form().getOlatResource().getKey()))
				.toList();
	}

	private void deleteCourseElementAndPublish(Course course) {
		ICourse loaded = CourseFactory.openCourseEditSession(course.entry().getOlatResource().getResourceableId());
		loaded.getEditorTreeModel().markDeleted(loaded.getEditorTreeModel().getCourseNode(course.node().getIdent()));
		CourseFactory.saveCourseEditorTreeModel(loaded.getResourceableId());
		CourseFactory.closeCourseEditSession(loaded.getResourceableId(), true);
		CourseFactory.publishCourse(loaded, RepositoryEntryStatusEnum.published, course.author(), Locale.ENGLISH);
		dbInstance.commitAndCloseSession();
		assertThat(CourseFactory.loadCourse(course.entry()).getRunStructure().getNode(course.node().getIdent())).isNull();
	}

	private CommTrainerRun storeRun(Course course, Identity learner, int level, CommTrainerCoachAccess coachAccess) {
		ConversationRuntime conversation = conversation(course, learner, 2, coachAccess);
		CommTrainerRun run = endAndStore(conversation, level);
		assertThat(run).isNotNull();
		return run;
	}

	private CommTrainerRun endAndStore(ConversationRuntime conversation, int level) {
		int learnerTurn = conversation.snapshot().turns().stream()
				.filter(turn -> turn.speaker() == CommTrainerSpeaker.LEARNER)
				.findFirst().map(CommTrainerTurn::number).orElseThrow();
		assertThat(conversation.getAudio().put(learnerTurn, CommTrainerSpeaker.LEARNER, AUDIO, "audio/webm")).isTrue();
		assertThat(conversation.endByLearner()).isTrue();
		List<CriterionFeedback> feedback = conversation.getScenario().criteria().stream()
				.map(c -> new CriterionFeedback(c.id(), c.name(), Integer.valueOf(level), "", "a", "", null, "", "", false))
				.toList();
		conversation.applyEvaluation(new CommTrainerEvaluation("Gut.", feedback, "Fragen.", ""));
		CommTrainerRun run = runService.storeRun(conversation, false);
		dbInstance.commitAndCloseSession();
		conversation.discard();
		return run;
	}

	private ConversationRuntime conversation(Course course, Identity learner, int learnerTurns,
			CommTrainerCoachAccess coachAccess) {
		ConversationRuntime conversation = ConversationRuntime.start(course.scenario(), 1);
		conversation.setRunTarget(new CommTrainerRunTarget(learner, course.entry(), course.node().getIdent(), coachAccess));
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
	 * A published course with a Communication Trainer with the score on and
	 * the form of the model "Active listening". The learners are participants.
	 */
	private Course trainerCourse(Identity... learners) {
		Identity author = JunitTestHelper.createAndPersistIdentityAsRndAuthor("ct-del-author");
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
		ScenarioRubric.storeSnapshot(config, CommTrainerTestScenarios.activeListening(),
				form.getSoftkey(), reading);
		config.setBooleanEntry(CommTrainerConfig.CONFIG_KEY_HAS_SCORE_FIELD, true);
		CommTrainerScoring.updateMinMax(config);
		CourseNode rootNode = course.getEditorTreeModel().getCourseNode(course.getRunStructure().getRootNode().getIdent());
		course.getEditorTreeModel().addCourseNode(node, rootNode);
		CourseFactory.closeCourseEditSession(course.getResourceableId(), false);
		CourseFactory.publishCourse(course, RepositoryEntryStatusEnum.published, author, Locale.ENGLISH);
		for (Identity learner : learners) {
			repositoryService.addRole(learner, entry, GroupRoles.participant.name());
		}
		dbInstance.commitAndCloseSession();

		ICourse published = CourseFactory.loadCourse(entry);
		CourseNode publishedNode = published.getRunStructure().getNode(node.getIdent());
		assertThat(publishedNode).isInstanceOf(CommTrainerCourseNode.class);
		CommTrainerScenario scenario = ScenarioResolver.resolve(publishedNode.getModuleConfiguration()).scenario();
		return new Course(entry, publishedNode, scenario, form, author);
	}

	private record Course(RepositoryEntry entry, CourseNode node, CommTrainerScenario scenario, RepositoryEntry form,
			Identity author) {
		//
	}
}
