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
package org.olat.core.configuration;

import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.olat.core.util.StringHelper;

/**
 *
 * Initial date: 3 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public final class SecretPropertyKeys {
	
	private static final Set<String> EXPLICIT_KEYS = Set.of("instanceIdentifyer", "secret_key", "athena.pdf.key");
	private static final List<String> SECRET_SUFFIXES = List.of("password", "passwd", "pwd", "pw", "pass",
			"passphrase", "secret", "credential", "credentials", "salt", "token", "apikey", "tokenkey");
			
	private SecretPropertyKeys() {
		//
	}
	
	public static boolean isSecret(String key) {
		if (!StringHelper.containsNonWhitespace(key)) {
			return false;
		}
		if (EXPLICIT_KEYS.contains(key)) {
			return true;
		}
		String normalized = key.replace(".", "").replace("_", "").replace("-", "").toLowerCase(Locale.ROOT);
		return SECRET_SUFFIXES.stream().anyMatch(normalized::endsWith);
	}
	
}
