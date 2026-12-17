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

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.olat.core.util.FileUtils;
import org.olat.modules.commtrainer.manager.ConversationAudioStore.AudioPart;
import org.olat.modules.commtrainer.model.CommTrainerRunRef;
import org.olat.modules.commtrainer.model.CommTrainerSpeaker;

/**
 * The folder of a run: derived from the key with a bucket of three digits,
 * emptied before a new run writes into it, deleted with the run. Plain unit
 * test with a folder of its own.
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerRunStorageTest {

	private static final byte[] WEBM = { 0x1A, 0x45, (byte)0xDF, (byte)0xA3, 1, 2, 3 };

	private Path root;
	private Path tempRoot;
	private CommTrainerRunStorage storage;

	@Before
	public void createRoot() throws IOException {
		root = Files.createTempDirectory("ct-runs");
		tempRoot = Files.createTempDirectory("ct-audio");
		storage = new CommTrainerRunStorage();
		storage.setTestRoot(root);
	}

	@After
	public void deleteRoot() {
		FileUtils.deleteDirsAndFiles(root.toFile(), true, true);
		FileUtils.deleteDirsAndFiles(tempRoot.toFile(), true, true);
	}

	@Test
	public void bucket_keyModulo1000WithThreeDigits() {
		assertThat(CommTrainerRunStorage.bucket(Long.valueOf(5))).isEqualTo("005");
		assertThat(CommTrainerRunStorage.bucket(Long.valueOf(1000))).isEqualTo("000");
		assertThat(CommTrainerRunStorage.bucket(Long.valueOf(123456))).isEqualTo("456");
		assertThat(CommTrainerRunStorage.bucket(Long.valueOf(999))).isEqualTo("999");
	}

	@Test
	public void getRunFolder_derivedFromTheKey() {
		assertThat(storage.getRunFolder(run(123456))).isEqualTo(root.resolve("456").resolve("123456"));
		assertThat(storage.getRunFolder((Long)null)).isNull();
		assertThat(storage.getRunFolder((CommTrainerRunRef)null)).isNull();
		assertThat(storage.getAudio(run(77)).parts()).isEmpty();
	}

	/**
	 * The audio of the conversation goes into the folder of the run; a file
	 * that was there before (no run has this key) is gone.
	 */
	@Test
	public void storeAudio_emptiesALeftoverFolder() throws IOException {
		CommTrainerRunRef run = run(4242);
		Path folder = storage.getRunFolder(run);
		Files.createDirectories(folder);
		Files.write(folder.resolve("001-person.mp3"), WEBM);

		TempConversationAudioStore audio = new TempConversationAudioStore(tempRoot);
		assertThat(audio.put(2, CommTrainerSpeaker.LEARNER, WEBM, "audio/webm")).isTrue();
		assertThat(storage.storeAudio(run, audio)).hasSize(1);

		List<AudioPart> parts = storage.getAudio(run).parts();
		assertThat(parts).extracting(AudioPart::turnNumber).containsExactly(2);
		assertThat(Files.exists(folder.resolve("001-person.mp3"))).isFalse();
		audio.delete();
	}

	@Test
	public void deleteRunFolders_goneAlsoWithoutFolder() throws IOException {
		Path first = storage.getRunFolder(Long.valueOf(1001));
		Path second = storage.getRunFolder(Long.valueOf(2001));
		Files.createDirectories(first);
		Files.write(first.resolve("002-learner.webm"), WEBM);
		Files.createDirectories(second);

		assertThat(storage.deleteRunFolders(List.of(Long.valueOf(1001), Long.valueOf(2001), Long.valueOf(3001)))).isTrue();
		assertThat(Files.exists(first)).isFalse();
		assertThat(Files.exists(second)).isFalse();
		// the empty bucket goes with its last run, the root stays
		assertThat(Files.exists(root.resolve("001"))).isFalse();
		assertThat(Files.isDirectory(root)).isTrue();
		assertThat(storage.deleteRunFolder(null)).isTrue();
	}

	@Test
	public void deleteRunFolder_bucketWithAnotherRunStays() throws IOException {
		Path first = storage.getRunFolder(Long.valueOf(1001));
		Path second = storage.getRunFolder(Long.valueOf(2001));
		Files.createDirectories(first);
		Files.createDirectories(second);
		Files.write(second.resolve("002-learner.webm"), WEBM);

		assertThat(storage.deleteRunFolder(Long.valueOf(1001))).isTrue();
		assertThat(Files.exists(first)).isFalse();
		assertThat(Files.exists(second.resolve("002-learner.webm"))).isTrue();
	}

	private static CommTrainerRunRef run(long key) {
		return () -> Long.valueOf(key);
	}
}
