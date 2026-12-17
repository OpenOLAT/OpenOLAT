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
package org.olat.upgrade;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Properties;

import org.apache.logging.log4j.Logger;
import org.olat.core.commons.persistence.DB;
import org.olat.core.commons.services.relevance.PersonalRelevanceService;
import org.olat.core.logging.Tracing;
import org.olat.modules.project.model.ProjProjectUserInfoImpl;
import org.olat.restapi.RestModule;
import org.olat.restapi.RestModule.ApiAccess;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;

/**
 * 
 * Initial date: 14 déc. 2026<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 *
 */
public class OLATUpgrade_21_3_0 extends OLATUpgrade {
	
	private static final Logger log = Tracing.createLoggerFor(OLATUpgrade_21_3_0.class);

	private static final String VERSION = "OLAT_21.3.0";
	
	private static final int BATCH_SIZE = 5000;
	
	private static final String MIGRATE_ACCESS_REST = "MIGRATE_ACCESS_REST";
	private static final String INITIALIZE_PROJECT_USER_ACTIVITY = "INITIALIZE PROJECT USER ACTIVITY";
	private static final String MIGRATE_ROOM_ORGANISATION_LOG_ACTIONS = "MIGRATE_ROOM_ORGANISATION_LOG_ACTIONS";

	@Autowired
	private DB dbInstance;
	@Autowired
	private RestModule restModule;
	@Autowired
	private PersonalRelevanceService personalRelevanceService;
	
	@Override
	public String getVersion() {
		return VERSION;
	}

	@Override
	public boolean doPostSystemInitUpgrade(UpgradeManager upgradeManager) {
		UpgradeHistoryData uhd = upgradeManager.getUpgradesHistory(VERSION);
		if (uhd == null) {
			uhd = new UpgradeHistoryData();
		} else if (uhd.isInstallationComplete()) {
			return false;
		}

		boolean allOk = true;
		allOk &= migrateAccessToREST(upgradeManager, uhd);
		allOk &= initializeProjectUserActivity(upgradeManager, uhd);
		allOk &= migrateRoomOrganisationLogActions(upgradeManager, uhd);

		uhd.setInstallationComplete(allOk);
		upgradeManager.setUpgradesHistory(uhd, VERSION);

		if (allOk) {
			log.info(Tracing.M_AUDIT, "Finished OLATUpgrade_21_3_0 successfully!");
		} else {
			log.info(Tracing.M_AUDIT, "OLATUpgrade_21_3_0 not finished, try to restart OpenOlat!");
		}
		return allOk;
	}
	
	boolean migrateAccessToREST(UpgradeManager upgradeManager, UpgradeHistoryData uhd) {
		boolean allOk = true;
		if (!uhd.getBooleanDataValue(MIGRATE_ACCESS_REST)) {
			// Only update existing instances. New instances doesn't run this updated
			// configuration, older instances run it, API access is set to all
			if(restModule.isEnabled()
					&& restModule.getApiAccess() == ApiAccess.apikey
					&& !isExplicitlyConfigured(RestModule.API_ACCESS)
					&& !restModule.hasConfiguredApiAccess()) {
				restModule.setApiAccess(ApiAccess.all);
				log.info(Tracing.M_AUDIT, "REST API access set to all.");
			}

			uhd.setBooleanDataValue(MIGRATE_ACCESS_REST, allOk);
			upgradeManager.setUpgradesHistory(uhd, VERSION);
		}
		return allOk;
	}
	
	private boolean initializeProjectUserActivity(UpgradeManager upgradeManager, UpgradeHistoryData uhd) {
		boolean allOk = true;
		if (!uhd.getBooleanDataValue(INITIALIZE_PROJECT_USER_ACTIVITY)) {
			try {
				log.info("Start initializing project user activity");
				
				int count = 0;
				Long lastKey = Long.valueOf(0l);
				List<ProjProjectUserInfoImpl> projectUserInfos = getProjectUserInfos(lastKey, BATCH_SIZE);
				while (!projectUserInfos.isEmpty()) {
					for (ProjProjectUserInfoImpl projectUserInfo : projectUserInfos) {
						lastKey = projectUserInfo.getKey();
						projectUserInfo.setVisit(1);
						projectUserInfo.setActivity(personalRelevanceService.calculateActivity(1, projectUserInfo.getLastVisitDate()));
						dbInstance.getCurrentEntityManager().merge(projectUserInfo);
						if (count++ % 25 == 0) {
							dbInstance.commitAndCloseSession();
						}
					}
					dbInstance.commitAndCloseSession();
					projectUserInfos = getProjectUserInfos(lastKey, BATCH_SIZE);
				}
				
				log.info("End initializing project user activity: {}", count);
			} catch (Exception e) {
				log.error("", e);
				dbInstance.rollbackAndCloseSession();
				allOk = false;
			}
			uhd.setBooleanDataValue(INITIALIZE_PROJECT_USER_ACTIVITY, allOk);
			upgradeManager.setUpgradesHistory(uhd, VERSION);
		}
		return allOk;
	}
	
	/**
	 * Migrates room management module log entries that used the former organisation
	 * add and remove actions to the unified building organisation update action.
	 * The migration is executed only once, based on the corresponding flag stored
	 * in the upgrade history. A native query is used because the old values no longer 
	 * exist in the Java enum and can't be bound as JPQL parameters.
	 */
	private boolean migrateRoomOrganisationLogActions(UpgradeManager upgradeManager, UpgradeHistoryData uhd) {
		boolean allOk = true;
		if (!uhd.getBooleanDataValue(MIGRATE_ROOM_ORGANISATION_LOG_ACTIONS)) {
			try {
				int rows = dbInstance.getCurrentEntityManager()
						.createNativeQuery("update o_rm_module_log set r_action='building_update_organisation'"
								+ " where r_action in ('building_add_organisation', 'building_remove_organisation')")
						.executeUpdate();
				dbInstance.commitAndCloseSession();
				log.info("Migrated {} room management activity log rows to building_update_organisation", rows);
			} catch (Exception e) {
				log.error("", e);
				dbInstance.rollbackAndCloseSession();
				allOk = false;
			}
			uhd.setBooleanDataValue(MIGRATE_ROOM_ORGANISATION_LOG_ACTIONS, allOk);
			upgradeManager.setUpgradesHistory(uhd, VERSION);
		}
		return allOk;
	}

	private List<ProjProjectUserInfoImpl> getProjectUserInfos(Long lastKey, int maxResults) {
		String sb = """
			select projectUserInfo from projprojectuserinfo as projectUserInfo
			where projectUserInfo.key>:lastKey and projectUserInfo.lastVisitDate is not null
			order by projectUserInfo.key""";
		
		return dbInstance.getCurrentEntityManager()
				.createQuery(sb, ProjProjectUserInfoImpl.class)
				.setParameter("lastKey", lastKey)
				.setFirstResult(0)
				.setMaxResults(maxResults)
				.getResultList();
	}
	
	/**
	 * @param key The property key
	 * @return true if the property is set as system property or in olat.local.properties
	 *         (package visibility for tests)
	 */
	boolean isExplicitlyConfigured(String key) {
		if (System.getProperty(key) != null) {
			return true;
		}
		Properties localProperties = new Properties();
		try (InputStream in = new ClassPathResource("olat.local.properties").getInputStream()) {
			localProperties.load(in);
		} catch (IOException e) {
			return false; // no local overrides at all, nothing was configured explicitly
		}
		return localProperties.containsKey(key);
	}
	
}
