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
package org.olat.modules.coach.reports;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.olat.core.CoreSpringFactory;
import org.olat.core.gui.translator.Translator;
import org.olat.core.util.StringHelper;
import org.olat.core.util.openxml.OpenXMLWorkbook;
import org.olat.core.util.openxml.OpenXMLWorksheet;
import org.olat.core.util.openxml.OpenXMLWorksheet.Row;
import org.olat.modules.assessment.AssessmentEntry;
import org.olat.modules.coach.model.AbstractBookingOrder;
import org.olat.modules.curriculum.CurriculumElement;
import org.olat.modules.curriculum.CurriculumElementRef;
import org.olat.modules.curriculum.CurriculumService;
import org.olat.modules.curriculum.manager.BookingKey;
import org.olat.modules.curriculum.manager.BookingMembership;
import org.olat.modules.curriculum.model.CurriculumElementRefImpl;
import org.olat.modules.curriculum.reports.SheetDefinition;
import org.olat.modules.lecture.LectureService;
import org.olat.modules.lecture.model.LectureBlockIdentityStatistics;
import org.olat.modules.lecture.model.LectureStatisticsSearchParameters;
import org.olat.registration.SelfRegistrationAutoAccessHandler;
import org.olat.repository.RepositoryEntry;
import org.olat.resource.accesscontrol.Order;
import org.olat.resource.accesscontrol.Price;
import org.olat.resource.accesscontrol.model.AccessMethod;
import org.olat.resource.accesscontrol.provider.free.FreeAccessHandler;
import org.olat.resource.accesscontrol.provider.invoice.InvoiceAccessHandler;
import org.olat.resource.accesscontrol.provider.paypal.PaypalAccessHandler;
import org.olat.resource.accesscontrol.provider.paypalcheckout.PaypalCheckoutAccessHandler;
import org.olat.resource.accesscontrol.provider.token.TokenAccessHandler;
import org.olat.resource.accesscontrol.ui.OrderTableItem;
import org.olat.shibboleth.manager.ShibbolethAutoAccessHandler;
import org.olat.user.propertyhandlers.UserPropertyHandler;

/**
 * 
 * Initial date: 3 déc. 2026<br>
 * @author srosse, stephane.rosse@frentix.com, http://www.frentix.com
 *
 */
public abstract class AbstractBookingReportConfiguration extends TimeBoundReportConfiguration {
	
	@Override
	public boolean isDynamic() {
		return true;
	}
	
	@Override
	public List<ReportParameterDefinition> getParameterDefinitions() {
		return List.of(ReportParameterDefinition.timeRange(ReportTimeRange.last4Weeks),
				ReportParameterDefinition.changedSince());
	}
	
	@Override
	protected int generateUserHeaderColumns(Row header, int pos, List<UserPropertyHandler> userPropertyHandlers, Translator translator) {
		header.addCell(pos++, translator.translate("export.header.identity.key"));
		return super.generateUserHeaderColumns(header, pos, userPropertyHandlers, translator);
	}

	protected int generateAssessmentHeaderColumns(Row header, int pos, Translator translator) {
		header.addCell(pos++, translator.translate("report.header.statement.score"));
		header.addCell(pos++, translator.translate("report.header.statement.status"));
		header.addCell(pos++, translator.translate("report.header.statement.passed"));
		header.addCell(pos++, translator.translate("report.header.statement.not.passed"));
		header.addCell(pos++, translator.translate("report.header.statement.undefined"));
		header.addCell(pos++, translator.translate("report.header.statement.progress"));
		header.addCell(pos++, translator.translate("report.header.statement.certificate"));
		header.addCell(pos++, translator.translate("report.header.statement.certificate.validity"));
		header.addCell(pos++, translator.translate("report.header.statement.first.visit"));
		header.addCell(pos++, translator.translate("report.header.statement.last.visit"));
		return pos;
	}

	protected int generateLectureBlocksHeaderColumns(Row header, int pos, Translator translator) {
		header.addCell(pos++, translator.translate("report.header.absence.units"));
		header.addCell(pos++, translator.translate("report.header.absence.attended"));
		header.addCell(pos++, translator.translate("report.header.absence.not.excused"));
		header.addCell(pos++, translator.translate("report.header.absence.authorized"));
		header.addCell(pos++, translator.translate("report.header.absence.dispensed"));
		return pos;
	}
	
	protected final String getOfferType(AbstractBookingOrder bookingOrder, Map<String, String> accessTypeToName) {
		AccessMethod accessMethod = bookingOrder.getAccessMethod();
		if (accessMethod == null) {
			return null;
		}
		return accessTypeToName.get(accessMethod.getType());
	}
	
