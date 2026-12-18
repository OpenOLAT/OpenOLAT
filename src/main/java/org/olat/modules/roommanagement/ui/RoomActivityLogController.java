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
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.apache.logging.log4j.Logger;
import org.olat.basesecurity.OrganisationService;
import org.olat.basesecurity.model.OrganisationRefImpl;
import org.olat.core.commons.controllers.activity.ActivityLogController;
import org.olat.core.commons.persistence.SortKey;
import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.form.flexible.FormItem;
import org.olat.core.gui.components.form.flexible.FormItemContainer;
import org.olat.core.gui.components.form.flexible.elements.FlexiTableElement;
import org.olat.core.gui.components.form.flexible.elements.FlexiTableExtendedFilter;
import org.olat.core.gui.components.form.flexible.elements.FlexiTableFilterValue;
import org.olat.core.gui.components.form.flexible.elements.FlexiTableSortOptions;
import org.olat.core.gui.components.form.flexible.impl.FormBasicController;
import org.olat.core.gui.components.form.flexible.impl.FormEvent;
import org.olat.core.gui.components.form.flexible.impl.elements.table.CssCellRenderer;
import org.olat.core.gui.components.form.flexible.impl.elements.table.DefaultFlexiColumnModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableColumnModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableDataModelFactory;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableSearchEvent;
import org.olat.core.gui.components.form.flexible.impl.elements.table.filter.FlexiTableDateRangeFilter;
import org.olat.core.gui.components.form.flexible.impl.elements.table.filter.FlexiTableDateRangeFilter.DateRange;
import org.olat.core.gui.components.form.flexible.impl.elements.table.filter.FlexiTableMultiSelectionFilter;
import org.olat.core.gui.components.form.flexible.impl.elements.table.tab.FlexiFiltersTab;
import org.olat.core.gui.components.form.flexible.impl.elements.table.tab.FlexiFiltersTabFactory;
import org.olat.core.gui.components.form.flexible.impl.elements.table.tab.FlexiTableFilterTabEvent;
import org.olat.core.gui.components.form.flexible.impl.elements.table.tab.TabSelectionBehavior;
import org.olat.core.gui.components.util.SelectionValues;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.id.Identity;
import org.olat.core.id.Organisation;
import org.olat.core.logging.Tracing;
import org.olat.core.util.DateUtils;
import org.olat.core.util.Formatter;
import org.olat.core.util.StringHelper;
import org.olat.core.util.Util;
import org.olat.modules.lecture.LectureBlock;
import org.olat.modules.roommanagement.Building;
import org.olat.modules.roommanagement.Room;
import org.olat.modules.roommanagement.RoomBooking;
import org.olat.modules.roommanagement.RoomManagementService;
import org.olat.modules.roommanagement.RoomModuleLog;
import org.olat.modules.roommanagement.RoomStatus;
import org.olat.modules.roommanagement.manager.RoomManagementXStream;
import org.olat.modules.roommanagement.model.BuildingRefImpl;
import org.olat.modules.roommanagement.model.RoomModuleLogSearchParameters;
import org.olat.modules.roommanagement.ui.RoomActivityLogTableModel.RoomActivityLogCols;
import org.olat.user.UserManager;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Initial date: 17 Dec 2026<br>
 * @author cpfranger, christoph.pfranger@frentix.com, <a href="https://www.frentix.com">https://www.frentix.com</a>
 */
public class RoomActivityLogController extends FormBasicController {

	private static final Logger logger = Tracing.createLoggerFor(RoomActivityLogController.class);

	static final String FILTER_CONTEXT = "context";
	static final String FILTER_ACTIVITY = "activity";
	static final String FILTER_IDENTITY = "user";
	static final String FILTER_DATE = "date";
	private static final String TAB_ID_LAST_7_DAYS = "Last7Days";
	private static final String TAB_ID_LAST_4_WEEKS = "Last4Weeks";
	private static final String TAB_ID_LAST_12_MONTH = "Last12Month";
	private static final String TAB_ID_ALL = "All";

	private RoomActivityLogTableModel dataModel;
	private FlexiTableElement tableEl;

