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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import org.junit.Test;
import org.olat.basesecurity.GroupRoles;
import org.olat.basesecurity.OrganisationService;
import org.olat.core.commons.persistence.DB;
import org.olat.core.id.Identity;
import org.olat.core.id.IdentityEnvironment;
import org.olat.core.id.Roles;
import org.olat.core.util.StringHelper;
import org.olat.course.CourseFactory;
import org.olat.course.ICourse;
import org.olat.course.nodes.ArchiveOptions;
import org.olat.course.nodes.CommTrainerCourseNode;
import org.olat.course.nodes.CourseNode;
import org.olat.course.run.userview.UserCourseEnvironment;
import org.olat.course.run.userview.UserCourseEnvironmentImpl;
import org.olat.modules.ModuleConfiguration;
import org.olat.modules.assessment.Role;
import org.olat.modules.commtrainer.CommTrainerConfig;
import org.olat.modules.commtrainer.CommTrainerRunService;
import org.olat.modules.commtrainer.communicationmodel.ActiveListeningModel;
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
import org.olat.modules.commtrainer.ui.CommTrainerRunArchive;
import org.olat.modules.forms.EvaluationFormManager;
import org.olat.repository.RepositoryEntry;
import org.olat.repository.RepositoryEntryStatusEnum;
import org.olat.repository.RepositoryService;
import org.olat.test.JunitTestHelper;
import org.olat.test.OlatTestCase;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The archive of the runs of the Communication Trainer: the course archive,
 * the archive of a reset and the archive of a deleted course element. The
 * archive shows what the coaches see: a private run is a row of the
 * overview table without files, a run with "Evaluation only" has no
 * transcript. Each test run has its own marker in the turns of the Learner
 * and in the summary of the evaluation, thus a text of a run that must not
 * be in the archive is found in no file.
 *
 * Initial date: 2026-12-16<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerArchiveTest extends OlatTestCase {

	private static final FacilitatorVerdict CONTINUE = new FacilitatorVerdict(Verdict.CONTINUE, Reason.NONE, "", "", "");
	private static final byte[] AUDIO = new byte[] { 1, 2, 3, 4 };

	@Autowired
	private DB dbInstance;
	@Autowired
	private CommTrainerRunService runService;
	@Autowired
	private RepositoryService repositoryService;
	@Autowired
	private OrganisationService organisationService;
	@Autowired
	private EvaluationFormManager evaluationFormManager;
	@Autowired
	private CommunicationModelForms forms;

	/**
	 * The course archive of an owner: the overview table, the transcript and
	 * the evaluation of the run "Conversation and evaluation", only the
	 * evaluation of the run "Evaluation only", nothing of the private run.
	 * The text of the AI is escaped, no audio is in the archive.
	 */
	@Test
	public void archiveNodeData_accessOfTheCoaches() throws IOException {
		Identity visible = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-arc-1a");
		Identity evaluationOnly = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-arc-1b");
		Identity hidden = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-arc-1c");
		Course course = trainerCourse(visible, evaluationOnly, hidden);
		storeRun(course, visible, "VISIBLE", CommTrainerCoachAccess.CONVERSATION);
		storeRun(course, evaluationOnly, "EVALONLY", CommTrainerCoachAccess.EVALUATION);
		storeRun(course, hidden, "PRIVATE", CommTrainerCoachAccess.PRIVATE);

		ArchiveOptions options = new ArchiveOptions();
		options.setDoer(course.author());
		byte[] zipBytes = archive(course, options, "trainer");
		Map<String,String> zip = read(zipBytes);

		assertThat(zip).containsKey("trainer/" + CommTrainerRunArchive.OVERVIEW_FILE_NAME);
		String visibleFolder = "trainer/" + CommTrainerRunArchive.learnerFolderName(visible) + "/";
		String evaluationFolder = "trainer/" + CommTrainerRunArchive.learnerFolderName(evaluationOnly) + "/";
		String hiddenFolder = "trainer/" + CommTrainerRunArchive.learnerFolderName(hidden) + "/";
		assertThat(zip.keySet()).contains(visibleFolder + "run_01" + CommTrainerRunArchive.TRANSCRIPT_SUFFIX,
				visibleFolder + "run_01" + CommTrainerRunArchive.EVALUATION_SUFFIX,
				evaluationFolder + "run_01" + CommTrainerRunArchive.EVALUATION_SUFFIX);
		assertThat(zip.keySet()).doesNotContain(evaluationFolder + "run_01" + CommTrainerRunArchive.TRANSCRIPT_SUFFIX);
		assertThat(zip.keySet()).noneMatch(name -> name.startsWith(hiddenFolder));

		String transcript = zip.get(visibleFolder + "run_01" + CommTrainerRunArchive.TRANSCRIPT_SUFFIX);
		assertThat(transcript).contains("VISIBLE-0", "VISIBLE-1", "Antwort 0", "gesprochen");
		// no audio
		assertThat(zip.keySet()).noneMatch(name -> name.endsWith(".webm") || name.endsWith(".mp3") || name.endsWith(".wav"));
		// the text of the AI is escaped
		assertThat(zip.get(visibleFolder + "run_01" + CommTrainerRunArchive.EVALUATION_SUFFIX))
			.contains("Summary-VISIBLE &lt;b&gt;markup&lt;/b&gt;", StringHelper.escapeHtml(course.scenario().criteria().get(0).name()))
			.doesNotContain("<b>markup</b>");
		assertThat(zip.get(evaluationFolder + "run_01" + CommTrainerRunArchive.EVALUATION_SUFFIX))
			.contains("Summary-EVALONLY").doesNotContain("EVALONLY-0");

		// no text of the private run and no turn of the run "Evaluation only" in any file
		assertThat(zip.values()).noneMatch(content -> content.contains("PRIVATE-0") || content.contains("Summary-PRIVATE"));
		assertThat(zip.values()).noneMatch(content -> content.contains("EVALONLY-0"));

		// the overview table: a header and one row per run, the private run too
		Map<String,String> overview = read(readRaw(zipBytes).get("trainer/" + CommTrainerRunArchive.OVERVIEW_FILE_NAME));
		String sheet = overview.entrySet().stream().filter(e -> e.getKey().contains("worksheets/"))
				.map(Map.Entry::getValue).findFirst().orElseThrow();
		assertThat(sheet.split("<row ", -1)).hasSize(5);
		assertThat(overview.values()).anyMatch(content -> content.contains("Im Archiv")
				&& content.contains("Nichts, das Gespräch ist privat") && content.contains("Nur Auswertung"));
	}

	/**
	 * The archive of a reset for a coach shows only the table of the private
	 * run. The Learner who resets the own data gets the transcript and the
	 * evaluation.
	 */
	@Test
	public void archiveForResetUserData_privateRun() throws IOException {
		Identity learner = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-arc-2");
		Course course = trainerCourse(learner);
		storeRun(course, learner, "OWN", CommTrainerCoachAccess.PRIVATE);

		Map<String,String> coachZip = resetArchive(course, learner, course.author());
		assertThat(coachZip.keySet()).contains("reset/" + CommTrainerRunArchive.OVERVIEW_FILE_NAME)
			.noneMatch(name -> name.contains("run_01"));
		assertThat(coachZip.values()).noneMatch(content -> content.contains("OWN-0") || content.contains("Summary-OWN"));

		Map<String,String> ownZip = resetArchive(course, learner, learner);
		assertThat(ownZip.keySet()).contains("reset/run_01" + CommTrainerRunArchive.TRANSCRIPT_SUFFIX,
				"reset/run_01" + CommTrainerRunArchive.EVALUATION_SUFFIX);
		assertThat(ownZip.get("reset/run_01" + CommTrainerRunArchive.TRANSCRIPT_SUFFIX)).contains("OWN-0");
	}

	/**
	 * The course element deleted in the editor and published: the publish
	 * writes the archive of the course element into the folder of the person
	 * who publishes, with what the coaches see, before the runs are deleted.
	 */
	@Test
	public void deleteCourseElement_archiveBeforeTheDeletion() throws IOException {
		Identity visible = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-arc-3a");
		Identity hidden = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-arc-3b");
		Course course = trainerCourse(visible, hidden);
		storeRun(course, visible, "DELVISIBLE", CommTrainerCoachAccess.CONVERSATION);
		CommTrainerRun privateRun = storeRun(course, hidden, "DELPRIVATE", CommTrainerCoachAccess.PRIVATE);

		ICourse loaded = CourseFactory.openCourseEditSession(course.entry().getOlatResource().getResourceableId());
		String courseTitle = loaded.getCourseTitle();
		loaded.getEditorTreeModel().markDeleted(loaded.getEditorTreeModel().getCourseNode(course.node().getIdent()));
		CourseFactory.saveCourseEditorTreeModel(loaded.getResourceableId());
		CourseFactory.closeCourseEditSession(loaded.getResourceableId(), true);
		CourseFactory.publishCourse(loaded, RepositoryEntryStatusEnum.published, course.author(), Locale.ENGLISH);
		dbInstance.commitAndCloseSession();
		assertThat(runService.getRun(privateRun.getKey())).isNull();

		File exportDirectory = CourseFactory.getOrCreateDataExportDirectory(course.author(), courseTitle);
		File[] archives = exportDirectory.listFiles((dir, name) -> name.startsWith(CommTrainerCourseNode.TYPE + "_")
				&& name.endsWith(".zip"));
		assertThat(archives).hasSize(1);
		Map<String,String> zip = read(Files.readAllBytes(archives[0].toPath()));
		assertThat(zip.keySet()).anyMatch(name -> name.endsWith("/" + CommTrainerRunArchive.OVERVIEW_FILE_NAME))
			.anyMatch(name -> name.endsWith(CommTrainerRunArchive.learnerFolderName(visible) + "/run_01"
					+ CommTrainerRunArchive.TRANSCRIPT_SUFFIX))
			.noneMatch(name -> name.contains(CommTrainerRunArchive.learnerFolderName(hidden)));
		assertThat(zip.values()).anyMatch(content -> content.contains("DELVISIBLE-0"))
			.noneMatch(content -> content.contains("DELPRIVATE-0"));
	}

	private byte[] archive(Course course, ArchiveOptions options, String path) throws IOException {
		ICourse loaded = CourseFactory.loadCourse(course.entry());
		CourseNode node = loaded.getRunStructure().getNode(course.node().getIdent());
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (ZipOutputStream zout = new ZipOutputStream(out)) {
			assertThat(node.archiveNodeData(Locale.GERMAN, loaded, options, zout, path, "UTF-8")).isTrue();
		}
		return out.toByteArray();
	}

	private Map<String,String> resetArchive(Course course, Identity learner, Identity doer) throws IOException {
		ICourse loaded = CourseFactory.loadCourse(course.entry());
		CourseNode node = loaded.getRunStructure().getNode(course.node().getIdent());
		UserCourseEnvironment userCourseEnv = new UserCourseEnvironmentImpl(
				new IdentityEnvironment(learner, Roles.userRoles()), loaded.getCourseEnvironment());
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (ZipOutputStream zout = new ZipOutputStream(out)) {
			node.archiveForResetUserData(userCourseEnv, zout, "reset", doer, Role.coach);
		}
		return read(out.toByteArray());
	}

	/**
	 * @return The entries of the zip by name, the content read as UTF-8 text
	 */
	private static Map<String,String> read(byte[] zipBytes) throws IOException {
		Map<String,String> entries = new LinkedHashMap<>();
		for (Map.Entry<String,byte[]> entry : readRaw(zipBytes).entrySet()) {
			entries.put(entry.getKey(), new String(entry.getValue(), StandardCharsets.UTF_8));
		}
		return entries;
	}

	/**
	 * @return The entries of the zip by name
	 */
	private static Map<String,byte[]> readRaw(byte[] zipBytes) throws IOException {
		Map<String,byte[]> entries = new LinkedHashMap<>();
		try (InputStream in = new ByteArrayInputStream(zipBytes);
				ZipInputStream zin = new ZipInputStream(in)) {
			ZipEntry entry;
			while ((entry = zin.getNextEntry()) != null) {
				entries.put(entry.getName(), zin.readAllBytes());
			}
		}
		return entries;
	}

	private CommTrainerRun storeRun(Course course, Identity learner, String marker, CommTrainerCoachAccess coachAccess) {
		ConversationRuntime conversation = ConversationRuntime.start(course.scenario(), 1);
		conversation.setRunTarget(new CommTrainerRunTarget(learner, course.entry(), course.node().getIdent(), coachAccess));
		for (int i = 0; i < 2; i++) {
			assertThat(conversation.addLearnerTurn(marker + "-" + i)).isTrue();
			conversation.applyTurnResult("Antwort " + i, CONTINUE);
		}
		// the first turn of the Learner is spoken: its recording stays out of the archive
		int learnerTurn = conversation.snapshot().turns().stream()
				.filter(turn -> turn.speaker() == CommTrainerSpeaker.LEARNER)
				.findFirst().map(CommTrainerTurn::number).orElseThrow();
		assertThat(conversation.getAudio().put(learnerTurn, CommTrainerSpeaker.LEARNER, AUDIO, "audio/webm")).isTrue();
		assertThat(conversation.endByLearner()).isTrue();
		List<CriterionFeedback> feedback = conversation.getScenario().criteria().stream()
				.map(c -> new CriterionFeedback(c.id(), c.name(), Integer.valueOf(2), "", "a", "", null, "", "", false))
				.toList();
		conversation.applyEvaluation(new CommTrainerEvaluation("Summary-" + marker + " <b>markup</b>", feedback, "Next", ""));
		CommTrainerRun run = runService.storeRun(conversation, false);
		dbInstance.commitAndCloseSession();
		conversation.discard();
		assertThat(run).isNotNull();
		return run;
	}

	/**
	 * A published course with a Communication Trainer with the score on and
	 * the form of the model "Active listening". The learners are participants.
	 */
	private Course trainerCourse(Identity... learners) {
		Identity author = JunitTestHelper.createAndPersistIdentityAsRndAuthor("ct-arc-author");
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
		for (Identity learner : Arrays.asList(learners)) {
			repositoryService.addRole(learner, entry, GroupRoles.participant.name());
		}
		dbInstance.commitAndCloseSession();

		ICourse published = CourseFactory.loadCourse(entry);
		CourseNode publishedNode = published.getRunStructure().getNode(node.getIdent());
		assertThat(publishedNode).isInstanceOf(CommTrainerCourseNode.class);
		CommTrainerScenario scenario = ScenarioResolver.resolve(publishedNode.getModuleConfiguration()).scenario();
		return new Course(entry, publishedNode, scenario, author);
	}

	private record Course(RepositoryEntry entry, CourseNode node, CommTrainerScenario scenario, Identity author) {
		//
	}
}
