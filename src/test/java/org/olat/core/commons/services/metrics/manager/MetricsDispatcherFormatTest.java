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

import org.junit.Test;

import io.prometheus.metrics.expositionformats.OpenMetricsTextFormatWriter;
import io.prometheus.metrics.expositionformats.PrometheusTextFormatWriter;

/**
 *
 * Initial date: 3 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public class MetricsDispatcherFormatTest {
	
	@Test
	public void shouldSelectOpenMetrics() {
		assertThat(MetricsDispatcher.selectContentType("application/openmetrics-text;version=1.0.0,text/plain;version=0.0.4;q=0.5"))
				.isEqualTo(OpenMetricsTextFormatWriter.CONTENT_TYPE);
	}
	
	@Test
	public void shouldSelectPrometheusText() {
		assertThat(MetricsDispatcher.selectContentType("text/plain;version=0.0.4")).isEqualTo(PrometheusTextFormatWriter.CONTENT_TYPE);
		assertThat(MetricsDispatcher.selectContentType("*/*")).isEqualTo(PrometheusTextFormatWriter.CONTENT_TYPE);
		assertThat(MetricsDispatcher.selectContentType("")).isEqualTo(PrometheusTextFormatWriter.CONTENT_TYPE);
		assertThat(MetricsDispatcher.selectContentType(null)).isEqualTo(PrometheusTextFormatWriter.CONTENT_TYPE);
	}
	
	@Test
	public void shouldSelectConfigFormat() {
		assertThat(MetricsDispatcher.isMetricsFormat("application/openmetrics-text;version=1.0.0,text/plain;version=0.0.4;q=0.5,*/*;q=0.1")).isTrue();
		assertThat(MetricsDispatcher.isMetricsFormat("text/plain;version=0.0.4")).isTrue();
		assertThat(MetricsDispatcher.isMetricsFormat("application/json, text/plain, */*")).isFalse();
		assertThat(MetricsDispatcher.isMetricsFormat("text/html,application/xhtml+xml,*/*;q=0.8")).isFalse();
		assertThat(MetricsDispatcher.isMetricsFormat("*/*")).isFalse();
		assertThat(MetricsDispatcher.isMetricsFormat(null)).isFalse();
	}
	
	@Test
	public void shouldNeverSelectProtobuf() {
		String accept = "application/vnd.google.protobuf;proto=io.prometheus.client.MetricFamily;encoding=delimited;q=0.7,text/plain;version=0.0.4;q=0.3";
		
		assertThat(MetricsDispatcher.selectContentType(accept)).isEqualTo(PrometheusTextFormatWriter.CONTENT_TYPE);
	}
}
