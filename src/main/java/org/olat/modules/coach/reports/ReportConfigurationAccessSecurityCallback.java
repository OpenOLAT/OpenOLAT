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
package org.olat.modules.coach.reports;

/**
 * Initial date: 2025-02-04<br>
 *
 * @author cpfranger, christoph.pfranger@frentix.com, <a href="https://www.frentix.com">https://www.frentix.com</a>
 */
public interface ReportConfigurationAccessSecurityCallback {
	boolean isCoachingContext();
	
	boolean isCurriculumContext();
	
	/**
	 * @return true if the reports are listed on the start page of the Course Planner,
	 * 		without a curriculum or an implementation
	 */
	boolean isCurriculumRootContext();
	
	boolean isLineOrEducationManager();
	
	boolean isCurriculumManager();
	
	boolean isCurriculumOwner();
	
	boolean isCurriculumCoach();
	
	boolean isCourseCoach();
	
	boolean isPrincipal();
	
	boolean isAdministrator();

	boolean isShowAbsencesReports();

	boolean isShowInvoicesReports();

	/**
	 * @return true if the reports are started through the REST API
	 */
	default boolean isRestContext() {
		return false;
	}

	/**
	 * @return true if the person is in the list "Reports via REST" of the Course Planner
	 * 		and called the REST API with an API key
	 */
	default boolean isReportRestUser() {
		return false;
	}
}
