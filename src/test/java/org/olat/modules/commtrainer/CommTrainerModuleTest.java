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
package org.olat.modules.commtrainer;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.olat.modules.commtrainer.communicationmodel.ActiveListeningModel;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModel;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModels;
import org.olat.modules.commtrainer.communicationmodel.CustomCommunicationModel;
import org.olat.modules.commtrainer.communicationmodel.NonviolentCommunicationModel;
import org.olat.modules.commtrainer.manager.CommTrainerInputValidator.Limits;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.test.OlatTestCase;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The limits, the languages and the communication models of the
 * Communication Trainer in the administration.
 *
 * Initial date: 2026-12-01<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerModuleTest extends OlatTestCase {

	@Autowired
	private CommTrainerModule module;
	@Autowired
	private CommunicationModels communicationModels;

	private int[] saved;
	private List<String> savedLanguages;
	private List<String> savedModels;

	@Before
	public void save() {
		saved = new int[] { module.getMaxCharsChat(), module.getMaxCharsEmail(), module.getMaxLearnerTurns(),
				module.getMaxConversationsPerDay(), module.getMaxConversationsPerDayInstance(), module.getMaxRetries() };
		savedLanguages = module.getLanguages();
		savedModels = module.getModelKeys();
	}

	@After
	public void restore() {
		module.setMaxCharsChat(saved[0]);
		module.setMaxCharsEmail(saved[1]);
		module.setMaxLearnerTurns(saved[2]);
		module.setMaxConversationsPerDay(saved[3]);
		module.setMaxConversationsPerDayInstance(saved[4]);
		module.setMaxRetries(saved[5]);
		module.setLanguages(savedLanguages);
		module.setModelKeys(savedModels);
	}

	@Test
	public void defaults() {
		assertThat(CommTrainerModule.DEFAULT_MAX_LEARNER_TURNS).isEqualTo(15);
	}

	@Test
	public void settersPersistAndApplyAtOnce() {
		module.setMaxCharsChat(1500);
		module.setMaxCharsEmail(2500);
		module.setMaxLearnerTurns(8);
		module.setMaxConversationsPerDay(0);
		module.setMaxConversationsPerDayInstance(200);
		module.setMaxRetries(0);

		assertThat(module.getMaxCharsChat()).isEqualTo(1500);
		assertThat(module.getMaxCharsEmail()).isEqualTo(2500);
		assertThat(module.getMaxLearnerTurns()).isEqualTo(8);
		assertThat(module.getMaxConversationsPerDay()).isZero();
		assertThat(module.getMaxConversationsPerDayInstance()).isEqualTo(200);
		assertThat(module.getMaxRetries()).isZero();

		Limits chat = module.getLimits(CommTrainerMedium.CHAT);
		assertThat(chat.maxTextLength()).isEqualTo(1500);
		Limits email = module.getLimits(CommTrainerMedium.EMAIL);
		assertThat(email.maxTextLength()).isEqualTo(2500);
	}

	@Test
	public void rejectsValuesOutOfRange() {
		module.setMaxCharsChat(1500);
		module.setMaxCharsChat(0);
		assertThat(module.getMaxCharsChat()).isEqualTo(1500);
		module.setMaxCharsEmail(-1);
		assertThat(module.getMaxCharsEmail()).isEqualTo(saved[1]);
		module.setMaxLearnerTurns(0);
		assertThat(module.getMaxLearnerTurns()).isEqualTo(saved[2]);
		module.setMaxConversationsPerDay(-1);
		assertThat(module.getMaxConversationsPerDay()).isEqualTo(saved[3]);
		module.setMaxConversationsPerDayInstance(-5);
		assertThat(module.getMaxConversationsPerDayInstance()).isEqualTo(saved[4]);
		module.setMaxRetries(-1);
		assertThat(module.getMaxRetries()).isEqualTo(saved[5]);
	}

	@Test
	public void languagesAndModels_defaults() {
		assertThat(module.getLanguages()).containsExactly("de");
		assertThat(module.getModelKeys()).containsExactlyElementsOf(CommunicationModels.BUILT_IN_KEYS);
		assertThat(communicationModels.getModels()).extracting(CommunicationModel::getKey)
				.containsExactlyElementsOf(CommunicationModels.BUILT_IN_KEYS);
	}

	@Test
	public void setLanguages_keepsOrder() {
		assertThat(module.setLanguages(List.of("en", "de", "fr"))).isTrue();
		assertThat(module.getLanguages()).containsExactly("en", "de", "fr");
	}

	@Test
	public void setLanguages_rejectsInvalidLists() {
		assertThat(module.setLanguages(List.of("de"))).isTrue();
		List<String> twentyOne = new ArrayList<>();
		for (char c = 'a'; c < 'a' + 21; c++) {
			twentyOne.add("a" + c);
		}
		List<List<String>> invalid = List.of(List.of(), List.of("DE"), List.of("deu"), List.of("d"), List.of("de", "de"),
				List.of("de-CH"), List.of(" de"), Collections.singletonList(null), twentyOne);
		for (List<String> codes : invalid) {
			assertThat(module.setLanguages(codes)).as(String.valueOf(codes)).isFalse();
			assertThat(module.getLanguages()).containsExactly("de");
		}
		assertThat(module.setLanguages(null)).isFalse();
		assertThat(module.setLanguages(twentyOne.subList(0, 20))).isTrue();
		assertThat(module.getLanguages()).hasSize(20);
	}

	@Test
	public void setModelKeys_rejectsInvalidLists() {
		assertThat(module.setModelKeys(List.of(ActiveListeningModel.KEY))).isTrue();
		for (List<String> keys : List.of(List.<String>of(), List.of("active.listening"),
				List.of(ActiveListeningModel.KEY, ActiveListeningModel.KEY))) {
			assertThat(module.setModelKeys(keys)).as(String.valueOf(keys)).isFalse();
			assertThat(module.getModelKeys()).containsExactly(ActiveListeningModel.KEY);
		}
		assertThat(module.setModelKeys(null)).isFalse();
	}

	/**
	 * The registry drops an unknown key and keeps at least one model. The
	 * enabled models follow the order of the registry.
	 */
	@Test
	public void setEnabledModels_dropsUnknownKeys() {
		assertThat(communicationModels.setEnabledModels(List.of(CustomCommunicationModel.KEY, "Harvard",
				NonviolentCommunicationModel.KEY))).isTrue();
		assertThat(module.getModelKeys()).containsExactlyInAnyOrder(CustomCommunicationModel.KEY,
				NonviolentCommunicationModel.KEY);
		assertThat(communicationModels.getEnabledModels()).extracting(CommunicationModel::getKey)
				.containsExactly(NonviolentCommunicationModel.KEY, CustomCommunicationModel.KEY);

		assertThat(communicationModels.setEnabledModels(List.of("Harvard"))).isFalse();
		assertThat(communicationModels.getEnabledModelKeys())
				.containsExactly(NonviolentCommunicationModel.KEY, CustomCommunicationModel.KEY);
	}
}
