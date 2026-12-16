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
package org.olat.modules.project.manager;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import jakarta.persistence.TypedQuery;

import org.olat.core.commons.persistence.DB;
import org.olat.core.commons.persistence.PersistenceHelper;
import org.olat.core.commons.persistence.QueryBuilder;
import org.olat.core.commons.services.relevance.PersonalRelevanceService;
import org.olat.core.id.Identity;
import org.olat.core.util.StringHelper;
import org.olat.modules.project.ProjProject;
import org.olat.modules.project.ProjectRole;
import org.olat.modules.project.ProjectStatus;
import org.olat.modules.project.model.ProjProjectInfos;
import org.olat.modules.project.model.ProjProjectQueryParams;
import org.olat.modules.project.model.ProjProjectQueryParams.OrderBy;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 
 * Initial date: 16 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
@Component
public class ProjProjectQueries {
	
	@Autowired
	private DB dbInstance;
	@Autowired
	private PersonalRelevanceService personalRelevanceService;
	
	public int countProjects(ProjProjectQueryParams params) {
		QueryBuilder sb = new QueryBuilder();
		sb.append("select count(project.key)");
		sb.append("  from projproject project");
		appendWhere(sb, params);
		
		TypedQuery<Number> query = dbInstance.getCurrentEntityManager()
				.createQuery(sb.toString(), Number.class);
		addWhereParameters(query, params);
		return query.getSingleResult().intValue();
	}
	
	public List<ProjProjectInfos> searchProjects(ProjProjectQueryParams params, int firstResult, int maxResults) {
		OrderBy orderBy = getOrderBy(params);
		boolean relevance = orderBy == OrderBy.activity || orderBy == OrderBy.newest || orderBy == OrderBy.relevance;
		
		QueryBuilder sb = new QueryBuilder(2048);
		sb.append("select project");
		if (relevance) {
			sb.append(", info.activity, info.visit, ").append(memberSinceSubselect()).append(" as memberSince");
		}
		appendOrderValue(sb, params, orderBy);
		sb.append("  from projproject project");
		sb.append("       inner join fetch project.creator creator");
		if (relevance) {
			sb.append("       left join projprojectuserinfo info");
			sb.append("         on (info.project.key = project.key and info.identity.key = :relIdentityKey)");
		}
		appendWhere(sb, params);
		appendOrderBy(sb, params, orderBy);
		
		TypedQuery<Object[]> query = dbInstance.getCurrentEntityManager()
				.createQuery(sb.toString(), Object[].class)
				.setFirstResult(firstResult);
		if (maxResults > 0) {
			query.setMaxResults(maxResults);
		}
		addWhereParameters(query, params);
		if (relevance) {
			query.setParameter("relIdentityKey", params.getRelevanceIdentity().getKey());
		}
		if (orderBy == OrderBy.relevance) {
			Date now = params.getNow() != null? params.getNow(): new Date();
			personalRelevanceService.setRelevanceParameters(query, now);
		} else if (orderBy == OrderBy.status) {
			List<ProjectStatus> statusOrder = getStatusOrder(params);
			for (int i = 0; i < statusOrder.size(); i++) {
				query.setParameter("statusOrder" + i, statusOrder.get(i));
			}
		} else if (orderBy == OrderBy.createFromTemplate) {
			query.setParameter("deletedStatus", ProjectStatus.deleted);
		}
		
		List<Object[]> rawObjects = query.getResultList();
		List<ProjProjectInfos> infos = new ArrayList<>(rawObjects.size());
		for (Object[] rawObject : rawObjects) {
			ProjProject project = (ProjProject)rawObject[0];
			if (relevance) {
				double activity = rawObject[1] instanceof Number number? number.doubleValue(): 0.0d;
				int visit = rawObject[2] instanceof Number number? number.intValue(): 0;
				infos.add(new ProjProjectInfos(project, activity, visit, (Date)rawObject[3]));
			} else {
				infos.add(new ProjProjectInfos(project, 0.0d, 0, null));
			}
		}
		return infos;
	}
	
