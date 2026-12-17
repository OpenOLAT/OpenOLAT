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

import java.util.Date;

import org.apache.logging.log4j.Logger;
import org.olat.core.commons.persistence.DB;
import org.olat.core.commons.services.ai.AiFeature;
import org.olat.core.commons.services.ai.AiUsageLogStatus;
import org.olat.core.commons.services.ai.manager.AiUsageLogDAO;
import org.olat.core.commons.services.ai.model.AiUsageContext;
import org.olat.core.commons.services.ai.model.AiUsageLogImpl;
import org.olat.core.id.Identity;
import org.olat.core.logging.Tracing;
import org.olat.core.util.DateUtils;
import org.olat.modules.commtrainer.CommTrainerModule;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import jakarta.persistence.TypedQuery;

/**
 * The daily limits of the Communication Trainer: the new conversations of one
 * person and of the whole instance since the start of the day. They apply to
 * a new start only, never to a running conversation.
 * <p>
 * A conversation is the set of the AI usage log rows of the feature with the
 * context type of a conversation and the same conversation id
 * (<code>usageContextId</code>). An accepted start writes the first row of
 * the conversation, without a model call: the conversation counts from its
 * start, not from its first model call (security check of 1 Dec 2026, M-3).
 * The check and the row are one step of the same request; two starts of one
 * person in the same few milliseconds can still both pass. A refusal writes
 * a guard row with the context type {@link #REFUSAL_CONTEXT_TYPE}, at most
 * one per person, limit and day (M-4), thus it does not count as a
 * conversation. The count holds on all nodes of a cluster.
 *
 * Initial date: 2026-12-01<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
@Service
public class CommTrainerLimits {

	private static final Logger log = Tracing.createLoggerFor(CommTrainerLimits.class);

	/** The context type of the guard row of a refused start */
	public static final String REFUSAL_CONTEXT_TYPE = "commtrainer-refusal";

	/** The result of the check of a new start */
	public enum StartCheck {
		OK,
		/** The person has started the most conversations of the day */
		PERSON_LIMIT,
		/** All persons of the instance have started the most conversations of the day */
		INSTANCE_LIMIT
	}

	private final DB dbInstance;
	private final CommTrainerModule module;
	private final AiUsageLogDAO aiUsageLogDAO;

	@Autowired
	public CommTrainerLimits(DB dbInstance, CommTrainerModule module, AiUsageLogDAO aiUsageLogDAO) {
		this.dbInstance = dbInstance;
		this.module = module;
		this.aiUsageLogDAO = aiUsageLogDAO;
	}

	/**
	 * Checks a new start against the daily limits. An accepted start writes
	 * the first usage log row of the conversation, thus it counts at once. A
	 * refusal writes a guard row, the first refusal of the day per person
	 * and limit only.
	 *
	 * @param identity The person who starts
	 * @param ctx The usage context of the new conversation: its id, the
	 *        identity, the course and the element
	 * @return OK, or the limit that refuses the start
	 */
	public StartCheck checkAndRecordStart(Identity identity, AiUsageContext ctx) {
		Date since = DateUtils.getStartOfDay(new Date());
		StartCheck check = StartCheck.OK;
		int perPerson = module.getMaxConversationsPerDay();
		if (perPerson > 0 && countConversationsSince(identity.getKey(), since) >= perPerson) {
			check = StartCheck.PERSON_LIMIT;
		} else {
			int perInstance = module.getMaxConversationsPerDayInstance();
			if (perInstance > 0 && countConversationsSince(null, since) >= perInstance) {
				check = StartCheck.INSTANCE_LIMIT;
			}
		}
		if (check == StartCheck.OK) {
			writeStartRow(ctx);
		} else {
			log.info("Communication Trainer: new conversation refused by the daily limit {}", check);
			writeGuardRow(check, identity, since, ctx);
		}
		return check;
	}

	/**
	 * The first row of a conversation: no provider, no model, no tokens.
	 */
	private void writeStartRow(AiUsageContext ctx) {
		AiUsageLogImpl row = new AiUsageLogImpl();
		row.setAiFeature(AiFeature.CommTrainer.getType());
		row.setStatus(AiUsageLogStatus.SUCCESS);
		row.setServiceInterface(CommTrainerLimits.class.getSimpleName());
		row.setServiceMethod("startConversation");
		if (ctx != null) {
			row.setUsageContextType(ctx.usageContextType());
			row.setUsageContextId(ctx.usageContextId());
			row.setIdentity(ctx.identity());
			row.setResourceType(ctx.resourceType());
			row.setResourceId(ctx.resourceId());
			row.setResourceSubId(ctx.resourceSubId());
			if (ctx.locale() != null) {
				row.setLocale(ctx.locale().toString());
			}
		}
		aiUsageLogDAO.create(row);
	}

	private void writeGuardRow(StartCheck check, Identity identity, Date since, AiUsageContext ctx) {
		String errorCode = check == StartCheck.PERSON_LIMIT ? "ConversationLimitPerson" : "ConversationLimitInstance";
		try {
			if (countGuardRowsSince(identity.getKey(), errorCode, since) > 0) {
				// a click loop at the limit writes no row per click
				return;
			}
			// own context type: the builder gives the row a random id, the count
			// of the conversations takes only the rows of the conversations
			AiUsageContext guardCtx = AiUsageContext.builder()
					.usageContextType(REFUSAL_CONTEXT_TYPE)
					.identity(ctx == null ? null : ctx.identity())
					.resourceType(ctx == null ? null : ctx.resourceType())
					.resourceId(ctx == null ? null : ctx.resourceId())
					.resourceSubId(ctx == null ? null : ctx.resourceSubId())
					.locale(ctx == null ? null : ctx.locale())
					.build();
			aiUsageLogDAO.createGuardLog(AiFeature.CommTrainer.getType(), guardCtx, errorCode, null);
		} catch (Exception e) {
			log.warn("Communication Trainer: cannot write the guard row of a refused start", e);
		}
	}

	/**
	 * @param identityKey The person
	 * @param errorCode The error code of the guard row
	 * @param since The start of the period
	 * @return The number of the guard rows of the person with this error code
	 *         since the date
	 */
	protected int countGuardRowsSince(Long identityKey, String errorCode, Date since) {
		Long count = dbInstance.getCurrentEntityManager()
				.createQuery("select count(log) from aiusagelog log where log.aiFeature=:aiFeature and log.usageContextType=:contextType"
						+ " and log.identity.key=:identityKey and log.errorCode=:errorCode and log.creationDate>=:since", Long.class)
				.setParameter("aiFeature", AiFeature.CommTrainer.getType())
				.setParameter("contextType", REFUSAL_CONTEXT_TYPE)
				.setParameter("identityKey", identityKey)
				.setParameter("errorCode", errorCode)
				.setParameter("since", since)
				.getSingleResult();
		return count == null ? 0 : count.intValue();
	}

	/**
	 * @param identityKey The person, <code>null</code> for all persons of the
	 *        instance
	 * @param since The start of the period
	 * @return The number of conversations of the feature started since the
	 *         date
	 */
	protected int countConversationsSince(Long identityKey, Date since) {
		StringBuilder sb = new StringBuilder(256);
		sb.append("select count(distinct log.usageContextId) from aiusagelog log")
		  .append(" where log.aiFeature=:aiFeature and log.usageContextType=:contextType and log.creationDate>=:since");
		if (identityKey != null) {
			sb.append(" and log.identity.key=:identityKey");
		}
		TypedQuery<Long> query = dbInstance.getCurrentEntityManager()
				.createQuery(sb.toString(), Long.class)
				.setParameter("aiFeature", AiFeature.CommTrainer.getType())
				.setParameter("contextType", CommTrainerTurnCalls.USAGE_CONTEXT_TYPE)
				.setParameter("since", since);
		if (identityKey != null) {
			query.setParameter("identityKey", identityKey);
		}
		Long count = query.getSingleResult();
		return count == null ? 0 : count.intValue();
	}
}
