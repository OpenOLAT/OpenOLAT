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
 * frentix GmbH, http://www.frentix.com
 * <p>
 */
package org.olat.repository.manager;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import java.util.stream.Collectors;

import jakarta.persistence.FlushModeType;
import jakarta.persistence.TypedQuery;

import org.apache.logging.log4j.Logger;
import org.olat.basesecurity.GroupRoles;
import org.olat.basesecurity.IdentityImpl;
import org.olat.core.commons.persistence.DB;
import org.olat.core.commons.persistence.PersistenceHelper;
import org.olat.core.commons.persistence.QueryBuilder;
import org.olat.core.commons.services.mark.impl.MarkImpl;
import org.olat.core.id.Identity;
import org.olat.core.id.OrganisationRef;
import org.olat.core.id.Roles;
import org.olat.core.logging.Tracing;
import org.olat.core.util.StringHelper;
import org.olat.course.assessment.manager.UserCourseInformationsManager;
import org.olat.fileresource.types.VideoFileResource;
import org.olat.modules.assessment.AssessmentEntryScoring;
import org.olat.modules.assessment.AssessmentService;
import org.olat.modules.curriculum.CurriculumRef;
import org.olat.modules.taxonomy.TaxonomyModule;
import org.olat.repository.RepositoryEntry;
import org.olat.repository.RepositoryEntryMyView;
import org.olat.repository.RepositoryEntryRef;
import org.olat.repository.RepositoryEntryRuntimeType;
import org.olat.repository.RepositoryEntryStatusEnum;
import org.olat.repository.RepositoryModule;
import org.olat.repository.model.RepositoryEntryMyCourseImpl;
import org.olat.repository.model.RepositoryEntryStatistics;
import org.olat.repository.model.SearchMyRepositoryEntryViewParams;
import org.olat.repository.model.SearchMyRepositoryEntryViewParams.Filter;
import org.olat.repository.model.SearchMyRepositoryEntryViewParams.OrderBy;
import org.olat.resource.OLATResourceImpl;
import org.olat.resource.accesscontrol.ACService;
import org.olat.resource.accesscontrol.AccessControlModule;
import org.olat.user.UserImpl;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 
 * Queries for the view "RepositoryEntryMyCourseView" dedicated to the "My course" feature.
 * The identity is a mandatory parameter.<br>
 * The query has a fail fast mechanism. If the repository
 * entry status specified in the parameters doesn't match a single status allowed by the permissions,
 * the search will be aborted. 
 * 
 * 
 * Initial date: 12.03.2014<br>
 * @author srosse, stephane.rosse@frentix.com, http://www.frentix.com
 *
 */
@Service
public class RepositoryEntryMyCourseQueries {
	
	private static final Logger log = Tracing.createLoggerFor(RepositoryEntryMyCourseQueries.class);
	
	@Autowired
	private DB dbInstance;
	@Autowired
	private AccessControlModule acModule;
	@Autowired
	private TaxonomyModule taxonomyModule;
	@Autowired
	private RepositoryModule repositoryModule;
	@Autowired
	private AssessmentService assessmentService;
	@Autowired
	private UserCourseInformationsManager userCourseInformationsManager;
	@Autowired
	private RepositoryEntryToTaxonomyLevelDAO repositoryEntryToTaxonomyLevelDao;
	
	public int countViews(SearchMyRepositoryEntryViewParams params) {
		if(params.getIdentity() == null) {
			log.error("No identity defined for query");
			return 0;
		}
		
		TypedQuery<Number> query = createMyViewQuery(params, Number.class);
		if(query == null) {
			return 0;
		}
		Number count = query
				.setFlushMode(FlushModeType.COMMIT)
				.getSingleResult();
		return count == null ? 0 : count.intValue();
	}

