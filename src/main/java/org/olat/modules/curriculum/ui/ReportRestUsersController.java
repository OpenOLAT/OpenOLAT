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
package org.olat.modules.curriculum.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.olat.admin.user.UserSearchFlexiController;
import org.olat.basesecurity.GroupRoles;
import org.olat.basesecurity.events.MultiIdentityChosenEvent;
import org.olat.basesecurity.events.SingleIdentityChosenEvent;
import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.emptystate.EmptyStateConfig;
import org.olat.core.gui.components.form.flexible.FormItem;
import org.olat.core.gui.components.form.flexible.FormItemContainer;
import org.olat.core.gui.components.form.flexible.elements.FlexiTableElement;
import org.olat.core.gui.components.form.flexible.elements.FormLink;
import org.olat.core.gui.components.form.flexible.impl.FormBasicController;
import org.olat.core.gui.components.form.flexible.impl.FormEvent;
import org.olat.core.gui.components.form.flexible.impl.elements.table.DateFlexiCellRenderer;
import org.olat.core.gui.components.form.flexible.impl.elements.table.DefaultFlexiColumnModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableColumnModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableDataModelFactory;
import org.olat.core.gui.components.form.flexible.impl.elements.table.SelectionEvent;
import org.olat.core.gui.components.form.flexible.impl.elements.table.StaticFlexiCellRenderer;
import org.olat.core.gui.components.link.Link;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.control.generic.closablewrapper.CloseableModalController;
import org.olat.core.gui.control.generic.modal.DialogBoxController;
import org.olat.core.gui.control.generic.modal.DialogBoxUIFactory;
import org.olat.core.id.Identity;
import org.olat.core.id.Roles;
import org.olat.core.util.StringHelper;
import org.olat.modules.curriculum.reports.ReportRestPermissionService;
import org.olat.modules.curriculum.reports.ReportRestPermissionService.AddResult;
import org.olat.modules.curriculum.ui.ReportRestUsersTableModel.ReportRestUserRow;
import org.olat.modules.curriculum.ui.ReportRestUsersTableModel.ReportRestUsersCols;
import org.olat.user.UserManager;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Segment "Reports via REST" of the administration of the Course Planner:
 * the list of the users who start the Course Planner reports through REST
 * with the data of the entire system.
 *
 * Initial date: 4 Dec 2026<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 */
public class ReportRestUsersController extends FormBasicController {

	private static final String CMD_REMOVE = "remove";

	private FormLink addButton;
	private FormLink removeButton;
	private FlexiTableElement tableEl;
	private ReportRestUsersTableModel tableModel;

	private CloseableModalController cmc;
	private DialogBoxController confirmRemoveCtrl;
	private UserSearchFlexiController userSearchCtrl;

	private final Roles roles;

	@Autowired
	private UserManager userManager;
	@Autowired
	private ReportRestPermissionService reportRestPermissionService;

	public ReportRestUsersController(UserRequest ureq, WindowControl wControl) {
		super(ureq, wControl, "report_rest_users");
		roles = ureq.getUserSession().getRoles();
		setTranslator(userManager.getPropertyHandlerTranslator(getTranslator()));
		initForm(ureq);
		loadModel();
	}

