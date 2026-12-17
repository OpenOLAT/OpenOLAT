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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.olat.core.util.StringHelper;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModel;
import org.olat.modules.commtrainer.manager.CommTrainerVoiceStyle;
import org.olat.modules.commtrainer.manager.FacilitatorPolicy;
import org.olat.modules.commtrainer.manager.ScenarioFields;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Email;
import org.olat.modules.commtrainer.model.CommTrainerScenario.FacilitatorBriefing;
import org.olat.modules.commtrainer.model.CommTrainerScenario.ResponseRule;
import org.olat.modules.commtrainer.model.CommTrainerScenario.SimulatedPerson;

/**
 * View model of the tab "Scenario" in the course editor of the Communication Trainer. It
 * arranges the fields of the scenario as the configuration form that an
 * Author fills in, grouped by the didactic model. The view model has no GUI
 * dependency: the form controller renders the sections and fields in their
 * order. The instructions of the AI roles are not part of the view, see
 * <code>InstructionGeneration</code>. The section <code>evaluation</code>
 * is the last section of the view; the course editor shows it in the tab
 * "Evaluation" ({@link CommTrainerEvaluationSettingsController}), the tab
 * "Scenario" shows the other sections.
 * <p>
 * The keys of the sections and fields are i18n key parts: the section
 * <code>model</code> has the title <code>section.model</code> and the hint
 * <code>section.model.hint</code>, the field <code>title</code> has the label
 * <code>field.title</code>.
 * <p>
 * The section <code>medium</code> follows the section
 * <code>scenario</code>: the medium (the selected option of the field
 * <code>channel</code>), the language as a choice of the languages of the
 * scenarios, and the communication model. The model is chosen when the
 * scenario is created: a model of OpenOlat is shown with its name and is not
 * edited here; the user defined model shows the name of the model as a text
 * field (<code>communicationModel</code>). An e-mail scenario shows the fields of its block
 * <code>email</code> next to the fields they belong to: the sender name and
 * address of the Learner in the section <code>scenario</code>, the address,
 * the first subject and the signature of the Simulated person in the section
 * <code>person</code>, where the opening line is the body of the first
 * e-mail (field <code>emailOpeningLine</code>). The labels and hints that
 * name the conversation take their e-mail variant with
 * {@link #textKey(String)}.
 *
 * Initial date: 2026-11-20<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerScenarioView {

	public static final String SECTION_MODEL = "model";
	public static final String SECTION_SCENARIO = "scenario";
	public static final String SECTION_PERSON = "person";
	public static final String SECTION_GOAL = "goal";
	public static final String SECTION_FACILITATION = "facilitation";
	public static final String SECTION_EVALUATION = "evaluation";
	public static final String SECTION_MEDIUM = "medium";

	/**
	 * The communication model of the scenario, read-only: the name of a
	 * model of OpenOlat
	 */
	public static final String FIELD_MODEL = ScenarioFields.MODEL;
	/** The name of the user defined model, a text field */
	public static final String FIELD_MODEL_NAME = ScenarioFields.MODEL_NAME;

	/** E-mail scenario: the sender name of the Learner, section scenario */
	public static final String FIELD_LEARNER_NAME = "learnerName";
	/** E-mail scenario: the e-mail address of the Learner, section scenario */
	public static final String FIELD_LEARNER_ADDRESS = "learnerAddress";
	/** E-mail scenario: the e-mail address of the Simulated person, section person */
	public static final String FIELD_PERSON_ADDRESS = "simulatedPersonAddress";
	/** E-mail scenario: the subject of the first e-mail, section person */
	public static final String FIELD_EMAIL_SUBJECT = "emailSubject";
	/**
	 * E-mail scenario: the opening line, the body of the first e-mail, in
	 * place of the field <code>openingLine</code> of the chat
	 */
	public static final String FIELD_EMAIL_OPENING_LINE = "emailOpeningLine";
	/** E-mail scenario: the closing and the signature of the Simulated person, section person */
	public static final String FIELD_PERSON_SIGNATURE = "simulatedPersonSignature";
	/** Chat scenario: the voice of the Simulated person in the voice mode, section person */
	public static final String FIELD_VOICE = "voice";
	/** Chat scenario: the mood of that voice, section person */
	public static final String FIELD_VOICE_MOOD = "voiceMood";

	/** What the Learner sees of a field */
	public enum Visibility {
		/** No statement */
		NONE,
		/** The Learner reads it before the conversation */
		BEFORE,
		/** The Learner sees it during the conversation */
		DURING,
		/** The Learner sees it in the evaluation after the conversation */
		AFTER,
		/** The Learner never sees it */
		HIDDEN
	}

	public sealed interface Field permits TextField, ListField, ChoiceField, RubricField, ValueField {
		String key();
	}

	/**
	 * A text of the scenario, one line or several lines.
	 * <code>instructionText</code> marks an English part of an instruction:
	 * the compiler copies the text word for word into the instruction of an
	 * AI role.
	 */
	public record TextField(String key, String value, boolean multiLine, Visibility visibility,
			boolean instructionText) implements Field {

		public TextField(String key, String value, boolean multiLine, Visibility visibility) {
			this(key, value, multiLine, visibility, false);
		}
	}

	/**
	 * A repeating entry of the scenario, for example the hidden interests. The
	 * label of an entry is the id of the scenario, for example "R1", or the
	 * position starting with 1.
	 */
	public record ListField(String key, List<Entry> entries, Visibility visibility) implements Field {
		//
	}

	public record Entry(String label, String text) {
		//
	}

	/**
	 * A choice of the scenario.
	 */
	public record ChoiceField(String key, List<Option> options, Visibility visibility) implements Field {
		//
	}

	/**
	 * One option of a choice. The label is the i18n key <code>i18nKey</code>,
	 * or the scenario text <code>text</code> if the key is <code>null</code>.
	 */
	public record Option(String key, String i18nKey, String text, boolean selected) {
		//
	}

	/**
	 * The criteria of the evaluation with their focus mark and the level
	 * texts 0 to 3.
	 */
	public record RubricField(String key, List<Criterion> criteria, Visibility visibility) implements Field {
		//
	}

	/**
	 * A value of the scenario with a translated label: the text is the i18n
	 * key <code>i18nKey</code>, followed by the value of the scenario file
	 * <code>code</code> in brackets if it is set.
	 */
	public record ValueField(String key, String i18nKey, String code, Visibility visibility) implements Field {
		//
	}

	public record Section(String key, List<Field> fields) {
		//
	}

	private final String modelKey;
	private final boolean customModel;
	private final CommTrainerMedium medium;
	private final boolean voiceAvailable;
	private final List<Section> sections;

	private CommTrainerScenarioView(String modelKey, boolean customModel, CommTrainerMedium medium,
			boolean voiceAvailable, List<Section> sections) {
		this.modelKey = modelKey;
		this.customModel = customModel;
		this.medium = medium;
		this.voiceAvailable = voiceAvailable;
		this.sections = List.copyOf(sections);
	}

	/**
	 * @param s A scenario with the blocks of the person, the Facilitator and
	 *        the frame
	 * @param model The communication model of the scenario, <code>null</code>
	 *        for an unknown model
	 * @param languages The languages of the scenarios of the instance. The
	 *        language of the scenario is an option also if the list does not
	 *        hold it.
	 * @param voiceAvailable true if this instance offers the voice mode
	 * @param locale The locale for the names of the model and the languages
	 * @return The view
	 */
	public static CommTrainerScenarioView of(CommTrainerScenario s, CommunicationModel model, List<String> languages,
			boolean voiceAvailable, Locale locale) {
		SimulatedPerson person = s.simulatedPerson();
		FacilitatorBriefing briefing = s.facilitatorBriefing();
		List<Section> sections = new ArrayList<>();

		sections.add(new Section(SECTION_MODEL, List.of(
				new TextField("title", s.title(), false, Visibility.BEFORE),
				new TextField("conversationGoal", s.conversationGoal(), true, Visibility.BEFORE))));

		// the block "email" of an e-mail scenario, else null
		Email email = s.isEmailMedium() ? s.email() : null;

		List<Field> scenarioFields = new ArrayList<>();
		scenarioFields.add(new TextField("setting", s.setting(), true, Visibility.BEFORE));
		scenarioFields.add(new TextField("learnerBriefing", s.learnerBriefing(), true, Visibility.BEFORE));
		if (email != null) {
			// the Learner writes as this sender
			scenarioFields.add(new TextField(FIELD_LEARNER_NAME, email.learnerName(), false, Visibility.DURING));
			scenarioFields.add(new TextField(FIELD_LEARNER_ADDRESS, email.learnerAddress(), false, Visibility.DURING));
		}
		scenarioFields.add(register(person.register()));
		scenarioFields.add(new TextField("maxLearnerTurns", Integer.toString(s.frame().maxLearnerTurns()), false, Visibility.BEFORE));
		sections.add(new Section(SECTION_SCENARIO, List.copyOf(scenarioFields)));

		// the e-mail exchange never has voice, whatever the instance offers
		boolean emailMedium = s.isEmailMedium();
		boolean voice = voiceAvailable && s.medium().voiceAllowed();
		sections.add(new Section(SECTION_MEDIUM, List.of(
				new ChoiceField("channel", List.of(
						new Option("text", "channel.text", null, !emailMedium && !voice),
						new Option("voice", "channel.voice", null, voice),
						new Option("email", "channel.email", null, emailMedium)), Visibility.NONE),
				languageChoice(s.language(), languages, locale),
				model(s, model, locale))));

		List<Field> personFields = new ArrayList<>();
		personFields.add(new TextField("personName", person.name(), false, Visibility.BEFORE));
		if (email != null) {
			personFields.add(new TextField(FIELD_PERSON_ADDRESS, email.simulatedPersonAddress(), false, Visibility.DURING));
		}
		personFields.add(new TextField("personRole", person.role(), false, Visibility.BEFORE));
		personFields.add(new TextField("learnerRole", person.learnerRole(), false, Visibility.HIDDEN, true));
		personFields.add(new TextField("personSituation", person.situation(), true, Visibility.HIDDEN));
		personFields.add(new TextField("persona", person.persona(), true, Visibility.HIDDEN));
		if (email == null) {
			// the e-mail exchange has no voice
			personFields.add(voice(person.voice()));
			personFields.add(voiceMood(person.voiceMood()));
			personFields.add(new TextField("openingLine", person.openingLine(), true, Visibility.DURING));
		} else {
			// the opening line is the body of the first e-mail, the signature
			// closes each e-mail of the Simulated person
			personFields.add(new TextField(FIELD_EMAIL_SUBJECT, email.subject(), false, Visibility.DURING));
			personFields.add(new TextField(FIELD_EMAIL_OPENING_LINE, person.openingLine(), true, Visibility.DURING));
			personFields.add(new TextField(FIELD_PERSON_SIGNATURE, email.simulatedPersonSignature(), true, Visibility.DURING));
		}
		personFields.addAll(List.of(
				new TextField("surfaceTopics", person.surfaceTopics(), true, Visibility.HIDDEN, true),
				new TextField("disclosureBlockers", person.disclosureBlockers(), true, Visibility.HIDDEN, true),
				new ListField("hiddenInterests", numbered(person.hiddenInterests()), Visibility.HIDDEN),
				new ListField("responseRules", responseRules(person.responseRules()), Visibility.HIDDEN),
				new TextField("antiPatterns", person.antiPatterns(), true, Visibility.HIDDEN, true),
				new TextField("restraintRule", person.restraintRule(), true, Visibility.HIDDEN, true),
				new TextField("closingRule", person.closingRule(), true, Visibility.HIDDEN, true),
				new TextField("topicLimits", s.frame().topicLimits(), true, Visibility.HIDDEN)));
		sections.add(new Section(SECTION_PERSON, List.copyOf(personFields)));

		sections.add(new Section(SECTION_GOAL, List.of(
				new ListField("successConditions", numbered(s.successConditions()), Visibility.HIDDEN),
				new ListField("abortCriteria", numbered(briefing.abortCriteria()), Visibility.HIDDEN))));

		sections.add(new Section(SECTION_FACILITATION, List.of(
				interventionLevel(s.frame().interventionLevelOrDefault()),
				new ListField("observationFocus", numbered(briefing.observationFocus()), Visibility.HIDDEN),
				new TextField("stuckSignal", briefing.stuckSignal(), true, Visibility.HIDDEN, true),
				new TextField("deviationExamples", briefing.deviationExamples(), true, Visibility.HIDDEN, true))));

		sections.add(new Section(SECTION_EVALUATION, List.of(
				new RubricField("rubric", s.criteria(), Visibility.AFTER),
				new TextField("summaryQuestion", briefing.summaryQuestion(), true, Visibility.HIDDEN, true))));

		return new CommTrainerScenarioView(s.modelKey(), model != null && model.isCustom(), s.medium(), voiceAvailable,
				sections);
	}

	/**
	 * @return true for an e-mail scenario: the labels and hints that name the
	 *         conversation take their e-mail variant, see
	 *         {@link #textKey(String)}
	 */
	public boolean isEmail() {
		return medium == CommTrainerMedium.EMAIL;
	}

	/**
	 * The i18n key of a label, hint or option of the form in the medium of
	 * the scenario, with the same keys and the same rule as the run view
	 * ({@link CommTrainerChatView#EMAIL_VARIANT_KEYS}).
	 *
	 * @param key An i18n key of the form, for example
	 *        <code>field.conversationGoal</code>, can be <code>null</code>
	 * @return In an e-mail scenario the e-mail variant (<code>key.email</code>)
	 *         of a key with a variant, else the key itself
	 */
	public String textKey(String key) {
		return CommTrainerChatView.textKey(medium, key);
	}

	/**
	 * @param visibility What the Learner sees of a field
	 * @return The i18n key of the visibility note in the medium of the
	 *         scenario, <code>null</code> for no note
	 */
	public String visibilityKey(Visibility visibility) {
		String key = switch (visibility) {
			case BEFORE -> "visibility.before";
			case DURING -> "visibility.during";
			case AFTER -> "visibility.after";
			case HIDDEN -> "visibility.hidden";
			case NONE -> null;
		};
		return textKey(key);
	}

	/**
	 * @return The key of the communication model of the shown scenario
	 */
	public String getModelKey() {
		return modelKey;
	}

	/**
	 * @return true if the scenario has the user defined model: the form
	 *         edits the name of the model
	 */
	public boolean isCustomModel() {
		return customModel;
	}

	/**
	 * @return true if the view was made for an instance with the voice mode
	 */
	public boolean isVoiceAvailable() {
		return voiceAvailable;
	}

	public List<Section> getSections() {
		return sections;
	}

	/**
	 * The communication model in the section of the medium. The user defined
	 * model shows the name of the model as a text field; a model of OpenOlat
	 * shows its name in the locale, read-only. An unknown model shows the
	 * name of the scenario, else its key.
	 *
	 * @param model The model of the scenario, <code>null</code> if unknown
	 * @return The field of the model
	 */
	static TextField model(CommTrainerScenario s, CommunicationModel model, Locale locale) {
		if (model != null && model.isCustom()) {
			return new TextField(FIELD_MODEL_NAME, s.communicationModel(), false, Visibility.BEFORE);
		}
		String name;
		if (model != null) {
			name = model.getName(locale);
		} else if (StringHelper.containsNonWhitespace(s.communicationModel())) {
			name = s.communicationModel();
		} else {
			name = s.modelKey() == null ? "" : s.modelKey();
		}
		return new TextField(FIELD_MODEL, name, false, Visibility.BEFORE);
	}

	/**
	 * The language of the scenario as a choice of the languages of the
	 * scenarios, each with its name in the locale. A language of the scenario
	 * that the list does not hold, for example a language that the
	 * administrator removed later, is the last option.
	 *
	 * @param selected The language of the scenario, can be <code>null</code>
	 * @param languages The languages of the scenarios of the instance
	 * @return The choice, the option key is the language code
	 */
	static ChoiceField languageChoice(String selected, List<String> languages, Locale locale) {
		List<Option> options = new ArrayList<>(languages.size() + 1);
		for (String language : languages) {
			if (language != null && options.stream().noneMatch(o -> o.key().equals(language))) {
				options.add(new Option(language, null, languageName(language, locale), language.equals(selected)));
			}
		}
		if (StringHelper.containsNonWhitespace(selected) && options.stream().noneMatch(o -> o.key().equals(selected))) {
			options.add(new Option(selected, null, languageName(selected, locale), true));
		}
		return new ChoiceField(ScenarioFields.LANGUAGE, options, Visibility.NONE);
	}

	/**
	 * "Sie" or "du": how the Simulated person and the Learner address each
	 * other. The prototype supports both options, the instructions use the
	 * form of address of the scenario. Another value of the scenario is shown
	 * as a third, selected option.
	 */
	private static ChoiceField register(String register) {
		String value = register == null ? "" : register.trim();
		boolean formal = "Sie".equals(value);
		boolean informal = "du".equalsIgnoreCase(value);
		List<Option> options = new ArrayList<>();
		options.add(new Option("formal", "register.formal", null, formal));
		options.add(new Option("informal", "register.informal", null, informal));
		if (!formal && !informal) {
			options.add(new Option("scenario", null, register, true));
		}
		return new ChoiceField("register", options, Visibility.BEFORE);
	}

	/**
	 * The voice of the Simulated person in the voice mode: female or male. A
	 * scenario without a voice uses the voice of the instance, shown as a
	 * third, selected option.
	 */
	static ChoiceField voice(String voice) {
		boolean female = CommTrainerVoiceStyle.FEMALE.equals(voice);
		boolean male = CommTrainerVoiceStyle.MALE.equals(voice);
		List<Option> options = new ArrayList<>();
		options.add(new Option(CommTrainerVoiceStyle.FEMALE, "voice.option.female", null, female));
		options.add(new Option(CommTrainerVoiceStyle.MALE, "voice.option.male", null, male));
		if (!female && !male) {
			options.add(new Option("instance", "voice.option.instance", null, true));
		}
		return new ChoiceField(FIELD_VOICE, options, Visibility.DURING);
	}

	/**
	 * The mood of the voice: the translated emotion (<code>voice.mood.VALUE</code>)
	 * and the value of the scenario file, or "none".
	 */
	static ValueField voiceMood(String mood) {
		if (CommTrainerVoiceStyle.isMood(mood)) {
			return new ValueField(FIELD_VOICE_MOOD, "voice.mood." + mood, mood, Visibility.DURING);
		}
		return new ValueField(FIELD_VOICE_MOOD, "voice.mood.none", null, Visibility.DURING);
	}

	/**
	 * The intervention levels 0 to 3 with the texts of the run view: the
	 * level at the start of a conversation, the Learner can change it.
	 *
	 * @param selected The level of the scenario
	 */
	static ChoiceField interventionLevel(int selected) {
		List<Option> options = new ArrayList<>();
		for (int i = FacilitatorPolicy.MIN_LEVEL; i <= FacilitatorPolicy.MAX_LEVEL; i++) {
			options.add(new Option(Integer.toString(i), "level." + i, null, i == selected));
		}
		return new ChoiceField(ScenarioFields.INTERVENTION_LEVEL, options, Visibility.DURING);
	}

	private static List<Entry> numbered(List<String> texts) {
		List<Entry> entries = new ArrayList<>();
		if (texts != null) {
			for (int i = 0; i < texts.size(); i++) {
				entries.add(new Entry(Integer.toString(i + 1), texts.get(i)));
			}
		}
		return entries;
	}

	private static List<Entry> responseRules(List<ResponseRule> rules) {
		List<Entry> entries = new ArrayList<>();
		if (rules != null) {
			for (ResponseRule rule : rules) {
				entries.add(new Entry(rule.id(), rule.rule()));
			}
		}
		return entries;
	}

	/**
	 * @return The name of the language in the locale and the code, for
	 *         example "Deutsch (de)", or the code alone
	 */
	static String languageName(String code, Locale locale) {
		if (!StringHelper.containsNonWhitespace(code)) {
			return "";
		}
		String name = Locale.forLanguageTag(code).getDisplayLanguage(locale);
		if (!StringHelper.containsNonWhitespace(name) || name.equalsIgnoreCase(code)) {
			return code;
		}
		return name + " (" + code + ")";
	}
}
