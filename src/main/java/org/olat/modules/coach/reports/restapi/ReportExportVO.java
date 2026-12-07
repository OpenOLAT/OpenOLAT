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
package org.olat.modules.coach.reports.restapi;

import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlRootElement;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * A report started through REST.
 *
 * Initial date: 4 Dec 2026<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 */
@XmlAccessorType(XmlAccessType.FIELD)
@XmlRootElement(name = "reportExportVO")
@Schema(description = "A report started through REST")
public class ReportExportVO {

	@Schema(description = "The key of the report")
	private Long key;
	@Schema(description = "The identifier of the template", example = "courseplanner.bookingorders")
	private String templateId;
	@Schema(description = "The title of the report")
	private String title;
	@Schema(description = "The name of the Excel file")
	private String filename;
	@Schema(description = "pending, running, done or failed", example = "pending")
	private String status;
	@Schema(description = "The creation date (ISO 8601 with offset)")
	private String creationDate;
	@Schema(description = "The date the report is deleted (ISO 8601 with offset)")
	private String expirationDate;
	@Schema(description = "The value of changedSince for the next delta call (ISO 8601 with offset)")
	private String nextChangedSince;
	@Schema(description = "The size of the file in bytes, only when the report is done")
	private Long fileSize;

	public Long getKey() {
		return key;
	}

	public void setKey(Long key) {
		this.key = key;
	}

	public String getTemplateId() {
		return templateId;
	}

	public void setTemplateId(String templateId) {
		this.templateId = templateId;
	}

	public String getTitle() {
		return title;
	}

	public void setTitle(String title) {
		this.title = title;
	}

	public String getFilename() {
		return filename;
	}

	public void setFilename(String filename) {
		this.filename = filename;
	}

	public String getStatus() {
		return status;
	}

	public void setStatus(String status) {
		this.status = status;
	}

	public String getCreationDate() {
		return creationDate;
	}

	public void setCreationDate(String creationDate) {
		this.creationDate = creationDate;
	}

	public String getExpirationDate() {
		return expirationDate;
	}

	public void setExpirationDate(String expirationDate) {
		this.expirationDate = expirationDate;
	}

	public String getNextChangedSince() {
		return nextChangedSince;
	}

	public void setNextChangedSince(String nextChangedSince) {
		this.nextChangedSince = nextChangedSince;
	}

	public Long getFileSize() {
		return fileSize;
	}

	public void setFileSize(Long fileSize) {
		this.fileSize = fileSize;
	}
}
