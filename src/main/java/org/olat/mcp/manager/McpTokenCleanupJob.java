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
package org.olat.mcp.manager;

import org.apache.logging.log4j.Logger;
import org.olat.core.commons.services.scheduler.JobWithDB;
import org.olat.core.logging.Tracing;
import org.olat.mcp.McpModule;
import org.olat.mcp.McpTokenService;
import org.quartz.DisallowConcurrentExecution;
import org.quartz.JobExecutionContext;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Deletes the MCP tokens whose validity ended. The job runs nightly on the
 * cluster singleton node, see schedulerContext.xml. The filter rejects an
 * expired token at once, the job only removes the rows.
 *
 * Initial date: 2 Oct 2026<br>
 * @author gnaegi, gnaegi@frentix.com, https://www.frentix.com
 *
 */
@DisallowConcurrentExecution
public class McpTokenCleanupJob extends JobWithDB {

	private static final Logger log = Tracing.createLoggerFor(McpTokenCleanupJob.class);

	@Autowired
	private McpModule mcpModule;
	@Autowired
	private McpTokenService mcpTokenService;

	@Override
	public void executeWithDB(JobExecutionContext context) {
		try {
			int days = mcpModule.getTokenValidityDays();
			if(days <= 0) {
				log.debug("MCP tokens have no expiry, no token deleted");
				return;
			}

			int deleted = mcpTokenService.deleteExpiredTokens();
			if(deleted > 0) {
				log.info(Tracing.M_AUDIT, "Deleted {} MCP tokens older than {} days",
						Integer.valueOf(deleted), Integer.valueOf(days));
			}
		} catch (Exception e) {
			log.error("Cannot delete the expired MCP tokens", e);
		}
		// JobWithDB commits and closes the session
	}
}
