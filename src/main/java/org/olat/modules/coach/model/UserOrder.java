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
package org.olat.modules.coach.model;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Objects;

import org.olat.basesecurity.GroupMembershipStatus;
import org.olat.modules.curriculum.Curriculum;

/**
 * Initial date: 2025-01-16<br>
 *
 * @author cpfranger, christoph.pfranger@frentix.com, <a href="https://www.frentix.com">https://www.frentix.com</a>
 */
public class UserOrder extends AbstractBookingOrder {

	private List<String> identityProps;
	private String billingAddressOrgId;
	private String billingAddressOrgName;
	private String offerName;
	private String offerType;
	private String offerCostCenter;
	private String offerAccount;
	
	private Curriculum curriculum;
	private String curriculumName;
	private String curriculumIdentifier;
	private String organisationId;
	private String organisationName;
	
	private Long repositoryEntryKey;
	private Long resourceId;
	private String resourceTypeName;
	private String resourceDisplayname;
	private String resourceExternalRef;
	private Date resourceFrom;
	private Date resourceTo;
	private String resourceType;
	private String resourceStatus;
	private String resourceFormat;
	
	private GroupMembershipStatus ordererMembershipStatus;
	
	public UserOrder() {
		//
	}

	public void setIdentityProp(int index, String value) {
		if (identityProps == null) {
			identityProps = new ArrayList<>();
		}
		while (identityProps.size() < index) {
			identityProps.add(null);
		}
		if (index < identityProps.size()) {
			identityProps.set(index, value);
		} else {
			identityProps.add(value);
		}
	}

	public String getIdentityProp(int index) {
		if (identityProps == null || index >= identityProps.size()) {
			return "";
		}
		return identityProps.get(index);
	}

	public void setBillingAddressOrgId(String billingAddressOrgId) {
		this.billingAddressOrgId = billingAddressOrgId;
	}

	public String getBillingAddressOrgId() {
		return billingAddressOrgId;
	}

	public void setBillingAddressOrgName(String billingAddressOrgName) {
		this.billingAddressOrgName = billingAddressOrgName;
	}

	public String getBillingAddressOrgName() {
		return billingAddressOrgName;
	}

	public void setOfferName(String offerName) {
		this.offerName = offerName;
	}

	public String getOfferName() {
		return offerName;
	}

	public void setOfferType(String offerType) {
		this.offerType = offerType;
	}

	public String getOfferType() {
		return offerType;
	}

	public void setOfferCostCenter(String offerCostCenter) {
		this.offerCostCenter = offerCostCenter;
	}

	public String getOfferCostCenter() {
		return offerCostCenter;
	}

	public void setOfferAccount(String offerAccount) {
		this.offerAccount = offerAccount;
	}

	public String getOfferAccount() {
		return offerAccount;
	}

	public String getCurriculumName() {
		return curriculumName;
	}

	public void setCurriculumName(String curriculumName) {
		this.curriculumName = curriculumName;
	}

	public String getCurriculumIdentifier() {
		return curriculumIdentifier;
	}

	public void setCurriculumIdentifier(String curriculumIdentifier) {
		this.curriculumIdentifier = curriculumIdentifier;
	}

	public String getOrganisationId() {
		return organisationId;
	}

	public void setOrganisationId(String organisationId) {
		this.organisationId = organisationId;
	}

	public String getOrganisationName() {
		return organisationName;
	}

	public void setOrganisationName(String organisationName) {
		this.organisationName = organisationName;
	}

	public Long getRepositoryEntryKey() {
		return repositoryEntryKey;
	}

	public void setRepositoryEntryKey(Long repositoryEntryKey) {
		this.repositoryEntryKey = repositoryEntryKey;
	}

	public Curriculum getCurriculum() {
		return curriculum;
	}

	public void setCurriculum(Curriculum curriculum) {
		this.curriculum = curriculum;
	}

	public Long getResourceId() {
		return resourceId;
	}

	public void setResourceId(Long resourceId) {
		this.resourceId = resourceId;
	}

	public String getResourceTypeName() {
		return resourceTypeName;
	}

	public void setResourceTypeName(String resourceTypeName) {
		this.resourceTypeName = resourceTypeName;
	}

	public String getResourceDisplayname() {
		return resourceDisplayname;
	}

	public void setResourceDisplayname(String resourceDisplayname) {
		this.resourceDisplayname = resourceDisplayname;
	}

	public String getResourceExternalRef() {
		return resourceExternalRef;
	}

	public void setResourceExternalRef(String resourceExternalRef) {
		this.resourceExternalRef = resourceExternalRef;
	}

	public Date getResourceFrom() {
		return resourceFrom;
	}

	public void setResourceFrom(Date resourceFrom) {
		this.resourceFrom = resourceFrom;
	}

	public Date getResourceTo() {
		return resourceTo;
	}

	public void setResourceTo(Date resourceTo) {
		this.resourceTo = resourceTo;
	}

	public String getResourceType() {
		return resourceType;
	}

	public void setResourceType(String resourceType) {
		this.resourceType = resourceType;
	}

	public String getResourceStatus() {
		return resourceStatus;
	}

	public void setResourceStatus(String resourceStatus) {
		this.resourceStatus = resourceStatus;
	}

	public String getResourceFormat() {
		return resourceFormat;
	}

	public void setResourceFormat(String resourceFormat) {
		this.resourceFormat = resourceFormat;
	}

	public GroupMembershipStatus getOrdererMembershipStatus() {
		return ordererMembershipStatus;
	}

	public void setOrdererMembershipStatus(GroupMembershipStatus ordererMembershipStatus) {
		this.ordererMembershipStatus = ordererMembershipStatus;
	}
	
	@Override
	public boolean equals(Object o) {
		if (o == null || getClass() != o.getClass()) return false;
		UserOrder userOrder = (UserOrder) o;
		return Objects.equals(getOrder(), userOrder.getOrder());
	}

	@Override
	public int hashCode() {
		return Objects.hash(getIdentityKey(), getOrder(), identityProps);
	}
}
