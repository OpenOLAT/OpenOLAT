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
package org.olat.modules.coach.reports;

import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.olat.basesecurity.GroupRoles;
import org.olat.basesecurity.OrganisationModule;
import org.olat.basesecurity.OrganisationRoles;
import org.olat.core.CoreSpringFactory;
import org.olat.core.gui.translator.Translator;
import org.olat.core.id.Identity;
import org.olat.core.id.OLATResourceable;
import org.olat.core.id.Organisation;
import org.olat.core.util.DateUtils;
import org.olat.core.util.StringHelper;
import org.olat.core.util.Util;
import org.olat.core.util.openxml.OpenXMLWorkbook;
import org.olat.core.util.openxml.OpenXMLWorksheet;
import org.olat.core.util.resource.OresHelper;
import org.olat.core.util.vfs.LocalFileImpl;
import org.olat.course.nodeaccess.NodeAccessService;
import org.olat.course.nodeaccess.NodeAccessType;
import org.olat.group.BusinessGroup;
import org.olat.group.BusinessGroupService;
import org.olat.modules.coach.manager.CoachingReportsDAO;
import org.olat.modules.coach.manager.CoachingReportsDAO.RepositoryEntryBookingKey;
import org.olat.modules.coach.model.UserOrder;
import org.olat.modules.curriculum.Curriculum;
import org.olat.modules.curriculum.CurriculumElement;
import org.olat.modules.curriculum.CurriculumService;
import org.olat.modules.curriculum.manager.BookingMembership;
import org.olat.modules.curriculum.manager.CurriculumAccountingDAO;
import org.olat.modules.curriculum.model.CurriculumAccountingSearchParams;
import org.olat.modules.curriculum.model.CurriculumElementRefImpl;
import org.olat.modules.curriculum.reports.SheetDefinition;
import org.olat.modules.curriculum.ui.CurriculumManagerRootController;
import org.olat.modules.lecture.LectureService;
import org.olat.modules.lecture.model.LectureBlockIdentityStatistics;
import org.olat.modules.lecture.model.LectureStatisticsSearchParameters;
import org.olat.repository.RepositoryEntry;
import org.olat.repository.RepositoryEntryEducationalType;
import org.olat.repository.RepositoryEntryRef;
import org.olat.repository.RepositoryManager;
import org.olat.repository.RepositoryService;
import org.olat.repository.model.RepositoryEntryRefImpl;
import org.olat.repository.ui.RepositoyUIFactory;
import org.olat.resource.accesscontrol.AccessControlModule;
import org.olat.resource.accesscontrol.BillingAddress;
import org.olat.resource.accesscontrol.manager.BookingOrdersSearchParams;
import org.olat.resource.accesscontrol.method.AccessMethodHandler;
import org.olat.resource.accesscontrol.model.AccessMethod;
import org.olat.resource.accesscontrol.ui.OrdersDataModel;
import org.olat.resource.accesscontrol.ui.PriceFormat;
import org.olat.user.UserManager;
import org.olat.user.propertyhandlers.CustomerNumberPropertyHandler;
import org.olat.user.propertyhandlers.UserPropertyHandler;

/**
 * Initial date: 2025-01-29<br>
 *
 * @author cpfranger, christoph.pfranger@frentix.com, <a href="https://www.frentix.com">https://www.frentix.com</a>
 */
public class BookingOrdersReportConfiguration extends AbstractBookingReportConfiguration {

	@Override
	public boolean hasAccess(ReportConfigurationAccessSecurityCallback secCallback) {
		return secCallback.isCoachingContext() && secCallback.isShowInvoicesReports();
	}

	@Override
	protected String getI18nParametersPrefix() {
		return "report.params.openBookingOrders";
	}

	@Override
	protected String getI18nCategoryKey() {
		return "report.category.bookingOrders";
	}

