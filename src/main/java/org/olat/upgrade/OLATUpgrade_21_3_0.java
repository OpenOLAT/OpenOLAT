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
import java.util.Properties;

import org.apache.logging.log4j.Logger;
import org.olat.core.logging.Tracing;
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
	
	private static final String MIGRATE_ACCESS_REST = "MIGRATE_ACCESS_REST";

	@Autowired
	private RestModule restModule;
	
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

		uhd.setInstallationComplete(allOk);
		upgradeManager.setUpgradesHistory(uhd, VERSION);

		if (allOk) {
			log.info(Tracing.M_AUDIT, "Finished OLATUpgrade_21_3_0 successfully!");
		} else {
			log.info(Tracing.M_AUDIT, "OLATUpgrade_21_3_0 not finished, try to restart OpenOlat!");
		}
		return allOk;
	}
	
	private boolean migrateAccessToREST(UpgradeManager upgradeManager, UpgradeHistoryData uhd) {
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
