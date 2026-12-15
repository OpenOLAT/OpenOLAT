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

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

import jakarta.persistence.TypedQuery;

import org.apache.commons.lang3.time.DateUtils;
import org.apache.logging.log4j.Logger;
import org.olat.basesecurity.Group;
import org.olat.basesecurity.GroupRoles;
import org.olat.basesecurity.IdentityImpl;
import org.olat.basesecurity.IdentityRef;
import org.olat.basesecurity.OrganisationRoles;
import org.olat.core.commons.persistence.DB;
import org.olat.core.commons.persistence.PersistenceHelper;
import org.olat.core.commons.persistence.QueryBuilder;
import org.olat.core.commons.services.mark.impl.MarkImpl;
import org.olat.core.id.Identity;
import org.olat.core.id.Organisation;
import org.olat.core.id.OrganisationRef;
import org.olat.core.id.Roles;
import org.olat.core.logging.Tracing;
import org.olat.core.util.StringHelper;
import org.olat.course.assessment.manager.UserCourseInformationsManager;
import org.olat.modules.curriculum.CurriculumModule;
import org.olat.modules.lecture.LectureModule;
import org.olat.modules.taxonomy.TaxonomyLevelRef;
import org.olat.repository.RepositoryEntry;
import org.olat.repository.RepositoryEntryAuthorView;
import org.olat.repository.RepositoryEntryAuthorViewResults;
import org.olat.repository.RepositoryEntryRuntimeType;
import org.olat.repository.RepositoryEntryStatusEnum;
import org.olat.repository.handlers.RepositoryHandlerFactory;
import org.olat.repository.handlers.RepositoryHandlerFactory.OrderedRepositoryHandler;
import org.olat.repository.model.RepositoryEntryAuthorImpl;
import org.olat.repository.model.SearchAuthorRepositoryEntryViewParams;
import org.olat.repository.model.SearchAuthorRepositoryEntryViewParams.OrderBy;
import org.olat.repository.model.SearchAuthorRepositoryEntryViewParams.ResourceUsage;
import org.olat.user.UserImpl;
import org.olat.user.UserManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 
 * Queries for the view "RepositoryEntryMyCourseView" dedicated to the "My course" feature.
 * The identity is a mandatory parameter.
 * 
 * 
 * Initial date: 12.03.2014<br>
 * @author srosse, stephane.rosse@frentix.com, http://www.frentix.com
 *
 */
@Service
public class RepositoryEntryAuthorQueries {
	
	private static final Logger log = Tracing.createLoggerFor(RepositoryEntryAuthorQueries.class);
	
	@Autowired
	private DB dbInstance;
	@Autowired
	private UserManager userManager;
	@Autowired
	private LectureModule lectureModule;
	@Autowired
	private CurriculumModule curriculumModule;
	@Autowired
	private RepositoryHandlerFactory repositoryHandlerFactory;
	@Autowired
	private UserCourseInformationsManager userCourseInformationsManager;
	
	public int countViews(SearchAuthorRepositoryEntryViewParams params) {
		if(params.getIdentity() == null) {
			log.error("No identity defined for query");
			return 0;
		}

		TypedQuery<Number> query = createViewQuery(params, Number.class);
		Number count = query.getSingleResult();
		return count == null ? 0 : count.intValue();
	}

	public RepositoryEntryAuthorViewResults searchViews(SearchAuthorRepositoryEntryViewParams params, int firstResult, int maxResults) {
		if(params.getIdentity() == null) {
			log.error("No identity defined for query");
			return new RepositoryEntryAuthorViewResults(Collections.emptyList(), true);
		}

		TypedQuery<Object[]> query = createViewQuery(params,  Object[].class);
		query.setFirstResult(firstResult);
		if(maxResults > 0) {
			query.setMaxResults(maxResults);
		}
		
		List<Object[]> objects =  query.getResultList();
		List<RepositoryEntryAuthorView> views = new ArrayList<>(objects.size());
		for(Object[] object:objects) {
			RepositoryEntry re = (RepositoryEntry)object[0];
			
			Number numOfMarks = (Number)object[1];
			boolean hasMarks = numOfMarks != null && numOfMarks.longValue() > 0;

			long offers = PersistenceHelper.extractPrimitiveLong(object, 2);
			int references = PersistenceHelper.extractPrimitiveInt(object, 3);
			int curriculumElements = PersistenceHelper.extractPrimitiveInt(object, 4);
			
			Number numOfBinders = (Number)object[5];
			references += numOfBinders == null ? 0 : numOfBinders.intValue();

			boolean lectureEnabled = false;
			boolean rollCallEnabled = false;
			if(lectureModule.isEnabled()) {
				lectureEnabled = PersistenceHelper.extractBoolean(object, 6, false);
				rollCallEnabled = PersistenceHelper.extractBoolean(object, 7, false);
			}
			
			String deletedByName = null;
			if(params.hasStatus(RepositoryEntryStatusEnum.trash)) {
				Identity deletedBy = re.getDeletedBy();
				if(deletedBy != null) {
					deletedByName = userManager.getUserDisplayName(deletedBy);
				}
			}
			
			views.add(new RepositoryEntryAuthorImpl(re, hasMarks, offers,
					references, curriculumElements, deletedByName,
					lectureEnabled, rollCallEnabled));
		}
		return new RepositoryEntryAuthorViewResults(views, maxResults <= 0);
	}

