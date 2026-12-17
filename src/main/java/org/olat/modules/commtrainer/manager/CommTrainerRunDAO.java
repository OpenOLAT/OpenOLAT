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

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.olat.basesecurity.IdentityRef;
import org.olat.core.commons.persistence.DB;
import org.olat.core.commons.persistence.PersistenceHelper;
import org.olat.core.id.Identity;
import org.olat.modules.commtrainer.model.CommTrainerCoachAccess;
import org.olat.modules.commtrainer.model.CommTrainerEndReason;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.model.CommTrainerRun;
import org.olat.modules.commtrainer.model.CommTrainerRunImpl;
import org.olat.modules.commtrainer.model.CommTrainerRunRef;
import org.olat.modules.commtrainer.model.CommTrainerRunState;
import org.olat.repository.RepositoryEntry;
import org.olat.repository.RepositoryEntryRef;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * The runs of the Communication Trainer, table <code>o_ctr_run</code>.
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
@Service
public class CommTrainerRunDAO {

	/** The most keys of one delete statement */
	static final int DELETE_CHUNK_SIZE = 500;

	@Autowired
	private DB dbInstance;

	/**
	 * The values of a new run, see {@link CommTrainerRunDAO#createRun(Identity, RepositoryEntry, String, NewRun)}.
	 */
	public record NewRun(String conversationId, Date start, Date end, CommTrainerEndReason endReason,
			CommTrainerRunState state, CommTrainerMedium medium, int learnerTurns, CommTrainerCoachAccess coachAccess,
			BigDecimal points, BigDecimal maxPoints, String scenarioTitle, String scenarioHash, String templateVersion,
			String evaluation, String scenario) {
		//
	}

	public CommTrainerRun createRun(Identity identity, RepositoryEntry entry, String subIdent, NewRun values) {
		CommTrainerRunImpl run = new CommTrainerRunImpl();
		Date now = new Date();
		run.setCreationDate(now);
		run.setLastModified(now);
		run.setIdentity(identity);
		run.setEntry(entry);
		run.setSubIdent(subIdent);
		run.setConversationId(values.conversationId());
		run.setStart(values.start());
		run.setEnd(values.end());
		run.setEndReason(values.endReason());
		run.setState(values.state());
		run.setMedium(values.medium());
		run.setAttempt(values.state().isAttempt());
		run.setLearnerTurns(values.learnerTurns());
		run.setCoachAccess(values.coachAccess());
		run.setPoints(values.points());
		run.setMaxPoints(values.maxPoints());
		run.setScenarioTitle(values.scenarioTitle());
		run.setScenarioHash(values.scenarioHash());
		run.setTemplateVersion(values.templateVersion());
		run.setEvaluation(values.evaluation());
		run.setScenario(values.scenario());
		dbInstance.getCurrentEntityManager().persist(run);
		return run;
	}

	public CommTrainerRun updateRun(CommTrainerRun run) {
		run.setLastModified(new Date());
		return dbInstance.getCurrentEntityManager().merge(run);
	}

	public CommTrainerRun loadByKey(Long key) {
		String query = """
				select run from commtrainerrun as run
				inner join fetch run.identity as ident
				inner join fetch run.entry as re
				where run.key=:key""";
		List<CommTrainerRun> runs = dbInstance.getCurrentEntityManager()
				.createQuery(query, CommTrainerRun.class)
				.setParameter("key", key)
				.getResultList();
		return runs.isEmpty() ? null : runs.get(0);
	}

	public CommTrainerRun loadByConversationId(String conversationId) {
		String query = "select run from commtrainerrun as run where run.conversationId=:conversationId";
		List<CommTrainerRun> runs = dbInstance.getCurrentEntityManager()
				.createQuery(query, CommTrainerRun.class)
				.setParameter("conversationId", conversationId)
				.getResultList();
		return runs.isEmpty() ? null : runs.get(0);
	}

	/**
	 * @return The runs of the person in the course element, the latest first
	 */
	public List<CommTrainerRun> loadRuns(IdentityRef identity, RepositoryEntryRef entry, String subIdent) {
		String query = """
				select run from commtrainerrun as run
				inner join fetch run.identity as ident
				where ident.key=:identityKey and run.entry.key=:entryKey and run.subIdent=:subIdent
				order by run.end desc, run.key desc""";
		return dbInstance.getCurrentEntityManager()
				.createQuery(query, CommTrainerRun.class)
				.setParameter("identityKey", identity.getKey())
				.setParameter("entryKey", entry.getKey())
				.setParameter("subIdent", subIdent)
				.getResultList();
	}

