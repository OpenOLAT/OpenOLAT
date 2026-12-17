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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.olat.core.commons.services.ai.AiUsageLogStatus;
import org.olat.core.commons.services.ai.manager.AiUsageLogDAO;
import org.olat.core.commons.services.ai.model.AiUsageContext;
import org.olat.core.commons.services.ai.model.AiUsageLogImpl;
import org.olat.core.id.Identity;
import org.olat.core.util.DateUtils;
import org.olat.modules.commtrainer.CommTrainerModule;
import org.olat.modules.commtrainer.manager.CommTrainerLimits.StartCheck;
import org.olat.modules.commtrainer.model.CommTrainerPhase;

/**
 * The daily limits of a new start, with counted conversations instead of the
 * database.
 *
 * Initial date: 2026-12-01<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerLimitsTest {

	private CommTrainerModule module;
	private AiUsageLogDAO usageLogDao;
	private CountingLimits limits;
	private Identity identity;
	private final AiUsageContext ctx = AiUsageContext.builder()
			.usageContextType(CommTrainerTurnCalls.USAGE_CONTEXT_TYPE).build();

	@Before
	public void setUp() {
		module = mock(CommTrainerModule.class);
		when(module.getMaxConversationsPerDay()).thenReturn(50);
		when(module.getMaxConversationsPerDayInstance()).thenReturn(1000);
		usageLogDao = mock(AiUsageLogDAO.class);
		limits = new CountingLimits(module, usageLogDao);
		identity = mock(Identity.class);
		when(identity.getKey()).thenReturn(Long.valueOf(42));
	}

	@Test
	public void limitAppliesToNewStartOnly() {
		limits.perPerson = 49;
		assertThat(limits.checkAndRecordStart(identity, ctx)).isEqualTo(StartCheck.OK);
		verify(usageLogDao, never()).createGuardLog(anyString(), any(), anyString(), any());

		// the conversation that started at 49 sends its turns: the count reaches the limit
		ConversationRuntime running = ConversationRuntime.start(CommTrainerTestScenarios.activeListening(), 1, 15, 3);
		limits.perPerson = 50;
		assertThat(running.addLearnerTurn("Guten Tag.")).isTrue();
		assertThat(running.getPhase()).isEqualTo(CommTrainerPhase.WAITING);

		// only a new start is refused
		assertThat(limits.checkAndRecordStart(identity, ctx)).isEqualTo(StartCheck.PERSON_LIMIT);
	}

	/**
	 * Security check M-3: a start counts at once, not at its first model
	 * call. The row has the context type and the id of the conversation.
	 */
	@Test
	public void startWritesRowOfTheConversation() {
		limits.perPerson = 49;
		AiUsageContext startCtx = AiUsageContext.builder().usageContextType(CommTrainerTurnCalls.USAGE_CONTEXT_TYPE)
				.usageContextId("conversation-1").identity(identity).resourceType("RepositoryEntry").resourceId(Long.valueOf(7))
				.resourceSubId("node-1").build();
		assertThat(limits.checkAndRecordStart(identity, startCtx)).isEqualTo(StartCheck.OK);

		ArgumentCaptor<AiUsageLogImpl> row = ArgumentCaptor.forClass(AiUsageLogImpl.class);
		verify(usageLogDao).create(row.capture());
		assertThat(row.getValue().getAiFeature()).isEqualTo("comm-trainer");
		assertThat(row.getValue().getUsageContextType()).isEqualTo(CommTrainerTurnCalls.USAGE_CONTEXT_TYPE);
		assertThat(row.getValue().getUsageContextId()).isEqualTo("conversation-1");
		assertThat(row.getValue().getIdentity()).isSameAs(identity);
		assertThat(row.getValue().getResourceSubId()).isEqualTo("node-1");
		assertThat(row.getValue().getStatus()).isEqualTo(AiUsageLogStatus.SUCCESS);
		assertThat(row.getValue().getModelProvider()).isNull();
		verify(usageLogDao, never()).createGuardLog(anyString(), any(), anyString(), any());
	}

	/**
	 * Security check M-4: a click loop at the limit writes one guard row per
	 * person, limit and day, and no start row.
	 */
	@Test
	public void refusalWritesOneGuardRowPerDay() {
		limits.perPerson = 50;
		assertThat(limits.checkAndRecordStart(identity, ctx)).isEqualTo(StartCheck.PERSON_LIMIT);
		limits.guardRows = 1;
		assertThat(limits.checkAndRecordStart(identity, ctx)).isEqualTo(StartCheck.PERSON_LIMIT);
		assertThat(limits.checkAndRecordStart(identity, ctx)).isEqualTo(StartCheck.PERSON_LIMIT);

		verify(usageLogDao).createGuardLog(eq("comm-trainer"), any(), eq("ConversationLimitPerson"), isNull());
		verify(usageLogDao, never()).create(any());
		assertThat(limits.guardCodesSeen).containsOnly("ConversationLimitPerson");
	}

	@Test
	public void countsSinceTheStartOfTheDay() {
		limits.checkAndRecordStart(identity, ctx);
		assertThat(limits.sinceSeen).isEqualTo(DateUtils.getStartOfDay(new Date()));
		assertThat(limits.identityKeysSeen).containsKeys(Long.valueOf(42), null);
	}

	@Test
	public void zeroSwitchesTheLimitOff() {
		when(module.getMaxConversationsPerDay()).thenReturn(0);
		when(module.getMaxConversationsPerDayInstance()).thenReturn(0);
		limits.perPerson = 10000;
		limits.perInstance = 100000;
		assertThat(limits.checkAndRecordStart(identity, ctx)).isEqualTo(StartCheck.OK);
		// no query for a switched off limit
		assertThat(limits.identityKeysSeen).isEmpty();
	}

	@Test
	public void instanceLimit() {
		limits.perPerson = 0;
		limits.perInstance = 999;
		assertThat(limits.checkAndRecordStart(identity, ctx)).isEqualTo(StartCheck.OK);
		limits.perInstance = 1000;
		assertThat(limits.checkAndRecordStart(identity, ctx)).isEqualTo(StartCheck.INSTANCE_LIMIT);
	}

	@Test
	public void refusalWritesGuardRowThatIsNoConversation() {
		limits.perPerson = 50;
		AiUsageContext withId = AiUsageContext.builder().usageContextType(CommTrainerTurnCalls.USAGE_CONTEXT_TYPE)
				.usageContextId("must-not-count").identity(identity).build();
		assertThat(limits.checkAndRecordStart(identity, withId)).isEqualTo(StartCheck.PERSON_LIMIT);

		ArgumentCaptor<AiUsageContext> guardCtx = ArgumentCaptor.forClass(AiUsageContext.class);
		verify(usageLogDao).createGuardLog(eq("comm-trainer"), guardCtx.capture(), eq("ConversationLimitPerson"), isNull());
		// a refusal is no conversation: the row has its own context type and not the id of a conversation
		assertThat(guardCtx.getValue().usageContextType()).isEqualTo(CommTrainerLimits.REFUSAL_CONTEXT_TYPE);
		assertThat(guardCtx.getValue().usageContextId()).isNotEqualTo("must-not-count");
		assertThat(guardCtx.getValue().identity()).isSameAs(identity);
	}

	/**
	 * The limits with counted conversations per identity key, the key
	 * <code>null</code> for the whole instance.
	 */
	private static class CountingLimits extends CommTrainerLimits {

		private int perPerson;
		private int perInstance;
		private int guardRows;
		private final List<String> guardCodesSeen = new ArrayList<>();
		private Date sinceSeen;
		private final Map<Long,Date> identityKeysSeen = new HashMap<>();

		CountingLimits(CommTrainerModule module, AiUsageLogDAO usageLogDao) {
			super(null, module, usageLogDao);
		}

		@Override
		protected int countConversationsSince(Long identityKey, Date since) {
			sinceSeen = since;
			identityKeysSeen.put(identityKey, since);
			return identityKey == null ? perInstance : perPerson;
		}

		@Override
		protected int countGuardRowsSince(Long identityKey, String errorCode, Date since) {
			guardCodesSeen.add(errorCode);
			return guardRows;
		}
	}
}
