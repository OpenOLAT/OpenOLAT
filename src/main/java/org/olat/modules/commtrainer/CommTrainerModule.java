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
package org.olat.modules.commtrainer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.olat.core.configuration.AbstractSpringModule;
import org.olat.core.util.coordinate.CoordinatorManager;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModel;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModels;
import org.olat.modules.commtrainer.manager.CommTrainerInputValidator;
import org.olat.modules.commtrainer.manager.ScenarioExamples;
import org.olat.modules.commtrainer.manager.TempConversationAudioStore;
import org.olat.modules.commtrainer.manager.CommTrainerInputValidator.Limits;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * The limits of the Communication Trainer that the administrator sets: the
 * length of a Learner turn, the Learner turns of a conversation, the
 * conversations per day, the retries and the calls of the AI help for a new
 * scenario per day. They protect the instance against
 * the cost of the AI provider. The defaults are in
 * <code>olat.properties</code>; a value saved in the administration applies
 * at once, on all nodes. The switch, the provider and the model of the
 * feature stay in the <code>AiModule</code>.
 * <p>
 * A daily limit of 0 is switched off. A limit of the turns and of the
 * retries applies to the conversations that start after the change.
 * <p>
 * The start of the module deletes the audio folders that a crash left in
 * the temporary folder, see {@link TempConversationAudioStore#deleteLeftovers};
 * a nightly job does it again on every node
 * ({@link org.olat.modules.commtrainer.manager.CommTrainerAudioCleanupJob}).
 * <p>
 * The module also holds the languages of the scenarios, the keys of the
 * enabled communication models and the marker that the examples of the
 * release are installed ({@link ScenarioExamples}). It stores the keys only and does not know
 * the models: it must not depend on beans that depend on it. The
 * {@link CommunicationModels} check the keys against the models.
 * <p>
 * The short class name is needed: the event channel of the module
 * properties is the simple class name plus ":PropertiesChangedChannel",
 * at most 50 characters.
 *
 * Initial date: 2026-12-01<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
@Service
public class CommTrainerModule extends AbstractSpringModule {

	public static final int DEFAULT_MAX_LEARNER_TURNS = 15;

	private static final String MAX_CHARS_CHAT = "ai.comm.trainer.max.chars.chat";
	private static final String MAX_CHARS_EMAIL = "ai.comm.trainer.max.chars.email";
	private static final String MAX_LEARNER_TURNS = "ai.comm.trainer.max.learner.turns";
	private static final String MAX_CONVERSATIONS_PER_DAY = "ai.comm.trainer.max.conversations.per.day";
	private static final String MAX_CONVERSATIONS_PER_DAY_INSTANCE = "ai.comm.trainer.max.conversations.per.day.instance";
	private static final String MAX_RETRIES = "ai.comm.trainer.max.retries";
	private static final String MAX_SCENARIO_HELP_PER_DAY = "ai.comm.trainer.max.scenario.help.per.day";
	private static final String LANGUAGES = "ai.comm.trainer.languages";
	private static final String MODELS = "ai.comm.trainer.models";
	/** Set once, when the examples of the release were copied into the folder of the examples */
	private static final String EXAMPLES_INSTALLED = "ai.comm.trainer.examples.installed";

	/** The most languages of the scenarios */
	public static final int MAX_LANGUAGES = 20;
	private static final Pattern LIST_SEPARATOR = Pattern.compile("\\s*,\\s*");

	@Value("${ai.comm.trainer.max.chars.chat:2000}")
	private int maxCharsChat;
	@Value("${ai.comm.trainer.max.chars.email:3000}")
	private int maxCharsEmail;
	@Value("${ai.comm.trainer.max.learner.turns:15}")
	private int maxLearnerTurns;
	@Value("${ai.comm.trainer.max.conversations.per.day:50}")
	private int maxConversationsPerDay;
	@Value("${ai.comm.trainer.max.conversations.per.day.instance:5000}")
	private int maxConversationsPerDayInstance;
	@Value("${ai.comm.trainer.max.retries:3}")
	private int maxRetries;
	@Value("${ai.comm.trainer.max.scenario.help.per.day:300}")
	private int maxScenarioHelpPerDay;
	@Value("${ai.comm.trainer.languages:de}")
	private String languagesValue;
	@Value("${ai.comm.trainer.models:ActiveListening,MotivationalInterviewing,NonviolentCommunication,FiveSentenceArgumentation,Custom}")
	private String modelsValue;

	private List<String> languages = List.of();
	private List<String> modelKeys = List.of();

	@Autowired
	public CommTrainerModule(CoordinatorManager coordinatorManager) {
		super(coordinatorManager);
	}

	@Override
	public void init() {
		loadProperties();
		TempConversationAudioStore.deleteLeftovers(TempConversationAudioStore.defaultRoot(),
				TempConversationAudioStore.LEFTOVER_AGE);
	}

	private void loadProperties() {
		maxCharsChat = getIntPropertyValue(MAX_CHARS_CHAT, maxCharsChat);
		maxCharsEmail = getIntPropertyValue(MAX_CHARS_EMAIL, maxCharsEmail);
		maxLearnerTurns = getIntPropertyValue(MAX_LEARNER_TURNS, maxLearnerTurns);
		maxConversationsPerDay = getIntPropertyValue(MAX_CONVERSATIONS_PER_DAY, maxConversationsPerDay);
		maxConversationsPerDayInstance = getIntPropertyValue(MAX_CONVERSATIONS_PER_DAY_INSTANCE, maxConversationsPerDayInstance);
		maxRetries = getIntPropertyValue(MAX_RETRIES, maxRetries);
		maxScenarioHelpPerDay = getIntPropertyValue(MAX_SCENARIO_HELP_PER_DAY, maxScenarioHelpPerDay);
		languagesValue = getStringPropertyValue(LANGUAGES, languagesValue);
		modelsValue = getStringPropertyValue(MODELS, modelsValue);
		List<String> parsedLanguages = split(languagesValue);
		languages = isValidLanguages(parsedLanguages) ? parsedLanguages : List.of("de");
		List<String> parsedModels = split(modelsValue);
		modelKeys = isValidModelKeys(parsedModels) ? parsedModels : CommunicationModels.BUILT_IN_KEYS;
	}

	@Override
	protected void initFromChangedProperties() {
		loadProperties();
	}

	/**
	 * @param medium The medium of the scenario
	 * @return The length limits of a Learner turn in this medium
	 */
	public Limits getLimits(CommTrainerMedium medium) {
		return CommTrainerInputValidator.limits(medium, maxCharsChat, maxCharsEmail);
	}

	/**
	 * @return The most characters of a chat turn
	 */
	public int getMaxCharsChat() {
		return maxCharsChat;
	}

	/**
	 * @param value 1 or more, else no change
	 */
	public void setMaxCharsChat(int value) {
		if (value >= 1) {
			maxCharsChat = value;
			setIntProperty(MAX_CHARS_CHAT, value, true);
		}
	}

	/**
	 * @return The most characters of the own text of an e-mail, without the
	 *         quoted text
	 */
	public int getMaxCharsEmail() {
		return maxCharsEmail;
	}

	/**
	 * @param value 1 or more, else no change
	 */
	public void setMaxCharsEmail(int value) {
		if (value >= 1) {
			maxCharsEmail = value;
			setIntProperty(MAX_CHARS_EMAIL, value, true);
		}
	}

	/**
	 * @return The most Learner turns of a conversation. A scenario with fewer
	 *         turns keeps its value.
	 */
	public int getMaxLearnerTurns() {
		return maxLearnerTurns;
	}

	/**
	 * @param value 1 or more, else no change
	 */
	public void setMaxLearnerTurns(int value) {
		if (value >= 1) {
			maxLearnerTurns = value;
			setIntProperty(MAX_LEARNER_TURNS, value, true);
		}
	}

	/**
	 * @return The most new conversations of one person per day, 0 for no
	 *         limit
	 */
	public int getMaxConversationsPerDay() {
		return maxConversationsPerDay;
	}

	/**
	 * @param value 0 (off) or more, else no change
	 */
	public void setMaxConversationsPerDay(int value) {
		if (value >= 0) {
			maxConversationsPerDay = value;
			setIntProperty(MAX_CONVERSATIONS_PER_DAY, value, true);
		}
	}

	/**
	 * @return The most new conversations of all persons of the instance per
	 *         day, 0 for no limit
	 */
	public int getMaxConversationsPerDayInstance() {
		return maxConversationsPerDayInstance;
	}

	/**
	 * @param value 0 (off) or more, else no change
	 */
	public void setMaxConversationsPerDayInstance(int value) {
		if (value >= 0) {
			maxConversationsPerDayInstance = value;
			setIntProperty(MAX_CONVERSATIONS_PER_DAY_INSTANCE, value, true);
		}
	}

	/**
	 * @return The most retries of a failed turn and of a failed evaluation
	 */
	public int getMaxRetries() {
		return maxRetries;
	}

	/**
	 * @param value 0 or more, else no change
	 */
	public void setMaxRetries(int value) {
		if (value >= 0) {
			maxRetries = value;
			setIntProperty(MAX_RETRIES, value, true);
		}
	}

	/**
	 * @return The most calls of the AI help for a new scenario ("Check for
	 *         missing elements" and "Create scenario with AI") of one person
	 *         per day, 0 for no limit
	 */
	public int getMaxScenarioHelpPerDay() {
		return maxScenarioHelpPerDay;
	}

	/**
	 * @param value 0 (off) or more, else no change
	 */
	public void setMaxScenarioHelpPerDay(int value) {
		if (value >= 0) {
			maxScenarioHelpPerDay = value;
			setIntProperty(MAX_SCENARIO_HELP_PER_DAY, value, true);
		}
	}

	/**
	 * @return The language codes of the scenarios in the order of the
	 *         administrator, at least one
	 */
	public List<String> getLanguages() {
		return languages;
	}

	/**
	 * @param codes The language codes: each two lower case letters, at least
	 *        one, at most {@link #MAX_LANGUAGES}, no code twice
	 * @return true if the codes are stored, false if they are invalid:
	 *         nothing changes
	 */
	public boolean setLanguages(List<String> codes) {
		if (!isValidLanguages(codes)) {
			return false;
		}
		languages = List.copyOf(codes);
		languagesValue = String.join(",", codes);
		setStringProperty(LANGUAGES, languagesValue, true);
		return true;
	}

	static boolean isValidLanguages(List<String> codes) {
		return codes != null && !codes.isEmpty() && codes.size() <= MAX_LANGUAGES
				&& codes.stream().allMatch(CommunicationModel::isLanguage)
				&& new HashSet<>(codes).size() == codes.size();
	}

	/**
	 * @return The keys of the enabled communication models as stored, also a
	 *         key of a model that no longer exists. Use
	 *         {@link CommunicationModels#getEnabledModels()} for the models.
	 */
	public List<String> getModelKeys() {
		return modelKeys;
	}

	/**
	 * The {@link CommunicationModels} call this with the keys of known
	 * models only.
	 *
	 * @param keys The keys of the enabled models: at least one, each a valid
	 *        key, no key twice
	 * @return true if the keys are stored, false if they are invalid:
	 *         nothing changes
	 */
	public boolean setModelKeys(Collection<String> keys) {
		List<String> list = keys == null ? null : new ArrayList<>(keys);
		if (!isValidModelKeys(list)) {
			return false;
		}
		modelKeys = List.copyOf(list);
		modelsValue = String.join(",", list);
		setStringProperty(MODELS, modelsValue, true);
		return true;
	}

	static boolean isValidModelKeys(List<String> keys) {
		if (keys == null || keys.isEmpty()) {
			return false;
		}
		Set<String> seen = new HashSet<>();
		return keys.stream().allMatch(k -> k != null && CommunicationModel.KEY_PATTERN.matcher(k).matches() && seen.add(k));
	}

	/**
	 * @return true after the examples of the release were copied into the
	 *         folder of the examples, see {@link ScenarioExamples}
	 */
	public boolean isExamplesInstalled() {
		return getBooleanPropertyValue(EXAMPLES_INSTALLED);
	}

	/**
	 * @param installed true when the examples of the release are installed
	 */
	public void setExamplesInstalled(boolean installed) {
		setBooleanProperty(EXAMPLES_INSTALLED, installed, true);
	}

	/**
	 * @return The values of a comma separated list, without blanks and
	 *         empty values
	 */
	static List<String> split(String value) {
		if (value == null || value.isBlank()) {
			return List.of();
		}
		return LIST_SEPARATOR.splitAsStream(value.strip()).filter(v -> !v.isEmpty()).toList();
	}
}
