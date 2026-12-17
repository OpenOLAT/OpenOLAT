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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import org.olat.core.util.StringHelper;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Email;
import org.olat.modules.commtrainer.model.CommTrainerScenario.FacilitatorBriefing;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Frame;
import org.olat.modules.commtrainer.model.CommTrainerScenario.ResponseRule;
import org.olat.modules.commtrainer.model.CommTrainerScenario.SimulatedPerson;

/**
 * The fields of an imported file that the AI help completes. No GUI, no
 * Spring, no AI call.
 * <p>
 * A field of the file is <b>known</b> if it has content (a text that is not
 * blank, a list with an entry, a choice) and the full check of the course
 * editor has no finding for it ({@link #knownFields}). A known field is
 * fixed: {@link #merge} takes it verbatim from the file, whatever the AI
 * wrote. A mandatory field that is not known is <b>missing</b>
 * ({@link #missingFields}): the AI writes it. The optional choices (voice,
 * mood of the voice, intervention level) are never missing: the AI may set
 * them when the file has none. The fields of the code (model, its name,
 * language, medium) and the criteria are no fields of the AI: the input of
 * the Author and the form give them.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public final class ScenarioImportMerge {

	/** The fields that may stay empty: the AI may set them */
	static final Set<String> OPTIONAL = Set.of(ScenarioFields.VOICE, ScenarioFields.VOICE_MOOD,
			ScenarioFields.INTERVENTION_LEVEL);

	private static final SimulatedPerson NO_PERSON = new SimulatedPerson(null, null, null, null, null, null, null,
			null, null, null, null, null, null, null, null, null);
	private static final FacilitatorBriefing NO_BRIEFING = new FacilitatorBriefing(null, null, null, null, null);
	private static final Frame NO_FRAME = new Frame(null, 0, null);
	private static final Email NO_EMAIL = new Email(null, null, null, null, null);

	/** The fields of the AI in the order of the course editor, with their value */
	private static final Map<String, Function<CommTrainerScenario, Object>> FIELDS = new LinkedHashMap<>();
	/** The fields of an e-mail scenario only */
	private static final Set<String> EMAIL_FIELDS = Set.of(ScenarioFields.LEARNER_NAME, ScenarioFields.LEARNER_ADDRESS,
			ScenarioFields.PERSON_ADDRESS, ScenarioFields.EMAIL_SUBJECT, ScenarioFields.PERSON_SIGNATURE);
	/** The fields of a chat scenario only */
	private static final Set<String> CHAT_FIELDS = Set.of(ScenarioFields.VOICE, ScenarioFields.VOICE_MOOD);
	static {
		FIELDS.put(ScenarioFields.TITLE, CommTrainerScenario::title);
		FIELDS.put(ScenarioFields.CONVERSATION_GOAL, CommTrainerScenario::conversationGoal);
		FIELDS.put(ScenarioFields.SETTING, CommTrainerScenario::setting);
		FIELDS.put(ScenarioFields.LEARNER_BRIEFING, CommTrainerScenario::learnerBriefing);
		FIELDS.put(ScenarioFields.LEARNER_NAME, s -> email(s).learnerName());
		FIELDS.put(ScenarioFields.LEARNER_ADDRESS, s -> email(s).learnerAddress());
		FIELDS.put(ScenarioFields.REGISTER, s -> person(s).register());
		FIELDS.put(ScenarioFields.MAX_LEARNER_TURNS, s -> frame(s).maxLearnerTurns() > 0
				? Integer.valueOf(frame(s).maxLearnerTurns()) : null);
		FIELDS.put(ScenarioFields.PERSON_NAME, s -> person(s).name());
		FIELDS.put(ScenarioFields.PERSON_ADDRESS, s -> email(s).simulatedPersonAddress());
		FIELDS.put(ScenarioFields.PERSON_ROLE, s -> person(s).role());
		FIELDS.put(ScenarioFields.LEARNER_ROLE, s -> person(s).learnerRole());
		FIELDS.put(ScenarioFields.PERSON_SITUATION, s -> person(s).situation());
		FIELDS.put(ScenarioFields.PERSONA, s -> person(s).persona());
		FIELDS.put(ScenarioFields.VOICE, s -> person(s).voice());
		FIELDS.put(ScenarioFields.VOICE_MOOD, s -> person(s).voiceMood());
		FIELDS.put(ScenarioFields.EMAIL_SUBJECT, s -> email(s).subject());
		FIELDS.put(ScenarioFields.OPENING_LINE, s -> person(s).openingLine());
		FIELDS.put(ScenarioFields.PERSON_SIGNATURE, s -> email(s).simulatedPersonSignature());
		FIELDS.put(ScenarioFields.SURFACE_TOPICS, s -> person(s).surfaceTopics());
		FIELDS.put(ScenarioFields.DISCLOSURE_BLOCKERS, s -> person(s).disclosureBlockers());
		FIELDS.put(ScenarioFields.HIDDEN_INTERESTS, s -> person(s).hiddenInterests());
		FIELDS.put(ScenarioFields.RESPONSE_RULES, s -> person(s).responseRules());
		FIELDS.put(ScenarioFields.ANTI_PATTERNS, s -> person(s).antiPatterns());
		FIELDS.put(ScenarioFields.RESTRAINT_RULE, s -> person(s).restraintRule());
		FIELDS.put(ScenarioFields.CLOSING_RULE, s -> person(s).closingRule());
		FIELDS.put(ScenarioFields.TOPIC_LIMITS, s -> frame(s).topicLimits());
		FIELDS.put(ScenarioFields.SUCCESS_CONDITIONS, CommTrainerScenario::successConditions);
		FIELDS.put(ScenarioFields.ABORT_CRITERIA, s -> briefing(s).abortCriteria());
		FIELDS.put(ScenarioFields.INTERVENTION_LEVEL, s -> frame(s).interventionLevel());
		FIELDS.put(ScenarioFields.OBSERVATION_FOCUS, s -> briefing(s).observationFocus());
		FIELDS.put(ScenarioFields.STUCK_SIGNAL, s -> briefing(s).stuckSignal());
		FIELDS.put(ScenarioFields.DEVIATION_EXAMPLES, s -> briefing(s).deviationExamples());
		FIELDS.put(ScenarioFields.SUMMARY_QUESTION, s -> briefing(s).summaryQuestion());
	}

	private ScenarioImportMerge() {
		//
	}

	/**
	 * @param medium The medium of the new scenario
	 * @return The keys of the fields that the AI can write for the medium,
	 *         in the order of the course editor
	 */
	public static List<String> aiFields(CommTrainerMedium medium) {
		List<String> fields = new ArrayList<>(FIELDS.size());
		for (String field : FIELDS.keySet()) {
			if (medium == CommTrainerMedium.EMAIL ? !CHAT_FIELDS.contains(field) : !EMAIL_FIELDS.contains(field)) {
				fields.add(field);
			}
		}
		return fields;
	}

	/**
	 * @param file The scenario of the file
	 * @param findings The findings of the full check of the scenario
	 * @param medium The medium of the new scenario
	 * @return The keys of the fields of the file with content and without a
	 *         finding, in the order of the course editor
	 */
	public static List<String> knownFields(CommTrainerScenario file, Collection<ScenarioFinding> findings,
			CommTrainerMedium medium) {
		Set<String> withFinding = new HashSet<>();
		for (ScenarioFinding finding : findings) {
			withFinding.add(finding.field());
		}
		List<String> known = new ArrayList<>();
		for (String field : aiFields(medium)) {
			if (!withFinding.contains(field) && hasContent(FIELDS.get(field).apply(file))) {
				known.add(field);
			}
		}
		return known;
	}

	/**
	 * @param known The known fields of the file
	 * @param medium The medium of the new scenario
	 * @return The keys of the mandatory fields that are not known: the AI
	 *         writes them
	 */
	public static List<String> missingFields(Collection<String> known, CommTrainerMedium medium) {
		List<String> missing = new ArrayList<>();
		for (String field : aiFields(medium)) {
			if (!known.contains(field) && !OPTIONAL.contains(field)) {
				missing.add(field);
			}
		}
		return missing;
	}

	/**
	 * The scenario of the AI with every known field of the file, verbatim.
	 * The model, its name, the language and the medium come from the
	 * scenario of the AI (the input of the Author), the criteria from the
	 * file: the form of the evaluation sets them later.
	 *
	 * @param file The scenario of the file
	 * @param known The known fields of the file
	 * @param ai The scenario of the AI
	 * @return The merged scenario
	 */
	public static CommTrainerScenario merge(CommTrainerScenario file, Collection<String> known, CommTrainerScenario ai) {
		Picker p = new Picker(file, known, ai);
		SimulatedPerson person = new SimulatedPerson(p.text(ScenarioFields.PERSON_NAME, x -> person(x).name()),
				p.text(ScenarioFields.PERSON_ROLE, x -> person(x).role()),
				p.text(ScenarioFields.PERSON_SITUATION, x -> person(x).situation()),
				p.text(ScenarioFields.PERSONA, x -> person(x).persona()),
				p.pick(ScenarioFields.REGISTER, x -> person(x).register()),
				p.text(ScenarioFields.OPENING_LINE, x -> person(x).openingLine()),
				p.pick(ScenarioFields.HIDDEN_INTERESTS, x -> person(x).hiddenInterests()),
				p.pick(ScenarioFields.RESPONSE_RULES, x -> person(x).responseRules()),
				p.text(ScenarioFields.LEARNER_ROLE, x -> person(x).learnerRole()),
				p.text(ScenarioFields.SURFACE_TOPICS, x -> person(x).surfaceTopics()),
				p.text(ScenarioFields.DISCLOSURE_BLOCKERS, x -> person(x).disclosureBlockers()),
				p.text(ScenarioFields.ANTI_PATTERNS, x -> person(x).antiPatterns()),
				p.text(ScenarioFields.RESTRAINT_RULE, x -> person(x).restraintRule()),
				p.text(ScenarioFields.CLOSING_RULE, x -> person(x).closingRule()),
				p.pick(ScenarioFields.VOICE, x -> person(x).voice()),
				p.pick(ScenarioFields.VOICE_MOOD, x -> person(x).voiceMood()));
		FacilitatorBriefing briefing = new FacilitatorBriefing(
				p.pick(ScenarioFields.OBSERVATION_FOCUS, x -> briefing(x).observationFocus()),
				p.pick(ScenarioFields.ABORT_CRITERIA, x -> briefing(x).abortCriteria()),
				p.text(ScenarioFields.STUCK_SIGNAL, x -> briefing(x).stuckSignal()),
				p.text(ScenarioFields.DEVIATION_EXAMPLES, x -> briefing(x).deviationExamples()),
				p.text(ScenarioFields.SUMMARY_QUESTION, x -> briefing(x).summaryQuestion()));
		Integer turns = p.pick(ScenarioFields.MAX_LEARNER_TURNS, x -> Integer.valueOf(frame(x).maxLearnerTurns()));
		Frame frame = new Frame(p.text(ScenarioFields.TOPIC_LIMITS, x -> frame(x).topicLimits()),
				turns == null ? 0 : turns.intValue(),
				p.pick(ScenarioFields.INTERVENTION_LEVEL, x -> frame(x).interventionLevel()));
		Email email = null;
		if (ai.medium() == CommTrainerMedium.EMAIL) {
			email = new Email(p.text(ScenarioFields.EMAIL_SUBJECT, x -> email(x).subject()),
					p.text(ScenarioFields.PERSON_ADDRESS, x -> email(x).simulatedPersonAddress()),
					p.text(ScenarioFields.PERSON_SIGNATURE, x -> email(x).simulatedPersonSignature()),
					p.text(ScenarioFields.LEARNER_NAME, x -> email(x).learnerName()),
					p.text(ScenarioFields.LEARNER_ADDRESS, x -> email(x).learnerAddress()));
		}
		return new CommTrainerScenario(ai.modelKey(), ai.language(), p.text(ScenarioFields.TITLE, CommTrainerScenario::title),
				ai.communicationModel(), p.text(ScenarioFields.SETTING, CommTrainerScenario::setting),
				p.text(ScenarioFields.LEARNER_BRIEFING, CommTrainerScenario::learnerBriefing),
				p.text(ScenarioFields.CONVERSATION_GOAL, CommTrainerScenario::conversationGoal),
				p.pick(ScenarioFields.SUCCESS_CONDITIONS, CommTrainerScenario::successConditions), person, briefing, frame,
				file.criteria(), ai.medium(), email);
	}

	/**
	 * @param file The scenario of the file
	 * @param known The known fields of the file
	 * @return The scenario with only the known fields of the file, the
	 *         other fields empty: the data of the known fields for the AI
	 */
	public static CommTrainerScenario knownOnly(CommTrainerScenario file, Collection<String> known) {
		CommTrainerScenario nothing = new CommTrainerScenario(null, null, null, null, null, null, null, null,
				NO_PERSON, NO_BRIEFING, NO_FRAME, null, file.medium(), file.isEmailMedium() ? NO_EMAIL : null);
		CommTrainerScenario merged = merge(file, known, nothing);
		return new CommTrainerScenario(merged.modelKey(), merged.language(), merged.title(), merged.communicationModel(),
				merged.setting(), merged.learnerBriefing(), merged.conversationGoal(), merged.successConditions(),
				merged.simulatedPerson(), merged.facilitatorBriefing(), merged.frame(), null, merged.medium(),
				merged.email());
	}

	static boolean hasContent(Object value) {
		if (value instanceof String text) {
			return StringHelper.containsNonWhitespace(text);
		}
		if (value instanceof List<?> list) {
			return list.stream().anyMatch(entry -> entry instanceof ResponseRule rule
					? StringHelper.containsNonWhitespace(rule.rule())
					: entry instanceof String text && StringHelper.containsNonWhitespace(text));
		}
		return value != null;
	}

	private static SimulatedPerson person(CommTrainerScenario s) {
		return s == null || s.simulatedPerson() == null ? NO_PERSON : s.simulatedPerson();
	}

	private static FacilitatorBriefing briefing(CommTrainerScenario s) {
		return s == null || s.facilitatorBriefing() == null ? NO_BRIEFING : s.facilitatorBriefing();
	}

	private static Frame frame(CommTrainerScenario s) {
		return s == null || s.frame() == null ? NO_FRAME : s.frame();
	}

	private static Email email(CommTrainerScenario s) {
		return s == null || s.email() == null ? NO_EMAIL : s.email();
	}

	/**
	 * The value of the file for a known field, else the value of the AI.
	 */
	private record Picker(CommTrainerScenario file, Collection<String> known, CommTrainerScenario ai) {

		<T> T pick(String field, Function<CommTrainerScenario, T> value) {
			return value.apply(known.contains(field) ? file : ai);
		}

		String text(String field, Function<CommTrainerScenario, String> value) {
			String text = pick(field, value);
			return text == null ? "" : text;
		}
	}
}
