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

import org.olat.core.commons.services.taskexecutor.Task;
import org.olat.core.commons.services.taskexecutor.TaskStatus;

/**
 * The status of a report started through REST, derived from its task and its file.
 *
 * Initial date: 4 Dec 2026<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 */
public enum ReportExportStatus {

	pending,
	running,
	done,
	failed;

	/**
	 * The task is read first: the file of a running task exists before its end.
	 * A finished task is deleted, the file says then if the report is done.
	 *
	 * @param task The task of the export, null if the task ended
	 * @param fileExists true if the file of the export exists
	 * @return The status, never null
	 */
	public static ReportExportStatus valueOf(Task task, boolean fileExists) {
		if(task != null) {
			TaskStatus status = task.getStatus();
			if(status == TaskStatus.newTask) {
				return pending;
			}
			if(status == TaskStatus.inWork || status == TaskStatus.edition) {
				return running;
			}
			return failed;
		}
		return fileExists ? done : failed;
	}
}