	protected final String getStatusString(AbstractBookingOrder bookingOrder, Translator statusTranslator) {
		String orderStatusString = bookingOrder.getOrder().getOrderStatus().name();
		Price cancellationFees = bookingOrder.getOrder().getCancellationFees();
		String trxStatus = bookingOrder.getTransactionStatus();
		String pspTrxStatus = null;
		if (StringHelper.containsNonWhitespace(bookingOrder.getPaypalTransactionStatus())) {
			pspTrxStatus = bookingOrder.getPaypalTransactionStatus();
		} else if (StringHelper.containsNonWhitespace(bookingOrder.getCheckoutTransactionStatus())) {
			pspTrxStatus = bookingOrder.getCheckoutTransactionStatus();
		}

		List<AccessMethod> orderMethods = new ArrayList<>();
		if (bookingOrder.getAccessMethod() != null) {
			orderMethods.add(bookingOrder.getAccessMethod());
		}
		OrderTableItem.Status status = OrderTableItem.Status.getStatus(orderStatusString, cancellationFees, trxStatus, 
				pspTrxStatus, orderMethods);
		return statusTranslator.translate(OrderTableItem.Status.getI18nKey(status));
	}
	
	protected final int generateStatementDataRow(OpenXMLWorkbook workbook, OpenXMLWorksheet.Row row, int pos, AbstractBookingOrder bookingOrder,
			Translator translator) {
		List<AssessmentEntry> assessmentEntries = bookingOrder.getAssessmentEntries();
		if(assessmentEntries == null || assessmentEntries.isEmpty()) {
			pos += 6;
		} else if(assessmentEntries.size() == 1) {
			AssessmentEntry assessmentEntry = assessmentEntries.get(0);
			row.addCell(pos++, assessmentEntry.getScore(), workbook.getStyles().getDoubleStyle());

			if(assessmentEntry.getPassed() == null) {
				pos = successStatus(row, pos, translator.translate("report.undefined"), 0l, 0l, 1l);
			} else if(assessmentEntry.getPassed().booleanValue()) {
				pos = successStatus(row, pos, translator.translate("report.passed"), 1l, 0l, 0l);
			} else {
				pos = successStatus(row, pos, translator.translate("report.not.passed"), 0l, 1l, 0l);
			}
			
			if(assessmentEntry.getCompletion() == null) {
				pos++;
			} else {
				row.addCell(pos++, assessmentEntry.getCompletion(), workbook.getStyles().getPercent0DecimalsStyle());
			}
		} else {
			BigDecimal score = null;
			long passed = 0l;
			long notPassed = 0l;
			long undefined = 0l;
			
			int numOfCompletion = 0;
			Double totalCompletion = null;
			for(AssessmentEntry assessmentEntry:assessmentEntries) {
				if(assessmentEntry.getScore() != null) {
					if(score == null) {
						score = assessmentEntry.getScore();
					} else if(assessmentEntry.getScore() != null) {
						score = score.add(assessmentEntry.getScore());
					}
				}
				if(assessmentEntry.getPassed() != null && assessmentEntry.getPassed().booleanValue()) {
					passed++;
				} else if(assessmentEntry.getPassed() != null && !assessmentEntry.getPassed().booleanValue()) {
					notPassed++;
				} else {
					undefined++;
				}
				if(assessmentEntry.getCompletion() != null) {
					numOfCompletion++;
					if(totalCompletion == null) {
						totalCompletion = assessmentEntry.getCompletion();
					} else {
						totalCompletion = totalCompletion.doubleValue() + assessmentEntry.getCompletion().doubleValue();
					}
				}
			}
			
			if(score == null) {
				pos++;
			} else {
				row.addCell(pos++, score, null);
			}
			
			if(passed > 0l && notPassed == 0l && undefined == 0l) {
				pos = successStatus(row, pos, translator.translate("report.passed"), passed, notPassed, undefined);
			} else if(notPassed > 0l) {
				pos = successStatus(row, pos, translator.translate("report.not.passed"), passed, notPassed, undefined);
			} else if(passed > 0l && notPassed == 0l && undefined > 0l) {
				pos = successStatus(row, pos, translator.translate("report.passed.mixed"), passed, notPassed, undefined);
			} else if(passed == 0l && notPassed == 0l && undefined > 0l) {
				pos = successStatus(row, pos, translator.translate("report.undefined"), passed, notPassed, undefined);
			} else {
				pos = successStatus(row, pos, null, passed, notPassed, undefined);
			}
			
			if(totalCompletion == null || numOfCompletion == 0) {
				pos++;
			} else {
				double averageCompletion = totalCompletion.doubleValue() / numOfCompletion;
				row.addCell(pos++, Double.valueOf(averageCompletion), workbook.getStyles().getPercent0DecimalsStyle());
			}
		}
		
		if(bookingOrder.getCertificateKeys() == null || bookingOrder.getCertificateKeys().isEmpty()) {
			pos++;
		} else if(bookingOrder.getCertificateKeys().size() == 1) {
			row.addCell(pos++, "1");
		} else {
			row.addCell(pos++, translator.translate("report.several"));
		}
		
		row.addCell(pos++, bookingOrder.getNextCertificationDate(), workbook.getStyles().getDateStyle());
		
		row.addCell(pos++, bookingOrder.getFirstVisit(), workbook.getStyles().getDateTimeStyle());
		row.addCell(pos++, bookingOrder.getLastVisit(), workbook.getStyles().getDateTimeStyle());

		return pos;
	}
	
