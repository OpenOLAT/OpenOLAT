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

import java.io.IOException;

import org.olat.core.commons.services.metrics.MetricsModule;
import org.olat.core.configuration.manager.ConfigReportService;
import org.olat.core.dispatcher.Dispatcher;
import org.olat.core.dispatcher.DispatcherModule;
import org.olat.core.util.StringHelper;
import org.springframework.beans.factory.annotation.Autowired;

import io.prometheus.metrics.expositionformats.OpenMetricsTextFormatWriter;
import io.prometheus.metrics.expositionformats.PrometheusTextFormatWriter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Serves /metrics and the configuration report /metrics/config without a
 * session. A denied or unknown request gets a 404.
 * No response is cached, so a changed access rule applies to the next request.
 *
 * Initial date: 3 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public class MetricsDispatcher implements Dispatcher {
	
	private static final String METRICS_PATH = "/metrics";
	private static final String CONFIG_PATH = "/metrics/config";
	private static final String JSON_CONTENT_TYPE = "application/json";
	
	@Autowired
	private MetricsModule metricsModule;
	@Autowired
	private MetricsRegistry metricsRegistry;
	@Autowired
	private ConfigReportService configReportService;
	@Autowired
	private ConfigReportMetricsWriter configReportMetricsWriter;
	
	@Override
	public boolean isSessionRequired() {
		return false;
	}
	
	@Override
	public void execute(HttpServletRequest request, HttpServletResponse response) throws IOException {
		response.setHeader("Cache-Control", "no-store");
		String path = request.getRequestURI().substring(request.getContextPath().length());
		boolean configResource = CONFIG_PATH.equals(path);
		if (!"GET".equals(request.getMethod())
				|| !(METRICS_PATH.equals(path) || configResource)
				|| !metricsModule.getAccessPolicy().isAllowed(request, configResource)) {
			DispatcherModule.sendNotFound(response);
			return;
		}
		
		String accept = request.getHeader("Accept");
		response.setStatus(HttpServletResponse.SC_OK);
		if (configResource && !isMetricsFormat(accept)) {
			response.setContentType(JSON_CONTENT_TYPE);
			configReportService.writeJson(response.getOutputStream());
		} else if (configResource) {
			String contentType = selectContentType(accept);
			response.setContentType(contentType);
			configReportMetricsWriter.write(response.getOutputStream(), contentType);
		} else {
			String contentType = selectContentType(accept);
			response.setContentType(contentType);
			metricsRegistry.scrape(response.getOutputStream(), contentType);
		}
	}
	
	static boolean isMetricsFormat(String accept) {
		return StringHelper.containsNonWhitespace(accept)
				&& !accept.contains("application/json")
				&& (accept.contains("application/openmetrics-text") || accept.contains("text/plain"));
	}
	
	static String selectContentType(String accept) {
		return StringHelper.containsNonWhitespace(accept) && accept.contains("application/openmetrics-text")
				? OpenMetricsTextFormatWriter.CONTENT_TYPE
				: PrometheusTextFormatWriter.CONTENT_TYPE;
	}
}
