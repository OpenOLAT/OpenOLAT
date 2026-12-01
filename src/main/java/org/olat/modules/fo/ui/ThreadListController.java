/**
 * <a href="https://www.openolat.org">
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
package org.olat.modules.fo.ui;

import java.util.ArrayList;
import java.util.Date;
import java.util.Iterator;
import java.util.List;

import org.olat.core.CoreSpringFactory;
import org.olat.core.commons.persistence.DBFactory;
import org.olat.core.commons.persistence.SortKey;
import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.Component;
import org.olat.core.gui.components.emptystate.EmptyStateConfig;
import org.olat.core.gui.components.form.flexible.FormItem;
import org.olat.core.gui.components.form.flexible.FormItemContainer;
import org.olat.core.gui.components.form.flexible.elements.FlexiTableElement;
import org.olat.core.gui.components.form.flexible.elements.FlexiTableSortOptions;
import org.olat.core.gui.components.form.flexible.elements.FormLink;
import org.olat.core.gui.components.form.flexible.impl.FormBasicController;
import org.olat.core.gui.components.form.flexible.impl.FormEvent;
import org.olat.core.gui.components.form.flexible.impl.FormLayoutContainer;
import org.olat.core.gui.components.form.flexible.impl.elements.table.DefaultFlexiColumnModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableColumnModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableDataModelFactory;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableEmptyNextPrimaryActionEvent;
import org.olat.core.gui.components.form.flexible.impl.elements.table.SelectionEvent;
import org.olat.core.gui.components.form.flexible.impl.elements.table.StaticFlexiCellRenderer;
import org.olat.core.gui.components.form.flexible.impl.elements.table.TextFlexiCellRenderer;
import org.olat.core.gui.components.link.Link;
import org.olat.core.gui.components.link.LinkFactory;
import org.olat.core.gui.components.velocity.VelocityContainer;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.control.controller.BasicController;
import org.olat.core.gui.control.generic.closablewrapper.CloseableCalloutWindowController;
import org.olat.core.gui.control.generic.closablewrapper.CloseableModalController;
import org.olat.core.gui.control.winmgr.Command;
import org.olat.core.gui.control.winmgr.CommandFactory;
import org.olat.core.id.Identity;
import org.olat.core.util.DateRange;
import org.olat.core.util.DateUtils;
import org.olat.core.util.Util;
import org.olat.course.CourseFactory;
import org.olat.course.ICourse;
import org.olat.course.archiver.ForumArchiveController;
import org.olat.course.archiver.ForumArchiveReportExportController;
import org.olat.course.nodes.CourseNode;
import org.olat.course.nodes.fo.FOToolController;
import org.olat.modules.fo.Forum;
import org.olat.modules.fo.ForumCallback;
import org.olat.modules.fo.Message;
import org.olat.modules.fo.MessageRef;
import org.olat.modules.fo.Status;
import org.olat.modules.fo.archiver.ForumReportExportResource;
import org.olat.modules.fo.archiver.ForumReportExportResource.ForumExportInfos;
import org.olat.modules.fo.archiver.formatters.ForumDownloadResource;
import org.olat.modules.fo.manager.ForumManager;
import org.olat.modules.fo.model.ForumThread;
import org.olat.modules.fo.ui.MessageEditController.EditMode;
import org.olat.modules.fo.ui.ThreadListDataModel.ThreadListCols;
import org.olat.modules.fo.ui.events.SelectMessageEvent;
import org.olat.modules.fo.ui.events.SelectUserListEvent;
import org.olat.search.SearchModule;
import org.olat.search.SearchServiceUIFactory;
import org.olat.search.SearchServiceUIFactory.DisplayOption;
import org.olat.search.ui.SearchInputController;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 
 * Initial date: 10.11.2015<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 *
 */
public class ThreadListController extends FormBasicController {

	private static final String FORUM_REPORT_GENERATOR = "fo.report.generator";
	
	private FlexiTableElement threadTable;
	private ThreadListDataModel threadTableModel;
	private FormLink newThreadButton;
	private FormLink toolsLink;
	
	private CloseableModalController cmc;
	private MessageEditController newThreadCtrl;
	private SearchInputController searchController;
	private CloseableCalloutWindowController toolsCalloutCtrl;
	private ForumArchiveReportExportController forumArchiveReportExportCtrl;
	
	private final Forum forum;
	private final boolean guestOnly;
	private final ForumCallback foCallback;
	private final ForumContext forumContext;

	@Autowired
	private SearchModule searchModule;
	@Autowired
	private ForumManager forumManager;
	
