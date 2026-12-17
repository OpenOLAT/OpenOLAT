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
 * frentix GmbH, http://www.frentix.com
 * <p>
 */
package org.olat.modules.commtrainer.communicationmodel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import org.junit.Test;
import org.olat.modules.commtrainer.manager.CommTrainerTestScenarios;
import org.olat.modules.commtrainer.manager.InstructionInputGuard;
import org.olat.modules.commtrainer.manager.ScenarioFields;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;

/**
 * The communication models of OpenOlat without a Spring context: keys,
 * criteria in German and English, form references and the registry.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommunicationModelsTest {

	private static final List<String> LANGUAGES = List.of("de", "en");

	private final List<CommunicationModel> models = CommunicationModels.createBuiltInModels();

	@Test
	public void keys_inTheOrderOfTheUserInterface() {
		assertThat(models).extracting(CommunicationModel::getKey).containsExactly("ActiveListening",
				"MotivationalInterviewing", "NonviolentCommunication", "FiveSentenceArgumentation", "Custom");
		assertThat(CommunicationModels.BUILT_IN_KEYS).containsExactlyElementsOf(
				models.stream().map(CommunicationModel::getKey).toList());
		for (CommunicationModel model : models) {
			assertThat(CommunicationModel.KEY_PATTERN.matcher(model.getKey()).matches()).as(model.getKey()).isTrue();
			assertThat(model.getCriteriaVersion()).isEqualTo(3);
		}
		assertThat(models).filteredOn(CommunicationModel::isCustom).extracting(CommunicationModel::getKey)
				.containsExactly(CustomCommunicationModel.KEY);
	}

	@Test
	public void order_otherModelsAfterTheBuiltIn_customLast() {
		CommunicationModel other = new AbstractCommunicationModel("Harvard", List.of()) {
			//
		};
		List<CommunicationModel> shuffled = List.of(new CustomCommunicationModel(), other,
				new FiveSentenceArgumentationModel(), new ActiveListeningModel());
		assertThat(CommunicationModels.order(shuffled)).extracting(CommunicationModel::getKey)
				.containsExactly(ActiveListeningModel.KEY, FiveSentenceArgumentationModel.KEY, "Harvard",
						CustomCommunicationModel.KEY);
	}

	@Test
	public void enabled_filterInTheOrderOfTheModels() {
		assertThat(CommunicationModels.enabled(models, List.of("Custom", "ActiveListening")))
				.extracting(CommunicationModel::getKey).containsExactly("ActiveListening", "Custom");
		// no known key: the user defined model stays
		assertThat(CommunicationModels.enabled(models, List.of("Harvard"))).extracting(CommunicationModel::getKey)
				.containsExactly("Custom");
		assertThat(CommunicationModels.enabled(models, null)).extracting(CommunicationModel::getKey)
				.containsExactly("Custom");
		assertThat(CommunicationModels.knownKeys(models, List.of("Harvard", "Custom", "ActiveListening")))
				.containsExactly("ActiveListening", "Custom");
	}

	@Test
	public void namesAndDescriptions_inGermanAndEnglish() {
		for (CommunicationModel model : models) {
			for (Locale locale : List.of(Locale.GERMAN, Locale.ENGLISH)) {
				assertThat(model.getName(locale)).as(model.getKey() + " " + locale).isNotBlank()
						.isNotEqualTo(model.getKey() + ".name");
				assertThat(model.getDescription(locale)).as(model.getKey() + " " + locale).isNotBlank()
						.isNotEqualTo(model.getKey() + ".description");
			}
		}
		assertThat(new ActiveListeningModel().getName(Locale.GERMAN)).isEqualTo("Aktives Zuh\u00F6ren (Rogers)");
		assertThat(new ActiveListeningModel().getName(Locale.ENGLISH)).isEqualTo("Active listening (Rogers)");
	}

	/**
	 * Every example of the release uses a model of OpenOlat with its
	 * instruction name and the criteria of the model by name and settings.
	 */
	@Test
	public void releaseExamples_useTheCriteriaOfTheirModel() {
		Set<String> modelsWithExample = new HashSet<>();
		for (CommTrainerScenario example : CommTrainerTestScenarios.releaseExamples()) {
			CommunicationModel model = models.stream().filter(m -> m.getKey().equals(example.modelKey()))
					.findFirst().orElseThrow();
			assertThat(model.getInstructionName("de")).as(model.getKey()).isEqualTo(example.communicationModel());
			assertThat(example.criteria()).as(model.getKey())
				.extracting(Criterion::name, Criterion::focus, Criterion::spelling, Criterion::reaction, Criterion::minFindings)
				.containsExactlyElementsOf(model.getCriteria("de").stream()
						.map(c -> tuple(c.name(), c.focus(), c.spelling(), c.reaction(), c.minFindings()))
						.toList());
			modelsWithExample.add(model.getKey());
		}
		assertThat(modelsWithExample).containsExactlyInAnyOrderElementsOf(CommunicationModels.BUILT_IN_ORDER);
		assertThat(new FiveSentenceArgumentationModel().getCriteria("de")).hasSize(8);
	}

	/**
	 * The criteria of a model are general: no text names a person of an
	 * example of the release, in German and in English.
	 */
	@Test
	public void criteria_nameNoPersonOfTheExamples() {
		Set<String> names = new HashSet<>();
		for (CommTrainerScenario example : CommTrainerTestScenarios.releaseExamples()) {
			names.addAll(List.of(example.simulatedPerson().name().split("\\s+")));
			if (example.email() != null && example.email().learnerName() != null) {
				names.addAll(List.of(example.email().learnerName().split("\\s+")));
			}
		}
		names.removeIf(name -> name.length() < 3);
		assertThat(names).contains("Robin", "Meier", "Nicola", "Graf");
		for (CommunicationModel model : models) {
			for (String language : List.of("de", "en")) {
				for (Criterion criterion : model.getCriteria(language)) {
					String text = String.join("\n", criterion.name(), criterion.description(), String.join("\n", criterion.levels()));
					for (String name : names) {
						assertThat(text).as(model.getKey() + " " + language + " " + criterion.name())
							.doesNotContainPattern("\\b" + Pattern.quote(name) + "\\b");
					}
				}
			}
		}
	}

	@Test
	public void criteria_completeInGermanAndEnglish() {
		for (CommunicationModel model : models) {
			if (model.isCustom()) {
				continue;
			}
			List<Criterion> german = model.getCriteria("de");
			for (String language : LANGUAGES) {
				String as = model.getKey() + " " + language;
				List<Criterion> criteria = model.getCriteria(language);
				assertThat(model.hasCriteria(language)).as(as).isTrue();
				assertThat(model.getInstructionName(language)).as(as).isNotBlank();
				assertThat(criteria).as(as).hasSizeBetween(ScenarioFields.MIN_CRITERIA, ScenarioFields.MAX_CRITERIA)
						.hasSameSizeAs(german);
				assertThat(criteria).extracting(Criterion::name).as(as).doesNotHaveDuplicates();
				for (int i = 0; i < criteria.size(); i++) {
					Criterion criterion = criteria.get(i);
					assertThat(criterion.name()).as(as).isNotBlank().hasSizeLessThanOrEqualTo(ScenarioFields.MAX_CRITERION_NAME_LENGTH);
					assertThat(criterion.description()).as(as).isNotBlank()
							.hasSizeLessThanOrEqualTo(ScenarioFields.MAX_CRITERION_DESCRIPTION_LENGTH);
					assertThat(criterion.levels()).as(as).hasSize(4).allSatisfy(level -> assertThat(level).isNotBlank()
							.hasSizeLessThanOrEqualTo(ScenarioFields.MAX_LEVEL_LENGTH));
					// the settings do not depend on the language
					Criterion de = german.get(i);
					assertThat(criterion).as(as).extracting(Criterion::id, Criterion::focus, Criterion::spelling,
							Criterion::reaction, Criterion::minFindings)
							.containsExactly(de.id(), de.focus(), de.spelling(), de.reaction(), de.minFindings());
				}
				if (!language.equals("de")) {
					assertThat(criteria).as(as).doesNotContainAnyElementsOf(german);
				}
			}
		}
	}

	@Test
	public void criteria_passTheInputGuard() {
		for (CommunicationModel model : models) {
			for (String language : LANGUAGES) {
				assertThat(InstructionInputGuard.checkCriteria(model.getCriteria(language)))
						.as(model.getKey() + " " + language).isEmpty();
			}
		}
	}

	/**
	 * A language without texts has no criteria and no instruction name: no
	 * fallback to German or English. The form reference exists for every
	 * language code: an Author can build the form of such a language.
	 */
	@Test
	public void languageWithoutTexts_noCriteria() {
		for (CommunicationModel model : models) {
			for (String language : List.of("fr", "xx", "", "DE", "de_CH")) {
				String as = model.getKey() + " " + language;
				assertThat(model.hasCriteria(language)).as(as).isFalse();
				assertThat(model.getCriteria(language)).as(as).isEmpty();
				assertThat(model.getInstructionName(language)).as(as).isEmpty();
			}
			for (String language : List.of("", "DE", "de_CH", "../de")) {
				assertThat(model.getFormReference(language)).as(model.getKey() + " " + language).isNull();
			}
			assertThat(model.getCriteria(null)).isEmpty();
			assertThat(model.getFormReference(null)).isNull();
		}
		assertThat(new ActiveListeningModel().getFormReference("fr")).isEqualTo("CommModel.ActiveListening.fr.v3");
		assertThat(new CustomCommunicationModel().getFormReference("fr")).isNull();
	}

	@Test
	public void formReference_format() {
		assertThat(new ActiveListeningModel().getFormReference("de")).isEqualTo("CommModel.ActiveListening.de.v3");
		assertThat(new FiveSentenceArgumentationModel().getFormReference("en"))
				.isEqualTo("CommModel.FiveSentenceArgumentation.en.v3");
		assertThat(new CustomCommunicationModel().getFormReference("de")).isNull();
		assertThat(new CustomCommunicationModel().hasCriteria("de")).isFalse();
		assertThat(new CustomCommunicationModel().getInstructionName("de")).isEmpty();
		for (CommunicationModel model : models) {
			String reference = model.getFormReference("de");
			if (reference != null) {
				assertThat(reference).matches("CommModel\\.[A-Z][A-Za-z0-9]{1,39}\\.[a-z]{2}\\.v[0-9]+")
						.hasSizeLessThanOrEqualTo(255);
			}
		}
	}

	@Test
	public void texts_noFallbackWithoutSpring() {
		assertThat(CommunicationModelTexts.text("ActiveListening.name", "de")).isEqualTo("Aktives Zuh\u00F6ren (Rogers)");
		assertThat(CommunicationModelTexts.text("ActiveListening.name", "fr")).isNull();
		assertThat(CommunicationModelTexts.text("ActiveListening.unknown", "de")).isNull();
		assertThat(CommunicationModelTexts.text("ActiveListening.name", "../de")).isNull();
	}
}