	private <T> TypedQuery<T> createViewQuery(SearchAuthorRepositoryEntryViewParams params, Class<T> type) {

		IdentityRef identity = params.getIdentity();
		List<String> resourceTypes = params.getResourceTypes();
		boolean oracle = "oracle".equals(dbInstance.getDbVendor());

		boolean count = Number.class.equals(type);
		AdditionalParameters additionalParameters = new AdditionalParameters();
		
		QueryBuilder sb = new QueryBuilder(2048);
		if(count) {
			sb.append("select count(v.key) ")
			  .append(" from repositoryentry as v")
			  .append(" inner join v.olatResource as res")
			  .append(" left join v.lifecycle as lifecycle");
		} else {
			sb.append("select v, ");
			if(params.getMarked() != null && params.getMarked().booleanValue()) {
				sb.append(" 1 as marks,");
			} else {
				sb.append(" (select count(mark.key) from ").append(MarkImpl.class.getName()).append(" as mark ")
				  .append("   where mark.creator.key=:identityKey and mark.resId=v.key and mark.resName='RepositoryEntry'")
				  .append(" ) as marks,");
				additionalParameters.needIdentity();
			}
			sb.append(" (select count(offer.key) from acoffer as offer ")
			  .append("   where offer.resource.key=res.key and offer.valid=true")
			  .append(" ) as offers,");
			sb.append(" refs.num as countReferences,");
			if(curriculumModule.isEnabled()) {
				sb.append(" curriculumElements.num as countCurriculumElements,");
			} else {
				sb.append(" 0 as countCurriculumElements,");
			}
			
			if(params.includeResourceType("BinderTemplate")) {
				sb.append(" binders.num as countBinders");
			} else {
				sb.append(" 0 as countBinders");
			}
			if(lectureModule.isEnabled()) {
				sb.append(", lectureConfig.lectureEnabled")
				  .append(", case when lectureConfig.rollCallEnabled=true then true else ").append(lectureModule.isRollCallDefaultEnabled()).append(" end as rollCallEnabled");
			}
			appendOrderByInSelect(params, sb, additionalParameters);
			sb.append(" from repositoryentry as v")
			  .append(" inner join ").append(oracle ? "" : "fetch").append(" v.olatResource as res")
			  .append(" inner join fetch v.statistics as stats")
			  .append(" left join fetch v.educationalType as educationalType")
			  .append(" left join fetch v.lifecycle as lifecycle ");
			if(params.hasStatus(RepositoryEntryStatusEnum.trash)) {
				sb.append(" left join fetch v.deletedBy as deletedBy")
				  .append(" left join fetch deletedBy.user as deletedByUser");
			}
			if(lectureModule.isEnabled()) {
				sb.append(" left join fetch lectureentryconfig as lectureConfig on (lectureConfig.entry.key=v.key) ");
			}
			sb.append(" left join (select ref.target.key targetKey, count(ref.key) num from references as ref ")
			  .append("   group by ref.target.key")
			  .append(" ) as refs on refs.targetKey = res.key");
			if(curriculumModule.isEnabled()) {
				sb.append(" left join (select reToCurElGroup.entry.key entryKey, count(curel.key) num from curriculumelement as curel")
				  .append("   inner join curel.group as curElGroup")
				  .append("   inner join repoentrytogroup as reToCurElGroup on (curElGroup.key=reToCurElGroup.group.key)")
				  .append("   group by reToCurElGroup.entry.key")
				  .append(" ) as curriculumElements on curriculumElements.entryKey = v.key");
			}
			if(params.includeResourceType("BinderTemplate")) {
				sb.append(" left join (select template.olatResource.key templateResKey, count(binder.key) num from pfbinder as binder")
				  .append("   inner join binder.template as template")
				  .append("   where template.olatResource.resName='BinderTemplate'")
				  .append("   group by template.olatResource.key")
				  .append(" ) as binders on binders.templateResKey = res.key");
			}
		}

		sb.append(" where");
		
		if (params.isOwned() || params.isShared()) {
			appendOwnerAccessSubSelect(sb, params, additionalParameters);
		} else {
			appendAccessSubSelect(sb, params, additionalParameters);
		}

		if (params.getOerRelease() != null && params.getOerRelease() != SearchAuthorRepositoryEntryViewParams.OERRelease.all) {
			if (params.getOerRelease() == SearchAuthorRepositoryEntryViewParams.OERRelease.notReleased) {
				sb.append(" and v.canIndexMetadata=false");
			} else {
				sb.append(" and v.canIndexMetadata=true");
			}
		}
		
		if(params.getResourceUsage() != null && params.getResourceUsage() != ResourceUsage.all) {
			sb.append(" and res.resName!='CourseModule' and");	
			if(params.getResourceUsage() == ResourceUsage.notUsed) {
				sb.append(" not");
			}
			sb.append(" exists (select ref.key from references as ref where ref.target.key=res.key)");
		}

		if (params.isResourceTypesDefined()) {
			sb.append(" and res.resName in (:resourcetypes)");
		}
		if (params.isTechnicalTypeDefined()) {
			sb.append(" and v.technicalType in (:technicalTypes)");
		}
		if (params.isEducationalTypeDefined()) {
			sb.append(" and v.educationalType.key in (:educationalTypeKeys)");
		}
		if (params.getRuntimeTypes() != null && !params.getRuntimeTypes().isEmpty()) {
			sb.append(" and v.runtimeTypeString in (:runtimeTypes)");
		}
		if(params.getMarked() != null && params.getMarked().booleanValue()) {
			additionalParameters.needIdentity();
			sb.append(" and exists (select mark2.key from ").append(MarkImpl.class.getName()).append(" as mark2 ")
			  .append("   where mark2.creator.key=:identityKey and mark2.resId=v.key and mark2.resName='RepositoryEntry'")
			  .append(" )");
		}
		if (params.isLicenseTypeDefined()) {
			sb.append(" and exists (");
			sb.append(" select license.key from license as license");
			sb.append("  where license.resId=res.resId and license.resName=res.resName");
			sb.append("    and license.licenseType.key in (:licenseTypeKeys))");
		}
		if (params.isEntryOrganisationsDefined() && !params.isOwned() && !params.isShared()) {
			sb.append(" and exists (select reToOrg.key from repoentrytoorganisation as reToOrg")
			  .append("  where reToOrg.entry.key=v.key and reToOrg.organisation.key in (:organisationKeys))");
		}
		if (params.getTaxonomyLevels() != null) {
			sb.append(" and exists (select reToTax.key from repositoryentrytotaxonomylevel as reToTax")
			  .append("  where reToTax.entry.key=v.key and reToTax.taxonomyLevel.key in (:taxonomyLevelKeys))");
		}
		if (params.getExcludeEntryKeys() != null && !params.getExcludeEntryKeys().isEmpty()) {
			sb.append(" and v.key not in (:excludeEntryKeys)");
		}
		
		String author = null;
		if (StringHelper.containsNonWhitespace(params.getAuthor())) { // fuzzy author search
			author = PersistenceHelper.makeFuzzyQueryString(params.getAuthor());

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
			sb.append(" )) or ");
			PersistenceHelper.appendFuzzyLike(sb, "v.authors", "author", dbInstance.getDbVendor());
			sb.append(" )");
		}

		String displayname = params.getDisplayname();
		if (StringHelper.containsNonWhitespace(displayname)) {
			if (!params.isExactSearch()) {
				displayname = PersistenceHelper.makeFuzzyQueryString(displayname);
			}
			sb.append(" and ");
			PersistenceHelper.appendFuzzyLike(sb, "v.displayname", "displayname", dbInstance.getDbVendor());
		}
		
		String reference = params.getReference();
		if (StringHelper.containsNonWhitespace(reference)) {
			if (!params.isExactSearch()) {
				reference = PersistenceHelper.makeFuzzyQueryString(reference);
			}
			sb.append(" and ");
			PersistenceHelper.appendFuzzyLike(sb, "v.externalRef", "externalRef", dbInstance.getDbVendor());
		}
		
		String desc = params.getDescription();
		if (StringHelper.containsNonWhitespace(desc)) {
			if (!params.isExactSearch()) {
				desc = PersistenceHelper.makeFuzzyQueryString(desc);
			}
			sb.append(" and ");
			PersistenceHelper.appendFuzzyLike(sb, "v.description", "desc", dbInstance.getDbVendor());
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
		
		//quick search
		Long quickId = null;
		String quickRefs = null;
		String quickText = null;
		if(StringHelper.containsNonWhitespace(params.getIdRefsAndTitle())) {
			quickRefs = params.getIdRefsAndTitle();
			sb.append(" and (v.externalId=:quickRef or ");
			PersistenceHelper.appendFuzzyLike(sb, "v.externalRef", "quickText", dbInstance.getDbVendor());
			sb.append(" or v.softkey=:quickRef or ");
			quickText = PersistenceHelper.makeFuzzyQueryString(quickRefs);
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
		
		if(Boolean.TRUE.equals(params.getManagedResources())) {
			sb.append(" and v.managedFlagsString is not null");
		} else if(Boolean.FALSE.equals(params.getManagedResources())) {
			sb.append(" and v.managedFlagsString is null");
		}
		
		if(params.getValidFrom() != null ) {
			sb.append(" and lifecycle.validFrom>=:validFrom");
		}
		if(params.getValidTo() != null) {
			sb.append(" and lifecycle.validTo<=:validTo");
		}
		if(params.getLifecycleKeys() != null && !params.getLifecycleKeys().isEmpty()) {
			sb.append(" and lifecycle.key in (:lifecycleKeys)");
		}

		if(!count) {
			appendAuthorViewOrderBy(params, sb);
		}

		TypedQuery<T> dbQuery = dbInstance.getCurrentEntityManager()
				.createQuery(sb.toString(), type);
		if (params.isResourceTypesDefined()) {
			dbQuery.setParameter("resourcetypes", resourceTypes);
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
		
		if(params.getValidFrom() != null ) {
			dbQuery.setParameter("validFrom", DateUtils.toLocalDateTime(params.getValidFrom()));
		}
		if(params.getValidTo() != null) {
			dbQuery.setParameter("validTo", DateUtils.toLocalDateTime(params.getValidTo()));
		}
		if(params.getLifecycleKeys() != null && !params.getLifecycleKeys().isEmpty()) {
			dbQuery.setParameter("lifecycleKeys", params.getLifecycleKeys());
		}
		
		if (params.isTechnicalTypeDefined()) {
			dbQuery.setParameter("technicalTypes", params.getTechnicalTypes());
		}
		if (params.isEducationalTypeDefined()) {
			dbQuery.setParameter("educationalTypeKeys", params.getEducationalTypeKeys());
		}
		if (params.getRuntimeTypes() != null && !params.getRuntimeTypes().isEmpty()) {
			List<String> runtimeTypes = params.getRuntimeTypes().stream()
					.map(RepositoryEntryRuntimeType::name)
					.toList();
			dbQuery.setParameter("runtimeTypes", runtimeTypes);
		}
		if (StringHelper.containsNonWhitespace(author)) { // fuzzy author search
			dbQuery.setParameter("author", author);
		}
		if (StringHelper.containsNonWhitespace(displayname)) {
			dbQuery.setParameter("displayname", displayname);
		}
		if (StringHelper.containsNonWhitespace(reference)) {
			dbQuery.setParameter("externalRef", reference);
		}
		if (StringHelper.containsNonWhitespace(desc)) {
			dbQuery.setParameter("desc", desc);
		}
		if(additionalParameters.isIdentity()) {
			dbQuery.setParameter("identityKey", identity.getKey());
		}
		if(additionalParameters.isNeedNow()) {
			dbQuery.setParameter("now", LocalDateTime.now());
		}
		if(additionalParameters.isNeedHalflife()) {
			long halflife = userCourseInformationsManager.getNewnessHalflifeInSeconds();
			dbQuery.setParameter("hnSeconds", Double.valueOf(halflife));
		}
		if(additionalParameters.isNeedScale()) {
			double scale = userCourseInformationsManager.getNewnessScale(new Date());
			dbQuery.setParameter("scale", Double.valueOf(scale));
		}
		
		if (params.isLicenseTypeDefined()) {
			dbQuery.setParameter("licenseTypeKeys", params.getLicenseTypeKeys());
		}
		if(params.isEntryOrganisationsDefined() && !params.isOwned() && !params.isShared()) {
			List<Long> organisationKeys = params.getEntryOrganisation().stream()
					.map(OrganisationRef::getKey).collect(Collectors.toList());
			dbQuery.setParameter("organisationKeys", organisationKeys);
		}
		boolean orgSharedReachable = params.isShared() || !params.isOwned();
		boolean sharedOrganisationKeysUsedInQuery = orgSharedReachable
				&& (params.isCanCopy() || params.isCanReference()) && isPublishedStatusAllowed(params);
		if (params.isSharedOrganisationsDefined() && sharedOrganisationKeysUsedInQuery) {
			List<Long> sharedOrganisationKeys = params.getSharedOrganisations().stream()
					.map(OrganisationRef::getKey).toList();
			dbQuery.setParameter("sharedOrganisationKeys", sharedOrganisationKeys);
		}
		if (params.getTaxonomyLevels() != null) {
			List<Long> taxonomyLevelKeys = params.getTaxonomyLevels().stream()
					.map(TaxonomyLevelRef::getKey).collect(Collectors.toList());
			dbQuery.setParameter("taxonomyLevelKeys", taxonomyLevelKeys);
		}
		if (params.getExcludeEntryKeys() != null && !params.getExcludeEntryKeys().isEmpty()) {
			dbQuery.setParameter("excludeEntryKeys", params.getExcludeEntryKeys());
		}
		
		if (!params.isOwned() && !params.isShared() && params.isAdditionalOrganisationsAccessDefined()) {
			List<Long> orgKeys = params.getAdditionalOrganisationsAccess().stream()
					.map(Organisation::getGroup)
					.map(Group::getKey)
					.toList();
			dbQuery.setParameter("additionalGroupKeys", orgKeys);
		}
		
		return dbQuery;
	}
	
	private void appendAccessSubSelect(QueryBuilder sb, SearchAuthorRepositoryEntryViewParams params,
			AdditionalParameters addParams) {
		
		sb.append(" (");

		if (params.isAdditionalOrganisationsAccessDefined()) {
			sb.append(" exists (select reToGroupOrg.entry.key from repoentrytogroup as reToGroupOrg");
			sb.append("  where reToGroupOrg.entry.key=v.key and reToGroupOrg.group.key in (:additionalGroupKeys)");
			sb.append("  and v.status ");
			sb.in(statusOrDefault(params, RepositoryEntryStatusEnum.preparationToClosed()));
			sb.append(") or ");
		}

		sb.append(" exists (select rel.entry.key from repoentrytogroup as rel, bgroupmember as membership")
		  .append("   where rel.group.key=membership.group.key and rel.entry.key=v.key and membership.identity.key=:identityKey");

		Roles roles = params.getRoles();
		if(roles == null) {
			sb.append(" and membership.role ").in( GroupRoles.owner)
					.append("   and v.status ");
			sb.in(statusOrDefault(params, RepositoryEntryStatusEnum.preparationToClosed()));
			sb.append(" )");

		} else {
			Enum<?>[] mRoles = collectManagementRoles(roles, params);
			// owner, principal, learning resource manager and administrator which can see all
			sb.append(" and ((membership.role ").in(mRoles)
			  .append("  and v.status ");
			sb.in(statusOrDefault(params, RepositoryEntryStatusEnum.preparationToClosed()));

			sb.append(")");

			if(isAuthorRoleConditionApplicable(params, roles)) {
				sb.append(" or (");
				appendAuthorRoleCondition(sb, params);
				sb.append(")");
			}
			sb.append(" ))");
		}

		if (isOrgSharedConditionApplicable(params)) {
			sb.append(" or (");
			appendOrgSharedCondition(sb, params);
			sb.append(")");
		}

		sb.append(")");
		addParams.needIdentity();
	}

	/**
	 * Appends a subselect predicate that restricts repository entries to those shared with the
	 * current identity through applicable author role membership or organizational sharing rules.
	 *
	 * The generated predicate is enclosed in parentheses. If neither the author role condition nor
	 * the organizational sharing condition is applicable, an always-false predicate is appended.
	 * When both conditions are applicable, they are combined with an OR expression.
	 *
	 * @param sb the query builder to append the generated subselect predicate to
	 * @param params the search parameters used to determine applicable roles, identity access,
	 *               and organizational sharing constraints
	 */
	private void appendAuthorSharedAccessSubSelect(QueryBuilder sb, SearchAuthorRepositoryEntryViewParams params) {
		Roles roles = params.getRoles();
		boolean authorRoleApplicable = isAuthorRoleConditionApplicable(params, roles);
		boolean orgSharedApplicable = isOrgSharedConditionApplicable(params);

		sb.append(" (");
		if(!authorRoleApplicable && !orgSharedApplicable) {
			sb.append("1=0");
		} else {
			if(authorRoleApplicable) {
				sb.append(" exists (select rel.entry.key from repoentrytogroup as rel, bgroupmember as membership")
				  .append("   where rel.group.key=membership.group.key and rel.entry.key=v.key and membership.identity.key=:identityKey and ");
				appendAuthorRoleCondition(sb, params);
				sb.append(")");
			}
			if(orgSharedApplicable) {
				if(authorRoleApplicable) {
					sb.append(" or ");
				}
				sb.append(" (");
				appendOrgSharedCondition(sb, params);
				sb.append(")");
			}
		}
		sb.append(")");
	}

	private boolean isAuthorRoleConditionApplicable(SearchAuthorRepositoryEntryViewParams params, Roles roles) {
		return roles != null && roles.isAuthor()
				&& (!params.hasStatus() || hasOnly(params, RepositoryEntryStatusEnum.reviewToClosed()))
				&& (params.isCanCopy() || params.isCanDownload() || params.isCanReference());
	}

	/**
	 * Appends "membership.role='author' and v.status in (...) and (canCopy/canReference/canDownload...)" -
	 * the inner condition of the author-role OR-arm, assumed to run inside an EXISTS over
	 * repoentrytogroup/bgroupmember (so "membership" is already in scope). Only call when
	 * {@link #isAuthorRoleConditionApplicable} is true.
	 */
	private void appendAuthorRoleCondition(QueryBuilder sb, SearchAuthorRepositoryEntryViewParams params) {
		sb.append(" membership.role ='").append(OrganisationRoles.author).append("'")
				.append("   and v.status ");
		sb.in(statusOrDefault(params, RepositoryEntryStatusEnum.reviewToClosed()));
		sb.append(" and (");
		if(params.isCanCopy()) {
			sb.append(" v.canCopy=true");
		}
		if(params.isCanReference()) {
			if(params.isCanCopy()) {
				sb.append(" or");
			}
			sb.append(" v.canReference=true");
		}
		if(params.isCanDownload()) {
			if(params.isCanCopy() || params.isCanReference()) {
				sb.append(" or");
			}
			sb.append(" v.canDownload=true");
		}
		sb.append(")");
	}

	private boolean isOrgSharedConditionApplicable(SearchAuthorRepositoryEntryViewParams params) {
		return params.isSharedOrganisationsDefined() && (params.isCanCopy() || params.isCanReference())
				&& isPublishedStatusAllowed(params);
	}

	/**
	 * Appends "exists(entry tagged to one of :sharedOrganisationKeys) and v.status in (...) and
	 * (canCopy/canReference...)". Only call when {@link #isOrgSharedConditionApplicable} is true.
	 */
	private void appendOrgSharedCondition(QueryBuilder sb, SearchAuthorRepositoryEntryViewParams params) {
		sb.append("exists (select reToOrg.key from repoentrytoorganisation as reToOrg")
		  .append("  where reToOrg.entry.key=v.key and reToOrg.organisation.key in (:sharedOrganisationKeys))")
		  .append(" and v.status ")
		  .in(sharedOrganisationStatus(params));
		sb.append(" and (");
		if (params.isCanCopy()) {
			sb.append(" v.canCopy=true");
		}
		if (params.isCanReference()) {
			if (params.isCanCopy()) {
				sb.append(" or");
			}
			sb.append(" v.canReference=true");
		}
		sb.append(")");
	}

	/**
	 * Whether the status filter in {@code params} still leaves room for a result from the
	 * org-shared branch, i.e. it overlaps with whatever {@link #sharedOrganisationStatus(SearchAuthorRepositoryEntryViewParams)}
	 * would use for this same {@code params} (review/coachpublished/published when
	 * {@link SearchAuthorRepositoryEntryViewParams#isRestrictStatusToReviewToPublished()}, otherwise
	 * published only). Checking only for "published" here, regardless of that flag, would wrongly
	 * exclude the whole branch whenever the caller filters for "Review" or "Access for coach" alone.
	 */
	private boolean isPublishedStatusAllowed(SearchAuthorRepositoryEntryViewParams params) {
		if (!params.hasStatus()) {
			return true;
		}
		RepositoryEntryStatusEnum[] allowedStatus = params.isRestrictStatusToReviewToPublished()
				? RepositoryEntryStatusEnum.reviewToPublished()
				: new RepositoryEntryStatusEnum[] { RepositoryEntryStatusEnum.published };
		return Arrays.stream(params.getStatus()).anyMatch(status -> RepositoryEntryStatusEnum.isInArray(status, allowedStatus));
	}

	/**
	 * Status range for the org-shared (canCopy/canReference) branch of {@link #appendAccessSubSelect}.
	 * Mirrors the range {@link #appendOwnerAccessSubSelect} grants its own org-shared branch for "Shared
	 * with me", so that a resource shared to the identity's organisation in review/coachpublished status
	 * is visible under "All" whenever the caller already restricts shared visibility to review-to-published
	 * (otherwise kept at the long-standing published-only default).
	 */
	private RepositoryEntryStatusEnum[] sharedOrganisationStatus(SearchAuthorRepositoryEntryViewParams params) {
		if (params.isRestrictStatusToReviewToPublished()) {
			return reviewToPublishedOnly(nonDecommissionedStatus(
					params.hasStatus() ? params.getStatus() : RepositoryEntryStatusEnum.reviewToClosed()));
		}
		return new RepositoryEntryStatusEnum[] { RepositoryEntryStatusEnum.published };
	}

	private Enum<?>[] collectManagementRoles(Roles roles, SearchAuthorRepositoryEntryViewParams params) {
		List<Enum<?>> list = new ArrayList<>(6);
		if(roles.isAdministrator()) {
			list.add(OrganisationRoles.administrator);
		}
		if(roles.isPrincipal()) {
			list.add(OrganisationRoles.principal);
		}
		if(roles.isLearnResourceManager()) {
			list.add(OrganisationRoles.learnresourcemanager);
		}
		list.add(GroupRoles.owner);
		
		if (params.getAdditionalManagerRoles() != null && !params.getAdditionalManagerRoles().isEmpty()) {
			list.addAll(params.getAdditionalManagerRoles());
		}
		return list.toArray(new Enum<?>[list.size()]);
	}
	
	private void appendOwnerAccessSubSelect(QueryBuilder sb, SearchAuthorRepositoryEntryViewParams params,
			AdditionalParameters addParams) {
		boolean withOrClause = params.isOwned() && params.isShared();
		if (withOrClause) {
			sb.append(" ((");
		}

		if (params.isOwned()) {
			
			sb.append(" exists (select rel.entry.key from repoentrytogroup as rel, bgroupmember as membership")
			  .append(" where rel.group.key=membership.group.key and rel.entry.key=v.key and membership.identity.key=:identityKey")
			  .append(" and membership.role='").append(GroupRoles.owner.name()).append("')")
			  .append(" and v.status");
			
			RepositoryEntryStatusEnum[] ownedStatus = params.getStatus() != null
					? params.getStatus() : RepositoryEntryStatusEnum.preparationToClosed();
			if (params.isExcludeDecommissionedStatus()) {
				ownedStatus = nonDecommissionedStatus(ownedStatus);
			}
			sb.in(ownedStatus);
		}
		
		if (withOrClause) {
			sb.append(" ) or (");
		}

		if (params.isShared()) {
			sb.append(" not exists (select rel.entry.key from repoentrytogroup as rel, bgroupmember as membership")
			  .append(" where rel.group.key=membership.group.key and rel.entry.key=v.key and membership.identity.key=:identityKey")
			  .append(" and membership.role='").append(GroupRoles.owner.name()).append("')")
			  .append(" and ");
			appendAuthorSharedAccessSubSelect(sb, params);
		}
		
		if (withOrClause) {
			sb.append(" ))");
		}
		
		addParams.needIdentity();
	}

	/**
	 * Filters the given array of status values to exclude any statuses that are considered decommissioned.
	 *
	 * @param status an array of repository entry status enums to filter.
	 * @return a filtered array containing only non-decommissioned repository entry statuses.
	 */
	private RepositoryEntryStatusEnum[] nonDecommissionedStatus(RepositoryEntryStatusEnum[] status) {
		return nonDecommissionedStatus(status, RepositoryEntryStatusEnum.reviewToPublished());
	}

	/**
	 * Filters the given arrays of status values to exclude any that are marked as decommissioned.
	 * If the filtered result from the first array is empty, it falls back to the filtered result 
	 * of the second array. If both arrays result in no non-decommissioned statuses, a default 
	 * set of status values is returned.
	 *
	 * @param status the primary array of RepositoryEntryStatusEnum to filter.
	 * @param fallback the fallback array of RepositoryEntryStatusEnum to filter if the primary array 
	 *                 results in no non-decommissioned statuses.
	 * @return an array of non-decommissioned RepositoryEntryStatusEnum values. If neither the primary
	 *         nor fallback arrays contain non-decommissioned statuses, a default array of 
	 *         RepositoryEntryStatusEnum values is returned.
	 */
	private RepositoryEntryStatusEnum[] nonDecommissionedStatus(RepositoryEntryStatusEnum[] status, RepositoryEntryStatusEnum[] fallback) {
		RepositoryEntryStatusEnum[] filtered = Arrays.stream(status)
				.filter(s -> !s.decommissioned())
				.toArray(RepositoryEntryStatusEnum[]::new);
		if (filtered.length > 0) {
			return filtered;
		}
		RepositoryEntryStatusEnum[] filteredFallback = Arrays.stream(fallback)
				.filter(s -> !s.decommissioned())
				.toArray(RepositoryEntryStatusEnum[]::new);
		return filteredFallback.length > 0 ? filteredFallback : RepositoryEntryStatusEnum.reviewToPublished();
	}

	/**
	 * Restricts the given status values to those also present in
	 * {@link RepositoryEntryStatusEnum#reviewToPublished()} (review, coachpublished,
	 * published). 
	 *
	 * @param status the status array to restrict (an explicit selection, or an already-resolved default)
	 * @return a non-empty array containing only statuses from reviewToPublished()
	 */
	private RepositoryEntryStatusEnum[] reviewToPublishedOnly(RepositoryEntryStatusEnum[] status) {
		RepositoryEntryStatusEnum[] filtered = Arrays.stream(status)
				.filter(s -> RepositoryEntryStatusEnum.isInArray(s, RepositoryEntryStatusEnum.reviewToPublished()))
				.toArray(RepositoryEntryStatusEnum[]::new);
		return filtered.length > 0 ? filtered : RepositoryEntryStatusEnum.reviewToPublished();
	}

	/**
	 * Determines the status based on the provided parameters or returns a default status.
	 * If decommissioned statuses are to be excluded, filters the statuses accordingly.
	 *
	 * @param params the search parameters containing status information and exclusion rules
	 * @param defaultStatus the default statuses to return if the parameters contain no specific statuses
	 * @return an array of statuses determined by the parameters or the default statuses 
	 */
	private RepositoryEntryStatusEnum[] statusOrDefault(SearchAuthorRepositoryEntryViewParams params, RepositoryEntryStatusEnum[] defaultStatus) {
		RepositoryEntryStatusEnum[] status = params.hasStatus() ? params.getStatus() : defaultStatus;
		return params.isExcludeDecommissionedStatus() ? nonDecommissionedStatus(status, defaultStatus) : status;
	}

	private boolean hasOnly(SearchAuthorRepositoryEntryViewParams params, RepositoryEntryStatusEnum[] allowed) {
		if(!params.hasStatus()) return false;
		
		RepositoryEntryStatusEnum[] status = params.getStatus();
		for(int i=status.length; i-->0; ) {
			if(!RepositoryEntryStatusEnum.isInArray(status[i], allowed)) {
				return false;
			}
		}
		return true;
	}
	
	private void appendOrderByInSelect(SearchAuthorRepositoryEntryViewParams params, QueryBuilder sb, AdditionalParameters addParams) {
		OrderBy orderBy = params.getOrderBy();
		if(orderBy != null) {
			switch(orderBy) {
			case activity:
				addParams.needIdentity();
				sb.append(" , (select infos3.activity from usercourseinfos as infos3")
				  .append("   where infos3.resource.key=res.key and infos3.identity.key=:identityKey")
				  .append(" ) as activity");
				break;
			case newest:
				addParams.needIdentity();
				sb.append(" ,(select min(membership.creationDate) from repoentrytogroup rel ")
				  .append("   inner join rel.group g")
				  .append("   inner join g.members membership")
				  .append("   where rel.entry.key=v.key and membership.identity.key=:identityKey and membership.role").in(GroupRoles.owner, GroupRoles.coach, GroupRoles.participant)
				  .append(" ) as memberSince");
				break;
			case relevance:
				addParams.needIdentity();
				addParams.needHalflife();
				addParams.needScale();
				addParams.needNow();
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
				default: break;
			}
		}
	}
	
	private void appendAuthorViewOrderBy(SearchAuthorRepositoryEntryViewParams params, QueryBuilder sb) {
		OrderBy orderBy = params.getOrderBy();
		boolean asc = params.isOrderByAsc();
		
		if(orderBy != null) {
			switch(orderBy) {
				case key:
					sb.append(" order by v.key");
					appendAsc(sb, asc);
					break;
				case favorit:
					if(asc) {
						sb.append(" order by marks asc, lower(v.displayname) asc");
					} else {
						sb.append(" order by marks desc, lower(v.displayname) desc");
					}
					break;
				case type:
					sb.append(" order by case");
					List<OrderedRepositoryHandler> handlers = repositoryHandlerFactory.getOrderRepositoryHandlers();
					for (int j = 0; j < handlers.size(); j++) {
						OrderedRepositoryHandler handler = handlers.get(j);
						sb.append(" when res.resName = '").append(handler.getHandler().getSupportedType()).append("' then ").append(j);
					}
					sb.append(" end");
					appendAsc(sb, asc).append(" nulls last, lower(v.displayname) asc");
					break;
				case technicalType:
					sb.append(" order by lower(v.technicalType)");
					appendAsc(sb, asc).append(" nulls last");
					break;
				case displayname:
					sb.append(" order by lower(v.displayname)");
					appendAsc(sb, asc).append(" nulls last");
					break;
				case authors:
					sb.append(" order by case when v.authors = '' then null else lower(v.authors) end ");
					appendAsc(sb, asc).append(" nulls last, lower(v.displayname) asc");
					break;
				case author:
					sb.append(" order by case when v.initialAuthor = '' then null else lower(v.initialAuthor) end ");
					appendAsc(sb, asc).append(" nulls last, lower(v.displayname) asc");
					break;
				case location:
					sb.append(" order by case when v.location = '' then null else lower(v.location) end ");
					appendAsc(sb, asc).append(" nulls last, lower(v.displayname) asc");
					break;
				case guests:
					sb.append(" order by v.guests");
					appendAsc(sb, asc).append(", lower(v.displayname) asc");	
					break;
				case oer:
					sb.append(" order by v.canIndexMetadata");
					appendAsc(sb, asc).append(", lower(v.displayname) asc");
					break;
				case access:
					sb.append(" order by case");
					for (RepositoryEntryStatusEnum status : RepositoryEntryStatusEnum.values()) {
						sb.append(" when v.status = '").append(status.name()).append("' then ").append(status.ordinal());
					}
					sb.append(" end");
					appendAsc(sb, asc).append(" nulls last, lower(v.displayname) asc");
					break;
				case ac:
					if(asc) {
						sb.append(" order by offers asc, lower(v.displayname) asc");
					} else {
						sb.append(" order by offers desc, lower(v.displayname) desc");
					}
					break;
				case runtimeType:
					sb.append(" order by case");
					for (int i = 0; i < RepositoryEntryRuntimeType.ORDERED.length; i++) {
						RepositoryEntryRuntimeType runtimeType = RepositoryEntryRuntimeType.ORDERED[i];
						sb.append(" when v.runtimeTypeString = '").append(runtimeType.name()).append("' then ").append(i);
					}
					sb.append(" end");
					appendAsc(sb, asc).append(" nulls last, lower(v.displayname) asc");
					break;
				case references: {
					sb.append(" order by");
					sb.append(" nullif((COALESCE(refs.num ,0)");
					if(curriculumModule.isEnabled()) {
						sb.append(" + COALESCE(curriculumElements.num,0)");
					}
					if(params.includeResourceType("BinderTemplate")) {
						sb.append(" + COALESCE(binders.num,0)");
					}
					sb.append("), 0)");
					appendAsc(sb, asc).append(" nulls last, lower(v.displayname) asc");
					break;
				}
				case creationDate:
					sb.append(" order by v.creationDate ");
					appendAsc(sb, asc).append(", lower(v.displayname) asc");
					break;
				case lastUsage:
					sb.append(" order by v.statistics.lastUsage ");
					appendAsc(sb, asc).append(" nulls last, lower(v.displayname) asc");
					break;
				case externalId:
					sb.append(" order by case when v.externalId = '' then null else lower(v.externalId) end ");
					appendAsc(sb, asc).append(" nulls last, lower(v.displayname) asc");
					break;
				case externalRef:
					sb.append(" order by case when v.externalRef = '' then null else lower(v.externalRef) end ");
					appendAsc(sb, asc).append(" nulls last, lower(v.displayname) asc");
					break;
				case lifecycleLabel:
					sb.append(" order by case when lifecycle.privateCycle = false and lifecycle.label <> '' then lifecycle.label end ");
					appendAsc(sb, asc).append(" nulls last");
					sb.append(", case when lifecycle.privateCycle = false and lifecycle.softKey <> '' then lifecycle.softKey end ");
					appendAsc(sb, asc).append(" nulls last, lower(v.displayname) asc");
					break;
				case lifecycleSoftkey:
					sb.append(" order by case when lifecycle.privateCycle = false then lifecycle.validFrom end ");
					appendAsc(sb, asc).append(" nulls last");
					sb.append(", case when lifecycle.privateCycle = false then lifecycle.validTo end ");
					appendAsc(sb, asc).append(" nulls last, lower(v.displayname) asc");
					break;
				case lifecycleStart:
					sb.append(" order by lifecycle.validFrom ");
					appendAsc(sb, asc).append(" nulls last, lower(v.displayname) asc");
					break;
				case lifecycleEnd:
					sb.append(" order by lifecycle.validTo ");
					appendAsc(sb, asc).append(" nulls last, lower(v.displayname) asc");
					break;
				case deletionDate:
					sb.append(" order by v.deletionDate ");
					appendAsc(sb, asc).append(" nulls last, lower(v.displayname) asc");
					break;
				case deletedBy:
					if(params.hasStatus(RepositoryEntryStatusEnum.trash)) {
						sb.append(" order by deletedByUser.lastName ");
						appendAsc(sb, asc).append(" nulls last, deletedByUser.firstName ");
						appendAsc(sb, asc).append(" nulls last, lower(v.displayname) asc");
					}
					break;
				case lectureEnabled:
					sb.append(" order by");
					if(asc) {
						sb.append(" lectureConfig.lectureEnabled").appendAsc(asc).append(" nulls first");
					} else {
						sb.append(" lectureConfig.lectureEnabled").appendAsc(asc).append(" nulls last");
					}
					sb.append(", lower(v.displayname) asc");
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
		
		private boolean now;
		private boolean scale;
		private boolean halflife;
		private boolean identity;
		
		public AdditionalParameters() {
			//
		}
		
		public void needIdentity() {
			identity = true;
		}
		
		public boolean isIdentity() {
			return identity;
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
	}
}
