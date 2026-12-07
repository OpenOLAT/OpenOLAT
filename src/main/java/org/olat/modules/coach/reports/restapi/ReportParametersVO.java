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
import jakarta.xml.bind.annotation.XmlTransient;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnore;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The parameters to start a report, the same as in the dialog of the user
 * interface, plus the language. All fields are optional, the template
 * defines which ones are allowed.
 *
 * Initial date: 4 Dec 2026<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 */
@XmlAccessorType(XmlAccessType.FIELD)
@XmlRootElement(name = "reportParametersVO")
@Schema(description = "The parameters of a report. Unknown fields are refused.")
public class ReportParametersVO {

	@Schema(description = "The time range, one of the values of the parameter definition timeRange", example = "last4Weeks")
	private String timeRange;
	@Schema(description = "First day of a custom range (YYYY-MM-DD), only with timeRange=custom", example = "2026-01-01")
	private String from;
	@Schema(description = "Last day (inclusive) of a custom range (YYYY-MM-DD), only with timeRange=custom", example = "2026-03-31")
	private String to;
	@Schema(description = "The key of the time period, only with timeRange=timePeriod")
	private Long timePeriodKey;
	@Schema(description = "Only the rows changed since this date (ISO 8601, with or without offset). The data are filtered by day.",
			example = "2026-11-30T22:00:00+01:00")
	private String changedSince;
	@Schema(description = "The language of the headers and values of the report, one of the enabled languages", example = "de")
	private String language;

	@XmlTransient
	@JsonIgnore
	private String unknownParameter;

	public String getTimeRange() {
		return timeRange;
	}

	public void setTimeRange(String timeRange) {
		this.timeRange = timeRange;
	}

	public String getFrom() {
		return from;
	}

	public void setFrom(String from) {
		this.from = from;
	}

	public String getTo() {
		return to;
	}

	public void setTo(String to) {
		this.to = to;
	}

	public Long getTimePeriodKey() {
		return timePeriodKey;
	}

	public void setTimePeriodKey(Long timePeriodKey) {
		this.timePeriodKey = timePeriodKey;
	}

	public String getChangedSince() {
		return changedSince;
	}

	public void setChangedSince(String changedSince) {
		this.changedSince = changedSince;
	}

	public String getLanguage() {
		return language;
	}

	public void setLanguage(String language) {
		this.language = language;
	}

	/**
	 * @return The name of the first field of the request which is not a parameter
	 */
	@JsonIgnore
	public String getUnknownParameter() {
		return unknownParameter;
	}

	/**
	 * Unknown fields are refused with a clear error, not with the error
	 * of the JSON parser.
	 */
	@JsonAnySetter
	public void setUnknownParameter(String name, Object value) {
		if(unknownParameter == null) {
			unknownParameter = name;
		}
	}
}
