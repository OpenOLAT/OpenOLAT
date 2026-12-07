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

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.apache.logging.log4j.Logger;
import org.olat.core.commons.services.scheduler.DummyJob;
import org.olat.core.logging.Tracing;
import org.quartz.JobDetail;
import org.quartz.JobExecutionContext;
import org.quartz.JobExecutionException;
import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.quartz.impl.matchers.GroupMatcher;
import org.quartz.listeners.JobListenerSupport;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;

/**
 * Reports per Quartz job of this node how many runs are in progress, when the
 * oldest run in progress or else the last run started, and how long the last
 * finished run took. A job without DisallowConcurrentExecution can run several
 * times at once, a hanging run keeps its start time while new runs start. The
 * values are kept in memory and are empty after a restart until the first run.
 * <p>
 * The label job_name is the name of the job details bean, with the suffix of the
 * cluster configuration, for example vfsStatisticsJob.enabled.
 *
 * Initial date: 4 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
@Component("schedulerJobMetricsListener")
public class SchedulerJobMetricsListener extends JobListenerSupport implements MeterBinder {
	
	private static final Logger log = Tracing.createLoggerFor(SchedulerJobMetricsListener.class);
	
	private final Map<String, JobState> jobStates = new ConcurrentHashMap<>();
	private volatile MeterRegistry registry;
	
	@Lazy
	@Autowired
	private Scheduler scheduler;
	
	@Override
	public String getName() {
		return "openolat-metrics";
	}
	
	@Override
	public void bindTo(MeterRegistry meterRegistry) {
		registry = meterRegistry;
		jobStates.forEach((jobName, jobState) -> register(meterRegistry, jobName, jobState));
		try {
			for (JobKey jobKey : scheduler.getJobKeys(GroupMatcher.anyJobGroup())) {
				JobDetail jobDetail = scheduler.getJobDetail(jobKey);
				if (jobDetail != null && jobDetail.getJobClass() != DummyJob.class) {
					jobState(jobKey.getName());
				}
			}
		} catch (SchedulerException e) {
			log.warn("Cannot register the metrics of the scheduled jobs", e);
		}
	}
	
	@Override
	public void jobToBeExecuted(JobExecutionContext context) {
		if (!isDummyJob(context)) {
			JobState jobState = jobState(context.getJobDetail().getKey().getName());
			double start = System.currentTimeMillis() / 1000d;
			jobState.lastStart = start;
			jobState.runs.put(context.getFireInstanceId(), start);
		}
	}
	
	@Override
	public void jobWasExecuted(JobExecutionContext context, JobExecutionException jobException) {
		if (!isDummyJob(context)) {
			JobState jobState = jobState(context.getJobDetail().getKey().getName());
			jobState.lastDuration = context.getJobRunTime() / 1000d;
			jobState.runs.remove(context.getFireInstanceId());
		}
	}
	
	private JobState jobState(String jobName) {
		return jobStates.computeIfAbsent(jobName, name -> {
			JobState jobState = new JobState();
			MeterRegistry meterRegistry = registry;
			if (meterRegistry != null) {
				register(meterRegistry, name, jobState);
			}
			return jobState;
		});
	}
	
	private static boolean isDummyJob(JobExecutionContext context) {
		return context.getJobDetail().getJobClass() == DummyJob.class;
	}
	
	private static void register(MeterRegistry meterRegistry, String jobName, JobState jobState) {
		Gauge.builder("openolat.scheduler.job.running", jobState, state -> state.runs.size())
				.description("Runs of the background job in progress on this node")
				.tag("job_name", jobName)
				.register(meterRegistry);
		Gauge.builder("openolat.scheduler.job.last.start.timestamp", jobState, JobState::getStart)
				.description("Start time of the oldest run in progress, else of the last run of the background job")
				.tag("job_name", jobName)
				.baseUnit("seconds")
				.register(meterRegistry);
		Gauge.builder("openolat.scheduler.job.last.duration", jobState, state -> state.lastDuration)
				.description("Duration of the last finished run of the background job")
				.tag("job_name", jobName)
				.baseUnit("seconds")
				.register(meterRegistry);
	}
	
	private static class JobState {
		
		private final Map<String, Double> runs = new ConcurrentHashMap<>();
		private volatile double lastStart = Double.NaN;
		private volatile double lastDuration = Double.NaN;
		
		private double getStart() {
			return runs.values().stream()
					.mapToDouble(Double::doubleValue)
					.min()
					.orElse(lastStart);
		}
	}
}
