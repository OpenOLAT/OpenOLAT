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

import java.util.Date;

import org.olat.core.id.CreateInfo;

/**
 * One turn of a stored run, in the order of the conversation. A hint of the
 * Facilitator has the number of the turn before it: the position orders the
 * turns.
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public interface CommTrainerRunTurn extends CreateInfo {

	public Long getKey();

	public CommTrainerRunRef getRun();

	/**
	 * @return The position in the conversation, starting with 0
	 */
	public int getPosition();

	/**
	 * @return The number of the turn in the transcript
	 */
	public int getNumber();

	public CommTrainerSpeaker getSpeaker();

	/**
	 * @return The category of the turn, see {@link CommTrainerTurn}, <code>null</code> for none
	 */
	public String getCategory();

	/**
	 * @return true for a turn of the Learner or of the Simulated person that does not count, see
	 *         {@link CommTrainerTurn#isUncounted()}
	 */
	public boolean isUncounted();

	/**
	 * @return The subject of an e-mail, <code>null</code> in a chat
	 */
	public String getSubject();

	public String getText();

	/**
	 * @return The time of the turn
	 */
	public Date getTime();

	/**
	 * @return The name of the audio file of the turn in the folder of the run,
	 *         <code>null</code> for a turn without audio
	 */
	public String getAudioFile();

	/**
	 * @return The turn as the conversation has it
	 */
	public CommTrainerTurn toTurn();

}
