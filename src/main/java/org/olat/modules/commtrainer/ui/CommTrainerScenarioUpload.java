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
package org.olat.modules.commtrainer.ui;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Locale;

import org.apache.logging.log4j.Logger;
import org.olat.core.gui.components.form.flexible.elements.FileElement;
import org.olat.core.logging.Tracing;
import org.olat.modules.commtrainer.manager.ScenarioMarkdown;
import org.olat.modules.commtrainer.manager.ScenarioMarkdown.ImportRules;
import org.olat.modules.commtrainer.manager.ScenarioMarkdown.Problem;
import org.olat.modules.commtrainer.manager.ScenarioMarkdown.Reading;

/**
 * The upload of a scenario as a Markdown file: the limits of the file field
 * and the reading of the file. The file is read once with the limits of
 * {@link ScenarioMarkdown} and deleted at once; it is never stored and never
 * shown. The content of the file goes into no log and no message, only an
 * escaped excerpt of the line of an error.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
final class CommTrainerScenarioUpload {

	private static final Logger log = Tracing.createLoggerFor(CommTrainerScenarioUpload.class);

	/** The extensions of a Markdown file, also plain text from an assistant */
	static final List<String> EXTENSIONS = List.of(".md", ".markdown", ".txt");
	static final String MSG_EXTENSION = "markdown.error.extension";

	private CommTrainerScenarioUpload() {
		//
	}

	/**
	 * Sets the size limit, the note and the selector of the file field.
	 */
	static void configure(FileElement fileEl) {
		String maxKB = Integer.toString(ScenarioMarkdown.MAX_BYTES / 1024);
		fileEl.setMaxUploadSizeKB(ScenarioMarkdown.MAX_BYTES / 1024, ScenarioMarkdown.MSG_SIZE, new String[] { maxKB });
		fileEl.setExampleKey("markdown.import.file.example", new String[] { maxKB });
		fileEl.setElementCssClass("o_sel_commtrainer_markdown_file");
	}

	/**
	 * The uploaded file.
	 *
	 * @param reading The content in the scenario format, or the problem
	 *        that refuses it
	 * @param text The text of a file that breaks a rule of the format but
	 *        not a limit of the upload (type, size, encoding, binary
	 *        content), else <code>null</code>: the AI help can use it
	 */
	record Upload(Reading reading, String text) {
		//
	}

	/**
	 * Reads the uploaded file and resets the field, thus the file is deleted.
	 *
	 * @param fileEl The file field with a successful upload
	 * @param rules The models and the languages that the file can name
	 * @return The content of the file, or the problem that refuses it
	 */
	static Upload read(FileElement fileEl, ImportRules rules) {
		Upload upload;
		String fileName = fileEl.getUploadFileName();
		if (fileName == null || EXTENSIONS.stream().noneMatch(fileName.toLowerCase(Locale.ROOT)::endsWith)) {
			upload = new Upload(new Reading(null, new Problem(MSG_EXTENSION, List.of())), null);
		} else {
			upload = read(fileEl.getUploadFile(), rules);
		}
		fileEl.reset();
		return upload;
	}

	/**
	 * The size first: a larger file is not read at all.
	 */
	private static Upload read(File file, ImportRules rules) {
		try {
			if (file == null || file.length() > ScenarioMarkdown.MAX_BYTES) {
				return new Upload(new Reading(null, new Problem(ScenarioMarkdown.MSG_SIZE,
						List.of(Integer.toString(ScenarioMarkdown.MAX_BYTES / 1024)))), null);
			}
			return read(Files.readAllBytes(file.toPath()), rules);
		} catch (IOException e) {
			// no detail of the file in the log
			log.warn("Communication Trainer: the uploaded scenario file cannot be read");
			return new Upload(new Reading(null, new Problem(ScenarioMarkdown.MSG_ENCODING, List.of())), null);
		}
	}

	/**
	 * @param bytes The content of the file
	 * @param rules The models and the languages that the file can name
	 * @return The reading, with the text if only a rule of the format
	 *         refuses the file
	 */
	static Upload read(byte[] bytes, ImportRules rules) {
		Reading reading = ScenarioMarkdown.read(bytes, rules);
		if (reading.problem() == null || ScenarioMarkdown.isHardLimit(reading.problem())) {
			return new Upload(reading, null);
		}
		return new Upload(reading, ScenarioMarkdown.decode(bytes));
	}
}
