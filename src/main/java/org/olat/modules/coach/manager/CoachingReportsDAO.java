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
package org.olat.modules.coach.manager;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import jakarta.persistence.TypedQuery;

import org.apache.commons.lang3.time.DateUtils;
import org.olat.core.commons.persistence.DB;
import org.olat.core.commons.persistence.QueryBuilder;
import org.olat.core.logging.AssertException;
import org.olat.course.assessment.handler.AssessmentConfig.Mode;
import org.olat.modules.assessment.AssessmentEntry;
import org.olat.modules.coach.model.UserOrder;
import org.olat.resource.accesscontrol.BillingAddress;
import org.olat.resource.accesscontrol.Order;
import org.olat.resource.accesscontrol.manager.BookingOrdersSearchParams;
import org.olat.resource.accesscontrol.model.AccessMethod;
import org.olat.user.propertyhandlers.UserPropertyHandler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 
 * Initial date: 3 déc. 2026<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 *
 */
@Service
public class CoachingReportsDAO {
	
	@Autowired
	private DB dbInstance;
	
	
	public List<UserOrder> getUserBookings(BookingOrdersSearchParams params, List<UserPropertyHandler> userPropertyHandlers) {
		QueryBuilder sb = new QueryBuilder();
		sb.append("select distinct o, billingAddress,");
		sb.append(" billingAddressOrg.identifier, billingAddressOrg.displayName, billingAddressOrg.customerNumber,");
		sb.append(" offer.resourceDisplayName, offer.resourceId, offer.resourceTypeName, offerCostCenter.name, offerCostCenter.account,");
		sb.append(" trx.statusStr, p_trx.status, c_trx.status, m,");
		sb.append(" orderer.key, user.lastModified");
		for (UserPropertyHandler userPropertyHandler : userPropertyHandlers) {
			sb.append(", user.").append(userPropertyHandler.getName()).append(" as p_").append(userPropertyHandler.getName());
		}
		
		if (params.getIdentity() != null && params.getOrganisationRoles() != null && !params.getOrganisationRoles().isEmpty()) {
			sb.append(" from organisation org");
			sb.append(" inner join org.group orgGroup");
			sb.append(" inner join orgGroup.members mgmtMembership");
			sb.append(" inner join orgGroup.members userMembership");
		} else if (params.getIdentity() != null && params.getGroupRoles() != null && !params.getGroupRoles().isEmpty()) {
			sb.append(" from repositoryentry entry");
			sb.append(" inner join repoentrytogroup r2g on r2g.entry = entry");
			sb.append(" inner join bgroupmember groupRoleMembership on groupRoleMembership.group = r2g.group");
			sb.append(" inner join bgroupmember userMembership on userMembership.group = r2g.group");
		} else {
			throw new AssertException("Either organization or group roles must be set");
		}
		
		sb.append(" inner join acorder o on o.delivery = userMembership.identity");
		sb.append(" left join fetch o.billingAddress billingAddress");
		sb.append(" left join billingAddress.organisation billingAddressOrg");
		sb.append(" inner join o.parts orderPart");
		sb.append(" inner join orderPart.lines orderLine");
		sb.append(" inner join orderLine.offer offer");
		sb.append(" left join offer.costCenter offerCostCenter");
		sb.append(" inner join o.delivery orderer");
		sb.append(" inner join orderer.user user");
		sb.append(" left join actransaction trx on trx.order.key = o.key");
		sb.append(" left join paypaltransaction p_trx on p_trx.orderId = o.key");
		sb.append(" left join paypalcheckouttransaction c_trx on c_trx.orderId = o.key");
		sb.append(" left join trx.method m");
		
		if (params.getIdentity() != null && params.getOrganisationRoles() != null && !params.getOrganisationRoles().isEmpty()) {
			sb.and().append("mgmtMembership.identity.key = :identityKey ");
			sb.and().append("mgmtMembership.role").in(params.getOrganisationRoles().toArray());
			sb.and().append("userMembership.role = 'user'");
		} else if (params.getIdentity() != null && params.getGroupRoles() != null && !params.getGroupRoles().isEmpty()) {
			sb.and().append("groupRoleMembership.identity.key = :identityKey ");
			sb.and().append("groupRoleMembership.role").in(params.getGroupRoles().toArray());
			sb.and().append("userMembership.role = 'user'");
		}
		
		if (params.getFromDate() != null) {
			sb.and().append("o.creationDate >= :fromDate");
		}
		if (params.getToDate() != null) {
			sb.and().append("o.creationDate < :toDate");
		}
		if(params.getChangedSince() != null) {
			sb.and().append("(o.lastModified >= :changedSince or user.lastModified >= :changedSince or billingAddress.lastModified >= :changedSince)");
		}
		
		TypedQuery<Object[]> typedQuery = dbInstance.getCurrentEntityManager()
				.createQuery(sb.toString(), Object[].class);
		if (params.getIdentity() != null && params.getOrganisationRoles() != null && !params.getOrganisationRoles().isEmpty()) {
			typedQuery.setParameter("identityKey", params.getIdentity().getKey());
		} else if (params.getIdentity() != null && params.getGroupRoles() != null && !params.getGroupRoles().isEmpty()) {
			typedQuery.setParameter("identityKey", params.getIdentity().getKey());
		}
		if (params.getFromDate() != null) {
			typedQuery.setParameter("fromDate", DateUtils.toLocalDateTime(params.getFromDate()));
		}
		if (params.getToDate() != null) {
			typedQuery.setParameter("toDate", DateUtils.toLocalDateTime(params.getToDate()));
		}
		if(params.getChangedSince() != null) {
			typedQuery.setParameter("changedSince", DateUtils.toLocalDateTime(params.getChangedSince()));
		}
		return typedQuery.getResultList().stream().map(objects -> mapToUserBooking(objects, userPropertyHandlers)).toList();
	}

