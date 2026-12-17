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

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.apache.logging.log4j.Logger;
import org.olat.core.logging.Tracing;
import org.olat.core.util.StringHelper;
import org.olat.modules.ModuleConfiguration;
import org.olat.modules.commtrainer.CommTrainerConfig;
import org.olat.modules.commtrainer.manager.InstructionGeneration.Result;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Debriefing;
import org.olat.modules.commtrainer.model.CommTrainerScenario.FacilitatorBriefing;

/**
 * The one place that reads and writes the scenario of a course element. A
 * course element stores its scenario as canonical JSON in its module
 * configuration ({@link CommTrainerConfig#CONFIG_KEY_SCENARIO}). A course
 * element without stored scenario has no scenario: nothing falls back to a
 * default.
 * <p>
 * {@link #store(ModuleConfiguration, CommTrainerScenario)} is the only
 * writer: it stores the scenario and generates its instructions at once,
 * thus the record of the instructions always belongs to the stored
 * scenario, or the generation failed with findings.
 * <p>
 * The course editor writes to the configuration of the editor tree: the
 * Learners get a changed scenario only after the publishing. A running
 * conversation keeps the scenario it started with
 * (<code>ConversationRuntime#getScenario()</code>).
 *
 * Initial date: 2026-12-09<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public final class ScenarioResolver {

	private static final Logger log = Tracing.createLoggerFor(ScenarioResolver.class);

	/** The most hashes that {@link #logOnce(String)} remembers */
	private static final int MAX_LOGGED_KEYS = 256;
	private static final Set<String> loggedKeys = ConcurrentHashMap.newKeySet();

	/** Where the scenario of a course element comes from */
	public enum Origin {
		/** The scenario stored in the module configuration */
		STORED,
		/** No stored scenario: the course element is not configured */
		MISSING,
		/** The stored JSON cannot be read */
		UNREADABLE
	}

	/**
	 * @param scenario The scenario, <code>null</code> for {@link Origin#MISSING}
	 *        and {@link Origin#UNREADABLE}. A stored scenario is not
	 *        validated: check it with {@link ScenarioValidator}.
	 * @param origin Where it comes from
	 */
	public record ResolvedScenario(CommTrainerScenario scenario, Origin origin) {

		public boolean isAvailable() {
			return scenario != null;
		}
	}

	private ScenarioResolver() {
		//
	}

	/**
	 * @param config The module configuration of the course element, can be
	 *        <code>null</code>
	 * @return true if the configuration holds a stored scenario
	 */
	public static boolean hasStoredScenario(ModuleConfiguration config) {
		return config != null && StringHelper.containsNonWhitespace(config.getStringValue(CommTrainerConfig.CONFIG_KEY_SCENARIO));
	}

	/**
	 * @param config The module configuration of the course element, can be
	 *        <code>null</code>
	 * @return The stored scenario, or why there is none
	 */
	public static ResolvedScenario resolve(ModuleConfiguration config) {
		if (!hasStoredScenario(config)) {
			return new ResolvedScenario(null, Origin.MISSING);
		}
		String json = config.getStringValue(CommTrainerConfig.CONFIG_KEY_SCENARIO);
		try {
			return new ResolvedScenario(ScenarioJson.fromJson(json), Origin.STORED);
		} catch (IllegalArgumentException e) {
			logOnce("Communication Trainer stored scenario cannot be read [hash=" + storedHash(config) + "]: " + e.getMessage());
			return new ResolvedScenario(null, Origin.UNREADABLE);
		}
	}

	/**
	 * The scenario that a new conversation plays: the stored scenario if it
	 * can be read and follows the rules of the format. The course editor
	 * shows an error for every other case, thus it is not published by
	 * mistake.
	 *
	 * @param config The module configuration of the course element, can be
	 *        <code>null</code>
	 * @return The scenario to play, <code>null</code> if the course element
	 *         has no playable scenario
	 */
	public static CommTrainerScenario playable(ModuleConfiguration config) {
		ResolvedScenario resolved = resolve(config);
		if (resolved.origin() != Origin.STORED) {
			return null;
		}
		if (ScenarioValidator.validate(resolved.scenario()).isEmpty()) {
			return resolved.scenario();
		}
		logOnce("Communication Trainer stored scenario is invalid, no conversation starts [hash=" + storedHash(config) + "]");
		return null;
	}

	/**
	 * Writes the scenario into the module configuration as canonical JSON,
	 * raises the version, sets the hash and generates the instructions
	 * ({@link InstructionGeneration#generate(ModuleConfiguration)}). Every
	 * writer of the scenario uses this method. The caller fires the change
	 * of the course element.
	 * <p>
	 * A scenario without a setting of the blocks of the debriefing
	 * ({@link FacilitatorBriefing#debriefing()}) keeps the setting of the
	 * stored scenario: only the tab "Evaluation" changes it. The import and
	 * the AI help write scenarios without it.
	 *
	 * @param config The module configuration of the course element
	 * @param scenario The scenario, not <code>null</code>
	 * @return The record of the instructions, or the findings of a failed
	 *         generation
	 */
	public static Result store(ModuleConfiguration config, CommTrainerScenario scenario) {
		FacilitatorBriefing briefing = scenario.facilitatorBriefing();
		if (briefing != null && briefing.debriefing() == null) {
			Debriefing stored = storedDebriefing(config);
			if (stored != null) {
				scenario = ScenarioRubric.withBriefing(scenario, briefing.withDebriefing(stored));
			}
		}
		String json = ScenarioJson.toJson(scenario);
		config.setStringValue(CommTrainerConfig.CONFIG_KEY_SCENARIO, json);
		config.setIntValue(CommTrainerConfig.CONFIG_KEY_SCENARIO_VERSION, getStoredVersion(config) + 1);
		config.setStringValue(CommTrainerConfig.CONFIG_KEY_SCENARIO_HASH, ScenarioJson.hash(json));
		return InstructionGeneration.generate(config);
	}

	/**
	 * @return The setting of the blocks of the debriefing of the stored
	 *         scenario, <code>null</code> without one or if it cannot be read
	 */
	private static Debriefing storedDebriefing(ModuleConfiguration config) {
		if (!hasStoredScenario(config)) {
			return null;
		}
		try {
			FacilitatorBriefing stored = ScenarioJson.fromJson(config.getStringValue(CommTrainerConfig.CONFIG_KEY_SCENARIO))
					.facilitatorBriefing();
			return stored == null ? null : stored.debriefing();
		} catch (RuntimeException e) {
			return null;
		}
	}

	/**
	 * @return The version of the stored scenario: 0 without one, raised by
	 *         each {@link #store(ModuleConfiguration, CommTrainerScenario)}
	 */
	public static int getStoredVersion(ModuleConfiguration config) {
		return config == null ? 0 : config.getIntegerSafe(CommTrainerConfig.CONFIG_KEY_SCENARIO_VERSION, 0);
	}

	/**
	 * @return The SHA-256 of the stored JSON, <code>null</code> without one
	 */
	public static String storedHash(ModuleConfiguration config) {
		return config == null ? null : config.getStringValue(CommTrainerConfig.CONFIG_KEY_SCENARIO_HASH);
	}

	/**
	 * Logs a warning only the first time, at most {@link #MAX_LOGGED_KEYS}
	 * messages. The messages hold a hash, never the content of a scenario.
	 */
	private static void logOnce(String message) {
		if (loggedKeys.size() < MAX_LOGGED_KEYS && loggedKeys.add(message)) {
			log.warn(message);
		}
	}
}