	private OrderBy getOrderBy(ProjProjectQueryParams params) {
		OrderBy orderBy = params.getOrderBy();
		if (orderBy == null) {
			return OrderBy.title;
		}
		if (params.getRelevanceIdentity() == null
				&& (orderBy == OrderBy.activity || orderBy == OrderBy.newest || orderBy == OrderBy.relevance)) {
			return OrderBy.title;
		}
		return orderBy;
	}
	
	private String memberSinceSubselect() {
		return new QueryBuilder()
				.append("(select min(msMember.creationDate) from bgroupmember msMember")
				.append(" where msMember.group.key = project.baseGroup.key")
				.append(" and msMember.identity.key = :relIdentityKey")
				.append(" and msMember.role").in(ProjectRole.PROJECT_ROLES.toArray(new ProjectRole[0]))
				.append(")")
				.toString();
	}
	
	private void appendOrderValue(QueryBuilder sb, ProjProjectQueryParams params, OrderBy orderBy) {
		switch (orderBy) {
			case relevance:
				sb.append(", ");
				personalRelevanceService.appendRelevance(sb, "info.activity", "info.visit", memberSinceSubselect());
				sb.append(" as relevance");
				break;
			case lastActivityDate:
				sb.append(", (select max(lastAct.creationDate) from projactivity lastAct where lastAct.project.key = project.key) as lastActivityDate");
				break;
			case status:
				sb.append(", ");
				appendStatusOrder(sb, getStatusOrder(params));
				sb.append(" as statusOrder");
				break;
			default:
				break;
		}
	}
	
	private List<ProjectStatus> getStatusOrder(ProjProjectQueryParams params) {
		return params.getStatusOrder() != null && !params.getStatusOrder().isEmpty()
				? params.getStatusOrder()
				: List.of(ProjectStatus.values());
	}
	
	private void appendStatusOrder(QueryBuilder sb, List<ProjectStatus> statusOrder) {
		sb.append("(case project.status");
		for (int i = 0; i < statusOrder.size(); i++) {
			sb.append(" when :statusOrder").append(i).append(" then ").append(i);
		}
		sb.append(" else ").append(statusOrder.size()).append(" end)");
	}
	
	private void appendWhere(QueryBuilder sb, ProjProjectQueryParams params) {
		ProjProjectDAO.appendIdentitySubSelect(sb, params.getIdentity(), params.getProjectOrganisations(), params.getTemplateOrganisations());
		ProjProjectDAO.appendQuery(sb, params);
		if (Boolean.TRUE.equals(params.getOrphan())) {
			sb.and().append("(select count(distinct orphanMember.identity.key) from bgroupmember orphanMember");
			sb.append(" where orphanMember.group.key = project.baseGroup.key");
			sb.append(" and orphanMember.role").in(ProjectRole.PROJECT_ROLES.toArray(new ProjectRole[0]));
			sb.append(") <= 1");
		}
		if (StringHelper.containsNonWhitespace(params.getMemberSearchString())) {
			String dbVendor = dbInstance.getDbVendor();
			sb.and().append("exists (select filterMember.key from bgroupmember filterMember");
			sb.append(" inner join filterMember.identity filterIdent");
			sb.append(" inner join filterIdent.user filterUser");
			sb.append(" where filterMember.group.key = project.baseGroup.key");
			sb.append(" and filterMember.role").in(ProjectRole.PROJECT_ROLES.toArray(new ProjectRole[0]));
			sb.append(" and filterIdent.status < :memberStatusLimit");
			sb.append(" and (");
			PersistenceHelper.appendFuzzyLike(sb, "filterUser.firstName", "memberSearch", dbVendor);
			sb.append(" or ");
			PersistenceHelper.appendFuzzyLike(sb, "filterUser.lastName", "memberSearch", dbVendor);
			sb.append(" or ");
			PersistenceHelper.appendFuzzyLike(sb, "filterUser.nickName", "memberSearch", dbVendor);
			sb.append(" or ");
			PersistenceHelper.appendFuzzyLike(sb, "filterUser.email", "memberSearch", dbVendor);
			sb.append(" or ");
			PersistenceHelper.appendFuzzyLike(sb, "filterIdent.name", "memberSearch", dbVendor);
			sb.append("))");
		}
		if (params.getOwnedBy() != null) {
			sb.and().append("exists (");
			appendOwnerSubselect(sb, "ownedByKey");
			sb.append(")");
		}
		if (params.getNotOwnedBy() != null) {
			sb.and().append("not exists (");
			appendOwnerSubselect(sb, "notOwnedByKey");
			sb.append(")");
		}
		if (params.getNoActivitySince() != null) {
			sb.and().append("not exists (select recentAct.key from projactivity recentAct");
			sb.append(" where recentAct.project.key = project.key and recentAct.creationDate > :noActivitySince)");
		}
	}
	
