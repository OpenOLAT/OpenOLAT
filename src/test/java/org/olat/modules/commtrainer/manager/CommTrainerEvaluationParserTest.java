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

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import org.junit.Test;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation.CriterionFeedback;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation.Quote;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation.SpellingFinding;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Debriefing;
import org.olat.modules.commtrainer.model.CommTrainerSpeaker;
import org.olat.modules.commtrainer.model.CommTrainerTurn;
import org.olat.modules.commtrainer.model.RubricScale;

/**
 *
 * Initial date: 2026-11-19<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerEvaluationParserTest {

	/** The guillemets U+00AB and U+00BB and the u umlaut U+00FC, as numbers to keep the source ASCII */
	private static final String OPEN_GUILLEMET = String.valueOf((char)0x00AB);
	private static final String CLOSE_GUILLEMET = String.valueOf((char)0x00BB);
	private static final String UE = String.valueOf((char)0x00FC);

	private final CommTrainerScenario scenario = CommTrainerTestScenarios.activeListening();

	@Test
	public void parse_validJson_mapsCriteriaInScenarioOrder() {
		String json = "{\"summary\":\"Gutes Gespr\u00E4ch.\",\"criteria\":["
				+ criterion("K3", "1", "Gef\u00FChl fehlt.", "Ich verstehe", "2")
				+ "," + criterion("K1", "2", "Sie gehen auf die Situation ein.", "Das ist \u00E4rgerlich", "4")
				+ "," + criterion("K2", "0", "a", "q", "1")
				+ "," + criterion("K6", "3", "a", "q", "1")
				+ "," + criterion("K5", "2", "a", "q", "1")
				+ "," + criterion("K4", "1", "a", "q", "1")
				+ "],\"nextTask\":\"\u00DCben Sie offene Fragen.\",\"simulatedPersonView\":\"Ich f\u00FChlte mich verstanden.\"}";

		CommTrainerEvaluation e = CommTrainerEvaluationParser.parse(json, scenario).orElseThrow();

		assertThat(e.summary()).isEqualTo("Gutes Gespr\u00E4ch.");
		assertThat(e.nextTask()).isEqualTo("\u00DCben Sie offene Fragen.");
		assertThat(e.simulatedPersonView()).isEqualTo("Ich f\u00FChlte mich verstanden.");
		assertThat(e.criteria()).extracting(CriterionFeedback::criterionId)
			.containsExactly("K1", "K2", "K3", "K4", "K5", "K6");

		CriterionFeedback k1 = e.criteria().get(0);
		CommTrainerScenario.Criterion scenarioK1 = scenario.criteria().get(0);
		assertThat(k1.criterionName()).isEqualTo(scenarioK1.name());
		assertThat(k1.level()).isEqualTo(2);
		assertThat(k1.levelText()).isEqualTo(scenarioK1.levels().get(2));
		assertThat(k1.assessment()).isEqualTo("Sie gehen auf die Situation ein.");
		assertThat(k1.quote()).isEqualTo("Das ist \u00E4rgerlich");
		assertThat(k1.turn()).isEqualTo(4);
		assertThat(k1.suggestion()).isEqualTo("Vorschlag K1");
		assertThat(k1.betterWording()).isEqualTo("Formulierung K1");
		assertThat(k1.quoteVerified()).isFalse();
		assertThat(e.criteria().get(2).level()).isEqualTo(1);
		assertThat(e.criteria().get(5).level()).isEqualTo(3);
	}

	@Test
	public void parse_missingCriterion_addedAsNotObservable() {
		String jsonWithOnlyK2 = "{\"summary\":\"s\",\"criteria\":[" + criterion("K2", "2", "a", "q", "1") + "]}";

		CommTrainerEvaluation e = CommTrainerEvaluationParser.parse(jsonWithOnlyK2, scenario).orElseThrow();

		assertThat(e.criteria()).extracting(CriterionFeedback::criterionId).containsExactly("K1", "K2", "K3", "K4", "K5", "K6");
		CriterionFeedback k1 = e.criteria().get(0);
		assertThat(k1.level()).isNull();
		assertThat(k1.criterionName()).isEqualTo(scenario.criteria().get(0).name());
		assertThat(k1.levelText()).isEmpty();
		assertThat(k1.assessment()).isEmpty();
		assertThat(k1.quote()).isEmpty();
		assertThat(k1.turn()).isNull();
		assertThat(k1.suggestion()).isEmpty();
		assertThat(k1.betterWording()).isEmpty();
		assertThat(k1.quoteVerified()).isFalse();
		assertThat(e.criteria().get(1).level()).isEqualTo(2);
		assertThat(e.nextTask()).isEmpty();
		assertThat(e.simulatedPersonView()).isEmpty();
	}

	@Test
	public void parse_unknownCriterionId_dropped() {
		String json = "{\"criteria\":[" + criterion("K9", "2", "unbekannt", "q", "1")
				+ "," + criterion("K1", "1", "bekannt", "q", "1") + "]}";

		CommTrainerEvaluation e = CommTrainerEvaluationParser.parse(json, scenario).orElseThrow();

		assertThat(e.criteria()).hasSize(6);
		assertThat(e.criteria()).extracting(CriterionFeedback::criterionId).doesNotContain("K9");
		assertThat(e.criteria()).extracting(CriterionFeedback::assessment).doesNotContain("unbekannt");
		assertThat(e.criteria().get(0).assessment()).isEqualTo("bekannt");
	}

	@Test
	public void parse_levelOutOfRangeOrNull_isNotObservable() {
		String json = "{\"criteria\":["
				+ criterion("K1", "4", "a", "q", "1")
				+ "," + criterion("K2", "-1", "a", "q", "1")
				+ "," + criterion("K3", "null", "a", "q", "1")
				+ "," + criterion("K4", "\"zwei\"", "a", "q", "1")
				+ "," + criterion("K5", "0", "a", "q", "1")
				+ "]}";

		CommTrainerEvaluation e = CommTrainerEvaluationParser.parse(json, scenario).orElseThrow();

		assertThat(e.criteria().get(0).level()).isNull();
		assertThat(e.criteria().get(0).levelText()).isEmpty();
		assertThat(e.criteria().get(1).level()).isNull();
		assertThat(e.criteria().get(2).level()).isNull();
		assertThat(e.criteria().get(3).level()).isNull();
		assertThat(e.criteria().get(4).level()).isEqualTo(0);
		assertThat(e.criteria().get(4).levelText()).isEqualTo(scenario.criteria().get(4).levels().get(0));
	}

	@Test
	public void parse_malformedJson_returnsEmpty() {
		assertThat(CommTrainerEvaluationParser.parse("{\"summary\": \"s\", \"criteria\": [", scenario)).isEmpty();
		assertThat(CommTrainerEvaluationParser.parse("{\"summary\": s, \"criteria\": []}", scenario)).isEmpty();
		assertThat(CommTrainerEvaluationParser.parse("Keine Bewertung", scenario)).isEmpty();
		assertThat(CommTrainerEvaluationParser.parse("", scenario)).isEmpty();
		assertThat(CommTrainerEvaluationParser.parse(null, scenario)).isEmpty();
	}

	@Test
	public void parse_noCriteriaArray_returnsEmpty() {
		assertThat(CommTrainerEvaluationParser.parse("{\"summary\":\"s\",\"nextTask\":\"n\"}", scenario)).isEmpty();
		assertThat(CommTrainerEvaluationParser.parse("{\"summary\":\"s\",\"criteria\":\"K1\"}", scenario)).isEmpty();
		assertThat(CommTrainerEvaluationParser.parse("{\"summary\":\"s\",\"criteria\":null}", scenario)).isEmpty();
	}

	@Test
	public void parse_noMatchingCriterion_returnsEmpty() {
		assertThat(CommTrainerEvaluationParser.parse("{\"summary\":\"s\",\"criteria\":[]}", scenario)).isEmpty();
		assertThat(CommTrainerEvaluationParser.parse("{\"summary\":\"s\",\"criteria\":[{\"id\":1,\"level\":2}]}", scenario)).isEmpty();
		assertThat(CommTrainerEvaluationParser.parse("{\"summary\":\"s\",\"criteria\":[" + criterion("K9", "2", "a", "q", "1") + "]}", scenario)).isEmpty();
	}

	@Test
	public void parse_criterionIdOrCriterionKey_matched() {
		String json = "{\"criteria\":[{\"criterionId\":\"K1\",\"level\":2,\"assessment\":\"eins\"},"
				+ "{\"criterion\":\"K2\",\"level\":1,\"assessment\":\"zwei\"}]}";

		CommTrainerEvaluation e = CommTrainerEvaluationParser.parse(json, scenario).orElseThrow();

		assertThat(e.criteria().get(0).level()).isEqualTo(2);
		assertThat(e.criteria().get(0).assessment()).isEqualTo("eins");
		assertThat(e.criteria().get(1).level()).isEqualTo(1);
		assertThat(e.criteria().get(1).assessment()).isEqualTo("zwei");
	}

	@Test
	public void parse_lowerCaseId_matched() {
		String json = "{\"criteria\":[" + criterion(" k1 ", "2", "klein", "q", "1") + "]}";

		CommTrainerEvaluation e = CommTrainerEvaluationParser.parse(json, scenario).orElseThrow();

		assertThat(e.criteria().get(0).criterionId()).isEqualTo("K1");
		assertThat(e.criteria().get(0).level()).isEqualTo(2);
		assertThat(e.criteria().get(0).assessment()).isEqualTo("klein");
	}

	@Test
	public void parse_duplicateId_firstWins() {
		String json = "{\"criteria\":[" + criterion("K1", "1", "erster", "q", "1")
				+ "," + criterion("K1", "3", "zweiter", "q", "1") + "]}";

		CommTrainerEvaluation e = CommTrainerEvaluationParser.parse(json, scenario).orElseThrow();

		assertThat(e.criteria()).hasSize(6);
		assertThat(e.criteria().get(0).level()).isEqualTo(1);
		assertThat(e.criteria().get(0).assessment()).isEqualTo("erster");
	}

	@Test
	public void parse_valueAsTextOrNumber_accepted() {
		String json = "{\"criteria\":["
				+ criterion("K1", "\"2\"", "a", "q", "1")
				+ "," + criterion("K2", "\" 3 \"", "a", "q", "1")
				+ "," + criterion("K3", "\"4\"", "a", "q", "1")
				+ "," + criterion("K4", "2.0", "a", "q", "1")
				+ "," + criterion("K5", "2.5", "a", "q", "1")
				+ "," + criterion("K6", "\"2.0\"", "a", "q", "1")
				+ "]}";

		CommTrainerEvaluation e = CommTrainerEvaluationParser.parse(json, scenario).orElseThrow();

		assertThat(e.criteria().get(0).level()).isEqualTo(2);
		assertThat(e.criteria().get(0).levelText()).isEqualTo(scenario.criteria().get(0).levels().get(2));
		assertThat(e.criteria().get(1).level()).isEqualTo(3);
		assertThat(e.criteria().get(2).level()).isNull();
		assertThat(e.criteria().get(3).level()).isEqualTo(2);
		// 2.5 is no value of the scale, a value as text is read as the number
		assertThat(e.criteria().get(4).level()).isNull();
		assertThat(e.criteria().get(5).level()).isEqualTo(2);
	}

	@Test
	public void parse_textFieldAsArray_joinedWithSpace() {
		String json = "{\"summary\":[\"Erster Satz.\",\"Zweiter Satz.\"],\"criteria\":[{\"id\":\"K1\",\"level\":2,"
				+ "\"assessment\":[\" Gut. \",\"Sehr gro\u00DF.\"],\"suggestion\":[]}]}";

		CommTrainerEvaluation e = CommTrainerEvaluationParser.parse(json, scenario).orElseThrow();

		assertThat(e.summary()).isEqualTo("Erster Satz. Zweiter Satz.");
		assertThat(e.criteria().get(0).assessment()).isEqualTo("Gut. Sehr gross.");
		assertThat(e.criteria().get(0).suggestion()).isEmpty();
	}

	@Test
	public void toLogText_lengthOnly() {
		String text = "<think>Die Lernperson schrieb: geheim</think>\r\n{\"summary\":\r\n\"s\"}\nEnde";

		String logText = CommTrainerEvaluationParser.toLogText(text);

		assertThat(logText).doesNotContain("geheim").doesNotContain("summary").doesNotContain("Ende");
		assertThat(logText).contains(String.valueOf(text.length()));
		assertThat(CommTrainerEvaluationParser.toLogText(null)).isNotNull();
	}

	@Test
	public void evaluation_criteriaCopiedAndNeverNull() {
		assertThat(new CommTrainerEvaluation(null, null, null, null).criteria()).isEmpty();
		assertThat(new CommTrainerEvaluation(null, null, null, null).summary()).isEmpty();
		assertThat(new CommTrainerEvaluation(null, null, null, null).nextTask()).isEmpty();
		assertThat(new CommTrainerEvaluation(null, null, null, null).simulatedPersonView()).isEmpty();

		List<CriterionFeedback> criteria = new ArrayList<>();
		CommTrainerEvaluation e = new CommTrainerEvaluation("", criteria, "", "");
		criteria.add(new CriterionFeedback("K1", "n", null, "", "", "", null, "", "", false));
		assertThat(e.criteria()).isEmpty();
	}

	@Test
	public void parse_withThinkBlockAndFences_parses() {
		String text = "<think>Ich pr\u00FCfe {K1} und {K2}.</think>\nHier ist die Auswertung:\n```json\n"
				+ "{\"summary\":\"s\",\"criteria\":[" + criterion("K1", "3", "a", "q", "1") + "]}\n```\nEnde.";

		CommTrainerEvaluation e = CommTrainerEvaluationParser.parse(text, scenario).orElseThrow();

		assertThat(e.criteria().get(0).level()).isEqualTo(3);
	}

	@Test
	public void parse_sharpSInTexts_isReplaced() {
		String json = "{\"summary\":\"Gro\u00DFe Wirkung.\",\"criteria\":[{\"id\":\"K1\",\"level\":1,"
				+ "\"assessment\":\"Sie hei\u00DFen das gut.\",\"quote\":\"gro\u00DFes Problem\",\"turn\":1,"
				+ "\"suggestion\":\"Sto\u00DFen Sie nach.\",\"betterWording\":\"Das hei\\u00DFt f\u00FCr Sie ...\"}],"
				+ "\"nextTask\":\"Ma\u00DFvoll.\",\"simulatedPersonView\":\"Bla\u00DF.\"}";

		CommTrainerEvaluation e = CommTrainerEvaluationParser.parse(json, scenario).orElseThrow();

		assertThat(e.summary()).isEqualTo("Grosse Wirkung.");
		assertThat(e.nextTask()).isEqualTo("Massvoll.");
		assertThat(e.simulatedPersonView()).isEqualTo("Blass.");
		CriterionFeedback k1 = e.criteria().get(0);
		assertThat(k1.assessment()).isEqualTo("Sie heissen das gut.");
		assertThat(k1.quote()).isEqualTo("grosses Problem");
		assertThat(k1.suggestion()).isEqualTo("Stossen Sie nach.");
		assertThat(k1.betterWording()).isEqualTo("Das heisst f\u00FCr Sie ...");
	}

	@Test
	public void verifyQuotes_quoteInGivenTurn_verified() {
		CommTrainerEvaluation e = evaluationWithK1Quote("dass Sie sich \u00FCbergangen f\u00FChlen", 2);

		CommTrainerEvaluation verified = CommTrainerEvaluationParser.verifyQuotes(e, conversation());

		assertThat(verified).isNotSameAs(e);
		assertThat(verified.criteria().get(0).quoteVerified()).isTrue();
		assertThat(verified.criteria().get(0).turn()).isEqualTo(2);
		assertThat(e.criteria().get(0).quoteVerified()).isFalse();
	}

	@Test
	public void verifyQuotes_quoteInOtherLearnerTurn_turnCorrected() {
		// the quote is in Learner turn 4, the model says turn 2
		CommTrainerEvaluation e = evaluationWithK1Quote("Was ist Ihnen dabei am wichtigsten?", 2);

		CommTrainerEvaluation verified = CommTrainerEvaluationParser.verifyQuotes(e, conversation());

		assertThat(verified.criteria().get(0).turn()).isEqualTo(4);
		assertThat(verified.criteria().get(0).quoteVerified()).isTrue();
	}

	@Test
	public void verifyQuotes_quoteOnlyInSimulatedPersonTurn_notVerified() {
		CommTrainerEvaluation e = evaluationWithK1Quote("Das ist doch eine Frechheit", 1);

		CommTrainerEvaluation verified = CommTrainerEvaluationParser.verifyQuotes(e, conversation());

		assertThat(verified.criteria().get(0).quoteVerified()).isFalse();
		assertThat(verified.criteria().get(0).turn()).isNull();
	}

	@Test
	public void verifyQuotes_quoteOnlyInFacilitatorTurn_notVerified() {
		CommTrainerEvaluation e = evaluationWithK1Quote("Stellen Sie eine offene Frage", 3);

		CommTrainerEvaluation verified = CommTrainerEvaluationParser.verifyQuotes(e, conversation());

		assertThat(verified.criteria().get(0).quoteVerified()).isFalse();
		assertThat(verified.criteria().get(0).turn()).isNull();
	}

	@Test
	public void verifyQuotes_quoteNotFound_turnIsNull() {
		CommTrainerEvaluation e = evaluationWithK1Quote("Das hat niemand gesagt", 4);

		CommTrainerEvaluation verified = CommTrainerEvaluationParser.verifyQuotes(e, conversation());

		assertThat(verified.criteria().get(0).quoteVerified()).isFalse();
		assertThat(verified.criteria().get(0).turn()).isNull();
	}

	@Test
	public void verifyQuotes_turnNull_foundByFallback() {
		CommTrainerEvaluation e = evaluationWithK1Quote("am wichtigsten", null);

		CommTrainerEvaluation verified = CommTrainerEvaluationParser.verifyQuotes(e, conversation());

		assertThat(verified.criteria().get(0).quoteVerified()).isTrue();
		assertThat(verified.criteria().get(0).turn()).isEqualTo(4);
	}

	@Test
	public void verifyQuotes_otherQuoteMarks_stripped() {
		String[] quotes = {
				"\u201CWas ist Ihnen dabei am wichtigsten?\u201D",
				"\u2018Was ist Ihnen dabei am wichtigsten?\u2019",
				"\u201AWas ist Ihnen dabei am wichtigsten?\u2018",
				"\u2039Was ist Ihnen dabei am wichtigsten?\u203A",
				"'Was ist Ihnen dabei am wichtigsten?'"
		};
		for (String quote : quotes) {
			CommTrainerEvaluation verified = CommTrainerEvaluationParser.verifyQuotes(evaluationWithK1Quote(quote, 4), conversation());
			assertThat(verified.criteria().get(0).quoteVerified()).as(quote).isTrue();
		}
	}

	@Test
	public void verifyQuotes_apostropheVariants_match() {
		// Learner typed a straight apostrophe, the model quotes U+2019, and the reverse
		CommTrainerEvaluation typographic = evaluationWithK1Quote("Wie geht\u2019s Ihnen jetzt damit", 2);
		CommTrainerEvaluation straight = evaluationWithK1Quote("Sie haben's nicht leicht", 2);

		CommTrainerEvaluation verifiedTypographic = CommTrainerEvaluationParser.verifyQuotes(typographic, conversation());
		CommTrainerEvaluation verifiedStraight = CommTrainerEvaluationParser.verifyQuotes(straight, conversation());

		assertThat(verifiedTypographic.criteria().get(0).quoteVerified()).isTrue();
		assertThat(verifiedTypographic.criteria().get(0).turn()).isEqualTo(8);
		assertThat(verifiedStraight.criteria().get(0).quoteVerified()).isTrue();
		assertThat(verifiedStraight.criteria().get(0).turn()).isEqualTo(10);
	}

	@Test
	public void verifyQuotes_leadingOrTrailingEllipsis_stripped() {
		String[] quotes = {
				"...Ihnen dabei am wichtigsten",
				"Was ist Ihnen dabei...",
				"\u2026 Ihnen dabei \u2026",
				"\u201E...Was ist Ihnen dabei\u2026\u201C"
		};
		for (String quote : quotes) {
			CommTrainerEvaluation verified = CommTrainerEvaluationParser.verifyQuotes(evaluationWithK1Quote(quote, 4), conversation());
			assertThat(verified.criteria().get(0).quoteVerified()).as(quote).isTrue();
		}
		// no logic for an ellipsis inside the quote
		CommTrainerEvaluation inner = evaluationWithK1Quote("Was ist ... wichtigsten", 4);
		assertThat(CommTrainerEvaluationParser.verifyQuotes(inner, conversation()).criteria().get(0).quoteVerified()).isFalse();
	}

	@Test
	public void verifyQuotes_ignoresCaseWhitespaceGuillemetsAndSharpS() {
		CommTrainerEvaluation guillemets = evaluationWithK1Quote("\u00AB das ist  ein GROSSES\n Problem f\u00FCr Sie \u00BB", 6);
		CommTrainerEvaluation germanQuotes = evaluationWithK1Quote("\u201EDas ist ein grosses Problem\u201C", 6);
		CommTrainerEvaluation straightQuotes = evaluationWithK1Quote("\"das ist ein gro\u00DFes problem\"", 6);

		assertThat(CommTrainerEvaluationParser.verifyQuotes(guillemets, conversation()).criteria().get(0).quoteVerified()).isTrue();
		assertThat(CommTrainerEvaluationParser.verifyQuotes(germanQuotes, conversation()).criteria().get(0).quoteVerified()).isTrue();
		assertThat(CommTrainerEvaluationParser.verifyQuotes(straightQuotes, conversation()).criteria().get(0).quoteVerified()).isTrue();
	}

	@Test
	public void verifyQuotes_blankQuote_notVerified() {
		CommTrainerEvaluation blank = evaluationWithK1Quote("  ", 2);
		CommTrainerEvaluation onlyQuoteMarks = evaluationWithK1Quote("\u00AB\u00BB", 2);

		assertThat(CommTrainerEvaluationParser.verifyQuotes(blank, conversation()).criteria().get(0).quoteVerified()).isFalse();
		assertThat(CommTrainerEvaluationParser.verifyQuotes(onlyQuoteMarks, conversation()).criteria().get(0).quoteVerified()).isFalse();
		// the not observable criteria have an empty quote
		assertThat(CommTrainerEvaluationParser.verifyQuotes(blank, conversation()).criteria())
			.extracting(CriterionFeedback::quoteVerified).containsOnly(false);
	}

	@Test
	public void verifyQuotes_email_quoteOverALineBreakOfTheBody_verified() {
		CommTrainerEvaluation e = evaluationWithK1Quote("Zahlung kam zu spaet. Die Mahnung", 2);
		CommTrainerEvaluation verified = CommTrainerEvaluationParser.verifyQuotes(e, emailConversation());
		assertThat(verified.criteria().get(0).quoteVerified()).isTrue();
		assertThat(verified.criteria().get(0).turn()).isEqualTo(2);
		// over a paragraph break, with the line break in the quote
		CommTrainerEvaluation withBreak = evaluationWithK1Quote("Guten Tag Frau Muster\n\nIhre Zahlung", 2);
		assertThat(CommTrainerEvaluationParser.verifyQuotes(withBreak, emailConversation()).criteria().get(0).quoteVerified()).isTrue();
	}

	@Test
	public void verifyQuotes_email_quoteFromTheSubject_verified() {
		CommTrainerEvaluation e = evaluationWithK1Quote("Re: Mahnnung", 4);
		CommTrainerEvaluation verified = CommTrainerEvaluationParser.verifyQuotes(e, emailConversation());
		assertThat(verified.criteria().get(0).quoteVerified()).isTrue();
		assertThat(verified.criteria().get(0).turn()).isEqualTo(2);
		// with the label of the transcript
		CommTrainerEvaluation withLabel = evaluationWithK1Quote("\"Betreff: Re: Mahnnung\"", 2);
		assertThat(CommTrainerEvaluationParser.verifyQuotes(withLabel, emailConversation()).criteria().get(0).turn()).isEqualTo(2);
		// the subject of the Simulated person is not a quote of the Learner
		CommTrainerEvaluation personSubject = evaluationWithK1Quote("Ihre Mahnung vom 3. November", 1);
		assertThat(CommTrainerEvaluationParser.verifyQuotes(personSubject, emailConversation()).criteria().get(0).quoteVerified()).isFalse();
	}

	@Test
	public void verifyQuotes_email_bodyLinePrefixOfTheTranscript_removed() {
		CommTrainerEvaluation e = evaluationWithK1Quote("- Rechnung vom 1. Oktober\n| - Zahlung am 3. November", 4);
		CommTrainerEvaluation verified = CommTrainerEvaluationParser.verifyQuotes(e, emailConversation());
		assertThat(verified.criteria().get(0).quoteVerified()).isTrue();
		assertThat(verified.criteria().get(0).turn()).isEqualTo(4);
	}

	/**
	 * A spelling finding must quote the error as the Learner wrote it: a
	 * corrected word is no quote.
	 */
	@Test
	public void verifyQuotes_email_correctedSpellingIsNoQuote() {
		CommTrainerEvaluation typo = evaluationWithK1Quote("Die Mahnung ist korekt", 2);
		assertThat(CommTrainerEvaluationParser.verifyQuotes(typo, emailConversation()).criteria().get(0).quoteVerified()).isTrue();
		CommTrainerEvaluation corrected = evaluationWithK1Quote("Die Mahnung ist korrekt", 2);
		assertThat(CommTrainerEvaluationParser.verifyQuotes(corrected, emailConversation()).criteria().get(0).quoteVerified()).isFalse();
	}

	@Test
	public void parse_quotesArray_atMostTwoQuotesWithText() {
		String json = "{\"criteria\":[{\"id\":\"K1\",\"level\":2,\"quotes\":["
				+ "{\"quote\":\"erstes\",\"turn\":2},\"zweites\",{\"quote\":\"  \",\"turn\":3},{\"quote\":\"drittes\",\"turn\":4}],"
				+ "\"quote\":\"altes Feld\",\"turn\":6}]}";

		CriterionFeedback k1 = CommTrainerEvaluationParser.parse(json, scenario).orElseThrow().criteria().get(0);

		assertThat(k1.quotes()).extracting(Quote::text).containsExactly("erstes", "zweites");
		assertThat(k1.quotes()).extracting(Quote::turn).containsExactly(2, null);
		assertThat(k1.quotes()).extracting(Quote::verified).containsOnly(false);
		assertThat(k1.quote()).isEqualTo("erstes");
		assertThat(k1.turn()).isEqualTo(2);
	}

	@Test
	public void parse_emptyQuotesArray_readsTheOldFields() {
		String json = "{\"criteria\":[{\"id\":\"K1\",\"level\":2,\"quotes\":[],\"quote\":\"altes Feld\",\"turn\":6},"
				+ "{\"id\":\"K2\",\"level\":null,\"quotes\":[]}]}";

		CommTrainerEvaluation e = CommTrainerEvaluationParser.parse(json, scenario).orElseThrow();

		assertThat(e.criteria().get(0).quotes()).containsExactly(new Quote("altes Feld", 6, false));
		assertThat(e.criteria().get(1).quotes()).isEmpty();
		assertThat(e.criteria().get(1).quote()).isEmpty();
		assertThat(e.criteria().get(1).turn()).isNull();
	}

	@Test
	public void verifyQuotes_twoQuotes_eachVerifiedOnItsOwn() {
		String passage = "dass Sie sich " + UE + "bergangen f" + UE + "hlen";
		CommTrainerEvaluation e = evaluationWithK1Quotes(new Quote(OPEN_GUILLEMET + passage + CLOSE_GUILLEMET, 2, false),
				new Quote("am wichtigsten", null, false));

		CriterionFeedback k1 = CommTrainerEvaluationParser.verifyQuotes(e, conversation()).criteria().get(0);

		assertThat(k1.quotes()).containsExactly(new Quote(passage, 2, true),
				new Quote("am wichtigsten", 4, true));

		CommTrainerEvaluation oneUnverified = evaluationWithK1Quotes(new Quote("Das hat niemand gesagt", 2, false),
				new Quote("Was ist Ihnen dabei am wichtigsten?", 4, false));
		CriterionFeedback mixed = CommTrainerEvaluationParser.verifyQuotes(oneUnverified, conversation()).criteria().get(0);
		assertThat(mixed.quotes()).containsExactly(new Quote("Das hat niemand gesagt", null, false),
				new Quote("Was ist Ihnen dabei am wichtigsten?", 4, true));
		assertThat(mixed.quoteVerified()).isFalse();
	}

	@Test
	public void verifyQuotes_samePassageTwice_secondDropped() {
		CommTrainerEvaluation e = evaluationWithK1Quotes(new Quote("am wichtigsten", 4, false),
				new Quote("\"AM wichtigsten\"", 4, false));

		CriterionFeedback k1 = CommTrainerEvaluationParser.verifyQuotes(e, conversation()).criteria().get(0);

		assertThat(k1.quotes()).containsExactly(new Quote("am wichtigsten", 4, true));
	}

	/**
	 * QA finding: quotes of 45 to 70 words. A verified quote keeps its whole
	 * sentences within the word limit.
	 */
	@Test
	public void verifyQuotes_longVerifiedQuote_cutToWholeSentences() {
		String first = "Unser Team nimmt jeden Vormittag rund 25 Anrufe an, die meisten sind Nachfragen zum Stand.";
		String second = "An zwei Vormittagen ohne Anrufe hat das Team 19 statt 11 Antraege abgeschlossen.";
		String third = "Davon profitiert auch der Kundendienst.";
		List<CommTrainerTurn> turns = List.of(new CommTrainerTurn(2, CommTrainerSpeaker.LEARNER,
				"Guten Tag\n\n" + first + "\n" + second + " " + third, null, "Re: Pilot"));
		CommTrainerEvaluation e = evaluationWithK1Quotes(new Quote(first + " " + second + " " + third, 2, false));

		CriterionFeedback k1 = CommTrainerEvaluationParser.verifyQuotes(e, turns).criteria().get(0);

		assertThat(k1.quoteVerified()).isTrue();
		assertThat(k1.quote()).isEqualTo(first);
	}

	@Test
	public void parse_findings_onlyForSpellingCriterion() {
		CommTrainerScenario email = fuenfSatz();
		String json = "{\"criteria\":[{\"id\":\"K1\",\"level\":2,\"findings\":[{\"wrong\":\"a\",\"correct\":\"b\"}]},"
				+ "{\"id\":\"K8\",\"level\":2,\"findings\":[{\"wrong\":\"Problehm\",\"correct\":\"Problem\"},\"kein Objekt\"]}]}";

		CommTrainerEvaluation e = CommTrainerEvaluationParser.parse(json, email).orElseThrow();

		CriterionFeedback k1 = e.criteria().get(0);
		CriterionFeedback k8 = e.criteria().get(7);
		assertThat(k1.spelling()).isFalse();
		assertThat(k1.findings()).isEmpty();
		assertThat(k8.criterionId()).isEqualTo("K8");
		assertThat(k8.spelling()).isTrue();
		assertThat(k8.findings()).containsExactly(new SpellingFinding("Problehm", "Problem", null));
		// a missing spelling criterion keeps its mark
		assertThat(CommTrainerEvaluationParser.parse("{\"criteria\":[{\"id\":\"K1\",\"level\":2}]}", email).orElseThrow()
				.criteria().get(7).spelling()).isTrue();
	}

	/**
	 * QA finding: K8 missed real errors and gave level 0 for "Hallo Nicola".
	 * Only the findings whose wrong form is in a Learner e-mail stay.
	 */
	@Test
	public void verifyQuotes_spellingFindings_onlyExactWrongFormsInLearnerEmails() {
		String findings = "[{\"wrong\":\"Problehm\",\"correct\":\"Problem\"},"
				+ "{\"wrong\":\"Hallo Nicola\",\"correct\":\"Hallo Nicola\"},"
				+ "{\"wrong\":\"problehm\",\"correct\":\"Problem\"},"
				+ "{\"wrong\":\"Fehlerwort\",\"correct\":\"Fehler\"},"
				+ "{\"wrong\":\"" + OPEN_GUILLEMET + "Ich denke   dass" + CLOSE_GUILLEMET + "\",\"correct\":\"Ich denke, dass\"},"
				+ "{\"wrong\":\"Pilt\",\"correct\":\"Pilot\"},"
				+ "{\"wrong\":\"Problehm\",\"correct\":\"Problem\"},"
				+ "{\"wrong\":\"Stras" + (char)0x00DF + "e\",\"correct\":\"Strasse\"},"
				+ "{\"wrong\":\"...\",\"correct\":\"x\"},"
				+ "{\"wrong\":\"Termin\",\"correct\":\"\"},"
				+ "{\"wrong\":\"Wochenede\",\"correct\":\"Wochenende\"}]";

		CriterionFeedback k8 = verifiedK8(2, findings);

		assertThat(k8.findings()).containsExactly(
				new SpellingFinding("Problehm", "Problem", 2),
				new SpellingFinding("Ich denke dass", "Ich denke, dass", 2),
				new SpellingFinding("Pilt", "Pilot", 4),
				new SpellingFinding("Wochenede", "Wochenende", 4));
		// 4 findings: level 1 of the scenario, not the level 2 of the model
		assertThat(k8.level()).isEqualTo(1);
		assertThat(k8.levelText()).isEqualTo("Vier bis sechs Fehler.");
		assertThat(k8.levelWithdrawn()).isFalse();
	}

	@Test
	public void verifyQuotes_spellingFindings_wordBoundaryAndTranscriptMarks() {
		// "das" is only part of "dass" in the Learner e-mails
		CriterionFeedback k8 = verifiedK8(2, "[{\"wrong\":\"das\",\"correct\":\"dass\"},"
				+ "{\"wrong\":\"Problehm f\",\"correct\":\"Problem f\"},"
				+ "{\"wrong\":\"Gruss | Toni\",\"correct\":\"Gruss, Toni\"},"
				+ "{\"wrong\":\"denke | dass\",\"correct\":\"denke, dass\"}]");
		// "Gruss Toni" is the closing block of the e-mail
		assertThat(k8.findings()).containsExactly(new SpellingFinding("denke dass", "denke, dass", 2));
		assertThat(CommTrainerEvaluationParser.containsWord("Ich denke dass", "das")).isFalse();
		assertThat(CommTrainerEvaluationParser.containsWord("das Team", "das")).isTrue();
		assertThat(CommTrainerEvaluationParser.containsWord("Ich denke, dass", ", dass")).isTrue();
		assertThat(CommTrainerEvaluationParser.containsWord("Ich denke", "")).isFalse();
	}

	/**
	 * QA finding (H2): K8 got level 0 with the salutation as "error", and the
	 * level text "more than six errors" with 5 findings. The level follows
	 * the number of verified findings; the level of the model does not count.
	 */
	@Test
	public void verify_spellingLevelFollowsTheNumberOfVerifiedFindings() {
		// the QA case: level 0 with the salutation as "error", no finding is verified
		CriterionFeedback qaCase = verifiedK8(0, "[{\"wrong\":\"Hallo Nicola\",\"correct\":\"Guten Tag Nicola Graf\"}]");
		assertThat(qaCase.level()).isEqualTo(3);
		assertThat(qaCase.levelText()).isEqualTo("Keine Fehler gefunden.");
		assertThat(qaCase.levelWithdrawn()).isFalse();
		assertThat(qaCase.findings()).isEmpty();
		// another level than the model: the texts of the model rest on other errors
		assertThat(qaCase.assessment()).isEmpty();
		assertThat(qaCase.quotes()).isEmpty();
		assertThat(qaCase.suggestion()).isEmpty();
		assertThat(qaCase.betterWording()).isEmpty();
		assertThat(qaCase.spelling()).isTrue();

		// the same level as the model: the texts of the model are removed as well (QA, third run: the
		// assessment "einen Fehler" stood under "2 errors found"), the findings are the evidence
		CriterionFeedback sameLevel = verifiedK8(2, "[{\"wrong\":\"Problehm\",\"correct\":\"Problem\"}]");
		assertThat(sameLevel.level()).isEqualTo(2);
		assertThat(sameLevel.levelText()).isEqualTo("Ein bis drei Fehler.");
		assertThat(sameLevel.findings()).hasSize(1);
		assertThat(sameLevel.assessment()).isEmpty();
		assertThat(sameLevel.quotes()).isEmpty();
		assertThat(sameLevel.suggestion()).isEmpty();
		assertThat(sameLevel.betterWording()).isEmpty();

		// no field "findings" at all, but a level: the model has checked the text
		assertThat(verifiedK8(1, null).level()).isEqualTo(3);
	}

	@Test
	public void verify_spellingTopLevelOrNotChecked() {
		CriterionFeedback top = verifiedK8(3, "[]");
		assertThat(top.level()).isEqualTo(3);
		assertThat(top.levelWithdrawn()).isFalse();
		assertThat(top.assessment()).isEmpty();

		// no level, no finding and no spelling check: nobody has checked the text
		CriterionFeedback notObservable = verifiedK8(null, "[]");
		assertThat(notObservable.level()).isNull();
		assertThat(notObservable.levelWithdrawn()).isFalse();

		// the same, but the spelling check ran without a finding
		String json = "{\"criteria\":[{\"id\":\"K1\",\"level\":2}]}";
		CommTrainerEvaluation e = CommTrainerEvaluationParser.parse(json, fuenfSatz()).orElseThrow();
		CriterionFeedback checked = CommTrainerEvaluationParser.verify(e, fuenfSatz(), spellingConversation(), List.of())
				.criteria().get(7);
		assertThat(checked.level()).isEqualTo(3);
		CriterionFeedback notChecked = CommTrainerEvaluationParser.verify(e, fuenfSatz(), spellingConversation(), null)
				.criteria().get(7);
		assertThat(notChecked.level()).isNull();

		// a criterion that is not a spelling criterion keeps its level without findings
		String k7 = "{\"criteria\":[{\"id\":\"K7\",\"level\":0,\"assessment\":\"a\"}]}";
		CommTrainerEvaluation e7 = CommTrainerEvaluationParser.parse(k7, fuenfSatz()).orElseThrow();
		assertThat(CommTrainerEvaluationParser.verify(e7, fuenfSatz(), spellingConversation(), List.of())
				.criteria().get(6).level()).isZero();
	}

	@Test
	public void levelForFindings_defaultAndScenarioThresholds() {
		Criterion k8 = fuenfSatz().criteria().get(7);
		assertThat(k8.minFindings()).containsExactly(7, 4, 1, 0);
		assertThat(List.of(0, 1, 3, 4, 6, 7, 20).stream().map(k8::levelForFindings).toList())
			.containsExactly(3, 2, 2, 1, 1, 0, 0);

		Criterion defaults = new Criterion("K1", "n", "d", false, List.of("0", "1", "2", "3"), true, false, null);
		assertThat(Criterion.DEFAULT_MIN_FINDINGS).containsExactly(7, 4, 1, 0);
		assertThat(List.of(0, 1, 3, 4, 6, 7, 20).stream().map(defaults::levelForFindings).toList())
			.containsExactly(3, 2, 2, 1, 1, 0, 0);

		// a scale of 6 steps without own thresholds spreads the default bands over the steps
		Criterion six = new Criterion("K1", "n", "d", false, List.of(), true, false, null, null, "r", null,
				new RubricScale(RubricScale.TYPE_DISCRETE, 6, "zeroToMax"), null);
		assertThat(six.levelForFindings(0)).isEqualTo(5);
		assertThat(six.levelForFindings(20)).isEqualTo(0);
		// the more errors, the lower the level
		assertThat(List.of(0, 1, 2, 4, 7).stream().map(six::levelForFindings).toList())
			.isSortedAccordingTo(Comparator.reverseOrder());

		Criterion strict = new Criterion("K1", "n", "d", false, List.of("0", "1", "2", "3"), true, false, List.of(3, 2, 1, 0));
		assertThat(List.of(0, 1, 2, 3, 9).stream().map(strict::levelForFindings).toList())
			.containsExactly(3, 2, 1, 0, 0);
	}

	/**
	 * QA findings (H2) of Test B and Test C: a real spelling, grammar or
	 * punctuation error stays, a new salutation, a new closing and a style
	 * rewrite do not.
	 */
	@Test
	public void isCorrection_qaCases() {
		assertThat(CommTrainerEvaluationParser.isCorrection("Vormitagen", "Vormittagen")).isTrue();
		assertThat(CommTrainerEvaluationParser.isCorrection("mehrmahls", "mehrmals")).isTrue();
		assertThat(CommTrainerEvaluationParser.isCorrection("denke dass", "denke, dass")).isTrue();
		assertThat(CommTrainerEvaluationParser.isCorrection("glaube das es", "glaube, dass es")).isTrue();
		assertThat(CommTrainerEvaluationParser.isCorrection("das", "dass")).isTrue();
		assertThat(CommTrainerEvaluationParser.isCorrection("Anrufe ist", "Anrufe sind")).isTrue();

		assertThat(CommTrainerEvaluationParser.isCorrection("Hallo Nicola", "Guten Tag Nicola Graf")).isFalse();
		assertThat(CommTrainerEvaluationParser.isCorrection("LG", "Freundliche Gr" + UE + "sse")).isFalse();
		assertThat(CommTrainerEvaluationParser.isCorrection("Wir wollen das ab Februar so machen.",
				"Ich bitte Sie, ab Februar mitzumachen.")).isFalse();
		assertThat(CommTrainerEvaluationParser.isCorrection(TEST_B_SENTENCE, TEST_B_SENTENCE_REWRITE)).isFalse();
		assertThat(CommTrainerEvaluationParser.isCorrection("super", "sehr gut")).isFalse();
		assertThat(CommTrainerEvaluationParser.isCorrection("Pilot", "Pilot")).isFalse();
		assertThat(CommTrainerEvaluationParser.isCorrection("...", "x")).isFalse();
		assertThat(CommTrainerEvaluationParser.isCorrection("Termin", "")).isFalse();

		assertThat(CommTrainerEvaluationParser.normalizedDistance("Vormitagen", "Vormittagen")).isEqualTo(1.0d / 11);
		assertThat(CommTrainerEvaluationParser.normalizedDistance("", "")).isZero();
		assertThat(CommTrainerEvaluationParser.normalizedDistance("abc", "")).isEqualTo(1.0d);
	}

	/**
	 * The findings of Test B and Test C as the model reported them: only the
	 * two deliberate errors of Test C stay.
	 */
	@Test
	public void verify_qaFindingsOfTestBAndC() {
		List<CommTrainerTurn> turns = List.of(
				new CommTrainerTurn(1, CommTrainerSpeaker.SIMULATED_PERSON, "Guten Tag\n\nBitte begr" + UE + "nden Sie das.", null,
						"Pilot Fokuszeit"),
				new CommTrainerTurn(2, CommTrainerSpeaker.LEARNER, TEST_B_EMAIL_1, null, "Re: Pilot Fokuszeit"),
				new CommTrainerTurn(3, CommTrainerSpeaker.SIMULATED_PERSON, "So sage ich nicht zu.", null, "Re: Re: Pilot Fokuszeit"),
				new CommTrainerTurn(4, CommTrainerSpeaker.LEARNER, TEST_C_EMAIL_1, null, "Re: Re: Re: Pilot Fokuszeit"));
		String findings = "[{\"wrong\":\"Hallo Nicola\",\"correct\":\"Guten Tag Nicola Graf\"},"
				+ "{\"wrong\":\"LG\",\"correct\":\"Freundliche Gr" + UE + "sse\"},"
				+ "{\"wrong\":\"" + TEST_B_SENTENCE + "\",\"correct\":\"" + TEST_B_SENTENCE_REWRITE + "\"},"
				+ "{\"wrong\":\"Wir wollen das ab Februar so machen.\",\"correct\":\"Ich bitte Sie, ab Februar mitzumachen.\"},"
				+ "{\"wrong\":\"zwei Vormitagen\",\"correct\":\"zwei Vormittagen\"},"
				+ "{\"wrong\":\"mehrmahls\",\"correct\":\"mehrmals\"}]";
		String json = "{\"criteria\":[{\"id\":\"K8\",\"level\":1,\"assessment\":\"Mehr als sechs Fehler.\",\"findings\":"
				+ findings + "}]}";
		CommTrainerEvaluation e = CommTrainerEvaluationParser.parse(json, fuenfSatz()).orElseThrow();

		// the spelling check reports "Vormitagen" once more, alone: an overlap, no second finding
		CriterionFeedback k8 = CommTrainerEvaluationParser.verify(e, fuenfSatz(), turns,
				List.of(new SpellingFinding("Vormitagen", "Vormittagen", null),
						new SpellingFinding("Freundliche Gr" + UE + "sse", "Freundliche Gr" + UE + "e", null)))
				.criteria().get(7);

		assertThat(k8.findings()).containsExactly(
				new SpellingFinding("zwei Vormitagen", "zwei Vormittagen", 4),
				new SpellingFinding("mehrmahls", "mehrmals", 4));
		assertThat(k8.level()).isEqualTo(2);
		assertThat(k8.assessment()).isEmpty();
	}

	/**
	 * The findings of the spelling check (M1) count also when the evaluation
	 * reported none; the evaluation findings come first.
	 */
	@Test
	public void verify_spellingCheckFindingsAreMerged() {
		CriterionFeedback merged = CommTrainerEvaluationParser.verify(
				CommTrainerEvaluationParser.parse("{\"criteria\":[{\"id\":\"K8\",\"level\":3,\"findings\":["
						+ "{\"wrong\":\"Pilt\",\"correct\":\"Pilot\"}]}]}", fuenfSatz()).orElseThrow(),
				fuenfSatz(), spellingConversation(),
				List.of(new SpellingFinding("Problehm", "Problem", null), new SpellingFinding("Pilt", "Pilot", null),
						new SpellingFinding("Erfunden", "Erfundenes", null)))
				.criteria().get(7);
		assertThat(merged.findings()).containsExactly(new SpellingFinding("Pilt", "Pilot", 4),
				new SpellingFinding("Problehm", "Problem", 2));
		assertThat(merged.level()).isEqualTo(2);
	}

	@Test
	public void checkedBody_withoutSalutationLineAndClosingBlock() {
		assertThat(CommTrainerEvaluationParser.checkedBody(
				"Guten Tag Nicola Graf\n\nErster Absatz.\nZweite Zeile.\n\nFreundliche Gr" + UE + "sse\nLeitung Antragspr"
						+ UE + "fung"))
			.isEqualTo("\nErster Absatz.\nZweite Zeile.\n");
		// a long first line is text, "LG" after a blank line is the closing
		assertThat(CommTrainerEvaluationParser.checkedBody(TEST_B_EMAIL_1)).isEqualTo(TEST_B_EMAIL_1);
		assertThat(CommTrainerEvaluationParser.checkedBody("Hallo Nicola\n\nOk, dann halt anders: Wir starten im Februar und schauen dann mal.\n\nLG"))
			.isEqualTo("\nOk, dann halt anders: Wir starten im Februar und schauen dann mal.\n");
		// a last line with more than 5 words is text
		assertThat(CommTrainerEvaluationParser.checkedBody("Hallo\n\nIch freue mich auf Ihre Antwort heute."))
			.isEqualTo("\nIch freue mich auf Ihre Antwort heute.");
		assertThat(CommTrainerEvaluationParser.checkedBody(null)).isEmpty();
		assertThat(CommTrainerEvaluationParser.checkedBody("  \n ")).isEmpty();
	}

	/**
	 * QA finding (H1): "Einwand aufnehmen" needs a verified quote from a
	 * Learner turn after the turn of the Simulated person with the event.
	 */
	@Test
	public void verify_reactionCriterion_needsVerifiedQuoteAfterTheEvent() {
		// a quote of the Learner e-mail after the objection in turn 3
		CriterionFeedback after = verifiedK4(2, "3", "Es sind 25 Anrufe", 4);
		assertThat(after.level()).isEqualTo(2);
		assertThat(after.levelWithdrawn()).isFalse();
		assertThat(after.reaction()).isTrue();
		assertThat(after.eventTurn()).isEqualTo(3);
		assertThat(after.assessment()).isEqualTo("Bewertung");

		// only a quote before the event: withdrawn
		CriterionFeedback before = verifiedK4(2, "3", "grosses Problehm", 2);
		assertThat(before.level()).isNull();
		assertThat(before.levelWithdrawn()).isTrue();
		assertThat(before.assessment()).isEmpty();
		assertThat(before.quotes()).isEmpty();
		assertThat(before.suggestion()).isEmpty();
		assertThat(before.betterWording()).isEmpty();

		// no eventTurn, an eventTurn of the Learner, an unverified quote: withdrawn
		assertThat(verifiedK4(1, null, "Es sind 25 Anrufe", 4).levelWithdrawn()).isTrue();
		assertThat(verifiedK4(1, "2", "Es sind 25 Anrufe", 4).levelWithdrawn()).isTrue();
		assertThat(verifiedK4(2, "3", "Das hat niemand geschrieben", 4).levelWithdrawn()).isTrue();

		// level 0 and "not observable" stay as the model gave them
		CriterionFeedback zero = verifiedK4(0, "3", "grosses Problehm", 2);
		assertThat(zero.level()).isZero();
		assertThat(zero.levelWithdrawn()).isFalse();
		CriterionFeedback notObservable = verifiedK4(null, null, "grosses Problehm", 2);
		assertThat(notObservable.level()).isNull();
		assertThat(notObservable.levelWithdrawn()).isFalse();

		// "eventTurn" of a criterion that is not a reaction criterion is not read
		String json = "{\"criteria\":[{\"id\":\"K1\",\"level\":2,\"eventTurn\":3}]}";
		CriterionFeedback k1 = CommTrainerEvaluationParser.parse(json, fuenfSatz()).orElseThrow().criteria().get(0);
		assertThat(k1.reaction()).isFalse();
		assertThat(k1.eventTurn()).isNull();
	}

	@Test
	public void parseSpellingCheck_readsTheFindingsArray() {
		assertThat(CommTrainerEvaluationParser.parseSpellingCheck(
				"```json\n{\"findings\": [{\"wrong\": \"Vormitagen\", \"correct\": \"Vormittagen\"}, \"kein Objekt\"]}\n```"))
			.contains(List.of(new SpellingFinding("Vormitagen", "Vormittagen", null)));
		assertThat(CommTrainerEvaluationParser.parseSpellingCheck("{\"findings\": []}")).contains(List.of());
		assertThat(CommTrainerEvaluationParser.parseSpellingCheck("{\"errors\": []}")).isEmpty();
		assertThat(CommTrainerEvaluationParser.parseSpellingCheck("{\"findings\": [")).isEmpty();
		assertThat(CommTrainerEvaluationParser.parseSpellingCheck("keine Fehler")).isEmpty();
		assertThat(CommTrainerEvaluationParser.parseSpellingCheck(null)).isEmpty();
	}

	/**
	 * QA finding (M3): the evaluation sees the subject with one "Re: ". A
	 * quote of the subject is verified in both forms.
	 */
	@Test
	public void verifyQuotes_subjectQuoteWithOneOrManyReplyPrefixes() {
		List<CommTrainerTurn> turns = List.of(
				new CommTrainerTurn(1, CommTrainerSpeaker.SIMULATED_PERSON, "Guten Tag", null, "Pilot Fokuszeit"),
				new CommTrainerTurn(2, CommTrainerSpeaker.LEARNER, "Guten Tag\n\nText", null,
						"Re: Re: Re: Pilot Fokuszeit: Start im M" + (char)0x00E4 + "rz"));
		for (String quote : List.of("Re: Pilot Fokuszeit: Start im M" + (char)0x00E4 + "rz",
				"Re: Re: Re: Pilot Fokuszeit: Start im M" + (char)0x00E4 + "rz",
				"Betreff: Re: Pilot Fokuszeit: Start im M" + (char)0x00E4 + "rz")) {
			CommTrainerEvaluation e = evaluationWithK1Quote(quote, 2);
			assertThat(CommTrainerEvaluationParser.verifyQuotes(e, turns).criteria().get(0).quoteVerified()).as(quote).isTrue();
		}
	}

	/**
	 * @param level The level of K4 as JSON value, <code>null</code> for the JSON null
	 * @param eventTurn The eventTurn as JSON value, <code>null</code> for no field
	 * @return K4 of the fuenf-satz scenario after the verification against
	 *         {@link #spellingConversation()}
	 */
	private static CriterionFeedback verifiedK4(Integer level, String eventTurn, String quote, int turn) {
		return verifiedK4(level, eventTurn, quote, turn, spellingConversation());
	}

	private static CriterionFeedback verifiedK4(Integer level, String eventTurn, String quote, int turn,
			List<CommTrainerTurn> turns) {
		String json = "{\"criteria\":[{\"id\":\"K4\",\"level\":" + level + ",\"assessment\":\"Bewertung\","
				+ "\"quotes\":[{\"quote\":\"" + quote + "\",\"turn\":" + turn + "}],\"suggestion\":\"Vorschlag\","
				+ "\"betterWording\":\"Besser\"" + (eventTurn == null ? "" : ",\"eventTurn\":" + eventTurn) + "}]}";
		CommTrainerEvaluation e = CommTrainerEvaluationParser.parse(json, fuenfSatz()).orElseThrow();
		return CommTrainerEvaluationParser.verify(e, fuenfSatz(), turns, null).criteria().get(3);
	}

	/** Learner e-mail 1 of Test B, one block with "LG" at the end */
	private static final String TEST_B_EMAIL_1 = "Hallo Nicola, wie schon an der Kadersitzung gesagt, mein Team ist total "
			+ UE + "berlastet und wir kommen mit den Antr" + (char)0x00E4 + "gen nicht mehr nach, die Leute rufen dauernd an "
			+ "und wir haben ja auch noch die ganzen Abkl" + (char)0x00E4 + "rungen mit den Ausgleichskassen und die Revisionen, "
			+ "deshalb brauchen wir einfach Ruhe am Vormittag, das sollte f" + UE + "r den Kundendienst ja kein grosses Problem "
			+ "sein, ihr habt ja eh das Telefon und die Amtsleitung findet die Idee auch gut. Wir wollen das ab Februar so machen. LG";
	/** A sentence of Test B e-mail 1 and a style rewrite of it, as the model reported it */
	private static final String TEST_B_SENTENCE = "deshalb brauchen wir einfach Ruhe am Vormittag, das sollte f" + UE
			+ "r den Kundendienst ja kein grosses Problem sein";
	private static final String TEST_B_SENTENCE_REWRITE = "Deshalb bitte ich Sie, dass der Kundendienst am Vormittag "
			+ "die Anrufe meines Teams " + UE + "bernimmt";
	/** Learner e-mail 1 of Test C with the errors "Vormitagen" and "mehrmahls" */
	private static final String TEST_C_EMAIL_1 = "Guten Tag Nicola Graf\n\nBesten Dank f" + UE + "r Ihre E-Mail.\n\n"
			+ "In einer Testwoche im Oktober hat mein Team an zwei Vormitagen ohne Telefon 19 Antr" + (char)0x00E4
			+ "ge abgeschlossen, sonst sind es etwa 11.\n\nK" + UE + "rzere Wartezeiten w" + (char)0x00E4 + "ren f" + UE
			+ "r alle ein Gewinn, auch f" + UE + "r die Antragstellenden, die heute oft mehrmahls anrufen.\n\n"
			+ "Ich freue mich auf Ihre R" + UE + "ckmeldung.\n\nFreundliche Gr" + UE + "sse\nLeitung Antragspr" + UE + "fung";

	/** Learner e-mail 1 of Test C, exactly as in email-scenario-test-exchanges.md */
	private static final String TEST_C_EMAIL_1_FULL = "Guten Tag Nicola Graf\n\n"
			+ "Besten Dank f\u00FCr Ihre E-Mail. Ich bin \u00FCberzeugt, dass eine Fokuszeit am Dienstag- und Donnerstagvormittag "
			+ "die Wartezeit f\u00FCr die Antragstellenden deutlich verk\u00FCrzt.\n\n"
			+ "Eine Antragspr\u00FCfung braucht etwa 45 Minuten ohne Unterbrechung. Heute nimmt mein Team aber jeden Vormittag "
			+ "rund 25 Anrufe entgegen, und die Zeit bis zum Entscheid ist von vier auf sieben Wochen gestiegen.\n\n"
			+ "In einer Testwoche im Oktober hat mein Team an zwei Vormitagen ohne Telefon 19 Antr\u00E4ge abgeschlossen, "
			+ "sonst sind es etwa 11.\n\n"
			+ "K\u00FCrzere Wartezeiten w\u00E4ren f\u00FCr alle ein Gewinn, auch f\u00FCr die Antragstellenden, die heute oft "
			+ "mehrmahls anrufen.\n\n"
			+ "Ich freue mich auf Ihre R\u00FCckmeldung.\n\n"
			+ "Freundliche Gr\u00FCsse\nLeitung Antragspr\u00FCfung";

	/**
	 * QA finding (third run): "Vormitagen" was missed in 3 of 3 runs. The
	 * exact Test C e-mail 1 with both errors in the shapes that a model
	 * plausibly sends, once from the evaluation and once from the spelling
	 * check: each shape gives one finding per error, level 2.
	 */
	@Test
	public void verify_testCEmail1_bothErrorsInPlausibleShapes() {
		List<CommTrainerTurn> turns = List.of(
				new CommTrainerTurn(1, CommTrainerSpeaker.SIMULATED_PERSON, fuenfSatz().simulatedPerson().openingLine(), null,
						"Pilot Fokuszeit Antragspr\u00FCfung"),
				new CommTrainerTurn(2, CommTrainerSpeaker.LEARNER, TEST_C_EMAIL_1_FULL, null, "Re: Pilot Fokuszeit Antragspr\u00FCfung"));
		// the checked body holds both errors, without salutation and closing
		String checked = CommTrainerEvaluationParser.checkedBody(TEST_C_EMAIL_1_FULL, "Nicola Graf");
		assertThat(checked).contains("an zwei Vormitagen ohne Telefon", "oft mehrmahls anrufen")
			.doesNotContain("Guten Tag").doesNotContain("Freundliche").doesNotContain("Leitung Antragspr");

		List<String[]> vormitagen = List.of(
				new String[] { "Vormitagen", "Vormittagen" },
				new String[] { "zwei Vormitagen", "zwei Vormittagen" },
				new String[] { "an zwei Vormitagen", "an zwei Vormittagen" },
				new String[] { "an zwei Vormitagen ohne Telefon", "an zwei Vormittagen ohne Telefon" },
				new String[] { "hat mein Team an zwei Vormitagen ohne Telefon 19", "hat mein Team an zwei Vormittagen ohne Telefon 19" },
				new String[] { "An zwei Vormitagen", "An zwei Vormittagen" },
				new String[] { "vormitagen", "vormittagen" },
				new String[] { OPEN_GUILLEMET + "Vormitagen" + CLOSE_GUILLEMET, "Vormittagen" },
				new String[] { "| Vormitagen", "Vormittagen" });
		List<String[]> mehrmahls = List.of(
				new String[] { "mehrmahls", "mehrmals" },
				new String[] { "oft mehrmahls", "oft mehrmals" },
				new String[] { "oft mehrmahls anrufen", "oft mehrmals anrufen" },
				new String[] { "die heute oft mehrmahls anrufen", "die heute oft mehrmals anrufen" },
				new String[] { "Mehrmahls", "Mehrmals" });
		for (String[] v : vormitagen) {
			for (String[] m : mehrmahls) {
				String shape = v[0] + " / " + m[0];
				// "Vormitagen" from the evaluation, "mehrmahls" and "Vormitagen" once more from the spelling check
				String json = "{\"criteria\":[{\"id\":\"K8\",\"level\":3,\"assessment\":\"Es gibt keinen Fehler.\",\"findings\":["
						+ "{\"wrong\":\"" + v[0] + "\",\"correct\":\"" + v[1] + "\"}]}]}";
				CommTrainerEvaluation e = CommTrainerEvaluationParser.parse(json, fuenfSatz()).orElseThrow();
				CriterionFeedback k8 = CommTrainerEvaluationParser.verify(e, fuenfSatz(), turns,
						List.of(new SpellingFinding(m[0], m[1], null), new SpellingFinding("Vormitagen", "Vormittagen", null)))
						.criteria().get(7);
				assertThat(k8.findings()).as(shape).hasSize(2);
				assertThat(k8.findings().get(0).wrong()).as(shape).contains("Vormitagen").doesNotContain("|");
				assertThat(k8.findings().get(0).correct()).as(shape).contains("Vormittagen");
				assertThat(k8.findings().get(1).wrong()).as(shape).contains("mehrmahls");
				assertThat(k8.findings().get(1).correct()).as(shape).contains("mehrmals");
				assertThat(k8.findings()).as(shape).extracting(SpellingFinding::turn).containsOnly(2);
				assertThat(k8.level()).as(shape).isEqualTo(2);
				assertThat(k8.assessment()).as(shape).isEmpty();
			}
		}

		// both errors only from the spelling check, the evaluation without findings
		String json = "{\"criteria\":[{\"id\":\"K8\",\"level\":3,\"findings\":[]}]}";
		CommTrainerEvaluation e = CommTrainerEvaluationParser.parse(json, fuenfSatz()).orElseThrow();
		CriterionFeedback k8 = CommTrainerEvaluationParser.verify(e, fuenfSatz(), turns,
				List.of(new SpellingFinding("an zwei Vormitagen ohne Telefon", "an zwei Vormittagen ohne Telefon", null),
						new SpellingFinding("Mehrmahls", "Mehrmals", null)))
				.criteria().get(7);
		assertThat(k8.findings()).containsExactly(new SpellingFinding("Vormitagen", "Vormittagen", 2),
				new SpellingFinding("mehrmahls", "mehrmals", 2));
	}

	/**
	 * A long wrong form loses the words that the correct form has unchanged;
	 * a short one stays as it is.
	 */
	@Test
	public void withoutCommonWords_onlyForLongWrongForms() {
		assertThat(CommTrainerEvaluationParser.withoutCommonWords("an zwei Vormitagen ohne Telefon", "an zwei Vormittagen ohne Telefon"))
			.containsExactly("Vormitagen", "Vormittagen");
		assertThat(CommTrainerEvaluationParser.withoutCommonWords("ich sage dass wir es machen", "ich sage, dass wir es machen"))
			.containsExactly("sage dass", "sage, dass");
		assertThat(CommTrainerEvaluationParser.withoutCommonWords("glaube das es", "glaube, dass es"))
			.containsExactly("glaube das es", "glaube, dass es");
		// a rewrite keeps its words: no common word at the start or at the end
		assertThat(CommTrainerEvaluationParser.withoutCommonWords("Wir wollen das ab Februar so machen.",
				"Ich bitte Sie, ab Februar mitzumachen.")[0]).isEqualTo("Wir wollen das ab Februar so machen.");
	}

	/**
	 * QA finding (third run): "Dienstag- und Donnerstagvormittag" to
	 * "Dienstag- und Donnerstagvormittag," and "Hallo Nicola" to "Hallo
	 * Nicola," while the Learner text already had the comma. Since the
	 * fourth run, a finding that only adds or removes punctuation at the
	 * edge of the form is always dropped, also where the comma is missing.
	 */
	@Test
	public void verify_edgePunctuationFindingIsDropped() {
		List<CommTrainerTurn> turns = List.of(
				new CommTrainerTurn(1, CommTrainerSpeaker.SIMULATED_PERSON, "Guten Tag", null, "Pilot Fokuszeit"),
				new CommTrainerTurn(2, CommTrainerSpeaker.LEARNER, "Guten Tag Nicola Graf\n\n"
						+ "Ich schlage den Dienstag- und Donnerstagvormittag, jeweils von 8 bis 12 Uhr , vor. "
						+ "Am Vormittag die Anrufe zu verschieben hilft. Ich glaube dass, es klappt.\n\nFreundliche Gr\u00FCsse\nLeitung",
						null, "Re: Pilot Fokuszeit"));
		String findings = "[{\"wrong\":\"Dienstag- und Donnerstagvormittag\",\"correct\":\"Dienstag- und Donnerstagvormittag,\"},"
				+ "{\"wrong\":\"12 Uhr\",\"correct\":\"12 Uhr,\"},"
				+ "{\"wrong\":\"Vormittag die\",\"correct\":\"Vormittag, die\"},"
				+ "{\"wrong\":\"Am Vormittag\",\"correct\":\"Am Vormittag,\"},"
				+ "{\"wrong\":\"dass, es\",\"correct\":\"dass es\"}]";
		String json = "{\"criteria\":[{\"id\":\"K8\",\"level\":2,\"findings\":" + findings + "}]}";
		CommTrainerEvaluation e = CommTrainerEvaluationParser.parse(json, fuenfSatz()).orElseThrow();
		CriterionFeedback k8 = CommTrainerEvaluationParser.verify(e, fuenfSatz(), turns, null).criteria().get(7);
		// a comma at the edge of the form: dropped, the comma is there or not; a comma inside the form: kept
		assertThat(k8.findings()).containsExactly(
				new SpellingFinding("Vormittag die", "Vormittag, die", 2),
				new SpellingFinding("dass, es", "dass es", 2));

		assertThat(CommTrainerEvaluationParser.addedPunctuation("Hallo Nicola", "Hallo Nicola,"))
			.isEqualTo(new CommTrainerEvaluationParser.AddedPunctuation("", ","));
		assertThat(CommTrainerEvaluationParser.addedPunctuation("Hallo", OPEN_GUILLEMET + "Hallo" + CLOSE_GUILLEMET))
			.isEqualTo(new CommTrainerEvaluationParser.AddedPunctuation(OPEN_GUILLEMET, CLOSE_GUILLEMET));
		assertThat(CommTrainerEvaluationParser.addedPunctuation("Vormitagen", "Vormittagen")).isNull();
		assertThat(CommTrainerEvaluationParser.addedPunctuation("denke dass", "denke, dass")).isNull();
		assertThat(CommTrainerEvaluationParser.addedPunctuation("Nicola,", "Nicola")).isNull();
	}

	/** Learner e-mail 1 of Test A, exactly as in email-scenario-test-exchanges.md, no error */
	private static final String TEST_A_EMAIL_1 = "Guten Tag Nicola Graf\n\n"
			+ "Danke f\u00FCr Ihre Nachfrage. Ich bin \u00FCberzeugt, dass eine Fokuszeit am Dienstag- und Donnerstagvormittag die Wartezeit f\u00FCr die Antragstellenden deutlich verk\u00FCrzt.\n\n"
			+ "Eine Antragspr\u00FCfung braucht etwa 45 Minuten ohne Unterbrechung. Heute nimmt mein Team aber jeden Vormittag rund 25 Anrufe an. Deshalb ist die Zeit bis zum Entscheid von vier auf sieben Wochen gestiegen.\n\n"
			+ "In einer Testwoche im Oktober hat mein Team an zwei Vormittagen ohne Telefon 19 Antr\u00E4ge abgeschlossen, sonst sind es etwa 11.\n\n"
			+ "Sinkt die Wartezeit, erh\u00E4lt auch der Kundendienst weniger Nachfragen zum Stand eines Antrags.\n\n"
			+ "Ich bitte Sie, dass der Kundendienst von Februar bis Ende April am Dienstag- und Donnerstagvormittag die Anrufe der Antragspr\u00FCfung \u00FCbernimmt. Gerne bespreche ich die Einzelheiten n\u00E4chste Woche mit Ihnen.\n\n"
			+ "Freundliche Gr\u00FCsse\nLeitung Antragspr\u00FCfung";
	/** Learner e-mail 2 of Test A, exactly as in email-scenario-test-exchanges.md, no error */
	private static final String TEST_A_EMAIL_2 = "Guten Tag Nicola Graf\n\n"
			+ "Danke f\u00FCr Ihren Hinweis zur unbesetzten Stelle im Februar. Ich schlage deshalb vor, den Pilot erst am 2. M\u00E4rz zu starten, wenn Ihr Team wieder vollst\u00E4ndig ist.\n\n"
			+ "Es geht um rund 25 Anrufe pro Vormittag. Etwa 15 sind Nachfragen zum Stand eines Antrags, die Ihr Team in der Fallverwaltung in etwa drei Minuten beantworten kann. Alle anderen Anliegen notiert Ihr Team als R\u00FCckrufwunsch, und mein Team ruft am gleichen Tag ab 13.30 Uhr zur\u00FCck.\n\n"
			+ "So entlasten wir beide Teams: Mein Team schliesst mehr Antr\u00E4ge ab, und Ihr Team erh\u00E4lt weniger ver\u00E4rgerte Nachfragen wegen der Wartezeit.\n\n"
			+ "Ich bitte Sie, dem Pilot vom 2. M\u00E4rz bis Ende Mai zuzustimmen. Ende Mai werten wir die Zahl der Anrufe und die Zeit bis zum Entscheid gemeinsam aus und entscheiden dann, ob wir weiterfahren.\n\n"
			+ "Freundliche Gr\u00FCsse\nLeitung Antragspr\u00FCfung";
	/** Learner e-mail 3 of Test A, exactly as in email-scenario-test-exchanges.md, no error */
	private static final String TEST_A_EMAIL_3 = "Guten Tag Nicola Graf\n\n"
			+ "Vielen Dank f\u00FCr Ihre Zusage. Gerne halte ich unsere Abmachung fest: Der Pilot l\u00E4uft vom 2. M\u00E4rz bis Ende Mai, jeweils am Dienstag- und Donnerstagvormittag.\n\n"
			+ "Ihr Team beantwortet die Nachfragen zum Stand eines Antrags und notiert alle anderen Anliegen als R\u00FCckrufwunsch. Mein Team ruft am gleichen Tag ab 13.30 Uhr zur\u00FCck.\n\n"
			+ "Ende M\u00E4rz treffen wir uns zu einem kurzen Gespr\u00E4ch, Ende Mai werten wir die Zahlen gemeinsam aus. Ich sende Ihnen bis Freitag eine Einladung f\u00FCr das Gespr\u00E4ch Ende M\u00E4rz.\n\n"
			+ "Freundliche Gr\u00FCsse\nLeitung Antragspr\u00FCfung";
	/** Learner e-mail 2 of Test B, exactly as in email-scenario-test-exchanges.md */
	private static final String TEST_B_EMAIL_2 = "Hallo Nicola\n\n"
			+ "Ich verstehe nicht ganz, wo das Problem ist. Es geht ja nur um zwei Vormittage pro Woche und wir haben das in der Testwoche schon ausprobiert, das hat super funktioniert. Die Amtsleitung m\u00F6chte, dass wir die Wartezeiten senken, und das ist nun mal der einfachste Weg. Bitte gib mir bis morgen Bescheid.\n\n"
			+ "LG";

	private static List<CommTrainerTurn> testAConversation(String email1) {
		String subject = "Pilot Fokuszeit Antragspr\u00FCfung";
		return List.of(
				new CommTrainerTurn(1, CommTrainerSpeaker.SIMULATED_PERSON, fuenfSatz().simulatedPerson().openingLine(), null, subject),
				new CommTrainerTurn(2, CommTrainerSpeaker.LEARNER, email1, null, "Re: " + subject),
				new CommTrainerTurn(3, CommTrainerSpeaker.SIMULATED_PERSON, "Guten Tag\n\nIm Februar ist eine Stelle unbesetzt.\n\nNicola Graf",
						null, "Re: Re: " + subject),
				new CommTrainerTurn(4, CommTrainerSpeaker.LEARNER, TEST_A_EMAIL_2, null, "Re: Re: Re: " + subject + ": Start im M\u00E4rz"),
				new CommTrainerTurn(5, CommTrainerSpeaker.SIMULATED_PERSON, "Guten Tag\n\nEinverstanden.\n\nNicola Graf", null,
						"Re: Re: Re: Re: " + subject + ": Start im M\u00E4rz"),
				new CommTrainerTurn(6, CommTrainerSpeaker.LEARNER, TEST_A_EMAIL_3, null,
						"Re: Re: Re: Re: Re: " + subject + ": Start im M\u00E4rz"));
	}

	/** The four false findings of the QA run (fourth run) in the error-free Test A e-mails */
	private static final String TEST_A_FALSE_FINDINGS = "[{\"wrong\":\"Dienstag- und Donnerstagvormittag\",\"correct\":\"Dienstag- und Donnerstagvormittag,\"},"
			+ "{\"wrong\":\"zum Entscheid\",\"correct\":\"zum Entscheid,\"},"
			+ "{\"wrong\":\"2. M\u00E4rz\",\"correct\":\"2. M\u00E4rz,\"},"
			+ "{\"wrong\":\"Ende Mai\",\"correct\":\"Ende Mai,\"}]";

	/**
	 * QA finding (fourth run, regression): in the error-free Test A e-mails,
	 * K8 listed four findings that only add a comma at the end of the form,
	 * and fell to level 1. Such a finding was always "verified", because the
	 * Learner text never has the missing comma. All four are dropped: 0
	 * findings, level 3. The same findings from the spelling check, and with
	 * another case of the first letter, are dropped as well.
	 */
	@Test
	public void verify_testA_commaAtTheEndOfTheFormIsNeverAFinding() {
		List<CommTrainerTurn> turns = testAConversation(TEST_A_EMAIL_1);
		String json = "{\"criteria\":[{\"id\":\"K8\",\"level\":1,\"assessment\":\"Vier Fehler.\",\"findings\":"
				+ TEST_A_FALSE_FINDINGS + "}]}";
		CommTrainerEvaluation e = CommTrainerEvaluationParser.parse(json, fuenfSatz()).orElseThrow();
		List<SpellingFinding> spellingCheck = List.of(
				new SpellingFinding("Ende Mai", "Ende Mai,", null),
				new SpellingFinding("ende Mai", "Ende Mai,", null),
				new SpellingFinding("Entscheid", "Entscheid,", null),
				new SpellingFinding("Nachfrage.", "Nachfrage", null));
		for (List<SpellingFinding> check : Arrays.asList(null, List.<SpellingFinding>of(), spellingCheck)) {
			CriterionFeedback k8 = CommTrainerEvaluationParser.verify(e, fuenfSatz(), turns, check).criteria().get(7);
			assertThat(k8.findings()).as("spelling check " + check).isEmpty();
			assertThat(k8.level()).as("spelling check " + check).isEqualTo(3);
			assertThat(k8.levelText()).isEqualTo("Keine Fehler gefunden.");
			assertThat(k8.levelWithdrawn()).isFalse();
		}
	}

	/**
	 * A real comma error shows the words on both sides of the comma and
	 * stays, also next to the four false findings of Test A.
	 */
	@Test
	public void verify_testA_innerCommaErrorStays() {
		String withError = TEST_A_EMAIL_1.replace("\u00FCberzeugt, dass", "\u00FCberzeugt dass");
		assertThat(withError).isNotEqualTo(TEST_A_EMAIL_1);
		List<CommTrainerTurn> turns = testAConversation(withError);
		String findings = TEST_A_FALSE_FINDINGS.substring(0, TEST_A_FALSE_FINDINGS.length() - 1)
				+ ",{\"wrong\":\"\u00FCberzeugt dass\",\"correct\":\"\u00FCberzeugt, dass\"}]";
		String json = "{\"criteria\":[{\"id\":\"K8\",\"level\":1,\"findings\":" + findings + "}]}";
		CommTrainerEvaluation e = CommTrainerEvaluationParser.parse(json, fuenfSatz()).orElseThrow();
		CriterionFeedback k8 = CommTrainerEvaluationParser.verify(e, fuenfSatz(), turns, null).criteria().get(7);
		assertThat(k8.findings()).containsExactly(new SpellingFinding("\u00FCberzeugt dass", "\u00FCberzeugt, dass", 2));
		assertThat(k8.level()).isEqualTo(2);

		// the error-free text has no such passage: the inner comma finding is dropped there
		CriterionFeedback clean = CommTrainerEvaluationParser.verify(e, fuenfSatz(), testAConversation(TEST_A_EMAIL_1), null)
				.criteria().get(7);
		assertThat(clean.findings()).isEmpty();
		assertThat(clean.level()).isEqualTo(3);
	}

	@Test
	public void isEdgePunctuationOnly_addedOrRemovedAtTheEdge() {
		assertThat(CommTrainerEvaluationParser.isEdgePunctuationOnly("Ende Mai", "Ende Mai,")).isTrue();
		assertThat(CommTrainerEvaluationParser.isEdgePunctuationOnly("2. M\u00E4rz", "2. M\u00E4rz,")).isTrue();
		assertThat(CommTrainerEvaluationParser.isEdgePunctuationOnly("Hallo", OPEN_GUILLEMET + "Hallo" + CLOSE_GUILLEMET)).isTrue();
		assertThat(CommTrainerEvaluationParser.isEdgePunctuationOnly("Nicola,", "Nicola")).isTrue();
		assertThat(CommTrainerEvaluationParser.isEdgePunctuationOnly(", dass", "dass")).isTrue();
		assertThat(CommTrainerEvaluationParser.isEdgePunctuationOnly("sage dass", "sage, dass")).isFalse();
		assertThat(CommTrainerEvaluationParser.isEdgePunctuationOnly("dass, es", "dass es")).isFalse();
		assertThat(CommTrainerEvaluationParser.isEdgePunctuationOnly("Vormitagen", "Vormittagen")).isFalse();
		// a replaced mark at the edge needs the wrong mark in the text: no edge-only change
		assertThat(CommTrainerEvaluationParser.isEdgePunctuationOnly("Mai.", "Mai,")).isFalse();
	}

	/**
	 * QA finding (fourth run): the quote "Hallo Nicola Ich verstehe nicht
	 * ganz, wo das Problem ist" joined the salutation line and the next line
	 * of a Learner e-mail. The verified quote starts after the salutation line.
	 */
	@Test
	public void verifyQuotes_quoteStartsAfterTheSalutationLineOfAnEmail() {
		List<CommTrainerTurn> turns = List.of(
				new CommTrainerTurn(1, CommTrainerSpeaker.SIMULATED_PERSON, "Guten Tag\n\nBitte begr" + UE + "nden Sie das.", null, "Pilot Fokuszeit"),
				new CommTrainerTurn(2, CommTrainerSpeaker.LEARNER, TEST_B_EMAIL_2, null, "Re: Pilot Fokuszeit"));
		Quote joined = verifiedK1Quote("Hallo Nicola Ich verstehe nicht ganz, wo das Problem ist", turns);
		assertThat(joined.verified()).isTrue();
		assertThat(joined.turn()).isEqualTo(2);
		assertThat(joined.text()).isEqualTo("Ich verstehe nicht ganz, wo das Problem ist");
		// the model copied the line break, or another case
		assertThat(verifiedK1Quote("hallo nicola\n\nIch verstehe nicht ganz", turns).text()).isEqualTo("Ich verstehe nicht ganz");
		// the salutation line alone, and a quote without it, stay as they are
		assertThat(verifiedK1Quote("Hallo Nicola", turns).text()).isEqualTo("Hallo Nicola");
		assertThat(verifiedK1Quote("Ich verstehe nicht ganz", turns).text()).isEqualTo("Ich verstehe nicht ganz");
		// a part of the salutation line stays: no full salutation line at the start
		assertThat(verifiedK1Quote("Nicola Ich verstehe", turns).text()).isEqualTo("Nicola Ich verstehe");
		// a quote over a line break of the body keeps the space
		assertThat(verifiedK1Quote("Bescheid. LG", turns).text()).isEqualTo("Bescheid. LG");
	}

	private Quote verifiedK1Quote(String quote, List<CommTrainerTurn> turns) {
		CommTrainerEvaluation e = evaluationWithK1Quote(quote, 2);
		return CommTrainerEvaluationParser.verifyQuotes(e, turns).criteria().get(0).quotes().get(0);
	}

	/**
	 * QA finding (third run): "Hallo Nicola" to "Hallo Nicola," was kept,
	 * because the salutation line went on with text. A salutation at the
	 * start of the body ends with the last name part in its first 5 words.
	 */
	@Test
	public void verify_salutationAtTheStartOfALongFirstLineIsNeverAFinding() {
		assertThat(CommTrainerEvaluationParser.checkedBody(TEST_B_EMAIL_1, "Nicola Graf"))
			.startsWith("wie schon an der Kadersitzung gesagt, mein Team");
		// without a name: as before
		assertThat(CommTrainerEvaluationParser.checkedBody(TEST_B_EMAIL_1)).isEqualTo(TEST_B_EMAIL_1);
		assertThat(CommTrainerEvaluationParser.checkedBody("Guten Tag Frau Graf! Besten Dank f\u00FCr Ihre schnelle Antwort von heute.\n\nGruss",
				"Nicola Graf")).isEqualTo("Besten Dank f\u00FCr Ihre schnelle Antwort von heute.\n");
		// the name after the first 5 words is no salutation
		String text = "Ich habe heute mit dem Team von Nicola Graf gesprochen.";
		assertThat(CommTrainerEvaluationParser.checkedBody(text + "\n\nGruss", "Nicola Graf")).isEqualTo(text + "\n");

		List<CommTrainerTurn> turns = List.of(
				new CommTrainerTurn(1, CommTrainerSpeaker.SIMULATED_PERSON, "Guten Tag", null, "Pilot Fokuszeit"),
				new CommTrainerTurn(2, CommTrainerSpeaker.LEARNER,
						"Hallo Nicola wie schon an der Kadersitzug gesagt, brauchen wir Ruhe am Vormittag.\n\nLG", null,
						"Re: Pilot Fokuszeit"),
				new CommTrainerTurn(4, CommTrainerSpeaker.LEARNER, TEST_B_EMAIL_1, null, "Re: Re: Re: Pilot Fokuszeit"));
		String findings = "[{\"wrong\":\"Hallo Nicola\",\"correct\":\"Hallo Nicola,\"},"
				+ "{\"wrong\":\"Nicola wie\",\"correct\":\"Nicola, wie\"},"
				+ "{\"wrong\":\"Kadersitzug\",\"correct\":\"Kadersitzung\"}]";
		String json = "{\"criteria\":[{\"id\":\"K8\",\"level\":2,\"findings\":" + findings + "}]}";
		CommTrainerEvaluation e = CommTrainerEvaluationParser.parse(json, fuenfSatz()).orElseThrow();
		CriterionFeedback k8 = CommTrainerEvaluationParser.verify(e, fuenfSatz(), turns, null).criteria().get(7);
		assertThat(k8.findings()).containsExactly(new SpellingFinding("Kadersitzug", "Kadersitzung", 2));
	}

	/**
	 * QA finding (third run): the evaluation blamed the Learner for an
	 * objection that came only in the closing reply. An event after the last
	 * Learner turn makes a reaction criterion "not rated", whatever the level.
	 */
	@Test
	public void verify_reactionCriterion_eventAfterTheLastLearnerTurnIsNotRated() {
		List<CommTrainerTurn> turns = new ArrayList<>(spellingConversation());
		turns.add(new CommTrainerTurn(5, CommTrainerSpeaker.SIMULATED_PERSON, "Im Februar ist eine Stelle unbesetzt.", null,
				"Re: Re: Re: Re: Pilot Fokuszeit"));
		for (Integer level : new Integer[] { Integer.valueOf(0), Integer.valueOf(2), null }) {
			CriterionFeedback late = verifiedK4(level, "5", "Es sind 25 Anrufe", 4, turns);
			assertThat(late.level()).as("level " + level).isNull();
			assertThat(late.levelWithdrawn()).as("level " + level).isTrue();
			assertThat(late.eventTurn()).isEqualTo(5);
			assertThat(late.assessment()).isEmpty();
			assertThat(late.quotes()).isEmpty();
			assertThat(late.suggestion()).isEmpty();
			assertThat(late.betterWording()).isEmpty();
			assertThat(CommTrainerEvaluationParser.eventAfterLastLearnerTurn(late, turns)).isTrue();
		}
		// an event before the last Learner turn: level 0 stays
		CriterionFeedback missed = verifiedK4(0, "3", "Es sind 25 Anrufe", 4, turns);
		assertThat(missed.level()).isZero();
		assertThat(missed.levelWithdrawn()).isFalse();
		assertThat(CommTrainerEvaluationParser.eventAfterLastLearnerTurn(missed, turns)).isFalse();
		// an eventTurn that is no turn of the Simulated person: level 0 stays
		assertThat(verifiedK4(0, "7", "Es sind 25 Anrufe", 4, turns).level()).isZero();
		// without the closing turn, the same eventTurn is no turn at all
		assertThat(verifiedK4(0, "5", "Es sind 25 Anrufe", 4, spellingConversation()).level()).isZero();
		// a criterion that is not a reaction criterion
		CriterionFeedback k1 = CommTrainerEvaluationParser.parse("{\"criteria\":[{\"id\":\"K1\",\"level\":2}]}", fuenfSatz())
				.orElseThrow().criteria().get(0);
		assertThat(CommTrainerEvaluationParser.eventAfterLastLearnerTurn(k1, turns)).isFalse();
		assertThat(CommTrainerEvaluationParser.eventAfterLastLearnerTurn(null, turns)).isFalse();
	}

	@Test
	public void verifyQuotes_isIdempotent() {
		CriterionFeedback once = verifiedK8(2, "[{\"wrong\":\"Problehm\",\"correct\":\"Problem\"}]");
		CommTrainerEvaluation twice = CommTrainerEvaluationParser.verifyQuotes(
				new CommTrainerEvaluation("", List.of(once), "", ""), spellingConversation());
		assertThat(twice.criteria().get(0)).isEqualTo(once);
	}

	/**
	 * @param level The level of K8 as JSON value, <code>null</code> for the JSON null
	 * @param findings The JSON array of the findings, <code>null</code> for no field
	 * @return K8 of the fuenf-satz scenario after the verification against
	 *         {@link #spellingConversation()}, without spelling check
	 */
	private static CriterionFeedback verifiedK8(Integer level, String findings) {
		String json = "{\"criteria\":[{\"id\":\"K8\",\"level\":" + level + ",\"assessment\":\"Bewertung\","
				+ "\"quotes\":[{\"quote\":\"Hallo Nicola\",\"turn\":2}],\"suggestion\":\"Vorschlag\",\"betterWording\":\"Besser\""
				+ (findings == null ? "" : ",\"findings\":" + findings) + "}]}";
		CommTrainerEvaluation e = CommTrainerEvaluationParser.parse(json, fuenfSatz()).orElseThrow();
		return CommTrainerEvaluationParser.verify(e, fuenfSatz(), spellingConversation(), null).criteria().get(7);
	}

	/**
	 * Final review M3, first case: a dash written as JSON escape appears
	 * only after the parsing. No text of the evaluation has a dash.
	 */
	@Test
	public void parse_jsonEscapedDashRemoved() {
		String json = "{\"summary\":\"Gut \\u2014 klar.\",\"criteria\":[{\"id\":\"K1\",\"level\":2,"
				+ "\"assessment\":\"Ruhig \\u2013 freundlich.\",\"suggestion\":\"a\\u2013b\"}]}";
		CommTrainerEvaluation e = CommTrainerEvaluationParser.parse(json, scenario).orElseThrow();
		assertThat(e.summary()).isEqualTo("Gut, klar.");
		assertThat(e.criteria().get(0).assessment()).isEqualTo("Ruhig, freundlich.");
		assertThat(e.criteria().get(0).suggestion()).isEqualTo("a-b");
	}

	/**
	 * Model output is untrusted: a reply over the size bound is not parsed,
	 * the evaluation fails closed.
	 */
	@Test
	public void parse_oversizedReply_isEmpty() {
		String json = "{\"summary\":\"" + "x".repeat(70000) + "\",\"criteria\":[{\"id\":\"K1\",\"level\":2}]}";
		assertThat(CommTrainerEvaluationParser.parse(json, scenario)).isEmpty();
		assertThat(CommTrainerEvaluationParser.parseSpellingCheck("{\"findings\":[{\"wrong\":\"" + "x".repeat(70000)
				+ "\",\"correct\":\"y\"}]}")).isEmpty();
	}

	private static CommTrainerScenario fuenfSatz() {
		return CommTrainerTestScenarios.fiveSentenceArgumentation();
	}

	private static List<CommTrainerTurn> spellingConversation() {
		return List.of(
				new CommTrainerTurn(1, CommTrainerSpeaker.SIMULATED_PERSON, "Guten Tag\n\nBitte begruenden Sie das.\n\nNicola Graf",
						null, "Pilot Fokuszeit"),
				new CommTrainerTurn(2, CommTrainerSpeaker.LEARNER, "Hallo Nicola\n\nDie Anrufe sind ein grosses Problehm fuer unser Team.\n"
						+ "Ich denke\ndass es hilft.\n\nGruss\nToni", null, "Re: Pilot Fokuszeit"),
				new CommTrainerTurn(3, CommTrainerSpeaker.SIMULATED_PERSON, "Wie viele Anrufe sind es? Fehlerwort", null,
						"Re: Re: Pilot Fokuszeit"),
				new CommTrainerTurn(4, CommTrainerSpeaker.LEARNER, "Guten Tag\n\nEs sind 25 Anrufe, auch am Wochenede.\n\nGruss",
						null, "Re: Re: Re: Pilt Fokuszeit"));
	}

	private CommTrainerEvaluation evaluationWithK1Quotes(Quote... quotes) {
		String json = "{\"summary\":\"s\",\"criteria\":[{\"id\":\"K1\",\"level\":2,\"assessment\":\"a\"}]}";
		CommTrainerEvaluation parsed = CommTrainerEvaluationParser.parse(json, scenario).orElseThrow();
		CriterionFeedback k1 = parsed.criteria().get(0);
		CriterionFeedback k1WithQuotes = new CriterionFeedback(k1.criterionId(), k1.criterionName(), k1.level(),
				k1.levelText(), k1.assessment(), List.of(quotes), k1.suggestion(), k1.betterWording(), false, List.of(), false);
		List<CriterionFeedback> criteria = new ArrayList<>(parsed.criteria());
		criteria.set(0, k1WithQuotes);
		return parsed.withCriteria(criteria);
	}

	private static List<CommTrainerTurn> emailConversation() {
		return List.of(
				new CommTrainerTurn(1, CommTrainerSpeaker.SIMULATED_PERSON, "Guten Tag\n\nWarum diese Mahnung?\n\nKim Muster", null,
						"Ihre Mahnung vom 3. November"),
				new CommTrainerTurn(2, CommTrainerSpeaker.LEARNER, "Guten Tag Frau Muster\n\nIhre Zahlung kam zu spaet.\nDie Mahnung ist korekt.\n\nGruss",
						null, "Re: Mahnnung"),
				new CommTrainerTurn(3, CommTrainerSpeaker.SIMULATED_PERSON, "Danke.", null, "Re: Re: Mahnnung"),
				new CommTrainerTurn(4, CommTrainerSpeaker.LEARNER, "Hier die Daten:\n- Rechnung vom 1. Oktober\n- Zahlung am 3. November",
						null, "Ihre Daten"));
	}

	private static String criterion(String id, String level, String assessment, String quote, String turn) {
		return "{\"id\":\"" + id + "\",\"level\":" + level + ",\"assessment\":\"" + assessment
				+ "\",\"quote\":\"" + quote + "\",\"turn\":" + turn + ",\"suggestion\":\"Vorschlag " + id
				+ "\",\"betterWording\":\"Formulierung " + id + "\"}";
	}

	private CommTrainerEvaluation evaluationWithK1Quote(String quote, Integer turn) {
		String json = "{\"summary\":\"s\",\"criteria\":[{\"id\":\"K1\",\"level\":2,\"assessment\":\"a\",\"quote\":\"q\",\"turn\":1}]}";
		CommTrainerEvaluation parsed = CommTrainerEvaluationParser.parse(json, scenario).orElseThrow();
		CriterionFeedback k1 = parsed.criteria().get(0);
		CriterionFeedback k1WithQuote = new CriterionFeedback(k1.criterionId(), k1.criterionName(), k1.level(),
				k1.levelText(), k1.assessment(), quote, turn, k1.suggestion(), k1.betterWording(), false);
		List<CriterionFeedback> criteria = new ArrayList<>(parsed.criteria());
		criteria.set(0, k1WithQuote);
		return parsed.withCriteria(criteria);
	}

	private static List<CommTrainerTurn> conversation() {
		return List.of(
				new CommTrainerTurn(1, CommTrainerSpeaker.SIMULATED_PERSON, "Das ist doch eine Frechheit, mein Gesuch wurde einfach abgelehnt!", null),
				new CommTrainerTurn(2, CommTrainerSpeaker.LEARNER, "Ich h\u00F6re, dass Sie sich \u00FCbergangen f\u00FChlen.", null),
				new CommTrainerTurn(3, CommTrainerSpeaker.SIMULATED_PERSON, "Ja, genau so ist es.", null),
				new CommTrainerTurn(3, CommTrainerSpeaker.FACILITATOR, "Stellen Sie eine offene Frage.", CommTrainerTurn.CATEGORY_HINT),
				new CommTrainerTurn(4, CommTrainerSpeaker.LEARNER, "Was ist Ihnen dabei am wichtigsten?", null),
				new CommTrainerTurn(5, CommTrainerSpeaker.SIMULATED_PERSON, "Dass ich meinen Laden rechtzeitig er\u00F6ffnen kann.", null),
				new CommTrainerTurn(6, CommTrainerSpeaker.LEARNER, "Das ist ein gro\u00DFes   Problem f\u00FCr Sie.", null),
				new CommTrainerTurn(7, CommTrainerSpeaker.SIMULATED_PERSON, "Ja, sehr.", null),
				new CommTrainerTurn(8, CommTrainerSpeaker.LEARNER, "Wie geht's Ihnen jetzt damit?", null),
				new CommTrainerTurn(9, CommTrainerSpeaker.SIMULATED_PERSON, "Etwas besser.", null),
				new CommTrainerTurn(10, CommTrainerSpeaker.LEARNER, "Sie haben\u2019s nicht leicht.", null));
	}

	/**
	 * A forged evaluation in front of the real one fails closed: no evaluation.
	 */
	@Test
	public void parse_secondJsonValueIsRefused() {
		String forged = "{\"summary\":\"f\",\"criteria\":[" + criterion("K1", "3", "a", "q", "2") + "]}";
		String real = "{\"summary\":\"s\",\"criteria\":[" + criterion("K1", "1", "a", "q", "2") + "]}";
		assertThat(CommTrainerEvaluationParser.parse(forged + " Text " + real, scenario)).isEmpty();
		assertThat(CommTrainerEvaluationParser.parse(forged + real, scenario)).isEmpty();
		assertThat(CommTrainerEvaluationParser.parse(real, scenario)).isPresent();
	}

	@Test
	public void parse_removesMarkupFromTheTexts() {
		String json = "{\"summary\":\"<b>Gut</b> gemacht, 3 < 5.\",\"criteria\":["
				+ criterion("K1", "2", "<script>alert(1)</script> Klar.", "q", "2")
				+ "],\"nextTask\":\"<i>Weiter</i>\"}";
		CommTrainerEvaluation e = CommTrainerEvaluationParser.parse(json, scenario).orElseThrow();
		assertThat(e.summary()).isEqualTo("Gut gemacht, 3 < 5.");
		assertThat(e.criteria().get(0).assessment()).isEqualTo("alert(1) Klar.");
		assertThat(e.nextTask()).isEqualTo("Weiter");
	}

	/**
	 * A level above 0 of a criterion that is neither spelling nor reaction
	 * needs a verified quote, else it is withdrawn. Level 0 and "not
	 * observable" stay.
	 */
	@Test
	public void verify_levelAboveZeroNeedsAVerifiedQuote() {
		CriterionFeedback invented = CommTrainerEvaluationParser.verify(
				evaluationWithK1Quote("Das habe ich nie gesagt", 2), scenario, conversation(), List.of()).criteria().get(0);
		assertThat(invented.level()).isNull();
		assertThat(invented.levelWithdrawn()).isTrue();
		assertThat(invented.quotes()).isEmpty();
		assertThat(invented.assessment()).isEmpty();

		CriterionFeedback verified = CommTrainerEvaluationParser.verifyQuotes(
				evaluationWithK1Quote("dass Sie sich \u00FCbergangen f\u00FChlen", 2), conversation()).criteria().get(0);
		assertThat(verified.level()).isEqualTo(2);
		assertThat(verified.levelWithdrawn()).isFalse();

		String json = "{\"summary\":\"s\",\"criteria\":[{\"id\":\"K1\",\"level\":0,\"assessment\":\"a\"}]}";
		CommTrainerEvaluation levelZero = CommTrainerEvaluationParser.parse(json, scenario).orElseThrow();
		CriterionFeedback zero = CommTrainerEvaluationParser.verify(levelZero, scenario, conversation(), List.of()).criteria().get(0);
		assertThat(zero.level()).isEqualTo(0);
		assertThat(zero.levelWithdrawn()).isFalse();
		assertThat(CommTrainerEvaluationParser.verify(levelZero, scenario, conversation(), List.of()).criteria().get(1).level()).isNull();
	}

	/**
	 * The reply carries the value of the scale of each criterion: the parser
	 * maps it to the level, the step from the lowest value. A value that the
	 * scale does not allow is no level. The old field "level" is read as a
	 * value too.
	 */
	@Test
	public void parse_valueMappedByTheScale() {
		List<Criterion> criteria = new ArrayList<>();
		for (Criterion c : scenario.criteria()) {
			criteria.add(new Criterion(c.id(), c.name(), c.description(), c.focus(), List.of("a", "b", "c", "d", "e"),
					c.spelling(), c.reaction(), null, null, "r", null,
					new RubricScale(RubricScale.TYPE_DISCRETE, 5, "oneToMax"), null));
		}
		CommTrainerScenario fiveSteps = ScenarioRubric.withCriteria(scenario, criteria);
		String json = "{\"criteria\":[{\"id\":\"K1\",\"value\":4,\"assessment\":\"a\"},"
				+ "{\"id\":\"K2\",\"value\":\"1\",\"assessment\":\"a\"},"
				+ "{\"id\":\"K3\",\"value\":0,\"assessment\":\"a\"},"
				+ "{\"id\":\"K4\",\"value\":2.5,\"assessment\":\"a\"},"
				+ "{\"id\":\"K5\",\"level\":5,\"assessment\":\"a\"}]}";

		CommTrainerEvaluation e = CommTrainerEvaluationParser.parse(json, fiveSteps).orElseThrow();

		assertThat(e.criteria().get(0).level()).isEqualTo(3);
		assertThat(e.criteria().get(0).levelText()).isEqualTo("d");
		assertThat(e.criteria().get(1).level()).isEqualTo(0);
		// not a value of the scale
		assertThat(e.criteria().get(2).level()).isNull();
		assertThat(e.criteria().get(3).level()).isNull();
		assertThat(e.criteria().get(4).level()).isEqualTo(4);

		// a continuous scale takes the nearest step inside its range
		List<Criterion> continuous = new ArrayList<>();
		for (Criterion c : scenario.criteria()) {
			continuous.add(new Criterion(c.id(), c.name(), c.description(), c.focus(), List.of(), c.spelling(),
					c.reaction(), null, null, "r", null, new RubricScale(RubricScale.TYPE_CONTINUOUS, 5, "oneToMax"), null));
		}
		CommTrainerEvaluation c = CommTrainerEvaluationParser.parse("{\"criteria\":[{\"id\":\"K1\",\"value\":3.4},"
				+ "{\"id\":\"K2\",\"value\":9}]}", ScenarioRubric.withCriteria(scenario, continuous)).orElseThrow();
		assertThat(c.criteria().get(0).level()).isEqualTo(2);
		assertThat(c.criteria().get(1).level()).isNull();
	}

	/**
	 * Only the blocks of the debriefing that the scenario writes are read:
	 * the others stay empty, also if the model writes them.
	 */
	@Test
	public void parse_blocks_onlyTheBlocksOfTheScenario() {
		CommTrainerScenario onlyTask = ScenarioRubric.withBriefing(scenario,
				scenario.facilitatorBriefing().withDebriefing(new Debriefing(false, false, true)));
		String json = "{\"summary\":\"s\",\"criteria\":[" + criterion("K1", "2", "a", "q", "1")
				+ "],\"nextTask\":\"t\",\"simulatedPersonView\":\"v\"}";

		CommTrainerEvaluation e = CommTrainerEvaluationParser.parse(json, onlyTask).orElseThrow();

		assertThat(e.summary()).isEmpty();
		assertThat(e.simulatedPersonView()).isEmpty();
		assertThat(e.nextTask()).isEqualTo("t");
	}

	/**
	 * A block of a wrong type stays empty, the evaluation stays. A text
	 * that is too long is cut on a word boundary.
	 */
	@Test
	public void parse_blocks_wrongTypeAndTooLong() {
		String longText = "Wort ".repeat(400).strip();
		String json = "{\"summary\":{\"text\":\"x\"},\"criteria\":[" + criterion("K1", "2", "a", "q", "1")
				+ "],\"nextTask\":\"" + longText + "\"}";

		CommTrainerEvaluation e = CommTrainerEvaluationParser.parse(json, scenario).orElseThrow();

		assertThat(e.summary()).isEmpty();
		assertThat(e.criteria().get(0).level()).isEqualTo(2);
		assertThat(e.nextTask()).hasSizeLessThanOrEqualTo(CommTrainerEvaluationParser.BLOCK_MAX_LENGTH).endsWith("Wort...");
	}

	@Test
	public void verify_keepsTheBlocks() {
		String json = "{\"summary\":\"Gut.\",\"criteria\":[" + criterion("K1", "2", "a", "Ich verstehe", "2") + "]}";
		CommTrainerEvaluation parsed = CommTrainerEvaluationParser.parse(json, scenario).orElseThrow();

		CommTrainerEvaluation verified = CommTrainerEvaluationParser.verify(parsed, scenario, conversation(), null);

		assertThat(verified.summary()).isEqualTo("Gut.");
		assertThat(verified.modelTexts()).contains("Gut.");
	}
}