	/**
	 * The number of the runs of each person in the course element whose
	 * access for the coaches is one of the given values. The list of the
	 * coach shows only the numbers of the persons that the coach may see.
	 *
	 * @return The number of runs by the key of the identity
	 */
	public Map<Long, Long> countRunsByIdentity(RepositoryEntryRef entry, String subIdent,
			Collection<CommTrainerCoachAccess> accesses) {
		String query = """
				select run.identity.key, count(run.key) from commtrainerrun as run
				where run.entry.key=:entryKey and run.subIdent=:subIdent and run.coachAccess in (:accesses)
				group by run.identity.key""";
		List<Object[]> rows = dbInstance.getCurrentEntityManager()
				.createQuery(query, Object[].class)
				.setParameter("entryKey", entry.getKey())
				.setParameter("subIdent", subIdent)
				.setParameter("accesses", accesses)
				.getResultList();
		Map<Long, Long> counts = new HashMap<>();
		for (Object[] row : rows) {
			counts.put((Long)row[0], (Long)row[1]);
		}
		return counts;
	}

	/**
	 * @return The number of the runs of the person in the course element that
	 *         count as an attempt
	 */
	public long countAttempts(IdentityRef identity, RepositoryEntryRef entry, String subIdent) {
		String query = """
				select count(run.key) from commtrainerrun as run
				where run.identity.key=:identityKey and run.entry.key=:entryKey and run.subIdent=:subIdent
				and run.attempt=true""";
		List<Long> counts = dbInstance.getCurrentEntityManager()
				.createQuery(query, Long.class)
				.setParameter("identityKey", identity.getKey())
				.setParameter("entryKey", entry.getKey())
				.setParameter("subIdent", subIdent)
				.getResultList();
		return counts.isEmpty() || counts.get(0) == null ? 0l : counts.get(0).longValue();
	}

	/**
	 * @param subIdent The course element, <code>null</code> for all course elements
	 * @return The keys of the runs of the course, of a course element, of a person
	 */
	public List<Long> loadRunKeys(RepositoryEntryRef entry, String subIdent, IdentityRef identity) {
		StringBuilder sb = new StringBuilder(128);
		sb.append("select run.key from commtrainerrun as run where 1=1");
		if (entry != null) {
			sb.append(" and run.entry.key=:entryKey");
		}
		if (subIdent != null) {
			sb.append(" and run.subIdent=:subIdent");
		}
		if (identity != null) {
			sb.append(" and run.identity.key=:identityKey");
		}
		var query = dbInstance.getCurrentEntityManager().createQuery(sb.toString(), Long.class);
		if (entry != null) {
			query.setParameter("entryKey", entry.getKey());
		}
		if (subIdent != null) {
			query.setParameter("subIdent", subIdent);
		}
		if (identity != null) {
			query.setParameter("identityKey", identity.getKey());
		}
		return query.getResultList();
	}

	/**
	 * Deletes the runs, the turns first, in chunks of {@link #DELETE_CHUNK_SIZE}
	 * keys: Oracle accepts at most 1000 values in an "in" list.
	 *
	 * @return The number of deleted runs
	 */
	public int deleteRuns(List<Long> runKeys) {
		if (runKeys == null || runKeys.isEmpty()) {
			return 0;
		}
		int deleted = 0;
		for (List<Long> chunk : PersistenceHelper.chunks(runKeys, DELETE_CHUNK_SIZE)) {
			dbInstance.getCurrentEntityManager()
					.createQuery("delete from commtrainerrunturn as turn where turn.run.key in (:runKeys)")
					.setParameter("runKeys", chunk)
					.executeUpdate();
			deleted += dbInstance.getCurrentEntityManager()
					.createQuery("delete from commtrainerrun as run where run.key in (:runKeys)")
					.setParameter("runKeys", chunk)
					.executeUpdate();
		}
		return deleted;
	}

	public void deleteRun(CommTrainerRunRef run) {
		deleteRuns(List.of(run.getKey()));
	}

	/**
	 * Removes a person as the one who widened the access or corrected the
	 * points of runs of other persons.
	 */
	public void removeActor(IdentityRef identity) {
		dbInstance.getCurrentEntityManager()
				.createQuery("update commtrainerrun as run set run.accessWidenedBy=null where run.accessWidenedBy.key=:identityKey")
				.setParameter("identityKey", identity.getKey())
				.executeUpdate();
		dbInstance.getCurrentEntityManager()
				.createQuery("update commtrainerrun as run set run.correctedBy=null where run.correctedBy.key=:identityKey")
				.setParameter("identityKey", identity.getKey())
				.executeUpdate();
	}
}
