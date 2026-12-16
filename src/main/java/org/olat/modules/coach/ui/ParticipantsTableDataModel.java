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
package org.olat.modules.coach.ui;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.olat.basesecurity.Group;
import org.olat.basesecurity.IdentityPowerSearchQueries;
import org.olat.basesecurity.model.OrganisationWithParents;
import org.olat.core.CoreSpringFactory;
import org.olat.core.commons.persistence.SortKey;
import org.olat.core.gui.components.form.flexible.elements.FlexiTableExtendedFilter;
import org.olat.core.gui.components.form.flexible.elements.FlexiTableFilter;
import org.olat.core.gui.components.form.flexible.impl.elements.table.DefaultFlexiTableDataModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FilterableFlexiTableModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiSortableColumnDef;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableColumnModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.SortableFlexiTableDataModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.SortableFlexiTableModelDelegate;
import org.olat.core.gui.control.generic.ajax.autocompletion.ListProvider;
import org.olat.core.gui.control.generic.ajax.autocompletion.ListReceiver;
import org.olat.core.gui.util.CSSHelper;
import org.olat.core.id.Identity;
import org.olat.core.id.Organisation;
import org.olat.core.util.DateUtils;
import org.olat.core.util.StringHelper;
import org.olat.modules.coach.manager.CoachingDAO;
import org.olat.modules.coach.model.ParticipantStatisticsEntry;
import org.olat.modules.coach.model.SearchParticipantsStatisticsParams;
import org.olat.modules.curriculum.CurriculumModule;
import org.olat.resource.accesscontrol.ConfirmationByEnum;
import org.olat.user.UserManager;
import org.olat.user.propertyhandlers.UserPropertyHandler;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 
 * Initial date: 13 mai 2025<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 *
 */
