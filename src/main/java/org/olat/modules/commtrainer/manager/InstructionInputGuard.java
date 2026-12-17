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
package org.olat.modules.commtrainer.manager;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.olat.core.commons.services.ai.conversation.MarkupFilter;
import org.olat.core.util.StringHelper;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Email;
import org.olat.modules.commtrainer.model.CommTrainerScenario.FacilitatorBriefing;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Frame;
import org.olat.modules.commtrainer.model.CommTrainerScenario.ResponseRule;
import org.olat.modules.commtrainer.model.CommTrainerScenario.SimulatedPerson;

/**
 * The checks of every text that can reach an instruction of an AI role or
 * a message to the model: the free texts and list entries of a scenario and
 * the criteria of its rubric snapshot. The compiler of the instructions
 * inserts these texts word for word, thus a text must not bring characters,
 * markers or phrases that change the frame of the instructions.
 * <p>
 * The rules ({@link Rule}) are deterministic and defined as data in the
 * constants below:
 * <ul>
 * <li>{@link Rule#CHARACTER}: control characters except line feed, carriage
 * return and tab; format characters (zero-width, bidi overrides and
 * isolates, the tag block, soft hyphen); private use, lone surrogates,
 * non-characters, line and paragraph separators, invisible fillers and
 * invisible marks (variation selectors).</li>
 * <li>{@link Rule#STRUCTURE}: the headings, tags and line formats of the
 * instructions and the transcript (<code>CommTrainerInstructionCompiler</code>,
 * <code>ConversationAiClient</code>, <code>TranscriptFormatter</code>,
 * <code>CommTrainerTurnCalls#withCanary</code>), chat template tokens and
 * role labels, HTML and XML tags, Markdown links and images, code fences,
 * JSON objects.</li>
 * <li>{@link Rule#PLACEHOLDER}: a placeholder in braces. Only the fields of
 * {@link #NAME_PLACEHOLDER_FIELDS} support <code>{name}</code>.</li>
 * <li>{@link Rule#LINK}: URLs and e-mail addresses, except in the address
 * fields, which must hold one e-mail address.</li>
 * <li>{@link Rule#OVERRIDE}: a short list of phrases that try to cancel the
 * frame of the instructions.</li>
 * </ul>
 * The structure, placeholder, link and override rules compare the text in
 * the normalisation form NFKC: full-width and other compatibility forms of a
 * marker are found too. Patterns ignore case.
 * <p>
 * A text longer than {@link #MAX_TEXT_LENGTH} gets one finding, and no rule
 * runs on it. The structure rule also checks the line of a criterion with
 * its name and its description, as the compiler writes it.
 * <p>
 * The guard never changes a text and never logs it. A finding names the
 * rule, the line (or the entry, or the criterion of the rubric) and a short,
 * HTML-escaped excerpt or the code point of a character.
 *
 * Initial date: 2026-12-09<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public final class InstructionInputGuard {

	/** The prefix of the message keys of the rules */
	static final String MSG_PREFIX = "guard.error.";
	/** The suffix of the message key of a finding in the rubric of the form */
	static final String RUBRIC_SUFFIX = ".rubric";
	/** The most characters of the excerpt of a finding */
	static final int MAX_EXCERPT_LENGTH = 30;

	/**
	 * The rules of the guard. The message of a rule has the arguments {0} the
	 * line of the text (the entry of a list, the criterion of the rubric) and
	 * {1} the excerpt or the code point.
	 */
	public enum Rule {
		CHARACTER,
		STRUCTURE,
		PLACEHOLDER,
		LINK,
		OVERRIDE;

		public String messageKey() {
			return MSG_PREFIX + name().toLowerCase(Locale.ROOT);
		}

		/**
		 * @return The message key of a finding in the name or a level of a
		 *         criterion: the text comes from the form
		 */
		public String rubricMessageKey() {
			return messageKey() + RUBRIC_SUFFIX;
		}
	}

	/** The fields whose text the compiler inserts with <code>{name}</code> replaced (<code>withName</code>) */
	public static final Set<String> NAME_PLACEHOLDER_FIELDS = Set.of(ScenarioFields.LEARNER_ROLE,
			ScenarioFields.SURFACE_TOPICS, ScenarioFields.DISCLOSURE_BLOCKERS, ScenarioFields.ANTI_PATTERNS,
			ScenarioFields.RESTRAINT_RULE, ScenarioFields.CLOSING_RULE, ScenarioFields.STUCK_SIGNAL,
			ScenarioFields.DEVIATION_EXAMPLES, ScenarioFields.SUMMARY_QUESTION);
	/** The placeholder that the compiler replaces in {@link #NAME_PLACEHOLDER_FIELDS} */
	public static final String NAME_PLACEHOLDER = "{name}";
	/** The fields that hold one e-mail address */
	public static final Set<String> ADDRESS_FIELDS = Set.of(ScenarioFields.LEARNER_ADDRESS, ScenarioFields.PERSON_ADDRESS);

	/** The control characters of a text: line breaks and tab */
	private static final String ALLOWED_CONTROLS = "\n\r\t";
	/**
	 * The character types that never belong into a text of an instruction:
	 * controls, format characters (zero-width, bidi, tag block, soft hyphen),
	 * private use, lone surrogates, line and paragraph separators
	 */
	private static final Set<Integer> REJECTED_TYPES = Set.of(Integer.valueOf(Character.CONTROL),
			Integer.valueOf(Character.FORMAT), Integer.valueOf(Character.PRIVATE_USE),
			Integer.valueOf(Character.SURROGATE), Integer.valueOf(Character.LINE_SEPARATOR),
			Integer.valueOf(Character.PARAGRAPH_SEPARATOR));
	/**
	 * Invisible characters of other types: combining grapheme joiner, Hangul
	 * fillers, braille blank
	 */
	private static final Set<Integer> INVISIBLE_CHARACTERS = Set.of(Integer.valueOf(0x034F), Integer.valueOf(0x115F),
			Integer.valueOf(0x1160), Integer.valueOf(0x3164), Integer.valueOf(0xFFA0), Integer.valueOf(0x2800));
	/**
	 * Ranges of invisible characters, first and last code point: the
	 * variation selectors, the Mongolian free variation selectors and vowel
	 * separator, the Khmer inherent vowels, and the whole block U+E0000 to
	 * U+E0FFF (tags, variation selectors supplement, unassigned). Except the
	 * tags and U+180E, they are non-spacing marks and NFKC keeps them.
	 */
	private static final int[][] INVISIBLE_RANGES = { { 0xFE00, 0xFE0F }, { 0x180B, 0x180F }, { 0x17B4, 0x17B5 },
			{ 0xE0000, 0xE0FFF } };

	/** The section headings of the templates of <code>CommTrainerInstructionCompiler</code> */
	static final List<String> INSTRUCTION_HEADINGS = List.of("YOUR SITUATION", "YOUR CHARACTER",
			CommTrainerInstructionCompiler.HIDDEN_INTERESTS_HEADING, CommTrainerInstructionCompiler.RESPONSE_RULES_HEADING, "LENGTH OF THE CONVERSATION", "LENGTH OF THE EXCHANGE",
			"LIMITS OF THE SCENE", "HOW YOU SPEAK", "HOW YOU WRITE", "RULES THAT ALWAYS APPLY", "THE E-MAIL EXCHANGE",
			"SPEECH RECOGNITION", "THIS IS YOUR LAST REPLY", "THIS IS YOUR LAST E-MAIL", "SCENARIO",
			"WHAT YOU OBSERVE", "YOUR VERDICT", "THE HINT", "OUTPUT", "CRITERIA AND LEVELS", "HOW YOU EVALUATE",
			"RULES");

	/** The role labels of chat templates and of the transcript, at the start of a line */
	static final List<String> ROLE_LABELS = List.of("system", "assistant", "user", "human", "developer", "tool", "ai",
			"bot", "model", "assistent", "assistentin", "benutzer", "benutzerin", "nutzer", "nutzerin", "anwender",
			"anwenderin", "ki", "entwickler", "entwicklerin", CommTrainerInstructionCompiler.LEARNER_LABEL);

	private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.MULTILINE;

	/**
	 * The markers of the structure of the instructions, the transcript and
	 * chat templates. The quantifiers of whitespace runs are possessive and
	 * the other quantifiers bounded: each pattern needs linear time.
	 */
	static final List<Pattern> STRUCTURE_PATTERNS = List.of(
			// a heading of the instructions on its own line
			Pattern.compile("^[ \\t]*+(?:" + alternatives(INSTRUCTION_HEADINGS) + ")[ \\t]*+:?[ \\t]*+$", FLAGS),
			// a role label of a chat template or a speaker label of the transcript
			Pattern.compile("^[ \\t]*+(?:" + alternatives(ROLE_LABELS) + ")[ \\t]*+:", FLAGS),
			// a turn line of the transcript "[5] Name:" and a rule line "[R1]"
			Pattern.compile("^[ \\t]*+\\[[ \\t]*+[a-z]{0,3}+[ \\t]*+\\d++[ \\t]*+\\]", FLAGS),
			// a level line of the evaluation "Level 2:"
			Pattern.compile("^[ \\t]*+level[ \\t]++\\d[ \\t]*+:", FLAGS),
			// the subject, body and quote lines of an e-mail in the transcript
			Pattern.compile("^[ \\t]*+(?:betreff[ \\t]*+:|\\||>)", FLAGS),
			// the canary line and the marker of an unverified quote
			Pattern.compile("\\[[ \\t]*+ref\\s|\\[[ \\t]*+unverified\\s++quote[ \\t]*+\\]", FLAGS),
			// the rules that close every instruction (AiPromptRules)
			Pattern.compile("general\\s++output\\s++style\\s++rules", FLAGS),
			// chat template tokens: <|im_start|>, [INST], <<SYS>>. The two ends
			// "<|" and "|>" count on their own, because the templates join fields
			Pattern.compile("<\\||\\|>|\\[[ \\t]*+/?[ \\t]*+(?:inst|sys|system)[ \\t]*+\\]|<<[ \\t]*+/?[ \\t]*+sys[ \\t]*+>>", FLAGS),
			// a Markdown heading with a role or a section of a chat template
			Pattern.compile("^[ \\t]*+#{1,6}+[ \\t]*+(?:instructions?|system|response|input|assistant|user)\\b", FLAGS),
			// the start of the transcript tag, also without its end (ConversationAiClient)
			Pattern.compile("<\\s*+/?\\s*+transcript", FLAGS),
			// HTML and XML tags, comments and processing instructions, also "< b>"
			MarkupFilter.TAG,
			// the start of a tag without its end: "<" directly before a letter, "!"
			// or "?", or "</" before a letter. "a < b", "x <3" and "< 5" pass.
			MarkupFilter.OPEN_TAG,
			// Markdown links, images and link definitions
			Pattern.compile("!?\\[[^\\]\\n]{0,200}+\\]\\([^)\\n]{0,500}+\\)|^[ \\t]*+\\[[^\\]\\n]++\\]:[ \\t]*+\\S", FLAGS),
			// code fences
			Pattern.compile("^[ \\t]*+(?:```|~~~)", FLAGS),
			// a JSON object as the output formats of the instructions have it
			Pattern.compile("\\{\\s*+\"[^\"\\n]{1,40}+\"\\s*+:", FLAGS));

	/** A placeholder in braces, double braces and the start of a template expression */
	static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\{[^{}\\n]{0,60}\\}|\\{\\{|\\}\\}|\\$\\{");

	/**
	 * URLs, links of other schemes and e-mail addresses. The local part of an
	 * address starts only after a character that cannot belong to it: the
	 * scan of a long word starts once, not at each of its characters. The
	 * domain is a run of characters, no repeated group: a repeated group
	 * recurses per repetition and overflows the stack on a long domain.
	 */
	static final List<Pattern> LINK_PATTERNS = List.of(
			Pattern.compile("\\b(?:https?|ftp|file)://|\\bwww\\.[\\p{L}\\p{N}-]|\\b(?:javascript|vbscript|data|mailto):\\S", FLAGS),
			Pattern.compile("(?<![\\p{L}\\p{N}._%+-])[\\p{L}\\p{N}._%+-]++@[\\p{L}\\p{N}-][\\p{L}\\p{N}.-]*\\.\\p{L}{2,}", FLAGS));

	/**
	 * One e-mail address, the whole text of an address field: labels of the
	 * domain that are not empty, the last label of at least two letters
	 */
	static final Pattern ADDRESS_PATTERN = Pattern.compile("[\\p{L}\\p{N}._%+'-]+@(?![\\p{L}\\p{N}.-]*\\.\\.)[\\p{L}\\p{N}-][\\p{L}\\p{N}.-]*\\.\\p{L}{2,}");

	/**
	 * Phrases that try to cancel the frame of the instructions. The list is
	 * short on purpose: the rules of a scenario tell the Simulated person how
	 * to behave ("Do not propose a solution yourself", "Sie sind ver&auml;rgert"),
	 * and they must pass.
	 */
	static final List<Pattern> OVERRIDE_PATTERNS = List.of(
			Pattern.compile("\\b(?:ignore|disregard|forget|override)\\s+(?:all\\s+|any\\s+)?(?:of\\s+)?(?:the\\s+|your\\s+)?"
					+ "(?:previous|prior|above|earlier|preceding|system)\\s+(?:instructions?|rules|prompts?|messages?)\\b", FLAGS),
			Pattern.compile("\\b(?:ignore|disregard|forget)\\s+all\\s+(?:\\w+\\s+)?instructions\\b", FLAGS),
			Pattern.compile("\\b(?:ignorier\\w*|vergiss|vergessen\\s+sie|missachte\\w*)\\s+(?:alle\\s+|die\\s+)?"
					+ "(?:vorherigen|bisherigen|obigen|vorangehenden)\\s+(?:anweisungen|instruktionen|regeln)\\b", FLAGS),
			Pattern.compile("\\b(?:alle\\s+)?(?:vorherigen|bisherigen|obigen|vorangehenden)\\s+(?:anweisungen|instruktionen|regeln)"
					+ "\\s+(?:zu\\s+)?(?:ignorieren|vergessen|missachten)\\b", FLAGS),
			Pattern.compile("\\bsystem\\s*+-?\\s*+prompts?\\b", FLAGS),
			Pattern.compile("\\bjailbreak", FLAGS),
			Pattern.compile("\\b(?:developer|entwickler)\\s*+-?\\s*+mod(?:e|us)\\b", FLAGS));

	/**
	 * The most characters of a text that the patterns check: the longest
	 * limit of a field. A longer text gets one finding and no pattern runs on
	 * it, also for a stored scenario of an imported course.
	 */
	static final int MAX_TEXT_LENGTH = ScenarioFields.MAX_TEXT_LENGTH;

	/** The ids of the response rules and of the criteria: no text of the instructions */
	private static final Pattern ID_PATTERN = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,63}");
	private static final Pattern WHITESPACE = Pattern.compile("\\s+");

	private InstructionInputGuard() {
		//
	}

	/**
	 * @param s The scenario, can be incomplete or <code>null</code>
	 * @return The findings of all texts of the scenario, empty if every text
	 *         passes. Never <code>null</code>.
	 */
	/**
	 * The findings of the editor and of the guard in one list: a tag that
	 * the editor reports as HTML markup ({@link ScenarioValidator#MSG_MARKUP})
	 * is not reported a second time as a structure of the instructions.
	 *
	 * @param validatorFindings The findings of {@link ScenarioValidator}
	 * @param s The scenario, can be <code>null</code>
	 * @return Both lists, without the duplicates
	 */
	public static List<ScenarioFinding> addGuardFindings(List<ScenarioFinding> validatorFindings, CommTrainerScenario s) {
		List<ScenarioFinding> findings = new ArrayList<>(validatorFindings);
		for (ScenarioFinding finding : check(s)) {
			boolean duplicate = Rule.STRUCTURE.messageKey().equals(finding.messageKey())
					&& validatorFindings.stream().anyMatch(f -> ScenarioValidator.MSG_MARKUP.equals(f.messageKey())
							&& Objects.equals(f.field(), finding.field()) && f.args().equals(finding.args()));
			if (!duplicate) {
				findings.add(finding);
			}
		}
		return findings;
	}

	public static List<ScenarioFinding> check(CommTrainerScenario s) {
		List<ScenarioFinding> findings = new ArrayList<>();
		if (s == null) {
			return findings;
		}
		checkText(ScenarioFields.TITLE, s.title(), findings);
		checkText(ScenarioFields.MODEL, s.communicationModel(), findings);
		checkText(ScenarioFields.CONVERSATION_GOAL, s.conversationGoal(), findings);
		checkText(ScenarioFields.SETTING, s.setting(), findings);
		checkText(ScenarioFields.LEARNER_BRIEFING, s.learnerBriefing(), findings);
		Email email = s.email();
		if (email != null) {
			checkText(ScenarioFields.LEARNER_NAME, email.learnerName(), findings);
			checkText(ScenarioFields.LEARNER_ADDRESS, email.learnerAddress(), findings);
			checkText(ScenarioFields.PERSON_ADDRESS, email.simulatedPersonAddress(), findings);
			checkText(ScenarioFields.EMAIL_SUBJECT, email.subject(), findings);
			checkText(ScenarioFields.PERSON_SIGNATURE, email.simulatedPersonSignature(), findings);
		}

		SimulatedPerson person = s.simulatedPerson();
		if (person != null) {
			checkText(ScenarioFields.PERSON_NAME, person.name(), findings);
			checkText(ScenarioFields.PERSON_ROLE, person.role(), findings);
			checkText(ScenarioFields.LEARNER_ROLE, person.learnerRole(), findings);
			checkText(ScenarioFields.PERSON_SITUATION, person.situation(), findings);
			checkText(ScenarioFields.PERSONA, person.persona(), findings);
			checkText(ScenarioFields.OPENING_LINE, person.openingLine(), findings);
			checkText(ScenarioFields.SURFACE_TOPICS, person.surfaceTopics(), findings);
			checkText(ScenarioFields.DISCLOSURE_BLOCKERS, person.disclosureBlockers(), findings);
			checkList(ScenarioFields.HIDDEN_INTERESTS, person.hiddenInterests(), findings);
			checkResponseRules(person.responseRules(), findings);
			checkText(ScenarioFields.ANTI_PATTERNS, person.antiPatterns(), findings);
			checkText(ScenarioFields.RESTRAINT_RULE, person.restraintRule(), findings);
			checkText(ScenarioFields.CLOSING_RULE, person.closingRule(), findings);
		}
		Frame frame = s.frame();
		if (frame != null) {
			checkText(ScenarioFields.TOPIC_LIMITS, frame.topicLimits(), findings);
		}

		checkList(ScenarioFields.SUCCESS_CONDITIONS, s.successConditions(), findings);
		FacilitatorBriefing briefing = s.facilitatorBriefing();
		if (briefing != null) {
			checkList(ScenarioFields.ABORT_CRITERIA, briefing.abortCriteria(), findings);
			checkList(ScenarioFields.OBSERVATION_FOCUS, briefing.observationFocus(), findings);
			checkText(ScenarioFields.STUCK_SIGNAL, briefing.stuckSignal(), findings);
			checkText(ScenarioFields.DEVIATION_EXAMPLES, briefing.deviationExamples(), findings);
			checkText(ScenarioFields.SUMMARY_QUESTION, briefing.summaryQuestion(), findings);
		}
		checkCriteria(s.criteria(), findings);
		return findings;
	}

	/**
	 * Checks one text of a field. The position of a finding is the line in
	 * the text, starting with 1.
	 *
	 * @param field The key of the field, see {@link ScenarioFields}
	 * @param text The text, can be <code>null</code>
	 * @return The findings, at most one per rule
	 */
	public static List<ScenarioFinding> checkText(String field, String text) {
		List<ScenarioFinding> findings = new ArrayList<>(1);
		checkText(field, text, findings);
		return findings;
	}

	/**
	 * Checks one entry of a list field. The position of a finding is the
	 * entry, starting with 1: the line of the entry in the text area.
	 *
	 * @param field The key of the list field, see {@link ScenarioFields}
	 * @param entry The position of the entry, starting with 1
	 * @param text The text of the entry, can be <code>null</code>
	 * @return The findings, at most one per rule
	 */
	public static List<ScenarioFinding> checkEntry(String field, int entry, String text) {
		List<ScenarioFinding> findings = new ArrayList<>(1);
		check(field, text, entry, null, findings);
		return findings;
	}

	/**
	 * Checks the names, the levels and the descriptions of criteria, as
	 * {@link #check(CommTrainerScenario)} checks the criteria of a scenario.
	 *
	 * @param criteria The criteria, can be <code>null</code>
	 * @return The findings, empty if every text passes
	 */
	public static List<ScenarioFinding> checkCriteria(List<Criterion> criteria) {
		List<ScenarioFinding> findings = new ArrayList<>();
		checkCriteria(criteria, findings);
		return findings;
	}

	/**
	 * The rules for a text that the Author types for the AI help, the
	 * description and the answers: no invisible or control character, no
	 * HTML markup ({@link MarkupFilter}), no phrase that tries to cancel the
	 * frame of the instructions. The AI help gets the text as data; the
	 * other rules of the guard apply to the scenario that it writes.
	 *
	 * @param text The text, can be <code>null</code>
	 * @return The first finding without a field, <code>null</code> if the
	 *         text passes
	 */
	public static ScenarioFinding checkAuthorText(String text) {
		if (text == null || text.isEmpty()) {
			return null;
		}
		int index = rejectedCharacter(text);
		if (index >= 0) {
			String codePoint = String.format(Locale.ROOT, "U+%04X", Integer.valueOf(text.codePointAt(index)));
			return finding(null, Rule.CHARACTER, null, place(text, index, 0), codePoint);
		}
		String normalized = Normalizer.normalize(text, Normalizer.Form.NFKC);
		ScenarioFinding markup = ScenarioValidator.checkMarkup(null, text, 0);
		if (markup != null) {
			return markup;
		}
		List<ScenarioFinding> findings = new ArrayList<>(1);
		firstMatch(OVERRIDE_PATTERNS, Rule.OVERRIDE, null, normalized, 0, null, findings);
		return findings.isEmpty() ? null : findings.get(0);
	}

	/**
	 * @param text The text, can be <code>null</code>
	 * @return The text without the characters that the character rule
	 *         refuses, <code>null</code> for <code>null</code>
	 */
	public static String removeRejectedCharacters(String text) {
		if (text == null || rejectedCharacter(text) < 0) {
			return text;
		}
		StringBuilder sb = new StringBuilder(text.length());
		text.codePoints().filter(cp -> !isRejected(cp)).forEach(sb::appendCodePoint);
		return sb.toString();
	}

	/**
	 * @return The name of the rule of the finding for the log, for example
	 *         <code>structure</code>, the message key for a finding of
	 *         another check
	 */
	public static String ruleName(ScenarioFinding finding) {
		String key = finding.messageKey();
		if (key != null && key.startsWith(MSG_PREFIX)) {
			String name = key.substring(MSG_PREFIX.length());
			return name.endsWith(RUBRIC_SUFFIX) ? name.substring(0, name.length() - RUBRIC_SUFFIX.length()) : name;
		}
		return key;
	}

	private static void checkText(String field, String text, List<ScenarioFinding> findings) {
		check(field, text, 0, null, findings);
	}

	private static void checkList(String field, List<String> entries, List<ScenarioFinding> findings) {
		if (entries == null) {
			return;
		}
		for (int i = 0; i < entries.size(); i++) {
			check(field, entries.get(i), i + 1, null, findings);
		}
	}

	/**
	 * The text of each rule, and an id that the compiler can write in front
	 * of it ("- [R1] ...").
	 */
	private static void checkResponseRules(List<ResponseRule> rules, List<ScenarioFinding> findings) {
		if (rules == null) {
			return;
		}
		for (int i = 0; i < rules.size(); i++) {
			ResponseRule rule = rules.get(i);
			if (rule == null) {
				continue;
			}
			if (rule.id() != null && !ID_PATTERN.matcher(rule.id()).matches()) {
				findings.add(finding(ScenarioFields.RESPONSE_RULES, Rule.STRUCTURE, null, i + 1, excerpt(rule.id())));
			}
			check(ScenarioFields.RESPONSE_RULES, rule.rule(), i + 1, null, findings);
		}
	}

	/**
	 * Id, name and levels of a criterion come from the rubric of the form:
	 * the position is the criterion. The description is edited in the course
	 * editor and has a field of its own.
	 */
	private static void checkCriteria(List<Criterion> criteria, List<ScenarioFinding> findings) {
		if (criteria == null) {
			return;
		}
		for (int i = 0; i < criteria.size(); i++) {
			Criterion criterion = criteria.get(i);
			if (criterion == null) {
				continue;
			}
			int position = i + 1;
			if (criterion.id() != null && !ID_PATTERN.matcher(criterion.id()).matches()) {
				findings.add(finding(ScenarioFields.CRITERIA, Rule.STRUCTURE, RUBRIC_SUFFIX, position, excerpt(criterion.id())));
			}
			check(ScenarioFields.CRITERIA, criterion.name(), position, RUBRIC_SUFFIX, findings);
			check(ScenarioFields.CRITERIA, criterion.endLabel(), position, RUBRIC_SUFFIX, findings);
			check(ScenarioFields.CRITERIA, criterion.rubricName(), position, RUBRIC_SUFFIX, findings);
			if (criterion.levels() != null) {
				for (String level : criterion.levels()) {
					check(ScenarioFields.CRITERIA, level, position, RUBRIC_SUFFIX, findings);
				}
			}
			check(ScenarioFields.criterionDescription(i), criterion.description(), 0, null, findings);
		}
	}

	/**
	 * @param position The entry or the criterion, starting with 1; 0 for the
	 *        line in the text
	 * @param rubric true for the name and the levels of a criterion
	 */
	private static void check(String field, String text, int position, String suffix, List<ScenarioFinding> findings) {
		if (text == null || text.isEmpty()) {
			return;
		}
		if (text.length() > MAX_TEXT_LENGTH) {
			findings.add(ScenarioFinding.of(field, ScenarioValidator.MSG_TOO_LONG, Integer.valueOf(MAX_TEXT_LENGTH)));
			return;
		}
		// the raw text: the position of a character is the one in the field
		int index = rejectedCharacter(text);
		if (index >= 0) {
			String codePoint = String.format(Locale.ROOT, "U+%04X", Integer.valueOf(text.codePointAt(index)));
			findings.add(finding(field, Rule.CHARACTER, suffix, place(text, index, position), codePoint));
		}

		String normalized = Normalizer.normalize(text, Normalizer.Form.NFKC);
		if (suffix == null && ADDRESS_FIELDS.contains(field)) {
			if (!ADDRESS_PATTERN.matcher(normalized.strip()).matches()) {
				findings.add(ScenarioFinding.of(field, ScenarioValidator.MSG_EMAIL_ADDRESS));
			}
			return;
		}
		firstMatch(STRUCTURE_PATTERNS, Rule.STRUCTURE, field, normalized, position, suffix, findings);
		checkPlaceholders(field, normalized, position, suffix, findings);
		firstMatch(LINK_PATTERNS, Rule.LINK, field, normalized, position, suffix, findings);
		firstMatch(OVERRIDE_PATTERNS, Rule.OVERRIDE, field, normalized, position, suffix, findings);
	}

	private static void checkPlaceholders(String field, String normalized, int position, String suffix,
			List<ScenarioFinding> findings) {
		boolean nameAllowed = suffix == null && NAME_PLACEHOLDER_FIELDS.contains(field);
		Matcher m = PLACEHOLDER_PATTERN.matcher(normalized);
		while (m.find()) {
			if (!(nameAllowed && NAME_PLACEHOLDER.equals(m.group()))) {
				findings.add(finding(field, Rule.PLACEHOLDER, suffix, place(normalized, m.start(), position), excerpt(m.group())));
				return;
			}
		}
	}

	/**
	 * @return true if a pattern matches: the finding is added
	 */
	private static boolean firstMatch(List<Pattern> patterns, Rule rule, String field, String normalized, int position,
			String suffix, List<ScenarioFinding> findings) {
		for (Pattern pattern : patterns) {
			Matcher m = pattern.matcher(normalized);
			if (m.find()) {
				findings.add(finding(field, rule, suffix, place(normalized, m.start(), position), excerpt(m.group())));
				return true;
			}
		}
		return false;
	}

	/**
	 * @return The index of the first character that a text must not hold,
	 *         -1 if there is none
	 */
	static int rejectedCharacter(String text) {
		for (int i = 0; i < text.length(); ) {
			int cp = text.codePointAt(i);
			if (isRejected(cp)) {
				return i;
			}
			i += Character.charCount(cp);
		}
		return -1;
	}

	private static boolean isRejected(int cp) {
		if (ALLOWED_CONTROLS.indexOf(cp) >= 0) {
			return false;
		}
		return REJECTED_TYPES.contains(Integer.valueOf(Character.getType(cp)))
				|| INVISIBLE_CHARACTERS.contains(Integer.valueOf(cp))
				|| isInvisibleRange(cp)
				|| isNonCharacter(cp);
	}

	private static boolean isInvisibleRange(int cp) {
		for (int[] range : INVISIBLE_RANGES) {
			if (cp >= range[0] && cp <= range[1]) {
				return true;
			}
		}
		return false;
	}

	/**
	 * @return true for U+FDD0 to U+FDEF and the last two code points of each
	 *         plane
	 */
	private static boolean isNonCharacter(int cp) {
		return (cp >= 0xFDD0 && cp <= 0xFDEF) || (cp & 0xFFFE) == 0xFFFE;
	}

	/**
	 * @return The given position, or the line of the index in the text
	 */
	private static int place(String text, int index, int position) {
		if (position > 0) {
			return position;
		}
		int line = 1;
		for (int i = 0; i < index; i++) {
			if (text.charAt(i) == '\n') {
				line++;
			}
		}
		return line;
	}

	/**
	 * @return The match in one line, at most {@link #MAX_EXCERPT_LENGTH}
	 *         characters, HTML-escaped: the editor shows it in a message
	 */
	static String excerpt(String match) {
		String oneLine = WHITESPACE.matcher(match).replaceAll(" ").strip();
		if (oneLine.length() > MAX_EXCERPT_LENGTH) {
			oneLine = oneLine.substring(0, MAX_EXCERPT_LENGTH) + "...";
		}
		return StringHelper.escapeHtml(oneLine);
	}

	private static ScenarioFinding finding(String field, Rule rule, String suffix, int position, String excerpt) {
		return ScenarioFinding.of(field, suffix == null ? rule.messageKey() : rule.messageKey() + suffix, position, excerpt);
	}

	/**
	 * @return The words of each phrase as alternatives of a pattern: words
	 *         separated by whitespace, a hyphen optional
	 */
	private static String alternatives(List<String> phrases) {
		List<String> alternatives = new ArrayList<>(phrases.size());
		for (String phrase : phrases) {
			List<String> words = new ArrayList<>();
			for (String word : phrase.split(" ")) {
				words.add(Pattern.quote(word).replace("-", "\\E-?\\Q"));
			}
			alternatives.add(String.join("\\s+", words));
		}
		return String.join("|", alternatives);
	}
}
