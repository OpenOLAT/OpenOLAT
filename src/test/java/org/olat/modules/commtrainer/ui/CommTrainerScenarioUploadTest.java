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

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;

import org.junit.Test;
import org.olat.modules.commtrainer.manager.CommTrainerTestScenarios;
import org.olat.modules.commtrainer.manager.ScenarioExamples;
import org.olat.modules.commtrainer.manager.ScenarioMarkdown;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioUpload.Upload;

/**
 * The outcomes of an uploaded file for the import: a file in the format,
 * a file that breaks a rule of the format (its text for the AI help), and
 * a file that breaks a limit of the upload (no text).
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerScenarioUploadTest {

	@Test
	public void fileInTheFormat_noText() {
		byte[] example = ScenarioExamples.releaseExample(ScenarioExamples.RELEASE_EXAMPLES.get(0));
		Upload upload = CommTrainerScenarioUpload.read(example, CommTrainerTestScenarios.rules());
		assertThat(upload.reading().problem()).isNull();
		assertThat(upload.text()).isNull();
	}

	@Test
	public void freeText_givesTheText() {
		String text = "﻿Notizen zum Gespräch\nFrau Huber ist verärgert.\n";
		Upload upload = CommTrainerScenarioUpload.read(text.getBytes(StandardCharsets.UTF_8), CommTrainerTestScenarios.rules());
		assertThat(upload.reading().problem().messageKey()).isEqualTo(ScenarioMarkdown.MSG_TITLE);
		// without the byte order mark
		assertThat(upload.text()).isEqualTo("Notizen zum Gespräch\nFrau Huber ist verärgert.\n");
	}

	@Test
	public void limitsOfTheUpload_noText() {
		Upload nul = CommTrainerScenarioUpload.read("# Titel\n\0".getBytes(StandardCharsets.UTF_8),
				CommTrainerTestScenarios.rules());
		assertThat(nul.reading().problem().messageKey()).isEqualTo(ScenarioMarkdown.MSG_NUL);
		assertThat(nul.text()).isNull();

		Upload latin1 = CommTrainerScenarioUpload.read(new byte[] { 'G', (byte)0xE4, 'n', 's', 'e' },
				CommTrainerTestScenarios.rules());
		assertThat(latin1.reading().problem().messageKey()).isEqualTo(ScenarioMarkdown.MSG_ENCODING);
		assertThat(latin1.text()).isNull();

		Upload large = CommTrainerScenarioUpload.read(new byte[ScenarioMarkdown.MAX_BYTES + 1],
				CommTrainerTestScenarios.rules());
		assertThat(large.reading().problem().messageKey()).isEqualTo(ScenarioMarkdown.MSG_SIZE);
		assertThat(large.text()).isNull();
	}
}