	@Override
	protected Translator getTranslator(Locale locale) {
		return Util.createPackageTranslator(AbstractReportConfiguration.class, locale,
				Util.createPackageTranslator(CurriculumManagerRootController.class, locale,
				Util.createPackageTranslator(RepositoryService.class, locale,
				Util.createPackageTranslator(OrdersDataModel.class, locale))));
	}
	
	@Override
	public void generateReport(Identity coach, ReportParameters params, Locale locale, LocalFileImpl output, String url) {
		List<UserPropertyHandler> userPropertyHandlers = getUserPropertyHandlers();
		
		Translator translator = getTranslator(locale);
		List<UserOrder> bookingOrders = loadBookings(coach, params, userPropertyHandlers, translator);
		Map<String, String> accessTypeToName = getAccessTypeToName(bookingOrders, locale);
		List<SheetDefinition> sheetDefs = new ArrayList<>();
		for(Map.Entry<String, String> entry: accessTypeToName.entrySet()) {
			sheetDefs.add(new SheetDefinition(entry.getKey(), entry.getValue()));
		}
		
		Collections.sort(sheetDefs, new SheetDefinitionComparator());
		sheetDefs.add(0, new SheetDefinition(null, translator.translate("report.booking.all")));
		
		List<String> worksheetNames = new ArrayList<>(sheetDefs.stream().map(SheetDefinition::name).toList());
		worksheetNames.add(getMetadataSheetName(locale));
		
		try (OutputStream out = new FileOutputStream(output.getBasefile());
			 OpenXMLWorkbook workbook = new OpenXMLWorkbook(out, worksheetNames.size(), worksheetNames)) {
			
			for(SheetDefinition sheetDef:sheetDefs) {
				List<UserOrder> typedBookingOrders = sheetDef.type() == null
						? bookingOrders
						: filterBookingOrders(bookingOrders, sheetDef.type());
				
				Collections.sort(typedBookingOrders, new BookingComparator());
			
				OpenXMLWorksheet sheet = workbook.nextWorksheet();
				sheet.setHeaderRows(1);
				generateHeader(sheet, userPropertyHandlers, locale);
				for(UserOrder userOrder:typedBookingOrders) {
					generateDataRow(workbook, sheet, userPropertyHandlers, userOrder, accessTypeToName, translator);
				}
			}
			
			generateCoachingMetadataSheet(workbook, params, url, coach, locale);
		} catch (IOException e) {
			throw new ReportGenerationException("Unable to generate export", e);
		}
	}
	
	private Map<String, String> getAccessTypeToName(List<UserOrder> bookingOrders, Locale locale) {
		Set<String> accessTypes = bookingOrders.stream().map(UserOrder::getAccessMethod).filter(Objects::nonNull)
				.map(AccessMethod::getType).collect(Collectors.toSet());
		AccessControlModule accessControlModule = CoreSpringFactory.getImpl(AccessControlModule.class);
		Map<String, String> accessTypeToName = new HashMap<>();
		for (String accessType : accessTypes) {
			AccessMethodHandler accessMethodHandler = accessControlModule.getAccessMethodHandler(accessType);
			if (accessMethodHandler != null) {
				accessTypeToName.put(accessType, accessMethodHandler.getMethodName(locale));
			}
		}
		return accessTypeToName;
	}
	
	private List<UserOrder> filterBookingOrders(List<UserOrder> bookingOrders, String type) {
		List<UserOrder> filteredOrders = new ArrayList<>();
		for(UserOrder bookingOrder:bookingOrders) {
			AccessMethod method = bookingOrder.getAccessMethod();
			if(method != null && type.equals(method.getType())) {
				filteredOrders.add(bookingOrder);
			}
		}
		return filteredOrders;
	}

