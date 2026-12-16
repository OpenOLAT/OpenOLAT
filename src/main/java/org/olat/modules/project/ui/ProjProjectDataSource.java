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
package org.olat.modules.project.ui;

import java.util.List;

import org.olat.core.CoreSpringFactory;
import org.olat.core.commons.persistence.DefaultResultInfos;
import org.olat.core.commons.persistence.ResultInfos;
import org.olat.core.commons.persistence.SortKey;
import org.olat.core.gui.components.form.flexible.elements.FlexiTableFilter;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableDataSourceDelegate;
import org.olat.modules.project.ProjectService;
import org.olat.modules.project.model.ProjProjectInfos;
import org.olat.modules.project.model.ProjProjectQueryParams;
import org.olat.modules.project.model.ProjProjectQueryParams.OrderBy;

/**
 * 
 * Initial date: 16 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public class ProjProjectDataSource implements FlexiTableDataSourceDelegate<ProjProjectRow> {
	
	private final ProjProjectDataSourceUIFactory uifactory;
	private final ProjectService projectService;
	
	public ProjProjectDataSource(ProjProjectDataSourceUIFactory uifactory) {
		this.uifactory = uifactory;
		this.projectService = CoreSpringFactory.getImpl(ProjectService.class);
	}
	
	@Override
	public int getRowCount() {
		return projectService.countProjects(uifactory.createQueryParams());
	}
	
	@Override
	public List<ProjProjectRow> reload(List<ProjProjectRow> rows) {
		return rows;
	}
	
	@Override
	public ResultInfos<ProjProjectRow> getRows(String query, List<FlexiTableFilter> filters, int firstResult,
			int maxResults, SortKey... orderBy) {
		ProjProjectQueryParams params = uifactory.createQueryParams();
		applyOrderBy(params, orderBy);
		
		List<ProjProjectInfos> infos = projectService.searchProjects(params, firstResult, maxResults);
		List<ProjProjectRow> rows = uifactory.forgeRows(infos);
		return new DefaultResultInfos<>(firstResult + rows.size(), -1, rows);
	}
	
	private void applyOrderBy(ProjProjectQueryParams params, SortKey... orderBy) {
		if (orderBy == null || orderBy.length == 0 || orderBy[0] == null) {
			return;
		}
		
		OrderBy order = toOrderBy(orderBy[0].getKey());
		if (order == null) {
			return;
		}
		params.setOrderBy(order);
		boolean reversed = order == OrderBy.activity || order == OrderBy.newest || order == OrderBy.relevance;
		params.setAsc(reversed? !orderBy[0].isAsc(): orderBy[0].isAsc());
	}
	
	private OrderBy toOrderBy(String key) {
		for (OrderBy order : OrderBy.values()) {
			if (order.name().equals(key)) {
				return order;
			}
		}
		return null;
	}
	
}
