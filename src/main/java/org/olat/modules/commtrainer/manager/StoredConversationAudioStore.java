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

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.logging.log4j.Logger;
import org.olat.core.logging.Tracing;
import org.olat.core.util.FileUtils;
import org.olat.modules.commtrainer.model.CommTrainerSpeaker;

/**
 * The audio of a stored run: one file per spoken turn in the folder of the
 * run, with the names of {@link TempConversationAudioStore}. The store is
 * read only: the parts come from the temporary store of the conversation
 * when the run is stored, see {@link #copy(ConversationAudioStore, Path)}.
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class StoredConversationAudioStore implements ConversationAudioStore {

	private static final Logger log = Tracing.createLoggerFor(StoredConversationAudioStore.class);

	/** The name of a file of a part: turn number, speaker and extension */
	private static final Pattern FILE_NAME = Pattern.compile("(\\d{3,6})-(learner|person)\\.([a-z0-9]{2,5})");

	private final Path folder;

	/**
	 * @param folder The folder of the run, it may not exist
	 */
	public StoredConversationAudioStore(Path folder) {
		this.folder = folder;
	}

	/**
	 * Copies the parts of a conversation into the folder of a run. A part
	 * that cannot be copied is missing, the run is stored without it.
	 *
	 * @param source The audio of the conversation
	 * @param folder The folder of the run, created with the first part
	 * @return The stored parts with the name of their file
	 */
	public static List<StoredPart> copy(ConversationAudioStore source, Path folder) {
		List<StoredPart> stored = new ArrayList<>();
		for (AudioPart part : source.parts()) {
			String extension = TempConversationAudioStore.extension(part.contentType());
			if (extension == null) {
				continue;
			}
			String fileName = TempConversationAudioStore.fileName(part.turnNumber(), part.speaker(), extension);
			try (InputStream in = source.open(part)) {
				Files.createDirectories(folder);
				Files.copy(in, folder.resolve(fileName), StandardCopyOption.REPLACE_EXISTING);
				stored.add(new StoredPart(part, fileName));
			} catch (IOException | RuntimeException e) {
				log.warn("Communication Trainer audio: cannot copy a part into the folder of the run: {}",
						e.getClass().getSimpleName());
			}
		}
		return stored;
	}

	@Override
	public boolean put(int turnNumber, CommTrainerSpeaker speaker, byte[] data, String contentType) {
		// the run keeps the audio of the conversation, nothing is added
		return false;
	}

	@Override
	public List<AudioPart> parts() {
		File[] files = folder == null ? null : folder.toFile().listFiles(File::isFile);
		if (files == null) {
			return List.of();
		}
		List<AudioPart> parts = new ArrayList<>(files.length);
		for (File file : files) {
			AudioPart part = part(file.getName(), file.length());
			if (part != null) {
				parts.add(part);
			}
		}
		parts.sort(Comparator.comparingInt(AudioPart::turnNumber));
		return parts;
	}

	@Override
	public InputStream open(AudioPart part) throws IOException {
		String extension = TempConversationAudioStore.extension(part.contentType());
		if (folder == null || extension == null) {
			throw new IOException("No such audio part");
		}
		Path file = folder.resolve(TempConversationAudioStore.fileName(part.turnNumber(), part.speaker(), extension));
		if (!Files.isRegularFile(file)) {
			throw new IOException("No such audio part");
		}
		return Files.newInputStream(file);
	}

	@Override
	public void delete() {
		if (folder != null && Files.exists(folder)) {
			FileUtils.deleteDirsAndFiles(folder.toFile(), true, true);
		}
	}

	/**
	 * @return The part of a file name, <code>null</code> for a name that the
	 *         store does not write
	 */
	static AudioPart part(String fileName, long size) {
		Matcher m = FILE_NAME.matcher(fileName);
		if (!m.matches()) {
			return null;
		}
		String contentType = TempConversationAudioStore.contentType(m.group(3));
		if (contentType == null) {
			return null;
		}
		CommTrainerSpeaker speaker = "learner".equals(m.group(2)) ? CommTrainerSpeaker.LEARNER : CommTrainerSpeaker.SIMULATED_PERSON;
		return new AudioPart(Integer.parseInt(m.group(1)), speaker, contentType, size);
	}

	/**
	 * @param part The part of the conversation
	 * @param fileName The name of its file in the folder of the run
	 */
	public record StoredPart(AudioPart part, String fileName) {
		//
	}
}
