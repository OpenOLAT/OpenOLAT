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
package org.olat.modules.commtrainer.communicationmodel;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;

import org.junit.Test;
import org.olat.test.OlatTestCase;

/**
 * The texts of the communication models with the i18n manager of OpenOlat:
 * the criteria and the instruction names have no fallback to another
 * language, the user interface has.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommunicationModelTextsTest extends OlatTestCase {

	@Test
	public void text_noFallback() {
		assertThat(CommunicationModelTexts.text("ActiveListening.name", "de")).isEqualTo("Aktives Zuh\u00F6ren (Rogers)");
		assertThat(CommunicationModelTexts.text("ActiveListening.name", "en")).isEqualTo("Active listening (Rogers)");
		assertThat(CommunicationModelTexts.text("ActiveListening.name", "fr")).isNull();
		assertThat(CommunicationModelTexts.text("ActiveListening.unknown", "de")).isNull();
		assertThat(CommunicationModelTexts.text("ActiveListening.name", "xx")).isNull();
	}

	@Test
	public void criteria_noFallback() {
		ActiveListeningModel model = new ActiveListeningModel();
		assertThat(model.getCriteria("de")).hasSize(6);
		assertThat(model.getCriteria("en")).hasSize(6);
		assertThat(model.getCriteria("fr")).isEmpty();
		assertThat(model.getInstructionName("fr")).isEmpty();
	}

	@Test
	public void name_userInterfaceWithFallback() {
		ActiveListeningModel model = new ActiveListeningModel();
		assertThat(model.getName(Locale.GERMAN)).isEqualTo("Aktives Zuh\u00F6ren (Rogers)");
		assertThat(model.getName(Locale.FRENCH)).isNotBlank().isNotEqualTo("ActiveListening.name");
	}
}
