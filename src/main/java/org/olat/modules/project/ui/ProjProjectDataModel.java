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
package org.olat.modules.project.ui;

import org.olat.core.gui.components.Component;
import org.olat.core.gui.components.form.flexible.impl.elements.table.DefaultFlexiTableDataSourceModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiBusinessPathModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiSortableColumnDef;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableColumnModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableDataSourceDelegate;
import org.olat.core.gui.components.form.flexible.impl.elements.table.KeyedFlexiTableDataModel;
import org.olat.modules.project.ProjectStatus;
import org.olat.modules.project.model.ProjProjectQueryParams.OrderBy;

/**
 * 
 * Initial date: 23 Nov 2022<br>
 * @author uhensler, urs.hensler@frentix.com, http://www.frentix.com
 *
 */
public class ProjProjectDataModel extends DefaultFlexiTableDataSourceModel<ProjProjectRow> implements FlexiBusinessPathModel, KeyedFlexiTableDataModel<ProjProjectRow> {
	
	private static final ProjectCols[] COLS = ProjectCols.values();
	
	public ProjProjectDataModel(FlexiTableDataSourceDelegate<ProjProjectRow> sourceDelegate, FlexiTableColumnModel columnsModel) {
		super(sourceDelegate, columnsModel);
	}
	
	@Override
	public Object getObjectKey(ProjProjectRow projectRow) {
		return projectRow.getKey();
	}
	
	@Override
	public DefaultFlexiTableDataSourceModel<ProjProjectRow> createCopyWithEmptyList() {
		return new ProjProjectDataModel(getSourceDelegate(), getTableColumnModel());
	}
	
	@Override
	public String getUrl(Component source, Object object, String action) {
		if(action == null) return null;
		
		ProjProjectRow row = (ProjProjectRow)object;
		if("select".equals(action)) {
			return row.getUrl();
		}
		return null;
	}

	@Override
	public Object getValueAt(int row, int col) {
		ProjProjectRow project = getObject(row);
		return project == null? null: getValueAt(project, col);
	}

	public Object getValueAt(ProjProjectRow row, int col) {
		switch(COLS[col]) {
		case id: return row.getKey();
		case externalRef: return row.getExternalRef();
		case title: return row.getTitle();
		case teaser: return row.getTeaser();
		case status: return row;
		case lastAcitivityDate: return row.getLastActivityDate();
		case owners: return row.getOwnersNames();
		case type: return row.getTemplateName();
		case createFromTemplate: return Boolean.valueOf(row.isTemplate()) && ProjectStatus.deleted != row.getStatus();
		case deletedDate: return row.getDeletedDate();
		case deletedBy: return row.getDeletedByName();
		case tools: return row.getToolsLink();
		default: return null;
		}
	}
	
	public enum ProjectCols implements FlexiSortableColumnDef {
		id("id"),
		externalRef("project.external.ref"),
		title("project.title"),
		teaser("project.teaser"),
		status("status"),
		lastAcitivityDate("project.last.activity.date"),
		owners("project.owners"),
		type("project.type"),
		createFromTemplate("project.create.from.template"),
		deletedBy("deleted.by"),
		deletedDate("deleted.date"),
		tools("action.more");
		
		private final String i18nKey;
		
		private ProjectCols(String i18nKey) {
			this.i18nKey = i18nKey;
		}
		
		@Override
		public String i18nHeaderKey() {
			return i18nKey;
		}
		
		@Override
		public boolean sortable() {
			return this != tools && this != owners && this != teaser && this != deletedBy;
		}

		@Override
		public String sortKey() {
			return this == lastAcitivityDate? OrderBy.lastActivityDate.name(): name();
		}
	}
}
