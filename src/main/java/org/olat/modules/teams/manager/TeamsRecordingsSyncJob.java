/**
 * <a href="https://www.openolat.org">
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
 * frentix GmbH, https://www.frentix.com
 * <p>
 */
package org.olat.modules.teams.manager;

import org.olat.core.commons.services.scheduler.JobWithDB;
import org.olat.core.util.StringHelper;
import org.olat.modules.teams.TeamsModule;
import org.quartz.DisallowConcurrentExecution;
import org.quartz.JobExecutionContext;
import org.quartz.JobExecutionException;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 
 * Initial date: 26 août 2026<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 *
 */
@DisallowConcurrentExecution
public class TeamsRecordingsSyncJob extends JobWithDB {

	@Autowired
	private TeamsModule teamsModule;
	@Autowired
	private TeamsServiceImpl teamsService;

	@Override
	public void executeWithDB(JobExecutionContext arg0) throws JobExecutionException {
		if(teamsModule.isEnabled() && teamsModule.isRecordingsEnabled()
				&& StringHelper.containsNonWhitespace(teamsModule.getRecordingTokenKey())) {
			teamsService.syncMeetingsRecordings();
		}
	}
}
