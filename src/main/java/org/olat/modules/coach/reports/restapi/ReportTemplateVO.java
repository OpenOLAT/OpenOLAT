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
 * A report template the caller may start.
 *
 * Initial date: 4 Dec 2026<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 */
@XmlAccessorType(XmlAccessType.FIELD)
@XmlRootElement(name = "reportTemplateVO")
@Schema(description = "A report template the caller may start")
public class ReportTemplateVO {

	public static final String CONTEXT_COURSE_PLANNER = "courseplanner";
	public static final String CONTEXT_COACHING = "coaching";

	@Schema(description = "The identifier of the template", example = "courseplanner.bookingorders")
	private String id;
	@Schema(description = "The name in the language of the caller")
	private String name;
	@Schema(description = "The description in the language of the caller")
	private String description;
	@Schema(description = "The category in the language of the caller")
	private String category;
	@Schema(description = "courseplanner or coaching", example = CONTEXT_COURSE_PLANNER)
	private String context;
	@XmlElement(name = "parameter")
	@Schema(description = "The parameters of the template")
	private List<ReportParameterDefinitionVO> parameters = new ArrayList<>();

	public String getId() {
		return id;
	}

	public void setId(String id) {
		this.id = id;
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public String getDescription() {
		return description;
	}

	public void setDescription(String description) {
		this.description = description;
	}

	public String getCategory() {
		return category;
	}

	public void setCategory(String category) {
		this.category = category;
	}

	public String getContext() {
		return context;
	}

	public void setContext(String context) {
		this.context = context;
	}

	public List<ReportParameterDefinitionVO> getParameters() {
		return parameters;
	}

	public void setParameters(List<ReportParameterDefinitionVO> parameters) {
		this.parameters = parameters;
	}
}
