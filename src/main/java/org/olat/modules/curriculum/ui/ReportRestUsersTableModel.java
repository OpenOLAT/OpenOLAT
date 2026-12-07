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

import java.util.Date;

import org.olat.core.gui.components.form.flexible.impl.elements.table.DefaultFlexiTableDataModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiSortableColumnDef;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableColumnModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.KeyedFlexiTableDataModel;
import org.olat.core.id.Identity;
import org.olat.core.id.User;
import org.olat.core.id.UserConstants;

/**
 * The members of the list "Reports via REST".
 *
 * Initial date: 4 Dec 2026<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 */
public class ReportRestUsersTableModel extends DefaultFlexiTableDataModel<ReportRestUsersTableModel.ReportRestUserRow>
		implements KeyedFlexiTableDataModel<ReportRestUsersTableModel.ReportRestUserRow> {

	private static final ReportRestUsersCols[] COLS = ReportRestUsersCols.values();

	public ReportRestUsersTableModel(FlexiTableColumnModel columnModel) {
		super(columnModel);
	}

	@Override
	public Object getObjectKey(ReportRestUserRow row) {
		return row.identity().getKey();
	}

	@Override
	public Object getValueAt(int row, int col) {
		ReportRestUserRow userRow = getObject(row);
		User user = userRow.identity().getUser();
		return switch(COLS[col]) {
			case lastName -> user.getProperty(UserConstants.LASTNAME, null);
			case firstName -> user.getProperty(UserConstants.FIRSTNAME, null);
			case username -> user.getProperty(UserConstants.NICKNAME, null);
			case email -> user.getProperty(UserConstants.EMAIL, null);
			case added -> userRow.added();
			default -> "ERROR";
		};
	}

	/**
	 * @param identity The member
	 * @param added The date the member was added to the list
	 */
	public record ReportRestUserRow(Identity identity, Date added) {
		//
	}

	public enum ReportRestUsersCols implements FlexiSortableColumnDef {
		lastName("table.name.lastName"),
		firstName("table.name.firstName"),
		username("curriculum.admin.report.rest.username"),
		email("table.name.email"),
		added("curriculum.admin.report.rest.added"),
		remove("curriculum.admin.report.rest.remove");

		private final String i18nKey;

		private ReportRestUsersCols(String i18nKey) {
			this.i18nKey = i18nKey;
		}

		@Override
		public String i18nHeaderKey() {
			return i18nKey;
		}

		@Override
		public boolean sortable() {
			return this != remove;
		}

		@Override
		public String sortKey() {
			return name();
		}
	}
}