	private UserOrder mapToUserBooking(Object[] objects, List<UserPropertyHandler> userPropertyHandlers) {
		UserOrder userOrder = new UserOrder();
		int srcIdx = 0;
		if (objects[srcIdx++] instanceof Order order) {
			userOrder.setOrder(order);
		}
		if (objects[srcIdx++] instanceof BillingAddress billingAddress) {
			userOrder.setBillingAddress(billingAddress);
		}
		if (objects[srcIdx++] instanceof String billingAddressOrgId) {
			userOrder.setBillingAddressOrgId(billingAddressOrgId);
		}
		if (objects[srcIdx++] instanceof String billingAddressOrgName) {
			userOrder.setBillingAddressOrgName(billingAddressOrgName);
		}
		if (objects[srcIdx++] instanceof String billingAddressOrgCustomerNumber) {
			userOrder.setBillingAddressOrgCustomerNumber(billingAddressOrgCustomerNumber);
		}
		
		if (objects[srcIdx++] instanceof String offerName) {
			userOrder.setOfferName(offerName);
			userOrder.setResourceDisplayname(offerName);
		}
		if (objects[srcIdx++] instanceof Long resourceId) {
			userOrder.setResourceId(resourceId);
		}
		if (objects[srcIdx++] instanceof String offerType) {
			userOrder.setOfferType(offerType);
			userOrder.setResourceTypeName(offerType);
		}
		if (objects[srcIdx++] instanceof String offerCostCenter) {
			userOrder.setOfferCostCenter(offerCostCenter);
		}
		if (objects[srcIdx++] instanceof String offerAccount) {
			userOrder.setOfferAccount(offerAccount);
		}
		
		// transaction
		if (objects[srcIdx++] instanceof String transactionStatus) {
			userOrder.setTransactionStatus(transactionStatus);
		}
		if (objects[srcIdx++] instanceof String paypalTransactionStatus) {
			userOrder.setPaypalTransactionStatus(paypalTransactionStatus);
		}
		if (objects[srcIdx++] instanceof String checkoutTransactionStatus) {
			userOrder.setCheckoutTransactionStatus(checkoutTransactionStatus);
		}
		if (objects[srcIdx++] instanceof AccessMethod accessMethod) {
			userOrder.setAccessMethod(accessMethod);
		}
		
		if (objects[srcIdx++] instanceof Long identityKey) {
			userOrder.setIdentityKey(identityKey);
		}
		if (objects[srcIdx++] instanceof Date userLastModified) {
			userOrder.setUserLastModified(userLastModified);
		}

		for (int dstIdx = 0; dstIdx < userPropertyHandlers.size() && srcIdx < objects.length; dstIdx++, srcIdx++) {
			if (objects[srcIdx] instanceof String sourceString) {
				userOrder.setIdentityProp(dstIdx, sourceString);
			}
		}
		return userOrder;
	}