	private final Formatter formatter;
	private final Map<Long, String> organisationKeyToName = new HashMap<>(1);
	private final Map<Long, String> buildingKeyToName = new HashMap<>(1);

	@Autowired
	private RoomManagementService roomManagementService;
	@Autowired
	private OrganisationService organisationService;
	@Autowired
	private UserManager userManager;

	public RoomActivityLogController(UserRequest ureq, WindowControl wControl) {
		super(ureq, wControl, null, "activity_log",
				Util.createPackageTranslator(ActivityLogController.class, ureq.getLocale()));
		formatter = Formatter.getInstance(getLocale());

		initForm(ureq);
	}

	@Override
	protected void initForm(FormItemContainer formLayout, Controller listener, UserRequest ureq) {
		FlexiTableSortOptions options = new FlexiTableSortOptions();
		options.setDefaultOrderBy(new SortKey(RoomActivityLogCols.date.name(), false));

		FlexiTableColumnModel columnsModel = FlexiTableDataModelFactory.createFlexiTableColumnModel();
		columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel(RoomActivityLogCols.date, new CssCellRenderer("o_nowrap")));
		columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel(RoomActivityLogCols.context, new RoomActivityLogContextRenderer()));
		columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel(RoomActivityLogCols.object));
		columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel(RoomActivityLogCols.activity));
		columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel(RoomActivityLogCols.valueOriginal, new RoomActivityLogValueRenderer()));
		columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel(RoomActivityLogCols.valueNew, new RoomActivityLogValueRenderer()));
		columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel(RoomActivityLogCols.user));

		dataModel = new RoomActivityLogTableModel(columnsModel, getLocale());
		tableEl = uifactory.addTableElement(getWindowControl(), "table", dataModel, 20, false, getTranslator(), formLayout);
		tableEl.setSearchEnabled(true);
		tableEl.setExportEnabled(true);
		tableEl.setSortSettings(options);

		initFilters();
		initFilterTabs(ureq);
		loadModel(true);
	}

	private void initFilterTabs(UserRequest ureq) {
		List<FlexiFiltersTab> tabs = new ArrayList<>();

		FlexiFiltersTab allTab = FlexiFiltersTabFactory.tabWithFilters(TAB_ID_ALL, translate("tab.all"),
				TabSelectionBehavior.clear, List.of());
		tabs.add(allTab);

		Date now = DateUtils.getStartOfDay(new Date());
		Date end = DateUtils.getEndOfDay(new Date());

		DateRange last7Days = new DateRange();
		last7Days.setStart(DateUtils.addDays(now, -7));
		last7Days.setEnd(end);
		FlexiFiltersTab last7DaysTab = FlexiFiltersTabFactory.tabWithImplicitFilters(TAB_ID_LAST_7_DAYS, translate("tab.last.7.days"),
				TabSelectionBehavior.clear, List.of(
						FlexiTableFilterValue.valueOf(FILTER_DATE, last7Days)));
		tabs.add(last7DaysTab);

		DateRange last4Weeks = new DateRange();
		last4Weeks.setStart(DateUtils.addWeeks(now, -4));
		last4Weeks.setEnd(end);
		FlexiFiltersTab last4WeeksTab = FlexiFiltersTabFactory.tabWithImplicitFilters(TAB_ID_LAST_4_WEEKS, translate("tab.last.4.weeks"),
				TabSelectionBehavior.clear, List.of(
						FlexiTableFilterValue.valueOf(FILTER_DATE, last4Weeks)));
		tabs.add(last4WeeksTab);

		DateRange last12Months = new DateRange();
		last12Months.setStart(DateUtils.addMonth(now, -12));
		last12Months.setEnd(end);
		FlexiFiltersTab last12MonthsTab = FlexiFiltersTabFactory.tabWithImplicitFilters(TAB_ID_LAST_12_MONTH, translate("tab.last.12.month"),
				TabSelectionBehavior.clear, List.of(
						FlexiTableFilterValue.valueOf(FILTER_DATE, last12Months)));
		tabs.add(last12MonthsTab);

		tableEl.setFilterTabs(true, tabs);
		tableEl.setSelectedFilterTab(ureq, allTab);
	}

	private void initFilters() {
		List<FlexiTableExtendedFilter> filters = new ArrayList<>(3);

		SelectionValues contextSV = new SelectionValues();
		for (RoomActivityLogContext context : RoomActivityLogContext.values()) {
			contextSV.add(SelectionValues.entry(context.name(), RoomUIHelper.getTranslatedLogContext(getTranslator(), context)));
		}
		filters.add(new FlexiTableMultiSelectionFilter(translate("activity.log.context"), FILTER_CONTEXT,
				contextSV, true));

		filters.add(new FlexiTableMultiSelectionFilter(translate("activity.log.activity"), FILTER_ACTIVITY,
				getActivityFilterValues(), true));

		List<Identity> doers = roomManagementService.searchLogDoers();
		if (doers != null && !doers.isEmpty()) {
			SelectionValues identityValues = new SelectionValues();
			doers.forEach(identity -> identityValues.add(
					SelectionValues.entry(
							identity.getKey().toString(),
							StringHelper.escapeHtml(userManager.getUserDisplayName(identity, getLocale())))));
			identityValues.sort(SelectionValues.VALUE_ASC);
			if (!identityValues.isEmpty()) {
				filters.add(new FlexiTableMultiSelectionFilter(translate("activity.log.user"), FILTER_IDENTITY,
						identityValues, true));
			}
		}

		FlexiTableDateRangeFilter dateFilter = new FlexiTableDateRangeFilter(translate("activity.log.date"), FILTER_DATE,
				true, true, getLocale());
		filters.add(dateFilter);

		tableEl.setFilters(true, filters, false, false);
	}

	private SelectionValues getActivityFilterValues() {
		SelectionValues filterSV = new SelectionValues();
		addSelectionValue(filterSV, translate("activity.created"));
		addSelectionValue(filterSV, translate("activity.deleted"));
		addSelectionValue(filterSV, translate("activity.status.changed"));
		addSelectionValue(filterSV, translate("activity.building.change.reference"));
		addSelectionValue(filterSV, translate("activity.building.change.description"));
		addSelectionValue(filterSV, translate("activity.building.change.color"));
		addSelectionValue(filterSV, translate("activity.building.change.address"));
		addSelectionValue(filterSV, translate("activity.building.change.info.url"));
		addSelectionValue(filterSV, translate("activity.building.change.info"));
		addSelectionValue(filterSV, translate("activity.building.change.organisations"));
		addSelectionValue(filterSV, translate("activity.room.change.reference"));
		addSelectionValue(filterSV, translate("activity.room.change.description"));
		addSelectionValue(filterSV, translate("activity.room.change.seats"));
		addSelectionValue(filterSV, translate("activity.room.change.info"));
		addSelectionValue(filterSV, translate("activity.room.change.admin.info"));
		addSelectionValue(filterSV, translate("activity.room.change.building"));
		addSelectionValue(filterSV, translate("activity.booking.change.room"));
		addSelectionValue(filterSV, translate("activity.booking.change.date"));
		filterSV.sort(SelectionValues.VALUE_ASC);
		return filterSV;
	}

	private void addSelectionValue(SelectionValues filterSV, String string) {
		filterSV.add(SelectionValues.entry(string, string));
	}

	public void reload() {
		loadModel(false);
		dataModel.filter(tableEl.getQuickSearchString(), tableEl.getFilters());
		tableEl.reset(false, false, true);
	}

	private void loadModel(boolean reset) {
		List<RoomModuleLog> logs = roomManagementService.searchLogs(new RoomModuleLogSearchParameters());
		List<RoomActivityLogRow> rows = new ArrayList<>();

		for (RoomModuleLog log : logs) {
			try {
				List<RoomActivityLogRow> logRows = toRows(log);
				if (logRows != null && !logRows.isEmpty()) {
					rows.addAll(logRows);
				}
			} catch (com.thoughtworks.xstream.security.ForbiddenClassException
					| com.thoughtworks.xstream.converters.ConversionException
					| com.thoughtworks.xstream.mapper.CannotResolveClassException e) {
				// Probably a org.hibernate.proxy.pojo.bytebuddy.SerializableProxy: ignore it.
				logger.warn("Error loading room activity log entry (key={})", log.getKey(), e);
			}
		}
		Collections.sort(rows, (r1, r2) -> r2.getDate().compareTo(r1.getDate()));

		dataModel.setObjects(rows);
		tableEl.reset(reset, reset, true);
	}

	private void filterModel() {
		dataModel.filter(tableEl.getQuickSearchString(), tableEl.getFilters());
		tableEl.reset(true, true, true);
	}

	@Override
	protected void formInnerEvent(UserRequest ureq, FormItem source, FormEvent event) {
		if (tableEl == source) {
			if (event instanceof FlexiTableSearchEvent || event instanceof FlexiTableFilterTabEvent) {
				filterModel();
			}
		}
		super.formInnerEvent(ureq, source, event);
	}

	@Override
	protected void formOK(UserRequest ureq) {
		//
	}

	private List<RoomActivityLogRow> toRows(RoomModuleLog log) {
		switch (log.getAction()) {
		case building_create: {
			List<RoomActivityLogRow> rows = new ArrayList<>(7);
			rows.add(createRow(log, RoomActivityLogContext.building, getBuildingObject(log), "activity.created", null, null));
			Building after = RoomManagementXStream.fromXml(log.getAfter(), Building.class);
			addBuildingAttributeChanges(rows, log, null, after);
			return rows;
		}
		case building_update: {
			List<RoomActivityLogRow> rows = new ArrayList<>(7);
			Building before = RoomManagementXStream.fromXml(log.getBefore(), Building.class);
			Building after = RoomManagementXStream.fromXml(log.getAfter(), Building.class);
			addBuildingAttributeChanges(rows, log, before, after);

			if (!Objects.equals(log.getBeforeStatus(), log.getAfterStatus())) {
				addRow(rows, log, RoomActivityLogContext.building, "activity.status.changed",
						parseStatus(log.getBeforeStatus()), parseStatus(log.getAfterStatus()));
			}
			return rows;
		}
		case building_update_organisation: {
			String valueOriginal = getOrganisationNames(log.getBefore());
			String valueNew = getOrganisationNames(log.getAfter());
			return List.of(createRow(log, RoomActivityLogContext.building, getBuildingObject(log),
					"activity.building.change.organisations", valueOriginal, valueNew));
		}
		case building_delete: {
			return List.of(createRow(log, RoomActivityLogContext.building, getBuildingObject(log), "activity.deleted", null, null));
		}
		case room_create: {
			List<RoomActivityLogRow> rows = new ArrayList<>(7);
			rows.add(createRow(log, RoomActivityLogContext.room, getRoomObject(log), "activity.created", null, null));
			Room after = RoomManagementXStream.fromXml(log.getAfter(), Room.class);
			addRoomAttributeChanges(rows, log, null, after);
			addIfChanged(rows, log, RoomActivityLogContext.room, "activity.room.change.building",
					null, getBuildingObject(log));
			return rows;
		}
		case room_update: {
			List<RoomActivityLogRow> rows = new ArrayList<>(7);
			Room before = RoomManagementXStream.fromXml(log.getBefore(), Room.class);
			Room after = RoomManagementXStream.fromXml(log.getAfter(), Room.class);
			addRoomAttributeChanges(rows, log, before, after);

			if (!Objects.equals(log.getBeforeStatus(), log.getAfterStatus())) {
				addRow(rows, log, RoomActivityLogContext.room, "activity.status.changed",
						parseStatus(log.getBeforeStatus()), parseStatus(log.getAfterStatus()));
			}
			return rows;
		}
		case room_update_building: {
			return List.of(createRow(log, RoomActivityLogContext.room, getRoomObject(log), "activity.room.change.building",
					getBuildingNameForKey(log.getBefore()), getBuildingNameForKey(log.getAfter())));
		}
		case room_delete: {
			return List.of(createRow(log, RoomActivityLogContext.room, getRoomObject(log), "activity.deleted", null, null));
		}
		case booking_create: {
			List<RoomActivityLogRow> rows = new ArrayList<>(2);
			rows.add(createRow(log, RoomActivityLogContext.booking, getBookingObject(log), "activity.created", null, null));
			addIfChanged(rows, log, RoomActivityLogContext.booking, "activity.booking.change.room",
					null, getRoomObject(log));
			return rows;
		}
		case booking_update: {
			List<RoomActivityLogRow> rows = new ArrayList<>(2);
			if (!Objects.equals(log.getBeforeStatus(), log.getAfterStatus())) {
				addRow(rows, log, RoomActivityLogContext.booking, "activity.booking.change.room",
						log.getBeforeStatus(), log.getAfterStatus());
			}

			RoomBooking before = RoomManagementXStream.fromXml(log.getBefore(), RoomBooking.class);
			RoomBooking after = RoomManagementXStream.fromXml(log.getAfter(), RoomBooking.class);
			String valueOriginal = valueOrBlank(before, RoomActivityLogController::getBookingDates, this::formatDates);
			String valueNew = valueOrBlank(after, RoomActivityLogController::getBookingDates, this::formatDates);
			if (!Objects.equals(valueOriginal, valueNew)) {
				addRow(rows, log, RoomActivityLogContext.booking, "activity.booking.change.date", valueOriginal, valueNew);
			}
			return rows;
		}
		case booking_delete:
		case booking_cascade_from_lecture_block: {
			return List.of(createRow(log, RoomActivityLogContext.booking, getBookingObject(log), "activity.deleted", null, null));
		}
		default:
			//
		}
		return null;
	}

	private static Date[] getBookingDates(RoomBooking booking) {
		return new Date[] { booking.getStartDate(), booking.getEndDate() };
	}

	private String formatDates(Date[] dates) {
		if (dates == null || dates[0] == null || dates[1] == null) {
			return "";
		}
		return formatter.formatDateAndTime(dates[0]) + " - " + formatter.formatDateAndTime(dates[1]);
	}

	private RoomStatus parseStatus(String status) {
		if (!StringHelper.containsNonWhitespace(status)) {
			return null;
		}
		try {
			return RoomStatus.valueOf(status);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	private String getOrganisationNames(String commaSeparatedKeys) {
		if (!StringHelper.containsNonWhitespace(commaSeparatedKeys)) {
			return "";
		}
		List<String> names = new ArrayList<>();
		for (String keyString : commaSeparatedKeys.split(",")) {
			if (StringHelper.containsNonWhitespace(keyString)) {
				Long key = Long.valueOf(keyString.trim());
				String name = organisationKeyToName.computeIfAbsent(key, k -> {
					Organisation organisation = organisationService.getOrganisation(new OrganisationRefImpl(k));
					return organisation != null ? organisation.getDisplayName() : k.toString();
				});
				names.add(name);
			}
		}
		return names.stream().sorted().collect(Collectors.joining(", "));
	}

	private String getBuildingNameForKey(String keyString) {
		if (!StringHelper.containsNonWhitespace(keyString)) {
			return "";
		}
		Long key = Long.valueOf(keyString.trim());
		return buildingKeyToName.computeIfAbsent(key, k -> {
			Building building = roomManagementService.getBuilding(new BuildingRefImpl(k));
			return building != null ? RoomUIHelper.getBuildingObject(building) : k.toString();
		});
	}

	private String getBuildingObject(RoomModuleLog log) {
		return RoomUIHelper.getBuildingObject(log.getBuilding());
	}

	private String getRoomObject(RoomModuleLog log) {
		return RoomUIHelper.getRoomObject(log.getRoom());
	}

	private String getBookingObject(RoomModuleLog log) {
		LectureBlock lectureBlock = log.getLectureBlock();
		return lectureBlock != null ? RoomUIHelper.getBookingObject(lectureBlock) : null;
	}

	private void addBuildingAttributeChanges(List<RoomActivityLogRow> rows, RoomModuleLog log, Building before, Building after) {
		addIfChanged(rows, log, RoomActivityLogContext.building, "activity.building.change.reference",
				valueOrBlank(before, Building::getExternalRef), valueOrBlank(after, Building::getExternalRef));
		addIfChanged(rows, log, RoomActivityLogContext.building, "activity.building.change.description",
				valueOrBlank(before, Building::getDescription), valueOrBlank(after, Building::getDescription));
		addIfChanged(rows, log, RoomActivityLogContext.building, "activity.building.change.color",
				valueOrBlank(before, Building::getColorCss), valueOrBlank(after, Building::getColorCss));
		addIfChanged(rows, log, RoomActivityLogContext.building, "activity.building.change.address",
				valueOrBlank(before, Building::getAddress), valueOrBlank(after, Building::getAddress));
		addIfChanged(rows, log, RoomActivityLogContext.building, "activity.building.change.info.url",
				valueOrBlank(before, Building::getInfoUrl), valueOrBlank(after, Building::getInfoUrl));
		addIfChanged(rows, log, RoomActivityLogContext.building, "activity.building.change.info",
				valueOrBlank(before, Building::getInfo), valueOrBlank(after, Building::getInfo));
	}

	private void addRoomAttributeChanges(List<RoomActivityLogRow> rows, RoomModuleLog log, Room before, Room after) {
		addIfChanged(rows, log, RoomActivityLogContext.room, "activity.room.change.reference",
				valueOrBlank(before, Room::getExternalRef), valueOrBlank(after, Room::getExternalRef));
		addIfChanged(rows, log, RoomActivityLogContext.room, "activity.room.change.description",
				valueOrBlank(before, Room::getDescription), valueOrBlank(after, Room::getDescription));
		addIfChanged(rows, log, RoomActivityLogContext.room, "activity.room.change.seats",
				valueOrBlank(before, Room::getSeats), valueOrBlank(after, Room::getSeats));
		addIfChanged(rows, log, RoomActivityLogContext.room, "activity.room.change.info",
				valueOrBlank(before, Room::getRoomInfo), valueOrBlank(after, Room::getRoomInfo));
		addIfChanged(rows, log, RoomActivityLogContext.room, "activity.room.change.admin.info",
				valueOrBlank(before, Room::getAdminInfo), valueOrBlank(after, Room::getAdminInfo));
	}

	private void addIfChanged(List<RoomActivityLogRow> rows, RoomModuleLog log, RoomActivityLogContext context,
			String activityI18nKey, Object valueOriginal, Object valueNew) {
		if (!Objects.equals(valueOriginal, valueNew)) {
			addRow(rows, log, context, activityI18nKey, valueOriginal, valueNew);
		}
	}

	private void addRow(List<RoomActivityLogRow> rows, RoomModuleLog log, RoomActivityLogContext context,
			String activityI18nKey, Object valueOriginal, Object valueNew) {
		String object = switch (context) {
			case building -> getBuildingObject(log);
			case room -> getRoomObject(log);
			case booking -> getBookingObject(log);
		};
		rows.add(createRow(log, context, object, activityI18nKey, valueOriginal, valueNew));
	}

	private RoomActivityLogRow createRow(RoomModuleLog log, RoomActivityLogContext context, String object,
			String activityI18nKey, Object valueOriginal, Object valueNew) {
		RoomActivityLogRow row = new RoomActivityLogRow();
		row.setDate(log.getCreationDate());
		row.setContext(context);
		row.setObject(object);
		if (activityI18nKey != null) {
			row.setTranslatedActivity(translate(activityI18nKey));
		}
		row.setValueOriginal(valueOriginal);
		row.setValueNew(valueNew);
		if (log.getDoer() != null) {
			row.setDoerDisplayName(userManager.getUserDisplayName(log.getDoer(), getLocale()));
			row.setIdentityKey(log.getDoer().getKey());
		}
		if (log.getBuilding() != null) {
			row.setBuildingKey(log.getBuilding().getKey());
		}
		if (log.getRoom() != null) {
			row.setRoomKey(log.getRoom().getKey());
		}
		if (log.getBooking() != null) {
			row.setBookingKey(log.getBooking().getKey());
		}
		return row;
	}

	private <T, R> String valueOrBlank(T object, Function<T, R> function) {
		return valueOrBlank(object, function, Object::toString);
	}

	private <T, R> String valueOrBlank(T object, Function<T, R> function, Function<R, String> stringFunction) {
		if (object != null) {
			try {
				R value = function.apply(object);
				if (value != null) {
					return stringFunction.apply(value);
				}
			} catch (Exception e) {
				//
			}
		}
		return "";
	}

}
