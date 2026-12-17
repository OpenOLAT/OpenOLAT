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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.olat.core.util.StringHelper;
import org.olat.modules.commtrainer.manager.ConversationAudioStore.AudioPart;
import org.olat.modules.commtrainer.model.CommTrainerSpeaker;
import org.olat.modules.commtrainer.model.CommTrainerTurn;

/**
 * The playlist of the audio of a conversation: the stored parts of the
 * turns that count, in the order of the conversation. A spoken Learner turn
 * that was not understood and the reply that asks back are not in it, nor
 * is a part whose turn is not in the conversation. The index of an entry
 * addresses the part in the mapper; the playlist file
 * (<code>conversation.m3u</code>, extended M3U) names the parts by their
 * index, relative to the playlist.
 *
 * Initial date: 2026-12-01<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class ConversationAudioPlaylist {

	public static final String FILE_NAME = "conversation.m3u";
	/** The path of a part relative to the playlist, followed by the index */
	public static final String PART_PATH = "part/";

	private final List<Entry> entries;
	private final Map<Integer, Integer> indexByTurn = new HashMap<>();

	private ConversationAudioPlaylist(List<Entry> entries) {
		this.entries = List.copyOf(entries);
		for (Entry entry : this.entries) {
			indexByTurn.put(Integer.valueOf(entry.part().turnNumber()), Integer.valueOf(entry.index()));
		}
	}

	/**
	 * @param parts The parts of the store, in the order of the turn numbers
	 * @param turns The turns of the conversation
	 * @return The playlist of the parts of the turns that count
	 */
	public static ConversationAudioPlaylist of(List<AudioPart> parts, List<CommTrainerTurn> turns) {
		Map<Integer, CommTrainerTurn> byNumber = new HashMap<>();
		if (turns != null) {
			for (CommTrainerTurn turn : turns) {
				if (turn != null && turn.speaker() != CommTrainerSpeaker.FACILITATOR) {
					byNumber.put(Integer.valueOf(turn.number()), turn);
				}
			}
		}
		List<Entry> entries = new ArrayList<>();
		if (parts != null) {
			for (AudioPart part : parts) {
				CommTrainerTurn turn = byNumber.get(Integer.valueOf(part.turnNumber()));
				if (turn != null && turn.speaker() == part.speaker() && !turn.isUncounted()
						&& StringHelper.containsNonWhitespace(turn.text())) {
					entries.add(new Entry(entries.size(), part));
				}
			}
		}
		return new ConversationAudioPlaylist(entries);
	}

	/**
	 * @return An empty playlist
	 */
	public static ConversationAudioPlaylist empty() {
		return new ConversationAudioPlaylist(List.of());
	}

	public List<Entry> getEntries() {
		return entries;
	}

	public boolean isEmpty() {
		return entries.isEmpty();
	}

	/**
	 * @return true if a spoken Learner turn that counts has its recording:
	 *         only then the end view offers the replay and the audio download
	 */
	public boolean hasSpokenTurn() {
		return entries.stream().anyMatch(e -> e.part().speaker() == CommTrainerSpeaker.LEARNER);
	}

	/**
	 * @param turnNumber The number of a turn
	 * @return The index of the part of the turn, -1 if the turn has none
	 */
	public int indexOf(int turnNumber) {
		Integer index = indexByTurn.get(Integer.valueOf(turnNumber));
		return index == null ? -1 : index.intValue();
	}

	/**
	 * @param index The index of a request, untrusted
	 * @return The entry, <code>null</code> if the index is out of bounds
	 */
	public Entry get(int index) {
		return index >= 0 && index < entries.size() ? entries.get(index) : null;
	}

	/**
	 * @param learnerTitle The title of a part of the Learner
	 * @param personTitle The title of a part of the Simulated person
	 * @return The playlist as extended M3U, one relative URL per part
	 */
	public String toM3u(String learnerTitle, String personTitle) {
		StringBuilder sb = new StringBuilder(64 + entries.size() * 48);
		sb.append("#EXTM3U\n");
		for (Entry entry : entries) {
			String title = entry.part().speaker() == CommTrainerSpeaker.LEARNER ? learnerTitle : personTitle;
			sb.append("#EXTINF:-1,").append(entry.index() + 1).append(". ").append(oneLine(title)).append('\n')
				.append(PART_PATH).append(entry.index()).append('\n');
		}
		return sb.toString();
	}

	/**
	 * @return The text without line breaks and control characters: a title
	 *         cannot add a line to the playlist
	 */
	static String oneLine(String text) {
		if (text == null) {
			return "";
		}
		return text.replaceAll("[\\p{Cntrl}\\u2028\\u2029\\u0085]+", " ").trim();
	}

	/**
	 * @param index The position in the playlist, from 0
	 * @param part The stored part
	 */
	public record Entry(int index, AudioPart part) {
		//
	}
}
