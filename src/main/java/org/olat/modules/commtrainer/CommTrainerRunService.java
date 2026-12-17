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
package org.olat.modules.commtrainer;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.olat.basesecurity.IdentityRef;
import org.olat.core.id.Identity;
import org.olat.modules.ModuleConfiguration;
import org.olat.modules.commtrainer.manager.ConversationAudioStore;
import org.olat.modules.commtrainer.manager.ConversationRuntime;
import org.olat.modules.commtrainer.model.CommTrainerCoachAccess;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation;
import org.olat.modules.commtrainer.model.CommTrainerRun;
import org.olat.modules.commtrainer.model.CommTrainerRunRef;
import org.olat.modules.commtrainer.model.CommTrainerRunTurn;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.repository.RepositoryEntryRef;

/**
 * The stored runs of the Communication Trainer: one run per conversation of
 * a participant, with its turns, its audio, its evaluation and its points.
 * The run is stored when the outcome of the conversation is final, see
 * {@link ConversationRuntime#claimEnd(boolean)}. The runs are deleted with
 * the person, the course, the course element and the reset of the data of
 * a participant; the export and the copy of a course leave them out.
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public interface CommTrainerRunService {

	/**
	 * Stores the run of a conversation once, if its outcome is final and the
	 * conversation has a target, see {@link ConversationRuntime#getRunTarget()}.
	 * The coach access is the one of the target, read at the start of the
	 * conversation, see {@link org.olat.modules.commtrainer.manager.CommTrainerRunTarget#coachAccess()}; a later
	 * publish of the course element does not change it.
	 * <p>
	 * The end is claimed once ({@link ConversationRuntime#claimEnd(boolean)}),
	 * thus the host takes note of it once, on whatever thread sees the end
	 * first ({@link CommTrainerRunListener#onRunEnded}): in a course an
	 * outcome that counts as an attempt adds one attempt and the status done
	 * to the assessment entry, also if the run cannot be stored; an evaluated
	 * run sets the score of the best run. The view of the Learner needs not
	 * to be open any more.
	 * <p>
	 * The method commits: it runs on the evaluation task too. A failure is
	 * logged and marked on the conversation, it never throws.
	 *
	 * @param conversation The conversation
	 * @param discarding true if the view drops the conversation right after
	 *        this call
	 * @return The stored run, <code>null</code> if nothing was stored
	 */
	public CommTrainerRun storeRun(ConversationRuntime conversation, boolean discarding);

	public CommTrainerRun getRun(Long key);

	/**
	 * @param conversationId The ID of the conversation
	 * @return The run that stores the conversation, <code>null</code> if none
	 */
	public CommTrainerRun getRunOfConversation(String conversationId);

	/**
	 * @return The runs of the person in the course element, the latest first
	 */
	public List<CommTrainerRun> getRuns(IdentityRef identity, RepositoryEntryRef courseEntry, String subIdent);

	/**
	 * @return The number of runs of the person in the course element that
	 *         count as an attempt
	 */
	public long countAttempts(IdentityRef identity, RepositoryEntryRef courseEntry, String subIdent);

	/**
	 * @return The turns of the run in the order of the conversation
	 */
	public List<CommTrainerRunTurn> getTurns(CommTrainerRunRef run);

	/**
	 * @return The evaluation of the run, <code>null</code> for a run without one
	 */
	public CommTrainerEvaluation getEvaluation(CommTrainerRun run);

	/**
	 * @return The scenario that the run was played and scored with,
	 *         <code>null</code> if it cannot be read
	 */
	public CommTrainerScenario getScenario(CommTrainerRun run);

	/**
	 * @return The audio of the run, read only
	 */
	public ConversationAudioStore getAudio(CommTrainerRun run);

	/**
	 * Deletes the runs of a person in a course element, with their audio:
	 * the reset of the data of a participant.
	 */
	public void deleteRuns(IdentityRef identity, RepositoryEntryRef courseEntry, String subIdent);

	/**
	 * Deletes all runs of a course element, with their audio.
	 */
	public void deleteRuns(RepositoryEntryRef courseEntry, String subIdent);

	/**
	 * Deletes one run with its audio, then tells the host
	 * ({@link CommTrainerRunListener#onRunDeleted}). In a course with the
	 * score on, the assessment entry gets the score of the best run that is
	 * left; without a run with points left it keeps its score and passed.
	 */
	public void deleteRun(CommTrainerRunRef run);

	/**
	 * @return The points that count: the correction of a coach if there is
	 *         one, else the points of the AI. <code>null</code> for a run
	 *         without evaluation.
	 */
	public BigDecimal getEffectivePoints(CommTrainerRun run);

	/**
	 * @param run The run
	 * @param config The configuration of the trainer, it sets the score
	 * @return The score of the run with the settings of the trainer,
	 *         <code>null</code> for a run without score
	 */
	public Float getScore(CommTrainerRun run, ModuleConfiguration config);

	/**
	 * The best run of the person: the evaluated run with the highest score,
	 * the earlier one of two with the same score. A run without evaluation
	 * has no score.
	 *
	 * @param subIdent The sub ident of the trainer
	 * @param config The configuration of the trainer, it sets the score
	 * @return The best run, <code>null</code> without an evaluated run
	 */
	public CommTrainerRun getBestRun(IdentityRef identity, RepositoryEntryRef courseEntry, String subIdent,
			ModuleConfiguration config);

	/**
	 * Sets or removes the correction of the points of an evaluated run, then
	 * tells the host ({@link CommTrainerRunListener#onRunCorrected}): in a
	 * course the score of the best run is updated.
	 *
	 * @param run The run
	 * @param points The corrected points, the sum of the rubric between the
	 *        lowest points of the rubric and the most points of the run;
	 *        <code>null</code> removes the correction
	 * @param doer The coach
	 * @return The run, <code>null</code> if the run does not exist or has no evaluation
	 * @throws IllegalArgumentException for points out of the range of the run
	 */
	public CommTrainerRun setCorrection(CommTrainerRunRef run, BigDecimal points, Identity doer);

	/**
	 * The Learner widens what the coaches see of one of the own runs, only
	 * upward ({@link CommTrainerCoachAccess#includes(CommTrainerCoachAccess)}),
	 * then tells the host ({@link CommTrainerRunListener#onCoachAccessWidened}).
	 *
	 * @param run The run
	 * @param access The new access
	 * @param doer The Learner, the person of the run
	 * @return The run with the new access, <code>null</code> if nothing
	 *         changed: another person, not upward, or no such run
	 */
	public CommTrainerRun widenCoachAccess(CommTrainerRunRef run, CommTrainerCoachAccess access, Identity doer);

	/**
	 * The one check of every list, detail and audio request of a stored run.
	 * The Learner of the run sees all of it. Any other person needs both:
	 * assessment rights for the Learner, checked by the host (in a course as
	 * the assessment tool checks them: the course coaches their
	 * participants, the group and curriculum coaches their members, owners
	 * and administrators all), and an access of the run that includes the
	 * requested part.
	 *
	 * @param viewer The person who wants to see the run
	 * @param run The run, can be <code>null</code>
	 * @param part {@link CommTrainerCoachAccess#EVALUATION} for the
	 *        evaluation and the points, {@link CommTrainerCoachAccess#CONVERSATION}
	 *        for the turns and the audio
	 * @param rights The assessment rights of the viewer in the host of the
	 *        run, <code>null</code> for none
	 * @return true if the viewer may see the part
	 */
	public boolean canView(IdentityRef viewer, CommTrainerRun run, CommTrainerCoachAccess part,
			CommTrainerCoachRights rights);

	/**
	 * A coach corrects the points of an evaluated run that the coaches may
	 * see: the assessment rights for the Learner, as the assessment form.
	 * Also for the own run of a person who is coach and participant, as the
	 * assessment form allows it.
	 *
	 * @param rights The assessment rights of the viewer, <code>null</code> for none
	 * @return true if the viewer may correct the points of the run
	 */
	public boolean canCorrect(IdentityRef viewer, CommTrainerRun run, CommTrainerCoachRights rights);

	/**
	 * The runs of a Learner that a coach may see, the newest first, and the
	 * number of the private runs, without their data: the attempts of the
	 * assessment entry add up.
	 *
	 * @return The runs, empty without assessment rights for the Learner
	 */
	public CoachRuns getCoachRuns(IdentityRef viewer, IdentityRef learner, RepositoryEntryRef courseEntry,
			String subIdent, CommTrainerCoachRights rights);

	/**
	 * @return The number of the runs of each Learner of the course element
	 *         that coaches may see (not private), by the key of the identity
	 */
	public Map<Long, Long> countCoachRuns(RepositoryEntryRef courseEntry, String subIdent);

	/**
	 * The Learner deletes an own run only while no coach has access to it:
	 * a private run, and with the score on not the run that counts.
	 *
	 * @param subIdent The sub ident of the trainer of the list
	 * @param config The configuration of the trainer, for the score
	 * @return true if the person may delete the run
	 */
	public boolean canDelete(CommTrainerRun run, IdentityRef doer, String subIdent, ModuleConfiguration config);

	/**
	 * Deletes an own run of the Learner after the check of
	 * {@link #canDelete(CommTrainerRun, IdentityRef, String, ModuleConfiguration)}.
	 * The attempts of the assessment entry stay.
	 *
	 * @return true if the run is deleted
	 */
	public boolean deleteOwnRun(CommTrainerRunRef run, IdentityRef doer, String subIdent, ModuleConfiguration config);

	/**
	 * @param runs The runs that a coach may see, the newest first
	 * @param privateRuns The number of the private runs of the Learner
	 */
	public record CoachRuns(List<CommTrainerRun> runs, int privateRuns) {

		public static CoachRuns none() {
			return new CoachRuns(List.of(), 0);
		}
	}

}
