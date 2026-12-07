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
package org.olat.modules.curriculum.reports.manager;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.FlushModeType;

import org.apache.logging.log4j.Logger;
import org.olat.basesecurity.Authentication;
import org.olat.basesecurity.BaseSecurity;
import org.olat.basesecurity.Group;
import org.olat.basesecurity.GroupMembership;
import org.olat.basesecurity.IdentityRef;
import org.olat.basesecurity.LoginRestrictionProvider;
import org.olat.basesecurity.manager.GroupDAO;
import org.olat.core.commons.persistence.DB;
import org.olat.core.commons.services.export.ExportManager;
import org.olat.core.commons.services.export.ExportMetadata;
import org.olat.core.id.Identity;
import org.olat.core.id.OLATResourceable;
import org.olat.core.id.Roles;
import org.olat.core.logging.Tracing;
import org.olat.core.util.coordinate.CoordinatorManager;
import org.olat.core.util.resource.OresHelper;
import org.olat.core.util.session.UserSessionManager;
import org.olat.modules.coach.reports.ReportRestAccessProvider;
import org.olat.modules.curriculum.CurriculumModule;
import org.olat.modules.curriculum.CurriculumRestRoles;
import org.olat.modules.curriculum.reports.ReportRestPermissionService;
import org.olat.restapi.RestModule;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * The list "Reports via REST" is a group, its key is saved in the
 * {@link CurriculumModule} (same pattern as the commissioners of the
 * immunity proof module). The service is also the access provider of the
 * reports REST API and restricts the login of the members to the API keys.
 *
 * Initial date: 4 Dec 2026<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 */
@Service
public class ReportRestPermissionServiceImpl implements ReportRestPermissionService, ReportRestAccessProvider, LoginRestrictionProvider {

	private static final Logger log = Tracing.createLoggerFor(ReportRestPermissionServiceImpl.class);

	private static final String GROUP_NAME = "reports_rest_users";
	private static final OLATResourceable LOCK_ORES = OresHelper.createOLATResourceableType("ReportsRestUsers");

	@Autowired
	private DB dbInstance;
	@Autowired
	private GroupDAO groupDao;
	@Autowired
	private BaseSecurity securityManager;
	@Autowired
	private ExportManager exportManager;
	@Autowired
	private CurriculumModule curriculumModule;
	@Autowired
	private CoordinatorManager coordinatorManager;
	@Autowired
	private UserSessionManager userSessionManager;

	@Override
	public List<GroupMembership> getMemberships() {
		Group group = loadGroup();
		return group == null ? List.of() : groupDao.getMemberships(group, CurriculumRestRoles.reportRestUser.name(), true);
	}

	@Override
	public boolean isMember(IdentityRef identity) {
		Long groupKey = curriculumModule.getReportsRestGroupKey();
		if(groupKey == null || identity == null || identity.getKey() == null) {
			return false;
		}
		String query = """
				select membership.key from bgroupmember as membership
				where membership.group.key=:groupKey and membership.identity.key=:identityKey
				and membership.role=:role""";
		List<Long> memberships = dbInstance.getCurrentEntityManager()
				.createQuery(query, Long.class)
				.setParameter("groupKey", groupKey)
				.setParameter("identityKey", identity.getKey())
				.setParameter("role", CurriculumRestRoles.reportRestUser.name())
				.setFlushMode(FlushModeType.COMMIT)
				.setFirstResult(0)
				.setMaxResults(1)
				.getResultList();
		return !memberships.isEmpty();
	}

	@Override
	public boolean isReportRestUser(IdentityRef identity) {
		return isMember(identity);
	}

	@Override
	public boolean isProviderAllowed(IdentityRef identity, String authProvider) {
		return RestModule.RESTAPI_AUTH.equals(authProvider) || !isMember(identity);
	}

	@Override
	public boolean isRestOnly(IdentityRef identity) {
		return isMember(identity);
	}

	@Override
	public AddResult addMembers(List<Identity> identities, Identity doer) {
		List<Identity> added = new ArrayList<>();
		List<Identity> refusedRoles = new ArrayList<>();
		List<Identity> refusedAuthentications = new ArrayList<>();

		List<Identity> toAdd = new ArrayList<>();
		for(Identity identity:identities) {
			boolean ok = true;
			Roles roles = securityManager.getRoles(identity);
			if(roles.isMoreThanUser() || roles.isGuestOnly()) {
				refusedRoles.add(identity);
				ok &= false;
			}
			if(hasOtherAuthentications(identity)) {
				refusedAuthentications.add(identity);
				ok &= false;
			}
			if(ok) {
				toAdd.add(identity);
			}
		}

		if(!toAdd.isEmpty()) {
			Group group = coordinatorManager.getCoordinator().getSyncer().doInSync(LOCK_ORES, this::loadOrCreateGroup);
			for(Identity identity:toAdd) {
				if(!groupDao.hasRole(group, identity, CurriculumRestRoles.reportRestUser.name())) {
					groupDao.addMembershipTwoWay(group, identity, CurriculumRestRoles.reportRestUser.name());
					log.info(Tracing.M_AUDIT, "Add {} to the list Reports via REST by {}", identity.getKey(), doer == null ? null : doer.getKey());
				}
				added.add(identity);
			}
			dbInstance.commit();
			// A member may not use the user interface: end its open sessions
			for(Identity identity:toAdd) {
				userSessionManager.signOffAndClearAll(identity);
			}
		}
		return new AddResult(added, refusedRoles, refusedAuthentications);
	}

	/**
	 * A person with a password or a login of a single sign-on would lose its access
	 * to OpenOlat. Only the API keys are allowed.
	 */
	private boolean hasOtherAuthentications(Identity identity) {
		List<Authentication> authentications = securityManager.getAuthentications(identity);
		return authentications.stream()
				.anyMatch(authentication -> !RestModule.RESTAPI_AUTH.equals(authentication.getProvider()));
	}

	@Override
	public int removeMembers(List<? extends IdentityRef> identities, Identity doer) {
		Group group = loadGroup();
		if(group == null) {
			return 0;
		}

		int removed = 0;
		for(IdentityRef identity:identities) {
			if(groupDao.removeMembership(group, identity, CurriculumRestRoles.reportRestUser.name()) > 0) {
				removed++;
				log.info(Tracing.M_AUDIT, "Remove {} from the list Reports via REST by {}", identity.getKey(), doer == null ? null : doer.getKey());
			}
		}
		dbInstance.commit();

		// The reports of the entire system are not kept for a removed member
		for(IdentityRef identity:identities) {
			List<ExportMetadata> exports = exportManager.getExports(identity, ReportRestAccessProvider.REST_SUB_PATH_PREFIX, null);
			for(ExportMetadata export:exports) {
				exportManager.deleteExportMetadata(export);
			}
		}
		return removed;
	}

	private Group loadGroup() {
		Long groupKey = curriculumModule.getReportsRestGroupKey();
		return groupKey == null ? null : groupDao.loadGroup(groupKey);
	}

	private Group loadOrCreateGroup() {
		Group group = loadGroup();
		if(group == null) {
			group = groupDao.createGroup(GROUP_NAME);
			dbInstance.commit();
			curriculumModule.setReportsRestGroupKey(group.getKey());
		}
		return group;
	}
}
