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
package org.olat.modules.commtrainer.model;

import java.math.BigDecimal;
import java.util.Date;

import org.olat.core.id.CreateInfo;
import org.olat.core.id.Identity;
import org.olat.core.id.ModifiedInfo;
import org.olat.repository.RepositoryEntry;

/**
 * One stored conversation of a Learner in a course element of the type
 * Communication Trainer: how it ended, the evaluation, the points, the copy
 * of the scenario that it was played and scored with, and what the coaches
 * see of it. The turns are {@link CommTrainerRunTurn}s, the audio of the
 * spoken turns lies in the folder of the run.
 * <p>
 * The evaluation and the scenario are JSON, see
 * <code>CommTrainerRunService</code>: the lists and the queries use the
 * columns, never the JSON.
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public interface CommTrainerRun extends CommTrainerRunRef, CreateInfo, ModifiedInfo {

	public Identity getIdentity();

	public RepositoryEntry getEntry();

	/**
	 * @return The ident of the course element
	 */
	public String getSubIdent();

	/**
	 * @return The id of the conversation, unique
	 */
	public String getConversationId();

	public Date getStart();

	public Date getEnd();

	/**
	 * @return The end reason of the conversation, <code>null</code> for a
	 *         discarded conversation
	 */
	public CommTrainerEndReason getEndReason();

	public CommTrainerRunState getState();

	public CommTrainerMedium getMedium();

	/**
	 * @return true if the run counts as an attempt, see
	 *         {@link CommTrainerRunState#isAttempt()}
	 */
	public boolean isAttempt();

	/**
	 * @return The number of the counted Learner turns
	 */
	public int getLearnerTurns();

	public CommTrainerCoachAccess getCoachAccess();

	public void setCoachAccess(CommTrainerCoachAccess coachAccess);

	/**
	 * @return The person who widened the access of the coaches, <code>null</code>
	 *         if the access is the one of the end of the run
	 */
	public Identity getAccessWidenedBy();

	public void setAccessWidenedBy(Identity identity);

	public Date getAccessWidenedDate();

	public void setAccessWidenedDate(Date date);

	/**
	 * @return The points of the evaluation, the sum of the weighted values of
	 *         the rated criteria; <code>null</code> for a run without evaluation
	 */
	public BigDecimal getPoints();

	/**
	 * @return The most points of the criteria that the run was scored with,
	 *         <code>null</code> for a run without evaluation
	 */
	public BigDecimal getMaxPoints();

	/**
	 * @return The points that a coach set instead of the points of the
	 *         evaluation, <code>null</code> without a correction
	 */
	public BigDecimal getCorrectedPoints();

	public void setCorrectedPoints(BigDecimal points);

	public Identity getCorrectedBy();

	public void setCorrectedBy(Identity identity);

	public Date getCorrectedDate();

	public void setCorrectedDate(Date date);

	public String getScenarioTitle();

	/**
	 * @return The hash of the instructions of the scenario, see
	 *         <code>CommTrainerConfig.CONFIG_KEY_SCENARIO_HASH</code>
	 */
	public String getScenarioHash();

	/**
	 * @return The version of the prompt templates, see
	 *         <code>CommTrainerInstructionCompiler.TEMPLATE_VERSION</code>
	 */
	public String getTemplateVersion();

	/**
	 * @return The evaluation as JSON, <code>null</code> for a run without evaluation
	 */
	public String getEvaluation();

	/**
	 * @return The scenario of the conversation as JSON, with the criteria
	 *         that the run was scored with
	 */
	public String getScenario();

}
