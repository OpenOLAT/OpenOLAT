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
package org.olat.modules.commtrainer;

import org.olat.modules.commtrainer.manager.CommTrainerScoring;
import org.olat.modules.commtrainer.manager.InstructionGeneration;
import org.olat.modules.commtrainer.manager.ScenarioResolver;
import org.olat.modules.commtrainer.manager.ScenarioRubric;
import org.olat.modules.commtrainer.model.CommTrainerCoachAccess;

/**
 * The keys of the Communication Trainer in a <code>ModuleConfiguration</code>.
 * The host stores the configuration, in a course the course element
 * "Communication Trainer". The values of the keys are stored in existing
 * configurations and must never change.
 * <p>
 * The keys of the score are the keys of the course element "Assessment"
 * (<code>MSCourseNode</code>) with the same values: the tab "Score" of the
 * course element and the assessment of the course read them.
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public final class CommTrainerConfig {

	/** The type of the course element, also the key of the conversations in the user session */
	public static final String TYPE = "commtrainer";
	/** The scenario as canonical JSON, see {@link ScenarioResolver} */
	public static final String CONFIG_KEY_SCENARIO = "scenario";
	/** The version of the stored scenario, raised by each save */
	public static final String CONFIG_KEY_SCENARIO_VERSION = "scenarioVersion";
	/** The SHA-256 of the JSON of the stored scenario */
	public static final String CONFIG_KEY_SCENARIO_HASH = "scenarioHash";
	/** The soft key of the form with the rubric of the evaluation */
	public static final String CONFIG_KEY_FORM_SOFTKEY = "formSoftkey";
	/** The soft key of the form whose rubric the stored scenario copied */
	public static final String CONFIG_KEY_RUBRIC_SOFTKEY = "rubricSoftkey";
	/** The hash of the rubric that the stored scenario copied, see {@link ScenarioRubric#hash(java.util.List)} */
	public static final String CONFIG_KEY_RUBRIC_HASH = "rubricHash";
	/**
	 * The record of the generated instructions of the stored scenario, see
	 * {@link InstructionGeneration}. The instructions themselves are not stored.
	 */
	public static final String CONFIG_KEY_INSTRUCTIONS = "instructionsGeneration";
	/**
	 * What the coaches see of a new run, the name of a
	 * {@link CommTrainerCoachAccess}. A run takes the value at its end; a
	 * later change never changes a stored run. With a score the access is
	 * at least the evaluation, see {@link CommTrainerScoring#coachAccess(org.olat.modules.ModuleConfiguration)}.
	 */
	public static final String CONFIG_KEY_COACH_ACCESS = "coachAccess";
	/** The default of {@link #CONFIG_KEY_COACH_ACCESS}: the run stays private */
	public static final String CONFIG_VALUE_COACH_ACCESS_DEFAULT = CommTrainerCoachAccess.PRIVATE.name();
	/**
	 * The maximum number of attempts of a participant, an integer; missing
	 * or 0 for no limit.
	 */
	public static final String CONFIG_KEY_MAX_ATTEMPTS = "maxAttempts";

	/** The score is on, a boolean (<code>MSCourseNode.CONFIG_KEY_HAS_SCORE_FIELD</code>) */
	public static final String CONFIG_KEY_HAS_SCORE_FIELD = "hasScoreField";
	/** The lowest score, a float (<code>MSCourseNode.CONFIG_KEY_SCORE_MIN</code>) */
	public static final String CONFIG_KEY_SCORE_MIN = "scoreMin";
	/** The highest score, a float (<code>MSCourseNode.CONFIG_KEY_SCORE_MAX</code>) */
	public static final String CONFIG_KEY_SCORE_MAX = "scoreMax";
	/** Passed is on, a boolean (<code>MSCourseNode.CONFIG_KEY_HAS_PASSED_FIELD</code>) */
	public static final String CONFIG_KEY_HAS_PASSED_FIELD = "hasPassedField";
	/** The cut value of passed, a float (<code>MSCourseNode.CONFIG_KEY_PASSED_CUT_VALUE</code>) */
	public static final String CONFIG_KEY_PASSED_CUT_VALUE = "passedCutValue";
	/** The sum or the average of the rubric (<code>MSCourseNode.CONFIG_KEY_SCORE_EVAL_FORM</code>) */
	public static final String CONFIG_KEY_SCORE_EVAL_FORM = "score.evaluation";
	/** The score is the sum of the rubric (<code>MSCourseNode.CONFIG_VALUE_SCORE_EVAL_FORM_SUM</code>) */
	public static final String CONFIG_VALUE_SCORE_EVAL_FORM_SUM = "score.evaluation.form.sum";
	/** The score is the average of the rubric (<code>MSCourseNode.CONFIG_VALUE_SCORE_EVAL_FORM_AVG</code>) */
	public static final String CONFIG_VALUE_SCORE_EVAL_FORM_AVG = "score.evaluation.form.avg";
	/** The scaling factor of the score (<code>MSCourseNode.CONFIG_KEY_EVAL_FORM_SCALE</code>) */
	public static final String CONFIG_KEY_EVAL_FORM_SCALE = "evaluation.form.scale";

	private CommTrainerConfig() {
		//
	}
}