	public List<RepositoryEntryMyView> searchViews(SearchMyRepositoryEntryViewParams params, int firstResult, int maxResults) {
		if(params.getIdentity() == null) {
			log.error("No identity defined for query");
			return Collections.emptyList();
		}

		TypedQuery<Object[]> query = createMyViewQuery(params, Object[].class);
		if(query == null) {
			return new ArrayList<>();
		}
		query.setFlushMode(FlushModeType.COMMIT)
		     .setFirstResult(firstResult);
		if(maxResults > 0) {
			query.setMaxResults(maxResults);
		}

		// we don't need statistics when rating and comments are disabled unless
		// were searching for videos, there we want to see the launch counter
		// from the statistics
		boolean needStats = repositoryModule.isRatingEnabled() || repositoryModule.isCommentEnabled() ||
				(params.getResourceTypes() != null && params.getResourceTypes().contains(VideoFileResource.TYPE_NAME));
		
		List<Long> repoKeys = new ArrayList<>();
		List<Object[]> objects = query.getResultList();
		List<RepositoryEntryMyCourseImpl> viewImpls = new ArrayList<>(objects.size());
		for(Object[] object:objects) {
			RepositoryEntry re = (RepositoryEntry)object[0];
			Number numOfMarks = (Number)object[1];
			boolean hasMarks = numOfMarks != null && numOfMarks.longValue() > 0;
			Number numOffers = (Number)object[2];
			long offers = numOffers == null ? 0l : numOffers.longValue();
			
			RepositoryEntryStatistics stats;
			if (needStats) {
				stats = re.getStatistics();
			} else {
				stats = null;
			}
			RepositoryEntryMyCourseImpl view = new RepositoryEntryMyCourseImpl(re, stats, hasMarks, offers);
			viewImpls.add(view);
			repoKeys.add(re.getKey());
		}
		
		Map<Long, AtomicLong> levelsMap;
		if(!viewImpls.isEmpty() && taxonomyModule.isEnabled() && !repositoryModule.getTaxonomyRefs().isEmpty()) {
			levelsMap = repositoryEntryToTaxonomyLevelDao.getNumOfTaxonomyLevelsByEntryKeys(repoKeys);
		} else {
			levelsMap = Collections.emptyMap();
		}
		
		Map<Long, AssessmentEntryScoring> repoKeyToAssessmentEntry = assessmentService
				.loadRootAssessmentEntriesByAssessedIdentity(params.getIdentity(), repoKeys).stream()
				.collect(Collectors.toMap(AssessmentEntryScoring::getRepositoryEntryKey, Function.identity(), (u, v) -> u));
		List<RepositoryEntryMyView> views = new ArrayList<>(viewImpls.size());
		for (RepositoryEntryMyCourseImpl view: viewImpls) {
			AssessmentEntryScoring assessmentEntry = repoKeyToAssessmentEntry.getOrDefault(view.getKey(), null);
			if (assessmentEntry != null) {
				BigDecimal score = assessmentEntry.getWeightedScore() != null ? assessmentEntry.getWeightedScore() : assessmentEntry.getScore();
				view.setScore(score != null? Float.valueOf(score.floatValue()): null);
				view.setPassed(assessmentEntry.getPassed());
				view.setCompletion(assessmentEntry.getCompletion());
				view.setGrade(assessmentEntry.getGrade());
				view.setGradeSystemIdent(assessmentEntry.getGradeSystemIdent());
				view.setPerformanceClassIdent(assessmentEntry.getPerformanceClassIdent());
			}
			
			AtomicLong levels = levelsMap.get(view.getKey());
			long numOfLevels = levels == null ? 0l : levels.get();
			view.setNumOfTaxonomyLevels(numOfLevels);
			views.add(view);
		}

		return views;
	}