public class ParticipantsTableDataModel extends DefaultFlexiTableDataModel<ParticipantStatisticsEntry>
	implements SortableFlexiTableDataModel<ParticipantStatisticsEntry>, FilterableFlexiTableModel, ListProvider {
	
	private static final ParticipantCols[] COLS = ParticipantCols.values();
	private static final int MAX_ENTRIES = 10;

	private List<ParticipantStatisticsEntry> backupList;
	
	private final Locale locale;
	private final Identity identity;
	private final ParticipantsListUIFactory uifactory;
	private final SearchParticipantsStatisticsParams params;
	private final List<UserPropertyHandler> userPropertyHandlers;
	
	private boolean reservationsLoaded;
	private boolean organisationsLoaded;
	private boolean statmentsAndCompletionLoaded;
	
	@Autowired
	private CoachingDAO coachingDao;
	@Autowired
	private UserManager userManager;
	@Autowired
	private CurriculumModule curriculumModule;
	@Autowired
	private IdentityPowerSearchQueries identityPowerSearchQueries;
	
	public ParticipantsTableDataModel(List<UserPropertyHandler> userPropertyHandlers,
			FlexiTableColumnModel columnModel, Identity identity, SearchParticipantsStatisticsParams params, ParticipantsListUIFactory uifactory, Locale locale) {
		super(columnModel);
		CoreSpringFactory.autowireObject(this);
		this.params = params;
		this.locale = locale;
		this.identity = identity;
		this.uifactory = uifactory;
		this.userPropertyHandlers = userPropertyHandlers;
	}
	
	@Override
	public int getMaxEntries() {
		return MAX_ENTRIES;
	}
	
	@Override
	public void getResult(String searchValue, ListReceiver receiver) {
		int maxEntries = MAX_ENTRIES;
		boolean hasMore = false;
		searchValue = searchValue.toLowerCase();
		List<ParticipantStatisticsEntry> objs = getObjects();
		for (Iterator<ParticipantStatisticsEntry> it_res = objs.iterator(); (hasMore=it_res.hasNext()) && maxEntries > 0;) {
			ParticipantStatisticsEntry entry = it_res.next();
			if(accept(searchValue, entry.getIdentityProps())) {
				maxEntries--;
				String key = entry.getIdentityKey().toString();
				String displayText = StringHelper.escapeHtml(userManager.getUserDisplayName(entry, userPropertyHandlers));
				receiver.addEntry(key, null, displayText, CSSHelper.CSS_CLASS_USER);
			}
		}					
		
		if(hasMore){
			receiver.addEntry(".....",".....");
		}		
	}
	
	@Override
	public void filter(String searchString, List<FlexiTableFilter> filters) {
		if(StringHelper.containsNonWhitespace(searchString) || !filters.isEmpty()) {
			final List<String> loweredSearchValues = tokenizeSearchString(searchString);
			final Set<Long> organisations = getFilteredOrganisations(filters);
			final ConfirmationByEnum confirmedBy = getFilteredConfirmedBy(filters);
			final Boolean notVisited = getFilteredNotVisited(filters);
			final String certificates = getFiltered(filters, AbstractParticipantsListController.FILTER_CERTIFICATES);
			final Boolean withCourses = getFilteredWithCourses(filters);
			final Boolean withoutCourses = getFilteredWithoutCourses(filters);
			final List<String> assessment = getFilteredList(filters, AbstractParticipantsListController.FILTER_ASSESSMENT);
			LocalDateTime now = DateUtils.toLocalDateTime(new Date());
			final String lastVisit = getFiltered(filters, AbstractParticipantsListController.FILTER_LAST_VISIT);
			
			if(organisations != null && !organisations.isEmpty()) {
				ensureLoaded(ParticipantCols.organisations.name());
			}
			if(assessment != null && !assessment.isEmpty()) {
				ensureLoaded(ParticipantCols.completion.name());	
			}
			if(confirmedBy != null) {
				ensureLoaded(ParticipantCols.reservationConfirmedByUser.name());
			}
			
			List<ParticipantStatisticsEntry> filteredRows = new ArrayList<>(backupList.size());
			for(ParticipantStatisticsEntry row:backupList) {
				boolean accept = accept(loweredSearchValues, row)
						&& acceptOrganisations(organisations, row)
						&& accept(confirmedBy, row)
						&& acceptNotVisited(notVisited, row)
						&& acceptCertificates(certificates, row)
						&& acceptWithCourses(withCourses, row)
						&& acceptWithoutCourses(withoutCourses, row)
						&& acceptAssessment(assessment, row)
						&& acceptLastVisit(lastVisit, now, row);
				if(accept) {
					filteredRows.add(row);
				}
			}
			super.setObjects(filteredRows);
		} else {
			super.setObjects(backupList);
		}
	}
	
	private List<String> tokenizeSearchString(String searchString) {
		List<String> searchValues = null;
		if(StringHelper.containsNonWhitespace(searchString)) {
			searchString = searchString.replaceAll(" ", ",");
			String[] values = searchString.split(",");
			searchValues = new ArrayList<>(values.length);
			for(String value:values) {
				if(StringHelper.containsNonWhitespace(value)) {
					searchValues.add(value.toLowerCase());
				}
			}
		}
		return searchValues;
	}
	
	private boolean acceptLastVisit(String ref, LocalDateTime now, ParticipantStatisticsEntry entry) {
		if(ref == null) return true;
		if(entry.getLastVisit() == null) return false;
		
		LocalDateTime lastVisit = DateUtils.toLocalDateTime(entry.getLastVisit());
		if(AbstractParticipantsListController.VISIT_LESS_1_DAY.equals(ref)) {
			return ChronoUnit.HOURS.between(lastVisit, now) < 24;
		}
		if(AbstractParticipantsListController.VISIT_LESS_1_WEEK.equals(ref)) {
			return ChronoUnit.WEEKS.between(lastVisit, now) < 1;
		}
		if(AbstractParticipantsListController.VISIT_LESS_4_WEEKS.equals(ref)) {
			return ChronoUnit.WEEKS.between(lastVisit, now) < 4;
		}
		if(AbstractParticipantsListController.VISIT_LESS_12_MONTHS.equals(ref)) {
			return ChronoUnit.MONTHS.between(lastVisit, now) < 12;
		}
		if(AbstractParticipantsListController.VISIT_MORE_12_MONTS.equals(ref)) {
			return ChronoUnit.MONTHS.between(lastVisit, now) >= 12;
		}
		return false;
	}
	
	private String getFiltered(List<FlexiTableFilter> filters, String filterName) {
    	FlexiTableFilter filter = FlexiTableFilter.getFilter(filters, filterName);
		if(filter instanceof FlexiTableExtendedFilter extendedFilter) {
			String filterValue = extendedFilter.getValue();
			if (StringHelper.containsNonWhitespace(filterValue)) {
				return filterValue;
			}
		}
		return null;
	}
	
	private List<String> getFilteredList(List<FlexiTableFilter> filters, String filterName) {
    	FlexiTableFilter filter = FlexiTableFilter.getFilter(filters, filterName);
		if(filter instanceof FlexiTableExtendedFilter extendedFilter) {
			List<String> filterValues = extendedFilter.getValues();
			return filterValues != null && !filterValues.isEmpty() ? filterValues : null;
		}
		return null;
	}
	
	private boolean acceptAssessment(List<String> refs, ParticipantStatisticsEntry entry) {
		if(refs == null || refs.isEmpty()) return true;
		
		return refs.stream().anyMatch(ref -> {
			return switch(ref) {
				// Passed
				case AbstractParticipantsListController.ASSESSMENT_PASSED_NONE
					-> entry.getSuccessStatus().numPassed() == 0;
				case AbstractParticipantsListController.ASSESSMENT_PASSED_PARTIALLY
					-> entry.getSuccessStatus().numPassed() > 0
						&& (entry.getSuccessStatus().numFailed() > 0 || entry.getSuccessStatus().numUndefined() > 0);
				case AbstractParticipantsListController.ASSESSMENT_PASSED_ALL
					-> entry.getSuccessStatus().numPassed() > 0
						&& entry.getSuccessStatus().numFailed() == 0 && entry.getSuccessStatus().numUndefined() == 0;
				
				// Not passed
				case AbstractParticipantsListController.ASSESSMENT_NOT_PASSED_NONE
					-> entry.getSuccessStatus().numFailed() == 0;
				case AbstractParticipantsListController.ASSESSMENT_NOT_PASSED_PARTIALLY
					-> entry.getSuccessStatus().numFailed() > 0
						&& (entry.getSuccessStatus().numPassed() > 0 || entry.getSuccessStatus().numUndefined() > 0);
				case AbstractParticipantsListController.ASSESSMENT_NOT_PASSED_ALL
					-> entry.getSuccessStatus().numFailed() > 0
						&& entry.getSuccessStatus().numPassed() == 0 && entry.getSuccessStatus().numUndefined() == 0;
				default -> false;
			};
		});
	}
	
	private Boolean getFilteredWithCourses(List<FlexiTableFilter> filters) {
    	FlexiTableFilter organisationsFilter = FlexiTableFilter.getFilter(filters, AbstractParticipantsListController.FILTER_WITH_COURSES);
		if(organisationsFilter instanceof FlexiTableExtendedFilter extendedFilter) {
			String filterValue = extendedFilter.getValue();
			if (AbstractParticipantsListController.FILTER_WITH_COURSES.equals(filterValue)) {
				return Boolean.TRUE;
			}
		}
		return null;
	}
	
	private boolean acceptWithCourses(Boolean with, ParticipantStatisticsEntry entry) {
		if(with == null) return true;
		
		return Boolean.TRUE.equals(with) && entry.getEntries().numOfEntries() > 0;
	}

	private Boolean getFilteredWithoutCourses(List<FlexiTableFilter> filters) {
    	FlexiTableFilter organisationsFilter = FlexiTableFilter.getFilter(filters, AbstractParticipantsListController.FILTER_WITHOUT_COURSES);
		if(organisationsFilter instanceof FlexiTableExtendedFilter extendedFilter) {
			String filterValue = extendedFilter.getValue();
			if (AbstractParticipantsListController.FILTER_WITHOUT_COURSES.equals(filterValue)) {
				return Boolean.TRUE;
			}
		}
		return null;
	}
	
	private boolean acceptWithoutCourses(Boolean without, ParticipantStatisticsEntry entry) {
		if(without == null) return true;
		
		return Boolean.TRUE.equals(without) && entry.getEntries().numOfEntries() == 0;
	}
	
	private boolean acceptCertificates(String ref, ParticipantStatisticsEntry entry) {
		if(ref == null) return true;
		
		return (AbstractParticipantsListController.CERTIFICATES_WITH.equals(ref) && entry.getCertificates().numOfCertificates() > 0)
				|| (AbstractParticipantsListController.CERTIFICATES_WITHOUT.equals(ref) && entry.getCertificates().numOfCertificates() == 0)
				|| (AbstractParticipantsListController.CERTIFICATES_INVALID.equals(ref) && entry.getCertificates().numOfCoursesWithInvalidCertificates() > 0);
	}

	private Boolean getFilteredNotVisited(List<FlexiTableFilter> filters) {
    	FlexiTableFilter filter = FlexiTableFilter.getFilter(filters, AbstractParticipantsListController.FILTER_NOT_VISITED);
		if(filter instanceof FlexiTableExtendedFilter extendedFilter) {
			String filterValue = extendedFilter.getValue();
			if (AbstractParticipantsListController.FILTER_NOT_VISITED.equals(filterValue)) {
				return Boolean.TRUE;
			}
		}
		return null;
	}
	
	private boolean acceptNotVisited(Boolean notVisited, ParticipantStatisticsEntry entry) {
		if(notVisited == null) return true;
		
		return (Boolean.TRUE.equals(notVisited) && entry.getEntries().numOfNotVisited() > 0);
	}
	
	private ConfirmationByEnum getFilteredConfirmedBy(List<FlexiTableFilter> filters) {
    	FlexiTableFilter filter = FlexiTableFilter.getFilter(filters, AbstractParticipantsListController.FILTER_TO_BE_CONFIRMED);
		if(filter instanceof FlexiTableExtendedFilter extendedFilter) {
			String filterValue = extendedFilter.getValue();
			if (AbstractParticipantsListController.CONFIRMED_BY_USER.equals(filterValue)) {
				return ConfirmationByEnum.PARTICIPANT;
			}
			if (AbstractParticipantsListController.CONFIRMED_BY_ADMIN.equals(filterValue)) {
				return ConfirmationByEnum.ADMINISTRATIVE_ROLE;
			}
		}
		return null;
    }
	
	private boolean accept(ConfirmationByEnum confirmedBy, ParticipantStatisticsEntry entry) {
		if(confirmedBy == null ) return true;
		
		return (ConfirmationByEnum.ADMINISTRATIVE_ROLE.equals(confirmedBy) && entry.getReservationsConfirmedByAdmin() > 0)
				|| (ConfirmationByEnum.PARTICIPANT.equals(confirmedBy) && entry.getReservationsConfirmedByUser() > 0);
	}
	
	private Set<Long> getFilteredOrganisations(List<FlexiTableFilter> filters) {
    	FlexiTableFilter filter = FlexiTableFilter.getFilter(filters, AbstractParticipantsListController.FILTER_ORGANISATIONS);
		if(filter instanceof FlexiTableExtendedFilter extendedFilter) {
			List<String> filterValues = extendedFilter.getValues();
			if (filterValues != null && !filterValues.isEmpty()) {
				return filterValues.stream()
						.map(Long::valueOf)
						.collect(Collectors.toSet());
			}
		}
		return null;
    }
	
	private boolean acceptOrganisations(Set<Long> organisationsKeys, ParticipantStatisticsEntry entry) {
		if(organisationsKeys == null || organisationsKeys.isEmpty()) return true;
		
		List<OrganisationWithParents> organisations = entry.getOrganisations();
		return organisations == null || organisations.isEmpty()
			? false
			: organisations.stream().anyMatch(org -> organisationsKeys.contains(org.getKey()));
	}
	
	private boolean accept(List<String> searchValues, ParticipantStatisticsEntry entry) {
		if(searchValues == null || searchValues.isEmpty()) return true;
		
		String[] userProperties = entry.getIdentityProps();
		boolean allOk = true;
		for(String searchValue:searchValues) {
			allOk &= accept(searchValue, userProperties);
		}
		return allOk;
	}

	private boolean accept(String searchValue, String[] userProperties) {
		for(int i=userProperties.length; i-->0; ) {
			String userProp = userProperties[i];
			if(StringHelper.searchFuzzy(userProp, searchValue)) {
				return true;
			}
		}
		return false;
	}

	@Override
	public void sort(SortKey orderBy) {
		if(orderBy != null && backupList != null) {
			ensureLoaded(orderBy.getKey());
			super.setObjects(new SortableFlexiTableModelDelegate<>(orderBy, this, null).sort());
		}
	}
	
	/**
	 * The main query with the complete list of participants loads
	 * the number of courses, courses visited, last visit and certificates.
	 * 
	 * @param column The column name
	 */
	private void ensureLoaded(String column) {
		if(!statmentsAndCompletionLoaded && (ParticipantCols.completion.name().equalsIgnoreCase(column)
				|| ParticipantCols.successStatus.name().equalsIgnoreCase(column))) {
			loadParticipantsStatistics(backupList, true, false, false);
			statmentsAndCompletionLoaded = true;
		} else if(!organisationsLoaded && ParticipantCols.organisations.name().equalsIgnoreCase(column)) {
			loadParticipantsStatistics(backupList, false, false, true);
			organisationsLoaded = true;
		} else if(!reservationsLoaded && (ParticipantCols.reservationConfirmedByUser.name().equalsIgnoreCase(column)
				|| ParticipantCols.reservationConfirmedByAdmin.name().equalsIgnoreCase(column))) {
			loadParticipantsStatistics(backupList, false, true, false);
			reservationsLoaded = true;
		}
	}

	@Override
	public Object getValueAt(int row, int col) {
		ParticipantStatisticsEntry student = getObject(row);
		return getValueAt(student, col);
	}
	
	@Override
	public Object getValueAt(ParticipantStatisticsEntry statisticsEntry, int col) {
		if(col >= 0 && col < COLS.length) {
			return switch(COLS[col]) {
				case portrait -> statisticsEntry.getPortraitComp();
				case status -> statisticsEntry.getOnlineStatus();
				case courses -> statisticsEntry.getEntries().numOfEntries();
				case coursesNotAttended -> statisticsEntry.getEntries().numOfNotVisited();
				case lastVisit -> statisticsEntry.getLastVisit();
				case completion -> statisticsEntry.getAverageCompletion();
				case successStatus -> statisticsEntry.getSuccessStatus();
				case certificates -> statisticsEntry.getCertificates();
				case reservationConfirmedByUser -> statisticsEntry.getReservationsConfirmedByUser();
				case reservationConfirmedByAdmin -> statisticsEntry.getReservationsConfirmedByAdmin();
				case organisations -> statisticsEntry.getOrganisations();
				case tools -> Boolean.TRUE;
				default -> "ERROR";
			};
		}

		int propPos = col - UserListController.USER_PROPS_OFFSET;
		return statisticsEntry.getIdentityProp(propPos);
	}
	
	@Override
	public void setObjects(List<ParticipantStatisticsEntry> objects) {
		this.backupList = objects;
		super.setObjects(objects);
	}
	
	@Override
	public void preload(int firstRow, int maxResults) {
		loadModel(false);
		if(maxResults == -1) {
			maxResults = getRowCount() - firstRow;
		}
		preloadRows(firstRow, maxResults);
	}
	
	public void loadModel(boolean reset) {
		if(reset) {
			backupList = null;
			organisationsLoaded = false;
			reservationsLoaded = false;
			statmentsAndCompletionLoaded = false;
		}
		if(backupList == null) {
			List<Group> organisationsGroups = params.getOrganisations() == null
					? List.of()
					: params.getOrganisations().stream().map(Organisation::getGroup).toList();
			List<ParticipantStatisticsEntry> statsEntries = coachingDao.loadParticipantsCoursesStatistics(identity, params.getRoles(),
				organisationsGroups, params.getRelationRole(), userPropertyHandlers, locale);

			if(params.getRelationRole() != null) {
				Map<Long,ParticipantStatisticsEntry> statisticsEntries = statsEntries.stream()
						.collect(Collectors.toMap(ParticipantStatisticsEntry::getIdentityKey, e -> e, (u, _) -> u));
				coachingDao.loadRelationUsers(identity, params.getRelationRole(), statsEntries, statisticsEntries, userPropertyHandlers, locale);
			}
			
			if(!params.getOrganisations().isEmpty()) {
				// Load members which are not in a course
				Map<Long,ParticipantStatisticsEntry> statisticsEntries = statsEntries.stream()
						.collect(Collectors.toMap(ParticipantStatisticsEntry::getIdentityKey, e -> e, (u, _) -> u));
				coachingDao.loadOrganisationsMembers(organisationsGroups, params.excludedRoles(),
						statsEntries, statisticsEntries, userPropertyHandlers, locale);
				
				// Remove guests and invites, set managers as read-only
				Set<Long> excluded = coachingDao.loadOrganisationMemberKeys(organisationsGroups, params.excludedRoles());
				Set<Long> readOnly = coachingDao.loadOrganisationMemberKeys(organisationsGroups, params.readOnlyRoles());
				List<ParticipantStatisticsEntry> filteredEntries = new ArrayList<>(statsEntries.size());
				for(ParticipantStatisticsEntry entry:statsEntries) {
					if(excluded.contains(entry.getIdentityKey())) {
						continue;
					}
					entry.setReadOnlyDueToAdditionalOrgRoles(readOnly.contains(entry.getIdentityKey()));
					filteredEntries.add(entry);
				}
				statsEntries = filteredEntries;
			}
			
			setObjects(statsEntries);
		}
	}
	
	private void preloadRows(int firstResult, int maxResults) {
		List<ParticipantStatisticsEntry> rows = new ArrayList<>(maxResults);
		List<ParticipantStatisticsEntry> entriesRows = getObjects();
		for(int i=firstResult; i<entriesRows.size() && i<(firstResult + maxResults); i++) {
			ParticipantStatisticsEntry backupRow = entriesRows.get(i);
			rows.add(backupRow);
		}
		loadParticipantsStatistics(rows, true, true, true);
		uifactory.forgeRows(rows);
	}
	
	private void loadParticipantsStatistics(List<ParticipantStatisticsEntry> statsEntries,
			boolean withStatmentsAndCompletion, boolean withReservations, boolean withOrganisations) {
		List<Group> organisationsGroups =  params.getOrganisations().stream()
				.map(Organisation::getGroup)
				.toList();
		Map<Long,ParticipantStatisticsEntry> statisticsEntries = statsEntries.stream()
				.collect(Collectors.toMap(ParticipantStatisticsEntry::getIdentityKey, e -> e, (u, _) -> u));
		
		if(withStatmentsAndCompletion) {
			coachingDao.loadParticipantsStatementsAndCompletions(identity, params.getRoles(),
				organisationsGroups, params.getRelationRole(),
				params.withCourseStatus(), params.withCourseCompletion(), statisticsEntries);
		}
		
		if(params.withReservations() && withReservations) {
			for(ParticipantStatisticsEntry entry:statsEntries) {
				entry.resetReservations();
			}
			if(curriculumModule.isEnabled()) {
				coachingDao.loadCurriculumElementsReservations(identity, params.getRoles(),
					organisationsGroups, params.getRelationRole(), statisticsEntries);
			}
			coachingDao.loadRepositoryEntryReservation(identity, params.getRoles(),
				organisationsGroups, params.getRelationRole(), statisticsEntries);
		}
		
		if(params.withOrganisations() && withOrganisations) {
			identityPowerSearchQueries.appendOrganisations(statsEntries);
		}
	}
	
	public enum ParticipantCols implements FlexiSortableColumnDef {
		portrait("user.portrait"),
		status("table.header.identity.status"),
		courses("table.header.courses"),
		coursesNotAttended("table.header.courses.not.attended"),
		lastVisit("table.header.last.visit"),
		completion("table.header.completion"),
		successStatus("table.header.success.status"),
		certificates("table.header.certificates"),
		reservationConfirmedByUser("table.header.reservation.confirmed.user"),
		reservationConfirmedByAdmin("table.header.reservation.confirmed.admin"),
		organisations("table.header.organisations"),
		tools("action.more");
		
		private final String i18nKey;
		
		private ParticipantCols(String i18nKey) {
			this.i18nKey = i18nKey;
		}
		
		@Override
		public String i18nHeaderKey() {
			return i18nKey;
		}

		@Override
		public boolean sortable() {
			return this != portrait;
		}

		@Override
		public String sortKey() {
			return name();
		}

		public static ParticipantCols getValueAt(int ordinal) {
			if(ordinal >= 0 && ordinal < values().length) {
				return values()[ordinal];
			}
			return null;
		}
	}
	
	public interface ParticipantsListUIFactory {
	
		void forgeRows(List<ParticipantStatisticsEntry> rows);
	}
}