	@Override
	public int generateCustomHeaderColumns(OpenXMLWorksheet.Row header, int pos, Translator translator) {
		header.addCell(pos++, translator.translate("export.header.membership.status"));
		header.addCell(pos++, translator.translate("export.header.curriculum"));
		header.addCell(pos++, translator.translate("export.header.ext.ref"));
		header.addCell(pos++, translator.translate("export.header.curriculum.org.id"));
		header.addCell(pos++, translator.translate("export.header.curriculum.org.name"));
		header.addCell(pos++, translator.translate("export.header.title")); // Course title
		header.addCell(pos++, translator.translate("export.header.ext.ref"));
		header.addCell(pos++, translator.translate("export.header.resource.type"));
		header.addCell(pos++, translator.translate("export.header.status"));
		header.addCell(pos++, translator.translate("export.header.implementation.format"));// Implementation format
		header.addCell(pos++, translator.translate("export.header.execution.from"));
		header.addCell(pos++, translator.translate("export.header.execution.to"));
		header.addCell(pos++, translator.translate("export.header.location"));
		
		header.addCell(pos++, translator.translate("export.header.booking.number"));
		header.addCell(pos++, translator.translate("export.header.booking.status"));
		header.addCell(pos++, translator.translate("export.header.offer"));
		header.addCell(pos++, translator.translate("export.header.offer.type"));
		header.addCell(pos++, translator.translate("export.header.cost.center"));
		header.addCell(pos++, translator.translate("export.header.account"));
		header.addCell(pos++, translator.translate("export.header.po.number"));
		header.addCell(pos++, translator.translate("export.header.order.comment"));
		header.addCell(pos++, translator.translate("export.header.order.date"));
		header.addCell(pos++, translator.translate("report.header.last.modified"));
		header.addCell(pos++, translator.translate("export.header.price"));
		header.addCell(pos++, translator.translate("export.header.cancellation.fee"));
		header.addCell(pos++, translator.translate("export.header.billing.address"));
		boolean customerNumberEnabled = CoreSpringFactory.getImpl(OrganisationModule.class).isCustomerNumberEnabled();
		if(customerNumberEnabled) {
			header.addCell(pos++, translator.translate("report.header.billing.address.customer.number"));
		}
		header.addCell(pos++, translator.translate("export.header.name.company"));
		header.addCell(pos++, translator.translate("export.header.addition"));
		header.addCell(pos++, translator.translate("export.header.address.line", "1"));
		header.addCell(pos++, translator.translate("export.header.address.line", "2"));
		header.addCell(pos++, translator.translate("export.header.address.line", "3"));
		header.addCell(pos++, translator.translate("export.header.address.line", "4"));
		header.addCell(pos++, translator.translate("export.header.po.box"));
		header.addCell(pos++, translator.translate("export.header.region"));
		header.addCell(pos++, translator.translate("export.header.zip"));
		header.addCell(pos++, translator.translate("export.header.city"));
		header.addCell(pos++, translator.translate("export.header.country"));
		header.addCell(pos++, translator.translate("export.header.billing.address.org.id"));
		header.addCell(pos++, translator.translate("export.header.billing.address.org.name"));
		if(customerNumberEnabled) {
			header.addCell(pos++, translator.translate("report.header.billing.address.org.customer.number"));
		}
		
		//if(selectedRights.contains(CourseProgressAndStatusRightProvider.RELATION_RIGHT)) {
		pos = generateAssessmentHeaderColumns(header, pos, translator);
		//}	
		pos = generateLectureBlocksHeaderColumns(header, pos, translator);
		
		return pos;
	}

	@Override
	protected void generateData(OpenXMLWorkbook workbook, Identity coach, ReportParameters params, OpenXMLWorksheet sheet,
			List<UserPropertyHandler> userPropertyHandlers, Locale locale) {
		//
	}
	