	private final <T> TypedQuery<T> createMyViewQuery(SearchMyRepositoryEntryViewParams params, Class<T> type) {

		Roles roles = params.getRoles();
		Identity identity = params.getIdentity();
		List<String> resourceTypes = params.getResourceTypes();

		AdditionalParameters additionalParameters = new AdditionalParameters();
		Date now = new Date();
		boolean count = Number.class.equals(type);
		boolean oracle = "oracle".equals(dbInstance.getDbVendor());
		QueryBuilder sb = new QueryBuilder(2048);
		
		if(count) {
			sb.append("select count(v.key) ")
			  .append(" from repositoryentry as v")
			  .append(" inner join v.olatResource as res")
			  .append(" left join v.lifecycle as lifecycle ");
		} else {
			sb.append("select v, ");
			if(params.getMarked() != null && params.getMarked().booleanValue()) {
				sb.append(" 1 as marks,");
			} else {
				additionalParameters.needIdentity();
				sb.append(" (select count(mark.key) from ").append(MarkImpl.class.getName()).append(" as mark ")
				  .append("   where mark.creator.key=:identityKey and mark.resId=v.key and mark.resName='RepositoryEntry'")
				  .append(" ) as marks,");
			}
			if (acModule.isEnabled()) {
				sb.append(" (select count(offer.key) from acoffer as offer ")
				  .append("   where offer.resource=res and offer.valid=true and offer.openAccess=false and offer.guestAccess=false")
				  .append(" ) as offers ");
			} else {
				sb.append(" 0 as offers ");
			}
			appendOrderByInSelect(params, sb, additionalParameters);
			sb.append(" from repositoryentry as v")
			  .append(" inner join ").append(oracle ? "" : "fetch").append(" v.olatResource as res");
			if(repositoryModule.isRatingEnabled() || repositoryModule.isCommentEnabled()) {
				sb.append(" inner join fetch v.statistics as stats");
			}
			sb.append(" left join fetch v.lifecycle as lifecycle ");
			sb.append(" left join fetch v.educationalType as educationalType ");
		}
		
		if(params.getParentEntry() != null) {
			sb.append(" inner join catalogentry as cei on (v.key = cei.repositoryEntry.key)");
		}
		
		// join seems to be quicker
		if(params.getMarked() != null && params.getMarked().booleanValue()) {
			sb.append(" inner join ").append(MarkImpl.class.getName()).append(" as mark2 on (mark2.creator.key=:identityKey and mark2.resId=v.key and mark2.resName='RepositoryEntry')");
		}
		
		sb.append(" where ");
		
		boolean membershipMandatory = params.isMembershipMandatory() || params.isMembershipOnly();
		appendMyViewAccessSubSelect(sb, roles, params.getFilters(),
				membershipMandatory, params.isParticipantsOnly(), params.getOfferValidAt(), params.getOfferOrganisations(),
				params.getEntryStatus(), additionalParameters);
		// Permissions on the status of the entries is unsolvable, abort search
		if(additionalParameters.isVeto()) {
			return null;
		}
		
		if(params.getFilters() != null) {
			for(Filter filter:params.getFilters()) {
				appendFiltersInWhereClause(filter, sb, additionalParameters);
			}
		}
		
		if(params.getRepositoryEntries() != null && !params.getRepositoryEntries().isEmpty()) {
			sb.append(" and v.key in :vKeys");
		}
		
		if(params.isLifecycleFilterDefined()) {
			boolean or = false;
			sb.append(" and (");
			if (params.getFilters().contains(Filter.currentCourses)) {
				sb.append(" lifecycle.validFrom<=:now and lifecycle.validTo>=:now");
				or = true;
			}
			if (params.getFilters().contains(Filter.upcomingCourses)) {
				if (or) {
					sb.append(" or ");
				}
				sb.append(" lifecycle.validFrom>=:now");
				or = true;
			}
			if (params.getFilters().contains(Filter.oldCourses)) {
				if (or) {
					sb.append(" or ");
				}
				sb.append(" lifecycle.validTo<=:now");
			}
			sb.append(")");
		}

		if(params.isWithLecturesEnabled()) {
			sb.append(" and exists (select lectureConfig.key from lectureentryconfig as lectureConfig")
			  .append("  where lectureConfig.entry.key=v.key and lectureConfig.lectureEnabled is true")
			  .append(" )");
		}
		
		if(params.getCurriculums() != null && !params.getCurriculums().isEmpty()) {
			sb.append(" and exists (select el.key from curriculumelement el, repoentrytogroup rel")
			  .append("   where el.curriculum.key in (:curriculumKeys) and rel.entry.key=v.key and el.group.key=rel.group.key")
			  .append(" )");
		}
		
		if (params.isEducationalTypeDefined()) {
			sb.append(" and v.educationalType.key in (:educationalTypeKeys)");
		}
		if (params.getRuntimeTypes() != null && params.getRuntimeTypes().length > 0) {
			sb.append(" and (v.runtimeTypeString in (:runtimeTypes) or v.runtimeTypeString is null)");
		}
		
		if(params.getParentEntry() != null) {
			sb.append(" and cei.parent.key=:parentCeiKey");
		}
		
		if (params.isResourceTypesDefined()) {
			sb.append(" and res.resName in (:resourcetypes)");
		}
		
		String author = params.getAuthor();
		if (StringHelper.containsNonWhitespace(author)) { // fuzzy author search
			author = PersistenceHelper.makeFuzzyQueryString(author);

			sb.append(" and (v.key in (select rel.entry.key from repoentrytogroup as rel, bgroupmember as membership, ")
			     .append(IdentityImpl.class.getName()).append(" as identity, ").append(UserImpl.class.getName()).append(" as user")
		         .append("    where rel.group.key=membership.group.key and membership.identity.key=identity.key and user.identity.key=identity.key")
		         .append("      and membership.role='").append(GroupRoles.owner.name()).append("'")
		         .append("      and (");
			PersistenceHelper.appendFuzzyLike(sb, "user.firstName", "author", dbInstance.getDbVendor());
			sb.append(" or ");
			PersistenceHelper.appendFuzzyLike(sb, "user.lastName", "author", dbInstance.getDbVendor());
			sb.append(" or ");
			PersistenceHelper.appendFuzzyLike(sb, "identity.name", "author", dbInstance.getDbVendor());
			sb.append(" or ");
			PersistenceHelper.appendFuzzyLike(sb, "user.email", "author", dbInstance.getDbVendor());
			sb.append(" )) or");
			PersistenceHelper.appendFuzzyLike(sb, "v.authors", "author", dbInstance.getDbVendor());
			sb.append(" )");
		}

		String text = params.getText();
		if (StringHelper.containsNonWhitespace(text)) {
			text = PersistenceHelper.makeFuzzyQueryString(text);
			sb.append(" and (");
			PersistenceHelper.appendFuzzyLike(sb, "v.displayname", "displaytext", dbInstance.getDbVendor());
			sb.append(" or ");
			PersistenceHelper.appendFuzzyLike(sb, "v.description", "displaytext", dbInstance.getDbVendor());
			sb.append(" or ");
			PersistenceHelper.appendFuzzyLike(sb, "v.objectives", "displaytext", dbInstance.getDbVendor());
			sb.append(" or ");
			PersistenceHelper.appendFuzzyLike(sb, "v.authors", "displaytext", dbInstance.getDbVendor());
			sb.append(")");
		}
		
		Long id = null;
		String refs = null;
		String fuzzyRefs = null;
		if(StringHelper.containsNonWhitespace(params.getIdAndRefs())) {
			refs = params.getIdAndRefs();
			fuzzyRefs = PersistenceHelper.makeFuzzyQueryString(refs);
			sb.append(" and (v.externalId=:ref or ");
			PersistenceHelper.appendFuzzyLike(sb, "v.externalRef", "fuzzyRefs", dbInstance.getDbVendor());
			sb.append(" or v.softkey=:ref");
			if(StringHelper.isLong(refs)) {
				try {
					id = Long.parseLong(refs);
					sb.append(" or v.key=:vKey or res.resId=:vKey");
				} catch (NumberFormatException e) {
					//
				}
			}
			sb.append(")");	
		}
		
		//alt id, refs and title
		Long quickId = null;
		String quickRefs = null;
		String quickText = null;
		if(StringHelper.containsNonWhitespace(params.getIdRefsAndTitle())) {
			quickRefs = params.getIdRefsAndTitle();
			quickText = PersistenceHelper.makeFuzzyQueryString(quickRefs);
			sb.append(" and (v.externalId=:quickRef or ");
			PersistenceHelper.appendFuzzyLike(sb, "v.externalRef", "quickText", dbInstance.getDbVendor());
			sb.append(" or v.softkey=:quickRef or ");
			PersistenceHelper.appendFuzzyLike(sb, "v.displayname", "quickText", dbInstance.getDbVendor());
			if(StringHelper.isLong(quickRefs)) {
				try {
					quickId = Long.parseLong(quickRefs);
					sb.append(" or v.key=:quickVKey or res.resId=:quickVKey");
				} catch (NumberFormatException e) {
					//
				}
			}
			sb.append(")");	
		}
		
		if(!count) {
			appendOrderBy(params, sb);
		}

		TypedQuery<T> dbQuery = dbInstance.getCurrentEntityManager()
				.createQuery(sb.toString(), type);
		if (additionalParameters.isOfferValidAt() && params.getOfferValidAt() != null) {
			dbQuery.setParameter( "offerValidAt", params.getOfferValidAt());
		}
		if (additionalParameters.isOfferOrganisations() && params.getOfferOrganisations() != null && !params.getOfferOrganisations().isEmpty()) {
			dbQuery.setParameter("organisationKeys", params.getOfferOrganisations().stream().map(OrganisationRef::getKey).collect(Collectors.toList()));
		}
		if(params.getParentEntry() != null) {
			dbQuery.setParameter("parentCeiKey", params.getParentEntry().getKey());
		}
		if(params.getCurriculums() != null && !params.getCurriculums().isEmpty()) {
			List<Long> curriculumKeys = params.getCurriculums().stream()
					.map(CurriculumRef::getKey).collect(Collectors.toList());
			dbQuery.setParameter("curriculumKeys", curriculumKeys);
		}
		if (params.isResourceTypesDefined()) {
			dbQuery.setParameter("resourcetypes", resourceTypes);
		}
		if(params.isLifecycleFilterDefined()) {
			dbQuery.setParameter("now", now);
		}
		if(params.getRepositoryEntries() != null && !params.getRepositoryEntries().isEmpty()) {
			List<Long> keys = params.getRepositoryEntries().stream()
					.map(RepositoryEntryRef::getKey).toList();
			dbQuery.setParameter("vKeys", keys);
		}
		if(id != null) {
			dbQuery.setParameter("vKey", id);
		}
		if(refs != null) {
			dbQuery.setParameter("ref", refs);
		}
		if(fuzzyRefs != null) {
			dbQuery.setParameter("fuzzyRefs", fuzzyRefs);
		}
		if(quickId != null) {
			dbQuery.setParameter("quickVKey", quickId);
		}
		if(quickRefs != null) {
			dbQuery.setParameter("quickRef", quickRefs);
		}
		if(quickText != null) {
			dbQuery.setParameter("quickText", quickText);
		}
		if (params.isEducationalTypeDefined()) {
			dbQuery.setParameter("educationalTypeKeys", params.getEducationalTypeKeys());
		}
		if (params.getRuntimeTypes() != null && params.getRuntimeTypes().length > 0) {
			List<String> runtimeTypes = List.of(params.getRuntimeTypes()).stream()
					.map(RepositoryEntryRuntimeType::name)
					.toList();
			dbQuery.setParameter("runtimeTypes", runtimeTypes);
		}
		if(StringHelper.containsNonWhitespace(text)) {
			dbQuery.setParameter("displaytext", text);
		}
		if (StringHelper.containsNonWhitespace(author)) { // fuzzy author search
			dbQuery.setParameter("author", author);
		}
		if(additionalParameters.isIdentity()) {
			dbQuery.setParameter("identityKey", identity.getKey());
		}
		if(additionalParameters.isNeedHalflife()) {
			long halflife = userCourseInformationsManager.getNewnessHalflifeInSeconds();
			dbQuery.setParameter("hnSeconds", Double.valueOf(halflife));
		}
		if(additionalParameters.isNeedScale()) {
			double scale = userCourseInformationsManager.getNewnessScale(now);
			dbQuery.setParameter("scale", Double.valueOf(scale));
		}
		if(additionalParameters.isNeedNow()) {
			dbQuery.setParameter("now", LocalDateTime.now());
		}
		
		return dbQuery;
	}
	
