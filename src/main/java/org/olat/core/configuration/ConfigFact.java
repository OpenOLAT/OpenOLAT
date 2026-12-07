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

/**
 * A derived fact of the configuration report. The name comes from the code,
 * never from text an administrator entered.
 *
 * Initial date: 4 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public record ConfigFact(String name, Object value) {
	
	public static ConfigFact of(String name, boolean value) {
		return new ConfigFact(name, Boolean.valueOf(value));
	}
	
	public static ConfigFact of(String name, long value) {
		return new ConfigFact(name, Long.valueOf(value));
	}
	
	public static ConfigFact of(String name, String value) {
		return new ConfigFact(name, value);
	}
}
