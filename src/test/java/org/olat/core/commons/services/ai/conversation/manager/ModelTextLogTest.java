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
package org.olat.core.commons.services.ai.conversation.manager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.when;

import java.util.Arrays;

import org.apache.logging.log4j.Logger;
import org.junit.Test;
import org.mockito.invocation.Invocation;

/**
 * M-9 of the security check of 1 Dec 2026: no log line holds a model text,
 * at no level.
 *
 * Initial date: 1 Dec 2026<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class ModelTextLogTest {

	private static final String SECRET = "Die Lernperson schrieb geheim";

	@Test
	public void toLogText_lengthOnly() {
		String text = "<think>x</think>{\"summary\": \"" + SECRET + "\"}";

		String logText = ModelTextLog.toLogText(text);

		assertThat(logText).doesNotContain("geheim").doesNotContain("summary").contains(Integer.toString(text.length()));
		assertThat(ModelTextLog.toLogText(null)).isNotNull();
	}

	@Test
	public void logParseFailure_noTextAtAnyLevel() {
		Logger logger = mock(Logger.class);
		when(logger.isDebugEnabled()).thenReturn(Boolean.TRUE);
		when(logger.isTraceEnabled()).thenReturn(Boolean.TRUE);

		ModelTextLog.logParseFailure(logger, "Verdict cannot be parsed", "{\"hint\": \"" + SECRET + "\"}",
				new IllegalStateException("Unexpected character in " + SECRET));

		assertThat(mockingDetails(logger).getInvocations()).isNotEmpty();
		for (Invocation invocation : mockingDetails(logger).getInvocations()) {
			for (Object argument : invocation.getArguments()) {
				String value = argument instanceof Object[] array ? Arrays.deepToString(array) : String.valueOf(argument);
				assertThat(value).as(invocation.toString()).doesNotContain("geheim");
			}
		}
	}
}
