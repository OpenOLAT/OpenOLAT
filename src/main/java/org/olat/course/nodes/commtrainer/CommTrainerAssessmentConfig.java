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

import org.olat.course.assessment.handler.ModuleAssessmentConfig;
import org.olat.course.nodes.CourseNode;
import org.olat.modules.commtrainer.manager.CommTrainerScoring;

/**
 * The course element "Communication Trainer" counts the finished
 * conversations as attempts and sets the status done itself, as the course
 * element "Form" does. With a score (tab "Grading") it gives the score of the
 * best run and, with a cut value, passed, as the course element "Task" with
 * a rubric. A maximum number of attempts is optional. Without score and
 * without a maximum of attempts the course element is not assessable: it
 * only has its attempts and its status.
 *
 * Initial date: 2026-12-13<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerAssessmentConfig extends ModuleAssessmentConfig {

	public CommTrainerAssessmentConfig(CourseNode courseNode) {
		super(courseNode, courseNode.getModuleConfiguration());
	}

	/**
	 * @return true with a score or a maximum of attempts: the coach sees
	 *         the course element in the assessment tool and can reset the
	 *         attempts there
	 */
	@Override
	public boolean isAssessable() {
		return CommTrainerScoring.isScoring(config) || CommTrainerScoring.getMaxAttempts(config) > 0;
	}

	@Override
	public boolean ignoreInCourseAssessment() {
		return !isAssessable() || super.ignoreInCourseAssessment();
	}

	@Override
	public Mode getScoreMode() {
		return CommTrainerScoring.isScoring(config) ? Mode.setByNode : Mode.none;
	}

	@Override
	public Mode getPassedMode() {
		return CommTrainerScoring.getCutValue(config) != null ? Mode.setByNode : Mode.none;
	}

	@Override
	public Mode getCompletionMode() {
		return Mode.setByNode;
	}

	@Override
	public boolean hasAttempts() {
		return true;
	}

	@Override
	public boolean hasMaxAttempts() {
		return CommTrainerScoring.getMaxAttempts(config) > 0;
	}

	@Override
	public Integer getMaxAttempts() {
		int max = CommTrainerScoring.getMaxAttempts(config);
		return max > 0 ? Integer.valueOf(max) : null;
	}

	@Override
	public boolean hasStatus() {
		return true;
	}

	/**
	 * @return true: the score of the AI is shown to the participant at once,
	 *         as the score of a test
	 */
	@Override
	public Boolean getInitialUserVisibility(boolean done, boolean coachCanNotEdit) {
		return Boolean.TRUE;
	}

	/**
	 * @return true: the coach can change the attempts and write the comment
	 *         for the participant in the assessment form, with a score also
	 *         the score. The next stored run sets the score of the best run
	 *         again.
	 */
	@Override
	public boolean isEditable() {
		return true;
	}

	/**
	 * @return true: the comment is the feedback of the coach to the
	 *         participant, also on a course element without score
	 */
	@Override
	public boolean hasComment() {
		return true;
	}

	@Override
	public boolean isBulkEditable() {
		return false;
	}

	/**
	 * @return true: the assessment of a participant shows the runs that the
	 *         coach may see, with the correction of the points
	 */
	@Override
	public boolean hasEditableDetails() {
		return true;
	}
}
