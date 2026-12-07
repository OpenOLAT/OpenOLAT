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

import org.olat.modules.coach.reports.ReportConfigurationAccessSecurityCallback;

/**
 * The access callback of the reports REST API. The role flags come from the
 * callback of the user interface, the context is the one of the template:
 * the start page of the Course Planner or the coaching tool.
 *
 * Initial date: 4 Dec 2026<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 */
public class RestReportAccessSecurityCallback implements ReportConfigurationAccessSecurityCallback {

	private final ReportConfigurationAccessSecurityCallback delegate;
	private final boolean reportRestUser;

	/**
	 * @param delegate The callback of the user interface with the context of the template
	 * @param reportRestUser true if the caller is a member of the list "Reports via REST" and uses an API key
	 */
	public RestReportAccessSecurityCallback(ReportConfigurationAccessSecurityCallback delegate, boolean reportRestUser) {
		this.delegate = delegate;
		this.reportRestUser = reportRestUser;
	}

	@Override
	public boolean isRestContext() {
		return true;
	}

	@Override
	public boolean isReportRestUser() {
		return reportRestUser;
	}

	@Override
	public boolean isCoachingContext() {
		return delegate.isCoachingContext();
	}

	@Override
	public boolean isCurriculumContext() {
		return delegate.isCurriculumContext();
	}

	@Override
	public boolean isCurriculumRootContext() {
		return delegate.isCurriculumRootContext();
	}

	@Override
	public boolean isLineOrEducationManager() {
		return delegate.isLineOrEducationManager();
	}

	@Override
	public boolean isCurriculumManager() {
		return delegate.isCurriculumManager();
	}

	@Override
	public boolean isCurriculumOwner() {
		return delegate.isCurriculumOwner();
	}

	@Override
	public boolean isCurriculumCoach() {
		return delegate.isCurriculumCoach();
	}

	@Override
	public boolean isCourseCoach() {
		return delegate.isCourseCoach();
	}

	@Override
	public boolean isPrincipal() {
		return delegate.isPrincipal();
	}

	@Override
	public boolean isAdministrator() {
		return delegate.isAdministrator();
	}

	@Override
	public boolean isShowAbsencesReports() {
		return delegate.isShowAbsencesReports();
	}

	@Override
	public boolean isShowInvoicesReports() {
		return delegate.isShowInvoicesReports();
	}
}
