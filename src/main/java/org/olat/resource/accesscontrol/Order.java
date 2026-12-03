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

package org.olat.resource.accesscontrol;

import java.util.Date;
import java.util.List;

import org.olat.core.id.CreateInfo;
import org.olat.core.id.Identity;
import org.olat.core.id.ModifiedInfo;

/**
 * Initial Date:  19 avr. 2011 <br>
 * @author srosse, stephane.rosse@frentix.com, http://www.frentix.com
 */
public interface Order extends CreateInfo, ModifiedInfo {
	
	public Long getKey();
	
	public String getOrderNr();
	
	public boolean isValid();
	
	public Date getCreationDate();
	
	public OrderStatus getOrderStatus();
	
	public String getPurchaseOrderNumber();
	
	public void setPurchaseOrderNumber(String purchaseOrderNumber);
	
	public String getComment();
	
	public void setComment(String comment);
	
	public Identity getDelivery();
	
	public String getCurrencyCode();
	
	/**
	 * Initially sum of the lines.
	 * May be changed .
	 */
	public Price getTotal();
	
	public void setTotal(Price total);

	/**
	 * Sum of the lines
	 */
	public Price getTotalOrderLines();

	public Price getDiscount();
	
	/*
	 * Initially the same as getCancellationFeesLines().
	 * May be changed.
	 */
	public Price getCancellationFees();
	
	public void setCancellationFees(Price fees);
	
	/**
	 * Sum of the lines of applicable cancellation fees when canceling is done.
	 */
	public Price getCancellationFeesLines();
	
	public void setCancellationFeesLines(Price fees);
	
	public List<OrderPart> getParts();
	
	public void recalculate();
	
	public BillingAddress getBillingAddress();
	
}
