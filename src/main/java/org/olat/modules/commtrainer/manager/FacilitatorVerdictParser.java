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
 * frentix GmbH, http://www.frentix.com
 * <p>
 */
package org.olat.modules.commtrainer.manager;

import java.util.Locale;
import java.util.Optional;

import org.apache.logging.log4j.Logger;
import org.olat.core.commons.services.ai.conversation.manager.AiReplyCleaner;
import org.olat.core.commons.services.ai.conversation.MarkupFilter;
import org.olat.core.logging.Tracing;
import org.olat.modules.commtrainer.model.FacilitatorVerdict;
import org.olat.modules.commtrainer.model.FacilitatorVerdict.Reason;
import org.olat.modules.commtrainer.model.FacilitatorVerdict.Verdict;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;

/**
 * Parses the JSON reply of the Facilitator monitor into a
 * {@link FacilitatorVerdict}. The parser never throws: each failure gives
 * {@link FacilitatorVerdict#fallback()}, which means "no intervention".
 * <p>
 * Contract:
 * <pre>
 * {"verdict": "continue|hint|abort|goal|unintelligible",
 *  "reason": "none|lost|deviation|focus|frame_break|abort_criterion|not_serious|goal_reached",
 *  "criterion": "K2",
 *  "explanation": "one German sentence",
 *  "hint": "German message to the Learner, empty unless verdict is hint"}
 * </pre>
 *
 * Initial date: 2026-11-19<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class FacilitatorVerdictParser {

	private static final Logger log = Tracing.createLoggerFor(FacilitatorVerdictParser.class);

	/** A second JSON value after the object refuses the reply: "{forged} text {real}" never parses */
	private static final ObjectMapper MAPPER = JsonMapper.builder()
			.enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
			.build();

	private FacilitatorVerdictParser() {
		//
	}

	/**
	 * @param modelText The raw text of the model, with or without code fence,
	 *        reasoning block or text around the JSON
	 * @return The verdict, the fallback verdict when the text has no valid
	 *         verdict. Never <code>null</code>.
	 */
	public static FacilitatorVerdict parse(String modelText) {
		try {
			Optional<String> json = AiReplyCleaner.extractJsonObject(modelText);
			if (json.isEmpty()) {
				CommTrainerEvaluationParser.logParseFailure(log, "Facilitator verdict without JSON object", modelText, null);
				return FacilitatorVerdict.fallback();
			}

			JsonNode root = MAPPER.readTree(json.get());
			if (root == null || !root.isObject()) {
				CommTrainerEvaluationParser.logParseFailure(log, "Facilitator verdict is not a JSON object", modelText, null);
				return FacilitatorVerdict.fallback();
			}

			Verdict verdict = toEnum(Verdict.class, root.get("verdict"));
			if (verdict == null) {
				CommTrainerEvaluationParser.logParseFailure(log, "Facilitator verdict with missing or unknown verdict", modelText, null);
				return FacilitatorVerdict.fallback();
			}

			Reason reason = toEnum(Reason.class, root.get("reason"));
			if (reason == null) {
				if (verdict == Verdict.HINT) {
					CommTrainerEvaluationParser.logParseFailure(log, "Facilitator hint with missing or unknown reason, use DEVIATION", modelText, null);
					reason = Reason.DEVIATION;
				} else {
					reason = Reason.NONE;
				}
			}

			return new FacilitatorVerdict(verdict, reason, text(root, "criterion"),
					text(root, "explanation"), text(root, "hint"));
		} catch (JsonProcessingException e) {
			CommTrainerEvaluationParser.logParseFailure(log, "Facilitator verdict with malformed JSON", modelText, null);
			return FacilitatorVerdict.fallback();
		} catch (Exception e) {
			CommTrainerEvaluationParser.logParseFailure(log, "Facilitator verdict cannot be parsed", modelText, e);
			return FacilitatorVerdict.fallback();
		}
	}

	private static <E extends Enum<E>> E toEnum(Class<E> type, JsonNode node) {
		if (node == null || !node.isTextual()) {
			return null;
		}
		String value = node.textValue().trim().toUpperCase(Locale.ROOT)
				.replace('-', '_').replace(' ', '_');
		for (E constant : type.getEnumConstants()) {
			if (constant.name().equals(value)) {
				return constant;
			}
		}
		return null;
	}

	/**
	 * The JSON text may contain an escaped sharp s or dash that only appears
	 * after the parsing, thus the Swiss spelling and the dash removal apply
	 * again on each value.
	 */
	private static String text(JsonNode root, String field) {
		JsonNode node = root.get(field);
		if (node == null || node.isNull() || !node.isValueNode()) {
			return "";
		}
		return MarkupFilter.removeMarkup(AiReplyCleaner.noDashes(AiReplyCleaner.swissSpelling(node.asText()))).trim();
	}
}