	public void loadAssessmentsInfos(List<UserOrder> bookingOrders) {
		Set<Long> repositoryEntryKeys = new HashSet<>();
		Map<RepositoryEntryBookingKey,List<UserOrder>> ordersMap = new HashMap<>();
		for(UserOrder order:bookingOrders) {
			if(order.getRepositoryEntryKey() != null) {
				repositoryEntryKeys.add(order.getRepositoryEntryKey());
				RepositoryEntryBookingKey key = new RepositoryEntryBookingKey(order.getRepositoryEntryKey(), order.getIdentityKey());
				ordersMap.computeIfAbsent(key, _ -> new ArrayList<>(2))
					.add(order);
			}
		}
		
		if(repositoryEntryKeys.isEmpty()) {
			return;
		}
	
		QueryBuilder sb = new QueryBuilder(256);
		sb.append("select re.key, participant.key,")
		  .append(" certificate.key, certificate.nextRecertificationDate,")
		  .append(" courseInfos.initialLaunch, courseInfos.recentLaunch,")
		  .append(" rootElement.key, rootElement.passedMode,")
		  .append(" ae2")
		  .append(" from repositoryentry as re")
		  .append(" inner join re.groups as reToParticipantGroup")
		  .append(" inner join reToParticipantGroup.group as participantGroup")
		  .append(" inner join participantGroup.members as participantMembers on (participantMembers.role='participant')")
		  .append(" inner join participantMembers.identity as participant")
		  .append(" left join usercourseinfos as courseInfos on (courseInfos.identity.key=participant.key and courseInfos.resource.key=re.olatResource.key)")
		  .append(" left join certificateentryconfig as certificateConfig on (certificateConfig.entry.key=re.key)")
		  .append(" left join certificate as certificate on (certificate.identity.key=participant.key and certificate.olatResource.key=re.olatResource.key and certificate.last=true)")
		  .append(" left join assessmententry as ae2 on (participant.key=ae2.identity.key and ae2.repositoryEntry.key=re.key and ae2.entryRoot=true)")
		  .append(" left join courseelement rootElement on (rootElement.repositoryEntry.key=re.key and rootElement.subIdent=ae2.subIdent)")
		  .append(" where re.key in (:repositoryEntryKeys)");

	
		List<Object[]> rawObjects = dbInstance.getCurrentEntityManager()
				.createQuery(sb.toString(), Object[].class)
				.setParameter("repositoryEntryKeys", List.copyOf(repositoryEntryKeys))
				.getResultList();
		
		for(Object[] objects:rawObjects) {
			Long repositoryEntryKey = (Long)objects[0];
			Long identityKey = (Long)objects[1];
			Long certificateKey = (Long)objects[2];
			Date nextRecertificationDate = (Date)objects[3];
			Date initialLaunch = (Date)objects[4];
			Date recentLaunch = (Date)objects[5];
			Mode passedMode = (Mode)objects[7];
			AssessmentEntry assessmentEntry = null;
			if(passedMode != Mode.none) {
				assessmentEntry = (AssessmentEntry)objects[8];
			}
			
			RepositoryEntryBookingKey pkey = new RepositoryEntryBookingKey(repositoryEntryKey, identityKey);
			List<UserOrder> ordersList = ordersMap.get(pkey);
			if(ordersList != null) {
				for(UserOrder order:ordersList) {
					order.setFirstVisit(initialLaunch);
					order.setLastVisit(recentLaunch);
				
					if(certificateKey != null) {
						order.addCertificateKey(certificateKey);
					}
					if(nextRecertificationDate != null
							&& (order.getNextCertificationDate() == null || nextRecertificationDate.before(order.getNextCertificationDate()))) {
						order.setNextCertificationDate(nextRecertificationDate);
					}
					
					if(assessmentEntry != null) {
						if(order.getAssessmentEntries() == null) {
							order.setAssessmentEntries(new ArrayList<>(2));
						}
						if(!order.getAssessmentEntries().contains(assessmentEntry)) {
							order.getAssessmentEntries().add(assessmentEntry);
						}
					}
					
					if(initialLaunch != null
							&& (order.getFirstVisit() == null || initialLaunch.before(order.getFirstVisit()))) {
						order.setFirstVisit(initialLaunch);
					}
					
					if(recentLaunch != null
							&& (order.getLastVisit() == null || recentLaunch.after(order.getLastVisit()))) {
						order.setLastVisit(recentLaunch);
					}
					
				}
			}
		}
	}
	
	public record RepositoryEntryBookingKey(Long repositoryEntryKey, Long identityKey) {
		
		@Override
		public int hashCode() {
			return (repositoryEntryKey == null ? 36528947 : repositoryEntryKey.hashCode())
					+ (identityKey == null ? -24528 : identityKey.hashCode());
		}
		
		@Override
		public boolean equals(Object obj) {
			if(obj == this) {
				return true;
			}
			if(obj instanceof RepositoryEntryBookingKey bookingKey) {
				return repositoryEntryKey() != null && repositoryEntryKey().equals(bookingKey.repositoryEntryKey())
						&& identityKey() != null && identityKey().equals(bookingKey.identityKey());
			}
			return false;
		}
	}
}
