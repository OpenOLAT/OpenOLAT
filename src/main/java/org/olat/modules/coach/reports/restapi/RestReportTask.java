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

import java.io.Serial;
import java.util.Locale;

import org.olat.basesecurity.IdentityRef;
import org.olat.core.commons.services.export.ExportMetadata;
import org.olat.core.id.Identity;
import org.olat.core.util.vfs.LocalFileImpl;
import org.olat.core.util.vfs.VFSContainer;
import org.olat.core.util.vfs.VFSLeaf;
import org.olat.core.util.vfs.VFSManager;
import org.olat.modules.coach.reports.AbstractReportTask;
import org.olat.modules.coach.reports.ReportConfiguration;
import org.olat.modules.coach.reports.ReportParameters;
import org.olat.modules.curriculum.CurriculumReportConfiguration;

/**
 * The task of a report started through REST. The report is not related to any
 * product, curriculum or organisation and is only visible to its creator.
 *
 * Initial date: 4 Dec 2026<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 */
public class RestReportTask extends AbstractReportTask {

	@Serial
	private static final long serialVersionUID = 3893471617071232856L;

	/**
	 * How long a report started through REST is kept.
	 */
	public static final int REST_RETENTION_DAYS = 2;

	public RestReportTask(String title, IdentityRef doer, Locale locale, String templateId, ReportParameters params) {
		super(title, doer, locale, templateId, params);
	}

	@Override
	protected int getRetentionDays() {
		return REST_RETENTION_DAYS;
	}

	@Override
	protected VFSContainer getOutputFolder(Identity doer) {
		return VFSManager.olatRootContainer("/reports/rest/" + task.getKey() + "/");
	}

	@Override
	protected void generateReport(ReportConfiguration template, Identity doer, ReportParameters parameters,
			Locale locale, VFSLeaf output, ExportMetadata metadata) {
		if(template instanceof CurriculumReportConfiguration curriculumTemplate) {
			// Start page of the Course Planner: no curriculum, no implementation, no relations
			curriculumTemplate.generateReport(null, null, doer, parameters, locale, output, metadata.getUrl());
		} else {
			template.generateReport(doer, parameters, locale, (LocalFileImpl)output, metadata.getUrl());
		}
	}
}