	protected int successStatus(OpenXMLWorksheet.Row row, int pos, String status, long passed, long notPassed, long undefined) {
		row.addCell(pos++, status);
		row.addCell(pos++, passed, null);
		row.addCell(pos++, notPassed, null);
		row.addCell(pos++, undefined, null);
		return pos;
	}
	
	protected int generateAbsencesDataRow(OpenXMLWorksheet.Row row, int pos, AbstractBookingOrder bookingOrder) {
		LectureBlockIdentityStatistics statistics = bookingOrder.getLectureBlockStatistics();
		if(statistics == null) {
			for(int i=5; i-->0; ) {
				row.addCell(pos++, 0l, null);
			}
		} else {
			row.addCell(pos++, statistics.getTotalPersonalPlannedLectures(), null);
			row.addCell(pos++, statistics.getTotalAttendedLectures(), null);
			row.addCell(pos++, statistics.getTotalAbsentLectures(), null);
			row.addCell(pos++, statistics.getTotalAuthorizedAbsentLectures(), null);
			row.addCell(pos++, statistics.getTotalDispensationLectures(), null);
		}
		return pos;
	}
	
	protected void loadMemberships(List<BookingMembership> memberships, Collection<? extends AbstractBookingOrder> orders) {
		Map<BookingKey, BookingMembership> membershipsMap = memberships.stream()
				.collect(Collectors.toMap(m -> new BookingKey(m.curriculumElementKey(), m.identityKey()), m -> m, (u, _) -> u));
		
		for(AbstractBookingOrder order:orders) {
			if(order.getImplementationKey() != null) {
				BookingKey key = new BookingKey(order.getImplementationKey(), order.getIdentityKey());
				BookingMembership membership = membershipsMap.get(key);
				if(membership != null && membership.status() != null) {
					order.setOrdererMembershipStatus(membership.status());
				}
			}
		}
	}

	protected void loadAbsences(List<? extends AbstractBookingOrder> bookingOrders) {
		CurriculumService curriculumService = CoreSpringFactory.getImpl(CurriculumService.class);
		LectureService lectureService = CoreSpringFactory.getImpl(LectureService.class);
		
		Set<CurriculumElementRef> elements = new HashSet<>();
		for(AbstractBookingOrder order:bookingOrders) {
			if(order.getImplementationKey() != null) {
				elements.add(new CurriculumElementRefImpl(order.getImplementationKey()));
			}
		}
		
		for(CurriculumElementRef element:elements) {
			CurriculumElement curriculumElement = curriculumService.getCurriculumElement(element);
			List<RepositoryEntry> entries = curriculumService
						.getRepositoryEntriesWithLectures(curriculumElement, null, true);
			if(!entries.isEmpty()) {
				LectureStatisticsSearchParameters params = new LectureStatisticsSearchParameters();
				params.setEntries(entries);
				List<LectureBlockIdentityStatistics> rawStatistics = lectureService
						.getLecturesStatistics(params, List.of(), null);
				List<LectureBlockIdentityStatistics> aggregatedStatistics = lectureService.groupByIdentity(rawStatistics);
				Map<Long,LectureBlockIdentityStatistics> aggregatedStatisticsMap = aggregatedStatistics.stream()
						.collect(Collectors.toMap(LectureBlockIdentityStatistics::getIdentityKey, u -> u, (u, _) -> u));
				
				for(AbstractBookingOrder order:bookingOrders) {
					if(element.getKey().equals(order.getImplementationKey())) {
						LectureBlockIdentityStatistics statistics = aggregatedStatisticsMap.get(order.getIdentityKey());
						order.setLectureBlockStatistics(statistics);
					}
				}
			}
		}
	}
	
	public static class BookingComparator implements Comparator<AbstractBookingOrder> {

		@Override
		public int compare(AbstractBookingOrder o1, AbstractBookingOrder o2) {
			Order order1 = o1.getOrder();
			Order order2 = o2.getOrder();
			
			Date d1 = order1.getCreationDate();
			Date d2 = order2.getCreationDate();
			
			int c = d2.toInstant().compareTo(d1.toInstant());
			if(c == 0) {
				Long orderNr1 = order1.getKey();
				Long orderNr2 = order2.getKey();
				c = orderNr2.compareTo(orderNr1);
			}
			return c;
		}
	}
	
	public static class SheetDefinitionComparator implements Comparator<SheetDefinition> {

		@Override
		public int compare(SheetDefinition o1, SheetDefinition o2) {
			int t1 = score(o1.type());
			int t2 = score(o2.type());
			return Integer.compare(t1, t2);
		}
		
		private int score(String type) {
			return switch(type) {
				case InvoiceAccessHandler.METHOD_TYPE -> 1;
				case PaypalAccessHandler.METHOD_TYPE -> 2;
				case PaypalCheckoutAccessHandler.METHOD_TYPE -> 3;
				case TokenAccessHandler.METHOD_TYPE -> 4;
				case FreeAccessHandler.METHOD_TYPE -> 5;
				case SelfRegistrationAutoAccessHandler.METHOD_TYPE -> 6;
				case ShibbolethAutoAccessHandler.METHOD_TYPE -> 7;
				default -> 25;
			};
		}
	}
}