	private void appendMyViewAccessSubSelect(QueryBuilder sb, Roles roles, List<Filter> filters,
			boolean membershipMandatory, boolean participantsOnly,
			Date offerValidAt, List<? extends OrganisationRef> offerOrganisations,
			RepositoryEntryStatusEnum[] entryStatus, AdditionalParameters parameters) {
		if(roles.isGuestOnly()) {
			RepositoryEntryStatusEnum[] activeGuestStatus = subSetOf(ACService.RESTATUS_ACTIVE_GUEST, entryStatus);
			sb.append(" v.publicVisible=true and v.status ").in(activeGuestStatus);
			sb.append(" and res.key in (");
			sb.append("   select resource.key");
			sb.append("     from acoffer offer");
			sb.append("     inner join offer.resource resource");
			sb.append("    where offer.valid = true");
			sb.append("      and offer.guestAccess = true");
			sb.append(")");
			if(activeGuestStatus.length == 0) {
				parameters.veto();
			}
			return;
		}

		List<GroupRoles> inRoles = new ArrayList<>();
		if(filters != null && !filters.isEmpty()) {
			for(Filter filter: filters) {
				if(Filter.asOwner.equals(filter)) {
					inRoles.add(GroupRoles.owner);
				} else if(Filter.asCoach.equals(filter)) {
					inRoles.add(GroupRoles.coach);
				} else if (Filter.asParticipant.equals(filter)) {
					inRoles.add(GroupRoles.participant);
				}
			}
		}
		//+ membership
		boolean emptyRoles = inRoles.isEmpty();
		if(emptyRoles) {
			if(!participantsOnly) {	
				inRoles.add(GroupRoles.owner);
				inRoles.add(GroupRoles.coach);	
			}
			inRoles.add(GroupRoles.participant);
		}
		
		int numOfStatus = 0;

		sb.append("(");
		
		RepositoryEntryStatusEnum[] memberShipsStatus = subSetOf(RepositoryEntryStatusEnum.preparationToClosed(), entryStatus);
		if(memberShipsStatus.length > 0) {
			//make sure that in all case the role is mandatory
			sb.append(" v.key in (select re4.key from repositoryentry as re4 ")
			  .append("   inner join repoentrytogroup as rel4 on (re4.key=rel4.entry.key)")
			  .append("   inner join rel4.group as bsgrp")
			  .append("   inner join bsgrp.members as membership")
			  .append("   where membership.identity.key=:identityKey and (")
			  .append("    membership.role").in(inRoles.stream().toArray(GroupRoles[]::new))
			  .append("    and re4.status ").in(memberShipsStatus)
			  .append("   )")
			  .append(" )");
			numOfStatus += memberShipsStatus.length;
		}
		
		boolean offerValidAtUsed = false;
		boolean offerOrganisationsUsed = false;
		if(emptyRoles && !membershipMandatory) {
			RepositoryEntryStatusEnum[] openAccessStatus = subSetOf(RepositoryEntryStatusEnum.publishedAndClosed(), entryStatus);

			// Open access
			if(openAccessStatus.length > 0) {
				if(numOfStatus > 0) {
					sb.append(" or");
				}
				
				sb.append(" (");
				sb.append(" res.key in (");
				sb.append("   select resource.key");
				sb.append("     from acoffer offer");
				sb.append("     inner join offer.resource resource");
				sb.append("     inner join repositoryentry re2");
				sb.append("        on re2.olatResource.key = resource.key");
				sb.append("       and re2.publicVisible = true");
				sb.append("     inner join offertoorganisation oto");
				sb.append("        on oto.offer.key = offer.key");
				sb.append("    where offer.valid = true");
				sb.append("      and offer.openAccess = true");
				sb.append("      and re2.status ").in(openAccessStatus);
				if (offerOrganisations != null && !offerOrganisations.isEmpty()) {
					sb.append("      and oto.organisation.key in :organisationKeys");
					offerOrganisationsUsed = true;
				}
				sb.append(")"); // in
				sb.append(")"); // or
				
				numOfStatus += openAccessStatus.length;
			}
			
			// Access methods
			RepositoryEntryStatusEnum[] subSetsActiveAccessMethods = subSetOf(ACService.RESTATUS_ACTIVE_METHOD, entryStatus);
			
			if (acModule.isEnabled()) {
				if(numOfStatus > 0) {
					sb.append(" or");
				}

				sb.append(" (");
				sb.append(" v.publicVisible = true");
				if (offerOrganisations != null && !offerOrganisations.isEmpty()) {
					offerOrganisationsUsed = true;
				}
				if (offerValidAt != null) {
					sb.append(" and (");
					// Offers without validity period
					if (subSetsActiveAccessMethods.length > 0) {
						sb.append("exists (");
						appendMethodOfferExistsPrefix(sb, offerOrganisations);
						sb.append("     and offer.validFrom is null and offer.validTo is null");
						sb.append("     and ((offer.validStatus is null and v.status ").in(subSetsActiveAccessMethods).append(")");
						sb.append("          or (offer.validStatus is not null and locate(concat(',', v.status, ','), offer.validStatus) > 0))");
						sb.append("  )");
						sb.append(" or ");
						numOfStatus += subSetsActiveAccessMethods.length;
					}
					// Offers with validity period - if validFrom or validTo is set, validStatus is always set
					sb.append("exists (");
					appendMethodOfferExistsPrefix(sb, offerOrganisations);
					sb.append("     and (offer.validFrom is not null or offer.validTo is not null)");
					sb.append("     and (offer.validFrom is null or date(offer.validFrom)<=:offerValidAt)");
					sb.append("     and (offer.validTo is null or date(offer.validTo)>=:offerValidAt)");
					sb.append("     and offer.validStatus is not null and locate(concat(',', v.status, ','), offer.validStatus) > 0");
					sb.append("  )");
					sb.append(")"); // and
					offerValidAtUsed = true;
					numOfStatus += 1;
				} else if(entryStatus != null && entryStatus.length > 0) {
					sb.append(" and v.status ").in(entryStatus);
					sb.append(" and exists (");
					appendMethodOfferExistsPrefix(sb, offerOrganisations);
					sb.append("  )");
					numOfStatus += entryStatus.length;
				} else {
					sb.append(" and exists (");
					appendMethodOfferExistsPrefix(sb, offerOrganisations);
					sb.append("  )");
				}
				sb.append(")"); // or
			}
		}
		
		sb.append(")");
		if(numOfStatus == 0) {
			parameters.veto();
		} else {
			parameters.needIdentity();
			if(offerValidAtUsed) {
				parameters.needOfferValidAt();
			}
			if(offerOrganisationsUsed) {
				parameters.needOfferOrganisations();
			}
		}
	}
	
