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
package org.olat.course.archiver;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.form.flexible.FormItem;
import org.olat.core.gui.components.form.flexible.FormItemContainer;
import org.olat.core.gui.components.form.flexible.elements.FormLink;
import org.olat.core.gui.components.form.flexible.impl.FormEvent;
import org.olat.core.gui.components.form.flexible.impl.elements.table.BooleanCellRenderer;
import org.olat.core.gui.components.form.flexible.impl.elements.table.DefaultFlexiColumnModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableColumnModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.SelectionEvent;
import org.olat.core.gui.components.form.flexible.impl.elements.table.StaticFlexiCellRenderer;
import org.olat.core.gui.components.link.Link;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.control.generic.closablewrapper.CloseableModalController;
import org.olat.core.id.OLATResourceable;
import org.olat.core.util.DateRange;
import org.olat.core.util.DateUtils;
import org.olat.course.CourseFactory;
import org.olat.course.ICourse;
import org.olat.course.archiver.NodeTableDataModel.NodeCols;
import org.olat.course.assessment.model.AssessmentNodeData;
import org.olat.course.nodes.CourseNode;
import org.olat.course.nodes.FOCourseNode;
import org.olat.modules.fo.Forum;
import org.olat.modules.fo.archiver.ForumReportExportResource;
import org.olat.modules.fo.archiver.ForumReportExportResource.ForumExportInfos;

/**
 * Extended GenericArchiveController for Forum specific actions and buttons like generating statistical reports
 * <p>
 * Initial date: Apr 17, 2023
 *
 * @author Sumit Kapoor, sumit.kapoor@frentix.com, <a href="https://www.frentix.com">https://www.frentix.com</a>
 */
public class ForumArchiveController extends GenericArchiveController {

	private static final String FORUM_REPORT_GENERATOR = "fo.report.generator";
	private static final String CMD_REPORT = "report";

	private FormLink reportButton;

	private ForumArchiveReportExportController forumArchiveReportExportCtrl;
	private CloseableModalController cmc;
	private List<CourseNode> courseNodes;

	/**
	 * Constructor for the assessment tool controller.
	 *
	 * @param ureq        The user request
	 * @param wControl    The window control
	 * @param ores        The resourceable of the course
	 * @param withOptions Allow to configure the archive options
	 * @param nodeTypes   The node types to export
	 */
	public ForumArchiveController(UserRequest ureq, WindowControl wControl, OLATResourceable ores, boolean withOptions, CourseNode nodeType) {
		super(ureq, wControl, ores, withOptions, nodeType);
	}

	@Override
	protected void initForm(FormItemContainer formLayout, Controller listener, UserRequest ureq) {
		super.initForm(formLayout, listener, ureq);
		reportButton = uifactory.addFormLink("fo.report", formLayout, Link.BUTTON);
		reportButton.setIconLeftCSS("o_icon o_icon_download");
		FormLink postsButton = (FormLink)formLayout.getFormComponent("archive");
		postsButton.setI18nKey("fo.download.posts");
		postsButton.setIconLeftCSS("o_icon o_icon_download");
	}
	
