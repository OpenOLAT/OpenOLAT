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
package org.olat.core.commons.services.metrics.manager;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.olat.core.commons.services.metrics.MetricsModule;
import org.olat.core.dispatcher.Dispatcher;
import org.olat.core.dispatcher.DispatcherModule;
import org.olat.test.OlatTestCase;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

/**
 *
 * Initial date: 3 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public class MetricsDispatcherTest extends OlatTestCase {
	
	@Autowired
	private DispatcherModule dispatcherModule;
	@Autowired
	private MetricsModule metricsModule;
	
	private Object enabled;
	private Object configEnabled;
	
	@Before
	public void saveModule() {
		enabled = ReflectionTestUtils.getField(metricsModule, "enabled");
		configEnabled = ReflectionTestUtils.getField(metricsModule, "configEnabled");
	}
	
	@After
	public void restoreModule() {
		ReflectionTestUtils.setField(metricsModule, "enabled", enabled);
		ReflectionTestUtils.setField(metricsModule, "configEnabled", configEnabled);
		metricsModule.init();
	}
	
	@Test
	public void shouldBeRegisteredWithoutSession() {
		assertThat(dispatcher()).isInstanceOf(MetricsDispatcher.class);
		assertThat(dispatcherModule.getDispatchers().get("/metrics/")).isSameAs(dispatcher());
		assertThat(dispatcher().isSessionRequired()).isFalse();
	}
	
	@Test
	public void shouldBeDisabledByDefault() throws Exception {
		setEnabled(false);
		
		MockHttpServletResponse response = execute(request("/olat/metrics"));
		
		assertNotFound(response);
	}
	
	@Test
	public void shouldScrapePrometheusText() throws Exception {
		setEnabled(true);
		MockHttpServletRequest request = request("/olat/metrics");
		
		MockHttpServletResponse response = execute(request);
		
		assertThat(response.getStatus()).isEqualTo(200);
		assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
		assertThat(response.getContentType()).startsWith("text/plain; version=0.0.4");
		assertThat(response.getContentAsString())
				.contains("# TYPE openolat_build_info gauge")
				.contains("jvm_memory_used_bytes");
		assertThat(request.getSession(false)).isNull();
	}
	
	@Test
	public void shouldScrapeOpenMetrics() throws Exception {
		setEnabled(true);
		MockHttpServletRequest request = request("/olat/metrics");
		request.addHeader("Accept", "application/openmetrics-text;version=1.0.0");
		
		MockHttpServletResponse response = execute(request);
		
		assertThat(response.getStatus()).isEqualTo(200);
		assertThat(response.getContentType()).startsWith("application/openmetrics-text");
		assertThat(response.getContentAsString()).endsWith("# EOF\n");
	}
	
	@Test
	public void shouldAnswerTextToProtobufRequest() throws Exception {
		setEnabled(true);
		MockHttpServletRequest request = request("/olat/metrics");
		request.addHeader("Accept", "application/vnd.google.protobuf;proto=io.prometheus.client.MetricFamily;encoding=delimited;q=0.7,text/plain;version=0.0.4;q=0.3");
		
		MockHttpServletResponse response = execute(request);
		
		assertThat(response.getStatus()).isEqualTo(200);
		assertThat(response.getContentType()).startsWith("text/plain; version=0.0.4");
	}
	
	@Test
	public void shouldNotFindOtherMethodsAndPaths() throws Exception {
		setEnabled(true);
		MockHttpServletRequest post = request("/olat/metrics");
		post.setMethod("POST");
		
		assertNotFound(execute(post));
		assertNotFound(execute(request("/olat/metrics/unknown")));
		assertNotFound(execute(request("/olat/metrics/config/bigbluebutton")));
	}
	
	@Test
	public void shouldReportConfigAsJson() throws Exception {
		setEnabled(true);
		MockHttpServletRequest request = request("/olat/metrics/config");
		request.addHeader("Accept", "text/html,application/xhtml+xml,*/*;q=0.8");
		
		MockHttpServletResponse response = execute(request);
		
		assertThat(response.getStatus()).isEqualTo(200);
		assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
		assertThat(response.getContentType()).startsWith("application/json");
		assertThat(response.getContentAsString()).contains("\"module\":\"bigbluebutton\"");
		assertThat(request.getSession(false)).isNull();
	}
	
	@Test
	public void shouldReportConfigAsOpenMetrics() throws Exception {
		setEnabled(true);
		MockHttpServletRequest request = request("/olat/metrics/config");
		request.addHeader("Accept", "application/openmetrics-text;version=1.0.0,text/plain;version=0.0.4;q=0.5");
		
		MockHttpServletResponse response = execute(request);
		
		assertThat(response.getStatus()).isEqualTo(200);
		assertThat(response.getContentType()).startsWith("application/openmetrics-text");
		assertThat(response.getContentAsString())
				.contains("openolat_config_value{")
				.endsWith("# EOF\n");
	}
	
	@Test
	public void shouldNotFindConfigIfConfigDisabled() throws Exception {
		setEnabled(true);
		setConfigEnabled(false);
		
		assertNotFound(execute(request("/olat/metrics/config")));
		assertThat(execute(request("/olat/metrics")).getStatus()).isEqualTo(200);
	}
	
	@Test
	public void shouldNotFindConfigIfDisabled() throws Exception {
		setEnabled(false);
		
		assertNotFound(execute(request("/olat/metrics/config")));
	}
	
	@Test
	public void shouldNotFindForwardedRequest() throws Exception {
		setEnabled(true);
		MockHttpServletRequest request = request("/olat/metrics");
		request.addHeader("X-Forwarded-For", "127.0.0.1");
		
		assertNotFound(execute(request));
	}
	
	private void assertNotFound(MockHttpServletResponse response) {
		assertThat(response.getStatus()).isEqualTo(404);
		assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
		assertThat(response.getHeader("WWW-Authenticate")).isNull();
	}
	
	private Dispatcher dispatcher() {
		return dispatcherModule.getDispatchers().get("/metrics");
	}
	
	private MockHttpServletResponse execute(MockHttpServletRequest request) throws Exception {
		MockHttpServletResponse response = new MockHttpServletResponse();
		dispatcher().execute(request, response);
		return response;
	}
	
	private void setEnabled(boolean enabled) {
		ReflectionTestUtils.setField(metricsModule, "enabled", enabled);
		metricsModule.init();
	}
	
	private void setConfigEnabled(boolean configEnabled) {
		ReflectionTestUtils.setField(metricsModule, "configEnabled", configEnabled);
		metricsModule.init();
	}
	
	private static MockHttpServletRequest request(String uri) {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", uri);
		request.setContextPath("/olat");
		request.setRemoteAddr("127.0.0.1");
		return request;
	}
}
