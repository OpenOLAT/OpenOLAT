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
package org.olat.modules.commtrainer.ui;

import java.math.BigDecimal;
import java.util.List;

import org.olat.core.gui.translator.Translator;
import org.olat.modules.ModuleConfiguration;
import org.olat.modules.commtrainer.CommTrainerConfig;
import org.olat.modules.commtrainer.manager.CommTrainerPoints;
import org.olat.modules.commtrainer.manager.CommTrainerScoring;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation;
import org.olat.modules.commtrainer.model.CommTrainerRun;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;

/**
 * The score of one evaluated conversation at the top of its evaluation: the
 * score of the maximum of the course element, passed or not passed with a
 * cut value, the correction of a coach and the notice that the AI gave the
 * score. Only with the score on.
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerScoreView {

	private final String scoreText;
	private final Boolean passed;
	private final String passedText;
	private final String correctedText;
	private final String aiNotice;

	private CommTrainerScoreView(String scoreText, Boolean passed, String passedText, String correctedText,
			String aiNotice) {
		this.scoreText = scoreText;
		this.passed = passed;
		this.passedText = passedText;
		this.correctedText = correctedText;
		this.aiNotice = aiNotice;
	}

	/**
	 * The score of the conversation that just ended, with the points of the AI.
	 *
	 * @return The view, <code>null</code> without the score on or without evaluation
	 */
	public static CommTrainerScoreView ofEvaluation(ModuleConfiguration config, List<Criterion> criteria,
			CommTrainerEvaluation evaluation, Translator translator) {
		if (!CommTrainerScoring.isScoring(config) || evaluation == null || criteria == null) {
			return null;
		}
		Float score = CommTrainerScoring.score(config, CommTrainerPoints.sum(criteria, evaluation), criteria);
		return of(config, score, null, translator);
	}

	/**
	 * The score of a stored run, with the correction of a coach if there is one.
	 *
	 * @param criteria The criteria of the copy of the scenario of the run
	 * @return The view, <code>null</code> without the score on or for a run without score
	 */
	public static CommTrainerScoreView ofRun(ModuleConfiguration config, CommTrainerRun run, List<Criterion> criteria,
			Translator translator) {
		if (!CommTrainerScoring.isScoring(config) || !CommTrainerScoring.hasScore(run)) {
			return null;
		}
		Float score = CommTrainerScoring.score(config, CommTrainerScoring.effectivePoints(run), criteria);
		Float aiScore = null;
		BigDecimal corrected = run.getCorrectedPoints();
		if (corrected != null && run.getPoints() != null && corrected.compareTo(run.getPoints()) != 0) {
			aiScore = CommTrainerScoring.score(config, run.getPoints(), criteria);
		}
		return of(config, score, aiScore, translator);
	}

	private static CommTrainerScoreView of(ModuleConfiguration config, Float score, Float aiScore, Translator translator) {
		if (score == null) {
			return null;
		}
		Object max = config.get(CommTrainerConfig.CONFIG_KEY_SCORE_MAX);
		String maxText = max instanceof Float maxScore ? CommTrainerScoring.formatScore(maxScore) : "-";
		String scoreText = translator.translate("evaluation.score", CommTrainerScoring.formatScore(score), maxText);
		Boolean passed = CommTrainerScoring.passed(config, score);
		String passedText = passed == null ? null
				: translator.translate(passed.booleanValue() ? "evaluation.score.passed" : "evaluation.score.failed");
		String correctedText = aiScore == null ? null : translator.translate("evaluation.score.corrected",
				CommTrainerScoring.formatScore(score), CommTrainerScoring.formatScore(aiScore));
		String aiNotice = translator.translate("evaluation.score.ai");
		return new CommTrainerScoreView(scoreText, passed, passedText, correctedText, aiNotice);
	}

	/**
	 * @return "Score: x of y"
	 */
	public String getScoreText() {
		return scoreText;
	}

	/**
	 * @return true for passed, false for not passed, <code>null</code> without a cut value
	 */
	public Boolean getPassed() {
		return passed;
	}

	public boolean isPassed() {
		return passed != null && passed.booleanValue();
	}

	/**
	 * @return "Passed" or "Not passed", <code>null</code> without a cut value
	 */
	public String getPassedText() {
		return passedText;
	}

	/**
	 * @return The correction of a coach next to the score of the AI,
	 *         <code>null</code> without a correction
	 */
	public String getCorrectedText() {
		return correctedText;
	}

	/**
	 * @return The notice that the AI gave the score and a coach can correct it
	 */
	public String getAiNotice() {
		return aiNotice;
	}
}