	private List<UserOrder> loadBookings(Identity coach, ReportParameters params, List<UserPropertyHandler> userPropertyHandlers, Translator translator) {
		CoachingReportsDAO orderDao = CoreSpringFactory.getImpl(CoachingReportsDAO.class);
		
		BookingOrdersSearchParams orgParams = new BookingOrdersSearchParams();
		orgParams.setIdentity(coach);
		setDateRange(orgParams, params);
		orgParams.setOrganisationRoles(List.of(OrganisationRoles.educationmanager, OrganisationRoles.linemanager));
		List<UserOrder> orgOrders = orderDao.getUserBookings(orgParams, userPropertyHandlers);
		
		BookingOrdersSearchParams groupParams = new BookingOrdersSearchParams();
		groupParams.setIdentity(coach);
		setDateRange(groupParams, params);
		groupParams.setGroupRoles(List.of(GroupRoles.coach));
		List<UserOrder> groupOrders = orderDao.getUserBookings(groupParams, userPropertyHandlers);
		
		Set<UserOrder> userOrders = Stream.concat(orgOrders.stream(), groupOrders.stream()).collect(Collectors.toSet());
		loadResources(userOrders, translator);
		loadAssessmentData(userOrders, orderDao);
		
		return userOrders.stream()
				.sorted(Comparator.comparing((UserOrder o) -> o.getOrder().getCreationDate())
						.thenComparing(o -> o.getOrder().getKey()))
				.collect(Collectors.toList());
	}
	
	private void loadResources(Collection<UserOrder> orders, Translator translator) {
		RepositoryService repositoryService = CoreSpringFactory.getImpl(RepositoryService.class);
		CurriculumService curriculumService = CoreSpringFactory.getImpl(CurriculumService.class);
		BusinessGroupService businessGroupService = CoreSpringFactory.getImpl(BusinessGroupService.class);
		NodeAccessService nodeAccessService = CoreSpringFactory.getImpl(NodeAccessService.class);
		
		Map<OLATResourceable,RepositoryEntry> entriesMap = new HashMap<>();
		Map<OLATResourceable,CurriculumElement> elementsMap = new HashMap<>();
		Map<OLATResourceable,BusinessGroup> businessGroupsMap = new HashMap<>();
		Map<String, String> educationalTypes = getEducationalTypeIdToName(translator.getLocale());
		
		for(UserOrder order:orders) {
			if(order.getResourceId() == null || !StringHelper.containsNonWhitespace(order.getResourceTypeName())) {
				continue;
			}
			
			OLATResourceable ores = OresHelper.createOLATResourceableInstance(order.getResourceTypeName(), order.getResourceId());
			if("CurriculumElement".equals(ores.getResourceableTypeName())) {
				CurriculumElement element = elementsMap.computeIfAbsent(ores, res -> {
					return curriculumService.getCurriculumElement(new CurriculumElementRefImpl(res.getResourceableId()));
				});
				loadCurriculumElement(order, element, educationalTypes, translator);
			} else if("BusinessGroup".equals(ores.getResourceableTypeName())) {
				BusinessGroup businessGroup = businessGroupsMap.computeIfAbsent(ores, res -> {
					return businessGroupService.loadBusinessGroup(res.getResourceableId());
				});
				loadBusinessGroup(order, businessGroup);
			} else {
				RepositoryEntry entry = entriesMap.computeIfAbsent(ores, res -> {
					return repositoryService.loadByResourceId(res.getResourceableTypeName(), res.getResourceableId());
				});
				loadRepositoryEntry(order, entry, educationalTypes, nodeAccessService, translator);
			}
		}
	}
	