	private void appendOwnerSubselect(QueryBuilder sb, String parameterName) {
		sb.append("select ownerMember.key from bgroupmember ownerMember");
		sb.append(" where ownerMember.group.key = project.baseGroup.key");
		sb.append(" and ownerMember.identity.key = :").append(parameterName);
		sb.append(" and ownerMember.role").in(ProjectRole.owner);
	}
	
	private void addWhereParameters(TypedQuery<?> query, ProjProjectQueryParams params) {
		ProjProjectDAO.addParameters(query, params);
		if (StringHelper.containsNonWhitespace(params.getMemberSearchString())) {
			String memberSearch = PersistenceHelper.makeFuzzyQueryString(params.getMemberSearchString());
			query.setParameter("memberSearch", memberSearch.toLowerCase());
			query.setParameter("memberStatusLimit", Identity.STATUS_VISIBLE_LIMIT);
		}
		if (params.getOwnedBy() != null) {
			query.setParameter("ownedByKey", params.getOwnedBy().getKey());
		}
		if (params.getNotOwnedBy() != null) {
			query.setParameter("notOwnedByKey", params.getNotOwnedBy().getKey());
		}
		if (params.getNoActivitySince() != null) {
			query.setParameter("noActivitySince", params.getNoActivitySince());
		}
	}
	
	private void appendOrderBy(QueryBuilder sb, ProjProjectQueryParams params, OrderBy orderBy) {
		String direction = params.isAsc()? " asc": " desc";
		switch (orderBy) {
			case activity:
				sb.append(" order by info.activity").append(direction).append(" nulls last");
				break;
			case newest:
				sb.append(" order by memberSince").append(direction).append(" nulls last");
				break;
			case relevance:
				sb.append(" order by relevance").append(direction).append(" nulls last");
				break;
			case externalRef:
				sb.append(" order by lower(project.externalRef)").append(direction).append(" nulls last");
				break;
			case status:
				sb.append(" order by statusOrder").append(direction);
				break;
			case lastActivityDate:
				sb.append(" order by lastActivityDate").append(direction).append(" nulls last");
				break;
			case type:
				sb.append(" order by (case when project.templatePrivate = true or project.templatePublic = true then 1 else 0 end)").append(direction);
				break;
			case createFromTemplate:
				sb.append(" order by (case when (project.templatePrivate = true or project.templatePublic = true)");
				sb.append(" and project.status <> :deletedStatus then 1 else 0 end)").append(direction);
				break;
			case deletedDate:
				sb.append(" order by project.deletedDate").append(direction).append(" nulls last");
				break;
			case id:
				sb.append(" order by project.key").append(direction);
				return;
			case title:
			default:
				sb.append(" order by lower(project.title)").append(direction).append(" nulls last, project.key asc");
				return;
		}
		sb.append(", lower(project.title) asc nulls last, project.key asc");
	}
	
}
