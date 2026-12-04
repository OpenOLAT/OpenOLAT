package org.olat.modules.coach.model;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import org.olat.basesecurity.GroupMembershipStatus;
import org.olat.modules.assessment.AssessmentEntry;
import org.olat.modules.lecture.model.LectureBlockIdentityStatistics;
import org.olat.resource.accesscontrol.BillingAddress;
import org.olat.resource.accesscontrol.Order;
import org.olat.resource.accesscontrol.model.AccessMethod;

/**
 * 
 * Initial date: 3 déc. 2026<br>
 * @author srosse, stephane.rosse@frentix.com, http://www.frentix.com
 *
 */
public abstract class AbstractBookingOrder {

	private Long identityKey;
	private Date userLastModified;
	private Long implementationKey;
	
	private Order order;
	private BillingAddress billingAddress;
	
	private String billingAddressOrgId;
	private String billingAddressOrgName;
	private String billingAddressOrgCustomerNumber;
	
	private AccessMethod accessMethod;
	private String transactionStatus;
	private String paypalTransactionStatus;
	private String checkoutTransactionStatus;
	
	private Date firstVisit;
	private Date lastVisit;
	
	private Date nextCertificationDate;
	private List<Long> certificateKeys;
	private List<AssessmentEntry> assessmentEntries;

	private GroupMembershipStatus ordererMembershipStatus;
	private LectureBlockIdentityStatistics lectureBlockStatistics;
	
	public Long getIdentityKey() {
		return identityKey;
	}

	public void setIdentityKey(Long identityKey) {
		this.identityKey = identityKey;
	}

	public Date getUserLastModified() {
		return userLastModified;
	}

	public void setUserLastModified(Date userLastModified) {
		this.userLastModified = userLastModified;
	}

	public Order getOrder() {
		return order;
	}

	public void setOrder(Order order) {
		this.order = order;
	}

	public BillingAddress getBillingAddress() {
		return billingAddress;
	}

	public void setBillingAddress(BillingAddress billingAddress) {
		this.billingAddress = billingAddress;
	}
	
	public String getBillingAddressOrgId() {
		return billingAddressOrgId;
	}

	public void setBillingAddressOrgId(String billingAddressOrgId) {
		this.billingAddressOrgId = billingAddressOrgId;
	}

	public String getBillingAddressOrgName() {
		return billingAddressOrgName;
	}

	public void setBillingAddressOrgName(String billingAddressOrgName) {
		this.billingAddressOrgName = billingAddressOrgName;
	}

	public String getBillingAddressOrgCustomerNumber() {
		return billingAddressOrgCustomerNumber;
	}

	public void setBillingAddressOrgCustomerNumber(String billingAddressOrgCustomerNumber) {
		this.billingAddressOrgCustomerNumber = billingAddressOrgCustomerNumber;
	}

	public Date getLastModified() {
		Date lastModified = getOrder().getLastModified();
		if(getUserLastModified() != null && getUserLastModified().after(lastModified)) {
			lastModified = getUserLastModified();
		}
		if(billingAddress != null && billingAddress.getLastModified().after(lastModified)) {
			lastModified = billingAddress.getLastModified();
		}
		return lastModified;
	}

	public Long getImplementationKey() {
		return implementationKey;
	}

	public void setImplementationKey(Long implementationKey) {
		this.implementationKey = implementationKey;
	}

	public AccessMethod getAccessMethod() {
		return accessMethod;
	}
	
	public void setAccessMethod(AccessMethod accessMethod) {
		this.accessMethod = accessMethod;
	}

	public void setTransactionStatus(String transactionStatus) {
		this.transactionStatus = transactionStatus;
	}

	public String getTransactionStatus() {
		return transactionStatus;
	}

	public void setPaypalTransactionStatus(String paypalTransactionStatus) {
		this.paypalTransactionStatus = paypalTransactionStatus;
	}

	public String getPaypalTransactionStatus() {
		return paypalTransactionStatus;
	}

	public void setCheckoutTransactionStatus(String checkoutTransactionStatus) {
		this.checkoutTransactionStatus = checkoutTransactionStatus;
	}

	public String getCheckoutTransactionStatus() {
		return checkoutTransactionStatus;
	}

	public Date getFirstVisit() {
		return firstVisit;
	}

	public void setFirstVisit(Date firstVisit) {
		this.firstVisit = firstVisit;
	}

	public Date getLastVisit() {
		return lastVisit;
	}

	public void setLastVisit(Date lastVisit) {
		this.lastVisit = lastVisit;
	}

	public List<Long> getCertificateKeys() {
		return certificateKeys;
	}

	public void addCertificateKey(Long certificateKey) {
		if(certificateKeys == null) {
			certificateKeys = new ArrayList<>(3);
		}
		certificateKeys.add(certificateKey);
	}

	public Date getNextCertificationDate() {
		return nextCertificationDate;
	}

	public void setNextCertificationDate(Date nextCertificationDate) {
		this.nextCertificationDate = nextCertificationDate;
	}

	public List<AssessmentEntry> getAssessmentEntries() {
		return assessmentEntries;
	}

	public void setAssessmentEntries(List<AssessmentEntry> assessmentEntries) {
		this.assessmentEntries = assessmentEntries;
	}

	public LectureBlockIdentityStatistics getLectureBlockStatistics() {
		return lectureBlockStatistics;
	}

	public void setLectureBlockStatistics(LectureBlockIdentityStatistics lectureBlockStatistics) {
		this.lectureBlockStatistics = lectureBlockStatistics;
	}

	public GroupMembershipStatus getOrdererMembershipStatus() {
		return ordererMembershipStatus;
	}

	public void setOrdererMembershipStatus(GroupMembershipStatus ordererMembershipStatus) {
		this.ordererMembershipStatus = ordererMembershipStatus;
	}
}
