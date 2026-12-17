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

import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import org.olat.core.commons.services.ai.conversation.manager.AiReplyCleaner;
import org.olat.core.commons.services.ai.conversation.MarkupFilter;
import org.olat.core.util.StringHelper;
import org.olat.modules.commtrainer.manager.ScenarioAiHelp.NextStep;
import org.olat.modules.commtrainer.manager.ScenarioFields.ListLimit;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Email;
import org.olat.modules.commtrainer.model.CommTrainerScenario.FacilitatorBriefing;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Frame;
import org.olat.modules.commtrainer.model.CommTrainerScenario.ResponseRule;
import org.olat.modules.commtrainer.model.CommTrainerScenario.SimulatedPerson;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Reads the replies of the AI help for a new scenario. A reply is untrusted
 * text: it is parsed as JSON and nothing else, never logged, never
 * interpreted.
 * <p>
 * "Next": one JSON object <code>{"done": true}</code>, or
 * <code>{"done": false, "question": "...", "proposal": "..."}</code> with a
 * question of at most {@link ScenarioAiHelp#MAX_QUESTION_LENGTH} and a
 * proposal of at most {@link ScenarioAiHelp#MAX_SUGGESTION_LENGTH}
 * characters, both not blank. "Another proposal": one JSON object
 * <code>{"proposal": "..."}</code>. Another field, another type, a blank or
 * a too long text refuses the reply; no text is cut.
 * <p>
 * "Create": one JSON object in the shape of the scenario JSON. An unknown
 * field refuses the reply. The fields of the code
 * ({@link ScenarioAiPrompt#CODE_FIELDS}) are ignored: the model key, the
 * language, the name of the model and the medium come from the input of the
 * Author, the criteria from the form. A missing field stays empty. A text
 * over its limit of {@link ScenarioFields}, a line break in a field of one
 * line, a list with too many entries or an entry over its limit, and a
 * value outside its choices (form of address, voice, mood, level, number of
 * turns) refuse that field: it stays empty (the number of turns gets its
 * default) and its key goes into {@link Draft#refusedFields()}, thus the
 * Author sees it. No text is cut. The result passes
 * {@link ScenarioValidator#checkLimits(CommTrainerScenario, Collection)};
 * the content findings stay for the course editor.
 * <p>
 * Model output is untrusted: HTML markup in a text of the reply is removed
 * without a message ({@link MarkupFilter#removeMarkup(String)}), the
 * question, the proposal and each field of the scenario.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public final class ScenarioAiReply {

	private static final ObjectMapper MAPPER = JsonMapper.builder()
			.enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
			.enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
			.build();
	private static final Pattern LINE_BREAK = Pattern.compile("\\R");
	private static final Pattern WHITE_SPACE = Pattern.compile("\\s+");

	/**
	 * The scenario that the AI wrote.
	 *
	 * @param scenario The scenario with the model, the language and the
	 *        medium of the input, without criteria
	 * @param refusedFields The keys of {@link ScenarioFields} of the fields
	 *        whose value of the AI did not fit their rules and stays empty
	 */
	public record Draft(CommTrainerScenario scenario, List<String> refusedFields) {

		public Draft {
			refusedFields = List.copyOf(refusedFields);
		}
	}

	/** The reply cannot be used */
	public static class RefusedReplyException extends Exception {

		private static final long serialVersionUID = 4119583076349232163L;

		/**
		 * @param reason The reason, never a text of the reply
		 */
		public RefusedReplyException(String reason) {
			super(reason);
		}
	}

	private ScenarioAiReply() {
		//
	}

	/**
	 * @param text The text of the model
	 * @return The next question with its proposal, or done
	 * @throws RefusedReplyException If the text is not such an object
	 */
	public static NextStep parseNextStep(String text) throws RefusedReplyException {
		ObjectNode object = readObject(text, Set.of("done", "question", "proposal"));
		JsonNode done = object.get("done");
		if (done == null || !done.isBoolean()) {
			throw new RefusedReplyException("Reply without the boolean done");
		}
		if (done.booleanValue()) {
			if (object.size() > 1) {
				throw new RefusedReplyException("Reply done with a question");
			}
			return NextStep.DONE;
		}
		String question = WHITE_SPACE.matcher(textField(object, "question", ScenarioAiHelp.MAX_QUESTION_LENGTH)).replaceAll(" ");
		String proposal = textField(object, "proposal", ScenarioAiHelp.MAX_SUGGESTION_LENGTH);
		return new NextStep(false, question, proposal);
	}

	/**
	 * @param text The text of the model
	 * @return The proposed answer, plain text
	 * @throws RefusedReplyException If the text is not such an object
	 */
	public static String parseSuggestion(String text) throws RefusedReplyException {
		ObjectNode object = readObject(text, Set.of("proposal"));
		return textField(object, "proposal", ScenarioAiHelp.MAX_SUGGESTION_LENGTH);
	}

	private static ObjectNode readObject(String text, Set<String> fieldNames) throws RefusedReplyException {
		Optional<String> json = AiReplyCleaner.extractJsonObject(text);
		if (json.isEmpty()) {
			throw new RefusedReplyException("Reply without a JSON object");
		}
		if (!(readTree(json.get()) instanceof ObjectNode object)) {
			throw new RefusedReplyException("Reply is not a JSON object");
		}
		for (Iterator<String> names = object.fieldNames(); names.hasNext(); ) {
			if (!fieldNames.contains(names.next())) {
				throw new RefusedReplyException("Reply with an unknown field");
			}
		}
		return object;
	}

	/**
	 * @return The text of the field without leading and trailing white space
	 * @throws RefusedReplyException If the field is not a text, blank or
	 *         longer than the most characters
	 */
	private static String textField(ObjectNode object, String name, int maxLength) throws RefusedReplyException {
		JsonNode node = object.get(name);
		if (node == null || !node.isTextual()) {
			throw new RefusedReplyException("Reply without the text " + name);
		}
		String value = MarkupFilter.removeMarkup(node.textValue()).strip();
		if (value.isEmpty() || value.length() > maxLength) {
			throw new RefusedReplyException("Reply with a " + name + " of " + value.length() + " characters");
		}
		return value;
	}

	/**
	 * @param text The text of the model
	 * @param input What the code sets: the model, its name, the language
	 *        and the medium
	 * @param maxLearnerTurnsLimit The most Learner turns of the instance
	 * @return The scenario and the refused fields
	 * @throws RefusedReplyException If the text is not one JSON object of
	 *         the shape of a scenario
	 */
	public static Draft parseScenario(String text, ScenarioAiHelp.Request input, int maxLearnerTurnsLimit)
			throws RefusedReplyException {
		Optional<String> json = AiReplyCleaner.extractJsonObject(text);
		if (json.isEmpty()) {
			throw new RefusedReplyException("Reply without a JSON object");
		}
		JsonNode node = readTree(json.get());
		if (!(node instanceof ObjectNode object)) {
			throw new RefusedReplyException("Reply is not a JSON object");
		}
		ScenarioAiPrompt.CODE_FIELDS.forEach(object::remove);
		CommTrainerScenario reply;
		try {
			reply = MAPPER.treeToValue(object, CommTrainerScenario.class);
		} catch (JsonProcessingException | IllegalArgumentException e) {
			// the message of Jackson can quote the reply: never pass it on
			throw new RefusedReplyException("Reply does not have the shape of a scenario (" + e.getClass().getSimpleName() + ")");
		}
		if (reply == null) {
			throw new RefusedReplyException("Reply is null");
		}

		Fields fields = new Fields();
		CommTrainerMedium medium = input.medium() == null ? CommTrainerMedium.CHAT : input.medium();
		boolean email = medium == CommTrainerMedium.EMAIL;
		String modelName = input.model().isCustom() ? input.modelName() : null;

		SimulatedPerson p = reply.simulatedPerson() == null
				? new SimulatedPerson(null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null)
				: reply.simulatedPerson();
		String register = p.register() == null ? null : fields.choice(ScenarioFields.REGISTER, p.register().strip(),
				ScenarioValidator.REGISTERS);
		String voice = null;
		String voiceMood = null;
		if (!email) {
			voice = p.voice() == null ? null : fields.choice(ScenarioFields.VOICE, p.voice().strip(), CommTrainerVoiceStyle.VOICES);
			voiceMood = p.voiceMood() == null ? null : fields.choice(ScenarioFields.VOICE_MOOD, p.voiceMood().strip(),
					CommTrainerVoiceStyle.MOODS);
		}
		SimulatedPerson person = new SimulatedPerson(fields.text(ScenarioFields.PERSON_NAME, p.name()),
				fields.text(ScenarioFields.PERSON_ROLE, p.role()), fields.text(ScenarioFields.PERSON_SITUATION, p.situation()),
				fields.text(ScenarioFields.PERSONA, p.persona()), register, fields.text(ScenarioFields.OPENING_LINE, p.openingLine()),
				fields.list(ScenarioFields.HIDDEN_INTERESTS, p.hiddenInterests()), fields.responseRules(p.responseRules()),
				fields.text(ScenarioFields.LEARNER_ROLE, p.learnerRole()), fields.text(ScenarioFields.SURFACE_TOPICS, p.surfaceTopics()),
				fields.text(ScenarioFields.DISCLOSURE_BLOCKERS, p.disclosureBlockers()),
				fields.text(ScenarioFields.ANTI_PATTERNS, p.antiPatterns()), fields.text(ScenarioFields.RESTRAINT_RULE, p.restraintRule()),
				fields.text(ScenarioFields.CLOSING_RULE, p.closingRule()), voice, voiceMood);

		FacilitatorBriefing b = reply.facilitatorBriefing() == null
				? new FacilitatorBriefing(null, null, null, null, null) : reply.facilitatorBriefing();
		FacilitatorBriefing briefing = new FacilitatorBriefing(fields.list(ScenarioFields.OBSERVATION_FOCUS, b.observationFocus()),
				fields.list(ScenarioFields.ABORT_CRITERIA, b.abortCriteria()), fields.text(ScenarioFields.STUCK_SIGNAL, b.stuckSignal()),
				fields.text(ScenarioFields.DEVIATION_EXAMPLES, b.deviationExamples()),
				fields.text(ScenarioFields.SUMMARY_QUESTION, b.summaryQuestion()));

		Frame f = reply.frame();
		int min = email ? ScenarioValidator.MIN_EMAIL_LEARNER_TURNS : ScenarioValidator.MIN_LEARNER_TURNS;
		int max = Math.max(min, Math.min(maxLearnerTurnsLimit,
				email ? ScenarioValidator.MAX_EMAIL_LEARNER_TURNS : ScenarioValidator.MAX_LEARNER_TURNS));
		int turns = ScenarioDefaults.defaultMaxLearnerTurns(medium);
		if (f != null) {
			if (f.maxLearnerTurns() >= min && f.maxLearnerTurns() <= max) {
				turns = f.maxLearnerTurns();
			} else {
				fields.refuse(ScenarioFields.MAX_LEARNER_TURNS);
			}
		}
		Integer level = f == null ? null : f.interventionLevel();
		if (level != null && (level.intValue() < 0 || level.intValue() > 3)) {
			fields.refuse(ScenarioFields.INTERVENTION_LEVEL);
			level = null;
		}
		Frame frame = new Frame(fields.text(ScenarioFields.TOPIC_LIMITS, f == null ? null : f.topicLimits()), turns, level);

		Email mail = null;
		if (email) {
			Email e = reply.email() == null ? new Email(null, null, null, null, null) : reply.email();
			mail = new Email(fields.text(ScenarioFields.EMAIL_SUBJECT, e.subject()),
					fields.text(ScenarioFields.PERSON_ADDRESS, e.simulatedPersonAddress()),
					fields.text(ScenarioFields.PERSON_SIGNATURE, e.simulatedPersonSignature()),
					fields.text(ScenarioFields.LEARNER_NAME, e.learnerName()),
					fields.text(ScenarioFields.LEARNER_ADDRESS, e.learnerAddress()));
		}

		CommTrainerScenario scenario = new CommTrainerScenario(input.model().getKey(), input.language(),
				fields.text(ScenarioFields.TITLE, reply.title()), modelName, fields.text(ScenarioFields.SETTING, reply.setting()),
				fields.text(ScenarioFields.LEARNER_BRIEFING, reply.learnerBriefing()),
				fields.text(ScenarioFields.CONVERSATION_GOAL, reply.conversationGoal()),
				fields.list(ScenarioFields.SUCCESS_CONDITIONS, reply.successConditions()), person, briefing, frame,
				List.<Criterion>of(), medium, mail);

		// safety net: the fields above apply the hard checks of the course editor
		if (!ScenarioValidator.checkLimits(scenario, null).isEmpty()) {
			throw new RefusedReplyException("Scenario of the reply fails the hard checks");
		}
		return new Draft(scenario, List.copyOf(fields.refused));
	}

	private static JsonNode readTree(String json) throws RefusedReplyException {
		try {
			return MAPPER.readTree(json);
		} catch (JsonProcessingException e) {
			// the message of Jackson can quote the reply: never pass it on
			throw new RefusedReplyException("Reply with malformed JSON");
		}
	}

	/**
	 * The values of the reply with the hard checks of their field: a value
	 * that fails them is refused, never cut.
	 */
	private static final class Fields {

		private final Set<String> refused = new LinkedHashSet<>();

		void refuse(String field) {
			refused.add(field);
		}

		/**
		 * @return The text without leading and trailing white space, an empty
		 *         string for a missing or a refused text
		 */
		String text(String field, String value) {
			if (value == null) {
				return "";
			}
			String text = MarkupFilter.removeMarkup(value).strip();
			int maxLength = ScenarioFields.maxLength(field);
			if ((maxLength > 0 && text.length() > maxLength)
					|| (ScenarioFields.isOneLine(field) && LINE_BREAK.matcher(text).find())) {
				refuse(field);
				return "";
			}
			return text;
		}

		/**
		 * @return The entries without blank ones, an empty list for a missing
		 *         or a refused list
		 */
		List<String> list(String field, List<String> values) {
			if (values == null) {
				return List.of();
			}
			ListLimit limit = ScenarioFields.listLimit(field);
			List<String> entries = new ArrayList<>(values.size());
			for (String value : values) {
				String entry = MarkupFilter.removeMarkup(value);
				if (StringHelper.containsNonWhitespace(entry)) {
					entries.add(entry.strip());
				}
			}
			if (entries.size() > limit.maxEntries()
					|| entries.stream().anyMatch(entry -> entry.length() > limit.maxEntryLength())) {
				refuse(field);
				return List.of();
			}
			return entries;
		}

		/**
		 * @return The rules with the ids R1, R2, and so on in their order
		 */
		List<ResponseRule> responseRules(List<ResponseRule> rules) {
			List<String> texts = new ArrayList<>();
			if (rules != null) {
				for (ResponseRule rule : rules) {
					texts.add(rule == null ? null : rule.rule());
				}
			}
			List<String> checked = list(ScenarioFields.RESPONSE_RULES, texts);
			List<ResponseRule> numbered = new ArrayList<>(checked.size());
			for (int i = 0; i < checked.size(); i++) {
				numbered.add(new ResponseRule("R" + (i + 1), checked.get(i)));
			}
			return numbered;
		}

		/**
		 * @return The value if it is one of the choices, else <code>null</code>
		 */
		String choice(String field, String value, Set<String> choices) {
			if (value.isEmpty()) {
				return null;
			}
			if (!choices.contains(value)) {
				refuse(field);
				return null;
			}
			return value;
		}
	}
}