	private void appendMethodOfferExistsPrefix(QueryBuilder sb, List<? extends OrganisationRef> offerOrganisations) {
		sb.append("   select 1");
		sb.append("     from acofferaccess access");
		sb.append("     inner join access.offer offer");
		sb.append("     inner join offer.resource resource");
		sb.append("     inner join offertoorganisation oto");
		sb.append("        on oto.offer.key = offer.key");
		sb.append("   where resource.key = res.key");
		sb.append("     and offer.valid = true");
		sb.append("     and offer.openAccess = false");
		sb.append("     and offer.guestAccess = false");
		sb.append("     and access.method.enabled = true");
		if (offerOrganisations != null && !offerOrganisations.isEmpty()) {
			sb.append("     and oto.organisation.key in :organisationKeys");
		}
	}

	/**
	 * Optimize the status to contains only the ones the user search for. If the result
	 * is empty, you need to abort the search if you don't have an other sub-query.
	 *
	 * @param allowed The list of status to optimize
	 * @param filterStatus The status the user search for
	 * @return Intersection of the permitted status and the status used to filter
	 */
	private RepositoryEntryStatusEnum[] subSetOf(RepositoryEntryStatusEnum[] allowed, RepositoryEntryStatusEnum[] filterStatus) {
		if(filterStatus != null && filterStatus.length > 0) {
			List<RepositoryEntryStatusEnum> statusList = new ArrayList<>();
			for(RepositoryEntryStatusEnum fStatus:filterStatus) {
				for(RepositoryEntryStatusEnum allow:allowed) {
					if(fStatus == allow) {
						statusList.add(fStatus);
					}
				}
			}
			allowed = statusList.toArray(new RepositoryEntryStatusEnum[statusList.size()]);
		}
		return allowed;
	}
	
