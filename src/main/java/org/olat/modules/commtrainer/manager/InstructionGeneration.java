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
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.apache.logging.log4j.Logger;
import org.olat.core.logging.Tracing;
import org.olat.core.util.StringHelper;
import org.olat.modules.ModuleConfiguration;
import org.olat.modules.commtrainer.CommTrainerConfig;
import org.olat.modules.commtrainer.model.CommTrainerScenario;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;

/**
 * The generation of the instructions of the AI roles for the stored
 * scenario of a course element. {@link #generate(ModuleConfiguration)}
 * checks the scenario ({@link ScenarioValidator#check(CommTrainerScenario)}
 * and {@link InstructionInputGuard#check(CommTrainerScenario)}), compiles the
 * instructions with {@link CommTrainerInstructionCompiler} and stores a
 * small {@link GenerationRecord} in the module configuration
 * ({@link CommTrainerConfig#CONFIG_KEY_INSTRUCTIONS}): the template
 * version, the hash of the scenario, one SHA-256 and the length of each
 * instruction, and the time. The texts are not stored: the module
 * configuration lives in memory per course, and a conversation compiles its
 * instructions from the published scenario when it starts.
 * <p>
 * The hash of the scenario covers the snapshot of the rubric: the criteria
 * are part of the stored scenario ({@link ScenarioRubric#storeSnapshot}).
 * A record is current while its hash is the hash of the stored scenario and
 * its template version is {@link CommTrainerInstructionCompiler#TEMPLATE_VERSION}.
 * The status check of the course element compares these stored values only.
 * <p>
 * The generation calls no model, reads no file and logs no content.
 *
 * Initial date: 2026-12-09<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public final class InstructionGeneration {

	private static final Logger log = Tracing.createLoggerFor(InstructionGeneration.class);

	public static final String ROLE_SIMULATED_PERSON = "simulated";
	public static final String ROLE_MONITOR = "monitor";
	public static final String ROLE_EVALUATION = "evaluation";
	/** Only for a scenario with a spelling criterion */
	public static final String ROLE_SPELLING = "spelling";
	/** Message of a finding: the compiler failed */
	public static final String MSG_FAILED = "instructions.error.failed";

	private static final ObjectMapper MAPPER = JsonMapper.builder()
			.disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
			.enable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY)
			.serializationInclusion(JsonInclude.Include.NON_NULL)
			.build();

	/**
	 * One compiled instruction.
	 *
	 * @param role The AI role, see <code>ROLE_*</code>
	 * @param text The instruction
	 */
	public record Instruction(String role, String text) {
		//
	}

	/**
	 * The fingerprint of one generated instruction.
	 *
	 * @param role The AI role, see <code>ROLE_*</code>
	 * @param sha256 The SHA-256 of the UTF-8 bytes of the instruction
	 * @param characters The length of the instruction in characters
	 */
	public record InstructionDigest(String role, String sha256, int characters) {
		//
	}

	/**
	 * The record of a successful generation.
	 *
	 * @param templateVersion The version of the templates of the compiler
	 * @param sourceHash The hash of the stored scenario
	 * @param generated The time of the generation in milliseconds
	 * @param instructions The fingerprint of each instruction
	 */
	public record GenerationRecord(String templateVersion, String sourceHash, long generated,
			List<InstructionDigest> instructions) {

		public GenerationRecord {
			instructions = instructions == null ? List.of() : List.copyOf(instructions);
		}

		/**
		 * @param scenarioHash The hash of the stored scenario
		 * @return true if the record belongs to this scenario and to the
		 *         templates of this release
		 */
		public boolean isCurrentFor(String scenarioHash) {
			return isCurrentTemplate() && sourceHash != null && sourceHash.equals(scenarioHash);
		}

		/**
		 * @return true if the record was generated with the templates of this release
		 */
		@JsonIgnore
		public boolean isCurrentTemplate() {
			return CommTrainerInstructionCompiler.TEMPLATE_VERSION.equals(templateVersion);
		}
	}

	/**
	 * @param record The new record, <code>null</code> if the generation failed
	 * @param findings Why the generation failed, empty on success
	 */
	public record Result(GenerationRecord record, List<ScenarioFinding> findings) {

		public Result {
			findings = List.copyOf(findings);
		}

		public boolean isGenerated() {
			return record != null;
		}
	}

	public enum State {
		/** The record is current */
		GENERATED,
		/** The scenario or the snapshot of the rubric changed after the generation */
		OUTDATED_SCENARIO,
		/** The record was generated with the templates of another release */
		OUTDATED_TEMPLATE,
		/** No record, and the scenario fails a check */
		FAILED,
		/** No record, the scenario passes the checks */
		NOT_GENERATED
	}

	/**
	 * @param state The state of the instructions
	 * @param record The stored record, <code>null</code> without one
	 * @param findings The findings of the checks for {@link State#FAILED}, else empty
	 */
	public record Status(State state, GenerationRecord record, List<ScenarioFinding> findings) {

		public Status {
			findings = List.copyOf(findings);
		}
	}

	private InstructionGeneration() {
		//
	}

	/**
	 * Generates the instructions of the stored scenario and stores the
	 * record, or removes the record if the generation fails. The caller fires
	 * the change of the course element.
	 *
	 * @param config The module configuration of the course element
	 * @return The record or the findings
	 */
	public static Result generate(ModuleConfiguration config) {
		return generate(config, InstructionGeneration::compile, System.currentTimeMillis());
	}

	/**
	 * Test seam: the compiler and the time.
	 */
	static Result generate(ModuleConfiguration config, Function<CommTrainerScenario, List<Instruction>> compiler, long now) {
		config.remove(CommTrainerConfig.CONFIG_KEY_INSTRUCTIONS);
		CommTrainerScenario s = storedScenario(config);
		if (s == null) {
			return new Result(null, List.of(ScenarioFinding.of(null, ScenarioValidator.MSG_INVALID)));
		}
		List<ScenarioFinding> findings = check(s);
		if (!findings.isEmpty()) {
			return new Result(null, findings);
		}

		String sourceHash = sourceHash(config);
		List<Instruction> instructions;
		try {
			instructions = compiler.apply(s);
		} catch (RuntimeException e) {
			// the message of the exception can hold content of the scenario
			log.warn("Communication Trainer: the instructions cannot be generated [hash={}, error={}]", sourceHash,
					e.getClass().getName());
			return new Result(null, List.of(ScenarioFinding.of(null, MSG_FAILED)));
		}

		List<InstructionDigest> digests = new ArrayList<>(instructions.size());
		for (Instruction instruction : instructions) {
			digests.add(new InstructionDigest(instruction.role(), ScenarioJson.hash(instruction.text()),
					instruction.text().length()));
		}
		GenerationRecord record = new GenerationRecord(CommTrainerInstructionCompiler.TEMPLATE_VERSION, sourceHash,
				now, digests);
		config.setStringValue(CommTrainerConfig.CONFIG_KEY_INSTRUCTIONS, toJson(record));
		return new Result(record, List.of());
	}

	/**
	 * The checks before the generation: the rules of the editor and the
	 * input guard.
	 *
	 * @param s The scenario, can be <code>null</code>
	 * @return The findings, empty if the instructions can be generated
	 */
	public static List<ScenarioFinding> check(CommTrainerScenario s) {
		return InstructionInputGuard.addGuardFindings(ScenarioValidator.check(s), s);
	}

	/**
	 * @param s A scenario that passes {@link #check(CommTrainerScenario)}
	 * @return The instructions as a conversation compiles them: the
	 *         Simulated person, the Facilitator monitor, the Facilitator
	 *         evaluation, and the spelling check for a scenario with a
	 *         spelling criterion
	 */
	public static List<Instruction> compile(CommTrainerScenario s) {
		List<Instruction> instructions = new ArrayList<>(4);
		instructions.add(new Instruction(ROLE_SIMULATED_PERSON, CommTrainerInstructionCompiler.compileSimulatedPerson(s)));
		instructions.add(new Instruction(ROLE_MONITOR, CommTrainerInstructionCompiler.compileFacilitatorMonitor(s)));
		instructions.add(new Instruction(ROLE_EVALUATION, CommTrainerInstructionCompiler.compileFacilitatorEvaluation(s)));
		if (s.criteria() != null && s.criteria().stream().anyMatch(c -> c != null && c.spelling())) {
			instructions.add(new Instruction(ROLE_SPELLING, CommTrainerInstructionCompiler.compileSpellingCheck(s)));
		}
		return instructions;
	}

	/**
	 * The instructions of the stored scenario for the course editor, only
	 * for a current record.
	 *
	 * @param config The module configuration of the course element
	 * @return The instructions, empty if they cannot be compiled
	 */
	public static List<Instruction> compileStored(ModuleConfiguration config) {
		CommTrainerScenario s = storedScenario(config);
		if (s == null) {
			return List.of();
		}
		try {
			return compile(s);
		} catch (RuntimeException e) {
			log.warn("Communication Trainer: the instructions cannot be shown [hash={}, error={}]", sourceHash(config),
					e.getClass().getName());
			return List.of();
		}
	}

	/**
	 * @param config The module configuration of the course element, can be <code>null</code>
	 * @return The stored record, <code>null</code> without one or if it
	 *         cannot be read
	 */
	public static GenerationRecord getRecord(ModuleConfiguration config) {
		String json = config == null ? null : config.getStringValue(CommTrainerConfig.CONFIG_KEY_INSTRUCTIONS);
		if (!StringHelper.containsNonWhitespace(json)) {
			return null;
		}
		try {
			return MAPPER.readValue(json, GenerationRecord.class);
		} catch (JsonProcessingException e) {
			// never log the message: it can quote the content
			log.warn("Communication Trainer: the record of the instructions cannot be read [hash={}]",
					ScenarioResolver.storedHash(config));
			return null;
		}
	}

	/**
	 * The check of the publishing: compares stored values, compiles nothing.
	 *
	 * @param config The module configuration of the course element
	 * @return true if a record exists for the stored scenario and the
	 *         templates of this release
	 */
	public static boolean isCurrent(ModuleConfiguration config) {
		GenerationRecord record = getRecord(config);
		return record != null && record.isCurrentFor(ScenarioResolver.storedHash(config));
	}

	/**
	 * The state for the course editor. Without a record, the checks of the
	 * stored scenario say why: they compile nothing.
	 *
	 * @param config The module configuration of a course element with a stored scenario
	 * @return The state, the record and the findings
	 */
	public static Status status(ModuleConfiguration config) {
		GenerationRecord record = getRecord(config);
		if (record != null) {
			if (!record.isCurrentTemplate()) {
				return new Status(State.OUTDATED_TEMPLATE, record, List.of());
			}
			if (!record.isCurrentFor(ScenarioResolver.storedHash(config))) {
				return new Status(State.OUTDATED_SCENARIO, record, List.of());
			}
			return new Status(State.GENERATED, record, List.of());
		}
		CommTrainerScenario s = storedScenario(config);
		List<ScenarioFinding> findings = s == null
				? List.of(ScenarioFinding.of(null, ScenarioValidator.MSG_INVALID))
				: check(s);
		return new Status(findings.isEmpty() ? State.NOT_GENERATED : State.FAILED, null, findings);
	}

	/**
	 * The safety net at the start of a conversation: a stored scenario that
	 * fails the input guard does not start, for example from the export of
	 * a manipulated course. Without a scenario nothing starts.
	 *
	 * @param scenario The scenario that the conversation would play, can be
	 *        <code>null</code>
	 * @param nodeIdent The ident of the course element, for the log
	 * @return true if the conversation can start
	 */
	public static boolean isStartAllowed(CommTrainerScenario scenario, String nodeIdent) {
		if (scenario == null) {
			return false;
		}
		List<ScenarioFinding> findings = InstructionInputGuard.check(scenario);
		if (findings.isEmpty()) {
			return true;
		}
		String rules = findings.stream().map(InstructionInputGuard::ruleName).distinct().collect(Collectors.joining(","));
		log.warn("Communication Trainer: the scenario fails the input checks, no conversation starts [node={}, rules={}]",
				nodeIdent, rules);
		return false;
	}

	/**
	 * @return The stored scenario, <code>null</code> without one or if it
	 *         cannot be read
	 */
	private static CommTrainerScenario storedScenario(ModuleConfiguration config) {
		if (!ScenarioResolver.hasStoredScenario(config)) {
			return null;
		}
		try {
			return ScenarioJson.fromJson(config.getStringValue(CommTrainerConfig.CONFIG_KEY_SCENARIO));
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	/**
	 * @return The stored hash of the scenario; the hash of the stored JSON if
	 *         the hash is missing
	 */
	private static String sourceHash(ModuleConfiguration config) {
		String hash = ScenarioResolver.storedHash(config);
		if (StringHelper.containsNonWhitespace(hash) || !ScenarioResolver.hasStoredScenario(config)) {
			return hash;
		}
		return ScenarioJson.hash(config.getStringValue(CommTrainerConfig.CONFIG_KEY_SCENARIO));
	}

	static String toJson(GenerationRecord record) {
		try {
			return MAPPER.writeValueAsString(record);
		} catch (JsonProcessingException e) {
			throw new IllegalStateException("Communication Trainer: the record of the instructions cannot be written", e);
		}
	}
}
