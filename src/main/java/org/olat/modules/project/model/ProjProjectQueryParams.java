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
package org.olat.modules.project.model;

import java.util.Date;
import java.util.List;

import org.olat.basesecurity.IdentityRef;
import org.olat.modules.project.ProjProjectSearchParams;
import org.olat.modules.project.ProjectStatus;

/**
 * 
 * Initial date: 16 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public class ProjProjectQueryParams extends ProjProjectSearchParams {
	
	public enum OrderBy {
		activity,
		newest,
		relevance,
		title,
		externalRef,
		status,
		lastActivityDate,
		type,
		createFromTemplate,
		deletedDate,
		id
	}
	
	private IdentityRef relevanceIdentity;
	private Date now;
	private OrderBy orderBy;
	private boolean asc;
	private List<ProjectStatus> statusOrder;
	private Boolean orphan;
	private String memberSearchString;
	private IdentityRef ownedBy;
	private IdentityRef notOwnedBy;
	private Date noActivitySince;
	
	public IdentityRef getRelevanceIdentity() {
		return relevanceIdentity;
	}
	
	public void setRelevanceIdentity(IdentityRef relevanceIdentity) {
		this.relevanceIdentity = relevanceIdentity;
	}
	
	public Date getNow() {
		return now;
	}
	
	public void setNow(Date now) {
		this.now = now;
	}
	
	public OrderBy getOrderBy() {
		return orderBy;
	}
	
	public void setOrderBy(OrderBy orderBy) {
		this.orderBy = orderBy;
	}
	
	public boolean isAsc() {
		return asc;
	}
	
	public void setAsc(boolean asc) {
		this.asc = asc;
	}
	
	public List<ProjectStatus> getStatusOrder() {
		return statusOrder;
	}
	
	public void setStatusOrder(List<ProjectStatus> statusOrder) {
		this.statusOrder = statusOrder;
	}
	
	public Boolean getOrphan() {
		return orphan;
	}
	
	public void setOrphan(Boolean orphan) {
		this.orphan = orphan;
	}
	
	public String getMemberSearchString() {
		return memberSearchString;
	}
	
	public void setMemberSearchString(String memberSearchString) {
		this.memberSearchString = memberSearchString;
	}
	
	public IdentityRef getOwnedBy() {
		return ownedBy;
	}
	
	public void setOwnedBy(IdentityRef ownedBy) {
		this.ownedBy = ownedBy;
	}
	
	public IdentityRef getNotOwnedBy() {
		return notOwnedBy;
	}
	
	public void setNotOwnedBy(IdentityRef notOwnedBy) {
		this.notOwnedBy = notOwnedBy;
	}
	
	public Date getNoActivitySince() {
		return noActivitySince;
	}
	
	public void setNoActivitySince(Date noActivitySince) {
		this.noActivitySince = noActivitySince;
	}
	
}