	private void loadCurriculumElement(UserOrder order, CurriculumElement element,
			Map<String, String> educationalTypes, Translator translator) {
		if(element == null) return;

		order.setImplementationKey(element.getKey());
		order.setResourceDisplayname(element.getDisplayName());
		order.setResourceExternalRef(element.getIdentifier());
		order.setResourceFrom(element.getBeginDate());
		order.setResourceTo(element.getEndDate());
		order.setResourceLocation(element.getLocation());
		
		if(element.getElementStatus() != null) {
			order.setResourceStatus(translator.translate("status." + element.getElementStatus()));
		}
		if(element.getType() != null) {
			order.setResourceType(element.getType().getIdentifier());
		}
		if(element.getEducationalType() != null) {
			String name = educationalTypes.get(element.getEducationalType().getIdentifier());
			order.setResourceFormat(name);
		}

		Curriculum curriculum = element.getCurriculum();
		if(curriculum != null) {
			order.setCurriculum(curriculum);
			order.setCurriculumName(curriculum.getDisplayName());
			order.setCurriculumIdentifier(curriculum.getIdentifier());
			
			Organisation organisation = curriculum.getOrganisation();
			if(organisation != null) {
				order.setOrganisationName(organisation.getDisplayName());
				order.setOrganisationId(organisation.getIdentifier());
			}
		}
	}
	
	private void loadRepositoryEntry(UserOrder order, RepositoryEntry entry,
			Map<String, String> educationalTypes, NodeAccessService nodeAccessService, Translator translator) {
		if(entry == null) return;

		order.setRepositoryEntryKey(entry.getKey());
		order.setResourceDisplayname(entry.getDisplayname());
		order.setResourceExternalRef(entry.getExternalRef());
		order.setResourceLocation(entry.getLocation());
		
		if(entry.getLifecycle() != null) {
			order.setResourceFrom(entry.getLifecycle().getValidFrom());
			order.setResourceTo(entry.getLifecycle().getValidTo());
		}
		
		if(entry.getEntryStatus() != null) {
			order.setResourceStatus(translator.translate("cif.status." + entry.getEntryStatus().name()));
		}
		if(entry.getTechnicalType() != null) {
			String translatedType = nodeAccessService.getNodeAccessTypeName(NodeAccessType.of(entry.getTechnicalType()), translator.getLocale());
			order.setResourceType(translatedType);
		}
		if(entry.getEducationalType() != null) {
			String name = educationalTypes.get(entry.getEducationalType().getIdentifier());
			order.setResourceFormat(name);
		}
	}
	
	private void loadBusinessGroup(UserOrder order, BusinessGroup businessGroup) {
		if(businessGroup == null) return;
		
		order.setResourceDisplayname(businessGroup.getName());
	}
	
	private Map<String, String> getEducationalTypeIdToName(Locale locale) {
		Translator repositoyTranslator = Util.createPackageTranslator(RepositoryService.class, locale);
		List<RepositoryEntryEducationalType> educationalTypes = CoreSpringFactory.getImpl(RepositoryManager.class).getAllEducationalTypes();
		HashMap<String, String> educationalTypeIdToName = new HashMap<>();
		for (RepositoryEntryEducationalType educationalType : educationalTypes) {
			String i18nKey = RepositoyUIFactory.getI18nKey(educationalType);
			String name = repositoyTranslator.translate(i18nKey);
			educationalTypeIdToName.put(educationalType.getIdentifier(), name);
		}
		return educationalTypeIdToName;
	}
	
	private void loadAssessmentData(Collection<UserOrder> orders, CoachingReportsDAO reportsDao) {
		List<UserOrder> repositoryEntryOrders = orders.stream()
				.filter(o -> o.getRepositoryEntryKey() != null)
				.toList();
		reportsDao.loadAssessmentsInfos(repositoryEntryOrders);
		loadRepositoryEntryAbsences(repositoryEntryOrders);
		
		List<UserOrder> curriculumElementsOrders = orders.stream()
				.filter(o -> o.getImplementationKey() != null)
				.toList();
		CurriculumAccountingSearchParams searchParams = new CurriculumAccountingSearchParams();
		List<Curriculum> curriculums = curriculumElementsOrders.stream()
				.filter(el -> el.getCurriculum() != null)
				.map(UserOrder::getCurriculum)
				.distinct()
				.toList();
		if(!curriculums.isEmpty()) {
			searchParams.setCurriculums(List.copyOf(curriculums));
			CurriculumAccountingDAO curriculumAccountingDao = CoreSpringFactory.getImpl(CurriculumAccountingDAO.class);
			curriculumAccountingDao.loadAssessmentsInfos(curriculumElementsOrders, searchParams);
			
			List<BookingMembership> memberships = curriculumAccountingDao.getImplementationAndIdentityToMembership(searchParams);
			loadMemberships(memberships, orders);
		}
		loadAbsences(curriculumElementsOrders);
	}
	
