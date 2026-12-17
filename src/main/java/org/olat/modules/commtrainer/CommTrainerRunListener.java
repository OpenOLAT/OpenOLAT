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

import org.olat.core.id.Identity;
import org.olat.modules.commtrainer.manager.CommTrainerRunTarget;
import org.olat.modules.commtrainer.model.CommTrainerRun;
import org.olat.modules.commtrainer.model.CommTrainerRunState;
import org.olat.repository.RepositoryEntry;

/**
 * A host of the Communication Trainer takes note of the changes of the runs,
 * in a course the assessment of the course element: the attempts, the
 * status, the score and passed. Every Spring bean that implements the
 * interface is called by {@link CommTrainerRunService}, on the thread of
 * the change, after the change is committed. A listener handles its own
 * transaction and its own failures: the service never throws because of a
 * listener.
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public interface CommTrainerRunListener {

	/**
	 * The end of a conversation with a target is claimed, once per
	 * conversation, see {@link CommTrainerRunService#storeRun}. Called also
	 * if the run cannot be stored.
	 *
	 * @param conversationId The ID of the conversation
	 * @param target The Learner and the place of the run
	 * @param state The outcome of the conversation
	 * @param run The stored run, <code>null</code> if it cannot be stored
	 */
	default void onRunEnded(String conversationId, CommTrainerRunTarget target, CommTrainerRunState state,
			CommTrainerRun run) {
		//
	}

	/**
	 * One run was deleted with {@link CommTrainerRunService#deleteRun}. Today
	 * the only caller of that method is the course: a conversation that ends
	 * after its course element was deleted and the course published leaves no
	 * run. The own deletion of the Learner
	 * ({@link CommTrainerRunService#deleteOwnRun}) and the bulk deletions
	 * ({@code deleteRuns}) call no listener.
	 *
	 * @param learner The Learner of the deleted run
	 * @param entry The repository entry of the run
	 * @param subIdent The sub ident of the run
	 */
	default void onRunDeleted(Identity learner, RepositoryEntry entry, String subIdent) {
		//
	}

	/**
	 * A coach set or removed the correction of the points of a run, see
	 * {@link CommTrainerRunService#setCorrection}.
	 *
	 * @param run The run with the new correction
	 */
	default void onRunCorrected(CommTrainerRun run) {
		//
	}

	/**
	 * The Learner widened the access of the coaches to a run, see
	 * {@link CommTrainerRunService#widenCoachAccess}.
	 *
	 * @param run The run with the new access
	 */
	default void onCoachAccessWidened(CommTrainerRun run) {
		//
	}
}
