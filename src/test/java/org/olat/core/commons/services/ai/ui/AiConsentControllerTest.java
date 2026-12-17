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
import java.util.List;
import java.util.Properties;

import org.junit.Test;
import org.olat.core.commons.services.ai.AiFeature;

/**
 * The texts of the consent dialog per AI feature: the essay correction keeps
 * its keys, every other feature has its own. No Spring context.
 *
 * Initial date: 15 Dec 2026<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class AiConsentControllerTest {

	@Test
	public void consentKey_essayKeepsItsKeys() {
		assertThat(AiConsentController.consentKey(AiFeature.EssayGrading, "title")).isEqualTo("ai.consent.title");
		assertThat(AiConsentController.consentKey(AiFeature.EssayGrading, "default.on")).isEqualTo("ai.consent.default.on");
		assertThat(AiConsentController.consentKey(AiFeature.CommTrainer, "title")).isEqualTo("ai.consent.comm-trainer.title");
		assertThat(AiConsentController.consentKey(AiFeature.CommTrainer, "text")).isEqualTo("ai.consent.comm-trainer.text");
	}

	/**
	 * The dialog of the Communication Trainer and its entry in the AI
	 * settings have their texts in German and in English.
	 */
	@Test
	public void commTrainerTexts_inBothLanguages() throws IOException {
		for (String language : List.of("de", "en")) {
			Properties bundle = new Properties();
			try (InputStream in = AiConsentController.class.getResourceAsStream("_i18n/LocalStrings_" + language + ".properties")) {
				bundle.load(in);
			}
			for (String suffix : List.of("title", "text", "default.on", "default.off")) {
				String key = AiConsentController.consentKey(AiFeature.CommTrainer, suffix);
				assertThat(bundle.getProperty(key)).as(language + ": " + key).isNotBlank();
			}
			assertThat(bundle.getProperty("ai.feature.comm-trainer.user")).as(language).isNotBlank();
			assertThat(bundle.getProperty("ai.feature.comm-trainer.desc")).as(language).isNotBlank();
			assertThat(bundle.getProperty("ai.optout.commtrainer.note")).as(language).isNotBlank();
		}
	}
}
