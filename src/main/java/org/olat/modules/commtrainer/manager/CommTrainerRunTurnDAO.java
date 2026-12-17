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

import java.util.Date;
import java.util.List;

import org.olat.core.commons.persistence.DB;
import org.olat.modules.commtrainer.model.CommTrainerRun;
import org.olat.modules.commtrainer.model.CommTrainerRunRef;
import org.olat.modules.commtrainer.model.CommTrainerRunTurn;
import org.olat.modules.commtrainer.model.CommTrainerRunTurnImpl;
import org.olat.modules.commtrainer.model.CommTrainerTurn;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * The turns of the runs of the Communication Trainer, table
 * <code>o_ctr_run_turn</code>.
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
@Service
public class CommTrainerRunTurnDAO {

	@Autowired
	private DB dbInstance;

	/**
	 * @param run The run
	 * @param position The position of the turn in the conversation, from 0
	 * @param turn The turn
	 * @param audioFile The name of the audio file in the folder of the run,
	 *        <code>null</code> for a turn without audio
	 * @return The stored turn
	 */
	public CommTrainerRunTurn createTurn(CommTrainerRun run, int position, CommTrainerTurn turn, String audioFile) {
		CommTrainerRunTurnImpl stored = new CommTrainerRunTurnImpl();
		stored.setCreationDate(new Date());
		stored.setRun(run);
		stored.setPosition(position);
		stored.setNumber(turn.number());
		stored.setSpeaker(turn.speaker());
		stored.setCategory(turn.category());
		stored.setUncounted(turn.isUncounted());
		stored.setSubject(turn.subject());
		stored.setText(turn.text());
		stored.setTime(turn.time() == null ? null : Date.from(turn.time()));
		stored.setAudioFile(audioFile);
		dbInstance.getCurrentEntityManager().persist(stored);
		return stored;
	}

	/**
	 * @return The turns of the run in the order of the conversation
	 */
	public List<CommTrainerRunTurn> loadTurns(CommTrainerRunRef run) {
		String query = "select turn from commtrainerrunturn as turn where turn.run.key=:runKey order by turn.position asc";
		return dbInstance.getCurrentEntityManager()
				.createQuery(query, CommTrainerRunTurn.class)
				.setParameter("runKey", run.getKey())
				.getResultList();
	}
}
