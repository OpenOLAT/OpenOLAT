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
package org.olat.core.commons.services.ai.conversation.manager;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

/**
 *
 * Initial date: 2026-11-19<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class AiReplyCleanerTest {

	@Test
	public void stripReasoning_removesThinkBlock() {
		assertThat(AiReplyCleaner.stripReasoning("<think>abc</think>\nHallo")).isEqualTo("Hallo");
	}

	@Test
	public void stripReasoning_multiLineUpperCaseLeadingBlock_laterBlockKept() {
		// only a block at the start is reasoning, a later block is text
		assertThat(AiReplyCleaner.stripReasoning("<THINK>Zeile 1\nZeile 2</Think> Hallo <think>x</think>Welt"))
			.isEqualTo("Hallo <think>x</think>Welt");
	}

	@Test
	public void stripReasoning_twoLeadingBlocks() {
		assertThat(AiReplyCleaner.stripReasoning("  <think>a</think>\n<THINK>b</THINK> Hallo")).isEqualTo("Hallo");
	}

	@Test
	public void extractJsonObject_openAndCloseTagInTwoQuotes_keepsJson() throws Exception {
		// the Learner typed <think> in one turn and </think> in a later one, the evaluation quotes both
		String json = "{\"criteria\":[{\"quote\":\"<think> ich\"},{\"quote\":\"gut </think>\"}],\"summary\":\"s\"}";
		assertThat(AiReplyCleaner.extractJsonObject(json)).contains(json);
		assertThat(new ObjectMapper().readTree(AiReplyCleaner.extractJsonObject(json).get()).get("criteria").size())
			.isEqualTo(2);
	}

	@Test
	public void stripReasoning_braceInReasoningBeforeLoneClosingTag_cutsReasoning() {
		assertThat(AiReplyCleaner.stripReasoning("Ich gebe {verdict: hint} aus.</think>Hallo")).isEqualTo("Hallo");
		assertThat(AiReplyCleaner.extractJsonObject("Format {\"verdict\":...} pr\u00FCfen</think>\n{\"verdict\":\"hint\"}"))
			.contains("{\"verdict\":\"hint\"}");
	}

	@Test
	public void stripReasoning_closingTagInsideJsonObject_keepsText() {
		String json = "{\"a\":{\"b\":1},\"quote\":\"x </think> y\"}";
		assertThat(AiReplyCleaner.stripReasoning(json)).isEqualTo(json);
	}

	@Test
	public void stripReasoning_closingTagOnly() {
		assertThat(AiReplyCleaner.stripReasoning("abc</think>Hallo")).isEqualTo("Hallo");
	}

	@Test
	public void stripReasoning_unclosedOpeningTag_cutsToEnd() {
		assertThat(AiReplyCleaner.stripReasoning("<think>nur Gedanken")).isEmpty();
		assertThat(AiReplyCleaner.stripReasoning("  <THINK>ich denke noch\nweiter")).isEmpty();
		assertThat(AiReplyCleaner.stripReasoning("<think>a</think> <think>offen")).isEmpty();
	}

	@Test
	public void stripReasoning_unclosedOpeningTagLater_keepsText() {
		assertThat(AiReplyCleaner.stripReasoning("Hallo <THINK> x")).isEqualTo("Hallo <THINK> x");
	}

	@Test
	public void extractJsonObject_openingTagInValue_keepsJson() throws Exception {
		String json = "{\"quote\":\"<think> ok\"}";
		assertThat(AiReplyCleaner.extractJsonObject(json)).contains(json);
		assertThat(new ObjectMapper().readTree(AiReplyCleaner.extractJsonObject(json).get()).get("quote").textValue())
			.isEqualTo("<think> ok");
	}

	@Test
	public void extractJsonObject_closingTagInValue_keepsJson() throws Exception {
		String json = "{\"quote\":\"a </think> b\"}";
		assertThat(AiReplyCleaner.extractJsonObject(json)).contains(json);
		assertThat(new ObjectMapper().readTree(AiReplyCleaner.extractJsonObject(json).get()).get("quote").textValue())
			.isEqualTo("a </think> b");
	}

	@Test
	public void noDashes_spacedDashBecomesComma() {
		String enDash = String.valueOf((char)0x2013);
		String emDash = String.valueOf((char)0x2014);
		assertThat(AiReplyCleaner.noDashes("eine klare Antwort " + enDash + " nicht erst im Brief"))
				.isEqualTo("eine klare Antwort, nicht erst im Brief");
		assertThat(AiReplyCleaner.noDashes("Ja, " + emDash + " genau")).isEqualTo("Ja, genau");
	}

	@Test
	public void noDashes_unspacedDashBecomesHyphen() {
		assertThat(AiReplyCleaner.noDashes("Montag" + (char)0x2013 + "Freitag")).isEqualTo("Montag-Freitag");
		assertThat(AiReplyCleaner.noDashes(null)).isEmpty();
	}

	@Test
	public void clean_removesDashes() {
		assertThat(AiReplyCleaner.clean("Gut " + (char)0x2013 + " danke")).isEqualTo("Gut, danke");
	}

	@Test
	public void swissSpelling_replacesCapitalSharpS() {
		assertThat(AiReplyCleaner.swissSpelling("GRO" + (char)0x1E9E)).isEqualTo("GROSS");
	}

	@Test
	public void stripReasoning_noTag_keepsTextTrimmed() {
		assertThat(AiReplyCleaner.stripReasoning("  Hallo  ")).isEqualTo("Hallo");
	}

	@Test
	public void stripReasoning_null_returnsEmpty() {
		assertThat(AiReplyCleaner.stripReasoning(null)).isEmpty();
	}

	@Test
	public void swissSpelling_replacesSharpS() {
		assertThat(AiReplyCleaner.swissSpelling("Ma\u00DFnahmen, gro\u00DF")).isEqualTo("Massnahmen, gross");
	}

	@Test
	public void swissSpelling_null_returnsEmpty() {
		assertThat(AiReplyCleaner.swissSpelling(null)).isEmpty();
	}

	@Test
	public void clean_stripsAndReplaces() {
		assertThat(AiReplyCleaner.clean("<think>x</think> hei\u00DFt")).isEqualTo("heisst");
	}

	@Test
	public void extractJsonObject_fencedJson() {
		assertThat(AiReplyCleaner.extractJsonObject("```json\n{\"verdict\":\"hint\"}\n```")).contains("{\"verdict\":\"hint\"}");
	}

	@Test
	public void extractJsonObject_textAroundJson() {
		assertThat(AiReplyCleaner.extractJsonObject("Hier: {\"a\":1} Ende")).contains("{\"a\":1}");
	}

	@Test
	public void extractJsonObject_noBrace_returnsEmpty() {
		assertThat(AiReplyCleaner.extractJsonObject("kein JSON")).isEmpty();
	}

	@Test
	public void extractJsonObject_closingBraceBeforeOpening_returnsEmpty() {
		assertThat(AiReplyCleaner.extractJsonObject("} und {")).isEmpty();
	}

	@Test
	public void extractJsonObject_null_returnsEmpty() {
		assertThat(AiReplyCleaner.extractJsonObject(null)).isEmpty();
	}

	@Test
	public void stripEmailHeaderLines_removesHeadersAtTheStartOnly() {
		assertThat(AiReplyCleaner.stripEmailHeaderLines("Betreff: Re: Anfrage\n\nGuten Tag\n\nGruss"))
			.isEqualTo("Guten Tag\n\nGruss");
		assertThat(AiReplyCleaner.stripEmailHeaderLines("  **Subject:** Re: X\r\nVon: Kim\nAn: Kundendienst\ncc: niemand\n\nHallo"))
			.isEqualTo("Hallo");
		// a header word later in the text and a word that only starts like a header stay
		assertThat(AiReplyCleaner.stripEmailHeaderLines("Guten Tag\n\nBetreff: Ihre Mahnung\nGruss"))
			.isEqualTo("Guten Tag\n\nBetreff: Ihre Mahnung\nGruss");
		assertThat(AiReplyCleaner.stripEmailHeaderLines("Andere Frage: wann?\nGruss")).isEqualTo("Andere Frage: wann?\nGruss");
		assertThat(AiReplyCleaner.stripEmailHeaderLines("Betreff: nur ein Kopf")).isEmpty();
		assertThat(AiReplyCleaner.stripEmailHeaderLines(null)).isEmpty();
	}

	@Test
	public void clean_removesMarkupWithoutDecodingEntities() {
		assertThat(AiReplyCleaner.clean("<think>x</think>Guten <b>Tag</b>, 3 < 5. &lt;i&gt;")).isEqualTo("Guten Tag, 3 < 5. &lt;i&gt;");
		assertThat(AiReplyCleaner.clean("Gr\u00FCsse \uD83D\uDE00")).isEqualTo("Gr\u00FCsse \uD83D\uDE00");
	}

	@Test
	public void extractJsonObject_keepsTheTagsOfTheValues() {
		// the parser removes the markup of each value, the JSON stays as the model wrote it
		String json = "{\"hint\":\"<b>Fragen</b> Sie nach.\"}";
		assertThat(AiReplyCleaner.extractJsonObject(json)).contains(json);
	}
}
