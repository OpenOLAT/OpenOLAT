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

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apache.logging.log4j.Logger;
import org.olat.basesecurity.IdentityRef;
import org.olat.core.commons.persistence.DB;
import org.olat.core.id.Identity;
import org.olat.core.logging.Tracing;
import org.olat.modules.ModuleConfiguration;
import org.olat.modules.commtrainer.CommTrainerCoachRights;
import org.olat.modules.commtrainer.CommTrainerRunListener;
import org.olat.modules.commtrainer.CommTrainerRunService;
import org.olat.modules.commtrainer.manager.CommTrainerRunDAO.NewRun;
import org.olat.modules.commtrainer.manager.StoredConversationAudioStore.StoredPart;
import org.olat.modules.commtrainer.model.CommTrainerCoachAccess;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.model.CommTrainerRun;
import org.olat.modules.commtrainer.model.CommTrainerRunRef;
import org.olat.modules.commtrainer.model.CommTrainerRunState;
import org.olat.modules.commtrainer.model.CommTrainerRunTurn;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;
import org.olat.modules.commtrainer.model.CommTrainerSession;
import org.olat.modules.commtrainer.model.CommTrainerSpeaker;
import org.olat.modules.commtrainer.model.CommTrainerTurn;
import org.olat.repository.RepositoryEntry;
import org.olat.repository.RepositoryEntryDataDeletable;
import org.olat.repository.RepositoryEntryRef;
import org.olat.user.UserDataDeletable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;

