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

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.apache.logging.log4j.Logger;
import org.olat.core.logging.Tracing;
import org.olat.core.util.FileUtils;
import org.olat.core.util.WebappHelper;
import org.olat.modules.commtrainer.model.CommTrainerSpeaker;

/**
 * The audio of one conversation in a folder of its own below
 * <code>{java.io.tmpdir}/commtrainer/</code>, the temporary folder
 * of OpenOlat (<code>WebappHelper.getTmpDir()</code>, as the uploads of a
 * form). The folder name is a random UUID, the file name the turn number,
 * the speaker and the extension of the type: no part of a name comes from
 * the Learner, the model or a request. The folder is created with the first
 * part and deleted with the conversation (new start, end of the user
 * session, also the sign off of a person who is deleted);
 * {@link #deleteLeftovers(Path, Duration)} deletes the folders that a stop
 * of the server or a crash left behind, at the start of the module and every
 * night ({@link CommTrainerAudioCleanupJob}). A stored run copies the audio
 * into its own folder ({@link CommTrainerRunStorage}); the temporary folder
 * stays until the conversation ends in the view.
 * <p>
 * Fail closed: a part that does not fit in {@link #MAX_TOTAL_BYTES}, or a
 * write that fails, closes the store: this part and all later parts are not
 * stored, the conversation goes on without them.
 *
 * Initial date: 2026-12-01<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class TempConversationAudioStore implements ConversationAudioStore {

	private static final Logger log = Tracing.createLoggerFor(TempConversationAudioStore.class);

	/** The folder of the trainer in the temporary folder of OpenOlat */
	public static final String ROOT_FOLDER = "commtrainer";
	/**
	 * The most bytes of one conversation. A real conversation stays far below:
	 * 40 recordings of 60 s at 64 kbit/s are about 19 MB, 31 replies of 30 s
	 * MP3 at 128 kbit/s about 15 MB. 40 uploads of the upload limit (2 MB)
	 * would be 80 MB: the store closes before.
	 */
	public static final long MAX_TOTAL_BYTES = 48L * 1024L * 1024L;
	/** Leftover folders of this age are deleted at the start of the module and every night */
	public static final Duration LEFTOVER_AGE = Duration.ofDays(1);

	/** The accepted types and the extension of their files */
	private static final Map<String, String> EXTENSIONS = Map.of(
			"audio/webm", "webm",
			"audio/ogg", "ogg",
			"audio/mp4", "m4a",
			"audio/mpeg", "mp3",
			"audio/wav", "wav",
			"audio/aac", "aac",
			"audio/flac", "flac");

	private final Path root;
	private final List<StoredPart> parts = new ArrayList<>();
	private Path folder;
	private long totalBytes;
	private boolean closed;
	private boolean deleted;

	/**
	 * A store in the temporary folder of OpenOlat. No folder is created
	 * before the first part.
	 */
	public TempConversationAudioStore() {
		this(defaultRoot());
	}

	/**
	 * @param root The folder of the trainer (tests: a folder of their own)
	 */
	public TempConversationAudioStore(Path root) {
		this.root = root;
	}

	/**
	 * @return The folder of the trainer in the temporary folder of OpenOlat
	 */
	public static Path defaultRoot() {
		return Path.of(WebappHelper.getTmpDir(), ROOT_FOLDER);
	}

	/**
	 * @param contentType A type without parameters
	 * @return The extension of the file of the type, <code>null</code> for a
	 *         type the store does not accept
	 */
	static String extension(String contentType) {
		return contentType == null ? null : EXTENSIONS.get(contentType);
	}

	/**
	 * @param extension The extension of a file of a part
	 * @return The type of the audio of the extension, <code>null</code> for
	 *         an extension the store does not write
	 */
	static String contentType(String extension) {
		if (extension == null) {
			return null;
		}
		return EXTENSIONS.entrySet().stream()
				.filter(e -> e.getValue().equals(extension))
				.map(Map.Entry::getKey)
				.findFirst().orElse(null);
	}

	/**
	 * @return The file name of a part: turn number, speaker and extension only
	 */
	static String fileName(int turnNumber, CommTrainerSpeaker speaker, String extension) {
		String who = speaker == CommTrainerSpeaker.LEARNER ? "learner" : "person";
		return String.format("%03d-%s.%s", Integer.valueOf(turnNumber), who, extension);
	}

	@Override
	public synchronized boolean put(int turnNumber, CommTrainerSpeaker speaker, byte[] data, String contentType) {
		String extension = extension(contentType);
		if (deleted || closed || turnNumber < 1 || data == null || data.length == 0 || extension == null
				|| (speaker != CommTrainerSpeaker.LEARNER && speaker != CommTrainerSpeaker.SIMULATED_PERSON)
				|| hasPart(turnNumber)) {
			return false;
		}
		if (totalBytes + data.length > MAX_TOTAL_BYTES) {
			closed = true;
			log.info("Communication Trainer audio: the limit of {} bytes is reached, the conversation keeps no further audio", MAX_TOTAL_BYTES);
			return false;
		}
		Path file;
		try {
			if (folder == null) {
				Files.createDirectories(root);
				folder = Files.createDirectory(root.resolve(UUID.randomUUID().toString()));
			}
			file = folder.resolve(fileName(turnNumber, speaker, extension));
			Files.write(file, data, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
		} catch (IOException | RuntimeException e) {
			closed = true;
			log.warn("Communication Trainer audio: cannot write a part, the conversation keeps no further audio: {}",
					e.getClass().getSimpleName());
			return false;
		}
		totalBytes += data.length;
		parts.add(new StoredPart(new AudioPart(turnNumber, speaker, contentType, data.length), file));
		parts.sort(Comparator.comparingInt(p -> p.part().turnNumber()));
		return true;
	}

	private boolean hasPart(int turnNumber) {
		return parts.stream().anyMatch(p -> p.part().turnNumber() == turnNumber);
	}

	@Override
	public synchronized List<AudioPart> parts() {
		return parts.stream().map(StoredPart::part).toList();
	}

	@Override
	public InputStream open(AudioPart part) throws IOException {
		Path file;
		synchronized (this) {
			file = deleted ? null : parts.stream().filter(p -> p.part().equals(part)).map(StoredPart::file)
					.findFirst().orElse(null);
		}
		if (file == null) {
			throw new IOException("No such audio part");
		}
		return Files.newInputStream(file);
	}

	@Override
	public synchronized void delete() {
		deleted = true;
		parts.clear();
		totalBytes = 0;
		if (folder != null) {
			FileUtils.deleteDirsAndFiles(folder.toFile(), true, true);
			folder = null;
		}
	}

	/**
	 * @return The folder of this conversation, <code>null</code> before the
	 *         first part and after the delete. Test seam.
	 */
	synchronized Path getFolder() {
		return folder;
	}

	/**
	 * Deletes the folders of conversations that are older than the given age:
	 * a crash or a stop of the server leaves them behind. A running
	 * conversation is younger: a user session does not last a day.
	 *
	 * @param root The folder of the trainer
	 * @param maxAge The age of a leftover
	 * @return The number of deleted folders
	 */
	public static int deleteLeftovers(Path root, Duration maxAge) {
		File[] folders = root == null ? null : root.toFile().listFiles(File::isDirectory);
		if (folders == null) {
			return 0;
		}
		long cutoff = System.currentTimeMillis() - maxAge.toMillis();
		int deleted = 0;
		for (File f : folders) {
			if (f.lastModified() < cutoff && FileUtils.deleteDirsAndFiles(f, true, true)) {
				deleted++;
			}
		}
		if (deleted > 0) {
			log.info("Communication Trainer audio: {} leftover folders deleted", deleted);
		}
		return deleted;
	}

	private record StoredPart(AudioPart part, Path file) {
		//
	}
}
