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
package org.olat.modules.commtrainer.manager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.logging.log4j.Logger;
import org.olat.core.commons.services.ai.conversation.manager.AiReplyCleaner;
import org.olat.core.commons.services.ai.conversation.MarkupFilter;
import org.olat.core.commons.services.ai.conversation.manager.ModelTextLog;
import org.olat.core.commons.services.ai.conversation.manager.QuoteVerifier;
import org.olat.core.logging.Tracing;
import org.olat.core.util.StringHelper;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerSpeaker;
import org.olat.modules.commtrainer.model.CommTrainerTurn;
import org.olat.modules.commtrainer.model.RubricScale;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation.CriterionFeedback;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation.Quote;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation.SpellingFinding;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Debriefing;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;

/**
 * Parses the JSON evaluation of the Facilitator into a
 * {@link CommTrainerEvaluation} and checks the quotes and the spelling findings
 * against the Learner turns of the conversation.
 * <p>
 * Contract:
 * <pre>
 * {"summary": "...",
 *  "criteria": [{"id": "K1", "value": 2, "assessment": "...", "quotes": [{"quote": "...", "turn": 4}],
 *                "suggestion": "...", "betterWording": "..."},
 *               {"id": "K8", "value": 2, ..., "findings": [{"wrong": "...", "correct": "..."}]}],
 *  "nextTask": "...", "simulatedPersonView": "..."}
 * </pre>
 * <code>value</code> is a value of the scale of the criterion (the key
 * <code>level</code> is read when <code>value</code> is missing), the parser
 * turns it into the level of the criterion, see {@link RubricScale#levelOf(double)}.
 * A block of the debriefing that the scenario does not write is empty.
 * <code>quotes</code> holds 1 or 2 quotes. The fields <code>quote</code> and
 * <code>turn</code> of the criterion object (the contract up to template
 * version proto-4) are read when <code>quotes</code> is missing or empty.
 * <code>findings</code> is read only for a spelling criterion of the
 * scenario, <code>eventTurn</code> (a number) only for a reaction criterion.
 * The separate spelling check returns
 * <code>{"findings": [{"wrong": "...", "correct": "..."}]}</code>, see
 * {@link #parseSpellingCheck(String)}.
 *
 * Initial date: 2026-11-19<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerEvaluationParser {

	private static final Logger log = Tracing.createLoggerFor(CommTrainerEvaluationParser.class);

	private static final int MIN_LEVEL = 0;
	/** The most characters of a block of the debriefing */
	public static final int BLOCK_MAX_LENGTH = 1000;
	private static final String ELLIPSIS = "...";
	/** The most quotes per criterion, as in the instruction of the evaluation */
	public static final int MAX_QUOTES = 2;
	/** The word limit of one quote, as in the instruction of the evaluation */
	public static final int QUOTE_MAX_WORDS = QuoteVerifier.QUOTE_MAX_WORDS;
	/** The most spelling findings per criterion that the parser reads */
	static final int MAX_FINDINGS = 50;
	/** The most words of the wrong form of a spelling finding */
	static final int FINDING_MAX_WORDS = 3;
	/** The largest difference of the word counts of the wrong and the correct form */
	static final int FINDING_MAX_WORD_DIFFERENCE = 1;
	/** The largest normalized edit distance of the wrong and the correct form */
	static final double FINDING_MAX_DISTANCE = 0.4d;
	/** The most words of a salutation line or of one line of the closing block of an e-mail */
	static final int EMAIL_FRAME_LINE_MAX_WORDS = 5;
	/** The most lines of the closing block of an e-mail: a closing and a signature of 3 lines */
	static final int EMAIL_CLOSING_MAX_LINES = 4;
	/** One Unicode line break */
	private static final Pattern LINE_BREAK = Pattern.compile("\\R");
	/** A second JSON value after the object refuses the reply: "{forged} text {real}" never parses */
	private static final ObjectMapper MAPPER = JsonMapper.builder()
			.enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
			.build();
	private static final Pattern WHITESPACE = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);
	private static final Pattern VALUE_TEXT = Pattern.compile("-?\\d{1,6}(?:\\.\\d{1,6})?");
	/**
	 * The marks of the e-mail transcript in a quote: the label "Betreff:" at
	 * the start, and a "|" at the start of a line or between whitespace
	 */
	private static final Pattern TRANSCRIPT_MARKS = Pattern.compile(
			"^\\s*betreff\\s*:|(?:^|(?<=\\s))\\|(?=\\s|$)", Pattern.CASE_INSENSITIVE | Pattern.MULTILINE);
	/** The keys of the criterion id in a criterion object, in the order of the lookup */
	private static final String[] CRITERION_ID_KEYS = { "id", "criterionId", "criterion" };
	/** The typographic apostrophe U+2019, compared as straight apostrophe */
	private static final char TYPOGRAPHIC_APOSTROPHE = (char)0x2019;
	/** A run of characters without whitespace: one word of a line */
	private static final Pattern WORD = Pattern.compile("\\S+");

	private CommTrainerEvaluationParser() {
		//
	}

	/**
	 * Parses the evaluation. The criteria of the result follow the order of
	 * the scenario. The id of a criterion is read from <code>id</code>, else
	 * from <code>criterionId</code>, else from <code>criterion</code>, trimmed
	 * and case insensitive. A criterion with an id that is not in the scenario
	 * is dropped, and the first criterion of an id wins. A criterion of the
	 * scenario that is missing in the JSON is added as "not observable" with
	 * empty texts. A value that is not a value of the scale of the criterion
	 * (as number or as text) is "not observable" (<code>null</code>). The name and the
	 * level text come from the scenario. Each text has the Swiss spelling; a
	 * text sent as array is joined with a space. At most {@link #MAX_QUOTES}
	 * quotes with a text are kept. No quote is verified and the findings of a
	 * spelling criterion are not checked yet, see
	 * {@link #verifyQuotes(CommTrainerEvaluation, List)}.
	 * <p>
	 * The blocks of the debriefing are read only if the scenario writes them,
	 * see {@link Debriefing}, each cut to {@link #BLOCK_MAX_LENGTH} characters.
	 *
	 * @param modelText The raw text of the model, with or without code fence,
	 *        reasoning block or text around the JSON
	 * @param scenario The scenario of the conversation
	 * @return The evaluation, empty for malformed JSON, a missing
	 *         <code>criteria</code> array or a <code>criteria</code> array
	 *         without a criterion of the scenario. Never throws.
	 */
	public static Optional<CommTrainerEvaluation> parse(String modelText, CommTrainerScenario scenario) {
		try {
			Optional<String> json = AiReplyCleaner.extractJsonObject(modelText);
			if (json.isEmpty()) {
				logParseFailure(log, "Communication Trainer evaluation without JSON object", modelText, null);
				return Optional.empty();
			}

			JsonNode root = MAPPER.readTree(json.get());
			if (root == null || !root.isObject()) {
				logParseFailure(log, "Communication Trainer evaluation is not a JSON object", modelText, null);
				return Optional.empty();
			}

			JsonNode criteriaNode = root.get("criteria");
			if (criteriaNode == null || !criteriaNode.isArray()) {
				logParseFailure(log, "Communication Trainer evaluation without criteria array", modelText, null);
				return Optional.empty();
			}

			Map<String, JsonNode> criterionNodes = criterionNodesById(criteriaNode);
			List<CriterionFeedback> criteria = new ArrayList<>();
			int matched = 0;
			for (Criterion criterion : scenario.criteria()) {
				JsonNode node = criterionNodes.get(normalizeId(criterion.id()));
				if (node != null) {
					matched++;
				}
				criteria.add(toFeedback(criterion, node));
			}
			if (matched == 0) {
				logParseFailure(log, "Communication Trainer evaluation without a criterion of the scenario", modelText, null);
				return Optional.empty();
			}

			Debriefing blocks = scenario.facilitatorBriefing() == null
					? Debriefing.ALL : scenario.facilitatorBriefing().debriefingOrDefault();
			return Optional.of(new CommTrainerEvaluation(block(root, "summary", blocks.summary()), criteria,
					block(root, "nextTask", blocks.nextTask()),
					block(root, "simulatedPersonView", blocks.simulatedPersonView())));
		} catch (JsonProcessingException e) {
			logParseFailure(log, "Communication Trainer evaluation with malformed JSON", modelText, null);
			return Optional.empty();
		} catch (Exception e) {
			logParseFailure(log, "Communication Trainer evaluation cannot be parsed", modelText, e);
			return Optional.empty();
		}
	}

	/**
	 * Checks the quotes and the findings as {@link #verifyQuotes(CommTrainerEvaluation, List)},
	 * merges the findings of the separate spelling check into each spelling
	 * criterion and sets the level of a spelling criterion from the number of
	 * its verified findings.
	 * <p>
	 * Spelling criterion: the findings of the evaluation come first, then the
	 * findings of the spelling check; a finding whose wrong form overlaps the
	 * wrong form of a finding before it is dropped, see
	 * {@link #verifyFindings(List, List)}. The level is
	 * {@link Criterion#levelForFindings(int)} of the number of verified
	 * findings, with the level text of the scenario. The level of the model
	 * does not count. Without a level of the model, without findings of the
	 * model and without a spelling check, the criterion stays "not
	 * observable": nobody has checked the text.
	 * <p>
	 * Reaction criterion: see {@link #checkReaction(CriterionFeedback, Set, int)}.
	 * Every other criterion: a level above the lowest without a verified quote is
	 * withdrawn, see {@link #checkEvidence(CriterionFeedback)}. The assessment, the quotes,
	 * the suggestion and the better wording of the model are always removed:
	 * they can name another number of errors than the verified findings. The
	 * list of the findings and the number of the findings are the evidence.
	 * <p>
	 * The salutation at the start of an e-mail body is never checked, also
	 * when the text goes on in the same line, see
	 * {@link #checkedBody(String, String)}.
	 *
	 * @param e The evaluation
	 * @param scenario The scenario of the evaluation, <code>null</code> keeps
	 *        the level of a spelling criterion as the model gave it
	 * @param turns The turns of the conversation
	 * @param spellingCheckFindings The findings of the spelling check, not
	 *        verified yet. <code>null</code> if the check did not run or failed.
	 * @return A new evaluation with the verified quotes and findings
	 */
	public static CommTrainerEvaluation verify(CommTrainerEvaluation e, CommTrainerScenario scenario, List<CommTrainerTurn> turns,
			List<SpellingFinding> spellingCheckFindings) {
		List<CommTrainerTurn> learnerTurns = learnerTurns(turns);
		Set<Integer> personTurns = personTurns(turns);
		int lastLearnerTurn = lastLearnerTurn(learnerTurns);
		Map<String, Criterion> scenarioCriteria = new HashMap<>();
		if (scenario != null && scenario.criteria() != null) {
			for (Criterion criterion : scenario.criteria()) {
				if (criterion != null) {
					scenarioCriteria.putIfAbsent(normalizeId(criterion.id()), criterion);
				}
			}
		}
		String personName = scenario == null || scenario.simulatedPerson() == null
				? null : scenario.simulatedPerson().name();

		List<CriterionFeedback> criteria = new ArrayList<>(e.criteria().size());
		for (CriterionFeedback feedback : e.criteria()) {
			CriterionFeedback verified = verify(feedback, learnerTurns, spellingCheckFindings, personName);
			if (verified.reaction()) {
				verified = checkReaction(verified, personTurns, lastLearnerTurn);
			} else if (!verified.spelling()) {
				verified = checkEvidence(verified);
			}
			Criterion criterion = scenarioCriteria.get(normalizeId(feedback.criterionId()));
			if (verified.spelling() && criterion != null) {
				boolean checked = spellingCheckFindings != null || feedback.level() != null || !feedback.findings().isEmpty();
				if (checked) {
					verified = levelFromFindings(verified, criterion);
				}
				verified = withoutModelTexts(verified);
			}
			criteria.add(verified);
		}
		return e.withCriteria(criteria);
	}

	/**
	 * Every other criterion: a level above the lowest needs a verified quote from a
	 * Learner turn, else the level is withdrawn, see
	 * {@link #withdrawn(CriterionFeedback)}. Level 0 and "not observable" stay
	 * as the model gave them.
	 */
	private static CriterionFeedback checkEvidence(CriterionFeedback feedback) {
		Integer level = feedback.level();
		if (level == null || level.intValue() <= MIN_LEVEL) {
			return feedback;
		}
		boolean evidence = feedback.quotes().stream().anyMatch(Quote::verified);
		return evidence ? feedback : withdrawn(feedback);
	}

	/**
	 * A reaction criterion needs a chance to react: an event in a turn of the
	 * Simulated person after the last Learner turn (for example an objection
	 * in the closing reply) leaves no chance. Then the criterion is "not
	 * rated", whatever level the model gave, see
	 * {@link #eventAfterLastLearnerTurn(CriterionFeedback, List)}.
	 * <p>
	 * A reaction criterion with a level above the lowest needs evidence after the
	 * event: <code>eventTurn</code> is the number of a turn of the Simulated
	 * person, and a verified quote comes from a Learner turn with a higher
	 * number. Else the level is withdrawn, see {@link #withdrawn(CriterionFeedback)}.
	 * Level 0 and "not observable" of an event before the last Learner turn
	 * stay as the model gave them.
	 */
	private static CriterionFeedback checkReaction(CriterionFeedback feedback, Set<Integer> personTurns,
			int lastLearnerTurn) {
		Integer event = feedback.eventTurn();
		if (isEventAfterLastLearnerTurn(event, personTurns, lastLearnerTurn)) {
			return withdrawn(feedback);
		}
		Integer level = feedback.level();
		if (level == null || level.intValue() <= MIN_LEVEL) {
			return feedback;
		}
		boolean evidence = event != null && personTurns.contains(event) && feedback.quotes().stream()
				.anyMatch(q -> q.verified() && q.turn() != null && q.turn().intValue() > event.intValue());
		return evidence ? feedback : withdrawn(feedback);
	}

	/**
	 * @param feedback The feedback of a criterion
	 * @param turns The turns of the conversation
	 * @return true for a reaction criterion whose <code>eventTurn</code> is a
	 *         turn of the Simulated person after the last Learner turn: the
	 *         Learner had no chance to react. Such a criterion is "not
	 *         rated" after {@link #verify(CommTrainerEvaluation, CommTrainerScenario, List, List)}.
	 */
	public static boolean eventAfterLastLearnerTurn(CriterionFeedback feedback, List<CommTrainerTurn> turns) {
		if (feedback == null || !feedback.reaction()) {
			return false;
		}
		return isEventAfterLastLearnerTurn(feedback.eventTurn(), personTurns(turns), lastLearnerTurn(learnerTurns(turns)));
	}

	private static boolean isEventAfterLastLearnerTurn(Integer event, Set<Integer> personTurns, int lastLearnerTurn) {
		return event != null && personTurns.contains(event) && event.intValue() > lastLearnerTurn;
	}

	/**
	 * @return The LEARNER turns, an e-mail without its verified quote lines:
	 *         a quote and a finding are checked only against the lines that
	 *         the Learner wrote, never against the quoted earlier e-mail. A
	 *         quote line that the Learner typed is text of the Learner, as
	 *         the evaluation sees it, see
	 *         {@link CommTrainerEmailQuote#forModels(List, boolean)}
	 */
	private static List<CommTrainerTurn> learnerTurns(List<CommTrainerTurn> turns) {
		List<CommTrainerTurn> learnerTurns = new ArrayList<>();
		for (CommTrainerTurn turn : CommTrainerEmailQuote.forModels(turns, false)) {
			if (turn != null && turn.speaker() == CommTrainerSpeaker.LEARNER) {
				learnerTurns.add(turn);
			}
		}
		return learnerTurns;
	}

	private static Set<Integer> personTurns(List<CommTrainerTurn> turns) {
		Set<Integer> personTurns = new HashSet<>();
		if (turns != null) {
			for (CommTrainerTurn turn : turns) {
				if (turn != null && turn.speaker() == CommTrainerSpeaker.SIMULATED_PERSON) {
					personTurns.add(Integer.valueOf(turn.number()));
				}
			}
		}
		return personTurns;
	}

	/**
	 * @return The highest number of a LEARNER turn, -1 without a LEARNER turn
	 */
	private static int lastLearnerTurn(List<CommTrainerTurn> learnerTurns) {
		int last = -1;
		for (CommTrainerTurn turn : learnerTurns) {
			last = Math.max(last, turn.number());
		}
		return last;
	}

	/**
	 * @return The feedback "not rated": no level, no level text, no
	 *         assessment, no quotes, no suggestion and no better wording,
	 *         <code>levelWithdrawn</code> is <code>true</code>
	 */
	private static CriterionFeedback withdrawn(CriterionFeedback f) {
		return new CriterionFeedback(f.criterionId(), f.criterionName(), null, "", "", List.of(), "", "", f.spelling(),
				f.findings(), true, f.reaction(), f.eventTurn());
	}

	/**
	 * @return The feedback with the level of the number of its verified
	 *         findings, see {@link #verify(CommTrainerEvaluation, CommTrainerScenario, List, List)}
	 */
	private static CriterionFeedback levelFromFindings(CriterionFeedback f, Criterion criterion) {
		int level = criterion.levelForFindings(f.findings().size());
		String levelText = criterion.levelText(level);
		if (levelText == null) {
			levelText = "";
		}
		return new CriterionFeedback(f.criterionId(), f.criterionName(), Integer.valueOf(level), levelText,
				f.assessment(), f.quotes(), f.suggestion(), f.betterWording(), true, f.findings(), false, f.reaction(),
				f.eventTurn());
	}

	/**
	 * @return The feedback of a spelling criterion without the assessment,
	 *         the quotes, the suggestion and the better wording of the model,
	 *         see {@link #verify(CommTrainerEvaluation, CommTrainerScenario, List, List)}
	 */
	private static CriterionFeedback withoutModelTexts(CriterionFeedback f) {
		return new CriterionFeedback(f.criterionId(), f.criterionName(), f.level(), f.levelText(), "", List.of(), "", "",
				f.spelling(), f.findings(), f.levelWithdrawn(), f.reaction(), f.eventTurn());
	}

	/**
	 * Checks the quote of each criterion against the LEARNER turns. Both texts
	 * are compared in lower case, with the Swiss spelling, with the
	 * typographic apostrophe as straight apostrophe and with each whitespace
	 * run as one space. The quote marks and a leading or trailing ellipsis
	 * (<code>...</code> or U+2026) around the quote are removed. The quote is
	 * verified when a LEARNER turn contains it: first the turn that the model
	 * names, then the other LEARNER turns in the order of the conversation. In
	 * the second case, <code>turn</code> is corrected. A quote that is not
	 * verified has the turn <code>null</code> and keeps the text of the model.
	 * A blank quote is not verified.
	 * <p>
	 * A verified quote gets the text of the Learner passage without the quote
	 * marks of the model, each whitespace run as one space, without the
	 * salutation line of an e-mail at its start, see
	 * {@link #withoutSalutationLine(String, CommTrainerTurn)}, and at most
	 * {@link #QUOTE_MAX_WORDS} words, see {@link #limitWords(String)}. A
	 * second quote with the same passage as the first is dropped.
	 * <p>
	 * E-mail scenario: the quote can come from the text (the body) or from
	 * the subject of a LEARNER turn. A quote that goes over a line break of
	 * the body is found, because each whitespace run counts as one space. A
	 * quote with the marks of the e-mail transcript is tried a second time
	 * without them, see {@link #quoteVariants(String)}. A quote that goes from
	 * the subject into the body is not verified.
	 * <p>
	 * Spelling criterion: only the verified findings stay, see
	 * {@link #verifyFindings(List, List)}. The level stays as the model gave
	 * it; {@link #verify(CommTrainerEvaluation, CommTrainerScenario, List, List)}
	 * sets it from the number of findings.
	 * <p>
	 * Reaction criterion: a level above the lowest without a verified quote after the
	 * event is withdrawn, see {@link #checkReaction(CriterionFeedback, Set)}.
	 *
	 * @param e The evaluation
	 * @param turns The turns of the conversation
	 * @return A new evaluation with the verified quotes and findings
	 */
	public static CommTrainerEvaluation verifyQuotes(CommTrainerEvaluation e, List<CommTrainerTurn> turns) {
		return verify(e, null, turns, null);
	}

	private static CriterionFeedback verify(CriterionFeedback feedback, List<CommTrainerTurn> learnerTurns,
			List<SpellingFinding> spellingCheckFindings, String personName) {
		List<SpellingFinding> findings = List.of();
		if (feedback.spelling()) {
			List<SpellingFinding> all = new ArrayList<>(feedback.findings());
			if (spellingCheckFindings != null) {
				all.addAll(spellingCheckFindings);
			}
			findings = verifyFindings(all, learnerTurns, personName);
		}

		List<Quote> quotes = checkQuotes(feedback.quotes(), learnerTurns);
		return new CriterionFeedback(feedback.criterionId(), feedback.criterionName(), feedback.level(),
				feedback.levelText(), feedback.assessment(), quotes, feedback.suggestion(), feedback.betterWording(),
				feedback.spelling(), findings, feedback.levelWithdrawn(), feedback.reaction(), feedback.eventTurn());
	}

	/**
	 * Checks the quotes of one criterion with the {@link QuoteVerifier}: each
	 * LEARNER turn is one passage.
	 *
	 * @param quotes The quotes of the model
	 * @param learnerTurns The LEARNER turns, an e-mail with its own text only
	 * @return The checked quotes, see {@link QuoteVerifier#verifyQuotes(List, List)}
	 */
	private static List<Quote> checkQuotes(List<Quote> quotes, List<CommTrainerTurn> learnerTurns) {
		List<QuoteVerifier.Passage> passages = learnerTurns.stream()
				.map(turn -> new QuoteVerifier.Passage(turn.number(), turn.text(), turn.subject()))
				.toList();
		List<QuoteVerifier.Quote> modelQuotes = quotes.stream()
				.map(quote -> new QuoteVerifier.Quote(quote.text(), quote.turn(), quote.verified()))
				.toList();
		return QuoteVerifier.verifyQuotes(modelQuotes, passages).stream()
				.map(quote -> new Quote(quote.text(), quote.turn(), quote.verified()))
				.toList();
	}

	/**
	 * Checks the spelling findings against the LEARNER turns. A finding stays
	 * only if
	 * <ul>
	 * <li>it is a correction, see {@link #isCorrection(String, String)}: the
	 * wrong form has a letter or a digit and at most
	 * {@link #FINDING_MAX_WORDS} words, the correct form is not blank, not
	 * equal to the wrong form, has at most 1 word more or less, and the
	 * normalized edit distance of the two forms is at most
	 * {@link #FINDING_MAX_DISTANCE},</li>
	 * <li>a LEARNER turn contains the wrong form as exact text, in its subject
	 * or in its text without the salutation line and the closing block of an
	 * e-mail (see {@link #checkedBody(String)}), and the wrong form starts and
	 * ends at a word boundary of that text,</li>
	 * <li>its wrong form does not overlap the wrong form of a finding before
	 * it: one contains the other at word boundaries.</li>
	 * </ul>
	 * The comparison is case sensitive. Only these differences are allowed:
	 * each whitespace run counts as one space, the typographic apostrophe
	 * counts as straight apostrophe, and the Learner text gets the Swiss
	 * spelling and no dashes, as the model text before the parsing. Quote
	 * marks around a form are removed. A wrong form with the marks of the
	 * e-mail transcript is tried a second time without them. The first
	 * Learner turn that contains the wrong form is the turn of the finding.
	 * <p>
	 * Two adjustments of the forms of the model:
	 * <ul>
	 * <li>A wrong form of more than {@link #FINDING_MAX_WORDS} words loses the
	 * words at its start and at its end that the correct form has unchanged,
	 * for example "an zwei Vormitagen ohne Telefon" to "Vormitagen", see
	 * {@link #withoutCommonWords(String, String)}.</li>
	 * <li>A wrong form that the Learner text has only with another case of
	 * the first letter of a word ("An zwei Vormitagen" for "an zwei
	 * Vormitagen") takes the form of the Learner text, and the correct form
	 * takes the same case at the start of these words.</li>
	 * </ul>
	 * A finding whose correct form only adds or removes punctuation at the
	 * start or at the end of the wrong form ("Ende Mai" to "Ende Mai,",
	 * "Nicola," to "Nicola") never stays, see
	 * {@link #isEdgePunctuationOnly(String, String)}: the Learner text never
	 * has a missing comma, thus such a finding was always "verified". A real
	 * comma error shows the words on both sides ("sage dass" to "sage,
	 * dass") and stays.
	 *
	 * @param findings The findings of the model
	 * @param learnerTurns The LEARNER turns
	 * @return The verified findings with their turn, in the order of the model
	 */
	static List<SpellingFinding> verifyFindings(List<SpellingFinding> findings, List<CommTrainerTurn> learnerTurns) {
		return verifyFindings(findings, learnerTurns, null);
	}

	/**
	 * @param personName The name of the Simulated person, see
	 *        {@link #checkedBody(String, String)}, can be <code>null</code>
	 * @return The verified findings of {@link #verifyFindings(List, List)}
	 */
	static List<SpellingFinding> verifyFindings(List<SpellingFinding> findings, List<CommTrainerTurn> learnerTurns,
			String personName) {
		List<SpellingFinding> verified = new ArrayList<>();
		if (findings == null) {
			return verified;
		}
		List<CheckedText> texts = new ArrayList<>(learnerTurns.size());
		for (CommTrainerTurn turn : learnerTurns) {
			String body = turn.subject() == null ? turn.text() : checkedBody(turn.text(), personName);
			texts.add(new CheckedText(turn.number(), exactText(body),
					turn.subject() == null ? null : exactText(turn.subject())));
		}
		for (SpellingFinding finding : findings) {
			if (finding == null) {
				continue;
			}
			String correct = findingText(finding.correct());
			for (String wrong : List.of(findingText(finding.wrong()),
					findingText(TRANSCRIPT_MARKS.matcher(finding.wrong()).replaceAll(" ")))) {
				SpellingFinding match = matchFinding(texts, wrong, correct);
				if (match != null) {
					boolean duplicate = verified.stream()
							.anyMatch(f -> containsWord(f.wrong(), match.wrong()) || containsWord(match.wrong(), f.wrong()));
					if (!duplicate) {
						verified.add(match);
					}
					break;
				}
			}
		}
		return verified;
	}

	/**
	 * @return The finding with the turn of the first Learner text that has
	 *         the wrong form, see {@link #verifyFindings(List, List)}, else
	 *         <code>null</code>
	 */
	private static SpellingFinding matchFinding(List<CheckedText> texts, String wrongForm, String correctForm) {
		String[] forms = withoutCommonWords(wrongForm, correctForm);
		String wrong = forms[0];
		String correct = forms[1];
		if (!isCorrection(wrong, correct)) {
			return null;
		}
		String form = wrong.replace(TYPOGRAPHIC_APOSTROPHE, '\'');
		if (isEdgePunctuationOnly(form, correct.replace(TYPOGRAPHIC_APOSTROPHE, '\''))) {
			return null;
		}
		for (CheckedText text : texts) {
			for (String part : text.parts()) {
				if (!wordMatches(part, form).isEmpty()) {
					return new SpellingFinding(wrong, correct, Integer.valueOf(text.number()));
				}
			}
		}
		return matchOtherCase(texts, form, correct);
	}

	/**
	 * The model can write the first letter of a word of the wrong form in
	 * another case than the Learner, for example at the start of the form.
	 *
	 * @param form The wrong form with straight apostrophes
	 * @param correct The correct form
	 * @return The finding with the form of the Learner text and the correct
	 *         form with the same case at the start of its words, else
	 *         <code>null</code>
	 */
	private static SpellingFinding matchOtherCase(List<CheckedText> texts, String form, String correct) {
		String lowerForm = form.toLowerCase(Locale.ROOT);
		if (lowerForm.length() != form.length()) {
			return null;
		}
		for (CheckedText text : texts) {
			for (String part : text.parts()) {
				String lowerPart = part.toLowerCase(Locale.ROOT);
				if (lowerPart.length() != part.length()) {
					continue;
				}
				for (int index : wordMatches(lowerPart, lowerForm)) {
					String passage = part.substring(index, index + form.length());
					if (passage.equals(form) || !differsOnlyAtWordStarts(passage, form)) {
						continue;
					}
					String adapted = withWordStartCase(correct, form, passage);
					if (isCorrection(passage, adapted) && !isEdgePunctuationOnly(passage, adapted)) {
						return new SpellingFinding(passage, adapted, Integer.valueOf(text.number()));
					}
				}
			}
		}
		return null;
	}

	/**
	 * @return true if the two texts of the same length differ only in the
	 *         case of letters at the start of a word
	 */
	private static boolean differsOnlyAtWordStarts(String a, String b) {
		for (int i = 0; i < a.length(); i++) {
			char ca = a.charAt(i);
			char cb = b.charAt(i);
			if (ca != cb) {
				boolean wordStart = i == 0 || !Character.isLetterOrDigit(a.charAt(i - 1));
				if (!wordStart || Character.toLowerCase(ca) != Character.toLowerCase(cb)) {
					return false;
				}
			}
		}
		return true;
	}

	/**
	 * @param correct The correct form of the model
	 * @param form The wrong form of the model
	 * @param passage The wrong form as in the Learner text
	 * @return The correct form with the case of the first letter of each word
	 *         as in the passage, where the model changed it. The words are
	 *         paired by position when both forms have the same number of
	 *         words, else only the first words.
	 */
	private static String withWordStartCase(String correct, String form, String passage) {
		String[] correctWords = correct.split(" ", -1);
		String[] formWords = form.split(" ", -1);
		String[] passageWords = passage.split(" ", -1);
		int pairs = correctWords.length == formWords.length ? correctWords.length : 1;
		for (int i = 0; i < pairs && i < formWords.length && i < passageWords.length; i++) {
			String word = correctWords[i];
			if (word.isEmpty() || formWords[i].isEmpty() || passageWords[i].isEmpty()
					|| formWords[i].charAt(0) == passageWords[i].charAt(0)) {
				continue;
			}
			char first = Character.isUpperCase(passageWords[i].charAt(0))
					? Character.toUpperCase(word.charAt(0)) : Character.toLowerCase(word.charAt(0));
			correctWords[i] = first + word.substring(1);
		}
		return String.join(" ", correctWords);
	}

	/**
	 * A model can copy a long passage for one error. A wrong form of more
	 * than {@link #FINDING_MAX_WORDS} words loses the words at its start and
	 * at its end that are the same in the correct form. At least one word of
	 * each form stays. If the rest only adds punctuation, the next removed
	 * word on that side comes back as context: "sage dass" to "sage, dass",
	 * not "sage" to "sage,". A shorter wrong form stays as it is: the words
	 * around a missing comma belong to the finding.
	 *
	 * @param wrong The wrong form, each whitespace run as one space
	 * @param correct The correct form, each whitespace run as one space
	 * @return The wrong and the correct form
	 */
	static String[] withoutCommonWords(String wrong, String correct) {
		if (QuoteVerifier.wordCount(wrong) <= FINDING_MAX_WORDS) {
			return new String[] { wrong, correct };
		}
		List<String> wrongWords = new ArrayList<>(Arrays.asList(WHITESPACE.split(wrong.trim())));
		List<String> correctWords = new ArrayList<>(Arrays.asList(WHITESPACE.split(correct.trim())));
		List<String> removedBefore = new ArrayList<>();
		List<String> removedAfter = new ArrayList<>();
		while (wrongWords.size() > 1 && correctWords.size() > 1 && wrongWords.get(0).equals(correctWords.get(0))) {
			removedBefore.add(wrongWords.remove(0));
			correctWords.remove(0);
		}
		while (wrongWords.size() > 1 && correctWords.size() > 1
				&& wrongWords.get(wrongWords.size() - 1).equals(correctWords.get(correctWords.size() - 1))) {
			removedAfter.add(0, wrongWords.remove(wrongWords.size() - 1));
			correctWords.remove(correctWords.size() - 1);
		}
		AddedPunctuation added = addedPunctuation(String.join(" ", wrongWords), String.join(" ", correctWords));
		if (added != null && !added.after().isEmpty() && !removedAfter.isEmpty()) {
			wrongWords.add(removedAfter.get(0));
			correctWords.add(removedAfter.get(0));
		}
		if (added != null && !added.before().isEmpty() && !removedBefore.isEmpty()) {
			wrongWords.add(0, removedBefore.get(removedBefore.size() - 1));
			correctWords.add(0, removedBefore.get(removedBefore.size() - 1));
		}
		return new String[] { String.join(" ", wrongWords), String.join(" ", correctWords) };
	}

	/**
	 * @return The punctuation that the correct form adds before and after
	 *         the wrong form, for example "," for "Hallo Nicola" to "Hallo
	 *         Nicola,". <code>null</code> if the correct form changes more
	 *         than that.
	 */
	static AddedPunctuation addedPunctuation(String wrong, String correct) {
		int index = wrong.isEmpty() ? -1 : correct.indexOf(wrong);
		if (index < 0) {
			return null;
		}
		String before = correct.substring(0, index);
		String after = correct.substring(index + wrong.length());
		if (!isPunctuation(before) || !isPunctuation(after)) {
			return null;
		}
		AddedPunctuation added = new AddedPunctuation(before.strip(), after.strip());
		return added.before().isEmpty() && added.after().isEmpty() ? null : added;
	}

	private static boolean isPunctuation(String text) {
		return text.codePoints().noneMatch(Character::isLetterOrDigit);
	}

	/**
	 * QA finding (fourth run): in an e-mail without errors, "Ende Mai" to
	 * "Ende Mai," and three more such findings were verified, because the
	 * Learner text never has the comma that the model adds. A comma at the
	 * edge of a form cannot be checked against the text: the word after it
	 * is missing.
	 *
	 * @param wrong The wrong form
	 * @param correct The correct form
	 * @return true if the correct form only adds punctuation at the start or
	 *         at the end of the wrong form, or only removes it there
	 */
	static boolean isEdgePunctuationOnly(String wrong, String correct) {
		return addedPunctuation(wrong, correct) != null || addedPunctuation(correct, wrong) != null;
	}

	/**
	 * The punctuation that a correct form adds around its wrong form.
	 *
	 * @param before The punctuation before the wrong form, can be empty
	 * @param after The punctuation after the wrong form, can be empty
	 */
	record AddedPunctuation(String before, String after) {
		//
	}

	/**
	 * A spelling, grammar or punctuation correction changes few characters of
	 * a short passage. A style rewrite, a new salutation ("Hallo Nicola" to
	 * "Guten Tag Nicola Graf") or a new closing ("LG" to "Freundliche Gruesse")
	 * is no correction.
	 *
	 * @param wrong The wrong form, without quote marks
	 * @param correct The correct form, without quote marks
	 * @return true if the wrong form has a letter or a digit and at most
	 *         {@link #FINDING_MAX_WORDS} words, the correct form is not blank
	 *         and not equal, the word counts differ by at most
	 *         {@link #FINDING_MAX_WORD_DIFFERENCE} and the normalized edit
	 *         distance is at most {@link #FINDING_MAX_DISTANCE}
	 */
	static boolean isCorrection(String wrong, String correct) {
		if (!hasLetterOrDigit(wrong) || correct.isEmpty() || wrong.equals(correct)) {
			return false;
		}
		int wrongWords = QuoteVerifier.wordCount(wrong);
		if (wrongWords > FINDING_MAX_WORDS || Math.abs(wrongWords - QuoteVerifier.wordCount(correct)) > FINDING_MAX_WORD_DIFFERENCE) {
			return false;
		}
		return normalizedDistance(wrong, correct) <= FINDING_MAX_DISTANCE;
	}

	/**
	 * @return The Levenshtein distance of the two texts, by characters and
	 *         case sensitive, divided by the length of the longer text. 0 for
	 *         two empty texts.
	 */
	static double normalizedDistance(String a, String b) {
		int longer = Math.max(a.length(), b.length());
		if (longer == 0) {
			return 0.0d;
		}
		int[] previous = new int[b.length() + 1];
		int[] current = new int[b.length() + 1];
		for (int j = 0; j <= b.length(); j++) {
			previous[j] = j;
		}
		for (int i = 1; i <= a.length(); i++) {
			current[0] = i;
			for (int j = 1; j <= b.length(); j++) {
				int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
				current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1), previous[j - 1] + cost);
			}
			int[] swap = previous;
			previous = current;
			current = swap;
		}
		return previous[b.length()] / (double)longer;
	}

	/**
	 * The body of an e-mail without its salutation line and its closing
	 * block: a salutation, a greeting and a signature are never a spelling
	 * finding.
	 * <ul>
	 * <li>The salutation line is the first line that is not blank, if it has
	 * at most {@link #EMAIL_FRAME_LINE_MAX_WORDS} words. A longer first line
	 * is text: an e-mail can start without a salutation, or as one block.</li>
	 * <li>The closing block is the run of lines at the end with at most
	 * {@link #EMAIL_FRAME_LINE_MAX_WORDS} words each, at most
	 * {@link #EMAIL_CLOSING_MAX_LINES} lines, up to the first blank line or
	 * longer line before it.</li>
	 * </ul>
	 *
	 * @param body The body of the e-mail
	 * @return The lines of the body without these lines, joined with a line
	 *         break, never <code>null</code>
	 */
	static String checkedBody(String body) {
		return checkedBody(body, null);
	}

	/**
	 * The body of {@link #checkedBody(String)}. In addition, a first line
	 * with more than {@link #EMAIL_FRAME_LINE_MAX_WORDS} words loses its
	 * salutation: the words up to the last word of its first
	 * {@link #EMAIL_FRAME_LINE_MAX_WORDS} words that is a part of the name of
	 * the Simulated person, case insensitive. Thus "Hallo Nicola, wie schon
	 * besprochen ..." is checked from "wie" on.
	 *
	 * @param body The body of the e-mail
	 * @param personName The name of the Simulated person, <code>null</code>
	 *        for no salutation in a longer first line
	 * @return The lines of the body without the salutation and the closing
	 *         block, joined with a line break, never <code>null</code>
	 */
	static String checkedBody(String body, String personName) {
		if (body == null) {
			return "";
		}
		List<String> lines = new ArrayList<>(Arrays.asList(LINE_BREAK.split(body, -1)));
		int first = 0;
		while (first < lines.size() && lines.get(first).isBlank()) {
			first++;
		}
		int last = lines.size() - 1;
		while (last >= first && lines.get(last).isBlank()) {
			last--;
		}
		if (first > last) {
			return "";
		}

		int closingStart = last + 1;
		while (closingStart - 1 > first && last - (closingStart - 1) < EMAIL_CLOSING_MAX_LINES) {
			String line = lines.get(closingStart - 1);
			if (line.isBlank() || QuoteVerifier.wordCount(line) > EMAIL_FRAME_LINE_MAX_WORDS) {
				break;
			}
			closingStart--;
		}
		int textStart = QuoteVerifier.wordCount(lines.get(first)) <= EMAIL_FRAME_LINE_MAX_WORDS ? first + 1 : first;
		if (textStart >= closingStart) {
			return "";
		}
		if (textStart == first) {
			lines.set(first, withoutSalutation(lines.get(first), personName));
		}
		return String.join("\n", lines.subList(textStart, closingStart));
	}

	/**
	 * @param line The first line of an e-mail body
	 * @param personName The name of the Simulated person, can be <code>null</code>
	 * @return The line after the last word of its first
	 *         {@link #EMAIL_FRAME_LINE_MAX_WORDS} words that is a part of the
	 *         name, else the line unchanged
	 */
	private static String withoutSalutation(String line, String personName) {
		if (personName == null || personName.isBlank()) {
			return line;
		}
		Set<String> nameParts = new HashSet<>();
		for (String part : WHITESPACE.split(personName.strip())) {
			String namePart = QuoteVerifier.stripNonWordCharacters(part).toLowerCase(Locale.ROOT);
			if (!namePart.isEmpty()) {
				nameParts.add(namePart);
			}
		}
		int salutationEnd = -1;
		Matcher m = WORD.matcher(line);
		for (int count = 0; count < EMAIL_FRAME_LINE_MAX_WORDS && m.find(); count++) {
			if (nameParts.contains(QuoteVerifier.stripNonWordCharacters(m.group()).toLowerCase(Locale.ROOT))) {
				salutationEnd = m.end();
			}
		}
		return salutationEnd < 0 ? line : line.substring(salutationEnd).stripLeading();
	}

	/**
	 * Reads the reply of the separate spelling check of the Learner texts:
	 * <code>{"findings": [{"wrong": "...", "correct": "..."}]}</code>. The
	 * findings are not verified yet. Nothing of the model text is logged: it
	 * holds words of the Learner.
	 *
	 * @param modelText The raw text of the model
	 * @return The findings, at most {@link #MAX_FINDINGS}, empty if the text
	 *         has no JSON object with the array <code>findings</code>. Never
	 *         throws.
	 */
	public static Optional<List<SpellingFinding>> parseSpellingCheck(String modelText) {
		try {
			Optional<String> json = AiReplyCleaner.extractJsonObject(modelText);
			if (json.isEmpty()) {
				return Optional.empty();
			}
			JsonNode root = MAPPER.readTree(json.get());
			JsonNode findingsNode = root == null || !root.isObject() ? null : root.get("findings");
			if (findingsNode == null || !findingsNode.isArray()) {
				return Optional.empty();
			}
			return Optional.of(findings(findingsNode));
		} catch (Exception e) {
			return Optional.empty();
		}
	}

	/**
	 * @return The text with each whitespace run as one space, without quote
	 *         marks and whitespace at the start and at the end
	 */
	private static String findingText(String text) {
		if (text == null) {
			return "";
		}
		return QuoteVerifier.stripQuoteMarks(WHITESPACE.matcher(text).replaceAll(" "));
	}

	private static boolean hasLetterOrDigit(String text) {
		return text.codePoints().anyMatch(Character::isLetterOrDigit);
	}

	/**
	 * The texts of one LEARNER turn for the check of a finding, see
	 * {@link #exactText(String)}.
	 *
	 * @param number The number of the turn
	 * @param body The text, for an e-mail without salutation and closing block
	 * @param subject The subject of an e-mail, <code>null</code> for a chat turn
	 */
	private record CheckedText(int number, String body, String subject) {

		/**
		 * @return The body, and the subject of an e-mail, in this order
		 */
		List<String> parts() {
			return subject == null ? List.of(body) : List.of(body, subject);
		}
	}

	/**
	 * The Learner text for the check of a finding: the case stays, see
	 * {@link #verifyFindings(List, List)}.
	 */
	private static String exactText(String text) {
		if (text == null) {
			return "";
		}
		String exact = AiReplyCleaner.noDashes(AiReplyCleaner.swissSpelling(text)).replace(TYPOGRAPHIC_APOSTROPHE, '\'');
		return WHITESPACE.matcher(exact).replaceAll(" ").trim();
	}

	/**
	 * @return true if the text contains the part, and the part starts and
	 *         ends at a word boundary: a letter or digit at the start of the
	 *         part has no letter or digit before it, a letter or digit at its
	 *         end has none after it. Thus "das" is not found in "dass".
	 */
	static boolean containsWord(String text, String part) {
		return !wordMatches(text, part).isEmpty();
	}

	/**
	 * @return The start of each place where the text contains the part at
	 *         word boundaries, see {@link #containsWord(String, String)}
	 */
	private static List<Integer> wordMatches(String text, String part) {
		List<Integer> matches = new ArrayList<>(1);
		if (part.isEmpty()) {
			return matches;
		}
		boolean wordStart = Character.isLetterOrDigit(part.codePointAt(0));
		boolean wordEnd = Character.isLetterOrDigit(part.codePointBefore(part.length()));
		for (int index = text.indexOf(part); index >= 0; index = text.indexOf(part, index + 1)) {
			int end = index + part.length();
			boolean startOk = !wordStart || index == 0 || !Character.isLetterOrDigit(text.codePointBefore(index));
			boolean endOk = !wordEnd || end == text.length() || !Character.isLetterOrDigit(text.codePointAt(end));
			if (startOk && endOk) {
				matches.add(Integer.valueOf(index));
			}
		}
		return matches;
	}

	/**
	 * The first criterion with an id wins. Entries that are not objects or
	 * have no id are ignored.
	 */
	private static Map<String, JsonNode> criterionNodesById(JsonNode criteriaNode) {
		Map<String, JsonNode> nodes = new HashMap<>();
		for (JsonNode node : criteriaNode) {
			if (node == null || !node.isObject()) {
				continue;
			}
			String id = criterionId(node);
			if (id != null) {
				nodes.putIfAbsent(normalizeId(id), node);
			}
		}
		return nodes;
	}

	/**
	 * @return The first text value of the keys {@link #CRITERION_ID_KEYS}
	 *         that is not blank, or <code>null</code>
	 */
	private static String criterionId(JsonNode node) {
		for (String key : CRITERION_ID_KEYS) {
			JsonNode idNode = node.get(key);
			if (idNode != null && idNode.isTextual() && StringHelper.containsNonWhitespace(idNode.textValue())) {
				return idNode.textValue();
			}
		}
		return null;
	}

	private static String normalizeId(String id) {
		return id == null ? "" : id.trim().toUpperCase(Locale.ROOT);
	}

	private static CriterionFeedback toFeedback(Criterion criterion, JsonNode node) {
		if (node == null) {
			return new CriterionFeedback(criterion.id(), criterion.name(), null, "", "", List.of(), "", "",
					criterion.spelling(), List.of(), false, criterion.reaction(), null);
		}

		JsonNode valueNode = node.get("value");
		if (valueNode == null || valueNode.isNull()) {
			valueNode = node.get("level");
		}
		Integer level = toLevel(valueNode, criterion);
		String levelText = level == null ? null : criterion.levelText(level.intValue());
		if (levelText == null) {
			levelText = "";
		}

		List<SpellingFinding> findings = criterion.spelling() ? findings(node.get("findings")) : List.of();
		Integer eventTurn = criterion.reaction() ? toInteger(node.get("eventTurn")) : null;
		return new CriterionFeedback(criterion.id(), criterion.name(), level, levelText,
				text(node, "assessment"), quotes(node), text(node, "suggestion"), text(node, "betterWording"),
				criterion.spelling(), findings, false, criterion.reaction(), eventTurn);
	}

	/**
	 * @return The first {@link #MAX_QUOTES} quotes with a text of the array
	 *         <code>quotes</code>: objects with <code>quote</code> and
	 *         <code>turn</code>, or texts. If there is none, the quote of the
	 *         fields <code>quote</code> and <code>turn</code> of the criterion
	 *         object. None of them is verified.
	 */
	private static List<Quote> quotes(JsonNode node) {
		List<Quote> quotes = new ArrayList<>(MAX_QUOTES);
		JsonNode quotesNode = node.get("quotes");
		if (quotesNode != null && quotesNode.isArray()) {
			for (JsonNode element : quotesNode) {
				if (quotes.size() >= MAX_QUOTES) {
					break;
				}
				Quote quote = null;
				if (element != null && element.isObject()) {
					quote = new Quote(text(element, "quote"), toInteger(element.get("turn")), false);
				} else if (element != null && element.isTextual()) {
					quote = new Quote(valueText(element), null, false);
				}
				if (quote != null && !quote.text().isEmpty()) {
					quotes.add(quote);
				}
			}
		}
		if (quotes.isEmpty()) {
			String quote = text(node, "quote");
			if (!quote.isEmpty()) {
				quotes.add(new Quote(quote, toInteger(node.get("turn")), false));
			}
		}
		return quotes;
	}

	/**
	 * @return The objects of the array with the texts <code>wrong</code> and
	 *         <code>correct</code>, at most {@link #MAX_FINDINGS}, not checked
	 */
	private static List<SpellingFinding> findings(JsonNode findingsNode) {
		List<SpellingFinding> findings = new ArrayList<>();
		if (findingsNode != null && findingsNode.isArray()) {
			for (JsonNode element : findingsNode) {
				if (findings.size() >= MAX_FINDINGS) {
					break;
				}
				if (element != null && element.isObject()) {
					findings.add(new SpellingFinding(text(element, "wrong"), text(element, "correct"), null));
				}
			}
		}
		return findings;
	}

	/**
	 * @return The level of the value of the scale of the criterion, from a
	 *         number or from a text with a number, else <code>null</code>
	 */
	private static Integer toLevel(JsonNode node, Criterion criterion) {
		Double value = null;
		if (node != null && node.isTextual()) {
			String text = node.textValue().trim();
			value = VALUE_TEXT.matcher(text).matches() ? Double.valueOf(text) : null;
		} else if (node != null && node.isNumber()) {
			value = Double.valueOf(node.doubleValue());
		}
		return value == null ? null : criterion.scaleOrDefault().levelOf(value.doubleValue());
	}

	/**
	 * @return The number as integer, <code>null</code> if the node is missing,
	 *         not a number or not a whole number
	 */
	private static Integer toInteger(JsonNode node) {
		if (node == null || !node.isNumber()) {
			return null;
		}
		if (node.isIntegralNumber()) {
			return node.canConvertToInt() ? Integer.valueOf(node.intValue()) : null;
		}
		double value = node.doubleValue();
		if (value == Math.rint(value) && value >= Integer.MIN_VALUE && value <= Integer.MAX_VALUE) {
			return Integer.valueOf((int)value);
		}
		return null;
	}

	/**
	 * A text value, or the text values of an array joined with a space. The
	 * JSON text may contain an escaped sharp s or dash that only appears after
	 * the parsing, thus the Swiss spelling and the dash removal apply again on
	 * each value.
	 */
	private static String text(JsonNode root, String field) {
		JsonNode node = root.get(field);
		if (node == null || node.isNull()) {
			return "";
		}
		if (node.isArray()) {
			List<String> parts = new ArrayList<>();
			for (JsonNode element : node) {
				String part = valueText(element);
				if (!part.isEmpty()) {
					parts.add(part);
				}
			}
			return String.join(" ", parts);
		}
		return valueText(node);
	}

	/**
	 * @return The text of a block of the debriefing, <code>""</code> if the
	 *         scenario does not write it
	 */
	private static String block(JsonNode root, String field, boolean written) {
		return written ? truncate(text(root, field), BLOCK_MAX_LENGTH) : "";
	}

	/**
	 * @return The text, cut on a word boundary with an ellipsis if it is
	 *         longer than <code>max</code> characters
	 */
	static String truncate(String text, int max) {
		if (text == null || text.length() <= max) {
			return text;
		}
		String cut = text.substring(0, max - ELLIPSIS.length() + 1);
		int boundary = -1;
		for (int i = cut.length() - 1; i >= max / 2; i--) {
			if (Character.isWhitespace(cut.charAt(i))) {
				boundary = i;
				break;
			}
		}
		String kept = boundary < 0 ? cut.substring(0, max - ELLIPSIS.length()) : cut.substring(0, boundary);
		return kept.stripTrailing() + ELLIPSIS;
	}

	private static String valueText(JsonNode node) {
		if (node == null || node.isNull() || !node.isValueNode()) {
			return "";
		}
		return MarkupFilter.removeMarkup(AiReplyCleaner.noDashes(AiReplyCleaner.swissSpelling(node.asText()))).trim();
	}

	/**
	 * @see ModelTextLog#toLogText(String)
	 */
	static String toLogText(String text) {
		return ModelTextLog.toLogText(text);
	}

	/**
	 * @see ModelTextLog#logParseFailure(Logger, String, String, Exception)
	 */
	static void logParseFailure(Logger logger, String reason, String modelText, Exception e) {
		ModelTextLog.logParseFailure(logger, reason, modelText, e);
	}
}
