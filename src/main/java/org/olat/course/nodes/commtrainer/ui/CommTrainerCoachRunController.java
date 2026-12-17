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
package org.olat.course.nodes.commtrainer.ui;

import java.util.List;

import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.Component;
import org.olat.core.gui.components.link.Link;
import org.olat.core.gui.components.link.LinkFactory;
import org.olat.core.gui.components.segmentedview.SegmentViewComponent;
import org.olat.core.gui.components.segmentedview.SegmentViewEvent;
import org.olat.core.gui.components.segmentedview.SegmentViewFactory;
import org.olat.core.gui.components.stack.TooledStackedPanel;
import org.olat.core.gui.components.velocity.VelocityContainer;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.control.controller.BasicController;
import org.olat.core.gui.control.generic.dtabs.Activateable2;
import org.olat.core.util.Util;
import org.olat.core.id.context.ContextEntry;
import org.olat.core.id.context.StateEntry;
import org.olat.core.util.resource.OresHelper;
import org.olat.course.assessment.CourseAssessmentService;
import org.olat.course.assessment.ui.tool.AssessmentCourseNodeController;
import org.olat.course.assessment.ui.tool.AssessmentCourseNodeOverviewController;
import org.olat.course.assessment.ui.tool.AssessmentEventToState;
import org.olat.course.nodes.CommTrainerCourseNode;
import org.olat.course.nodes.CourseNodeSegmentPrefs;
import org.olat.course.nodes.CourseNodeSegmentPrefs.CourseNodeSegment;
import org.olat.course.nodes.commtrainer.CommTrainerCourseAssessmentService;
import org.olat.course.run.userview.UserCourseEnvironment;
import org.olat.modules.commtrainer.CommTrainerRunContext;
import org.olat.modules.commtrainer.ui.CommTrainerRunController;
import org.olat.modules.commtrainer.ui.CommTrainerRunListController;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The view of a coach, an owner or an administrator of the course: the
 * segments "Overview", "Participants" and "Preview", as the course element
 * "Video task".
 * <ul>
 * <li>Overview: the standard statistics of the course assessment.</li>
 * <li>Participants: the list of the course assessment with the attempts
 * (finished conversations), the status, with the score the score and
 * passed, and the number of the runs that the coaches may see
 * ({@link CommTrainerIdentityListController}). The details of a
 * participant list these runs ({@link CommTrainerRunListController}): the
 * evaluation for the access evaluation and conversation, the conversation
 * and the audio only for the access conversation. Private runs only as a
 * number.</li>
 * <li>Preview: the view of a Learner. A conversation there counts no attempt
 * and changes no status.</li>
 * </ul>
 *
 * Initial date: 2026-12-13<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerCoachRunController extends BasicController implements Activateable2 {

	private static final String ORES_TYPE_OVERVIEW = "Overview";
	private static final String ORES_TYPE_PARTICIPANTS = "Participants";
	private static final String ORES_TYPE_PREVIEW = "Preview";

	private final Link overviewLink;
	private final Link participantsLink;
	private final Link previewLink;

	private final VelocityContainer mainVC;
	private final CourseNodeSegmentPrefs segmentPrefs;
	private final SegmentViewComponent segmentView;
	private final TooledStackedPanel participantsPanel;

	private final CommTrainerCourseNode courseNode;
	private final UserCourseEnvironment userCourseEnv;

	private final AssessmentCourseNodeOverviewController overviewCtrl;
	private final AssessmentEventToState assessmentEventToState;
	private AssessmentCourseNodeController participantsCtrl;
	private CommTrainerRunController previewCtrl;

	@Autowired
	private CourseAssessmentService courseAssessmentService;
	@Autowired
	private CommTrainerCourseAssessmentService courseAssessment;

	public CommTrainerCoachRunController(UserRequest ureq, WindowControl wControl, UserCourseEnvironment userCourseEnv,
			CommTrainerCourseNode courseNode) {
		super(ureq, wControl, Util.createPackageTranslator(CommTrainerRunController.class, ureq.getLocale()));
		this.courseNode = courseNode;
		this.userCourseEnv = userCourseEnv;

		mainVC = createVelocityContainer("comm_trainer_segments");
		segmentPrefs = new CourseNodeSegmentPrefs(userCourseEnv.getCourseEnvironment().getCourseGroupManager().getCourseEntry());
		segmentView = SegmentViewFactory.createSegmentView("segments", mainVC, this);

		WindowControl swControl = addToHistory(ureq, OresHelper.createOLATResourceableType(ORES_TYPE_OVERVIEW), null);
		overviewCtrl = courseAssessmentService.getCourseNodeOverviewController(ureq, swControl, courseNode, userCourseEnv,
				false, false, false);
		listenTo(overviewCtrl);
		assessmentEventToState = new AssessmentEventToState(overviewCtrl);
		overviewLink = LinkFactory.createLink("segment.overview", mainVC, this);
		overviewLink.setElementCssClass("o_sel_commtrainer_overview");
		segmentView.addSegment(overviewLink, true);

		participantsPanel = new TooledStackedPanel("participantsPanel", getTranslator(), this);
		participantsPanel.setToolbarAutoEnabled(false);
		participantsPanel.setToolbarEnabled(false);
		participantsPanel.setShowCloseLink(true, false);
		participantsPanel.setCssClass("o_segment_toolbar o_block_top");
		participantsLink = LinkFactory.createLink("segment.participants", mainVC, this);
		participantsLink.setElementCssClass("o_sel_commtrainer_participants");
		segmentView.addSegment(participantsLink, false);

		previewLink = LinkFactory.createLink("segment.preview", mainVC, this);
		previewLink.setElementCssClass("o_sel_commtrainer_preview");
		segmentView.addSegment(previewLink, false);

		doOpenPreferredSegment(ureq);
		putInitialPanel(mainVC);
	}

	@Override
	public void activate(UserRequest ureq, List<ContextEntry> entries, StateEntry state) {
		if (entries == null || entries.isEmpty()) {
			return;
		}
		String type = entries.get(0).getOLATResourceable().getResourceableTypeName();
		if (ORES_TYPE_OVERVIEW.equalsIgnoreCase(type)) {
			doOpenOverview(ureq, true);
		} else if (ORES_TYPE_PARTICIPANTS.equalsIgnoreCase(type)) {
			List<ContextEntry> subEntries = entries.subList(1, entries.size());
			doOpenParticipants(ureq, true).activate(ureq, subEntries, entries.get(0).getTransientState());
		} else if (ORES_TYPE_PREVIEW.equalsIgnoreCase(type)) {
			doOpenPreview(ureq, true);
		}
	}

	@Override
	protected void event(UserRequest ureq, Component source, Event event) {
		if (source == segmentView && event instanceof SegmentViewEvent sve) {
			Component clickedLink = mainVC.getComponent(sve.getComponentName());
			if (clickedLink == overviewLink) {
				doOpenOverview(ureq, true);
			} else if (clickedLink == participantsLink) {
				doOpenParticipants(ureq, true);
			} else if (clickedLink == previewLink) {
				doOpenPreview(ureq, true);
			}
		}
	}

	@Override
	protected void event(UserRequest ureq, Controller source, Event event) {
		if (assessmentEventToState.handlesEvent(source, event)) {
			doOpenParticipants(ureq, true).activate(ureq, null, assessmentEventToState.getState(event));
		}
		super.event(ureq, source, event);
	}

	private void doOpenPreferredSegment(UserRequest ureq) {
		CourseNodeSegment segment = segmentPrefs.getSegment(ureq);
		if (CourseNodeSegment.participants == segment) {
			doOpenParticipants(ureq, false);
		} else if (CourseNodeSegment.preview == segment) {
			doOpenPreview(ureq, false);
		} else {
			doOpenOverview(ureq, false);
		}
	}

	private void doOpenOverview(UserRequest ureq, boolean saveSegmentPref) {
		overviewCtrl.reload();
		addToHistory(ureq, overviewCtrl);
		mainVC.put("segmentCmp", overviewCtrl.getInitialComponent());
		segmentView.select(overviewLink);
		segmentPrefs.setSegment(ureq, CourseNodeSegment.overview, segmentView, saveSegmentPref);
	}

	private Activateable2 doOpenParticipants(UserRequest ureq, boolean saveSegmentPref) {
		if (participantsCtrl == null) {
			WindowControl swControl = addToHistory(ureq, OresHelper.createOLATResourceableType(ORES_TYPE_PARTICIPANTS), null);
			participantsCtrl = courseAssessmentService.getCourseNodeRunController(ureq, swControl, participantsPanel,
					courseNode, userCourseEnv);
			listenTo(participantsCtrl);
			participantsCtrl.activate(ureq, null, null);
			participantsPanel.pushController(translate("segment.participants"), participantsCtrl);
		} else {
			participantsCtrl.reload(ureq);
		}
		addToHistory(ureq, participantsCtrl);
		mainVC.put("segmentCmp", participantsPanel);
		segmentView.select(participantsLink);
		segmentPrefs.setSegment(ureq, CourseNodeSegment.participants, segmentView, saveSegmentPref);
		return participantsCtrl;
	}

	/**
	 * The view of a Learner, built new on each opening as in the course
	 * element "Video task". A running conversation of the coach stays in the
	 * user session and comes back.
	 */
	private void doOpenPreview(UserRequest ureq, boolean saveSegmentPref) {
		removeAsListenerAndDispose(previewCtrl);
		WindowControl swControl = addToHistory(ureq, OresHelper.createOLATResourceableType(ORES_TYPE_PREVIEW), null);
		CommTrainerRunContext runContext = courseAssessment.createRunContext(userCourseEnv, courseNode, true);
		previewCtrl = new CommTrainerRunController(ureq, swControl, runContext);
		listenTo(previewCtrl);
		mainVC.put("segmentCmp", previewCtrl.getInitialComponent());
		segmentView.select(previewLink);
		segmentPrefs.setSegment(ureq, CourseNodeSegment.preview, segmentView, saveSegmentPref);
	}
}
