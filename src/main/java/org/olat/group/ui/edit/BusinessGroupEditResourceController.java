/**
* OLAT - Online Learning and Training<br>
* http://www.olat.org
* <p>
* Licensed under the Apache License, Version 2.0 (the "License"); <br>
* you may not use this file except in compliance with the License.<br>
* You may obtain a copy of the License at
* <p>
* http://www.apache.org/licenses/LICENSE-2.0
* <p>
* Unless required by applicable law or agreed to in writing,<br>
* software distributed under the License is distributed on an "AS IS" BASIS, <br>
* WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. <br>
* See the License for the specific language governing permissions and <br>
* limitations under the License.
* <p>
* Copyright (c) since 2004 at Multimedia- & E-Learning Services (MELS),<br>
* University of Zurich, Switzerland.
* <hr>
* <a href="http://www.openolat.org">
* OpenOLAT - Online Learning and Training</a><br>
* This file has been modified by the OpenOLAT community. Changes are licensed
* under the Apache 2.0 license as the original file.
*/

package org.olat.group.ui.edit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.olat.basesecurity.OrganisationRoles;
import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.Component;
import org.olat.core.gui.components.link.Link;
import org.olat.core.gui.components.link.LinkFactory;
import org.olat.core.gui.components.table.ColumnDescriptor;
import org.olat.core.gui.components.table.Table;
import org.olat.core.gui.components.table.TableController;
import org.olat.core.gui.components.table.TableEvent;
import org.olat.core.gui.components.table.TableGuiConfiguration;
import org.olat.core.gui.components.velocity.VelocityContainer;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.control.controller.BasicController;
import org.olat.core.gui.control.generic.closablewrapper.CloseableCalloutWindowController;
import org.olat.core.gui.control.generic.closablewrapper.FooterModalController;
import org.olat.core.gui.control.generic.modal.DialogBoxController;
import org.olat.core.gui.control.generic.modal.DialogBoxUIFactory;
import org.olat.core.gui.translator.Translator;
import org.olat.core.util.Util;
import org.olat.course.CourseModule;
import org.olat.course.editor.CourseNodeReferenceProvider;
import org.olat.group.BusinessGroup;
import org.olat.group.BusinessGroupManagedFlag;
import org.olat.group.BusinessGroupService;
import org.olat.repository.RepositoryEntry;
import org.olat.repository.RepositoryEntryManagedFlag;
import org.olat.repository.RepositoryEntryRuntimeType;
import org.olat.repository.RepositoryService;
import org.olat.repository.controllers.ReferencableEntriesSearchController;
import org.olat.repository.ui.EmptyScreenData;
import org.olat.repository.ui.RepositoryEntrySelectionController;
import org.olat.repository.ui.RepositoryTableModel;
import org.olat.repository.ui.TableConfiguration;
import org.olat.repository.ui.author.RepositoryEntrySmallDetailsController;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Description:<BR>
 * Controller to edit a business group context. The editor proviedes a tabbed
 * pane with the following tabs: - details / metadata - owner management (who
 * can edit this group context) - resource management (where to use this group
 * context) This controller however does no functionality to create groups,
 * learning areas etc. See BGManagementController for this functionality
 * <P>
 * Initial Date: Jan 31, 2005
 * 
 * @author gnaegi
 */
public class BusinessGroupEditResourceController extends BasicController {

	private final VelocityContainer mainVC;

	private TableController resourcesCtr;
	private RepositoryTableModel repoTableModel;
	private RepositoryEntrySelectionController selectionCtrl;
	private FooterModalController footerCmc;
	private DialogBoxController confirmRemoveResource;
	private CloseableCalloutWindowController calloutCtrl;
	private RepositoryEntrySmallDetailsController infosCtrl;

	private Link addTabResourcesButton;

	private BusinessGroup group;
	private final boolean managed;

	@Autowired
	private BusinessGroupService businessGroupService;
	@Autowired
	private RepositoryService repositoryService;

