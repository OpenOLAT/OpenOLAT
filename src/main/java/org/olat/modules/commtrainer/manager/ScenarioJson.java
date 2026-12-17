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

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import org.olat.modules.commtrainer.model.CommTrainerScenario;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;

/**
 * The JSON format of a Communication Trainer scenario, the same for the
 * templates on the classpath and for the scenario that a course element
 * stores in its module configuration.
 * <p>
 * Reading rejects unknown fields and trailing content, except the block
 * <code>feedback</code> of an earlier prototype, see {@link CommTrainerScenario}. Writing is
 * canonical: the fields in alphabetical order, no <code>null</code> field, no
 * indentation. Thus the same scenario always gives the same string and the
 * same {@link #hash(String)}.
 *
 * Initial date: 2026-12-09<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public final class ScenarioJson {

	private static final ObjectMapper MAPPER = JsonMapper.builder()
			.enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
			.enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
			.enable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY)
			.enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
			.serializationInclusion(JsonInclude.Include.NON_NULL)
			.build();

	private ScenarioJson() {
		//
	}

	/**
	 * @param reader The JSON of one scenario
	 * @return The scenario as the file has it, without defaults and without
	 *         validation, <code>null</code> for the JSON <code>null</code>
	 * @throws IOException if the JSON cannot be read or does not fit the format
	 */
	static CommTrainerScenario read(Reader reader) throws IOException {
		return MAPPER.readValue(reader, CommTrainerScenario.class);
	}

	/**
	 * @param json The JSON of one scenario
	 * @return The scenario, without defaults and without validation
	 * @throws IllegalArgumentException if the JSON is blank, cannot be read or
	 *         does not fit the format
	 */
	public static CommTrainerScenario fromJson(String json) {
		if (json == null || json.isBlank()) {
			throw new IllegalArgumentException("Communication Trainer scenario JSON is empty");
		}
		try {
			CommTrainerScenario scenario = MAPPER.readValue(json, CommTrainerScenario.class);
			if (scenario == null) {
				throw new IllegalArgumentException("Communication Trainer scenario JSON is null");
			}
			return scenario;
		} catch (JsonProcessingException e) {
			// the message of Jackson can quote the content: never pass it on
			throw new IllegalArgumentException("Communication Trainer scenario JSON cannot be read at line "
					+ (e.getLocation() == null ? "?" : e.getLocation().getLineNr()), e);
		}
	}

	/**
	 * @param scenario The scenario, not <code>null</code>
	 * @return The canonical JSON of the scenario
	 */
	public static String toJson(CommTrainerScenario scenario) {
		try {
			return MAPPER.writeValueAsString(scenario);
		} catch (JsonProcessingException e) {
			throw new IllegalStateException("Communication Trainer scenario cannot be written as JSON", e);
		}
	}

	/**
	 * @param json The canonical JSON of a scenario
	 * @return The SHA-256 of the UTF-8 bytes, 64 lower case hex digits
	 */
	public static String hash(String json) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			return HexFormat.of().formatHex(digest.digest(json.getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException e) {
			// every Java runtime has SHA-256
			throw new IllegalStateException(e);
		}
	}
}