	private void appendFiltersInWhereClause(Filter filter, QueryBuilder sb, AdditionalParameters needParameters) {
		switch(filter) {
			case showAll: break;
			case onlyCourses:
				// much quicker with lot of data than res.resName = 'CourseModule'
				sb.append(" and exists (select oresname.key from ").append(OLATResourceImpl.class.getName()).append(" as oresname")
				  .append("    where oresname.key=v.olatResource.key and oresname.resName='CourseModule'")
				  .append(" )");
				break;
			case passed:
				needParameters.needIdentity();
				sb.append(" and exists (select ae2.key from assessmententry as ae2")
				  .append("    where ae2.repositoryEntry.key = v.key and ae2.passed=true and ae2.entryRoot = true and ae2.identity.key=:identityKey")
				  .append(" )");
				break;
			case notPassed:
				needParameters.needIdentity();
				sb.append(" and exists (select ae3.key from assessmententry as ae3")
				  .append("    where ae3.repositoryEntry.key = v.key and ae3.entryRoot = true and ae3.identity.key=:identityKey and ae3.passed=false")
				  .append(" )");
				break;
			case withoutPassedInfos:
				needParameters.needIdentity();
				sb.append(" and exists (select ae4.key from assessmententry as ae4")
				  .append("    where ae4.repositoryEntry.key = v.key  and ae4.entryRoot = true and ae4.identity.key=:identityKey and ae4.passed is null")
				  .append(" )");
				break;
			default: {}
		}
	}
	