	/**
	 * Constructor for a business group edit controller
	 * 
	 * @param ureq The user request
	 * @param wControl The window control
	 * @param groupContext The business group context to be edited
	 */
	public BusinessGroupEditResourceController(UserRequest ureq, WindowControl wControl, BusinessGroup group) {
		super(ureq, wControl);
		
		this.group = group;
		managed = BusinessGroupManagedFlag.isManaged(group, BusinessGroupManagedFlag.resources);

		Translator resourceTrans = Util.createPackageTranslator(RepositoryService.class, getLocale(), getTranslator());
		TableGuiConfiguration tableConfig = new TableGuiConfiguration();
		if (managed) {
			tableConfig.setTableEmptyMessage(translate("resources.noresources"), null, "o_CourseModule_icon");
		} else {
			tableConfig.setTableEmptyMessage(translate("resources.noresources"), translate("resources.noresources.hint"), "o_CourseModule_icon");
			tableConfig.setTableEmptyNextPrimaryAction(translate("cmd.addresource"), "o_icon_add");						
		}
		resourcesCtr = new TableController(tableConfig, ureq, getWindowControl(), resourceTrans);
		listenTo(resourcesCtr);

		repoTableModel = new RepositoryTableModel(getLocale());
		List<RepositoryEntry> repoTableModelEntries = businessGroupService.findRepositoryEntries(Collections.singletonList(group), 0, -1);
		repoTableModel.setObjects(repoTableModelEntries);
		
		ColumnDescriptor sortCol = repoTableModel.addColumnDescriptors(resourcesCtr, false, false, !managed, true, true);	
		resourcesCtr.setTableDataModel(repoTableModel);
		resourcesCtr.setSortColumn(sortCol, true);
		
		mainVC = createVelocityContainer("tab_bgResources");
		if (!managed) {
			addTabResourcesButton = LinkFactory.createButtonSmall("cmd.addresource", mainVC, this);
			addTabResourcesButton.setIconLeftCSS("o_icon o_icon-fw o_icon_add");
			addTabResourcesButton.setVisible(!managed);
		}
		mainVC.put("resources", resourcesCtr.getInitialComponent());
		putInitialPanel(mainVC);
	}
	
	public void updateBusinessGroup(BusinessGroup bGroup) {
		this.group = bGroup;
		
		List<RepositoryEntry> repoTableModelEntries = businessGroupService.findRepositoryEntries(Collections.singletonList(group), 0, -1);
		repoTableModel.setObjects(repoTableModelEntries);
		resourcesCtr.setTableDataModel(repoTableModel);
	}

	@Override
	public void event(UserRequest ureq, Component source, Event event) {
		if (source == addTabResourcesButton) {
			doAddRepositoryEntry(ureq);
		}
	}

	@Override
	public void event(UserRequest ureq, Controller source, Event event) {
		if (source == selectionCtrl) {
			if (event == ReferencableEntriesSearchController.EVENT_REPOSITORY_ENTRIES_SELECTED) {
				List<RepositoryEntry> res = selectionCtrl.getSelectedEntries();
				removeAsListenerAndDispose(selectionCtrl);
				footerCmc.deactivate();
				if (res != null && !res.isEmpty()) {
					doAddRepositoryEntry(res);
					fireEvent(ureq, Event.CHANGED_EVENT);
				}
			} else {
				removeAsListenerAndDispose(selectionCtrl);
				footerCmc.deactivate();
			}
		} else if (source == resourcesCtr) {
			if (event.getCommand().equals(Table.COMMANDLINK_ROWACTION_CLICKED)) {
				TableEvent te = (TableEvent) event;
				String actionid = te.getActionId();
				RepositoryEntry re = repoTableModel.getObject(te.getRowId());
				if (actionid.equals(RepositoryTableModel.TABLE_ACTION_REMOVE_LINK)) {
					//present dialog box if resource should be removed
					String text = getTranslator().translate("resource.remove", new String[] { group.getName(), re.getDisplayname() });
					confirmRemoveResource = activateYesNoDialog(ureq, null, text, this.confirmRemoveResource);
					confirmRemoveResource.setUserObject(re);
				} else if(RepositoryTableModel.TABLE_ACTION_INFOS.equals(actionid)) {
					int row = resourcesCtr.getIndexOfSortedObject(re);
					doOpenInfos(ureq, re, row);
				}
			} else if (event.equals(TableController.EVENT_EMPTY_TABLE_NEXT_PRIMARY_ACTION)) {
				doAddRepositoryEntry(ureq);
			}
		} else if (source == confirmRemoveResource) {
			if (DialogBoxUIFactory.isYesEvent(event)) { // yes case
				RepositoryEntry re = (RepositoryEntry)confirmRemoveResource.getUserObject();
				doRemoveResource(re);
				fireEvent(ureq, Event.CHANGED_EVENT);
			}
		}
	}
	