	@Override
	protected void initActionColumns(FlexiTableColumnModel columnsModel) {
		columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel("fo.download.posts", NodeCols.select.ordinal(), "select",
				new BooleanCellRenderer(new StaticFlexiCellRenderer(translate("fo.download.posts"), "select"), null)));
		columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel("fo.report", NodeCols.select.ordinal(), CMD_REPORT,
				new BooleanCellRenderer(new StaticFlexiCellRenderer(translate("fo.report"), CMD_REPORT), null)));
	}

	/**
	 * start exporting forum report by opening cmc for further export options
	 *
	 * @param ureq
	 */
	private void doStartExportReport(UserRequest ureq, List<CourseNode> nodes) {
		courseNodes = nodes;

		// show warning if no item was selected in the table
		if (courseNodes.isEmpty()) {
			showWarning("warning.atleast.node");
		} else {
			// activate cmc for export options
			forumArchiveReportExportCtrl = new ForumArchiveReportExportController(ureq, getWindowControl());
			listenTo(forumArchiveReportExportCtrl);

			cmc = new CloseableModalController(getWindowControl(), translate("close"), forumArchiveReportExportCtrl.getInitialComponent(),
					true, translate(FORUM_REPORT_GENERATOR));
			listenTo(cmc);
			cmc.activate();
		}
	}

	/**
	 * @return list of selected courseNodes
	 */
	private List<CourseNode> getCourseNodes() {
		ICourse course = CourseFactory.loadCourse(ores);
		Set<Integer> selectedIndex = tableEl.getMultiSelectedIndex();
		List<CourseNode> nodes = new ArrayList<>(selectedIndex.size());

		// add selected course elements to nodes List
		for (Integer index : selectedIndex) {
			AssessmentNodeData nodeData = nodeTableModel.getObject(index);
			CourseNode node = course.getRunStructure().getNode(nodeData.getIdent());
			if (matchTypes(node)) {
				nodes.add(node);
			}
		}

		return nodes;
	}

	/**
	 * Create forum report export and dispatch it
	 *
	 * @param ureq
	 * @param beginDate        from date
	 * @param endDate          inclusive date
	 * @param selectedOrgaKeys
	 */
	private void doExportReport(UserRequest ureq, Date beginDate, Date endDate, List<String> selectedOrgaKeys) {
		ICourse course = CourseFactory.loadCourse(ores);
		// trigger export and dispatch its result as .xlsx
		List<ForumExportInfos> exportInfosList = new ArrayList<>();
		for(CourseNode courseNode:courseNodes) {
			if(courseNode instanceof FOCourseNode foNode) {
				Forum forum = foNode.loadOrCreateForum(course.getCourseEnvironment());
				exportInfosList.add(new ForumExportInfos(forum, foNode.getLongTitle(), foNode.getIdent()));
			}
		}
		
		ForumReportExportResource foReportExport = new ForumReportExportResource(exportInfosList, course.getCourseTitle(), true,
				beginDate, endDate, selectedOrgaKeys, getTranslator());
		ureq.getDispatchResult().setResultingMediaResource(foReportExport);
	}

	@Override
	protected void formInnerEvent(UserRequest ureq, FormItem source, FormEvent event) {
		if (source == reportButton) {
			doStartExportReport(ureq, getCourseNodes());
		} else if (source == tableEl && event instanceof SelectionEvent se && CMD_REPORT.equals(se.getCommand())) {
			ICourse course = CourseFactory.loadCourse(ores);
			String ident = nodeTableModel.getObject(se.getIndex()).getIdent();
			doStartExportReport(ureq, Stream.ofNullable(course.getRunStructure().getNode(ident)).toList());
		}
		super.formInnerEvent(ureq, source, event);
	}

	@Override
	public void event(UserRequest ureq, Controller source, Event event) {
		if (source == forumArchiveReportExportCtrl) {
			if (event == Event.DONE_EVENT) {
				if (forumArchiveReportExportCtrl.isReportAllData()) {
					// if no filter is selected and all data should be exported
					doExportReport(ureq, null, null, null);
				} else {
					DateRange dateRange = forumArchiveReportExportCtrl.getDateRange();
					Date beginDate = dateRange.getFrom();
					// increasing by 1, because end date is inclusive
					Date endDate = dateRange.getTo() != null
							? DateUtils.addDays(dateRange.getTo(), 1) : null;
					List<String> selectedOrgaKeys = forumArchiveReportExportCtrl.getOrganisationsSelection();
					doExportReport(ureq, beginDate, endDate, selectedOrgaKeys);
				}
			}
			// after done or canceled, deactivate cmc and clean up
			deactivateCmc();
			cleanUp();
		} else if (source == cmc) {
			cleanUp();
		}
		super.event(ureq, source, event);
	}

	private void deactivateCmc() {
		if (cmc != null) {
			cmc.deactivate();
		}
	}

	private void cleanUp() {
		removeAsListenerAndDispose(forumArchiveReportExportCtrl);
		removeAsListenerAndDispose(cmc);
		forumArchiveReportExportCtrl = null;
		cmc = null;
	}
}
