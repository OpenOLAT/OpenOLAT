/**
 * <a href="https://www.openolat.org">
 * OpenOlat - Online Learning and Training</a><br>
 * <p>
 * Licensed under the Apache License, Version 2.0 (the "License"); <br>
 * you may not use this file except in compliance with the License.<br>
 * You may obtain a copy of the License at the
 * <a href="https://www.apache.org/licenses/LICENSE-2.0">Apache homepage</a>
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
package org.olat.core.commons.services.ai.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Properties;

import org.junit.Test;
import org.olat.core.commons.services.ai.conversation.manager.ConversationAiException;

/**
 * The parts of the tests of the administration that need no provider and no
 * Spring context: the bundled recording, the error text without a provider
 * message, the stored model or voice of a speech feature that the provider
 * does not list, and the texts in English and German.
 *
 * Initial date: 2026-12-17<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class AiLiveTestControllerTest {

	private static final String SECRET = "SECRET-PROVIDER-TEXT";

	@Test
	public void speechSampleIsOnTheClassPath() {
		byte[] sample = AiLiveTestController.loadSample();
		assertThat(sample).isNotNull();
		assertThat(sample.length).isBetween(10_000, 200_000);
		// an MP3 file with an ID3 tag
		assertThat(new String(sample, 0, 3, StandardCharsets.ISO_8859_1)).isEqualTo("ID3");
	}

	@Test
	public void conversationTestHasFewShortTurns() {
		assertThat(AiLiveTestController.COMM_TRAINER_LEARNER_TURNS).hasSize(3);
		assertThat(AiLiveTestController.COMM_TRAINER_MAX_OUTPUT_TOKENS).isLessThanOrEqualTo(1000);
	}

	@Test
	public void describeNamesClassesNeverTheMessage() {
		ConversationAiException e = new ConversationAiException("Administration test call failed",
				new IllegalStateException(SECRET));
		assertThat(AiLiveTestController.describe(e))
			.isEqualTo("ConversationAiException, IllegalStateException")
			.doesNotContain(SECRET);
	}

	@Test
	public void storedValueOutsideTheListGoesToSpecifyModel() {
		List<String> listed = List.of("gpt-4o-mini", "whisper-1");

		// not in the list of its provider: the free-text element takes it
		assertThat(AiFeaturesAdminController.customValue(listed, "Generic_1", "Generic_1", "voxtral"))
			.isEqualTo("voxtral");
		// in the list, of another provider, or no stored value: the list decides
		assertThat(AiFeaturesAdminController.customValue(listed, "Generic_1", "Generic_1", "whisper-1")).isNull();
		assertThat(AiFeaturesAdminController.customValue(listed, "Generic_2", "Generic_1", "voxtral")).isNull();
		assertThat(AiFeaturesAdminController.customValue(listed, "Generic_1", "Generic_1", " ")).isNull();
	}

	@Test
	public void textsInEnglishAndGerman() throws IOException {
		List<String> keys = List.of("ai.feature.test", "ai.feature.speech.model.list.help",
				"ai.feature.text-to-speech.voice.list.help", "ai.live.test.comm-trainer.title",
				"ai.live.test.speech-to-text.title", "ai.live.test.text-to-speech.title", "ai.live.test.provider",
				"ai.live.test.voice", "ai.live.test.instruction", "ai.live.test.conversation", "ai.live.test.learner",
				"ai.live.test.reply", "ai.live.test.reply.empty", "ai.live.test.millis", "ai.live.test.sample",
				"ai.live.test.transcript", "ai.live.test.sentence", "ai.live.test.tts.sentence", "ai.live.test.audio",
				"ai.live.test.audio.info", "ai.live.test.running", "ai.live.test.call.time", "ai.live.test.total.time",
				"ai.live.test.error.failed", "ai.live.test.error.busy", "ai.live.test.error.empty.reply",
				"ai.live.test.error.timeout", "ai.live.test.error.sample");
		for (String lang : List.of("en", "de")) {
			Properties props = load(lang);
			for (String key : keys) {
				assertThat(props.getProperty(key)).as(lang + ": " + key).isNotBlank();
				assertThat(props.getProperty(key)).as(lang + ": " + key).doesNotContain("\u2014").doesNotContain("\u00DF");
			}
		}
	}

	private static Properties load(String lang) throws IOException {
		Properties props = new Properties();
		try (InputStream in = AiLiveTestControllerTest.class
				.getResourceAsStream("/org/olat/core/commons/services/ai/ui/_i18n/LocalStrings_" + lang + ".properties")) {
			assertThat(in).as(lang).isNotNull();
			props.load(in);
		}
		return props;
	}
}
