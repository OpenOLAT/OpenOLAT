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
package org.olat.modules.commtrainer.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.io.StringWriter;
import java.net.URISyntaxException;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.apache.velocity.VelocityContext;
import org.apache.velocity.app.VelocityEngine;
import org.apache.velocity.runtime.RuntimeConstants;
import org.apache.velocity.runtime.resource.loader.ClasspathResourceLoader;
import org.junit.Test;
import org.slf4j.Marker;
import org.slf4j.event.Level;
import org.slf4j.helpers.LegacyAbstractLogger;
import org.slf4j.helpers.MessageFormatter;

/**
 * At the server start <code>VelocityTemplatesPreWarm</code> renders every
 * template with an empty context. A comparison with a <code>null</code>
 * side logs an error there; every template of the Communication Trainer
 * renders without one.
 *
 * Initial date: 2026-12-09<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerTemplatesPreWarmTest {

	private static final String CONTENT = "/org/olat/modules/commtrainer/ui/_content/";
	/** The templates of the course element in the course */
	private static final String COURSE_CONTENT = "/org/olat/course/nodes/commtrainer/ui/_content/";

	@Test
	public void everyTemplate_rendersWithAnEmptyContextWithoutError() throws URISyntaxException {
		ErrorLogger errors = new ErrorLogger();
		VelocityEngine engine = new VelocityEngine();
		engine.setProperty(RuntimeConstants.RESOURCE_LOADERS, "classpath");
		engine.setProperty("resource.loader.classpath.class", ClasspathResourceLoader.class.getName());
		engine.setProperty(RuntimeConstants.RUNTIME_LOG_INSTANCE, errors);
		engine.init();

		File[] templates = templates(CONTENT);
		assertThat(templates).hasSizeGreaterThan(10);
		for (File template : templates) {
			engine.mergeTemplate(CONTENT + template.getName(), "UTF-8", new VelocityContext(), new StringWriter());
		}
		File[] courseTemplates = templates(COURSE_CONTENT);
		assertThat(courseTemplates).isNotEmpty();
		for (File template : courseTemplates) {
			engine.mergeTemplate(COURSE_CONTENT + template.getName(), "UTF-8", new VelocityContext(), new StringWriter());
		}
		assertThat(errors.messages).isEmpty();
	}

	private static File[] templates(String content) throws URISyntaxException {
		URL folder = CommTrainerTemplatesPreWarmTest.class.getResource(content);
		assertThat(folder).isNotNull();
		File[] templates = new File(folder.toURI()).listFiles(file -> file.getName().endsWith(".html"));
		assertThat(templates).isNotNull();
		Arrays.sort(templates);
		return templates;
	}

	/**
	 * Collects the errors of the engine.
	 */
	private static class ErrorLogger extends LegacyAbstractLogger {

		private static final long serialVersionUID = 4210493355261431021L;
		private final transient List<String> messages = new ArrayList<>();

		@Override
		protected String getFullyQualifiedCallerName() {
			return null;
		}

		@Override
		protected void handleNormalizedLoggingCall(Level level, Marker marker, String messagePattern, Object[] arguments,
				Throwable throwable) {
			if (level == Level.ERROR) {
				messages.add(MessageFormatter.basicArrayFormat(messagePattern, arguments));
			}
		}

		@Override
		public boolean isTraceEnabled() {
			return false;
		}

		@Override
		public boolean isDebugEnabled() {
			return false;
		}

		@Override
		public boolean isInfoEnabled() {
			return false;
		}

		@Override
		public boolean isWarnEnabled() {
			return false;
		}

		@Override
		public boolean isErrorEnabled() {
			return true;
		}
	}
}