	/**
	 * Append additional informations and values to the select part of the query
	 * needed by the order by.
	 * 
	 * @param params
	 * @param sb
	 * @return
	 */
	private void appendOrderByInSelect(SearchMyRepositoryEntryViewParams params, QueryBuilder sb, AdditionalParameters needParameters) {
		OrderBy orderBy = params.getOrderBy();
		if(orderBy != null) {
			switch(orderBy) {
				case automatic://need lastVisited
				case lastVisited:
					needParameters.needIdentity();
					sb.append(" ,(select infos2.recentLaunch from usercourseinfos as infos2")
					  .append("    where infos2.resource=res and infos2.identity.key=:identityKey")
					  .append(" ) as recentLaunch");
					break;
				case passed:
					needParameters.needIdentity();
					sb.append(" ,(select eff3.passed from effstatement as eff3")
					  .append("    where eff3.resource=res and eff3.identity.key=:identityKey and eff3.lastStatement=true")
					  .append(" ) as passed");
					break;
				case score:
					needParameters.needIdentity();
					sb.append(" ,(select coalesce(ae2.weightedScore, ae2.score)")
					  .append("     from assessmententry as ae2")
					  .append("    where ae2.repositoryEntry.key = v.key")
					  .append("      and ae2.entryRoot = true")
					  .append("      and ae2.identity.key=:identityKey")
					  .append("  ) as score");
					break;
				case completion:
					needParameters.needIdentity();
					sb.append(" ,(select ae.completion")
					  .append("     from assessmententry as ae")
					  .append("    where ae.repositoryEntry.key = v.key")
					  .append("      and ae.entryRoot = true")
					  .append("      and ae.identity.key=:identityKey")
					  .append("  ) as completion");
					break;
				case activity:
					needParameters.needIdentity();
					sb.append(" , (select infos3.activity from usercourseinfos as infos3")
					  .append("   where infos3.resource.key=res.key and infos3.identity.key=:identityKey")
					  .append(" ) as activity");
					break;
				case newest:
					needParameters.needIdentity();
					sb.append(" ,(select min(membership.creationDate) from repoentrytogroup rel ")
					  .append("   inner join rel.group g")
					  .append("   inner join g.members membership")
					  .append("   where rel.entry.key=v.key and membership.identity.key=:identityKey and membership.role").in(GroupRoles.owner, GroupRoles.coach, GroupRoles.participant)
					  .append(" ) as memberSince");
					break;
				case relevance:
					needParameters.needIdentity();
					needParameters.needHalflife();
					needParameters.needScale();
					needParameters.needNow();
					sb.append(" ,(coalesce((select infos3.activity from usercourseinfos as infos3")
					  .append("     where infos3.resource.key=res.key and infos3.identity.key=:identityKey), 0)")
					  .append("   + coalesce(:scale * (case when coalesce((select infos4.visit from usercourseinfos as infos4")
					  .append("        where infos4.resource.key=res.key and infos4.identity.key=:identityKey), 0) <= 2 then 1.0 else 0.0 end)")
					  .append("     * power(2.0, -((:now - (select min(membership.creationDate) from repoentrytogroup rel")
					  .append("        inner join rel.group g")
					  .append("        inner join g.members membership")
					  .append("        where rel.entry.key=v.key and membership.identity.key=:identityKey and membership.role").in(GroupRoles.owner, GroupRoles.coach, GroupRoles.participant)
					  .append("       )) by second) / :hnSeconds), 0)")
					  .append(" ) as relevance");
					break;
				default: //do nothing
			}
		}
	}
	
