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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Set;
import java.util.UUID;

import org.junit.Before;
import org.junit.Test;
import org.olat.core.commons.services.scheduler.DummyJob;
import org.quartz.Job;
import org.quartz.JobDetail;
import org.quartz.JobExecutionContext;
import org.quartz.JobExecutionException;
import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.springframework.test.util.ReflectionTestUtils;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/**
 *
 * Initial date: 4 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public class SchedulerJobMetricsListenerTest {
	
	private SimpleMeterRegistry registry;
	private SchedulerJobMetricsListener sut;
	
	@Before
	public void createListener() throws Exception {
		JobDetail testJob = jobDetail("testJob", TestJob.class);
		JobDetail dummyJob = jobDetail("dummyJob", DummyJob.class);
		Scheduler scheduler = mock(Scheduler.class);
		JobKey testJobKey = testJob.getKey();
		JobKey dummyJobKey = dummyJob.getKey();
		when(scheduler.getJobKeys(any())).thenReturn(Set.of(testJobKey, dummyJobKey));
		when(scheduler.getJobDetail(testJobKey)).thenReturn(testJob);
		when(scheduler.getJobDetail(dummyJobKey)).thenReturn(dummyJob);
		
		registry = new SimpleMeterRegistry();
		sut = new SchedulerJobMetricsListener();
		ReflectionTestUtils.setField(sut, "scheduler", scheduler);
		sut.bindTo(registry);
	}
	
	@Test
	public void shouldRegisterKnownJobs() {
		assertThat(value("openolat.scheduler.job.running", "testJob")).isZero();
		assertThat(value("openolat.scheduler.job.last.start.timestamp", "testJob")).isNaN();
		assertThat(value("openolat.scheduler.job.last.duration", "testJob")).isNaN();
		assertThat(registry.find("openolat.scheduler.job.running").tag("job_name", "dummyJob").gauges()).isEmpty();
	}
	
	@Test
	public void shouldReportRunningJob() {
		double before = System.currentTimeMillis() / 1000d;
		sut.jobToBeExecuted(context("testJob", TestJob.class, 0));
		
		assertThat(value("openolat.scheduler.job.running", "testJob")).isEqualTo(1);
		assertThat(value("openolat.scheduler.job.last.start.timestamp", "testJob")).isGreaterThanOrEqualTo(before);
		assertThat(value("openolat.scheduler.job.last.duration", "testJob")).isNaN();
	}
	
	@Test
	public void shouldReportLastDuration() {
		JobExecutionContext context = context("testJob", TestJob.class, 1500);
		sut.jobToBeExecuted(context);
		sut.jobWasExecuted(context, new JobExecutionException("Test"));
		
		assertThat(value("openolat.scheduler.job.running", "testJob")).isZero();
		assertThat(value("openolat.scheduler.job.last.duration", "testJob")).isEqualTo(1.5);
	}
	
	@Test
	public void shouldKeepStartOfHangingRun() {
		JobExecutionContext hangingRun = context("testJob", TestJob.class, 0);
		sut.jobToBeExecuted(hangingRun);
		double hangingStart = value("openolat.scheduler.job.last.start.timestamp", "testJob");
		JobExecutionContext nextRun = context("testJob", TestJob.class, 200);
		sut.jobToBeExecuted(nextRun);
		
		assertThat(value("openolat.scheduler.job.running", "testJob")).isEqualTo(2);
		
		sut.jobWasExecuted(nextRun, null);
		
		assertThat(value("openolat.scheduler.job.running", "testJob")).isEqualTo(1);
		assertThat(value("openolat.scheduler.job.last.start.timestamp", "testJob")).isEqualTo(hangingStart);
		
		sut.jobWasExecuted(hangingRun, null);
		
		assertThat(value("openolat.scheduler.job.running", "testJob")).isZero();
		assertThat(value("openolat.scheduler.job.last.start.timestamp", "testJob")).isGreaterThanOrEqualTo(hangingStart);
	}
	
	@Test
	public void shouldRegisterNewJob() {
		sut.jobToBeExecuted(context("newJob", TestJob.class, 0));
		
		assertThat(value("openolat.scheduler.job.running", "newJob")).isEqualTo(1);
	}
	
	@Test
	public void shouldSkipDummyJob() {
		JobExecutionContext context = context("dummyJob", DummyJob.class, 10);
		sut.jobToBeExecuted(context);
		sut.jobWasExecuted(context, null);
		
		assertThat(registry.find("openolat.scheduler.job.running").tag("job_name", "dummyJob").gauges()).isEmpty();
	}
	
	private double value(String name, String jobName) {
		return registry.get(name).tag("job_name", jobName).gauge().value();
	}
	
	private static JobDetail jobDetail(String jobName, Class<? extends Job> jobClass) {
		JobDetail jobDetail = mock(JobDetail.class);
		when(jobDetail.getKey()).thenReturn(new JobKey(jobName));
		when(jobDetail.getJobClass()).thenAnswer(invocation -> jobClass);
		return jobDetail;
	}
	
	private static JobExecutionContext context(String jobName, Class<? extends Job> jobClass, long runTime) {
		JobDetail jobDetail = jobDetail(jobName, jobClass);
		JobExecutionContext context = mock(JobExecutionContext.class);
		when(context.getJobDetail()).thenReturn(jobDetail);
		when(context.getJobRunTime()).thenReturn(runTime);
		when(context.getFireInstanceId()).thenReturn(UUID.randomUUID().toString());
		return context;
	}
	
	public static class TestJob implements Job {
		
		@Override
		public void execute(JobExecutionContext context) {
			//
		}
	}
}