	private void loadRepositoryEntryAbsences(List<UserOrder> bookingOrders) {
		LectureService lectureService = CoreSpringFactory.getImpl(LectureService.class);
		
		Set<RepositoryEntryRef> entries = new HashSet<>();
		Map<RepositoryEntryBookingKey,List<UserOrder>> ordersMap = new HashMap<>();
		for(UserOrder order:bookingOrders) {
			RepositoryEntryBookingKey key = new RepositoryEntryBookingKey(order.getRepositoryEntryKey(), order.getIdentityKey());
			ordersMap.computeIfAbsent(key, _ -> new ArrayList<>(2))
				.add(order);
			if(order.getRepositoryEntryKey() != null) {
				entries.add(new RepositoryEntryRefImpl(order.getRepositoryEntryKey()));
			}
		}

		if(!entries.isEmpty()) {
			for(RepositoryEntryRef entry:entries) {
				LectureStatisticsSearchParameters params = new LectureStatisticsSearchParameters();
				params.setEntries(List.of(entry));
				List<LectureBlockIdentityStatistics> rawStatistics = lectureService
						.getLecturesStatistics(params, List.of(), null);
				List<LectureBlockIdentityStatistics> aggregatedStatistics = lectureService.groupByIdentity(rawStatistics);

				for(LectureBlockIdentityStatistics userStatistics:aggregatedStatistics) {
					RepositoryEntryBookingKey key = new RepositoryEntryBookingKey(entry.getKey(), userStatistics.getIdentityKey());
					List<UserOrder> orders = ordersMap.get(key);
					if(orders != null) {
						for(UserOrder order:orders) {
							order.setLectureBlockStatistics(userStatistics);
						}
					}
				}
			}
		}
	}

	private void setDateRange(BookingOrdersSearchParams searchParams, ReportParameters params) {
		ReportDateRange range = resolveRange(params);
		searchParams.setFromDate(range.from());
		searchParams.setToDate(range.toExclusive());
		if (params != null && params.getChangedSince() != null) {
			searchParams.setChangedSince(DateUtils.getStartOfDay(params.getChangedSince()));
		}
	}

