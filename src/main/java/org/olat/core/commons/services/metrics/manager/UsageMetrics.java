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

import java.time.Duration;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

import org.olat.core.commons.services.metrics.AbstractCachedMetrics;
import org.olat.core.commons.services.metrics.model.KeyCount;
import org.olat.core.commons.services.metrics.model.RevisionsStatistics;
import org.olat.core.commons.services.metrics.model.StatusCount;
import org.olat.core.id.Identity;
import org.olat.core.util.StringHelper;
import org.olat.course.certificate.CertificateStatus;
import org.olat.course.condition.ConditionNodeAccessProvider;
import org.olat.course.learningpath.manager.LearningPathNodeAccessProvider;
import org.olat.login.LoginModule;
import org.olat.login.auth.AuthenticationProvider;
import org.olat.login.oauth.OAuthLoginModule;
import org.olat.login.oauth.OAuthSPI;
import org.olat.login.oauth.spi.GenericOAuth2Provider;
import org.olat.modules.openbadges.BadgeAssertion.BadgeAssertionStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.MultiGauge;
import io.micrometer.core.instrument.MultiGauge.Row;
import io.micrometer.core.instrument.Tags;

/**
 *
 * Initial date: 3 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
@Component
public class UsageMetrics extends AbstractCachedMetrics {
	
	private static final List<String> USER_STATUS = List.of("active", "blocked", "pending", "inactive", "deleted");
	
	private static final List<String> COURSE_DESIGNS = List.of(LearningPathNodeAccessProvider.TYPE, ConditionNodeAccessProvider.TYPE);
	private static final String OAUTH_GENERIC = "oauth_generic";
	private static final List<String> CERTIFICATE_STATUS = Arrays.stream(CertificateStatus.values()).map(Enum::name).toList();
	private static final List<String> CERTIFICATE_VALIDITY = List.of("unlimited", "valid", "expired_renewable", "expired");
	private static final List<String> BADGE_STATUS = Arrays.stream(BadgeAssertionStatus.values()).map(Enum::name).toList();
	private static final List<String> BADGE_VALIDITY = List.of("unlimited", "valid", "expired");
	
	private MultiGauge users;
	private MultiGauge repositoryEntries;
	private MultiGauge courseElements;
	private MultiGauge authentications;
	private MultiGauge courses;
	private MultiGauge certificates;
	private MultiGauge currentCertificates;
	private MultiGauge badges;
	private MultiGauge issuedBadges;
	private List<CountMetric> countMetrics;
	private final Map<String, Double> counts = new ConcurrentHashMap<>();
	private volatile double groups = Double.NaN;
	private volatile double revisionsSize = Double.NaN;
	private volatile double vfsRefreshTimestamp = Double.NaN;
	
	@Autowired
	private LoginModule loginModule;
	@Autowired
	private OAuthLoginModule oauthLoginModule;
	@Autowired
	private UsageMetricsDAO usageMetricsDAO;
	
	@Override
	public String getGroup() {
		return "usage";
	}
	
	@Override
	public Duration getMaxAge() {
		return Duration.ofMinutes(5);
	}
	
	@Override
	protected void bindMeters(MeterRegistry registry) {
		users = MultiGauge.builder("openolat.users")
				.description(cached("Users by status"))
				.register(registry);
		repositoryEntries = MultiGauge.builder("openolat.repository.entries")
				.description(cached("Learning resources by type and status"))
				.register(registry);
		courseElements = MultiGauge.builder("openolat.course.elements")
				.description(cached("Course elements by type, without courses in the trash"))
				.register(registry);
		Gauge.builder("openolat.groups", this, metrics -> metrics.groups)
				.description(cached("Groups"))
				.register(registry);
		Gauge.builder("openolat.revisions.size", this, metrics -> metrics.revisionsSize)
				.description(cached("Size of the file revisions from the daily file statistics"))
				.baseUnit("bytes")
				.register(registry);
		Gauge.builder("openolat.metrics.refresh.timestamp", this, metrics -> metrics.vfsRefreshTimestamp)
				.description("Time of the last successful refresh of a cached group of values")
				.tag("group", "vfs")
				.baseUnit("seconds")
				.register(registry);
		authentications = MultiGauge.builder("openolat.authentications")
				.description(cached("Users by login provider, generic OAuth providers together"))
				.register(registry);
		courses = MultiGauge.builder("openolat.courses")
				.description(cached("Courses by course design, without courses in the trash"))
				.register(registry);
		certificates = MultiGauge.builder("openolat.certificates")
				.description(cached("Certificates by status"))
				.register(registry);
		currentCertificates = MultiGauge.builder("openolat.certificates.current")
				.description(cached("Last certificate per person and course or program, not archived or revoked, by validity"))
				.register(registry);
		badges = MultiGauge.builder("openolat.badges")
				.description(cached("Badges by status"))
				.register(registry);
		issuedBadges = MultiGauge.builder("openolat.badges.issued")
				.description(cached("Issued badges by validity"))
				.register(registry);
				
		countMetrics = List.of(
				new CountMetric("courses.with.lectures", "Courses with absence management, without courses in the trash", usageMetricsDAO::countCoursesWithLectures),
				new CountMetric("curriculum.products", "Products of the course planner", usageMetricsDAO::countCurriculums),
				new CountMetric("curriculum.implementations", "Implementations of the course planner", usageMetricsDAO::countCurriculumImplementations),
				new CountMetric("portfolio.binders", "Portfolio binders", usageMetricsDAO::countPortfolioBinders),
				new CountMetric("media", "Media of the media center", usageMetricsDAO::countMedia),
				new CountMetric("quality.generators", "Generators of the quality management", usageMetricsDAO::countQualityGenerators),
				new CountMetric("quality.data.collections", "Data collections of the quality management", usageMetricsDAO::countQualityDataCollections),
				new CountMetric("assessment.modes.seb", "Assessment modes with Safe Exam Browser", usageMetricsDAO::countAssessmentModesWithSafeExamBrowser),
				new CountMetric("projects", "Projects", usageMetricsDAO::countProjects),
				new CountMetric("organisations", "Active organisations", usageMetricsDAO::countActiveOrganisations),
				new CountMetric("qpool.items", "Items of the question bank", usageMetricsDAO::countQuestionItems),
				new CountMetric("lti.tools", "LTI 1.3 tools", usageMetricsDAO::countLtiTools),
				new CountMetric("lti.platforms", "LTI 1.3 platforms", usageMetricsDAO::countLtiPlatforms));
		for (CountMetric countMetric : countMetrics) {
			Gauge.builder("openolat." + countMetric.name(), counts, values -> values.getOrDefault(countMetric.name(), Double.NaN))
					.description(cached(countMetric.description()))
					.register(registry);
		}
	}
	
	@Override
	public void refreshCache() {
		refresh("users", this::refreshUsers, clear(users));
		refresh("repository_entries", this::refreshRepositoryEntries, clear(repositoryEntries));
		refresh("course_elements", this::refreshCourseElements, clear(courseElements));
		refresh("groups", () -> groups = usageMetricsDAO.countBusinessGroups(), () -> groups = Double.NaN);
		refresh("revisions_size", this::refreshRevisionsSize, () -> {
			revisionsSize = Double.NaN;
			vfsRefreshTimestamp = Double.NaN;
		});
		refresh("authentications", this::refreshAuthentications, clear(authentications));
		refresh("courses_by_design", this::refreshCoursesByDesign, clear(courses));
		refresh("certificates", () -> register(certificates, "status", CERTIFICATE_STATUS,
				usageMetricsDAO.countCertificatesByStatus()), clear(certificates));
		refresh("certificates_current", () -> register(currentCertificates, "validity", CERTIFICATE_VALIDITY,
				usageMetricsDAO.countCurrentCertificatesByValidity(new Date())), clear(currentCertificates));
		refresh("badges", () -> register(badges, "status", BADGE_STATUS,
				usageMetricsDAO.countBadgeAssertionsByStatus()), clear(badges));
		refresh("badges_issued", () -> register(issuedBadges, "validity", BADGE_VALIDITY,
				usageMetricsDAO.countIssuedBadgesByValidity(new Date())), clear(issuedBadges));
		for (CountMetric countMetric : countMetrics) {
			String name = countMetric.name();
			refresh(name.replace('.', '_'),
					() -> counts.put(name, Double.valueOf(countMetric.query().getAsLong())),
					() -> counts.put(name, Double.NaN));
		}
	}
	
	private void refreshAuthentications() {
		Map<String, String> providerLabels = getProviderLabels();
		Map<String, Long> providerCounts = new TreeMap<>();
		for (KeyCount row : usageMetricsDAO.countAuthenticationsByProvider()) {
			String label = providerLabels.get(row.key());
			if (StringHelper.containsNonWhitespace(label)) {
				providerCounts.merge(label, row.count(), Long::sum);
			}
		}
		register(authentications, providerCounts.entrySet().stream()
				.map(entry -> Row.of(Tags.of("provider", entry.getKey()), entry.getValue()))
				.toList());
	}
	
	private Map<String, String> getProviderLabels() {
		Map<String, String> labels = new HashMap<>();
		for (AuthenticationProvider provider : loginModule.getAuthenticationProviders()) {
			labels.put(provider.getName(), provider.getName());
		}
		for (OAuthSPI spi : oauthLoginModule.getAllSPIs()) {
			labels.put(spi.getProviderName(), spi instanceof GenericOAuth2Provider ? OAUTH_GENERIC : spi.getProviderName());
		}
		return labels;
	}
	
	private void refreshCoursesByDesign() {
		Map<String, Long> designCounts = new LinkedHashMap<>();
		COURSE_DESIGNS.forEach(design -> designCounts.put(design, 0L));
		for (KeyCount row : usageMetricsDAO.countCoursesByDesign()) {
			if (designCounts.containsKey(row.key())) {
				designCounts.put(row.key(), row.count());
			}
		}
		register(courses, designCounts.entrySet().stream()
				.map(entry -> Row.of(Tags.of("design", entry.getKey()), entry.getValue()))
				.toList());
	}
	
	private void register(MultiGauge multiGauge, String tag, List<String> values, Map<String, Long> counts) {
		register(multiGauge, values.stream()
				.map(value -> Row.of(Tags.of(tag, value), counts.getOrDefault(value, 0L)))
				.toList());
	}
	
	private void refreshUsers() {
		Map<String, Long> statusCounts = new LinkedHashMap<>();
		USER_STATUS.forEach(status -> statusCounts.put(status, 0L));
		for (StatusCount row : usageMetricsDAO.countIdentitiesByStatus()) {
			String status = toUserStatus(row.status());
			if (StringHelper.containsNonWhitespace(status)) {
				statusCounts.merge(status, row.count(), Long::sum);
			}
		}
		register(users, statusCounts.entrySet().stream()
				.map(entry -> Row.of(Tags.of("status", entry.getKey()), entry.getValue()))
				.toList());
	}
	
	static String toUserStatus(int status) {
		if (status < Identity.STATUS_VISIBLE_LIMIT.intValue()) {
			return "active";
		}
		if (status == Identity.STATUS_LOGIN_DENIED.intValue()) {
			return "blocked";
		}
		if (status == Identity.STATUS_PENDING.intValue()) {
			return "pending";
		}
		if (status == Identity.STATUS_INACTIVE.intValue()) {
			return "inactive";
		}
		if (status == Identity.STATUS_DELETED.intValue()) {
			return "deleted";
		}
		return null;
	}
	
	private void refreshRepositoryEntries() {
		register(repositoryEntries, usageMetricsDAO.countRepositoryEntriesByTypeAndStatus().stream()
				.map(row -> Row.of(Tags.of("type", Objects.toString(row.type(), ""), "status", Objects.toString(row.status(), "")), row.count()))
				.toList());
	}
	
	private void refreshCourseElements() {
		register(courseElements, usageMetricsDAO.countCourseElementsByType().stream()
				.map(row -> Row.of(Tags.of("type", Objects.toString(row.key(), "")), row.count()))
				.toList());
	}
	
	private void refreshRevisionsSize() {
		RevisionsStatistics statistics = usageMetricsDAO.getLastRevisionsStatistics();
		if (statistics == null) {
			revisionsSize = Double.NaN;
			vfsRefreshTimestamp = Double.NaN;
		} else {
			revisionsSize = statistics.revisionsSize();
			vfsRefreshTimestamp = statistics.creationDate().getTime() / 1000d;
		}
	}
	
	private record CountMetric(String name, String description, LongSupplier query) {
	
	}
}
