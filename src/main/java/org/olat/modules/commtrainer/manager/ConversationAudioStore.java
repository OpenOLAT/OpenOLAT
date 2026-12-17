/**
 * <a href="http://www.openolat.org">
 * OpenOLAT - Online Learning and Training</a><br>
 * <p>
 * Licensed under the Apache License, Version 2.0 (the "License"); <br>
 * you may not use this file except in compliance with the License.<br>
 * You may obtain a copy of the License at the
 * <a href="http://www.apache.org/licenses/LICENSE-2.0">Apache homepage</a>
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

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import org.olat.modules.commtrainer.model.CommTrainerSpeaker;

/**
 * The audio parts of one conversation: the recording of each spoken Learner
 * turn as uploaded and the audio of each reply of the Simulated person as
 * the speech service returned it. One part per turn, addressed by the turn
 * number; the store never takes a name or a path from a request.
 * <p>
 * Two implementations:
 * <ul>
 * <li>{@link TempConversationAudioStore}: a temporary folder that lives as
 * long as the running conversation. The conversation writes its parts
 * there.</li>
 * <li>{@link StoredConversationAudioStore}: the folder of a stored run
 * ({@link CommTrainerRunStorage}), read only. When the run is stored, the
 * parts of the temporary store are copied there.</li>
 * </ul>
 * <p>
 * Implementations are thread safe: the upload, the synthesis and the mapper
 * use the store on their own threads. A failed or refused write never fails
 * the conversation: the part is missing, the conversation goes on.
 *
 * Initial date: 2026-12-01<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public interface ConversationAudioStore {

	/**
	 * Stores the audio of a turn. No effect after {@link #delete()}, for a
	 * turn that has a part already, for an unknown type, and when the part
	 * does not fit in the limit of the store.
	 *
	 * @param turnNumber The number of the turn, 1 or more
	 * @param speaker The Learner or the Simulated person
	 * @param data The audio, its type checked by its first bytes
	 * @param contentType The type of the audio without parameters
	 * @return true if the part is stored
	 */
	boolean put(int turnNumber, CommTrainerSpeaker speaker, byte[] data, String contentType);

	/**
	 * @return The stored parts in the order of the turn numbers
	 */
	List<AudioPart> parts();

	/**
	 * @param part A part of {@link #parts()}
	 * @return The audio of the part, the caller closes it
	 * @throws IOException If the part cannot be read
	 */
	InputStream open(AudioPart part) throws IOException;

	/**
	 * Deletes all parts. The store takes no part afterwards.
	 */
	void delete();

	/**
	 * @param turnNumber The number of the turn
	 * @param speaker The speaker of the turn
	 * @param contentType The type of the audio, as stored
	 * @param size The size in bytes
	 */
	record AudioPart(int turnNumber, CommTrainerSpeaker speaker, String contentType, long size) {
		//
	}
}
