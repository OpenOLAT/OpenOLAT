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

import org.junit.Test;
import org.olat.modules.ModuleConfiguration;
import org.olat.modules.commtrainer.CommTrainerConfig;
import org.olat.modules.commtrainer.manager.InstructionGeneration.Result;
import org.olat.modules.commtrainer.manager.InstructionGeneration.State;
import org.olat.modules.commtrainer.manager.ScenarioResolver.Origin;
import org.olat.modules.commtrainer.manager.ScenarioResolver.ResolvedScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario;

/**
 * The scenario of a course element: stored in the module configuration, or
 * none. No fallback.
 *
 * Initial date: 2026-12-09<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class ScenarioResolverTest {

	@Test
	public void resolve_storedScenario() {
		CommTrainerScenario stored = changedTitle(CommTrainerTestScenarios.example(CommTrainerTestScenarios.MOTIVATIONAL_INTERVIEWING), "Eigenes Szenario");
		ModuleConfiguration config = new ModuleConfiguration();
		ScenarioResolver.store(config, stored);

		ResolvedScenario resolved = ScenarioResolver.resolve(config);
		assertThat(resolved.origin()).isEqualTo(Origin.STORED);
		assertThat(resolved.scenario()).isEqualTo(stored);
		assertThat(ScenarioResolver.playable(config)).isEqualTo(stored);
	}

	@Test
	public void resolve_withoutScenarioIsMissing() {
		ModuleConfiguration config = new ModuleConfiguration();
		assertThat(ScenarioResolver.resolve(config)).isEqualTo(new ResolvedScenario(null, Origin.MISSING));
		assertThat(ScenarioResolver.resolve(null)).isEqualTo(new ResolvedScenario(null, Origin.MISSING));
		assertThat(ScenarioResolver.resolve(config).isAvailable()).isFalse();
		// no fallback: nothing to play
		assertThat(ScenarioResolver.playable(config)).isNull();
		assertThat(ScenarioResolver.playable(null)).isNull();
	}

	@Test
	public void resolve_unreadableStoredScenario() {
		ModuleConfiguration config = new ModuleConfiguration();
		config.setStringValue(CommTrainerConfig.CONFIG_KEY_SCENARIO, "{\"title\": broken");
		ResolvedScenario resolved = ScenarioResolver.resolve(config);
		assertThat(resolved.origin()).isEqualTo(Origin.UNREADABLE);
		assertThat(resolved.scenario()).isNull();
		assertThat(ScenarioResolver.playable(config)).isNull();
	}

	@Test
	public void playable_invalidStoredScenarioPlaysNothing() {
		ModuleConfiguration config = new ModuleConfiguration();
		CommTrainerScenario invalid = changedTitle(CommTrainerTestScenarios.activeListening(), " ");
		ScenarioResolver.store(config, invalid);
		assertThat(ScenarioResolver.resolve(config).scenario()).isEqualTo(invalid);
		assertThat(ScenarioResolver.playable(config)).isNull();
	}

	/**
	 * The single store path: a valid scenario leaves a current record, an
	 * invalid one no record and the findings. Never an outdated record.
	 */
	@Test
	public void store_leavesCurrentOrFailedRecord() {
		ModuleConfiguration config = new ModuleConfiguration();
		Result generated = ScenarioResolver.store(config, CommTrainerTestScenarios.activeListening());
		assertThat(generated.isGenerated()).isTrue();
		assertThat(InstructionGeneration.status(config).state()).isEqualTo(State.GENERATED);
		assertThat(InstructionGeneration.isCurrent(config)).isTrue();

		Result failed = ScenarioResolver.store(config, changedTitle(CommTrainerTestScenarios.activeListening(), " "));
		assertThat(failed.isGenerated()).isFalse();
		assertThat(failed.findings()).isNotEmpty();
		assertThat(InstructionGeneration.getRecord(config)).isNull();
		assertThat(InstructionGeneration.status(config).state()).isEqualTo(State.FAILED);

		ScenarioResolver.store(config, CommTrainerTestScenarios.fiveSentenceArgumentation());
		assertThat(InstructionGeneration.status(config).state()).isEqualTo(State.GENERATED);
	}

	@Test
	public void store_raisesVersionAndSetsHash() {
		ModuleConfiguration config = new ModuleConfiguration();
		assertThat(ScenarioResolver.getStoredVersion(config)).isZero();
		assertThat(ScenarioResolver.storedHash(config)).isNull();

		CommTrainerScenario scenario = CommTrainerTestScenarios.activeListening();
		ScenarioResolver.store(config, scenario);
		String json = config.getStringValue(CommTrainerConfig.CONFIG_KEY_SCENARIO);
		assertThat(json).isEqualTo(ScenarioJson.toJson(scenario));
		assertThat(ScenarioResolver.getStoredVersion(config)).isEqualTo(1);
		assertThat(ScenarioResolver.storedHash(config)).isEqualTo(ScenarioJson.hash(json));

		// the same content keeps the hash, the version counts each save
		ScenarioResolver.store(config, scenario);
		assertThat(ScenarioResolver.getStoredVersion(config)).isEqualTo(2);
		assertThat(ScenarioResolver.storedHash(config)).isEqualTo(ScenarioJson.hash(json));

		ScenarioResolver.store(config, changedTitle(scenario, "Neu"));
		assertThat(ScenarioResolver.getStoredVersion(config)).isEqualTo(3);
		assertThat(ScenarioResolver.storedHash(config)).isNotEqualTo(ScenarioJson.hash(json));
	}

	static CommTrainerScenario changedTitle(CommTrainerScenario s, String title) {
		return new CommTrainerScenario(s.modelKey(), s.language(), title, s.communicationModel(), s.setting(),
				s.learnerBriefing(), s.conversationGoal(), s.successConditions(), s.simulatedPerson(),
				s.facilitatorBriefing(), s.frame(), s.criteria(), s.medium(), s.email());
	}
}
