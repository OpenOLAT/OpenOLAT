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
package org.olat.course.nodes.commtrainer;

import org.olat.core.gui.UserRequest;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.util.nodes.INode;
import org.olat.course.learningpath.FullyAssessedTrigger;
import org.olat.course.learningpath.LearningPathEditConfigs;
import org.olat.course.learningpath.LearningPathEditConfigsBuilder;
import org.olat.course.learningpath.LearningPathNodeHandler;
import org.olat.course.learningpath.model.ModuleLearningPathConfigs;
import org.olat.course.learningpath.ui.LearningPathNodeConfigController;
import org.olat.course.nodes.CourseNode;
import org.olat.modules.commtrainer.ui.CommTrainerRunController;
import org.olat.course.nodes.CommTrainerCourseNode;
import org.olat.modules.ModuleConfiguration;
import org.olat.modules.commtrainer.manager.CommTrainerScoring;
import org.olat.repository.RepositoryEntry;
import org.springframework.stereotype.Service;

/**
 * Learning path configuration of the course element "Communication Trainer": the
 * course element is done when the Learner has visited or confirmed it, or
 * when the Learner has finished a first conversation ("Training done", the
 * status done that the course element sets, as the course element "Form").
 * A new course element uses "Training done".
 *
 * Initial date: 2026-11-19<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
@Service
public class CommTrainerLearningPathNodeHandler implements LearningPathNodeHandler {

	private static final LearningPathEditConfigs EDIT_CONFIGS = editConfigs(false, false);
	private static final LearningPathEditConfigs SCORE_CONFIGS = editConfigs(true, false);
	private static final LearningPathEditConfigs SCORE_PASSED_CONFIGS = editConfigs(true, true);

	/**
	 * "Training done" is the status done after a finished conversation. The
	 * score and passed of the best run are criteria only if the course
	 * element gives them, as in the course element "Video task".
	 */
	private static LearningPathEditConfigs editConfigs(boolean score, boolean passed) {
		LearningPathEditConfigsBuilder builder = LearningPathEditConfigs.builder()
				.enableNodeVisited()
				.enableConfirmed()
				.enableStatusDone();
		if (score) {
			builder.enableScore();
		}
		if (passed) {
			builder.enablePassed();
		}
		// the bundle of the module: the course package has no i18n bundle of its own
		return builder.withTranslations(CommTrainerRunController.class)
					.withTriggerStatusDone("fully.assessed.trigger.status.done")
					.buildTranslations()
				.build();
	}

	/**
	 * @return The criteria that the configuration of the course element gives
	 */
	static LearningPathEditConfigs editConfigs(ModuleConfiguration config) {
		if (!CommTrainerScoring.isScoring(config)) {
			return EDIT_CONFIGS;
		}
		return CommTrainerScoring.getCutValue(config) != null ? SCORE_PASSED_CONFIGS : SCORE_CONFIGS;
	}

	@Override
	public String acceptCourseNodeType() {
		return CommTrainerCourseNode.TYPE;
	}

	@Override
	public boolean isSupported() {
		return true;
	}

	@Override
	public void updateDefaultConfigs(CourseNode courseNode, boolean newNode, INode parent) {
		getLearningPathConfigs(courseNode, newNode);
	}

	@Override
	public ModuleLearningPathConfigs getConfigs(CourseNode courseNode) {
		return getLearningPathConfigs(courseNode, false);
	}

	private ModuleLearningPathConfigs getLearningPathConfigs(CourseNode courseNode, boolean newNode) {
		ModuleLearningPathConfigs configs = new ModuleLearningPathConfigs(courseNode.getModuleConfiguration(), true);
		configs.updateDefaults(newNode, FullyAssessedTrigger.statusDone);
		return configs;
	}

	@Override
	public Controller createConfigEditController(UserRequest ureq, WindowControl wControl, RepositoryEntry courseEntry,
			CourseNode courseNode) {
		return new LearningPathNodeConfigController(ureq, wControl, courseEntry, courseNode,
				editConfigs(courseNode.getModuleConfiguration()));
	}

	@Override
	public LearningPathEditConfigs getEditConfigs() {
		return SCORE_PASSED_CONFIGS;
	}

	@Override
	public void onMigrated(CourseNode courseNode) {
		//
	}
}