	private void appendOrderBy(SearchMyRepositoryEntryViewParams params, QueryBuilder sb) {
		OrderBy orderBy = params.getOrderBy();
		boolean asc = params.isOrderByAsc();
		
		if(orderBy != null) {
			switch(orderBy) {
				case automatic://! the sorting is reverse
					if(asc) {
						sb.append(" order by recentLaunch desc nulls last, lifecycle.validFrom desc nulls last, marks desc nulls last, lower(v.displayname) asc, v.key asc ");
					} else {
						sb.append(" order by recentLaunch asc nulls last, lifecycle.validFrom asc nulls last, marks asc nulls last, lower(v.displayname) desc, v.key desc ");
					}
					break;
				case favorit:
					if(asc) {
						sb.append(" order by marks asc, lower(v.displayname) asc, v.key asc");
					} else {
						sb.append(" order by marks desc, lower(v.displayname) desc, v.key desc");
					}
					break;
				case lastVisited:
					sb.append(" order by recentLaunch ");
					appendAsc(sb, asc).append(" nulls last, lower(v.displayname) asc, v.key asc");
					break;
				case passed:
					sb.append(" order by passed ");
					appendAsc(sb, asc).append(" nulls last, lower(v.displayname) asc, v.key asc");
					break;
				case score:
					sb.append(" order by score ");
					appendAsc(sb, asc).append(" nulls last, lower(v.displayname) asc, v.key asc");
					break;
				case completion:
					sb.append(" order by completion ");
					appendAsc(sb, asc).append(" nulls last, lower(v.displayname) asc, v.key asc");
					break;
				case title:
					//life cycle always sorted from the newer to the older.
					if(asc) {
						sb.append(" order by lower(v.displayname) asc, lifecycle.validFrom desc nulls last, lower(v.externalRef) asc nulls last, v.key asc");
					} else {
						sb.append(" order by lower(v.displayname) desc, lifecycle.validFrom desc nulls last, lower(v.externalRef) desc nulls last, v.key desc");
					}
					break;
				case lifecycle:
					sb.append(" order by lifecycle.validFrom ");
					appendAsc(sb, asc).append(" nulls last, lower(v.displayname) asc, v.key asc");
					break;
				case author:
					sb.append(" order by case when v.authors = '' then null else lower(v.authors) end ");
					appendAsc(sb, asc).append(" nulls last, lower(v.displayname) asc");
					break;
				case location:
					sb.append(" order by case when v.location = '' then null else lower(v.location) end ");
					appendAsc(sb, asc).append(" nulls last, lower(v.displayname) asc");
					break;
				case creationDate:
					sb.append(" order by v.creationDate ");
					appendAsc(sb, asc).append(", lower(v.displayname) asc, v.key asc");
					break;
				case lastModified:
					sb.append(" order by v.lastModified ");
					appendAsc(sb, asc).append(", lower(v.displayname) asc, v.key asc");
					break;
				case rating:
					sb.append(" order by v.statistics.rating ");
					if(asc) {
						sb.append(" asc nulls first");
					} else {
						sb.append(" desc nulls last");
					}
					sb.append(", lower(v.displayname) asc, v.key asc");
					break;
				case launchCounter:
					sb.append(" order by v.statistics.launchCounter ");
					if(asc) {
						sb.append(" asc nulls first");
					} else {
						sb.append(" desc nulls last");
					}
					sb.append(", lower(v.displayname) asc, v.key asc");
					break;
				case key:
					sb.append(" order by v.key");
					appendAsc(sb, asc);
					break;
				case displayname:
					sb.append(" order by lower(v.displayname)");
					appendAsc(sb, asc).append(", v.key asc");	
					break;
				case externalRef:
					sb.append(" order by case when v.externalRef = '' then null else lower(v.externalRef) end ");
					appendAsc(sb, asc).append(" nulls last, lower(v.displayname) asc");
					break;
				case externalId:
					sb.append(" order by case when v.externalId = '' then null else lower(v.externalId) end ");
					appendAsc(sb, asc).append(" nulls last, lower(v.displayname) asc");
					break;
				case lifecycleLabel:
					sb.append(" order by case when lifecycle.privateCycle = false and lifecycle.label <> '' then lifecycle.label end ");
					appendAsc(sb, asc).append(" nulls last");
					sb.append(", case when lifecycle.privateCycle = false and lifecycle.softKey <> '' then lifecycle.softKey end ");
					appendAsc(sb, asc).append(" nulls last, lower(v.displayname) asc, v.key asc");
					break;
				case lifecycleSoftkey:
					sb.append(" order by case when lifecycle.privateCycle = false then lifecycle.validFrom end ");
					appendAsc(sb, asc).append(" nulls last");
					sb.append(", case when lifecycle.privateCycle = false then lifecycle.validTo end ");
					appendAsc(sb, asc).append(" nulls last, lower(v.displayname) asc, v.key asc");
					break;
				case lifecycleStart:
					sb.append(" order by lifecycle.validFrom ")
					  .appendAsc(asc).append(" nulls last, lower(v.displayname) asc, v.key asc");
					break;
				case lifecycleEnd:
					sb.append(" order by lifecycle.validTo ");
					appendAsc(sb, asc).append(" nulls last, lower(v.displayname) asc, v.key asc");
					break;
				case custom: 
					if (params.getParentEntry() != null) {
						Integer entryAddPosition = params.getParentEntry().getEntryAddPosition();
						if (entryAddPosition == null) {
							entryAddPosition = repositoryModule.getCatalogAddEntryPosition();
						}
						
						switch(entryAddPosition) {
							case 0:
								sb.append(" order by lower(cei.name) ");
								appendAsc(sb, asc);
								break;
							case 1:
							case 2:
								sb.append(" order by cei.position ");
								appendAsc(sb, asc);
								break;
						}
					}					
					break;
				case activity:
					sb.append(" order by activity ").append("desc", "asc", asc).append(" nulls last, lower(v.displayname) asc, v.key asc ");
					break;
				case newest:
					sb.append(" order by memberSince ").append("desc", "asc", asc).append(" nulls last, lower(v.displayname) asc, v.key asc ");
					break;
				case relevance:
					sb.append(" order by relevance ").append("desc", "asc", asc).append(" nulls last, lower(v.displayname) asc, v.key asc ");
					break;
				default:
					if(asc) {
						sb.append(" order by lower(v.displayname) asc, lifecycle.validFrom desc nulls last, lower(v.externalRef) asc nulls last, v.key asc");
					} else {
						sb.append(" order by lower(v.displayname) desc, lifecycle.validFrom desc nulls last, lower(v.externalRef) desc nulls last, v.key asc");
					}
					break;
			}
		}
	}
	
	private final QueryBuilder appendAsc(QueryBuilder sb, boolean asc) {
		if(asc) {
			sb.append(" asc");
		} else {
			sb.append(" desc");
		}
		return sb;
	}
	
	private static final class AdditionalParameters {
		
		private boolean identity;
		private boolean offerValidAt;
		private boolean offerOrganisations;
		
		private boolean now;
		private boolean scale;
		private boolean halflife;
		
		private boolean veto;
		
		public AdditionalParameters() {
			//
		}
		
		public void needIdentity() {
			identity = true;
		}
		
		public boolean isIdentity() {
			return identity;
		}
		
		public void needOfferValidAt() {
			offerValidAt = true;
		}
		
		public boolean isOfferValidAt() {
			return offerValidAt;
		}
		
		public void needOfferOrganisations() {
			offerOrganisations = true;
		}
		
		public boolean isOfferOrganisations() {
			return offerOrganisations;
		}
		
		public void needScale() {
			scale = true;
		}
		
		public boolean isNeedScale() {
			return scale;
		}
		
		public void needHalflife() {
			halflife = true;
		}
		
		public boolean isNeedHalflife() {
			return halflife;
		}
		
		public void needNow() {
			now = true;
		}
		
		public boolean isNeedNow() {
			return now;
		}
		
		public void veto() {
			veto = true;
		}
		
		public boolean isVeto() {
			return veto;
		}
	}
}