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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.mockito.Spy;
import org.olat.restapi.RestModule;
import org.olat.restapi.RestModule.ApiAccess;

/**
 * Conditions of the migration of the REST API access in {@link OLATUpgrade_21_3_0}
 * (OO-10214): existing instances which rely on the old default keep the access
 * with username and password, explicit configurations are left untouched.
 * No database, no Spring.
 *
 * Initial date: 14 déc. 2026<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 *
 */
public class OLATUpgrade_21_3_0Test {

	private static final String VERSION = "OLAT_21.3.0";

	@Mock
	private RestModule restModule;
	@Mock
	private UpgradeManager upgradeManager;

	@Spy
	@InjectMocks
	private OLATUpgrade_21_3_0 sut;

	private AutoCloseable mocks;

	@Before
	public void initMocks() {
		mocks = MockitoAnnotations.openMocks(this);
		// default: existing instance, REST enabled, new default value, nothing configured
		when(upgradeManager.getUpgradesHistory(VERSION)).thenReturn(null);
		when(restModule.isEnabled()).thenReturn(true);
		when(restModule.getApiAccess()).thenReturn(ApiAccess.apikey);
		when(restModule.hasConfiguredApiAccess()).thenReturn(false);
		doReturn(false).when(sut).isExplicitlyConfigured(RestModule.API_ACCESS);
	}

	@After
	public void closeMocks() throws Exception {
		System.clearProperty(RestModule.API_ACCESS);
		mocks.close();
	}

	@Test
	public void migrateDefault() {
		boolean ok = sut.doPostSystemInitUpgrade(upgradeManager);

		assertThat(ok).isTrue();
		verify(restModule).setApiAccess(ApiAccess.all);
		assertUpgradeDone();
	}

	@Test
	public void restDisabled() {
		when(restModule.isEnabled()).thenReturn(false);

		boolean ok = sut.doPostSystemInitUpgrade(upgradeManager);

		assertThat(ok).isTrue();
		verify(restModule, never()).setApiAccess(any());
		assertUpgradeDone();
	}

	@Test
	public void explicitlyConfigured() {
		doReturn(true).when(sut).isExplicitlyConfigured(RestModule.API_ACCESS);

		boolean ok = sut.doPostSystemInitUpgrade(upgradeManager);

		assertThat(ok).isTrue();
		verify(restModule, never()).setApiAccess(any());
		assertUpgradeDone();
	}

	@Test
	public void persistedByAdministrator() {
		when(restModule.hasConfiguredApiAccess()).thenReturn(true);

		boolean ok = sut.doPostSystemInitUpgrade(upgradeManager);

		assertThat(ok).isTrue();
		verify(restModule, never()).setApiAccess(any());
		assertUpgradeDone();
	}

	@Test
	public void alreadyAll() {
		when(restModule.getApiAccess()).thenReturn(ApiAccess.all);

		boolean ok = sut.doPostSystemInitUpgrade(upgradeManager);

		assertThat(ok).isTrue();
		verify(restModule, never()).setApiAccess(any());
		assertUpgradeDone();
	}

	@Test
	public void taskAlreadyDone() {
		UpgradeHistoryData uhd = new UpgradeHistoryData();
		uhd.setBooleanDataValue("MIGRATE_ACCESS_REST", true);
		when(upgradeManager.getUpgradesHistory(VERSION)).thenReturn(uhd);

		sut.doPostSystemInitUpgrade(upgradeManager);

		verify(restModule, never()).setApiAccess(any());
	}

	/**
	 * New installations get a complete upgrade history (see
	 * {@link UpgradeManager#createUpgradeData()}), the migration doesn't run.
	 */
	@Test
	public void newInstallation() {
		UpgradeHistoryData uhd = new UpgradeHistoryData();
		uhd.setInstallationComplete(true);
		when(upgradeManager.getUpgradesHistory(VERSION)).thenReturn(uhd);

		boolean ok = sut.doPostSystemInitUpgrade(upgradeManager);

		assertThat(ok).isFalse();
		verify(restModule, never()).setApiAccess(any());
	}

	@Test
	public void explicitlyConfiguredBySystemProperty() {
		doCallRealMethod().when(sut).isExplicitlyConfigured(RestModule.API_ACCESS);
		System.setProperty(RestModule.API_ACCESS, ApiAccess.apikey.name());

		assertThat(sut.isExplicitlyConfigured(RestModule.API_ACCESS)).isTrue();
	}

	private void assertUpgradeDone() {
		ArgumentCaptor<UpgradeHistoryData> uhdCaptor = ArgumentCaptor.forClass(UpgradeHistoryData.class);
		verify(upgradeManager, atLeastOnce()).setUpgradesHistory(uhdCaptor.capture(), eq(VERSION));
		UpgradeHistoryData uhd = uhdCaptor.getValue();
		assertThat(uhd.getBooleanDataValue("MIGRATE_ACCESS_REST")).isTrue();
		assertThat(uhd.isInstallationComplete()).isTrue();
	}
}
