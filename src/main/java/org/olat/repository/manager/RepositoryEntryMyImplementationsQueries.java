/**
 * <a href="https://www.openolat.org">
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
package org.olat.repository.manager;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import jakarta.persistence.TypedQuery;

import org.olat.basesecurity.IdentityRef;
import org.olat.core.commons.persistence.DB;
import org.olat.core.commons.services.mark.MarkManager;
import org.olat.modules.curriculum.Curriculum;
import org.olat.modules.curriculum.CurriculumElement;
import org.olat.modules.curriculum.CurriculumElementStatus;
import org.olat.modules.curriculum.CurriculumRoles;
import org.olat.modules.curriculum.manager.CurriculumElementDAO;
import org.olat.modules.curriculum.model.CurriculumElementRefImpl;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 
 * Initial date: 13 mars 2025<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 *
 */
@Service
public class RepositoryEntryMyImplementationsQueries {
	
	public static final List<CurriculumElementStatus> STATUS_WITH_PREPARATION = List.of(
			CurriculumElementStatus.preparation, CurriculumElementStatus.provisional, CurriculumElementStatus.confirmed,
			CurriculumElementStatus.active, CurriculumElementStatus.cancelled, CurriculumElementStatus.finished);
	public static final List<CurriculumElementStatus> STATUS_WITHOUT_PREPARATION = List.of(
			CurriculumElementStatus.provisional, CurriculumElementStatus.confirmed, CurriculumElementStatus.active,
			CurriculumElementStatus.cancelled, CurriculumElementStatus.finished);
	
	@Autowired
	private DB dbInstance;
	@Autowired
	private MarkManager markManager;
	@Autowired
	private CurriculumElementDAO curriculumElementDao;
	
	public boolean hasImplementations(IdentityRef identity, List<CurriculumRoles> roles,
			List<CurriculumElementStatus> status, boolean includeSingleCourseImplementations) {
		List<CurriculumElement> elements = loadImplementations(identity, 0, 1, roles, status, includeSingleCourseImplementations);
		if (elements != null && !elements.isEmpty()) {
			return true;
		}
		List<CurriculumElement> subMemberImplementations = loadSubMemberImplementations(identity, 0, 1, roles, status, includeSingleCourseImplementations);
		if (subMemberImplementations != null && !subMemberImplementations.isEmpty()) {
			return true;
		}
		return false;
	}

	public List<CurriculumElement> searchImplementations(IdentityRef identity, boolean bookmarksOnly,
			List<CurriculumRoles> roles, List<CurriculumElementStatus> status, boolean includeSingleCourseImplementations) {
		List<CurriculumElement> elements = loadImplementations(identity, 0, -1, roles, status, includeSingleCourseImplementations);
		List<CurriculumElement> subMemberImplementations = loadSubMemberImplementations(identity, 0, -1, roles, status, includeSingleCourseImplementations);
		elements.addAll(subMemberImplementations);

		List<CurriculumElement> implementations;
		if(elements.isEmpty()) {
			implementations = List.of();
		} else {
			Set<Long> implementationsKeys = new HashSet<>();
			Set<Long> marksResourceIds = null;		
			if(bookmarksOnly) {
				marksResourceIds = markManager.getMarkResourceIds(identity, "CurriculumElement", List.of());
			}
			
			for(CurriculumElement element:elements) {
				List<Long> segments = element.getMaterializedPathKeysList();
				if(!segments.isEmpty()) {
					Long implementationKey = segments.get(0);
					if(marksResourceIds == null || marksResourceIds.contains(implementationKey)) {
						implementationsKeys.add(implementationKey);
					}
				}
			}
		
			List<CurriculumElementRefImpl> implementationsRefs = implementationsKeys.stream()
					.map(CurriculumElementRefImpl::new)
					.toList();
			implementations = curriculumElementDao.loadByKeys(implementationsRefs);
		}
		return implementations;
	}
	