	private void doAddRepositoryEntry(UserRequest ureq) {
		removeAsListenerAndDispose(footerCmc);
		removeAsListenerAndDispose(selectionCtrl);

		CourseNodeReferenceProvider referenceProvider = new BGCourseReferenceProvider(repositoryService);
		selectionCtrl = new RepositoryEntrySelectionController(ureq, getWindowControl(), "bg-course-selection-v1",
				List.of(CourseModule.getCourseTypeName()), null,
				ureq.getUserSession().getRoles().getOrganisationsWithRole(OrganisationRoles.author),
				List.of(RepositoryEntryRuntimeType.standalone, RepositoryEntryRuntimeType.embedded),
				true, referenceProvider);
		listenTo(selectionCtrl);

		footerCmc = new FooterModalController(getWindowControl(), translate("close"), selectionCtrl.getBodyComponent(),
				selectionCtrl.getFooterComponent(), translate("resources.add.title"));
		listenTo(footerCmc);
		footerCmc.activate();
	}

	private class BGCourseReferenceProvider extends CourseNodeReferenceProvider {

		public BGCourseReferenceProvider(RepositoryService repositoryService) {
			super(repositoryService, List.of(CourseModule.getCourseTypeName()), null, null, null, null);
		}

		@Override
		public TableConfiguration getTableConfiguration() {
			return TableConfiguration.WITH_TECHNICAL_TYPE_WITHOUT_USAGE;
		}

		@Override
		public List<RepositoryEntryRuntimeType> getSharedWithMeRuntimeTypes() {
			return List.of(RepositoryEntryRuntimeType.standalone);
		}

		@Override
		public String getMyTabLabel() {
			return translate("resources.my.courses");
		}

		@Override
		public EmptyScreenData getEmptyScreenDataForNoEntriesYet() {
			return new EmptyScreenData("o_CourseModule_icon",
					translate("resources.select.no.course.yet"),
					translate("resources.select.no.course.yet.hint"));
		}

		@Override
		public EmptyScreenData getEmptyScreenDataForNoEntriesInView() {
			return new EmptyScreenData("o_CourseModule_icon",
					translate("resources.select.no.courses.in.view"),
					translate("resources.select.no.courses.in.view.hint"));
		}

		@Override
		public String getEnterSearchTermMessage() {
			return translate("resources.select.enter.search.term");
		}
	}
	
	private void doOpenInfos(UserRequest ureq, RepositoryEntry repositoryEntry, int rowId) {
		removeAsListenerAndDispose(calloutCtrl);
		removeAsListenerAndDispose(infosCtrl);
		
		infosCtrl = new RepositoryEntrySmallDetailsController(ureq, getWindowControl(), repositoryEntry);
		listenTo(infosCtrl);
		
		calloutCtrl = new CloseableCalloutWindowController(ureq, getWindowControl(), infosCtrl.getInitialComponent(),
				"ore" + rowId + "ref", null, true, null);
		listenTo(calloutCtrl);
		calloutCtrl.activate();
	}
	
	private void doRemoveResource(RepositoryEntry entry) {
		businessGroupService.removeResourceFrom(Collections.singletonList(group), entry);
		repoTableModel.getObjects().remove(entry);
		resourcesCtr.modelChanged();
	}

	private void doAddRepositoryEntry(List<RepositoryEntry> entries) {
		List<RepositoryEntry> repoEntries = new ArrayList<>();
		for(RepositoryEntry entry:entries) {
			if(!repoTableModel.getObjects().contains(entry) && !RepositoryEntryManagedFlag.isManaged(entry, RepositoryEntryManagedFlag.groups)) {
				repoEntries.add(entry);
			}
		}
		businessGroupService.addResourcesTo(Collections.singletonList(group), repoEntries);
		repoTableModel.addObjects(repoEntries);
		resourcesCtr.modelChanged();
	}
}