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

import java.util.Date;

/**
 * Initial date: 17 Dec 2026<br>
 * @author cpfranger, christoph.pfranger@frentix.com, <a href="https://www.frentix.com">https://www.frentix.com</a>
 */
public class RoomActivityLogRow {

	private Date date;
	private RoomActivityLogContext context;
	private String object;
	private String translatedActivity;
	private String valueOriginal;
	private String valueNew;
	private String doerDisplayName;
	private Long buildingKey;
	private Long roomKey;
	private Long bookingKey;
	private Long identityKey;

	public Date getDate() {
		return date;
	}

	public void setDate(Date date) {
		this.date = date;
	}

	public RoomActivityLogContext getContext() {
		return context;
	}

	public void setContext(RoomActivityLogContext context) {
		this.context = context;
	}

	public String getObject() {
		return object;
	}

	public void setObject(String object) {
		this.object = object;
	}

	public String getTranslatedActivity() {
		return translatedActivity;
	}

	public void setTranslatedActivity(String translatedActivity) {
		this.translatedActivity = translatedActivity;
	}

	public String getValueOriginal() {
		return valueOriginal;
	}

	public void setValueOriginal(String valueOriginal) {
		this.valueOriginal = valueOriginal;
	}

	public String getValueNew() {
		return valueNew;
	}

	public void setValueNew(String valueNew) {
		this.valueNew = valueNew;
	}

	public String getDoerDisplayName() {
		return doerDisplayName;
	}

	public void setDoerDisplayName(String doerDisplayName) {
		this.doerDisplayName = doerDisplayName;
	}

	public Long getBuildingKey() {
		return buildingKey;
	}

	public void setBuildingKey(Long buildingKey) {
		this.buildingKey = buildingKey;
	}

	public Long getRoomKey() {
		return roomKey;
	}

	public void setRoomKey(Long roomKey) {
		this.roomKey = roomKey;
	}

	public Long getBookingKey() {
		return bookingKey;
	}

	public void setBookingKey(Long bookingKey) {
		this.bookingKey = bookingKey;
	}

	public Long getIdentityKey() {
		return identityKey;
	}

	public void setIdentityKey(Long identityKey) {
		this.identityKey = identityKey;
	}

}
