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
package org.olat.modules.commtrainer.manager;

import org.apache.logging.log4j.Logger;
import org.olat.core.commons.services.scheduler.JobWithDB;
import org.olat.core.logging.Tracing;
import org.quartz.DisallowConcurrentExecution;
import org.quartz.JobExecutionContext;

/**
 * Deletes the folders of the temporary audio of conversations that are
 * older than {@link TempConversationAudioStore#LEFTOVER_AGE}: a stop of the
 * server or a crash leaves them behind, and the start of the module deletes
 * only the folders that are older than this age at the start. The job runs
 * every night on every node, not only on the cluster singleton: the
 * temporary folder belongs to the node, see commTrainerContext.xml.
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
@DisallowConcurrentExecution
public class CommTrainerAudioCleanupJob extends JobWithDB {

	private static final Logger log = Tracing.createLoggerFor(CommTrainerAudioCleanupJob.class);

	@Override
	public void executeWithDB(JobExecutionContext context) {
		try {
			TempConversationAudioStore.deleteLeftovers(TempConversationAudioStore.defaultRoot(),
					TempConversationAudioStore.LEFTOVER_AGE);
		} catch (Exception e) {
			log.error("Communication Trainer: cannot delete the leftovers of the temporary audio", e);
		}
	}
}