	@Override
	protected void initForm(FormItemContainer formLayout, Controller listener, UserRequest ureq) {
		addButton = uifactory.addFormLink("add.users", "curriculum.admin.report.rest.add", null, formLayout, Link.BUTTON);
		addButton.setIconLeftCSS("o_icon o_icon_fw o_icon_add_member");
		addButton.setElementCssClass("o_sel_curriculum_report_rest_add");

		FlexiTableColumnModel columnsModel = FlexiTableDataModelFactory.createFlexiTableColumnModel();
		columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel(ReportRestUsersCols.lastName));
		columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel(ReportRestUsersCols.firstName));
		columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel(ReportRestUsersCols.username));
		columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel(ReportRestUsersCols.email));
		columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel(ReportRestUsersCols.added,
				new DateFlexiCellRenderer(getLocale())));
		StaticFlexiCellRenderer removeRenderer = new StaticFlexiCellRenderer(translate("curriculum.admin.report.rest.remove"),
				CMD_REMOVE, null, "o_icon o_icon_fw o_icon_remove", null);
		columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel(ReportRestUsersCols.remove, CMD_REMOVE, removeRenderer));

		tableModel = new ReportRestUsersTableModel(columnsModel);
		tableEl = uifactory.addTableElement(getWindowControl(), "users", tableModel, 25, false, getTranslator(), formLayout);
		tableEl.setMultiSelect(true);
		tableEl.setSelectAllEnable(true);
		tableEl.setElementCssClass("o_sel_curriculum_report_rest_users");
		tableEl.setEmptyStateConfig(EmptyStateConfig.builder()
				.withMessageI18nKey("curriculum.admin.report.rest.empty")
				.build());

		removeButton = uifactory.addFormLink("remove.users", "curriculum.admin.report.rest.remove", null, formLayout, Link.BUTTON);
		tableEl.addBatchButton(removeButton);
	}

	private void loadModel() {
		List<ReportRestUserRow> rows = reportRestPermissionService.getMemberships().stream()
				.map(membership -> new ReportRestUserRow(membership.getIdentity(), membership.getCreationDate()))
				.collect(Collectors.toList());
		tableModel.setObjects(rows);
		tableEl.reset(true, true, true);
	}

	@Override
	protected void event(UserRequest ureq, Controller source, Event event) {
		if(userSearchCtrl == source) {
			if(event instanceof SingleIdentityChosenEvent sice) {
				doAdd(List.of(sice.getChosenIdentity()));
			} else if(event instanceof MultiIdentityChosenEvent mice) {
				doAdd(mice.getChosenIdentities());
			}
			cmc.deactivate();
			cleanUp();
		} else if(confirmRemoveCtrl == source) {
			if(DialogBoxUIFactory.isYesEvent(event) && confirmRemoveCtrl.getUserObject() instanceof List<?> rows) {
				doRemove(rows);
			}
		} else if(cmc == source) {
			cleanUp();
		}
		super.event(ureq, source, event);
	}

	private void cleanUp() {
		removeAsListenerAndDispose(userSearchCtrl);
		removeAsListenerAndDispose(cmc);
		userSearchCtrl = null;
		cmc = null;
	}

	@Override
	protected void formInnerEvent(UserRequest ureq, FormItem source, FormEvent event) {
		if(addButton == source) {
			doOpenUserSearch(ureq);
		} else if(removeButton == source) {
			Set<Integer> selectedIndex = tableEl.getMultiSelectedIndex();
			List<ReportRestUserRow> rows = selectedIndex.stream()
					.map(index -> tableModel.getObject(index.intValue()))
					.toList();
			doConfirmRemove(ureq, rows);
		} else if(tableEl == source && event instanceof SelectionEvent se && CMD_REMOVE.equals(se.getCommand())) {
			doConfirmRemove(ureq, List.of(tableModel.getObject(se.getIndex())));
		}
		super.formInnerEvent(ureq, source, event);
	}

	@Override
	protected void formOK(UserRequest ureq) {
		//
	}

	private void doOpenUserSearch(UserRequest ureq) {
		if(guardModalController(userSearchCtrl)) return;

		userSearchCtrl = new UserSearchFlexiController(ureq, getWindowControl(), (GroupRoles)null, true);
		listenTo(userSearchCtrl);

		cmc = new CloseableModalController(getWindowControl(), translate("close"), userSearchCtrl.getInitialComponent(),
				true, translate("curriculum.admin.report.rest.select.title"));
		listenTo(cmc);
		cmc.activate();
	}

	private void doAdd(List<Identity> identities) {
		if(!isAdministrator() || identities == null || identities.isEmpty()) {
			return;
		}

		AddResult result = reportRestPermissionService.addMembers(identities, getIdentity());
		loadModel();

		StringBuilder errors = new StringBuilder();
		if(!result.refusedRoles().isEmpty()) {
			errors.append(translate("curriculum.admin.report.rest.error.roles", formatNames(result.refusedRoles())));
		}
		if(!result.refusedAuthentications().isEmpty()) {
			if(!result.refusedRoles().isEmpty()) {
				errors.append("<br>");
			}
			errors.append(translate("curriculum.admin.report.rest.error.authentication", formatNames(result.refusedAuthentications())));
		}
		if(!errors.isEmpty()) {
			getWindowControl().setError(errors.toString());
		}
		if(!result.added().isEmpty()) {
			showInfo("curriculum.admin.report.rest.added.feedback", Integer.toString(result.added().size()));
		}
	}

	private String formatNames(List<Identity> identities) {
		return identities.stream()
				.map(identity -> StringHelper.escapeHtml(userManager.getUserDisplayName(identity)))
				.collect(Collectors.joining(", "));
	}

	private void doConfirmRemove(UserRequest ureq, List<ReportRestUserRow> rows) {
		if(rows.isEmpty()) {
			return;
		}
		String title = translate("curriculum.admin.report.rest.remove.confirm.title");
		String text = translate("curriculum.admin.report.rest.remove.confirm.text");
		confirmRemoveCtrl = activateYesNoDialog(ureq, title, text, confirmRemoveCtrl);
		confirmRemoveCtrl.setUserObject(new ArrayList<>(rows));
	}

	private void doRemove(List<?> rows) {
		if(!isAdministrator()) {
			return;
		}

		List<Identity> identities = new ArrayList<>();
		for(Object row:rows) {
			if(row instanceof ReportRestUserRow userRow) {
				identities.add(userRow.identity());
			}
		}
		int removed = reportRestPermissionService.removeMembers(identities, getIdentity());
		loadModel();
		showInfo("curriculum.admin.report.rest.removed.feedback", Integer.toString(removed));
	}

	/**
	 * The segment is in the administration, the check is a second line of defence.
	 */
	private boolean isAdministrator() {
		return roles.isAdministrator() || roles.isSystemAdmin();
	}
}
