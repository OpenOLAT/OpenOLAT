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
package org.olat.core.commons.services.metrics.manager;

import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.olat.basesecurity.OrganisationStatus;
import org.olat.core.commons.persistence.DB;
import org.olat.core.commons.services.metrics.AbstractCachedMetrics;
import org.olat.core.commons.services.metrics.model.KeyCount;
import org.olat.core.commons.services.metrics.model.RevisionsStatistics;
import org.olat.core.commons.services.metrics.model.StatusCount;
import org.olat.core.commons.services.metrics.model.TypeStatusCount;
import org.olat.course.CourseModule;
import org.olat.course.certificate.CertificateStatus;
import org.olat.modules.openbadges.BadgeAssertion.BadgeAssertionStatus;
import org.olat.modules.openbadges.BadgeClass.BadgeClassTimeUnit;
import org.olat.modules.curriculum.CurriculumElementStatus;
import org.olat.modules.curriculum.CurriculumStatus;
import org.olat.modules.portfolio.BinderStatus;
import org.olat.modules.project.ProjectStatus;
import org.olat.repository.RepositoryEntryStatusEnum;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import jakarta.persistence.TypedQuery;

/**
 * Count queries of the metrics, each limited by a query timeout.
 *
 * Initial date: 3 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
@Service
public class UsageMetricsDAO {
	
	private static final List<String> TRASH_DELETED = List.of(RepositoryEntryStatusEnum.trash.name(),
			RepositoryEntryStatusEnum.deleted.name());
			
	@Autowired
	private DB dbInstance;
	
	public List<StatusCount> countIdentitiesByStatus() {
		String q = """
				select new org.olat.core.commons.services.metrics.model.StatusCount(ident.status, count(ident.key))
				from bidentity ident
				group by ident.status""";
		return query(q, StatusCount.class).getResultList();
	}
	
	public List<TypeStatusCount> countRepositoryEntriesByTypeAndStatus() {
		String q = """
				select new org.olat.core.commons.services.metrics.model.TypeStatusCount(res.resName, re.status, count(re.key))
				from repositoryentry re
				inner join re.olatResource res
				group by res.resName, re.status""";
		return query(q, TypeStatusCount.class).getResultList();
	}
	
	public List<KeyCount> countCourseElementsByType() {
		String q = """
				select new org.olat.core.commons.services.metrics.model.KeyCount(el.type, count(el.key))
				from courseelement el
				inner join el.repositoryEntry re
				where re.status not in (:trashDeleted)
				group by el.type""";
		return query(q, KeyCount.class)
				.setParameter("trashDeleted", TRASH_DELETED)
				.getResultList();
	}
	
	public long countBusinessGroups() {
		String q = "select count(bg.key) from businessgroup bg where bg.resource is not null";
		return query(q, Long.class).getSingleResult().longValue();
	}
	
	public RevisionsStatistics getLastRevisionsStatistics() {
		String q = """
				select new org.olat.core.commons.services.metrics.model.RevisionsStatistics(stats.revisionsSize, stats.creationDate)
				from vfsstatistics stats
				order by stats.creationDate desc""";
		List<RevisionsStatistics> statistics = query(q, RevisionsStatistics.class)
				.setMaxResults(1)
				.getResultList();
		return statistics.isEmpty() ? null : statistics.get(0);
	}
	
	/**
	 * A person with an authentication of two providers counts once for each provider.
	 */
	public List<KeyCount> countAuthenticationsByProvider() {
		String q = """
				select new org.olat.core.commons.services.metrics.model.KeyCount(auth.provider, count(distinct auth.identity.key))
				from authentication auth
				group by auth.provider""";
		return query(q, KeyCount.class).getResultList();
	}
	
	public List<KeyCount> countCoursesByDesign() {
		String q = """
				select new org.olat.core.commons.services.metrics.model.KeyCount(re.technicalType, count(re.key))
				from repositoryentry re
				inner join re.olatResource res
				where res.resName=:courseType and re.status not in (:trashDeleted)
				group by re.technicalType""";
		return query(q, KeyCount.class)
				.setParameter("courseType", CourseModule.ORES_TYPE_COURSE)
				.setParameter("trashDeleted", TRASH_DELETED)
				.getResultList();
	}
	
	public long countCoursesWithLectures() {
		String q = """
				select count(cfg.key) from lectureentryconfig cfg
				inner join cfg.entry re
				where cfg.lectureEnabled=true and re.status not in (:trashDeleted)""";
		return query(q, Long.class)
				.setParameter("trashDeleted", TRASH_DELETED)
				.getSingleResult().longValue();
	}
	
	public long countCurriculums() {
		String q = "select count(cur.key) from curriculum cur where cur.status is null or cur.status<>:deleted";
		return query(q, Long.class)
				.setParameter("deleted", CurriculumStatus.deleted.name())
				.getSingleResult().longValue();
	}
	
	public long countCurriculumImplementations() {
		String q = """
				select count(el.key) from curriculumelement el
				where el.parent is null and (el.status is null or el.status<>:deleted)""";
		return query(q, Long.class)
				.setParameter("deleted", CurriculumElementStatus.deleted.name())
				.getSingleResult().longValue();
	}
	
	public long countPortfolioBinders() {
		String q = """
				select count(binder.key) from pfbinder binder
				where binder.olatResource is null and (binder.status is null or binder.status<>:deleted)""";
		return query(q, Long.class)
				.setParameter("deleted", BinderStatus.deleted.name())
				.getSingleResult().longValue();
	}
	
	public long countMedia() {
		return count("select count(media.key) from mmedia media");
	}
	
	public Map<String, Long> countCertificatesByStatus() {
		String q = "select cer.statusString, count(cer.key) from certificate cer group by cer.statusString";
		return toCounts(query(q, Object[].class).getResultList());
	}
	
	/**
	 * Same rule as CertificationStatus.evaluate: the last certificate of a person, not
	 * archived or revoked, whatever the state of its document.
	 */
	public Map<String, Long> countCurrentCertificatesByValidity(Date date) {
		String q = """
				select sum(case when cer.nextRecertificationDate is null then 1 else 0 end),
				  sum(case when cer.nextRecertificationDate>=:date then 1 else 0 end),
				  sum(case when cer.nextRecertificationDate<:date and cer.recertificationWindowDate>=:date then 1 else 0 end),
				  sum(case when cer.nextRecertificationDate<:date and (cer.recertificationWindowDate is null or cer.recertificationWindowDate<:date) then 1 else 0 end)
				from certificate cer
				where cer.last=true and cer.statusString not in (:inactive)""";
		Object[] row = query(q, Object[].class)
				.setParameter("date", date)
				.setParameter("inactive", List.of(CertificateStatus.archived.name(), CertificateStatus.revoked.name()))
				.getSingleResult();
		return Map.of("unlimited", toLong(row[0]), "valid", toLong(row[1]), "expired_renewable", toLong(row[2]), "expired", toLong(row[3]));
	}
	
	private static long toLong(Object value) {
		return value instanceof Number number ? number.longValue() : 0;
	}
	
	public Map<String, Long> countBadgeAssertionsByStatus() {
		String q = "select assertion.status, count(assertion.key) from badgeassertion assertion group by assertion.status";
		return toCounts(query(q, Object[].class).getResultList());
	}
	
	/**
	 * Same rule as OpenBadgesManager.isBadgeAssertionExpired: the expiry date of the
	 * badge, else the issue date plus the validity period of its badge class. The
	 * period is added in Java as in the manager, because subtracting it from now is
	 * not exact at the end of a month.
	 */
	public Map<String, Long> countIssuedBadgesByValidity(Date date) {
		String q = """
				select assertion.issuedOn, assertion.expires, badgeClass.validityEnabled, badgeClass.validityTimelapse, badgeClass.validityTimelapseUnit
				from badgeassertion assertion
				inner join assertion.badgeClass badgeClass
				where assertion.status=:issued""";
		Map<String, Long> counts = new HashMap<>(Map.of("unlimited", 0L, "valid", 0L, "expired", 0L));
		try (Stream<Object[]> rows = query(q, Object[].class)
				.setParameter("issued", BadgeAssertionStatus.issued)
				.getResultStream()) {
			rows.forEach(row -> counts.merge(toBadgeValidity(row, date), 1L, Long::sum));
		}
		return counts;
	}
	
	private static String toBadgeValidity(Object[] row, Date date) {
		Date expiry = getBadgeExpiry((Date)row[0], (Date)row[1], (Boolean)row[2], (Number)row[3], (BadgeClassTimeUnit)row[4]);
		if (expiry == null) {
			return "unlimited";
		}
		return date.after(expiry) ? "expired" : "valid";
	}
	
	private static Date getBadgeExpiry(Date issuedOn, Date expires, Boolean validityEnabled, Number timelapse, BadgeClassTimeUnit unit) {
		if (expires != null) {
			return expires;
		}
		if (!Boolean.TRUE.equals(validityEnabled) || issuedOn == null || timelapse == null || unit == null) {
			return null;
		}
		Calendar calendar = Calendar.getInstance();
		calendar.setTime(issuedOn);
		switch (unit) {
			case year -> calendar.add(Calendar.YEAR, timelapse.intValue());
			case month -> calendar.add(Calendar.MONTH, timelapse.intValue());
			case week -> calendar.add(Calendar.WEEK_OF_YEAR, timelapse.intValue());
			case day -> calendar.add(Calendar.DAY_OF_YEAR, timelapse.intValue());
		}
		return calendar.getTime();
	}
	
	private static Map<String, Long> toCounts(List<Object[]> rows) {
		Map<String, Long> counts = new HashMap<>();
		for (Object[] row : rows) {
			if (row[0] != null) {
				counts.merge(row[0].toString(), ((Number)row[1]).longValue(), Long::sum);
			}
		}
		return counts;
	}
	
	public long countQualityGenerators() {
		return count("select count(generator.key) from qualitygenerator generator");
	}
	
	public long countQualityDataCollections() {
		return count("select count(collection.key) from qualitydatacollection collection");
	}
	
	public long countAssessmentModesWithSafeExamBrowser() {
		return count("select count(mode.key) from courseassessmentmode mode where mode.safeExamBrowser=true");
	}
	
	public long countProjects() {
		String q = "select count(project.key) from projproject project where project.status<>:deleted";
		return query(q, Long.class)
				.setParameter("deleted", ProjectStatus.deleted)
				.getSingleResult().longValue();
	}
	
	public long countActiveOrganisations() {
		String q = "select count(org.key) from organisation org where org.status=:active";
		return query(q, Long.class)
				.setParameter("active", OrganisationStatus.active.name())
				.getSingleResult().longValue();
	}
	
	public long countQuestionItems() {
		return count("select count(item.key) from questionitem item");
	}
	
	public long countLtiTools() {
		return count("select count(tool.key) from ltitool tool");
	}
	
	public long countLtiPlatforms() {
		return count("select count(platform.key) from ltiplatform platform");
	}
	
	private long count(String jpql) {
		return query(jpql, Long.class).getSingleResult().longValue();
	}
	
	<T> TypedQuery<T> query(String jpql, Class<T> resultClass) {
		return dbInstance.getCurrentEntityManager()
				.createQuery(jpql, resultClass)
				.setHint(AbstractCachedMetrics.QUERY_TIMEOUT_HINT, AbstractCachedMetrics.QUERY_TIMEOUT_MILLIS);
	}
}