	private List<CurriculumElement> loadImplementations(IdentityRef identity, int firstResult, int maxResults,
			List<CurriculumRoles> roles, List<CurriculumElementStatus> status, boolean includeSingleCourseImplementations) {
		String query = """
			select el from curriculumelement el
			 inner join fetch el.type curElementType
			 inner join el.group as baseGroup
			 inner join baseGroup.members as membership
			 where el.status in :status
			   and membership.identity.key=:identityKey
			   and membership.role in :roles
			   and el.parent.key is null
			   and (:includeSingleCourseImplementations=true
			        or curElementType.maxRepositoryEntryRelations=-1
			        or curElementType.singleElement=false
			       )
			""";
		
		TypedQuery<CurriculumElement> elements = dbInstance.getCurrentEntityManager().createQuery(query, CurriculumElement.class)
				.setParameter("identityKey", identity.getKey())
				.setParameter("roles", roles.stream().map(CurriculumRoles::name).toList())
				.setParameter("status", status.stream().map(CurriculumElementStatus::name).toList())
				.setParameter("includeSingleCourseImplementations", includeSingleCourseImplementations);
		if(maxResults > 0) {
			elements = elements
					.setFirstResult(firstResult)
					.setMaxResults(maxResults);
		}
		return elements.getResultList();
	}
	
	private List<CurriculumElement> loadSubMemberImplementations(IdentityRef identity, int firstResult, int maxResults,
			List<CurriculumRoles> roles, List<CurriculumElementStatus> status, boolean includeSingleCourseImplementations) {
		String query = """
			select implementation from curriculumelement el
			 inner join el.group as baseGroup
			 inner join baseGroup.members as membership
			 inner join el.implementation as implementation
			 inner join fetch implementation.type implementationElementType
			 inner join implementation.group as implementationGroup
			 where implementation.status in :status
			   and membership.identity.key=:identityKey
			   and membership.role in :roles
			   and el.parent.key is not null
			   and (:includeSingleCourseImplementations=true
			        or implementationElementType.maxRepositoryEntryRelations=-1
			        or implementationElementType.singleElement=false
			       )
			   and not exists (select membership.key from bgroupmember as implementationMembership
		                        where implementationGroup.key=implementationMembership.group.key and implementationMembership.identity.key=:identityKey
		                          and implementationMembership.role in :roles)
			""";
		
		TypedQuery<CurriculumElement> elements = dbInstance.getCurrentEntityManager().createQuery(query, CurriculumElement.class)
				.setParameter("identityKey", identity.getKey())
				.setParameter("roles", roles.stream().map(CurriculumRoles::name).toList())
				.setParameter("status", status.stream().map(CurriculumElementStatus::name).toList())
				.setParameter("includeSingleCourseImplementations", includeSingleCourseImplementations);
		if(maxResults > 0) {
			elements = elements
					.setFirstResult(firstResult)
					.setMaxResults(maxResults);
		}
		return elements.getResultList();
	}
	
	public List<Curriculum> getCurriculums(IdentityRef identity, List<CurriculumRoles> roles, List<CurriculumElementStatus> status) {
		String query = """
			select distinct cur from curriculumelement el
			left join el.type curElementType
			left join el.curriculum cur
			where el.status in (:status)
			and (
			  el.parent.key is not null
			 or
			  curElementType.maxRepositoryEntryRelations=-1
			 or
			  curElementType.singleElement=false
			) and (
			  exists (select membership.key from bgroupmember as membership
			  where el.group.key=membership.group.key and membership.identity.key=:identityKey
			  and membership.role in (:roles)
			 )
			)""";

	
		return dbInstance.getCurrentEntityManager().createQuery(query, Curriculum.class)
				.setParameter("identityKey", identity.getKey())
				.setParameter("roles", roles.stream().map(CurriculumRoles::name).toList())
				.setParameter("status", status.stream().map(CurriculumElementStatus::name).toList())
				.getResultList();
	}
	
}