	public ThreadListController(UserRequest ureq, WindowControl wControl,
			ForumContext forumContext, Forum forum, ForumCallback foCallback) {
		super(ureq, wControl, "threads");
		setTranslator(Util.createPackageTranslator(Forum.class, getLocale(), getTranslator()));

		this.forum = forum;
		this.foCallback = foCallback;
		this.forumContext = forumContext;
		guestOnly = ureq.getUserSession().getRoles().isGuestOnly();
		
		initForm(ureq);
	}

	@Override
	protected void initForm(FormItemContainer formLayout, Controller listener, UserRequest ureq) {
		if(foCallback.mayOpenNewThread()) {
			newThreadButton = uifactory.addFormLink("msg.create", formLayout, Link.BUTTON_SMALL);
			newThreadButton.setIconLeftCSS("o_icon o_icon-fw o_forum_status_thread_icon");
			newThreadButton.setElementCssClass("o_sel_forum_thread_new");
		}
		if(foCallback.mayArchiveForum() || foCallback.mayFilterForUser()) {
			toolsLink = uifactory.addFormLink("tools.link", "foToolsLink", "", null, formLayout, Link.BUTTON_SMALL + Link.NONTRANSLATED);
			toolsLink.setIconLeftCSS("o_icon o_icon_actions o_icon-fws o_icon-lg");
			toolsLink.setTitle(translate("action.more"));
			toolsLink.setAriaDialogOpener();
		}
		
		if(formLayout instanceof FormLayoutContainer) {
			SearchServiceUIFactory searchServiceUIFactory = (SearchServiceUIFactory)CoreSpringFactory.getBean(SearchServiceUIFactory.class);
			searchController = searchServiceUIFactory.createInputController(ureq, getWindowControl(), DisplayOption.STANDARD, mainForm);
			if(guestOnly && !searchModule.isGuestEnabled()) {
				searchController.setResourceContextEnable(false);
			}
			
			listenTo(searchController);
			((FormLayoutContainer)formLayout).add("search_input", searchController.getFormItem());
		}

		FlexiTableColumnModel columnsModel = FlexiTableDataModelFactory.createFlexiTableColumnModel();
		columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel(ThreadListCols.type, new StatusTypeCellRenderer()));
		DefaultFlexiColumnModel threadColumn = new DefaultFlexiColumnModel(ThreadListCols.thread);
		threadColumn.setCellRenderer(new StaticFlexiCellRenderer("select", new StickyCellRenderer()));
		columnsModel.addFlexiColumnModel(threadColumn);
		columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel(ThreadListCols.creator));
		columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel(ThreadListCols.lastModified));
		if(!guestOnly) {
			columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel(ThreadListCols.markedMessages,
					"marked", new TextFlexiCellRenderer()));
			columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel(ThreadListCols.unreadMessages,
					"unread", new TextFlexiCellRenderer()));
		}
		columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel(ThreadListCols.totalMessages));
		
		threadTableModel = new ThreadListDataModel(columnsModel, getTranslator());
		threadTable = uifactory.addTableElement(getWindowControl(), "threads", threadTableModel, getTranslator(), formLayout);
		threadTable.setCustomizeColumns(false);
		threadTable.setElementCssClass("o_forum");
		if(foCallback.mayOpenNewThread()) {
			threadTable.setEmptyStateConfig(EmptyStateConfig.builder()
					.withMessageI18nKey("forum.empty")
					.withHintI18nKey("forum.empty.hint")
					.withIconCss("o_forum_status_thread_icon")
					.withPrimaryButton("o_forum_status_thread_icon", "msg.create", null)
					.build());
		} else {
			threadTable.setEmptyStateConfig(EmptyStateConfig.builder()
					.withMessageI18nKey("forum.empty")
					.withIconCss("o_forum_status_thread_icon")
					.build());
		}
		FlexiTableSortOptions sortOptions = new FlexiTableSortOptions();
		sortOptions.setDefaultOrderBy(new SortKey(ThreadListCols.lastModified.name(), false));
		threadTable.setSortSettings(sortOptions);
	}
	
	public void loadModel() {
		Identity identity = guestOnly ? null : getIdentity();
		List<ForumThread> threads = forumManager.getForumThreads(forum, identity, getLocale());
		if(!foCallback.mayEditMessageAsModerator()) {
			for(Iterator<ForumThread> threadIt=threads.iterator(); threadIt.hasNext(); ) {
				if(Status.getStatus(threadIt.next().getStatusCode()).isHidden()) {
					threadIt.remove();
				}
			}	
		}
		
		threadTableModel.setObjects(threads);
		threadTableModel.sort(new SortKey(ThreadListCols.thread.name(), true));
		threadTable.reloadData();
		threadTable.reset();
		
		if(toolsLink != null) {
			toolsLink.setVisible(!threads.isEmpty());
		}
	}

	@Override
	public void event(UserRequest ureq, Component source, Event event) {
		if(searchController != null) {
			searchController.event(ureq, source, event);
		}
		super.event(ureq, source, event);
	}

	@Override
	protected void event(UserRequest ureq, Controller source, Event event) {
		if (source == forumArchiveReportExportCtrl) {
			if (event == Event.DONE_EVENT) {
				if (forumArchiveReportExportCtrl.isReportAllData()) {
					// if no filter is selected and all data should be exported
					doExportReport(ureq, null, null, null);
				} else {
					DateRange dateRange = forumArchiveReportExportCtrl.getDateRange();
					Date beginDate = dateRange.getFrom();
					// increasing by 1, because end date is inclusive
					Date endDate = dateRange.getTo() != null ? DateUtils.addDays(dateRange.getTo(), 1) : null;
					List<String> selectedOrgaKeys = forumArchiveReportExportCtrl.getOrganisationsSelection();
					doExportReport(ureq, beginDate, endDate, selectedOrgaKeys);
				}
			}
			// after done or canceled, deactivate cmc and clean up
			cmc.deactivate();
			cleanUp();
		} else if(newThreadCtrl == source) {
			if(event == Event.CHANGED_EVENT) {
				DBFactory.getInstance().commit();
				loadModel();
				doSelect(ureq, newThreadCtrl.getMessage());
				fireEvent(ureq, Event.CHANGED_EVENT);
			}
			cmc.deactivate();
			cleanUp();
		} else if(cmc == source) {
			cleanUp();
		}
		super.event(ureq, source, event);
	}
	
	private void cleanUp() {
		removeAsListenerAndDispose(toolsCalloutCtrl);
		removeAsListenerAndDispose(newThreadCtrl);
		removeAsListenerAndDispose(cmc);
		toolsCalloutCtrl = null;
		newThreadCtrl = null;
		cmc = null;
	}

	@Override
	protected void formInnerEvent(UserRequest ureq, FormItem source, FormEvent event) {
		if (toolsLink == source) {
			doOpenTools(ureq, toolsLink);
		} else if(newThreadButton == source) {
			doNewThread(ureq);
		} else if(source == threadTable) {
			if(event instanceof SelectionEvent) {
				SelectionEvent se = (SelectionEvent)event;
				String cmd = se.getCommand();
				ForumThread row = threadTableModel.getObject(se.getIndex());
				if("select".equals(cmd)) {
					doSelect(ureq, row);
				} else if("marked".equals(cmd)) {
					doSelectMarked(ureq, row);
				} else if("unread".equals(cmd)) {
					doSelectNew(ureq, row);
				}
			} else if (event instanceof FlexiTableEmptyNextPrimaryActionEvent) {
				doNewThread(ureq);
			}
		}
		super.formInnerEvent(ureq, source, event);
	}

	@Override
	protected void formOK(UserRequest ureq) {
		//
	}
	
	private void doSelect(UserRequest ureq, MessageRef message) {
		fireEvent(ureq, new SelectMessageEvent(SelectMessageEvent.SELECT_THREAD, message.getKey()));
	}
	
	private void doSelectMarked(UserRequest ureq, MessageRef message) {
		fireEvent(ureq, new SelectMessageEvent(SelectMessageEvent.SELECT_MARKED, message.getKey()));
	}
	
	private void doSelectNew(UserRequest ureq, MessageRef message) {
		fireEvent(ureq, new SelectMessageEvent(SelectMessageEvent.SELECT_NEW, message.getKey()));
	}
	
	private void doArchiveForum(UserRequest ureq) {
		ForumDownloadResource download = new ForumDownloadResource("Forum", forum, foCallback, null, getLocale());
		Command downloadCmd = CommandFactory.createDownloadMediaResource(ureq, download);
		getWindowControl().getWindowBackOffice().sendCommandTo(downloadCmd);
	}
	
	private void doNewThread(UserRequest ureq) {
		removeAsListenerAndDispose(newThreadCtrl);
		removeAsListenerAndDispose(cmc);

		// user has clicked on button 'open new thread'.
		Message m = forumManager.createMessage(forum, getIdentity(), guestOnly);
		newThreadCtrl = new MessageEditController(ureq, getWindowControl(), forum, foCallback, m, null, EditMode.newThread);
		listenTo(newThreadCtrl);
		
		String title = translate("msg.create");
		cmc = new CloseableModalController(getWindowControl(), translate("close"), newThreadCtrl.getInitialComponent(), true, title);
		listenTo(newThreadCtrl);
		cmc.activate();
	}
	
	private void doOpenUserList(UserRequest ureq) {
		fireEvent(ureq, new SelectUserListEvent());
	}

	private void doStartExportReport(UserRequest ureq) {
		// activate cmc for export options
		forumArchiveReportExportCtrl = new ForumArchiveReportExportController(ureq, getWindowControl());
		listenTo(forumArchiveReportExportCtrl);

		cmc = new CloseableModalController(getWindowControl(), "cancel", forumArchiveReportExportCtrl.getInitialComponent(),
				true, translate(FORUM_REPORT_GENERATOR));
		listenTo(cmc);
		cmc.activate();
	}

	private void doExportReport(UserRequest ureq, Date beginDate, Date endDate, List<String> selectedOrgaKeys) {
		String title;
		boolean withElements;
		ForumExportInfos exportInfos;
		if(forumContext.businessGroup() != null) {
			withElements = false;
			title = forumContext.businessGroup().getName();
			exportInfos = new ForumExportInfos(forum, forumContext.businessGroup().getName(), "");
		} else if(forumContext.entry().getOlatResource().getResourceableTypeName().equals("CourseModule")) {
			ICourse course = CourseFactory.loadCourse(forumContext.entry());
			if(FOToolController.SUBSCRIPTION_SUBIDENTIFIER.equals(forumContext.subIdent())) {
				exportInfos = new ForumExportInfos(forum, translate("tools"), forumContext.subIdent());
			} else {
				CourseNode foNode = course.getRunStructure().getNode(forumContext.subIdent());
				exportInfos = new ForumExportInfos(forum, foNode.getLongTitle(), forumContext.subIdent());
			}
			withElements = true;
			title = forumContext.entry().getDisplayname();
		} else {
			withElements = true;
			title = forumContext.entry().getDisplayname();
			exportInfos = new ForumExportInfos(forum, forumContext.entry().getDisplayname(), forumContext.subIdent());
		}
		
		// trigger export and dispatch its result as .xlsx
		ForumReportExportResource foReportExport =
				new ForumReportExportResource(List.of(exportInfos), title, withElements, beginDate, endDate, selectedOrgaKeys,
						Util.createPackageTranslator(ForumArchiveController.class, getLocale()));
		ureq.getDispatchResult().setResultingMediaResource(foReportExport);
	}

	private void doOpenTools(UserRequest ureq, FormLink link) {
		ToolsController toolsCtrl = new ToolsController(ureq, getWindowControl());
		listenTo(toolsCtrl);
		toolsCalloutCtrl = new CloseableCalloutWindowController(ureq, getWindowControl(),
				toolsCtrl.getInitialComponent(), link, "", true, "");
		listenTo(toolsCalloutCtrl);
		toolsCalloutCtrl.activate();
	}

	private class ToolsController extends BasicController {
		private final VelocityContainer mainVC;
		private final Link personFilterLink;
		private final Link exportWordLink;
		private final Link exportReportLink;

		public ToolsController(UserRequest ureq, WindowControl wControl) {
			super(ureq, wControl);
			setTranslator(Util.createPackageTranslator(Forum.class, getLocale(), getTranslator()));

			mainVC = createVelocityContainer("tools");

			List<String> links = new ArrayList<>();

			personFilterLink = addLink("filter", "o_icon_user", links);
			personFilterLink.setElementCssClass("o_sel_forum_filter");
			links.add("-");
			exportWordLink = addLink("archive.forum", "o_icon_archive_tool", links);
			exportWordLink.setElementCssClass("o_sel_forum_archive");
			exportReportLink = addLink("fo.report", "o_icon_archive_tool", links);
			exportReportLink.setElementCssClass("o_sel_forum_archive");
			mainVC.contextPut("links", links);

			putInitialPanel(mainVC);
		}

		private Link addLink(String name, String iconCss, List<String> links) {
			Link link = LinkFactory.createLink(name, name, getTranslator(), mainVC, this, Link.LINK);
			mainVC.put(name, link);
			links.add(name);
			link.setIconLeftCSS("o_icon o_icon-fw " + iconCss);
			return link;
		}

		@Override
		protected void event(UserRequest ureq, Component source, Event event) {
			if (personFilterLink == source) {
				close();
				doOpenUserList(ureq);
			} else if (exportWordLink == source) {
				close();
				doArchiveForum(ureq);
			} else if (exportReportLink == source) {
				close();
				doStartExportReport(ureq);
			}
		}

		private void close() {
			toolsCalloutCtrl.deactivate();
			cleanUp();
		}
	}
}
