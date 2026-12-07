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

import java.util.List;

import org.junit.Test;
import org.olat.core.CoreSpringFactory;
import org.olat.core.configuration.AbstractSpringModule;
import org.olat.core.configuration.ConfigExport;
import org.olat.modules.bigbluebutton.BigBlueButtonModule;
import org.olat.test.OlatTestCase;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Value;

/**
 *
 * Initial date: 4 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public class ConfigExportSecretTest extends OlatTestCase {
	
	@Test
	public void shouldExportNoSecret() {
		List<String> violations = CoreSpringFactory.getBeansOfType(AbstractSpringModule.class).values().stream()
				.map(AopUtils::getTargetClass)
				.distinct()
				.flatMap(moduleClass -> ConfigReportService.findViolations(moduleClass).stream())
				.toList();
				
		assertThat(violations).isEmpty();
	}
	
	@Test
	public void shouldAllowBigBlueButtonFields() {
		assertThat(ConfigReportService.findViolations(BigBlueButtonModule.class)).isEmpty();
	}
	
	@Test
	public void shouldFindViolations() {
		assertThat(ConfigReportService.findViolations(FakeModule.class))
				.hasSize(4)
				.anyMatch(violation -> violation.contains("password") && violation.contains("foo.password"))
				.anyMatch(violation -> violation.contains("apiKey") && violation.contains("foo.api.key"))
				.anyMatch(violation -> violation.contains("clientSecret") && violation.contains("foo.url"))
				.anyMatch(violation -> violation.contains("withoutValue") && violation.contains("no @Value"))
				.noneMatch(violation -> violation.contains("password.max.age"));
	}
	
	@SuppressWarnings("unused")
	private static class FakeModule {
		
		@ConfigExport
		@Value("${foo.password}")
		private String password;
		@ConfigExport
		@Value("${foo.api.key:}")
		private String apiKey;
		@ConfigExport
		@Value("${foo.url}")
		private String clientSecret;
		@ConfigExport
		@Value("${password.max.age:90}")
		private int passwordMaxAge;
		@ConfigExport
		private String withoutValue;
	}
}
