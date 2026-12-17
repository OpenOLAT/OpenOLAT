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

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.olat.modules.commtrainer.model.CommTrainerScenario.ResponseRule;

/**
 * The list fields of a scenario as text with one entry per line: the success
 * conditions, the hidden interests, the response rules, the observation
 * focus and the abort criteria. The course editor shows each list in one
 * text area; the Markdown import and export use the same mapping.
 *
 * Initial date: 2026-12-09<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public final class ScenarioLines {

	/** The prefix of a generated response rule id */
	static final String RULE_ID_PREFIX = "R";
	private static final Pattern LINE_BREAK = Pattern.compile("\\R");

	private ScenarioLines() {
		//
	}

	/**
	 * @param text The text, can be <code>null</code>
	 * @return One entry per line, without the whitespace at the start and the
	 *         end of a line, without blank lines
	 */
	public static List<String> parse(String text) {
		List<String> entries = new ArrayList<>();
		if (text == null) {
			return entries;
		}
		for (String line : LINE_BREAK.split(text)) {
			String entry = line.strip();
			if (!entry.isEmpty()) {
				entries.add(entry);
			}
		}
		return entries;
	}

	/**
	 * @param entries The entries, can be <code>null</code>
	 * @return The entries, one per line. A <code>null</code> entry is an empty line.
	 */
	public static String join(List<String> entries) {
		if (entries == null || entries.isEmpty()) {
			return "";
		}
		List<String> lines = new ArrayList<>(entries.size());
		for (String entry : entries) {
			lines.add(entry == null ? "" : entry);
		}
		return String.join("\n", lines);
	}

	/**
	 * The response rules of a text with one rule per line. A line with the
	 * same text at the same position as before keeps the id of that rule.
	 * Every other line gets <code>R</code> and its position, starting with
	 * <code>R1</code>; if a kept id already uses this value, the next free
	 * number.
	 *
	 * @param text The rules, one per line, can be <code>null</code>
	 * @param previous The rules before the change, can be <code>null</code>
	 * @return The rules with unique ids
	 */
	public static List<ResponseRule> parseRules(String text, List<ResponseRule> previous) {
		List<String> lines = parse(text);
		String[] ids = new String[lines.size()];
		Set<String> used = new HashSet<>();
		for (int i = 0; i < lines.size(); i++) {
			ResponseRule before = previous != null && i < previous.size() ? previous.get(i) : null;
			if (before != null && before.id() != null && !before.id().isBlank()
					&& lines.get(i).equals(before.rule()) && used.add(before.id())) {
				ids[i] = before.id();
			}
		}
		for (int i = 0; i < lines.size(); i++) {
			if (ids[i] == null) {
				int number = i + 1;
				while (used.contains(RULE_ID_PREFIX + number)) {
					number++;
				}
				ids[i] = RULE_ID_PREFIX + number;
				used.add(ids[i]);
			}
		}
		List<ResponseRule> rules = new ArrayList<>(lines.size());
		for (int i = 0; i < lines.size(); i++) {
			rules.add(new ResponseRule(ids[i], lines.get(i)));
		}
		return rules;
	}
}
