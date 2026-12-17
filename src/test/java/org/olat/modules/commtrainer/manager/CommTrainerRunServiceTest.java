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

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.Test;
import org.olat.basesecurity.IdentityRef;
import org.olat.core.commons.persistence.DB;
import org.olat.core.id.Identity;
import org.olat.modules.commtrainer.CommTrainerRunService;
import org.olat.modules.commtrainer.model.CommTrainerCoachAccess;
import org.olat.modules.commtrainer.model.CommTrainerEndReason;
import org.olat.modules.commtrainer.model.CommTrainerErrors;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation.CriterionFeedback;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.model.CommTrainerRun;
import org.olat.modules.commtrainer.model.CommTrainerRunState;
import org.olat.modules.commtrainer.model.CommTrainerRunTurn;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerSpeaker;
import org.olat.modules.commtrainer.model.CommTrainerTurn;
import org.olat.modules.commtrainer.model.FacilitatorVerdict;
import org.olat.modules.commtrainer.model.FacilitatorVerdict.Reason;
import org.olat.modules.commtrainer.model.FacilitatorVerdict.Verdict;
import org.olat.repository.RepositoryEntry;
import org.olat.test.JunitTestHelper;
import org.olat.test.OlatTestCase;
import org.olat.user.UserDataDeletable;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The runs of the Communication Trainer in the database: a conversation is
 * stored once at its end with its state, its turns, its audio, the copy of
 * the scenario and the points. The runs go with the person, with the course
 * element and with the course.
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerRunServiceTest extends OlatTestCase {

	private static final String SUB_IDENT = "117238491027";
	private static final FacilitatorVerdict CONTINUE = new FacilitatorVerdict(Verdict.CONTINUE, Reason.NONE, "", "", "");
	private static final byte[] AUDIO = new byte[] { 1, 2, 3, 4 };

	@Autowired
	private DB dbInstance;
	@Autowired
	private CommTrainerRunDAO runDao;
	@Autowired
	private CommTrainerRunService runService;
	@Autowired
	private CommTrainerRunStorage runStorage;

	/**
	 * An evaluated conversation: the run with its values, the turns in their
	 * order, the audio of the spoken turn, the copy of the scenario and the
	 * evaluation. The end is stored once.
	 */
	@Test
	public void storeRun_evaluated() {
		Identity learner = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-run-1");
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(learner);
		ConversationRuntime conversation = conversation(learner, entry, 2);
		int learnerTurn = learnerTurnNumber(conversation);
		assertThat(conversation.getAudio().put(learnerTurn, CommTrainerSpeaker.LEARNER, AUDIO, "audio/webm")).isTrue();
		assertThat(conversation.endByLearner()).isTrue();
		conversation.applyEvaluation(new CommTrainerEvaluation("Gut.",
				List.of(new CriterionFeedback("K1", "n", Integer.valueOf(2), "", "a", "", null, "", "", false)), "Fragen.", ""));

		CommTrainerRun stored = runService.storeRun(conversation, false);
		dbInstance.commitAndCloseSession();
		assertThat(stored).isNotNull();
		assertThat(runService.storeRun(conversation, false)).isNull();

		CommTrainerRun run = runService.getRun(stored.getKey());
		CommTrainerScenario scenario = conversation.getScenario();
		assertThat(run.getIdentity()).isEqualTo(learner);
		assertThat(run.getEntry()).isEqualTo(entry);
		assertThat(run.getSubIdent()).isEqualTo(SUB_IDENT);
		assertThat(run.getConversationId()).isEqualTo(conversation.getId());
		assertThat(run.getStart()).isNotNull();
		assertThat(run.getEnd()).isNotNull();
		assertThat(run.getEndReason()).isEqualTo(CommTrainerEndReason.LEARNER);
		assertThat(run.getState()).isEqualTo(CommTrainerRunState.EVALUATED);
		assertThat(run.isAttempt()).isTrue();
		assertThat(run.getMedium()).isEqualTo(CommTrainerMedium.CHAT);
		assertThat(run.getLearnerTurns()).isEqualTo(2);
		// the basic course has no such course element: the default of the access
		assertThat(run.getCoachAccess()).isEqualTo(CommTrainerCoachAccess.PRIVATE);
		assertThat(run.getAccessWidenedBy()).isNull();
		// K1 has the value 2, the 6 criteria of 0 to 3 give at most 18
		assertThat(run.getPoints()).isEqualByComparingTo(new BigDecimal("2"));
		assertThat(run.getMaxPoints()).isEqualByComparingTo(new BigDecimal("18"));
		assertThat(run.getScenarioTitle()).isEqualTo(scenario.title());
		assertThat(run.getScenarioHash()).isEqualTo(ScenarioJson.hash(run.getScenario()));
		assertThat(run.getTemplateVersion()).isEqualTo(CommTrainerInstructionCompiler.TEMPLATE_VERSION);
		assertThat(runService.getScenario(run)).isEqualTo(scenario);
		CommTrainerEvaluation evaluation = runService.getEvaluation(run);
		assertThat(evaluation.summary()).isEqualTo("Gut.");
		assertThat(evaluation.nextTask()).isEqualTo("Fragen.");
		assertThat(evaluation.criteria()).hasSize(1);
		assertThat(evaluation.criteria().get(0).level()).isEqualTo(2);

		List<CommTrainerTurn> turns = conversation.snapshot().turns();
		List<CommTrainerRunTurn> storedTurns = runService.getTurns(run);
		assertThat(storedTurns).extracting(CommTrainerRunTurn::getPosition)
			.containsExactlyElementsOf(java.util.stream.IntStream.range(0, turns.size()).boxed().toList());
		assertThat(storedTurns).extracting(CommTrainerRunTurn::getText)
			.containsExactlyElementsOf(turns.stream().map(CommTrainerTurn::text).toList());
		assertThat(storedTurns).extracting(CommTrainerRunTurn::getSpeaker)
			.containsExactlyElementsOf(turns.stream().map(CommTrainerTurn::speaker).toList());
		assertThat(storedTurns).filteredOn(turn -> turn.getAudioFile() != null).hasSize(1)
			.allMatch(turn -> turn.getSpeaker() == CommTrainerSpeaker.LEARNER);
		assertThat(runService.getAudio(run).parts()).hasSize(1)
			.allMatch(part -> part.turnNumber() == learnerTurn && part.size() == AUDIO.length);
		// the folder of the run: from its key, outside of the course
		Path folder = runStorage.getRunFolder(run);
		assertThat(folder.getParent().getParent()).isEqualTo(runStorage.getRunsRoot());
		assertThat(folder.getFileName().toString()).isEqualTo(run.getKey().toString());
		assertThat(Files.isDirectory(folder)).isTrue();

		assertThat(runService.countAttempts(learner, entry, SUB_IDENT)).isEqualTo(1);
		runService.deleteRuns(learner, entry, SUB_IDENT);
		dbInstance.commitAndCloseSession();
		assertThat(runService.getRun(run.getKey())).isNull();
		assertThat(runService.getTurns(run)).isEmpty();
		assertThat(runService.getAudio(run).parts()).isEmpty();
		assertThat(Files.exists(folder)).isFalse();
	}

	/**
	 * A conversation too short for an evaluation and a dropped conversation
	 * count as an attempt without points. A failed evaluation is stored and
	 * counts no attempt. A dropped conversation without a Learner turn and a
	 * conversation without a target, as in the preview, store nothing.
	 */
	@Test
	public void storeRun_statesAndAttempts() {
		Identity learner = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-run-2");
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(learner);

		ConversationRuntime tooShort = conversation(learner, entry, 1);
		assertThat(tooShort.endByLearner()).isFalse();
		CommTrainerRun tooShortRun = runService.storeRun(tooShort, false);

		ConversationRuntime discarded = conversation(learner, entry, 2);
		CommTrainerRun discardedRun = runService.storeRun(discarded, true);

		ConversationRuntime failed = ConversationRuntime.start(CommTrainerTestScenarios.activeListening(), 1, 100, 0);
		failed.setRunTarget(new CommTrainerRunTarget(learner, entry, SUB_IDENT, CommTrainerCoachAccess.PRIVATE));
		turn(failed, 0);
		turn(failed, 1);
		assertThat(failed.endByLearner()).isTrue();
		failed.failEvaluation(CommTrainerErrors.EVALUATION);
		CommTrainerRun failedRun = runService.storeRun(failed, false);

		assertThat(runService.storeRun(conversation(learner, entry, 0), true)).isNull();
		ConversationRuntime preview = ConversationRuntime.start(CommTrainerTestScenarios.activeListening(), 1);
		turn(preview, 0);
		assertThat(runService.storeRun(preview, true)).isNull();
		dbInstance.commitAndCloseSession();

		assertThat(runService.getRun(tooShortRun.getKey())).satisfies(run -> {
			assertThat(run.getState()).isEqualTo(CommTrainerRunState.TOO_SHORT);
			assertThat(run.isAttempt()).isTrue();
			assertThat(run.getPoints()).isNull();
			assertThat(run.getMaxPoints()).isNull();
			assertThat(run.getEvaluation()).isNull();
		});
		assertThat(runService.getRun(discardedRun.getKey())).satisfies(run -> {
			assertThat(run.getState()).isEqualTo(CommTrainerRunState.DISCARDED);
			assertThat(run.isAttempt()).isTrue();
			assertThat(run.getEndReason()).isNull();
			assertThat(run.getPoints()).isNull();
		});
		assertThat(runService.getRun(failedRun.getKey())).satisfies(run -> {
			assertThat(run.getState()).isEqualTo(CommTrainerRunState.FAILED);
			assertThat(run.isAttempt()).isFalse();
		});
		assertThat(runService.getRuns(learner, entry, SUB_IDENT)).hasSize(3);
		assertThat(runService.countAttempts(learner, entry, SUB_IDENT)).isEqualTo(2);
		assertThat(runService.getRuns(learner, entry, "other")).isEmpty();
	}

	/**
	 * The runs go with the course element and with the course, with their
	 * folders: the runs of the other course stay.
	 */
	@Test
	public void deleteRuns_courseElementAndCourse() {
		Identity learner = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-run-3");
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(learner);
		RepositoryEntry otherEntry = JunitTestHelper.deployBasicCourse(learner);
		CommTrainerRun run = storeTooShort(learner, entry);
		CommTrainerRun otherRun = storeTooShort(learner, otherEntry);
		dbInstance.commitAndCloseSession();

		runService.deleteRuns(entry, SUB_IDENT);
		dbInstance.commitAndCloseSession();
		assertThat(runService.getRun(run.getKey())).isNull();
		assertThat(Files.exists(runStorage.getRunFolder(run))).isFalse();
		assertThat(runService.getRun(otherRun.getKey())).isNotNull();
		assertThat(Files.isDirectory(runStorage.getRunFolder(otherRun))).isTrue();

		CommTrainerRun second = storeTooShort(learner, entry);
		dbInstance.commitAndCloseSession();
		((CommTrainerRunServiceImpl)runService).deleteRepositoryEntryData(entry);
		dbInstance.commitAndCloseSession();
		assertThat(runService.getRun(second.getKey())).isNull();
		assertThat(Files.exists(runStorage.getRunFolder(second))).isFalse();
		assertThat(runService.getRun(otherRun.getKey())).isNotNull();
		assertThat(Files.isDirectory(runStorage.getRunFolder(otherRun))).isTrue();
	}

	/**
	 * The runs go with the person, with their folders. A person who widened
	 * the access or corrected the points of the run of another person is
	 * removed from it, the run and its folder stay.
	 */
	@Test
	public void deleteUserData() {
		Identity learner = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-run-4");
		Identity other = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-run-5");
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(learner);
		CommTrainerRun run = storeTooShort(learner, entry);
		CommTrainerRun otherRun = storeTooShort(other, entry);
		dbInstance.commitAndCloseSession();
		CommTrainerRun widened = runService.getRun(otherRun.getKey());
		widened.setAccessWidenedBy(learner);
		widened.setAccessWidenedDate(new java.util.Date());
		widened.setCorrectedBy(learner);
		runDao.updateRun(widened);
		dbInstance.commitAndCloseSession();

		((UserDataDeletable)runService).deleteUserData(learner, "deleted");
		dbInstance.commitAndCloseSession();

		assertThat(runService.getRun(run.getKey())).isNull();
		assertThat(Files.exists(runStorage.getRunFolder(run))).isFalse();
		CommTrainerRun kept = runService.getRun(otherRun.getKey());
		assertThat(kept).isNotNull();
		assertThat(Files.isDirectory(runStorage.getRunFolder(otherRun))).isTrue();
		assertThat(kept.getAccessWidenedBy()).isNull();
		assertThat(kept.getCorrectedBy()).isNull();
		assertThat(runDao.loadRunKeys(null, null, (IdentityRef)learner)).isEmpty();
	}

	/**
	 * @return A run with the audio of its Learner turn
	 */
	private CommTrainerRun storeTooShort(Identity learner, RepositoryEntry entry) {
		ConversationRuntime conversation = conversation(learner, entry, 1);
		assertThat(conversation.getAudio().put(learnerTurnNumber(conversation), CommTrainerSpeaker.LEARNER, AUDIO, "audio/webm")).isTrue();
		conversation.endByLearner();
		CommTrainerRun run = runService.storeRun(conversation, false);
		assertThat(run).isNotNull();
		assertThat(Files.isDirectory(runStorage.getRunFolder(run))).isTrue();
		conversation.discard();
		return run;
	}

	/**
	 * @return A conversation of the course element with the number of
	 *         Learner turns
	 */
	private static ConversationRuntime conversation(Identity learner, RepositoryEntry entry, int learnerTurns) {
		ConversationRuntime conversation = ConversationRuntime.start(CommTrainerTestScenarios.activeListening(), 1);
		conversation.setRunTarget(new CommTrainerRunTarget(learner, entry, SUB_IDENT, CommTrainerCoachAccess.PRIVATE));
		for (int i = 0; i < learnerTurns; i++) {
			turn(conversation, i);
		}
		return conversation;
	}

	private static void turn(ConversationRuntime conversation, int i) {
		assertThat(conversation.addLearnerTurn("Lernende " + i)).isTrue();
		conversation.applyTurnResult("Antwort " + i, CONTINUE);
	}

	private static int learnerTurnNumber(ConversationRuntime conversation) {
		return conversation.snapshot().turns().stream()
				.filter(turn -> turn.speaker() == CommTrainerSpeaker.LEARNER)
				.findFirst().orElseThrow().number();
	}
}