/**
 * The runs of the Communication Trainer in the database (<code>o_ctr_run</code>,
 * <code>o_ctr_run_turn</code>) and their audio in the folder of the run,
 * see {@link CommTrainerRunStorage}:
 * <code>bcroot/commtrainer/runs/&lt;bucket&gt;/&lt;run key&gt;/</code>. The
 * folder is outside of the course: the export and the copy of a course never
 * take it, and every deletion of a run deletes its folder.
 * <p>
 * The order of a deletion: the rows first, then the folders. Where the
 * service owns the transaction (one run, the user deletion) it commits
 * before it deletes the folders. Where the host owns the transaction (the
 * course, the course element, the reset of the data of a participant) the
 * folders are deleted in the same call, as the course elements and the
 * forms delete their files: OpenOlat has no hook after the commit. A
 * rollback after that leaves a run without audio, which the view shows as a
 * run without recordings; a folder that cannot be deleted is logged with
 * its path.
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
@Service
public class CommTrainerRunServiceImpl implements CommTrainerRunService, UserDataDeletable, RepositoryEntryDataDeletable {

	private static final Logger log = Tracing.createLoggerFor(CommTrainerRunServiceImpl.class);

	/** The most characters of the title of the scenario in its column */
	private static final int MAX_TITLE_LENGTH = 255;
	/** The most characters of a subject of a turn in its column */
	private static final int MAX_SUBJECT_LENGTH = 255;

	/** Reads what an older version stored: unknown fields are ignored */
	private static final ObjectMapper MAPPER = JsonMapper.builder()
			.disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
			.serializationInclusion(JsonInclude.Include.NON_NULL)
			.build();

	@Autowired
	private DB dbInstance;
	@Autowired
	private CommTrainerRunDAO runDao;
	@Autowired
	private CommTrainerRunTurnDAO runTurnDao;
	@Autowired
	private CommTrainerRunStorage runStorage;
	@Autowired(required = false)
	private List<CommTrainerRunListener> listeners = List.of();

	@Override
	public CommTrainerRun storeRun(ConversationRuntime conversation, boolean discarding) {
		if (conversation == null) {
			return null;
		}
		CommTrainerRunTarget target = conversation.getRunTarget();
		CommTrainerRunState state = conversation.claimEnd(discarding);
		if (target == null || state == null) {
			return null;
		}
		CommTrainerRun run = null;
		try {
			CommTrainerScenario scenario = conversation.getScenario();
			CommTrainerSession.Snapshot snapshot = conversation.snapshot();
			CommTrainerEvaluation evaluation = state == CommTrainerRunState.EVALUATED ? snapshot.evaluation() : null;
			List<CommTrainerScenario.Criterion> criteria = scenario == null || scenario.criteria() == null
					? List.of() : scenario.criteria();
			BigDecimal points = evaluation == null ? null : CommTrainerPoints.sum(criteria, evaluation);
			BigDecimal maxPoints = evaluation == null ? null : CommTrainerPoints.maxSum(criteria);
			String scenarioJson = scenario == null ? "{}" : ScenarioJson.toJson(scenario);
			NewRun values = new NewRun(conversation.getId(), conversation.getStart(), new Date(),
					state == CommTrainerRunState.DISCARDED ? null : snapshot.endReason(), state,
					scenario == null ? CommTrainerMedium.CHAT : scenario.medium(), snapshot.learnerTurnCount(),
					target.coachAccess(), points, maxPoints,
					scenario == null ? null : cut(scenario.title(), MAX_TITLE_LENGTH), ScenarioJson.hash(scenarioJson),
					CommTrainerInstructionCompiler.TEMPLATE_VERSION, evaluation == null ? null : toJson(evaluation),
					scenarioJson);
			run = runDao.createRun(target.learner(), target.courseEntry(), target.subIdent(), values);

			Map<String, String> audioFiles = new HashMap<>();
			for (StoredPart part : runStorage.storeAudio(run, conversation.getAudio())) {
				audioFiles.put(audioKey(part.part().turnNumber(), part.part().speaker()), part.fileName());
			}
			List<CommTrainerTurn> turns = snapshot.turns();
			for (int i = 0; i < turns.size(); i++) {
				CommTrainerTurn turn = turns.get(i);
				CommTrainerTurn stored = turn.subject() != null && turn.subject().length() > MAX_SUBJECT_LENGTH
						? new CommTrainerTurn(turn.number(), turn.speaker(), turn.text(), turn.category(),
								cut(turn.subject(), MAX_SUBJECT_LENGTH), turn.time())
						: turn;
				runTurnDao.createTurn(run, i, stored, audioFiles.get(audioKey(turn.number(), turn.speaker())));
			}
			dbInstance.commit();
			log.info("Communication Trainer session {}: run {} stored as {}", conversation.getId(), run.getKey(), state);
		} catch (Exception e) {
			log.error("Communication Trainer session {}: cannot store the run", conversation.getId(), e);
			dbInstance.rollbackAndCloseSession();
			if (run != null) {
				runStorage.deleteRunFolder(run.getKey());
			}
			conversation.setRunStoreFailed(true);
			run = null;
		}
		for (CommTrainerRunListener listener : listeners) {
			listener.onRunEnded(conversation.getId(), target, state, run);
		}
		return run;
	}

	private static String audioKey(int turnNumber, CommTrainerSpeaker speaker) {
		return turnNumber + ":" + speaker;
	}

	private static String cut(String text, int max) {
		return text == null || text.length() <= max ? text : text.substring(0, max);
	}

	@Override
	public CommTrainerRun getRun(Long key) {
		return key == null ? null : runDao.loadByKey(key);
	}

	@Override
	public CommTrainerRun getRunOfConversation(String conversationId) {
		return conversationId == null ? null : runDao.loadByConversationId(conversationId);
	}

	@Override
	public List<CommTrainerRun> getRuns(IdentityRef identity, RepositoryEntryRef courseEntry, String subIdent) {
		return runDao.loadRuns(identity, courseEntry, subIdent);
	}

	@Override
	public long countAttempts(IdentityRef identity, RepositoryEntryRef courseEntry, String subIdent) {
		return runDao.countAttempts(identity, courseEntry, subIdent);
	}

	@Override
	public List<CommTrainerRunTurn> getTurns(CommTrainerRunRef run) {
		return runTurnDao.loadTurns(run);
	}

	@Override
	public CommTrainerEvaluation getEvaluation(CommTrainerRun run) {
		if (run == null || run.getEvaluation() == null) {
			return null;
		}
		try {
			return MAPPER.readValue(run.getEvaluation(), CommTrainerEvaluation.class);
		} catch (JsonProcessingException e) {
			log.warn("Communication Trainer: the evaluation of the run {} cannot be read", run.getKey());
			return null;
		}
	}

	@Override
	public CommTrainerScenario getScenario(CommTrainerRun run) {
		if (run == null || run.getScenario() == null) {
			return null;
		}
		try {
			return MAPPER.readValue(run.getScenario(), CommTrainerScenario.class);
		} catch (JsonProcessingException e) {
			log.warn("Communication Trainer: the scenario of the run {} cannot be read", run.getKey());
			return null;
		}
	}

	static String toJson(CommTrainerEvaluation evaluation) throws JsonProcessingException {
		return MAPPER.writeValueAsString(evaluation);
	}

	@Override
	public ConversationAudioStore getAudio(CommTrainerRun run) {
		return runStorage.getAudio(run);
	}

	@Override
	public void deleteRuns(IdentityRef identity, RepositoryEntryRef courseEntry, String subIdent) {
		if (identity == null || courseEntry == null || subIdent == null) {
			return;
		}
		deleteRuns(runDao.loadRunKeys(courseEntry, subIdent, identity), false);
	}

	@Override
	public void deleteRuns(RepositoryEntryRef courseEntry, String subIdent) {
		if (courseEntry == null || subIdent == null) {
			return;
		}
		deleteRuns(runDao.loadRunKeys(courseEntry, subIdent, null), false);
	}

	@Override
	public void deleteRun(CommTrainerRunRef runRef) {
		CommTrainerRun run = runRef == null ? null : runDao.loadByKey(runRef.getKey());
		if (run == null) {
			return;
		}
		deleteRuns(List.of(run.getKey()), true);
		for (CommTrainerRunListener listener : listeners) {
			listener.onRunDeleted(run.getIdentity(), run.getEntry(), run.getSubIdent());
		}
	}

	@Override
	public BigDecimal getEffectivePoints(CommTrainerRun run) {
		return CommTrainerScoring.effectivePoints(run);
	}

	@Override
	public Float getScore(CommTrainerRun run, ModuleConfiguration config) {
		if (!CommTrainerScoring.hasScore(run) || config == null) {
			return null;
		}
		return score(run, config);
	}

	private Float score(CommTrainerRun run, ModuleConfiguration config) {
		// the average needs the rubric that the run was scored with
		List<Criterion> criteria = CommTrainerScoring.isAverage(config) ? criteriaOf(run) : List.of();
		return CommTrainerScoring.score(config, CommTrainerScoring.effectivePoints(run), criteria);
	}

	private List<Criterion> criteriaOf(CommTrainerRun run) {
		CommTrainerScenario scenario = getScenario(run);
		return scenario == null || scenario.criteria() == null ? List.of() : scenario.criteria();
	}

	@Override
	public CommTrainerRun getBestRun(IdentityRef identity, RepositoryEntryRef courseEntry, String subIdent,
			ModuleConfiguration config) {
		if (identity == null || courseEntry == null || subIdent == null || config == null) {
			return null;
		}
		return bestRun(runDao.loadRuns(identity, courseEntry, subIdent), config);
	}

	/**
	 * @param runs The runs, the latest first
	 * @return The run with the highest score, the earlier one of two with
	 *         the same score
	 */
	private CommTrainerRun bestRun(List<CommTrainerRun> runs, ModuleConfiguration config) {
		CommTrainerRun best = null;
		float bestScore = 0.0f;
		for (int i = runs.size(); i-- > 0; ) {
			CommTrainerRun run = runs.get(i);
			if (CommTrainerScoring.hasScore(run)) {
				Float score = score(run, config);
				if (score != null && (best == null || score.floatValue() > bestScore)) {
					best = run;
					bestScore = score.floatValue();
				}
			}
		}
		return best;
	}

	@Override
	public CommTrainerRun setCorrection(CommTrainerRunRef runRef, BigDecimal points, Identity doer) {
		CommTrainerRun run = runRef == null ? null : runDao.loadByKey(runRef.getKey());
		if (run == null || run.getState() != CommTrainerRunState.EVALUATED || run.getPoints() == null) {
			return null;
		}
		if (points == null) {
			run.setCorrectedPoints(null);
			run.setCorrectedBy(null);
			run.setCorrectedDate(null);
		} else {
			BigDecimal min = CommTrainerScoring.minSum(criteriaOf(run));
			if (points.compareTo(min) < 0 || (run.getMaxPoints() != null && points.compareTo(run.getMaxPoints()) > 0)) {
				throw new IllegalArgumentException("Communication Trainer: corrected points out of the range of the run " + run.getKey());
			}
			run.setCorrectedPoints(points.setScale(3, RoundingMode.HALF_UP));
			run.setCorrectedBy(doer);
			run.setCorrectedDate(new Date());
		}
		run = runDao.updateRun(run);
		dbInstance.commit();
		for (CommTrainerRunListener listener : listeners) {
			listener.onRunCorrected(run);
		}
		return run;
	}

	@Override
	public CommTrainerRun widenCoachAccess(CommTrainerRunRef runRef, CommTrainerCoachAccess access, Identity doer) {
		CommTrainerRun run = runRef == null ? null : runDao.loadByKey(runRef.getKey());
		if (run == null || access == null || doer == null || !doer.getKey().equals(run.getIdentity().getKey())
				|| run.getCoachAccess().includes(access)) {
			return null;
		}
		run.setCoachAccess(access);
		run.setAccessWidenedBy(doer);
		run.setAccessWidenedDate(new Date());
		run = runDao.updateRun(run);
		dbInstance.commit();
		for (CommTrainerRunListener listener : listeners) {
			listener.onCoachAccessWidened(run);
		}
		return run;
	}

	@Override
	public boolean canView(IdentityRef viewer, CommTrainerRun run, CommTrainerCoachAccess part,
			CommTrainerCoachRights rights) {
		if (viewer == null || run == null || part == null) {
			return false;
		}
		if (viewer.getKey().equals(run.getIdentity().getKey())) {
			return true;
		}
		// PRIVATE is never a part: the content of a private run stays with the Learner
		if (part == CommTrainerCoachAccess.PRIVATE || run.getCoachAccess() == null
				|| !run.getCoachAccess().includes(part)) {
			return false;
		}
		return isAssessedBy(viewer, run.getIdentity(), run.getEntry(), run.getSubIdent(), rights);
	}

	/**
	 * @return true if the viewer has assessment rights for the Learner, as
	 *         the host checks them
	 */
	private static boolean isAssessedBy(IdentityRef viewer, IdentityRef learner, RepositoryEntryRef courseEntry,
			String subIdent, CommTrainerCoachRights rights) {
		if (rights == null || learner == null || courseEntry == null) {
			return false;
		}
		return rights.isAssessedBy(viewer, learner, courseEntry, subIdent);
	}

	@Override
	public boolean canCorrect(IdentityRef viewer, CommTrainerRun run, CommTrainerCoachRights rights) {
		if (viewer == null || run == null || run.getState() != CommTrainerRunState.EVALUATED || run.getPoints() == null
				|| run.getCoachAccess() == null || !run.getCoachAccess().includes(CommTrainerCoachAccess.EVALUATION)) {
			return false;
		}
		// the right of the assessment tool, also for the own run of a coach, as the assessment form
		return isAssessedBy(viewer, run.getIdentity(), run.getEntry(), run.getSubIdent(), rights);
	}

	@Override
	public CoachRuns getCoachRuns(IdentityRef viewer, IdentityRef learner, RepositoryEntryRef courseEntry,
			String subIdent, CommTrainerCoachRights rights) {
		if (viewer == null || learner == null || courseEntry == null || subIdent == null
				|| !isAssessedBy(viewer, learner, courseEntry, subIdent, rights)) {
			return CoachRuns.none();
		}
		List<CommTrainerRun> visible = new ArrayList<>();
		int privateRuns = 0;
		for (CommTrainerRun run : runDao.loadRuns(learner, courseEntry, subIdent)) {
			if (run.getCoachAccess() != null && run.getCoachAccess().includes(CommTrainerCoachAccess.EVALUATION)) {
				visible.add(run);
			} else {
				privateRuns++;
			}
		}
		return new CoachRuns(visible, privateRuns);
	}

	@Override
	public Map<Long, Long> countCoachRuns(RepositoryEntryRef courseEntry, String subIdent) {
		if (courseEntry == null || subIdent == null) {
			return Map.of();
		}
		return runDao.countRunsByIdentity(courseEntry, subIdent,
				List.of(CommTrainerCoachAccess.EVALUATION, CommTrainerCoachAccess.CONVERSATION));
	}

	@Override
	public boolean canDelete(CommTrainerRun run, IdentityRef doer, String subIdent, ModuleConfiguration config) {
		if (run == null || doer == null || subIdent == null || config == null
				|| !doer.getKey().equals(run.getIdentity().getKey())
				|| run.getCoachAccess() != CommTrainerCoachAccess.PRIVATE
				|| !subIdent.equals(run.getSubIdent())) {
			return false;
		}
		if (CommTrainerScoring.isScoring(config)) {
			// the run that counts stays: the score of the assessment entry comes from it
			CommTrainerRun best = getBestRun(run.getIdentity(), run.getEntry(), subIdent, config);
			return best == null || !best.getKey().equals(run.getKey());
		}
		return true;
	}

	@Override
	public boolean deleteOwnRun(CommTrainerRunRef runRef, IdentityRef doer, String subIdent, ModuleConfiguration config) {
		CommTrainerRun run = runRef == null ? null : runDao.loadByKey(runRef.getKey());
		if (!canDelete(run, doer, subIdent, config)) {
			return false;
		}
		deleteRuns(List.of(run.getKey()), true);
		log.info("Communication Trainer: run {} deleted by its Learner", run.getKey());
		return true;
	}

	/**
	 * Deletes the rows of the runs and their turns, then the folders of the
	 * runs, see the order in the description of the class.
	 *
	 * @param runKeys The keys of the runs
	 * @param commit true to commit before the folders are deleted: only where
	 *        the service owns the transaction
	 */
	private void deleteRuns(List<Long> runKeys, boolean commit) {
		if (runKeys == null || runKeys.isEmpty()) {
			return;
		}
		int deleted = runDao.deleteRuns(runKeys);
		if (commit) {
			dbInstance.commit();
		}
		runStorage.deleteRunFolders(runKeys);
		log.debug("Communication Trainer: {} runs deleted", deleted);
	}

	/**
	 * The runs of the person with their turns and folders. The person is
	 * also removed from the runs of other persons, where they widened the
	 * access or corrected the points: the identity of a deleted person stays
	 * in the database, but the run of another person keeps no trace of it;
	 * the correction itself stays valid. The conversation that runs in a
	 * user session of the person and its temporary audio end with the
	 * sign off that the user deletion does first, see
	 * {@link ConversationRuntime#dispose()}.
	 */
	@Override
	public void deleteUserData(Identity identity, String newDeletedUserName) {
		runDao.removeActor(identity);
		deleteRuns(runDao.loadRunKeys(null, null, identity), true);
	}

	/**
	 * Called on the permanent deletion of the course only, not when it moves
	 * into the trash.
	 */
	@Override
	public boolean deleteRepositoryEntryData(RepositoryEntry re) {
		deleteRuns(runDao.loadRunKeys(re, null, null), false);
		return true;
	}
}
