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

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.Test;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModels;
import org.olat.modules.commtrainer.manager.CommTrainerTestScenarios;
import org.olat.modules.commtrainer.manager.ScenarioMarkdown;
import org.olat.modules.commtrainer.manager.ScenarioMarkdown.ImportRules;
import org.olat.modules.commtrainer.manager.ScenarioMarkdown.Reading;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.ListField;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.Section;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.TextField;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.Visibility;

/**
 * The Markdown file of a scenario and the form of the course editor agree:
 * the file has every field of the form that the Author edits, the token
 * <code>hidden</code> marks the fields that only the AI roles see, and every
 * label and message of the export and the import has a text in German and
 * in English.
 *
 * Initial date: 2026-12-09<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerScenarioMarkdownTest {

	/** The fields of the form that the file leaves out: the title is the first line */
	private static final Set<String> NOT_IN_FILE = Set.of("title", "rubric", "modelKey");
	private static final Pattern FIELD_HEADING = Pattern.compile("(?m)^### .*\\((\\w+)(, hidden)?\\)$");

	private static final List<String> LANGUAGES = List.of("de", "en");


	@Test
	public void file_hasTheFieldsOfTheForm() {
		for (CommTrainerScenario s : List.of(CommTrainerTestScenarios.activeListening(), CommTrainerTestScenarios.fiveSentenceArgumentation())) {
			CommTrainerScenarioView view = CommTrainerScenarioView.of(s, CommunicationModels.createBuiltInModels().stream()
					.filter(m -> m.getKey().equals(s.modelKey())).findFirst().orElse(null), LANGUAGES, true, Locale.GERMAN);
			Set<String> formKeys = new HashSet<>();
			Set<String> hiddenKeys = new HashSet<>();
			for (Section section : view.getSections()) {
				section.fields().forEach(f -> {
					String key = CommTrainerScenarioFormController.fieldKey(f.key());
					if (!NOT_IN_FILE.contains(key)) {
						formKeys.add(key);
					}
					if ((f instanceof TextField t && t.visibility() == Visibility.HIDDEN)
							|| (f instanceof ListField l && l.visibility() == Visibility.HIDDEN)) {
						hiddenKeys.add(key);
					}
				});
			}

			Set<String> fileKeys = new HashSet<>();
			Set<String> fileHidden = new HashSet<>();
			Matcher m = FIELD_HEADING.matcher(ScenarioMarkdown.write(s, key -> key, CommunicationModels.BUILT_IN_KEYS, LANGUAGES));
			while (m.find()) {
				if (!"criterion".equals(m.group(1))) {
					fileKeys.add(m.group(1));
					if (m.group(2) != null) {
						fileHidden.add(m.group(1));
					}
				}
			}
			assertThat(fileKeys).as(s.title()).isEqualTo(formKeys);
			assertThat(fileHidden).as(s.title()).isEqualTo(hiddenKeys);
		}
	}

	/**
	 * The sections of the file are the sections of the form, and each label
	 * of the file has a text.
	 */
	@Test
	public void labels_existInGermanAndEnglish() throws IOException {
		Properties de = load("de");
		Properties en = load("en");
		Set<String> labelKeys = new HashSet<>();
		for (CommTrainerScenario s : List.of(CommTrainerTestScenarios.activeListening(), CommTrainerTestScenarios.fiveSentenceArgumentation())) {
			Function<String, String> labels = key -> {
				String variant = CommTrainerChatView.textKey(s.medium(), key);
				labelKeys.add(variant);
				return variant;
			};
			ScenarioMarkdown.write(s, labels, CommunicationModels.BUILT_IN_KEYS, LANGUAGES);
			CommTrainerScenarioView view = CommTrainerScenarioView.of(s, CommunicationModels.createBuiltInModels().stream()
					.filter(m -> m.getKey().equals(s.modelKey())).findFirst().orElse(null), LANGUAGES, true, Locale.GERMAN);
			for (Section section : view.getSections()) {
				assertThat(labelKeys).contains(view.textKey("section." + section.key()));
			}
		}
		assertThat(labelKeys).hasSizeGreaterThan(40);
		for (String key : labelKeys) {
			assertThat(de.getProperty(key)).as("de " + key).isNotBlank();
			assertThat(en.getProperty(key)).as("en " + key).isNotBlank();
		}
	}

	@Test
	public void messages_existInGermanAndEnglish() throws IOException, IllegalAccessException {
		Properties de = load("de");
		Properties en = load("en");
		Set<String> keys = new HashSet<>(List.of(CommTrainerScenarioUpload.MSG_EXTENSION, "markdown.export",
				"markdown.import.file", "markdown.import.file.example"));
		for (Field constant : ScenarioMarkdown.class.getFields()) {
			if (Modifier.isStatic(constant.getModifiers()) && constant.getType() == String.class
					&& ((String) constant.get(null)).startsWith("markdown.")) {
				keys.add((String) constant.get(null));
			}
		}
		assertThat(keys).hasSize(27);
		for (String key : keys) {
			assertThat(de.getProperty(key)).as("de " + key).isNotBlank();
			assertThat(en.getProperty(key)).as("en " + key).isNotBlank();
		}
		Set<String> defined = new HashSet<>();
		de.stringPropertyNames().stream().filter(k -> k.startsWith("markdown.")).forEach(defined::add);
		assertThat(defined).isEqualTo(keys);
	}

	/**
	 * The export with the German labels of the form reads back to the same
	 * scenario.
	 */
	@Test
	public void germanExport_readsBack() throws IOException {
		Properties de = load("de");
		CommTrainerScenario template = CommTrainerTestScenarios.activeListening();
		String markdown = ScenarioMarkdown.write(template, key -> de.getProperty(key, key).replace("{in}", "*in"), CommunicationModels.BUILT_IN_KEYS,
				LANGUAGES);

		assertThat(markdown).contains("## Gegen", "### Reaktionsregeln (responseRules, hidden)",
				"### Anrede [Sie | du] (register)");
		Reading reading = ScenarioMarkdown.read(markdown.getBytes(StandardCharsets.UTF_8),
				ImportRules.of(CommunicationModels.createBuiltInModels(), CommunicationModels.createBuiltInModels(), LANGUAGES));
		assertThat(reading.problem()).isNull();
		assertThat(ScenarioMarkdown.apply(reading.imported(), template, false).scenario()).isEqualTo(template);
	}


	private static Properties load(String language) throws IOException {
		Properties properties = new Properties();
		try (InputStream in = CommTrainerScenarioView.class.getResourceAsStream("_i18n/LocalStrings_" + language + ".properties")) {
			properties.load(in);
		}
		return properties;
	}
}
