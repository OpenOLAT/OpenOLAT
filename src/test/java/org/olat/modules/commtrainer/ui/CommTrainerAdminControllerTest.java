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
package org.olat.modules.commtrainer.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Properties;
import java.util.Set;

import org.junit.Test;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModel;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModels;
import org.olat.modules.commtrainer.ui.CommTrainerAdminController.FurtherLanguages;

/**
 * The logic of the administration of the Communication Trainer without a
 * server: the offered languages, the further languages, the languages to
 * save, and the texts of the administration.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerAdminControllerTest {

	private static final List<CommunicationModel> MODELS = CommunicationModels.createBuiltInModels();

	/**
	 * The configured languages first in their order, then the languages with
	 * criteria by code, each once.
	 */
	@Test
	public void offeredLanguages_configuredFirstThenWithCriteria() {
		List<String> offered = CommTrainerAdminController.offeredLanguages(List.of("it", "de"), MODELS);
		assertThat(offered).startsWith("it", "de").doesNotHaveDuplicates();
		for (String language : offered.subList(2, offered.size())) {
			assertThat(MODELS.stream().anyMatch(m -> m.hasCriteria(language))).as(language).isTrue();
		}
		assertThat(offered.subList(2, offered.size())).isSorted();
		// the models of OpenOlat have their criteria in German
		assertThat(CommTrainerAdminController.offeredLanguages(List.of(), MODELS)).contains("de");
	}

	@Test
	public void parseFurtherLanguages() {
		FurtherLanguages none = CommTrainerAdminController.parseFurtherLanguages(null);
		assertThat(none.codes()).isEmpty();
		assertThat(none.invalid()).isEmpty();
		assertThat(CommTrainerAdminController.parseFurtherLanguages(" , ").codes()).isEmpty();

		FurtherLanguages parsed = CommTrainerAdminController.parseFurtherLanguages(" FR, it ,fr,,rm ");
		assertThat(parsed.codes()).containsExactly("fr", "it", "rm");
		assertThat(parsed.invalid()).isEmpty();

		FurtherLanguages invalid = CommTrainerAdminController.parseFurtherLanguages("fr, fra, f1, <b>, de-CH");
		assertThat(invalid.codes()).containsExactly("fr");
		assertThat(invalid.invalid()).containsExactly("fra", "f1", "<b>", "de-CH");
	}

	/**
	 * The selected languages in the order of the options, then the further
	 * languages; nothing selected and no further language is an empty list,
	 * which the form refuses: at least one language.
	 */
	@Test
	public void languagesToSave() {
		List<String> offered = List.of("de", "en", "fr");
		assertThat(CommTrainerAdminController.languagesToSave(offered, Set.of("fr", "de"), List.of("it", "de")))
			.containsExactly("de", "fr", "it");
		assertThat(CommTrainerAdminController.languagesToSave(offered, Set.of(), List.of("rm"))).containsExactly("rm");
		assertThat(CommTrainerAdminController.languagesToSave(offered, Set.of(), List.of())).isEmpty();
	}

	/**
	 * Every text of the administration exists in German and English, with
	 * its arguments.
	 */
	@Test
	public void adminTexts_inBothLanguages() throws IOException {
		Properties de = i18n("de");
		Properties en = i18n("en");
		List<String> keys = List.of("admin.title", "admin.description", "admin.saved", "admin.menu.title.alt",
				"admin.languages.title", "admin.languages", "admin.languages.help", "admin.languages.further",
				"admin.languages.further.help", "admin.languages.further.example", "admin.languages.error.none",
				"admin.models.title", "admin.models", "admin.models.help", "admin.models.error.none",
				"admin.examples.title", "admin.examples.description", "admin.examples.upload", "admin.examples.upload.file",
				"admin.examples.restore", "admin.examples.download", "admin.examples.delete", "admin.examples.deleted",
				"admin.examples.empty", "admin.examples.file", "admin.examples.language", "admin.examples.usable",
				"admin.examples.usable.yes", "admin.examples.usable.no", "admin.examples.medium.chat",
				"admin.examples.not.found", "field.title", "field.model", "field.channel", "channel.email");
		for (String key : keys) {
			assertThat(de.getProperty(key)).as("de: " + key).isNotBlank();
			assertThat(en.getProperty(key)).as("en: " + key).isNotBlank();
		}
		List<String> oneArg = List.of("admin.languages.error.invalid", "admin.languages.error.max",
				"admin.examples.restore.confirm", "admin.examples.restored", "admin.examples.upload.example",
				"admin.examples.upload.refused", "admin.examples.uploaded");
		for (String key : oneArg) {
			assertThat(de.getProperty(key)).as("de: " + key).contains("{0}");
			assertThat(en.getProperty(key)).as("en: " + key).contains("{0}");
		}
		assertThat(de.getProperty("admin.examples.delete.confirm")).contains("{0}").contains("{1}");
		assertThat(en.getProperty("admin.examples.delete.confirm")).contains("{0}").contains("{1}");
	}

	private static Properties i18n(String language) throws IOException {
		Properties properties = new Properties();
		try (InputStream in = CommTrainerAdminController.class.getResourceAsStream("_i18n/LocalStrings_" + language + ".properties")) {
			assertThat(in).as("i18n file " + language).isNotNull();
			properties.load(in);
		}
		return properties;
	}
}
