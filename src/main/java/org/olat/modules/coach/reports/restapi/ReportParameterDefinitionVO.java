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

import java.util.ArrayList;
import java.util.List;

import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlRootElement;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The definition of a parameter of a report template.
 *
 * Initial date: 4 Dec 2026<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 */
@XmlAccessorType(XmlAccessType.FIELD)
@XmlRootElement(name = "reportParameterDefinitionVO")
@Schema(description = "A parameter of a report template")
public class ReportParameterDefinitionVO {

	public static final String TYPE_PRESET = "preset";
	public static final String TYPE_DATE = "date";
	public static final String TYPE_DATETIME = "datetime";
	public static final String TYPE_KEY = "key";
	public static final String TYPE_LANGUAGE = "language";

	@Schema(description = "The name of the parameter, the field of the parameters", example = "timeRange")
	private String name;
	@Schema(description = "The type: preset, date (YYYY-MM-DD), datetime (ISO 8601), key or language", example = "preset")
	private String type;
	@Schema(description = "The default value, if any", example = "all")
	private String defaultValue;
	@Schema(description = "true if the parameter is mandatory")
	private boolean required;
	@Schema(description = "The parameter is only used with this value of the time range", example = "custom")
	private String dependsOn;
	@XmlElement(name = "value")
	@Schema(description = "The selectable values for the types preset, key and language")
	private List<ReportParameterValueVO> values = new ArrayList<>();

	public ReportParameterDefinitionVO() {
		//
	}

	public ReportParameterDefinitionVO(String name, String type, String defaultValue, boolean required, String dependsOn) {
		this.name = name;
		this.type = type;
		this.defaultValue = defaultValue;
		this.required = required;
		this.dependsOn = dependsOn;
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public String getType() {
		return type;
	}

	public void setType(String type) {
		this.type = type;
	}

	public String getDefaultValue() {
		return defaultValue;
	}

	public void setDefaultValue(String defaultValue) {
		this.defaultValue = defaultValue;
	}

	public boolean isRequired() {
		return required;
	}

	public void setRequired(boolean required) {
		this.required = required;
	}

	public String getDependsOn() {
		return dependsOn;
	}

	public void setDependsOn(String dependsOn) {
		this.dependsOn = dependsOn;
	}

	public List<ReportParameterValueVO> getValues() {
		return values;
	}

	public void setValues(List<ReportParameterValueVO> values) {
		this.values = values;
	}
}
