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
package org.olat.core.configuration.manager;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.Test;

/**
 *
 * Initial date: 4 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public class ConfigValuesTest {
	
	@Test
	public void shouldConvertBooleanWords() {
		assertThat(ConfigValues.normalize("true", String.class)).isEqualTo(Boolean.TRUE);
		assertThat(ConfigValues.normalize("TRUE", String.class)).isEqualTo(Boolean.TRUE);
		assertThat(ConfigValues.normalize("Enabled", String.class)).isEqualTo(Boolean.TRUE);
		assertThat(ConfigValues.normalize("false", String.class)).isEqualTo(Boolean.FALSE);
		assertThat(ConfigValues.normalize("False", String.class)).isEqualTo(Boolean.FALSE);
		assertThat(ConfigValues.normalize("DISABLED", String.class)).isEqualTo(Boolean.FALSE);
	}
	
	@Test
	public void shouldConvertNumbers() {
		assertThat(ConfigValues.normalize("90", Integer.class)).isEqualTo(90L);
		assertThat(ConfigValues.normalize(Integer.valueOf(90), Integer.class)).isEqualTo(90L);
		assertThat(ConfigValues.normalize("0.4", double.class)).isEqualTo(0.4d);
		assertThat(ConfigValues.normalize(Float.valueOf(0.4f), float.class)).isEqualTo(ConfigValues.normalize("0.4", float.class));
		assertThat(ConfigValues.normalize("90", String.class)).isEqualTo("90");
		assertThat(ConfigValues.normalize("abc", Integer.class)).isEqualTo("abc");
	}
	
	@Test
	public void shouldMakeBlankTextNull() {
		assertThat(ConfigValues.normalize("", String.class)).isNull();
		assertThat(ConfigValues.normalize("  ", Integer.class)).isNull();
		assertThat(ConfigValues.normalize(null, String.class)).isNull();
	}
	
	@Test
	public void shouldRemoveUserInfoOfUrl() {
		assertThat(ConfigValues.normalize("https://user:pw@host.example.org/x", String.class)).isEqualTo("https://host.example.org/x");
		assertThat(ConfigValues.normalize("https://host.example.org/x?a=b@c", String.class)).isEqualTo("https://host.example.org/x?a=b@c");
		assertThat(ConfigValues.normalize("https://user:p@ss@host.example.org/x", String.class)).isEqualTo("https://host.example.org/x");
		assertThat(ConfigValues.normalize("https://a:b@one.example.org,https://c:d@two.example.org/x https://e:f@three.example.org", String.class))
				.isEqualTo("https://one.example.org,https://two.example.org/x https://three.example.org");
		assertThat(ConfigValues.normalize("https://host.example.org,https://c:d@two.example.org", String.class))
				.isEqualTo("https://host.example.org,https://two.example.org");
		assertThat(ConfigValues.normalize("info@example.org", String.class)).isEqualTo("info@example.org");
		assertThat(ConfigValues.normalize("native", String.class)).isEqualTo("native");
	}
	
	@Test
	public void shouldNameType() {
		assertThat(ConfigValues.type(Boolean.TRUE, String.class)).isEqualTo("boolean");
		assertThat(ConfigValues.type(90L, Integer.class)).isEqualTo("integer");
		assertThat(ConfigValues.type(null, Integer.class)).isEqualTo("integer");
		assertThat(ConfigValues.type(null, int.class)).isEqualTo("integer");
		assertThat(ConfigValues.type(0.4d, double.class)).isEqualTo("number");
		assertThat(ConfigValues.type("native", String.class)).isEqualTo("string");
		assertThat(ConfigValues.type(null, String.class)).isEqualTo("string");
	}
}
