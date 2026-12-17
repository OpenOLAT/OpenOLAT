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
package org.olat.modules.commtrainer.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.junit.Test;
import org.olat.modules.commtrainer.communicationmodel.ActiveListeningModel;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModel;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModels;
import org.olat.modules.commtrainer.communicationmodel.CustomCommunicationModel;
import org.olat.modules.commtrainer.manager.CommTrainerTestScenarios;
import org.olat.modules.commtrainer.manager.CommTrainerVoiceStyle;
import org.olat.modules.commtrainer.manager.FacilitatorPolicy;
import org.olat.modules.commtrainer.manager.InstructionGeneration;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;
import org.olat.modules.commtrainer.model.CommTrainerScenario.ResponseRule;
import org.olat.modules.commtrainer.model.CommTrainerScenario.SimulatedPerson;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.ChoiceField;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.Entry;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.Field;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.ListField;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.Option;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.RubricField;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.Section;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.TextField;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.ValueField;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.Visibility;

/**
 * The tab "Scenario" of the course editor shows every field of the configured
 * scenario, in the order of the didactic model, and the three instruction
 * texts of the compiler. The medium, the language and the communication
 * model follow the scenario; the model is shown, not chosen.
 *
 * Initial date: 2026-11-20<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerScenarioViewTest {

	/** The fields of the block "email" of an e-mail scenario */
	private static final List<String> EMAIL_FIELDS = List.of(CommTrainerScenarioView.FIELD_LEARNER_NAME,
			CommTrainerScenarioView.FIELD_LEARNER_ADDRESS, CommTrainerScenarioView.FIELD_PERSON_ADDRESS,
			CommTrainerScenarioView.FIELD_EMAIL_SUBJECT, CommTrainerScenarioView.FIELD_EMAIL_OPENING_LINE,
			CommTrainerScenarioView.FIELD_PERSON_SIGNATURE);

	/** The languages of the scenarios of the instance */
	private static final List<String> LANGUAGES = List.of("de", "en");
	private static final List<CommunicationModel> MODELS = CommunicationModels.createBuiltInModels();

	private final CommTrainerScenario scenario = CommTrainerTestScenarios.activeListening();
	private final CommTrainerScenarioView view = viewOf(scenario, false);

	/**
	 * @return The view of the scenario with its model and the languages
	 *         <code>de</code> and <code>en</code>
	 */
	private static CommTrainerScenarioView viewOf(CommTrainerScenario s, boolean voiceAvailable) {
		return CommTrainerScenarioView.of(s, model(s.modelKey()), LANGUAGES, voiceAvailable, Locale.GERMAN);
	}

	private static CommunicationModel model(String key) {
		return MODELS.stream().filter(m -> m.getKey().equals(key)).findFirst().orElse(null);
	}

	@Test
	public void sections_inDidacticOrder() {
		assertThat(view.getSections()).extracting(Section::key).containsExactly(
				CommTrainerScenarioView.SECTION_MODEL, CommTrainerScenarioView.SECTION_SCENARIO,
				CommTrainerScenarioView.SECTION_MEDIUM, CommTrainerScenarioView.SECTION_PERSON,
				CommTrainerScenarioView.SECTION_GOAL, CommTrainerScenarioView.SECTION_FACILITATION,
				CommTrainerScenarioView.SECTION_EVALUATION);
	}

	@Test
	public void fieldKeys_unique() {
		List<String> keys = allFields().stream().map(Field::key).toList();
		assertThat(keys).doesNotHaveDuplicates();
	}

	@Test
	public void everyScenarioText_isShown() {
		SimulatedPerson person = scenario.simulatedPerson();
		Map<String, TextField> texts = allFields().stream()
				.filter(TextField.class::isInstance).map(TextField.class::cast)
				.collect(Collectors.toMap(TextField::key, Function.identity()));

		assertThat(texts.get("title").value()).isEqualTo(scenario.title());
		assertThat(texts.get("conversationGoal").value()).isEqualTo(scenario.conversationGoal());
		assertThat(texts.get("setting").value()).isEqualTo(scenario.setting());
		assertThat(texts.get("learnerBriefing").value()).isEqualTo(scenario.learnerBriefing());
		assertThat(texts.get("maxLearnerTurns").value()).isEqualTo(Integer.toString(scenario.frame().maxLearnerTurns()));
		assertThat(texts.get("personName").value()).isEqualTo(person.name());
		assertThat(texts.get("personRole").value()).isEqualTo(person.role());
		assertThat(texts.get("personSituation").value()).isEqualTo(person.situation());
		assertThat(texts.get("persona").value()).isEqualTo(person.persona());
		assertThat(texts.get("openingLine").value()).isEqualTo(person.openingLine());
		assertThat(texts.get("topicLimits").value()).isEqualTo(scenario.frame().topicLimits());
		assertThat(field("language", ChoiceField.class).options()).filteredOn(Option::selected)
				.extracting(Option::text).containsExactly("Deutsch (de)");
	}

	@Test
	public void lists_inScenarioOrder() {
		assertThat(entryTexts("hiddenInterests")).containsExactlyElementsOf(scenario.simulatedPerson().hiddenInterests());
		assertThat(entryTexts("successConditions")).containsExactlyElementsOf(scenario.successConditions());
		assertThat(entryTexts("abortCriteria")).containsExactlyElementsOf(scenario.facilitatorBriefing().abortCriteria());
		assertThat(entryTexts("observationFocus")).containsExactlyElementsOf(scenario.facilitatorBriefing().observationFocus());

		List<ResponseRule> rules = scenario.simulatedPerson().responseRules();
		ListField ruleField = field("responseRules", ListField.class);
		assertThat(ruleField.entries()).extracting(Entry::label).containsExactlyElementsOf(rules.stream().map(ResponseRule::id).toList());
		assertThat(ruleField.entries()).extracting(Entry::text).containsExactlyElementsOf(rules.stream().map(ResponseRule::rule).toList());
		assertThat(field("hiddenInterests", ListField.class).entries()).extracting(Entry::label).startsWith("1", "2");
	}

	@Test
	public void rubric_criteriaWithFourLevels() {
		RubricField rubric = field("rubric", RubricField.class);
		assertThat(rubric.criteria()).extracting(Criterion::id).containsExactly("K1", "K2", "K3", "K4", "K5", "K6");
		assertThat(rubric.criteria()).extracting(Criterion::focus).containsExactly(false, true, true, false, false, false);
		for (int i = 0; i < rubric.criteria().size(); i++) {
			Criterion criterion = rubric.criteria().get(i);
			assertThat(criterion.levels()).hasSize(4).allSatisfy(level -> assertThat(level).isNotBlank());
			assertThat(criterion.levels()).containsExactlyElementsOf(scenario.criteria().get(i).levels());
			assertThat(criterion.name()).isEqualTo(scenario.criteria().get(i).name());
			assertThat(criterion.description()).isEqualTo(scenario.criteria().get(i).description());
		}
		assertThat(rubric.visibility()).isEqualTo(Visibility.AFTER);
	}

	/**
	 * The section of the learning objective has no model choice: the model
	 * is set when the scenario is created.
	 */
	@Test
	public void modelSection_titleAndGoal() {
		assertThat(sectionFieldKeys(CommTrainerScenarioView.SECTION_MODEL)).containsExactly("title", "conversationGoal");
		assertThat(allFields()).noneMatch(f -> f instanceof ChoiceField && CommTrainerScenarioView.FIELD_MODEL.equals(f.key()));
	}

	/**
	 * A model of OpenOlat is shown with its name in the locale, read-only.
	 */
	@Test
	public void model_nameOfTheModel() {
		TextField model = field(CommTrainerScenarioView.FIELD_MODEL, TextField.class);
		assertThat(model.value()).isEqualTo(model(ActiveListeningModel.KEY).getName(Locale.GERMAN)).isNotBlank();
		assertThat(view.getModelKey()).isEqualTo(scenario.modelKey()).isEqualTo(ActiveListeningModel.KEY);
		assertThat(view.isCustomModel()).isFalse();
		assertThat(allFields()).noneMatch(f -> CommTrainerScenarioView.FIELD_MODEL_NAME.equals(f.key()));
	}

	/**
	 * The user defined model shows the name of the model as a text field, in
	 * place of the read-only model.
	 */
	@Test
	public void model_customShowsTheName() {
		CommTrainerScenario custom = copy(CustomCommunicationModel.KEY, "Harvard-Konzept", "Sie");
		CommTrainerScenarioView customView = viewOf(custom, false);
		assertThat(customView.isCustomModel()).isTrue();
		assertThat(sectionFieldKeys(customView, CommTrainerScenarioView.SECTION_MEDIUM))
				.containsExactly("channel", "language", CommTrainerScenarioView.FIELD_MODEL_NAME);
		assertThat(field(customView, CommTrainerScenarioView.FIELD_MODEL_NAME, TextField.class).value())
				.isEqualTo("Harvard-Konzept");
		assertThat(allFields(customView)).noneMatch(f -> CommTrainerScenarioView.FIELD_MODEL.equals(f.key()));
	}

	/**
	 * A model that the instance does not know shows the name of the scenario,
	 * else its key.
	 */
	@Test
	public void model_unknownShowsTheNameOfTheScenario() {
		CommTrainerScenario unknown = copy("RetiredModel", "Altes Modell", "Sie");
		assertThat(field(viewOf(unknown, false), CommTrainerScenarioView.FIELD_MODEL, TextField.class).value())
				.isEqualTo("Altes Modell");
		CommTrainerScenario withoutName = copy("RetiredModel", null, "Sie");
		assertThat(field(viewOf(withoutName, false), CommTrainerScenarioView.FIELD_MODEL, TextField.class).value())
				.isEqualTo("RetiredModel");
	}

	/**
	 * The language is a choice of the languages of the instance with their
	 * names; the language of the scenario is selected.
	 */
	@Test
	public void language_choiceOfTheInstance() {
		ChoiceField language = field("language", ChoiceField.class);
		assertThat(language.options()).extracting(Option::key, Option::text, Option::selected).containsExactly(
				tuple("de", "Deutsch (de)", true), tuple("en", "Englisch (en)", false));
		assertThat(language.options()).extracting(Option::i18nKey).containsOnlyNulls();
	}

	/**
	 * A language that the administrator removed stays an option of the
	 * scenario, selected and last.
	 */
	@Test
	public void language_removedLanguageStaysSelectable() {
		ChoiceField language = CommTrainerScenarioView.languageChoice("fr", List.of("de", "en"), Locale.GERMAN);
		assertThat(language.options()).extracting(Option::key).containsExactly("de", "en", "fr");
		assertThat(selectedKeys(language)).containsExactly("fr");

		ChoiceField duplicate = CommTrainerScenarioView.languageChoice(null, List.of("de", "de"), Locale.GERMAN);
		assertThat(duplicate.options()).extracting(Option::key).containsExactly("de");
		assertThat(duplicate.options()).noneMatch(Option::selected);
	}

	/**
	 * The i18n files are pure ASCII, every other character is a unicode
	 * escape. A raw umlaut shows as two wrong characters.
	 */
	@Test
	public void i18nFiles_pureAscii() throws IOException {
		for (String language : List.of("de", "en")) {
			try (InputStream in = CommTrainerScenarioView.class.getResourceAsStream("_i18n/LocalStrings_" + language + ".properties")) {
				assertThat(in).as("i18n file " + language).isNotNull();
				byte[] bytes = in.readAllBytes();
				for (int i = 0; i < bytes.length; i++) {
					assertThat(bytes[i] & 0xFF).as(language + ": byte " + i).isLessThan(0x80);
				}
			}
		}
	}

	@Test
	public void releaseExamples_selectTheirModel() {
		for (CommTrainerScenario example : CommTrainerTestScenarios.releaseExamples()) {
			CommTrainerScenarioView loaded = viewOf(example, true);
			assertThat(loaded.getModelKey()).isEqualTo(example.modelKey());
			assertThat(field(loaded, CommTrainerScenarioView.FIELD_MODEL, TextField.class).value())
					.isEqualTo(model(example.modelKey()).getName(Locale.GERMAN));
			assertThat(loaded.isVoiceAvailable()).isTrue();
		}
	}

	@Test
	public void newScenarioFields_shownAsEnglishInstructionText() {
		SimulatedPerson person = scenario.simulatedPerson();
		Map<String, TextField> texts = textFields(view);
		Map<String, String> expected = Map.of(
				"learnerRole", person.learnerRole(),
				"surfaceTopics", person.surfaceTopics(),
				"disclosureBlockers", person.disclosureBlockers(),
				"antiPatterns", person.antiPatterns(),
				"restraintRule", person.restraintRule(),
				"closingRule", person.closingRule(),
				"stuckSignal", scenario.facilitatorBriefing().stuckSignal(),
				"deviationExamples", scenario.facilitatorBriefing().deviationExamples(),
				"summaryQuestion", scenario.facilitatorBriefing().summaryQuestion());
		expected.forEach((key, value) -> {
			assertThat(texts.get(key).value()).as(key).isEqualTo(value).isNotBlank();
			assertThat(texts.get(key).instructionText()).as(key).isTrue();
			assertThat(texts.get(key).visibility()).as(key).isEqualTo(Visibility.HIDDEN);
		});
		assertThat(texts.values()).filteredOn(TextField::instructionText).hasSize(expected.size());
		assertThat(texts).doesNotContainKey("modelKey");
	}

	@Test
	public void newScenarioFields_inTheirSections() {
		assertThat(sectionFieldKeys(CommTrainerScenarioView.SECTION_PERSON)).containsExactly(
				"personName", "personRole", "learnerRole", "personSituation", "persona",
				CommTrainerScenarioView.FIELD_VOICE, CommTrainerScenarioView.FIELD_VOICE_MOOD, "openingLine",
				"surfaceTopics", "disclosureBlockers", "hiddenInterests", "responseRules", "antiPatterns",
				"restraintRule", "closingRule", "topicLimits");
		assertThat(sectionFieldKeys(CommTrainerScenarioView.SECTION_FACILITATION))
				.endsWith("observationFocus", "stuckSignal", "deviationExamples");
		assertThat(sectionFieldKeys(CommTrainerScenarioView.SECTION_EVALUATION))
				.startsWith("rubric", "summaryQuestion");
		assertThat(sectionFieldKeys(CommTrainerScenarioView.SECTION_MEDIUM))
				.containsExactly("channel", "language", CommTrainerScenarioView.FIELD_MODEL);
	}

	/**
	 * The voice and its mood are shown in the section of the Simulated
	 * person, read-only. The default scenario has a male voice and the mood
	 * "frustrated".
	 */
	@Test
	public void voiceAndMood_ofTheScenario() {
		ChoiceField voice = field(CommTrainerScenarioView.FIELD_VOICE, ChoiceField.class);
		assertThat(voice.options()).extracting(Option::key, Option::i18nKey).containsExactly(
				tuple("female", "voice.option.female"), tuple("male", "voice.option.male"));
		assertThat(selectedKeys(voice)).containsExactly("male");
		assertThat(voice.visibility()).isEqualTo(Visibility.DURING);

		ValueField mood = field(CommTrainerScenarioView.FIELD_VOICE_MOOD, ValueField.class);
		assertThat(mood.i18nKey()).isEqualTo("voice.mood.frustrated");
		assertThat(mood.code()).isEqualTo("frustrated");
	}

	@Test
	public void voiceAndMood_missingInTheScenario() {
		ChoiceField voice = CommTrainerScenarioView.voice(null);
		assertThat(voice.options()).extracting(Option::key).containsExactly("female", "male", "instance");
		assertThat(selectedKeys(voice)).containsExactly("instance");
		assertThat(selectedKeys(CommTrainerScenarioView.voice("female"))).containsExactly("female");

		ValueField none = CommTrainerScenarioView.voiceMood(null);
		assertThat(none.i18nKey()).isEqualTo("voice.mood.none");
		assertThat(none.code()).isNull();
		assertThat(CommTrainerScenarioView.voiceMood("ecstatic").i18nKey()).isEqualTo("voice.mood.none");
	}

	@Test
	public void voiceAndMood_notInEmailScenario() {
		CommTrainerScenarioView emailView = viewOf(CommTrainerTestScenarios.email(), true);
		assertThat(sectionFieldKeys(emailView, CommTrainerScenarioView.SECTION_PERSON))
			.doesNotContain(CommTrainerScenarioView.FIELD_VOICE, CommTrainerScenarioView.FIELD_VOICE_MOOD);
	}

	/**
	 * Every mood, the labels and the options have a text in German and in
	 * English.
	 */
	@Test
	public void voiceAndMood_i18n() throws IOException {
		Properties de = i18n("de");
		Properties en = i18n("en");
		List<String> keys = new ArrayList<>(List.of("field.voice", "field.voiceMood", "voice.option.female",
				"voice.option.male", "voice.option.instance", "voice.mood.none"));
		for (String mood : CommTrainerVoiceStyle.MOODS) {
			keys.add("voice.mood." + mood);
		}
		for (String key : keys) {
			assertThat(de.getProperty(key)).as("de: " + key).isNotBlank();
			assertThat(en.getProperty(key)).as("en: " + key).isNotBlank();
		}
		assertThat(de.getProperty("field.voice")).isEqualTo("Stimme");
		assertThat(de.getProperty("field.voiceMood")).isEqualTo("Stimmung der Stimme");
		assertThat(de.getProperty("voice.option.male")).isEqualTo("M\u00E4nnlich");
	}

	@Test
	public void register_formalSelected() {
		assertThat(selectedKeys(field("register", ChoiceField.class))).containsExactly("formal");
		CommTrainerScenario other = copy(scenario.modelKey(), scenario.communicationModel(), "du");
		assertThat(selectedKeys(field(viewOf(other, false), "register", ChoiceField.class)))
				.containsExactly("informal");
	}

	/**
	 * QA finding: the editor marked "du" as not in the prototype. The
	 * scenario Gewaltfreie Kommunikation uses "du".
	 */
	@Test
	public void register_bothOptionsInPrototype() {
		ChoiceField register = field("register", ChoiceField.class);
		assertThat(register.options())
				.extracting(Option::key, Option::selected)
				.containsExactly(tuple("formal", true), tuple("informal", false));

		CommTrainerScenarioView gfk = viewOf(CommTrainerTestScenarios.nonviolentCommunication(), false);
		assertThat(field(gfk, "register", ChoiceField.class).options())
				.extracting(Option::key, Option::selected)
				.containsExactly(tuple("formal", false), tuple("informal", true));
	}

	/**
	 * The placeholders of the concept that the product does not implement
	 * are not part of the form.
	 */
	@Test
	public void conceptPlaceholders_notInTheForm() {
		assertThat(allFields()).extracting(Field::key)
			.doesNotContain("difficulty", "endCondition", "mode", "learnerChangesLevel", "evaluationResult");
	}

	@Test
	public void interventionLevel_defaultOfPolicy() {
		ChoiceField level = field("interventionLevel", ChoiceField.class);
		assertThat(level.options()).extracting(Option::i18nKey).containsExactly("level.0", "level.1", "level.2", "level.3");
		assertThat(scenario.frame().interventionLevel()).isNull();
		assertThat(selectedKeys(level)).containsExactly(Integer.toString(FacilitatorPolicy.DEFAULT_LEVEL));
	}

	@Test
	public void interventionLevel_followsScenario() {
		for (int i = FacilitatorPolicy.MIN_LEVEL; i <= FacilitatorPolicy.MAX_LEVEL; i++) {
			CommTrainerScenario s = withInterventionLevel(scenario, i);
			ChoiceField level = field(viewOf(s, false),
					"interventionLevel", ChoiceField.class);
			assertThat(selectedKeys(level)).as("level " + i).containsExactly(Integer.toString(i));
		}
	}

	static CommTrainerScenario withInterventionLevel(CommTrainerScenario s, Integer level) {
		return new CommTrainerScenario(s.modelKey(), s.language(), s.title(), s.communicationModel(), s.setting(),
				s.learnerBriefing(), s.conversationGoal(), s.successConditions(), s.simulatedPerson(),
				s.facilitatorBriefing(), new CommTrainerScenario.Frame(s.frame().topicLimits(), s.frame().maxLearnerTurns(), level),
				s.criteria(), s.medium(), s.email());
	}

	@Test
	public void channel_followsVoiceAvailability() {
		assertThat(selectedKeys(field("channel", ChoiceField.class))).containsExactly("text");
		CommTrainerScenarioView voiceView = viewOf(scenario, true);
		assertThat(selectedKeys(field(voiceView, "channel", ChoiceField.class))).containsExactly("voice");
	}

	/**
	 * An e-mail scenario shows the medium e-mail and never voice, also on an
	 * instance with voice.
	 */
	@Test
	public void channel_emailScenarioNeverVoice() {
		CommTrainerScenario email = CommTrainerTestScenarios.email();
		for (boolean voiceAvailable : new boolean[] { false, true }) {
			CommTrainerScenarioView emailView = viewOf(email, voiceAvailable);
			assertThat(selectedKeys(field(emailView, "channel", ChoiceField.class))).containsExactly("email");
		}
		assertThat(field("channel", ChoiceField.class).options()).extracting(Option::key)
			.containsExactly("text", "voice", "email");
	}

	/**
	 * An e-mail scenario shows the fields of its block "email" as disabled
	 * example fields next to the fields they belong to: the sender of the
	 * Learner after the brief, the address of the Simulated person after its
	 * name, the first subject and the signature around the first e-mail.
	 */
	@Test
	public void emailScenario_emailFieldsInTheirSections() {
		CommTrainerScenario email = CommTrainerTestScenarios.email();
		CommTrainerScenarioView emailView = viewOf(email, false);

		assertThat(sectionFieldKeys(emailView, CommTrainerScenarioView.SECTION_SCENARIO)).containsExactly(
				"setting", "learnerBriefing", CommTrainerScenarioView.FIELD_LEARNER_NAME,
				CommTrainerScenarioView.FIELD_LEARNER_ADDRESS, "register", "maxLearnerTurns");
		assertThat(sectionFieldKeys(emailView, CommTrainerScenarioView.SECTION_PERSON)).startsWith(
				"personName", CommTrainerScenarioView.FIELD_PERSON_ADDRESS, "personRole", "learnerRole", "personSituation",
				"persona", CommTrainerScenarioView.FIELD_EMAIL_SUBJECT, CommTrainerScenarioView.FIELD_EMAIL_OPENING_LINE,
				CommTrainerScenarioView.FIELD_PERSON_SIGNATURE, "surfaceTopics")
			.doesNotContain("openingLine");

		Map<String, TextField> texts = textFields(emailView);
		assertThat(texts.get(CommTrainerScenarioView.FIELD_LEARNER_NAME).value()).isEqualTo("Kundendienst Steueramt");
		assertThat(texts.get(CommTrainerScenarioView.FIELD_LEARNER_ADDRESS).value()).isEqualTo("kundendienst@steueramt.example.ch");
		assertThat(texts.get(CommTrainerScenarioView.FIELD_PERSON_ADDRESS).value()).isEqualTo("kim.muster@example.ch");
		assertThat(texts.get(CommTrainerScenarioView.FIELD_EMAIL_SUBJECT).value()).isEqualTo("Mahnung vom 3. November");
		assertThat(texts.get(CommTrainerScenarioView.FIELD_EMAIL_OPENING_LINE).value())
			.isEqualTo(email.simulatedPerson().openingLine());
		assertThat(texts.get(CommTrainerScenarioView.FIELD_PERSON_SIGNATURE).value())
			.isEqualTo(email.email().simulatedPersonSignature()).endsWith("\nKim Muster");
		assertThat(texts.get(CommTrainerScenarioView.FIELD_PERSON_SIGNATURE).multiLine()).isTrue();
		assertThat(texts.get(CommTrainerScenarioView.FIELD_EMAIL_OPENING_LINE).multiLine()).isTrue();
		assertThat(texts.get(CommTrainerScenarioView.FIELD_EMAIL_SUBJECT).multiLine()).isFalse();
		for (String key : EMAIL_FIELDS) {
			assertThat(texts.get(key).visibility()).as(key).isEqualTo(Visibility.DURING);
			assertThat(texts.get(key).instructionText()).as(key).isFalse();
		}
		assertThat(allFields(emailView).stream().map(Field::key).toList()).doesNotHaveDuplicates();
	}

	@Test
	public void chatScenario_noEmailFields() {
		assertThat(allFields().stream().map(Field::key).toList()).doesNotContainAnyElementsOf(EMAIL_FIELDS)
			.contains("openingLine");
	}

	/**
	 * Every field of a chat and of an e-mail scenario has its label in German
	 * and in English, as the form controller builds it.
	 */
	@Test
	public void fieldLabels_inBothLanguages() throws IOException {
		Properties de = i18n("de");
		Properties en = i18n("en");
		CommTrainerScenarioView emailView = viewOf(CommTrainerTestScenarios.email(), false);
		List<Field> fields = new ArrayList<>(allFields());
		fields.addAll(allFields(emailView));
		for (Field field : fields) {
			// a list is one text area with one entry per line, labelled with the field
			String label = "field." + field.key();
			assertThat(de.getProperty(label)).as("de: " + label).isNotBlank();
			assertThat(en.getProperty(label)).as("en: " + label).isNotBlank();
		}
		assertThat(de.getProperty("channel.email")).isEqualTo("E-Mail-Verkehr");
	}

	/**
	 * In an e-mail scenario every title, hint, label, visibility note, option
	 * and instruction title of the tab names the e-mail exchange: the form
	 * takes each key through {@link CommTrainerScenarioView#textKey(String)}, the
	 * same rule as the run view. A chat scenario keeps its keys.
	 */
	@Test
	public void emailScenario_textsNameTheEmailExchange() throws IOException {
		Properties de = i18n("de");
		Properties en = i18n("en");
		CommTrainerScenarioView emailView = viewOf(CommTrainerTestScenarios.email(), false);
		assertThat(emailView.isEmail()).isTrue();
		assertThat(view.isEmail()).isFalse();

		for (String key : formTextKeys(emailView)) {
			String emailKey = emailView.textKey(key);
			assertThat(de.getProperty(emailKey)).as("de: " + emailKey).isNotBlank()
				.doesNotContain("Gespr").doesNotContain("Beitr");
			assertThat(en.getProperty(emailKey)).as("en: " + emailKey).isNotBlank()
				.doesNotContain("conversation").doesNotContain(" turn");
		}
		for (String key : formTextKeys(view)) {
			assertThat(view.textKey(key)).as(key).isEqualTo(key);
			assertThat(de.getProperty(key)).as("de: " + key).isNotBlank();
			assertThat(en.getProperty(key)).as("en: " + key).isNotBlank();
		}

		assertThat(emailView.textKey("field.maxLearnerTurns")).isEqualTo("field.maxLearnerTurns.email");
		assertThat(emailView.textKey("visibility.hidden")).isEqualTo("visibility.hidden");
		assertThat(emailView.textKey(null)).isNull();
		assertThat(de.getProperty("field.maxLearnerTurns.email")).isEqualTo("H" + (char) 0x00F6 + "chstzahl E-Mails");
		assertThat(de.getProperty("field.conversationGoal.email")).isEqualTo("Ziel des E-Mail-Verkehrs");
		assertThat(de.getProperty("section.medium.hint.email")).doesNotContain("spricht");
	}

	/**
	 * @return The i18n keys of the texts that the form shows for a view, as
	 *         the form builds them before the medium: intro, section titles and
	 *         hints, field labels, visibility notes, options and instruction
	 *         titles. Without the options of the communication models: they
	 *         are names of models, independent of the medium.
	 */
	private static List<String> formTextKeys(CommTrainerScenarioView v) {
		List<String> keys = new ArrayList<>(List.of("config.scenario.intro", "instructions.title", "instructions.hint",
				"visibility.before", "visibility.during", "visibility.after", "visibility.hidden", "rubric.criterion",
				"rubric.focus"));
		for (Section section : v.getSections()) {
			keys.add("section." + section.key());
			keys.add("section." + section.key() + ".hint");
			for (Field field : section.fields()) {
				keys.add("field." + field.key());
				if (field instanceof ChoiceField choice && !CommTrainerScenarioView.FIELD_MODEL.equals(choice.key())) {
					choice.options().stream().map(Option::i18nKey).filter(k -> k != null).forEach(keys::add);
				}
			}
		}
		for (String role : List.of(InstructionGeneration.ROLE_SIMULATED_PERSON, InstructionGeneration.ROLE_MONITOR,
				InstructionGeneration.ROLE_EVALUATION, InstructionGeneration.ROLE_SPELLING)) {
			keys.add("instructions." + role);
		}
		return keys;
	}

	private static Properties i18n(String language) throws IOException {
		Properties properties = new Properties();
		try (InputStream in = CommTrainerScenarioView.class.getResourceAsStream("_i18n/LocalStrings_" + language + ".properties")) {
			assertThat(in).as("i18n file " + language).isNotNull();
			properties.load(in);
		}
		return properties;
	}

	@Test
	public void languageName_ofCode() {
		assertThat(CommTrainerScenarioView.languageName("de", Locale.ENGLISH)).isEqualTo("German (de)");
		assertThat(CommTrainerScenarioView.languageName("", Locale.ENGLISH)).isEmpty();
	}

	/**
	 * @return A copy of the default scenario with another model and register
	 */
	private CommTrainerScenario copy(String modelKey, String model, String register) {
		SimulatedPerson p = scenario.simulatedPerson();
		SimulatedPerson person = new SimulatedPerson(p.name(), p.role(), p.situation(), p.persona(), register,
				p.openingLine(), p.hiddenInterests(), p.responseRules(), p.learnerRole(), p.surfaceTopics(),
				p.disclosureBlockers(), p.antiPatterns(), p.restraintRule(), p.closingRule(), p.voice(), p.voiceMood());
		CommTrainerScenario s = scenario;
		return new CommTrainerScenario(modelKey, s.language(), s.title(), model, s.setting(), s.learnerBriefing(),
				s.conversationGoal(), s.successConditions(), person, s.facilitatorBriefing(), s.frame(), s.criteria(),
				s.medium(), s.email());
	}

	private static Map<String, TextField> textFields(CommTrainerScenarioView v) {
		return allFields(v).stream()
				.filter(TextField.class::isInstance).map(TextField.class::cast)
				.collect(Collectors.toMap(TextField::key, Function.identity()));
	}

	private List<String> sectionFieldKeys(String sectionKey) {
		return sectionFieldKeys(view, sectionKey);
	}

	private static List<String> sectionFieldKeys(CommTrainerScenarioView v, String sectionKey) {
		return v.getSections().stream().filter(s -> s.key().equals(sectionKey)).findFirst().orElseThrow()
				.fields().stream().map(Field::key).toList();
	}

	private List<Field> allFields() {
		return allFields(view);
	}

	private static List<Field> allFields(CommTrainerScenarioView v) {
		List<Field> fields = new ArrayList<>();
		for (Section section : v.getSections()) {
			fields.addAll(section.fields());
		}
		return fields;
	}

	private <T extends Field> T field(String key, Class<T> type) {
		return field(view, key, type);
	}

	private static <T extends Field> T field(CommTrainerScenarioView v, String key, Class<T> type) {
		Field field = allFields(v).stream().filter(f -> f.key().equals(key)).findFirst().orElseThrow();
		assertThat(field).isInstanceOf(type);
		return type.cast(field);
	}

	private List<String> entryTexts(String key) {
		return field(key, ListField.class).entries().stream().map(Entry::text).toList();
	}

	private static List<String> selectedKeys(ChoiceField field) {
		return field.options().stream().filter(Option::selected).map(Option::key).toList();
	}
}
