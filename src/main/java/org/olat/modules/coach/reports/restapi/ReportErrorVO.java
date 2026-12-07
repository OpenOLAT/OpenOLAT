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
 * An error of the reports REST API. It never contains a submitted value.
 *
 * Initial date: 4 Dec 2026<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 */
@XmlAccessorType(XmlAccessType.FIELD)
@XmlRootElement(name = "reportErrorVO")
@Schema(description = "An error of the reports API. It never contains a submitted value.")
public class ReportErrorVO {

	public static final String PARAMETER_INVALID = "parameter.invalid";
	public static final String EXPORT_NOT_FOUND = "export.notFound";
	public static final String EXPORT_NOT_DONE = "export.notDone";
	public static final String EXPORT_LIMIT = "export.limit";
	public static final String TEMPLATE_NOT_FOUND = "template.notFound";

	@Schema(description = "Technical code of the error", example = PARAMETER_INVALID)
	private String code;
	@Schema(description = "The name of the invalid parameter, only for the code parameter.invalid", example = "timeRange")
	private String parameter;
	@Schema(description = "The HTTP status", example = "400")
	private int status;

	public ReportErrorVO() {
		//
	}

	public ReportErrorVO(String code, String parameter, int status) {
		this.code = code;
		this.parameter = parameter;
		this.status = status;
	}

	public String getCode() {
		return code;
	}

	public void setCode(String code) {
		this.code = code;
	}

	public String getParameter() {
		return parameter;
	}

	public void setParameter(String parameter) {
		this.parameter = parameter;
	}

	public int getStatus() {
		return status;
	}

	public void setStatus(int status) {
		this.status = status;
	}
}
