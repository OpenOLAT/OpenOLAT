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
import java.io.OutputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.olat.core.configuration.ConfigFact;
import org.olat.core.configuration.manager.ConfigReportService;
import org.olat.core.configuration.manager.ConfigReportService.ConfigReport;
import org.olat.core.configuration.manager.ConfigReportService.ModuleReport;
import org.olat.core.configuration.manager.ConfigReportService.Parameter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import io.prometheus.metrics.expositionformats.OpenMetricsTextFormatWriter;
import io.prometheus.metrics.expositionformats.PrometheusTextFormatWriter;
import io.prometheus.metrics.model.snapshots.GaugeSnapshot;
import io.prometheus.metrics.model.snapshots.GaugeSnapshot.GaugeDataPointSnapshot;
import io.prometheus.metrics.model.snapshots.InfoSnapshot;
import io.prometheus.metrics.model.snapshots.InfoSnapshot.InfoDataPointSnapshot;
import io.prometheus.metrics.model.snapshots.Labels;
import io.prometheus.metrics.model.snapshots.MetricSnapshots;

/**
 * Writes the configuration report in the Prometheus or OpenMetrics text format.
 *
 * Initial date: 4 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
@Service
public class ConfigReportMetricsWriter {
	
	@Autowired
	private ConfigReportService configReportService;
	
	public void write(OutputStream out, String contentType) throws IOException {
		GaugeSnapshot.Builder values = GaugeSnapshot.builder()
				.name("openolat_config_value")
				.help("Boolean (1 or 0) or number value of an exported configuration parameter");
		InfoSnapshot.Builder infos = InfoSnapshot.builder()
				.name("openolat_config")
				.help("Text value of an exported configuration parameter");
		GaugeSnapshot.Builder factValues = GaugeSnapshot.builder()
				.name("openolat_config_fact")
				.help("Boolean (1 or 0) or number value of a configuration fact");
		InfoSnapshot.Builder factInfos = InfoSnapshot.builder()
				.name("openolat_config_fact_text")
				.help("Text value of a configuration fact");
		ConfigReport report = configReportService.getReport();
		Set<Labels> written = new HashSet<>();
		for (ModuleReport module : report.modules()) {
			for (Parameter parameter : module.parameters()) {
				Labels labels = Labels.of("module", module.module(), "key", parameter.key());
				if (written.add(labels)) {
					addDataPoint(values, infos, labels, parameter.value());
				}
			}
		}
		for (Map.Entry<String, List<ConfigFact>> topic : report.facts().entrySet()) {
			for (ConfigFact fact : topic.getValue()) {
				Labels labels = Labels.of("topic", topic.getKey(), "name", fact.name());
				if (written.add(labels)) {
					addDataPoint(factValues, factInfos, labels, fact.value());
				}
			}
		}
		MetricSnapshots snapshots = MetricSnapshots.of(values.build(), infos.build(), factValues.build(), factInfos.build());
		if (OpenMetricsTextFormatWriter.CONTENT_TYPE.equals(contentType)) {
			OpenMetricsTextFormatWriter.create().write(out, snapshots);
		} else {
			PrometheusTextFormatWriter.create().write(out, snapshots);
		}
	}
	
	private static void addDataPoint(GaugeSnapshot.Builder values, InfoSnapshot.Builder infos, Labels labels, Object value) {
		if (value instanceof Boolean bool) {
			values.dataPoint(gauge(labels, bool.booleanValue() ? 1 : 0));
		} else if (value instanceof Number number) {
			values.dataPoint(gauge(labels, number.doubleValue()));
		} else if (value != null) {
			infos.dataPoint(InfoDataPointSnapshot.builder()
					.labels(labels.add("value", value.toString()))
					.build());
		}
	}
	
	private static GaugeDataPointSnapshot gauge(Labels labels, double value) {
		return GaugeDataPointSnapshot.builder()
				.labels(labels)
				.value(value)
				.build();
	}
}
