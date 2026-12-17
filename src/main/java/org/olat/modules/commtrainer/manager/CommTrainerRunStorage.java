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

import java.nio.file.DirectoryNotEmptyException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collection;
import java.util.List;

import org.apache.logging.log4j.Logger;
import org.olat.core.commons.modules.bc.FolderModule;
import org.olat.core.logging.Tracing;
import org.olat.core.util.FileUtils;
import org.olat.modules.commtrainer.manager.StoredConversationAudioStore.StoredPart;
import org.olat.modules.commtrainer.model.CommTrainerRunRef;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * The one owner of the folder of a run of the Communication Trainer: it
 * creates, resolves and deletes the folder. Each run has exactly one folder,
 * derived from the key of the run alone:
 * <code>bcroot/commtrainer/runs/&lt;bucket&gt;/&lt;run key&gt;/</code>. The
 * bucket is the key modulo 1000 with three digits ({@link #bucket(Long)}): a
 * large instance gets at most 1000 folders on the level of the buckets, and
 * the runs spread evenly over them. No column of the run stores the path:
 * the key is enough, and the folder does not depend on the course. The
 * examples of the administration live next to it in
 * <code>bcroot/commtrainer/examples</code>.
 * <p>
 * The files are written with <code>java.nio</code>, as the responses of a
 * form ({@code EvaluationFormStorage}): the audio is no document of a
 * folder, it gets no metadata of the virtual file system that a deletion
 * would have to remove as well.
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
@Service
public class CommTrainerRunStorage {

	private static final Logger log = Tracing.createLoggerFor(CommTrainerRunStorage.class);

	/** The folder of the trainer in the root of the data of OpenOlat */
	public static final String ROOT_FOLDER = "commtrainer";
	/** The folder of the runs in the folder of the trainer */
	public static final String RUNS_FOLDER = "runs";
	/** The number of buckets */
	private static final long BUCKETS = 1000l;

	@Autowired
	private FolderModule folderModule;

	private Path testRoot;

	/**
	 * @return The folder of all runs: <code>bcroot/commtrainer/runs</code>
	 */
	public Path getRunsRoot() {
		if (testRoot != null) {
			return testRoot;
		}
		return Paths.get(folderModule.getCanonicalRoot(), ROOT_FOLDER, RUNS_FOLDER);
	}

	/**
	 * Test seam: the runs in a folder of their own.
	 *
	 * @param root The folder of the runs, <code>null</code> for the default
	 */
	void setTestRoot(Path root) {
		this.testRoot = root;
	}

	/**
	 * @param runKey The key of a run
	 * @return The bucket of the run: the key modulo 1000, three digits
	 */
	static String bucket(Long runKey) {
		return String.format("%03d", Long.valueOf(Math.floorMod(runKey.longValue(), BUCKETS)));
	}

	/**
	 * The folder of a run. It exists only if the run has audio.
	 *
	 * @param run The run
	 * @return The folder, <code>null</code> for a run without key
	 */
	public Path getRunFolder(CommTrainerRunRef run) {
		return run == null ? null : getRunFolder(run.getKey());
	}

	/**
	 * @param runKey The key of a run
	 * @return The folder, <code>null</code> without key
	 */
	public Path getRunFolder(Long runKey) {
		if (runKey == null) {
			return null;
		}
		return getRunsRoot().resolve(bucket(runKey)).resolve(runKey.toString());
	}

	/**
	 * Copies the audio of a conversation into the folder of a new run. The
	 * folder is created with the first part. A folder that exists already
	 * belongs to no run (the key is new): it is emptied first, thus the run
	 * never shows a file of another one.
	 *
	 * @param run The new run, with its key
	 * @param audio The audio of the conversation
	 * @return The stored parts with the name of their file
	 */
	public List<StoredPart> storeAudio(CommTrainerRunRef run, ConversationAudioStore audio) {
		Path folder = getRunFolder(run);
		if (folder == null || audio == null) {
			return List.of();
		}
		if (Files.exists(folder)) {
			log.warn("Communication Trainer: the folder of the new run {} exists, it is emptied", run.getKey());
			deleteFolder(folder, run.getKey());
		}
		return StoredConversationAudioStore.copy(audio, folder);
	}

	/**
	 * @param run The run
	 * @return The audio of the run, read only; empty for a run without audio
	 */
	public ConversationAudioStore getAudio(CommTrainerRunRef run) {
		return new StoredConversationAudioStore(getRunFolder(run));
	}

	/**
	 * Deletes the folders of runs. A folder that cannot be deleted is
	 * logged with its path: the run is gone, the files stay behind.
	 *
	 * @param runKeys The keys of the runs
	 * @return true if every folder is gone
	 */
	public boolean deleteRunFolders(Collection<Long> runKeys) {
		boolean allDeleted = true;
		if (runKeys != null) {
			for (Long runKey : runKeys) {
				allDeleted &= deleteRunFolder(runKey);
			}
		}
		return allDeleted;
	}

	/**
	 * @param runKey The key of the run
	 * @return true if the folder is gone, also if it never existed
	 */
	public boolean deleteRunFolder(Long runKey) {
		Path folder = getRunFolder(runKey);
		return folder == null || deleteFolder(folder, runKey);
	}

	private boolean deleteFolder(Path folder, Long runKey) {
		if (!Files.exists(folder)) {
			return true;
		}
		try {
			FileUtils.deleteDirsAndFiles(folder.toFile(), true, true);
		} catch (RuntimeException e) {
			log.error("Communication Trainer: cannot delete the folder of the run {}: {}", runKey, folder, e);
			return false;
		}
		if (Files.exists(folder)) {
			log.error("Communication Trainer: the folder of the run {} is left behind: {}", runKey, folder);
			return false;
		}
		deleteEmptyBucket(folder.getParent());
		return true;
	}

	/**
	 * Removes the bucket folder of a deleted run folder when it is empty. A
	 * bucket that holds other runs, or that gets a new run at this moment,
	 * stays: the delete of a non-empty folder fails and the store of a run
	 * creates its folders again.
	 */
	private void deleteEmptyBucket(Path bucket) {
		if (bucket == null || bucket.equals(getRunsRoot())) {
			return;
		}
		try {
			Files.deleteIfExists(bucket);
		} catch (DirectoryNotEmptyException e) {
			// the bucket holds other runs
		} catch (IOException e) {
			log.debug("Communication Trainer: the empty bucket folder stays: {}", bucket, e);
		}
	}
}
