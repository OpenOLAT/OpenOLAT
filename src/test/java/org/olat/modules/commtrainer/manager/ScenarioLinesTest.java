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

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.Test;
import org.olat.modules.commtrainer.model.CommTrainerScenario.ResponseRule;

/**
 * The list fields as text with one entry per line, and the ids of the
 * response rules.
 *
 * Initial date: 2026-12-09<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class ScenarioLinesTest {

	@Test
	public void parse_oneEntryPerLine() {
		assertThat(ScenarioLines.parse("Erstens\nZweitens\r\nDrittens")).containsExactly("Erstens", "Zweitens", "Drittens");
	}

	@Test
	public void parse_blankLinesAndWhitespace() {
		assertThat(ScenarioLines.parse("\n  Erstens  \n\n \t \nZweitens\n\n")).containsExactly("Erstens", "Zweitens");
		assertThat(ScenarioLines.parse("")).isEmpty();
		assertThat(ScenarioLines.parse(" \n ")).isEmpty();
		assertThat(ScenarioLines.parse(null)).isEmpty();
	}

	@Test
	public void join_roundTrip() {
		List<String> entries = List.of("Erstens", "Zweitens");
		assertThat(ScenarioLines.join(entries)).isEqualTo("Erstens\nZweitens");
		assertThat(ScenarioLines.parse(ScenarioLines.join(entries))).isEqualTo(entries);
		assertThat(ScenarioLines.join(null)).isEmpty();
		assertThat(ScenarioLines.join(List.of())).isEmpty();
	}

	@Test
	public void parseRules_newRulesNumbered() {
		assertThat(ScenarioLines.parseRules("Eins\n\nZwei\nDrei", null))
			.containsExactly(new ResponseRule("R1", "Eins"), new ResponseRule("R2", "Zwei"), new ResponseRule("R3", "Drei"));
	}

	@Test
	public void parseRules_unchangedLineKeepsItsId() {
		List<ResponseRule> before = List.of(new ResponseRule("A", "Eins"), new ResponseRule("B", "Zwei"),
				new ResponseRule("C", "Drei"));
		assertThat(ScenarioLines.parseRules("Eins\nZwei\nDrei", before)).isEqualTo(before);
		// a changed line gets the id of its position
		assertThat(ScenarioLines.parseRules("Eins\nZwei neu\nDrei", before))
			.containsExactly(new ResponseRule("A", "Eins"), new ResponseRule("R2", "Zwei neu"), new ResponseRule("C", "Drei"));
	}

	@Test
	public void parseRules_movedLineGetsANewId() {
		List<ResponseRule> before = List.of(new ResponseRule("R1", "Eins"), new ResponseRule("R2", "Zwei"));
		// a new first line moves both rules
		assertThat(ScenarioLines.parseRules("Null\nEins\nZwei", before))
			.containsExactly(new ResponseRule("R1", "Null"), new ResponseRule("R2", "Eins"), new ResponseRule("R3", "Zwei"));
	}

	@Test
	public void parseRules_generatedIdNeverRepeatsAKeptId() {
		List<ResponseRule> before = List.of(new ResponseRule("R2", "Eins"), new ResponseRule("X", "Zwei"));
		// line 1 keeps "R2", line 2 would get "R2" and takes the next free number
		assertThat(ScenarioLines.parseRules("Eins\nNeu", before))
			.containsExactly(new ResponseRule("R2", "Eins"), new ResponseRule("R3", "Neu"));
	}

	@Test
	public void parseRules_templateRulesStable() {
		List<ResponseRule> rules = CommTrainerTestScenarios.activeListening().simulatedPerson().responseRules();
		String text = ScenarioLines.join(rules.stream().map(ResponseRule::rule).toList());
		assertThat(ScenarioLines.parseRules(text, rules)).isEqualTo(rules);
	}
}
