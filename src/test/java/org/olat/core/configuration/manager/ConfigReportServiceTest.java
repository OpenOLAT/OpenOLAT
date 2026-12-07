/**
 * <a href="https://www.openolat.org">
 * OpenOLAT - Online Learning and Training</a><br>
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
package org.olat.core.configuration.manager;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Properties;

import org.junit.After;
import org.junit.Test;
import org.olat.core.configuration.manager.ConfigReportService.ModuleReport;
import org.olat.core.configuration.manager.ConfigReportService.Parameter;
import org.olat.modules.bigbluebutton.BigBlueButtonModule;
import org.olat.test.OlatTestCase;
import org.springframework.beans.factory.annotation.Autowired;

/**
 *
 * Initial date: 4 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public class ConfigReportServiceTest extends OlatTestCase {
	
	@Autowired
	private ConfigReportService sut;
	@Autowired
	private BigBlueButtonModule bigBlueButtonModule;
	
	private Boolean groupsEnabled;
	
	@After
	public void restoreGroups() {
		if (groupsEnabled != null) {
			bigBlueButtonModule.setGroupsEnabled(groupsEnabled.booleanValue());
		}
	}
	
	@Test
	public void shouldReportModules() {
		List<ModuleReport> modules = sut.getReport().modules();
		
		assertThat(modules).extracting(ModuleReport::module)
				.contains("bigbluebutton")
				.isSorted()
				.doesNotHaveDuplicates()
				.doesNotContain("metrics");
		assertThat(modules).extracting(ModuleReport::className)
				.noneMatch(className -> className.contains("$$"));
		assertThat(bigBlueButton().className()).isEqualTo(BigBlueButtonModule.class.getName());
		assertThat(bigBlueButton().enabled()).isEqualTo(bigBlueButtonModule.isEnabled());
	}
	
	@Test
	public void shouldReportBigBlueButtonParameters() {
		assertThat(bigBlueButton().parameters()).extracting(Parameter::key).contains(
				"vc.bigbluebutton.groups",
				"vc.bigbluebutton.courses",
				"vc.bigbluebutton.appointments",
				"vc.bigbluebutton.lectures",
				"vc.bigbluebutton.chat.exams",
				"vc.bigbluebutton.permanent.meeting",
				"vc.bigbluebutton.adhoc.meeting",
				"vc.bigbluebutton.recordings.permanent",
				"vc.bigbluebutton.meeting.deletion.days",
				"vc.bigbluebutton.recording.handler.id");
				
		Parameter groups = parameter("vc.bigbluebutton.groups");
		assertThat(groups.type()).isEqualTo("boolean");
		assertThat(groups.defaultValue()).isEqualTo(Boolean.TRUE);
		
		Parameter deletionDays = parameter("vc.bigbluebutton.meeting.deletion.days");
		assertThat(deletionDays.type()).isEqualTo("integer");
		assertThat(deletionDays.defaultValue()).isNull();
		
		assertThat(parameter("vc.bigbluebutton.permanent.meeting").defaultValue()).isEqualTo(Boolean.FALSE);
		assertThat(parameter("vc.bigbluebutton.recording.handler.id").defaultValue()).isEqualTo("native");
	}
	
	@Test
	public void shouldResolveDefault() {
		Properties shipped = new Properties();
		shipped.setProperty("foo.host", "example.org");
		shipped.setProperty("foo.url", "https://${foo.host}/x");
		shipped.setProperty("foo.days", "30");
		
		assertThat(ConfigReportService.getDefault("${foo.url}", String.class, shipped)).isEqualTo("https://example.org/x");
		assertThat(ConfigReportService.getDefault("${foo.days:7}", Integer.class, shipped)).isEqualTo(30L);
		assertThat(ConfigReportService.getDefault("${foo.missing:7}", Integer.class, shipped)).isEqualTo(7L);
		assertThat(ConfigReportService.getDefault("${foo.inline:${foo.host}}", String.class, shipped)).isEqualTo("example.org");
		assertThat(ConfigReportService.getDefault("${foo.unknown:${bar.unknown}}", String.class, shipped)).isEqualTo("${bar.unknown}");
		assertThat(ConfigReportService.getDefault("${foo.missing}", Integer.class, shipped)).isNull();
	}
	
	@Test
	public void shouldFlagChangedValue() {
		groupsEnabled = Boolean.valueOf(bigBlueButtonModule.isGroupsEnabled());
		
		bigBlueButtonModule.setGroupsEnabled(false);
		Parameter disabled = parameter("vc.bigbluebutton.groups");
		bigBlueButtonModule.setGroupsEnabled(true);
		Parameter enabled = parameter("vc.bigbluebutton.groups");
		
		assertThat(disabled.value()).isEqualTo(Boolean.FALSE);
		assertThat(disabled.changed()).isTrue();
		assertThat(enabled.value()).isEqualTo(Boolean.TRUE);
		assertThat(enabled.changed()).isFalse();
	}
	
	@Test
	public void shouldWriteJson() throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		sut.writeJson(out);
		String json = out.toString(StandardCharsets.UTF_8);
		
		assertThat(json)
				.contains("\"generated\":")
				.contains("\"version\":")
				.contains("\"module\":\"bigbluebutton\"")
				.contains("\"class\":\"org.olat.modules.bigbluebutton.BigBlueButtonModule\"")
				.contains("\"key\":\"vc.bigbluebutton.meeting.deletion.days\"")
				.contains("\"default\":null")
				.contains("\"changed\":");
	}
	
	private ModuleReport bigBlueButton() {
		return sut.getReport().modules().stream()
				.filter(module -> "bigbluebutton".equals(module.module()))
				.findFirst()
				.orElseThrow();
	}
	
	private Parameter parameter(String key) {
		return bigBlueButton().parameters().stream()
				.filter(parameter -> key.equals(parameter.key()))
				.findFirst()
				.orElseThrow();
	}
}
