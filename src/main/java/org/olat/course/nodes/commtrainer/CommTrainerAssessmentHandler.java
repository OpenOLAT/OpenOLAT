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

import org.olat.core.CoreSpringFactory;
import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.stack.BreadcrumbPanel;
import org.olat.core.gui.components.stack.TooledStackedPanel;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.WindowControl;
import org.olat.course.assessment.handler.AssessmentConfig;
import org.olat.course.assessment.ui.tool.AssessmentCourseNodeController;
import org.olat.course.learningpath.LearningPathOnlyAssessmentHandler;
import org.olat.course.nodes.CommTrainerCourseNode;
import org.olat.course.nodes.CourseNode;
import org.olat.course.nodes.commtrainer.ui.CommTrainerIdentityListController;
import org.olat.course.run.userview.UserCourseEnvironment;
import org.olat.modules.assessment.ui.AssessmentToolContainer;
import org.olat.modules.assessment.ui.AssessmentToolSecurityCallback;
import org.olat.modules.commtrainer.ui.CommTrainerRunListController;
import org.olat.repository.RepositoryEntry;
import org.olat.repository.RepositoryEntryRef;
import org.springframework.stereotype.Service;

/**
 * The assessment of the course element "Communication Trainer": attempts,
 * status and, with the score on, the score and passed of the best run, see
 * {@link CommTrainerAssessmentConfig}.
 * The participant list adds the number of the runs that the coaches may see
 * ({@link CommTrainerIdentityListController}); the assessment of a
 * participant lists these runs ({@link CommTrainerRunListController}), as
 * the course element "Test" lists the test sessions.
 *
 * Initial date: 2026-12-13<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
@Service
public class CommTrainerAssessmentHandler extends LearningPathOnlyAssessmentHandler {

	@Override
	public String acceptCourseNodeType() {
		return CommTrainerCourseNode.TYPE;
	}

	@Override
	public AssessmentConfig getAssessmentConfig(RepositoryEntryRef courseEntry, CourseNode courseNode) {
		return new CommTrainerAssessmentConfig(courseNode);
	}

	@Override
	public Controller getDetailsEditController(UserRequest ureq, WindowControl wControl, BreadcrumbPanel stackPanel,
			CourseNode courseNode, UserCourseEnvironment coachCourseEnv,
			UserCourseEnvironment assessedUserCourseEnvironment) {
		CommTrainerCourseAssessmentService courseAssessment = CoreSpringFactory.getImpl(CommTrainerCourseAssessmentService.class);
		return new CommTrainerRunListController(ureq, wControl,
				assessedUserCourseEnvironment.getIdentityEnvironment().getIdentity(),
				courseAssessment.createRunContext(coachCourseEnv, courseNode, false),
				courseAssessment.coachRights(ureq, coachCourseEnv));
	}

	@Override
	public boolean hasCustomIdentityList() {
		return true;
	}

	@Override
	public AssessmentCourseNodeController getIdentityListController(UserRequest ureq, WindowControl wControl,
			TooledStackedPanel stackPanel, CourseNode courseNode, RepositoryEntry courseEntry,
			UserCourseEnvironment coachCourseEnv, AssessmentToolContainer toolContainer,
			AssessmentToolSecurityCallback assessmentCallback, boolean showTitle) {
		return new CommTrainerIdentityListController(ureq, wControl, stackPanel, courseEntry, courseNode,
				coachCourseEnv, toolContainer, assessmentCallback, showTitle);
	}
}
