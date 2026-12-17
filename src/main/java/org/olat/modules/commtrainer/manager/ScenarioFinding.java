/**
 * <a href="http://www.openolat.org">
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
package org.olat.modules.commtrainer.manager;

import java.util.Arrays;
import java.util.List;

/**
 * One broken rule of a scenario, found by the checks of the editor in
 * {@link ScenarioValidator}: the field, the i18n key of the message and its
 * arguments. The field is a key of
 * {@link ScenarioFields}, <code>null</code> for a rule of the whole scenario.
 * The message key resolves in the i18n bundle of the course editor of the
 * Communication Trainer, with the fallback to the core bundle.
 *
 * Initial date: 2026-12-09<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public record ScenarioFinding(String field, String messageKey, List<String> args) {

	public ScenarioFinding {
		args = args == null ? List.of() : List.copyOf(args);
	}

	public static ScenarioFinding of(String field, String messageKey, Object... args) {
		List<String> texts = args == null ? List.of() : Arrays.stream(args).map(String::valueOf).toList();
		return new ScenarioFinding(field, messageKey, texts);
	}

	/**
	 * @return The arguments for the translator
	 */
	public String[] argsArray() {
		return args.toArray(new String[0]);
	}
}
