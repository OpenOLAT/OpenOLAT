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
package org.olat.modules.roommanagement.ui;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.olat.core.commons.persistence.SortKey;
import org.olat.core.gui.components.form.flexible.elements.FlexiTableExtendedFilter;
import org.olat.core.gui.components.form.flexible.elements.FlexiTableFilter;
import org.olat.core.gui.components.form.flexible.impl.elements.table.DefaultFlexiTableDataModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FilterableFlexiTableModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiSortableColumnDef;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableColumnModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.SortableFlexiTableDataModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.SortableFlexiTableModelDelegate;
import org.olat.core.gui.components.form.flexible.impl.elements.table.filter.FlexiTableDateRangeFilter;
import org.olat.core.gui.components.form.flexible.impl.elements.table.filter.FlexiTableDateRangeFilter.DateRange;
import org.olat.core.util.StringHelper;

/**
 * Initial date: 17 Dec 2026<br>
 * @author cpfranger, christoph.pfranger@frentix.com, <a href="https://www.frentix.com">https://www.frentix.com</a>
 */
public class RoomActivityLogTableModel extends DefaultFlexiTableDataModel<RoomActivityLogRow>
	implements SortableFlexiTableDataModel<RoomActivityLogRow>, FilterableFlexiTableModel {

		private static final RoomActivityLogCols[] COLS = RoomActivityLogCols.values();

		private final Locale locale;
		private List<RoomActivityLogRow> backups;

		public RoomActivityLogTableModel(FlexiTableColumnModel columnModel, Locale locale) {
			super(columnModel);
			this.locale = locale;
		}

		@Override
		public void sort(SortKey orderBy) {
			if(orderBy != null) {
				SortableFlexiTableModelDelegate<RoomActivityLogRow> sort = new SortableFlexiTableModelDelegate<>(orderBy, this, locale);
				super.setObjects(sort.sort());
			}
		}

		@Override
		public void filter(String searchString, List<FlexiTableFilter> filters) {
			if(StringHelper.containsNonWhitespace(searchString) || (filters != null && !filters.isEmpty() && filters.get(0) != null)) {
				searchString = searchString.toLowerCase();
				DateRange range = getRange(filters);
				Set<RoomActivityLogContext> contexts = getContexts(filters);
				Set<String> activities = getActivities(filters);
				Set<Long> identityKeys = getKeys(filters, RoomActivityLogController.FILTER_IDENTITY);

				List<RoomActivityLogRow> filteredRows = new ArrayList<>(backups.size());
				for (RoomActivityLogRow row:backups) {
					boolean accept = accept(row, searchString)
							&& acceptDateRange(row, range)
							&& acceptContext(row, contexts)
							&& acceptActivities(row, activities)
							&& acceptKeys(row, identityKeys, RoomActivityLogRow::getIdentityKey);
					if (accept) {
						filteredRows.add(row);
					}
				}
				super.setObjects(filteredRows);
			} else {
				super.setObjects(backups);
			}
		}

		private boolean accept(RoomActivityLogRow row, String searchString) {
			if(!StringHelper.containsNonWhitespace(searchString)) {
				return true;
			}
			return row.getObject() != null && row.getObject().toLowerCase().contains(searchString);
		}

		private boolean acceptDateRange(RoomActivityLogRow row, DateRange range) {
			if(range == null) {
				return true;
			}
			Date date = row.getDate();
			return (range.getStart() == null || range.getStart().compareTo(date) <= 0)
					&& (range.getEnd() == null || range.getEnd().compareTo(date) >= 0);
		}

		private DateRange getRange(List<FlexiTableFilter> filters) {
			FlexiTableFilter filter = FlexiTableFilter.getFilter(filters, RoomActivityLogController.FILTER_DATE);
			if(filter instanceof FlexiTableDateRangeFilter extendedFilter) {
				DateRange range = extendedFilter.getDateRange();
				if(range != null && (range.getStart() != null || range.getEnd() != null)) {
					return range;
				}
			}
			return null;
		}

		private boolean acceptContext(RoomActivityLogRow row, Set<RoomActivityLogContext> contexts) {
			if (contexts == null || contexts.isEmpty()) {
				return true;
			}
			return contexts.contains(row.getContext());
		}

		private Set<RoomActivityLogContext> getContexts(List<FlexiTableFilter> filters) {
			FlexiTableFilter filter = FlexiTableFilter.getFilter(filters, RoomActivityLogController.FILTER_CONTEXT);
			if(filter instanceof FlexiTableExtendedFilter extendedFilter) {
				List<String> values = extendedFilter.getValues();
				if(values != null && !values.isEmpty()) {
					return values.stream()
							.map(RoomActivityLogContext::valueOf)
							.collect(Collectors.toSet());
				}
			}
			return null;
		}

		private boolean acceptActivities(RoomActivityLogRow row, Set<String> activities) {
			if (activities == null || activities.isEmpty()) {
				return true;
			}
			return activities.contains(row.getTranslatedActivity());
		}

		private Set<String> getActivities(List<FlexiTableFilter> filters) {
			FlexiTableFilter filter = FlexiTableFilter.getFilter(filters, RoomActivityLogController.FILTER_ACTIVITY);
			if(filter instanceof FlexiTableExtendedFilter extendedFilter) {
				List<String> values = extendedFilter.getValues();
				if(values != null && !values.isEmpty()) {
					return new HashSet<>(values);
				}
			}
			return null;
		}

		private <T> boolean acceptKeys(T row, Set<Long> keys, Function<T, Long> keyExtractor) {
			if (keys == null || keys.isEmpty()) {
				return true;
			}
			Long key = keyExtractor.apply(row);
			if (key == null) {
				return false;
			}
			return keys.contains(key);
		}

		private Set<Long> getKeys(List<FlexiTableFilter> filters, String filterKey) {
			FlexiTableFilter filter = FlexiTableFilter.getFilter(filters, filterKey);
			if (filter instanceof FlexiTableExtendedFilter extendedFilter) {
				List<String> values = extendedFilter.getValues();
				if (values != null && !values.isEmpty()) {
					return values.stream()
							.map(Long::valueOf)
							.collect(Collectors.toSet());
				}
			}
			return null;
		}

		@Override
		public Object getValueAt(int row, int col) {
			RoomActivityLogRow activityRow = getObject(row);
			return getValueAt(activityRow, col);
		}

		@Override
		public Object getValueAt(RoomActivityLogRow activityRow, int col) {
			if(col >= 0 && col < COLS.length) {
				return switch(COLS[col]) {
					case date -> activityRow.getDate();
					case context -> activityRow.getContext();
					case object -> activityRow.getObject();
					case activity -> activityRow.getTranslatedActivity();
					case valueOriginal -> activityRow.getValueOriginal();
					case valueNew -> activityRow.getValueNew();
					case user -> activityRow.getDoerDisplayName();
				};
			}

			return "ERROR";
		}

		@Override
		public void setObjects(List<RoomActivityLogRow> objects) {
			backups = new ArrayList<>(objects);
			super.setObjects(objects);
		}

		public enum RoomActivityLogCols implements FlexiSortableColumnDef {
			date("activity.log.date"),
			context("activity.log.context"),
			object("activity.log.object"),
			activity("activity.log.activity"),
			valueOriginal("activity.log.value.original"),
			valueNew("activity.log.value.new"),
			user("activity.log.user");

			private final String i18nKey;

			private RoomActivityLogCols(String i18nKey) {
				this.i18nKey = i18nKey;
			}

			@Override
			public String i18nHeaderKey() {
				return i18nKey;
			}

			@Override
			public boolean sortable() {
				return this == date;
			}

			@Override
			public String sortKey() {
				return name();
			}
		}

}
