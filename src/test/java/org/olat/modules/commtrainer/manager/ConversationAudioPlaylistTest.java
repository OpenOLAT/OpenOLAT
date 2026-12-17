/**
 * <a href="https://www.openolat.org">
 * OpenOlat - Online Learning and Training</a><br>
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
import static org.olat.modules.commtrainer.model.CommTrainerSpeaker.FACILITATOR;
import static org.olat.modules.commtrainer.model.CommTrainerSpeaker.LEARNER;
import static org.olat.modules.commtrainer.model.CommTrainerSpeaker.SIMULATED_PERSON;

import java.util.List;

import org.junit.Test;
import org.olat.modules.commtrainer.manager.ConversationAudioStore.AudioPart;
import org.olat.modules.commtrainer.model.CommTrainerTurn;

/**
 * The playlist: the parts of the turns that count, in conversation order;
 * the "has spoken turn" rule; the M3U file.
 *
 * Initial date: 2026-12-01<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class ConversationAudioPlaylistTest {

	private static final List<CommTrainerTurn> TURNS = List.of(
			new CommTrainerTurn(1, SIMULATED_PERSON, "Opening", null),
			new CommTrainerTurn(2, LEARNER, "Hm", CommTrainerTurn.CATEGORY_UNCOUNTED),
			new CommTrainerTurn(3, SIMULATED_PERSON, "Wie bitte?", CommTrainerTurn.CATEGORY_UNCOUNTED),
			new CommTrainerTurn(4, LEARNER, "Was ist passiert?", null),
			new CommTrainerTurn(5, SIMULATED_PERSON, "Das Gesuch.", null),
			new CommTrainerTurn(5, FACILITATOR, "Hinweis", CommTrainerTurn.CATEGORY_HINT),
			new CommTrainerTurn(6, LEARNER, "Getippt", null),
			new CommTrainerTurn(7, SIMULATED_PERSON, "Antwort", null));

	@Test
	public void of_countedTurnsInOrder_uncountedExcluded() {
		ConversationAudioPlaylist playlist = ConversationAudioPlaylist.of(List.of(part(1, SIMULATED_PERSON), part(2, LEARNER),
				part(3, SIMULATED_PERSON), part(4, LEARNER), part(5, SIMULATED_PERSON), part(7, SIMULATED_PERSON)), TURNS);

		assertThat(playlist.getEntries()).extracting(e -> e.part().turnNumber()).containsExactly(1, 4, 5, 7);
		assertThat(playlist.indexOf(4)).isEqualTo(1);
		assertThat(playlist.indexOf(2)).as("uncounted").isEqualTo(-1);
		assertThat(playlist.indexOf(6)).as("typed").isEqualTo(-1);
		assertThat(playlist.hasSpokenTurn()).isTrue();
		assertThat(playlist.get(3).part().turnNumber()).isEqualTo(7);
		assertThat(playlist.get(4)).isNull();
		assertThat(playlist.get(-1)).isNull();
	}

	@Test
	public void of_partOfAnotherSpeakerOrUnknownTurn_excluded() {
		ConversationAudioPlaylist playlist = ConversationAudioPlaylist.of(List.of(part(4, SIMULATED_PERSON), part(9, LEARNER)),
				TURNS);

		assertThat(playlist.isEmpty()).isTrue();
	}

	/**
	 * Only a spoken Learner turn that counts opens the replay: replies alone
	 * (a typed conversation in the voice mode) or an uncounted recording do not.
	 */
	@Test
	public void hasSpokenTurn() {
		assertThat(ConversationAudioPlaylist.of(List.of(part(1, SIMULATED_PERSON), part(5, SIMULATED_PERSON)), TURNS)
				.hasSpokenTurn()).isFalse();
		assertThat(ConversationAudioPlaylist.of(List.of(part(2, LEARNER), part(3, SIMULATED_PERSON)), TURNS)
				.hasSpokenTurn()).isFalse();
		assertThat(ConversationAudioPlaylist.of(List.of(part(4, LEARNER)), TURNS).hasSpokenTurn()).isTrue();
		assertThat(ConversationAudioPlaylist.empty().hasSpokenTurn()).isFalse();
	}

	@Test
	public void toM3u_relativePartUrls_titlesOnOneLine() {
		ConversationAudioPlaylist playlist = ConversationAudioPlaylist.of(List.of(part(1, SIMULATED_PERSON), part(4, LEARNER)),
				TURNS);

		String m3u = playlist.toM3u("Anna\nMuster\r\n#EXTINF:-1,x", "Robin");

		assertThat(m3u).isEqualTo("#EXTM3U\n#EXTINF:-1,1. Robin\npart/0\n#EXTINF:-1,2. Anna Muster #EXTINF:-1,x\npart/1\n");
		assertThat(ConversationAudioPlaylist.empty().toM3u("A", "B")).isEqualTo("#EXTM3U\n");
	}

	private static AudioPart part(int turn, org.olat.modules.commtrainer.model.CommTrainerSpeaker speaker) {
		return new AudioPart(turn, speaker, speaker == LEARNER ? "audio/webm" : "audio/mpeg", 100);
	}
}
