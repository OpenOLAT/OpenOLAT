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
package org.olat.basesecurity;

import org.olat.core.id.Identity;

/**
 * A module can restrict the authentication providers a person may use to log in.
 * {@link BaseSecurity#isIdentityLoginAllowed(Identity, String)} refuses the login
 * if one of the providers (Spring beans) refuses it. It is called by the login
 * of the user interface, the single sign-on, the REST API, WebDAV and MCP.
 *
 * Initial date: 4 Dec 2026<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 */
public interface LoginRestrictionProvider {

	/**
	 * @param identity The person who logs in
	 * @param authProvider The authentication provider of the login
	 * @return false if the person may not log in with this provider
	 */
	boolean isProviderAllowed(IdentityRef identity, String authProvider);

	/**
	 * @param identity The person
	 * @return true if the person may only use the REST API, never the user interface
	 */
	boolean isRestOnly(IdentityRef identity);

}
