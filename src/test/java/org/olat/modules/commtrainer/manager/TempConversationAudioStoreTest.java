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

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.olat.core.util.FileUtils;
import org.olat.modules.commtrainer.manager.ConversationAudioStore.AudioPart;

/**
 * The temporary audio store of a conversation: order, names without input,
 * the limit (fail closed), the delete and the leftovers.
 *
 * Initial date: 2026-12-01<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class TempConversationAudioStoreTest {

	private static final byte[] WEBM = { 0x1A, 0x45, (byte)0xDF, (byte)0xA3, 1, 2, 3 };
	private static final byte[] MP3 = { (byte)0xFF, (byte)0xFB, (byte)0x90, 0x64, 1, 2, 3 };

	private Path root;

	@Before
	public void createRoot() throws IOException {
		root = Files.createTempDirectory("ct-audio");
	}

	@After
	public void deleteRoot() {
		FileUtils.deleteDirsAndFiles(root.toFile(), true, true);
	}

	@Test
	public void put_partsInTurnOrder_namesFromTurnAndSpeakerOnly() throws IOException {
		TempConversationAudioStore store = new TempConversationAudioStore(root);
		assertThat(store.getFolder()).as("no folder before the first part").isNull();

		assertThat(store.put(3, SIMULATED_PERSON, MP3, "audio/mpeg")).isTrue();
		assertThat(store.put(2, LEARNER, WEBM, "audio/webm")).isTrue();

		assertThat(store.parts()).extracting(AudioPart::turnNumber, AudioPart::speaker, AudioPart::contentType, AudioPart::size)
			.containsExactly(org.assertj.core.groups.Tuple.tuple(2, LEARNER, "audio/webm", 7L),
					org.assertj.core.groups.Tuple.tuple(3, SIMULATED_PERSON, "audio/mpeg", 7L));
		try (Stream<Path> files = Files.list(store.getFolder())) {
			assertThat(files.map(f -> f.getFileName().toString()).sorted().toList())
				.containsExactly("002-learner.webm", "003-person.mp3");
		}
		assertThat(store.getFolder().getParent()).isEqualTo(root);
		try (InputStream in = store.open(store.parts().get(0))) {
			assertThat(in.readAllBytes()).isEqualTo(WEBM);
		}
	}

	@Test
	public void put_refused() {
		TempConversationAudioStore store = new TempConversationAudioStore(root);

		assertThat(store.put(2, LEARNER, WEBM, "text/html")).as("unknown type").isFalse();
		assertThat(store.put(2, LEARNER, WEBM, "audio/webm;codecs=opus")).as("type with parameters").isFalse();
		assertThat(store.put(2, FACILITATOR, WEBM, "audio/webm")).as("Facilitator").isFalse();
		assertThat(store.put(0, LEARNER, WEBM, "audio/webm")).as("no turn").isFalse();
		assertThat(store.put(2, LEARNER, new byte[0], "audio/webm")).as("empty").isFalse();
		assertThat(store.put(2, LEARNER, WEBM, "audio/webm")).isTrue();
		assertThat(store.put(2, SIMULATED_PERSON, MP3, "audio/mpeg")).as("second part of a turn").isFalse();
		assertThat(store.parts()).hasSize(1);
	}

	/**
	 * Fail closed: the part over the limit and all later parts are not stored.
	 */
	@Test
	public void put_overTheLimit_closesTheStore() {
		TempConversationAudioStore store = new TempConversationAudioStore(root);
		byte[] large = new byte[(int)(TempConversationAudioStore.MAX_TOTAL_BYTES - 10)];
		large[0] = 0x1A;

		assertThat(store.put(2, LEARNER, large, "audio/webm")).isTrue();
		assertThat(store.put(3, SIMULATED_PERSON, MP3, "audio/mpeg")).isTrue();
		assertThat(store.put(4, LEARNER, WEBM, "audio/webm")).as("over the limit").isFalse();
		assertThat(store.put(5, SIMULATED_PERSON, new byte[] { 1 }, "audio/mpeg")).as("closed").isFalse();
		assertThat(store.parts()).extracting(AudioPart::turnNumber).containsExactly(2, 3);
	}

	@Test
	public void delete_removesTheFolder_noPartAfterwards() throws IOException {
		TempConversationAudioStore store = new TempConversationAudioStore(root);
		store.put(2, LEARNER, WEBM, "audio/webm");
		Path folder = store.getFolder();
		AudioPart part = store.parts().get(0);

		store.delete();

		assertThat(folder).doesNotExist();
		assertThat(store.parts()).isEmpty();
		assertThat(store.put(3, SIMULATED_PERSON, MP3, "audio/mpeg")).as("a late synthesis").isFalse();
		try (Stream<Path> files = Files.list(root)) {
			assertThat(files).as("no new folder").isEmpty();
		}
		try {
			store.open(part).close();
			org.junit.Assert.fail("a deleted part cannot be read");
		} catch (IOException e) {
			// expected
		}
	}

	@Test
	public void deleteLeftovers_onlyOldFolders() throws IOException {
		Path old = Files.createDirectory(root.resolve("old"));
		Files.write(old.resolve("002-learner.webm"), WEBM);
		Files.setLastModifiedTime(old, FileTime.from(Instant.now().minus(Duration.ofDays(2))));
		Path young = Files.createDirectory(root.resolve("young"));

		int deleted = TempConversationAudioStore.deleteLeftovers(root, TempConversationAudioStore.LEFTOVER_AGE);

		assertThat(deleted).isEqualTo(1);
		assertThat(old).doesNotExist();
		assertThat(young).exists();
		assertThat(TempConversationAudioStore.deleteLeftovers(root.resolve("missing"), Duration.ofDays(1))).isZero();
	}

	@Test
	public void runtime_spokenTurnKeepsItsRecording_discardAndDisposeDelete() {
		ConversationRuntime runtime = new ConversationRuntime(
				new org.olat.modules.commtrainer.model.CommTrainerSession(
						CommTrainerTestScenarios.activeListening(), 1), List.of(), new TempConversationAudioStore(root));

		assertThat(runtime.addSpokenLearnerTurn("Guten Tag", false, WEBM, "audio/webm")).isTrue();
		int learnerTurn = runtime.getTurns().get(runtime.getTurns().size() - 1).number();
		assertThat(runtime.getAudio().parts()).extracting(AudioPart::turnNumber).containsExactly(learnerTurn);
		// waiting for the reply: no second Learner turn, no second recording
		assertThat(runtime.addSpokenLearnerTurn("Nochmals", false, WEBM, "audio/webm")).isFalse();
		assertThat(runtime.getAudio().parts()).hasSize(1);

		runtime.discard();
		assertThat(runtime.getAudio().parts()).isEmpty();

		ConversationRuntime second = new ConversationRuntime(
				new org.olat.modules.commtrainer.model.CommTrainerSession(
						CommTrainerTestScenarios.activeListening(), 1), List.of(), new TempConversationAudioStore(root));
		second.addSpokenLearnerTurn("Guten Tag", false, WEBM, "audio/webm");
		second.dispose();
		assertThat(second.getAudio().parts()).isEmpty();
		assertThat(second.isDiscarded()).isTrue();
	}
}
