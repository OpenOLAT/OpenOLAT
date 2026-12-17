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

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.Test;
import org.olat.test.OlatTestCase;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.test.util.AopTestUtils;

/**
 *
 * Initial date: 3 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public class SecretPropertyKeysGuardTest extends OlatTestCase {
	
	private static final List<String> NOT_SECRET = List.of(
		    "admin.login.passkey",
			"admin.login.oauth.token.endpoint",
			"ai.comm.trainer.max.output.tokens",
			"ai.essay.generation.max.output.tokens",
			"ai.essay.grading.max.output.tokens",
			"ai.img.desc.max.output.tokens",
			"ai.mc.generator.max.output.tokens",
			"bulksms.token.id",
			"edusharing.user.identifier.key",
			"help.course.softkey",
			"ldap.changePasswordUrl",
			"ldap.ldapUserPassordAttribute",
			"ldap.propagatePasswordChangedOnLdapServer",
			"ldap.resetLockTimoutOnPasswordChange",
			"library.repository.entry.key",
			"mcp.token.validity.days",
			"mcp.user.token.",
			"mediasite.enterprise.key",
			"mediasite.username.property.key",
			"message.reset.password.enabled",
			"method.token.enabled",
			"oauth.generic.tokenEndPoint",
			"olatprovider.passkey.",
			"opencast.lti.key",
			"password.",
			"recruiting.notifications.secretary",
			"registration.organisation.key",
		    "sites.intranet.softkey",
			"taxonomy.matching.passage.prefix",
			"tocco.changePasswordUrl",
		    "topnav.internalsitesoftkey",
			"vc.gotomeetings.consumerKey",
			"vc.gotomeetings.training.consumerKey");
	
	private static final Pattern VALUE_KEY = Pattern.compile("\\$\\{([^:}]+)[:}]");
	
	/**
	 * The property viewer (Administration &gt; System &gt; Properties) and its Excel
	 * export show the value of every configuration property. They mask a value only
	 * if SecretPropertyKeys.isSecret(key) returns true. This test finds the keys of
	 * olat.properties and of the @Value fields of all modules with a name that looks
	 * like a secret (pass, secret, token, credential, or ending with key or pw).
	 * Each such key must be classified, else a new password or API key can show in
	 * clear text.
	 * <p>
	 * If this test fails, decide for each listed key:
	 * <ul>
	 * <li>The value is a secret: rename the key so that it ends with a secret suffix
	 * of SecretPropertyKeys (for example .password, .secret, .api.key). If you cannot
	 * rename the key, add it to the explicit keys of SecretPropertyKeys.</li>
	 * <li>The value is not a secret (a flag, a limit, a URL, an attribute name, the
	 * public half of a key and secret pair): add the key to NOT_SECRET. A prefix
	 * that ends with "." covers all keys that start with it.</li>
	 * </ul>
	 */
	@Test
	public void suspiciousKeysAreSecret() throws IOException {
		Set<String> keys = new TreeSet<>();
		keys.addAll(loadOlatPropertiesKeys());
		keys.addAll(loadModuleValueKeys());
		
		List<String> unclassified = keys.stream()
				.filter(this::isSuspicious)
				.filter(key -> !SecretPropertyKeys.isSecret(key))
				.filter(key -> !isNotSecret(key))
				.toList();
				
		assertThat(unclassified)
			.as("Suspicious keys: rename, add to SecretPropertyKeys or to NOT_SECRET")
			.isEmpty();
	}
	
	private Set<String> loadOlatPropertiesKeys() throws IOException {
		Properties properties = new Properties();
		try (InputStream in = SecretPropertyKeysGuardTest.class.getResourceAsStream("/serviceconfig/olat.properties")) {
			properties.load(in);
		}
		return properties.stringPropertyNames();
	}
	
	private Set<String> loadModuleValueKeys() {
		Set<String> keys = new TreeSet<>();
		for (AbstractSpringModule module : applicationContext.getBeansOfType(AbstractSpringModule.class).values()) {
			Class<?> type = AopTestUtils.getUltimateTargetObject(module).getClass();
			for (; type != null && type != Object.class; type = type.getSuperclass()) {
				for (Field field : type.getDeclaredFields()) {
					Value value = field.getAnnotation(Value.class);
					if (value != null) {
						Matcher matcher = VALUE_KEY.matcher(value.value());
						while (matcher.find()) {
							keys.add(matcher.group(1));
						}
					}
				}
			}
		}
		return keys;
	}
	
	private boolean isSuspicious(String key) {
		String normalized = key.replace(".", "").replace("_", "").replace("-", "").toLowerCase(Locale.ROOT);
		return normalized.contains("pass") || normalized.contains("secret") || normalized.contains("token")
				|| normalized.contains("credential") || normalized.endsWith("key") || normalized.endsWith("pw");
	}
	
	private boolean isNotSecret(String key) {
		return NOT_SECRET.stream().anyMatch(entry -> entry.equals(key) || (entry.endsWith(".") && key.startsWith(entry)));
	}
	
}
