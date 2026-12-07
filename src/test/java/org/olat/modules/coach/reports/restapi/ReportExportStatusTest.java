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

import org.junit.Assert;
import org.junit.Test;
import org.olat.core.commons.services.taskexecutor.TaskStatus;
import org.olat.core.commons.services.taskexecutor.model.PersistentTask;

/**
 * Initial date: 4 Dec 2026<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 */
public class ReportExportStatusTest {

	@Test
	public void withTask() {
		Assert.assertEquals(ReportExportStatus.pending, ReportExportStatus.valueOf(task(TaskStatus.newTask), false));
		// The file of a running task exists before its end
		Assert.assertEquals(ReportExportStatus.running, ReportExportStatus.valueOf(task(TaskStatus.inWork), true));
		Assert.assertEquals(ReportExportStatus.running, ReportExportStatus.valueOf(task(TaskStatus.edition), false));
		Assert.assertEquals(ReportExportStatus.failed, ReportExportStatus.valueOf(task(TaskStatus.failed), false));
		Assert.assertEquals(ReportExportStatus.failed, ReportExportStatus.valueOf(task(TaskStatus.cancelled), true));
	}

	@Test
	public void withoutTask() {
		Assert.assertEquals(ReportExportStatus.done, ReportExportStatus.valueOf(null, true));
		Assert.assertEquals(ReportExportStatus.failed, ReportExportStatus.valueOf(null, false));
	}

	private static PersistentTask task(TaskStatus status) {
		PersistentTask task = new PersistentTask();
		task.setStatus(status);
		return task;
	}
}
