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
package org.olat.modules.reminder.manager;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.Test;
import org.olat.basesecurity.GroupRoles;
import org.olat.core.CoreSpringFactory;
import org.olat.core.commons.persistence.DB;
import org.olat.core.id.Identity;
import org.olat.modules.reminder.Reminder;
import org.olat.modules.reminder.ReminderService;
import org.olat.modules.reminder.SentReminder;
import org.olat.modules.reminder.model.ReminderRuleImpl;
import org.olat.modules.reminder.model.ReminderRules;
import org.olat.modules.reminder.rule.RepositoryEntryRoleRuleSPI;
import org.olat.repository.RepositoryEntry;
import org.olat.repository.manager.RepositoryEntryRelationDAO;
import org.olat.test.JunitTestHelper;
import org.olat.test.OlatTestCase;
import org.springframework.beans.factory.annotation.Autowired;

/**
 *
 * Initial date: 18 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public class ReminderJobTest extends OlatTestCase {
	
	@Autowired
	private DB dbInstance;
	@Autowired
	private ReminderDAO reminderDao;
	@Autowired
	private ReminderService reminderService;
	@Autowired
	private RepositoryEntryRelationDAO repositoryEntryRelationDao;
	
	@Test
	public void shouldSendRemindersDespiteBrokenReminders() throws Exception {
		Identity owner = JunitTestHelper.createAndPersistIdentityAsRndUser("rem-job-1");
		RepositoryEntry entry = JunitTestHelper.createAndPersistRepositoryEntry();
		repositoryEntryRelationDao.addRole(owner, entry, GroupRoles.owner.name());
		
		ReminderRuleImpl rule = new ReminderRuleImpl();
		rule.setType(RepositoryEntryRoleRuleSPI.class.getSimpleName());
		rule.setOperator("=");
		rule.setRightOperand(RepositoryEntryRoleRuleSPI.Roles.owner.name());
		ReminderRules rules = new ReminderRules();
		rules.getRules().add(rule);
		
		Reminder reminder = createReminder(entry, owner, reminderService.toXML(rules));
		Reminder reminderWithoutRules = createReminder(JunitTestHelper.createAndPersistRepositoryEntry(), owner, null);
		Reminder reminderInvalidRules = createReminder(JunitTestHelper.createAndPersistRepositoryEntry(), owner, "<rules><rule>");
		dbInstance.commitAndCloseSession();
		
		runJob();
		runJob();
		
		assertThat(reminderService.getSentReminders(reminder)).extracting(SentReminder::getIdentity).containsExactly(owner);
		assertThat(reminderService.getSentReminders(reminderWithoutRules)).isEmpty();
		assertThat(reminderService.getSentReminders(reminderInvalidRules)).isEmpty();
	}
	
	private void runJob() throws Exception {
		ReminderJob job = new ReminderJob();
		CoreSpringFactory.autowireObject(job);
		job.executeWithDB(null);
	}
	
	private Reminder createReminder(RepositoryEntry entry, Identity creator, String configuration) {
		Reminder reminder = reminderDao.createReminder(entry, creator);
		reminder.setDescription("Job reminder");
		reminder.setConfiguration(configuration);
		reminder.setEmailSubject("Reminder");
		reminder.setEmailBody("Hello");
		return reminderDao.save(reminder);
	}
}
