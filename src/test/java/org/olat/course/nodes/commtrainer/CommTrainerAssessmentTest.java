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
package org.olat.course.nodes.commtrainer;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.Test;
import org.olat.course.assessment.handler.AssessmentConfig;
import org.olat.course.assessment.handler.AssessmentConfig.Mode;
import org.olat.course.learningpath.FullyAssessedTrigger;
import org.olat.course.learningpath.LearningPathEditConfigs;
import org.olat.course.learningpath.model.ModuleLearningPathConfigs;
import org.olat.course.nodes.CommTrainerCourseNode;
import org.olat.course.nodes.MSCourseNode;
import org.olat.modules.ModuleConfiguration;
import org.olat.modules.assessment.model.AssessmentEntryStatus;
import org.olat.modules.commtrainer.CommTrainerConfig;

/**
 * The assessment of the course element: attempts and status; with the score
 * on also the score of the best run and passed with a cut value, as the
 * course element "Task" with a rubric; a maximum of attempts. The learning
 * path criterion "Training done" is the status done that a finished
 * conversation sets; score and passed are criteria only with the score on.
 * Plain unit test.
 *
 * Initial date: 2026-12-13<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerAssessmentTest {

	@Test
	public void assessmentConfig_attemptsWithoutScoreAndPassed() {
		CommTrainerAssessmentHandler handler = new CommTrainerAssessmentHandler();
		assertThat(handler.acceptCourseNodeType()).isEqualTo(CommTrainerCourseNode.TYPE);
		AssessmentConfig config = handler.getAssessmentConfig(null, new CommTrainerCourseNode());

		assertThat(config.hasAttempts()).isTrue();
		assertThat(config.hasMaxAttempts()).isFalse();
		assertThat(config.getMaxAttempts()).isNull();
		assertThat(config.getCompletionMode()).isEqualTo(Mode.setByNode);
		assertThat(config.getScoreMode()).isEqualTo(Mode.none);
		assertThat(config.getPassedMode()).isEqualTo(Mode.none);
		assertThat(config.isAssessable()).isFalse();
		assertThat(config.ignoreInCourseAssessment()).isTrue();
		// the coach sets the attempts and writes the comment for the participant
		assertThat(config.isEditable()).isTrue();
		assertThat(config.hasComment()).isTrue();
		assertThat(config.hasStatus()).isTrue();
		// the details list the runs that the coach may see, the list counts them
		assertThat(config.hasEditableDetails()).isTrue();
		assertThat(handler.hasCustomIdentityList()).isTrue();
	}

	/**
	 * The score on: assessable with score, minimum and maximum from the
	 * configuration, passed only with a cut value, the score visible at once.
	 */
	@Test
	public void assessmentConfig_score() {
		CommTrainerCourseNode node = new CommTrainerCourseNode();
		ModuleConfiguration moduleConfig = node.getModuleConfiguration();
		moduleConfig.setBooleanEntry(MSCourseNode.CONFIG_KEY_HAS_SCORE_FIELD, true);
		moduleConfig.set(MSCourseNode.CONFIG_KEY_SCORE_MIN, Float.valueOf(0));
		moduleConfig.set(MSCourseNode.CONFIG_KEY_SCORE_MAX, Float.valueOf(18));
		AssessmentConfig config = new CommTrainerAssessmentHandler().getAssessmentConfig(null, node);

		assertThat(config.isAssessable()).isTrue();
		assertThat(config.ignoreInCourseAssessment()).isFalse();
		assertThat(config.getScoreMode()).isEqualTo(Mode.setByNode);
		assertThat(config.getMinScore()).isEqualTo(0f);
		assertThat(config.getMaxScore()).isEqualTo(18f);
		assertThat(config.getPassedMode()).isEqualTo(Mode.none);
		assertThat(config.getCutValue()).isNull();
		assertThat(config.isEditable()).isTrue();
		assertThat(config.hasFormEvaluation()).isFalse();
		assertThat(config.getInitialUserVisibility(false, true)).isTrue();

		moduleConfig.setBooleanEntry(MSCourseNode.CONFIG_KEY_HAS_PASSED_FIELD, true);
		moduleConfig.set(MSCourseNode.CONFIG_KEY_PASSED_CUT_VALUE, Float.valueOf(12));
		assertThat(config.getPassedMode()).isEqualTo(Mode.setByNode);
		assertThat(config.getCutValue()).isEqualTo(12f);
	}

	/**
	 * A maximum of attempts alone makes the course element assessable: the
	 * coach resets the attempts in the assessment tool.
	 */
	@Test
	public void assessmentConfig_maxAttempts() {
		CommTrainerCourseNode node = new CommTrainerCourseNode();
		node.getModuleConfiguration().setIntValue(CommTrainerConfig.CONFIG_KEY_MAX_ATTEMPTS, 3);
		AssessmentConfig config = new CommTrainerAssessmentHandler().getAssessmentConfig(null, node);

		assertThat(config.isAssessable()).isTrue();
		assertThat(config.hasMaxAttempts()).isTrue();
		assertThat(config.getMaxAttempts()).isEqualTo(3);
		assertThat(config.getScoreMode()).isEqualTo(Mode.none);
		assertThat(config.isEditable()).isTrue();
	}

	@Test
	public void learningPath_scoreAndPassedOnlyWithTheScore() {
		ModuleConfiguration moduleConfig = new ModuleConfiguration();
		assertThat(CommTrainerLearningPathNodeHandler.editConfigs(moduleConfig).isTriggerScore()).isFalse();
		assertThat(CommTrainerLearningPathNodeHandler.editConfigs(moduleConfig).isTriggerPassed()).isFalse();

		moduleConfig.setBooleanEntry(MSCourseNode.CONFIG_KEY_HAS_SCORE_FIELD, true);
		LearningPathEditConfigs score = CommTrainerLearningPathNodeHandler.editConfigs(moduleConfig);
		assertThat(score.isTriggerStatusDone()).isTrue();
		assertThat(score.isTriggerScore()).isTrue();
		assertThat(score.isTriggerPassed()).isFalse();

		moduleConfig.setBooleanEntry(MSCourseNode.CONFIG_KEY_HAS_PASSED_FIELD, true);
		moduleConfig.set(MSCourseNode.CONFIG_KEY_PASSED_CUT_VALUE, Float.valueOf(1));
		LearningPathEditConfigs passed = CommTrainerLearningPathNodeHandler.editConfigs(moduleConfig);
		assertThat(passed.isTriggerScore()).isTrue();
		assertThat(passed.isTriggerPassed()).isTrue();
		assertThat(passed.getTranslations()).isNotNull();
	}

	@Test
	public void learningPath_trainingDoneForANewCourseElement() {
		CommTrainerLearningPathNodeHandler handler = new CommTrainerLearningPathNodeHandler();
		// all criteria that the course element can give
		LearningPathEditConfigs edit = handler.getEditConfigs();
		assertThat(edit.isTriggerNodeVisited()).isTrue();
		assertThat(edit.isTriggerConfirmed()).isTrue();
		assertThat(edit.isTriggerStatusDone()).isTrue();
		assertThat(edit.isTriggerScore()).isTrue();
		assertThat(edit.isTriggerPassed()).isTrue();

		CommTrainerCourseNode node = new CommTrainerCourseNode();
		handler.updateDefaultConfigs(node, true, null);
		ModuleLearningPathConfigs configs = (ModuleLearningPathConfigs)handler.getConfigs(node);
		assertThat(configs.getFullyAssessedTrigger()).isEqualTo(FullyAssessedTrigger.statusDone);
		// the status done of the first finished conversation, not the visit
		assertThat(configs.isFullyAssessedOnStatus(AssessmentEntryStatus.done).isFullyAssessed()).isTrue();
		assertThat(configs.isFullyAssessedOnStatus(AssessmentEntryStatus.inProgress).isFullyAssessed()).isFalse();
		assertThat(configs.isFullyAssessedOnNodeVisited().isEnabled()).isFalse();
	}

	/**
	 * An existing course element keeps its criterion.
	 */
	@Test
	public void learningPath_existingCourseElementKeepsItsCriterion() {
		CommTrainerLearningPathNodeHandler handler = new CommTrainerLearningPathNodeHandler();
		CommTrainerCourseNode node = new CommTrainerCourseNode();
		new ModuleLearningPathConfigs(node.getModuleConfiguration(), true).setFullyAssessedTrigger(FullyAssessedTrigger.nodeVisited);

		handler.updateDefaultConfigs(node, false, null);

		ModuleLearningPathConfigs configs = (ModuleLearningPathConfigs)handler.getConfigs(node);
		assertThat(configs.getFullyAssessedTrigger()).isEqualTo(FullyAssessedTrigger.nodeVisited);
		assertThat(configs.isFullyAssessedOnNodeVisited().isFullyAssessed()).isTrue();
	}
}