	private void generateDataRow(OpenXMLWorkbook workbook, OpenXMLWorksheet sheet, List<UserPropertyHandler> userPropertyHandlers,
			UserOrder bookingOrder, Map<String, String> accessTypeToName, Translator translator) {
		OpenXMLWorksheet.Row row = sheet.newRow();
		int pos = 0;
		row.addCell(pos++, bookingOrder.getIdentityKey(), null);
		for (int i = 0; i < userPropertyHandlers.size(); i++) {
			row.addCell(pos, bookingOrder.getIdentityProp(i));
			pos++;
		}

		row.addCell(pos++, getMembershipStatusString(bookingOrder, translator));
		row.addCell(pos++, bookingOrder.getCurriculumName());
		row.addCell(pos++, bookingOrder.getCurriculumIdentifier());
		row.addCell(pos++, bookingOrder.getOrganisationId());
		row.addCell(pos++, bookingOrder.getOrganisationName());
		
		row.addCell(pos++, bookingOrder.getResourceDisplayname());
		row.addCell(pos++, bookingOrder.getResourceExternalRef());
		row.addCell(pos++, bookingOrder.getResourceType()); // Resource type
		row.addCell(pos++, bookingOrder.getResourceStatus()); // Status
		row.addCell(pos++, bookingOrder.getResourceFormat()); // Implementation format
		row.addCell(pos++, bookingOrder.getResourceFrom(), workbook.getStyles().getDateStyle());
		row.addCell(pos++, bookingOrder.getResourceTo(), workbook.getStyles().getDateStyle());
		row.addCell(pos++, bookingOrder.getResourceLocation());
		
		row.addCell(pos++, bookingOrder.getOrder().getKey(), null);
		row.addCell(pos++, getStatusString(bookingOrder, translator));
		row.addCell(pos++, bookingOrder.getOfferName());
		row.addCell(pos++, getOfferType(bookingOrder, accessTypeToName));
		row.addCell(pos++, bookingOrder.getOfferCostCenter());
		row.addCell(pos++, bookingOrder.getOfferAccount());
		row.addCell(pos++, bookingOrder.getOrder().getPurchaseOrderNumber());
		row.addCell(pos++, bookingOrder.getOrder().getComment());
		row.addCell(pos++, bookingOrder.getOrder().getCreationDate(), workbook.getStyles().getDateTimeStyle());
		row.addCell(pos++, bookingOrder.getLastModified(), workbook.getStyles().getDateTimeStyle());
		row.addCell(pos++, PriceFormat.fullFormat(bookingOrder.getOrder().getTotal()));
		row.addCell(pos++, PriceFormat.fullFormat(bookingOrder.getOrder().getCancellationFees()));

		BillingAddress billingAddress = bookingOrder.getBillingAddress();
		row.addCell(pos++, billingAddress == null ? null : billingAddress.getIdentifier());
		boolean customerNumberEnabled = CoreSpringFactory.getImpl(OrganisationModule.class).isCustomerNumberEnabled();
		if(customerNumberEnabled) {
			row.addCell(pos++, billingAddress == null ? null : billingAddress.getCustomerNumber());
		}
		row.addCell(pos++, billingAddress == null ? null : billingAddress.getNameLine1());
		row.addCell(pos++, billingAddress == null ? null : billingAddress.getNameLine2());
		row.addCell(pos++, billingAddress == null ? null : billingAddress.getAddressLine1());
		row.addCell(pos++, billingAddress == null ? null : billingAddress.getAddressLine2());
		row.addCell(pos++, billingAddress == null ? null : billingAddress.getAddressLine3());
		row.addCell(pos++, billingAddress == null ? null : billingAddress.getAddressLine4());
		row.addCell(pos++, billingAddress == null ? null : billingAddress.getPoBox());
		row.addCell(pos++, billingAddress == null ? null : billingAddress.getRegion());
		row.addCell(pos++, billingAddress == null ? null : billingAddress.getZip());
		row.addCell(pos++, billingAddress == null ? null : billingAddress.getCity());
		row.addCell(pos++, billingAddress == null ? null : billingAddress.getCountry());
		row.addCell(pos++, bookingOrder.getBillingAddressOrgId());
		row.addCell(pos++, bookingOrder.getBillingAddressOrgName());
		if(customerNumberEnabled) {
			row.addCell(pos++, bookingOrder.getBillingAddressOrgCustomerNumber());
		}
		
		//if(withProgressAndStatus) {
		pos = generateStatementDataRow(workbook, row, pos, bookingOrder, translator);
		//}
		
		pos = generateAbsencesDataRow(row, pos, bookingOrder);
	}
	
	private String getMembershipStatusString(UserOrder bookingOrder, Translator curriculumTranslator) {
		if (bookingOrder.getOrdererMembershipStatus() == null) {
			return "";			
		}
		return curriculumTranslator.translate("membership." + bookingOrder.getOrdererMembershipStatus().name());
	}

	@Override
	protected List<UserPropertyHandler> getUserPropertyHandlers() {
		return CustomerNumberPropertyHandler.filterDisabled(CoreSpringFactory.getImpl(UserManager.class).getUserPropertyHandlersFor(PROPS_IDENTIFIER, false));
	}
}
