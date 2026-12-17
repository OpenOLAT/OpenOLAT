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
 * frentix GmbH, https://www.frentix.com
 * <p>
 */
package org.olat.modules.commtrainer.manager;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Date;
import java.util.UUID;

import org.junit.Test;
import org.olat.core.commons.persistence.DB;
import org.olat.core.commons.services.ai.AiUsageLogStatus;
import org.olat.core.commons.services.ai.model.AiUsageContext;
import org.olat.core.commons.services.ai.model.AiUsageLogImpl;
import org.olat.core.id.Identity;
import org.olat.core.util.DateUtils;
import org.olat.modules.commtrainer.manager.CommTrainerLimits.StartCheck;
import org.olat.test.JunitTestHelper;
import org.olat.test.OlatTestCase;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The count query of the daily limits against the AI usage log.
 *
 * Initial date: 2026-12-01<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerLimitsDBTest extends OlatTestCase {

	@Autowired
	private DB dbInstance;
	@Autowired
	private CommTrainerLimits limits;

	@Test
	public void countsDistinctConversations() {
		Identity learner = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-limits-1");
		Identity other = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-limits-2");
		// the start of tomorrow: the rows of other tests do not count; for the
		// whole instance the test compares the count before and after its rows
		Date since = DateUtils.getStartOfDay(DateUtils.addDays(new Date(), 1));
		Date today = DateUtils.addMinutes(since, 5);
		int instanceBefore = limits.countConversationsSince(null, since);
		String a = UUID.randomUUID().toString();
		String b = UUID.randomUUID().toString();
		String c = UUID.randomUUID().toString();

		row(learner, "comm-trainer", a, today);
		row(learner, "comm-trainer", a, today);
		row(learner, "comm-trainer", a, today);
		row(learner, "comm-trainer", b, today);
		row(learner, "comm-trainer", b, today);
		// another person, another feature, the day before
		row(other, "comm-trainer", c, today);
		row(learner, "essay-grading", UUID.randomUUID().toString(), today);
		row(learner, "comm-trainer", UUID.randomUUID().toString(), DateUtils.addMinutes(since, -5));
		// a refusal of a start: its own context type, a random id
		row(learner, "comm-trainer", UUID.randomUUID().toString(), today, CommTrainerLimits.REFUSAL_CONTEXT_TYPE);
		dbInstance.commitAndCloseSession();

		assertThat(limits.countConversationsSince(learner.getKey(), since)).isEqualTo(2);
		assertThat(limits.countConversationsSince(other.getKey(), since)).isEqualTo(1);
		assertThat(limits.countConversationsSince(null, since) - instanceBefore).isEqualTo(3);
	}

	/**
	 * Security check M-3: a start counts as a conversation at once, before
	 * any model call.
	 */
	@Test
	public void startCountsAtOnce() {
		Identity learner = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-limits-3");
		Date since = DateUtils.getStartOfDay(new Date());
		AiUsageContext ctx = AiUsageContext.builder()
				.usageContextType(CommTrainerTurnCalls.USAGE_CONTEXT_TYPE)
				.usageContextId(UUID.randomUUID().toString())
				.identity(learner)
				.build();

		assertThat(limits.checkAndRecordStart(learner, ctx)).isEqualTo(StartCheck.OK);
		dbInstance.commitAndCloseSession();

		assertThat(limits.countConversationsSince(learner.getKey(), since)).isEqualTo(1);
	}

	/**
	 * Persists the row with its creation date, <code>AiUsageLogDAO.create</code>
	 * would set the date to now.
	 */
	private void row(Identity identity, String feature, String conversationId, Date creationDate) {
		row(identity, feature, conversationId, creationDate, CommTrainerTurnCalls.USAGE_CONTEXT_TYPE);
	}

	private void row(Identity identity, String feature, String conversationId, Date creationDate, String contextType) {
		AiUsageLogImpl log = new AiUsageLogImpl();
		log.setCreationDate(creationDate);
		log.setIdentity(identity);
		log.setAiFeature(feature);
		log.setUsageContextType(contextType);
		log.setUsageContextId(conversationId);
		log.setStatus(AiUsageLogStatus.SUCCESS);
		dbInstance.getCurrentEntityManager().persist(log);
	}
}
