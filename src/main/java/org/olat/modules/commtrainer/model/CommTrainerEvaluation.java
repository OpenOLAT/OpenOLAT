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
package org.olat.modules.commtrainer.model;

import java.util.ArrayList;
import java.util.List;

/**
 * The evaluation of a Communication Trainer conversation by the Facilitator: one
 * feedback per criterion of the scenario, in the order of the scenario, and
 * the fixed blocks of the debriefing: the summary, how it came across to the
 * Simulated person and the task for the next conversation. There is no
 * global grade: the points of a run follow from the levels of the criteria,
 * see <code>CommTrainerPoints</code>.
 * <p>
 * Built by <code>CommTrainerEvaluationParser</code>. The text fields are never
 * <code>null</code>; a block that the course element does not write is
 * <code>""</code>.
 *
 * @param summary The summary, 2 or 3 sentences
 * @param criteria One feedback per criterion of the scenario, in scenario order
 * @param nextTask The task for the next conversation, one sentence
 * @param simulatedPersonView How the conversation came across to the
 *        Simulated person, in the first person
 *
 * Initial date: 2026-11-19<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public record CommTrainerEvaluation(String summary, List<CriterionFeedback> criteria, String nextTask,
		String simulatedPersonView) {

	public CommTrainerEvaluation {
		summary = summary == null ? "" : summary;
		criteria = criteria == null ? List.of() : List.copyOf(criteria);
		nextTask = nextTask == null ? "" : nextTask;
		simulatedPersonView = simulatedPersonView == null ? "" : simulatedPersonView;
	}

	/**
	 * @return The evaluation with other criteria and the same blocks
	 */
	public CommTrainerEvaluation withCriteria(List<CriterionFeedback> newCriteria) {
		return new CommTrainerEvaluation(summary, newCriteria, nextTask, simulatedPersonView);
	}

	/**
	 * @return All texts that the model wrote and the Learner sees: the
	 *         blocks and per criterion the assessment, the quotes, the
	 *         suggestion, the better wording and the findings. Not the names
	 *         and level texts of the scenario.
	 */
	public List<String> modelTexts() {
		List<String> texts = new ArrayList<>();
		add(texts, summary);
		add(texts, nextTask);
		add(texts, simulatedPersonView);
		for (CriterionFeedback feedback : criteria) {
			if (feedback == null) {
				continue;
			}
			add(texts, feedback.assessment());
			add(texts, feedback.suggestion());
			add(texts, feedback.betterWording());
			for (Quote quote : feedback.quotes()) {
				add(texts, quote.text());
			}
			for (SpellingFinding finding : feedback.findings()) {
				add(texts, finding.wrong());
				add(texts, finding.correct());
			}
		}
		return texts;
	}

	private static void add(List<String> texts, String text) {
		if (text != null && !text.isEmpty()) {
			texts.add(text);
		}
	}

	/**
	 * The feedback for one criterion.
	 * <p>
	 * The quotes: at most 2, in the order of the model. The methods
	 * {@link #quote()}, {@link #turn()} and {@link #quoteVerified()} give the
	 * first quote.
	 * <p>
	 * A spelling criterion (<code>CommTrainerScenario.Criterion.spelling</code>)
	 * has findings: the errors that the model reported. After
	 * <code>CommTrainerEvaluationParser.verify</code> each finding is verified and
	 * has its turn, and the level follows the number of verified findings.
	 * <p>
	 * A reaction criterion (<code>CommTrainerScenario.Criterion.reaction</code>)
	 * has the turn of the event, <code>eventTurn</code>. If the model gave a
	 * level above the lowest without a verified quote from a Learner turn after the
	 * event, the level is withdrawn: <code>level</code> is <code>null</code>,
	 * <code>levelWithdrawn</code> is <code>true</code> and the texts that rest
	 * on the missing evidence (assessment, quotes, suggestion, better wording)
	 * are empty. The same applies to any level when the event is in a turn of
	 * the Simulated person after the last Learner turn: the Learner had no
	 * chance to react, see <code>CommTrainerEvaluationParser.eventAfterLastLearnerTurn</code>.
	 * <p>
	 * A spelling criterion has no assessment, quotes, suggestion and better
	 * wording after <code>CommTrainerEvaluationParser.verify</code>: the findings
	 * are its evidence.
	 *
	 * @param criterionId The id of the criterion in the scenario, for example <code>K1</code>
	 * @param criterionName The name of the criterion from the scenario
	 * @param level The level, 0 for the lowest value of the scale of the
	 *        criterion, <code>null</code> means "not observable"
	 *        or, with <code>levelWithdrawn</code>, "not rated"
	 * @param levelText The level text of the scenario for this level, or <code>""</code>
	 * @param assessment A short assessment
	 * @param quotes The quotes of the Learner, 0 to 2, never <code>null</code>
	 * @param suggestion An improvement suggestion
	 * @param betterWording An alternative wording
	 * @param spelling <code>true</code> for a spelling criterion
	 * @param findings The spelling findings, empty for a criterion that is not
	 *        a spelling criterion, never <code>null</code>
	 * @param levelWithdrawn <code>true</code> if Java withdrew the level of a
	 *        reaction criterion because no quote after the event supports it
	 * @param reaction <code>true</code> for a reaction criterion
	 * @param eventTurn The number of the turn of the Simulated person with the
	 *        event of a reaction criterion, as the model gave it, or
	 *        <code>null</code>
	 */
	public record CriterionFeedback(String criterionId, String criterionName, Integer level, String levelText,
			String assessment, List<Quote> quotes, String suggestion, String betterWording, boolean spelling,
			List<SpellingFinding> findings, boolean levelWithdrawn, boolean reaction, Integer eventTurn) {

		public CriterionFeedback {
			quotes = quotes == null ? List.of() : List.copyOf(quotes);
			findings = findings == null ? List.of() : List.copyOf(findings);
		}

		/**
		 * A feedback of a criterion that is not a reaction criterion.
		 */
		public CriterionFeedback(String criterionId, String criterionName, Integer level, String levelText,
				String assessment, List<Quote> quotes, String suggestion, String betterWording, boolean spelling,
				List<SpellingFinding> findings, boolean levelWithdrawn) {
			this(criterionId, criterionName, level, levelText, assessment, quotes, suggestion, betterWording, spelling,
					findings, levelWithdrawn, false, null);
		}

		/**
		 * A feedback with at most one quote, without findings: the form of the
		 * feedback before the second quote and the spelling findings.
		 *
		 * @param quote The quote, <code>""</code> or <code>null</code> for none
		 * @param turn The turn of the quote, or <code>null</code>
		 * @param quoteVerified <code>true</code> if Java found the quote in a
		 *        Learner turn
		 */
		public CriterionFeedback(String criterionId, String criterionName, Integer level, String levelText,
				String assessment, String quote, Integer turn, String suggestion, String betterWording,
				boolean quoteVerified) {
			this(criterionId, criterionName, level, levelText, assessment, singleQuote(quote, turn, quoteVerified),
					suggestion, betterWording, false, List.of(), false);
		}

		private static List<Quote> singleQuote(String quote, Integer turn, boolean verified) {
			if ((quote == null || quote.isEmpty()) && turn == null) {
				return List.of();
			}
			return List.of(new Quote(quote == null ? "" : quote, turn, verified));
		}

		/**
		 * @return The text of the first quote, <code>""</code> without quote
		 */
		public String quote() {
			return quotes.isEmpty() ? "" : quotes.get(0).text();
		}

		/**
		 * @return The turn of the first quote, <code>null</code> without quote
		 *         or for a quote that is not verified
		 */
		public Integer turn() {
			return quotes.isEmpty() ? null : quotes.get(0).turn();
		}

		/**
		 * @return <code>true</code> if Java found the first quote in a Learner
		 *         turn
		 */
		public boolean quoteVerified() {
			return !quotes.isEmpty() && quotes.get(0).verified();
		}
	}

	/**
	 * One quote of the Learner as evidence for a criterion.
	 *
	 * @param text The quote. A verified quote is the passage of the Learner
	 *        without the quote marks of the model, shortened to the word
	 *        limit of the parser. An unverified quote is the text of the model.
	 * @param turn The number of the Learner turn with the quote, or
	 *        <code>null</code>
	 * @param verified <code>true</code> if Java found the quote in a Learner turn
	 */
	public record Quote(String text, Integer turn, boolean verified) {

		public Quote {
			text = text == null ? "" : text;
		}
	}

	/**
	 * One spelling, grammar or punctuation error of the Learner.
	 *
	 * @param wrong The wrong word or phrase as the Learner wrote it
	 * @param correct The correct form
	 * @param turn The number of the Learner turn with the wrong form,
	 *        <code>null</code> before the verification
	 */
	public record SpellingFinding(String wrong, String correct, Integer turn) {

		public SpellingFinding {
			wrong = wrong == null ? "" : wrong;
			correct = correct == null ? "" : correct;
		}
	}
}
