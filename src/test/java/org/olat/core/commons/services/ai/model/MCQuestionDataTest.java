/**
 * <a href="https://www.openolat.org">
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
package org.olat.core.commons.services.ai.model;

import org.junit.Assert;
import org.junit.Test;

import dev.langchain4j.internal.Json;

/**
 * The model may add fields that MCQuestionData does not know, e.g. the Bloom
 * level when the prompt asks for Bloom levels. The parser must ignore them
 * instead of failing the whole MC response (OO-10071).
 *
 * Initial date: 3 Dec 2026<br>
 * @author gnaegi, gnaegi@frentix.com, https://www.frentix.com
 */
public class MCQuestionDataTest {

	@Test
	public void parseIgnoresUnknownFields() {
		// Shape of a real response that failed with "Failed to parse". Json is
		// the codec the LangChain4j output parser uses for POJOs.
		String json = """
				{"title":"Verdunstung im Wasserkreislauf","topic":"Verdunstung","subject":"Geographie",\
				"keywords":"Wasserkreislauf, Verdunstung","question":"Welche Prozesse tragen zur Verdunstung bei?",\
				"correctAnswers":[{"text":"Die Sonne erwärmt das Wasser.","feedback":"","confidence":"high"}],\
				"wrongAnswers":[{"text":"Der Wind trägt Wasserdampf in die Wolken.","feedback":"Der Wind transportiert Wolken."}],\
				"Bloom":"UNDERSTAND"}""";

		MCQuestionData data = Json.fromJson(json, MCQuestionData.class);

		Assert.assertEquals("Welche Prozesse tragen zur Verdunstung bei?", data.getQuestion());
		Assert.assertEquals(1, data.getCorrectAnswers().size());
		Assert.assertEquals(1, data.getWrongAnswers().size());
	}
}
