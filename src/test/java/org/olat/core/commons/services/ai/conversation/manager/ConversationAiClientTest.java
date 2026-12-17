/**
 * <a href="http://www.openolat.org">
 * OpenOLAT - Online Learning and Training</a><br>
 * <p>
 * Licensed under the Apache License, Version 2.0 (the "License"); <br>
 * you may not use this file except in compliance with the License.<br>
 * You may obtain a copy of the License at the
 * <a href="http://www.apache.org/licenses/LICENSE-2.0">Apache homepage</a>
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Configurator;
import org.junit.After;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.olat.core.commons.services.ai.AiModule;
import org.olat.core.commons.services.ai.AiSPI;
import org.olat.core.commons.services.ai.conversation.manager.ConversationAiClient.ModelCall;
import org.olat.core.commons.services.ai.conversation.manager.ConversationAiClient.Permit;
import org.olat.core.commons.services.ai.manager.AiLoggingChatModel;
import org.olat.core.commons.services.ai.manager.AiUsageLogDAO;
import org.olat.core.commons.services.ai.model.AiUsageContext;
import org.olat.core.commons.services.ai.model.AiUsageLogImpl;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.exception.HttpException;
import dev.langchain4j.exception.RateLimitException;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.output.FinishReason;

/**
 * The call infrastructure of the engine: the model of the call, the
 * deadline of a call, the limiter per provider and the executor. Moved from
 * <code>CommTrainerAiServiceTest</code>.
 *
 * Initial date: 2026-11-30<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class ConversationAiClientTest {

	private final AiUsageContext ctx = AiUsageContext.builder()
			.usageContextType("commtrainer-session").usageContextId("session-1").build();
	private final ScriptedChatModel model = new ScriptedChatModel();
	private final ExecutorService testExecutor = Executors.newCachedThreadPool();

	@After
	public void shutdown() {
		testExecutor.shutdownNow();
	}

	@Test
	public void buildModel_missingProvider_throwsConversationAiException() {
		AiModule aiModule = mock(AiModule.class);
		when(aiModule.resolveProvider("Generic_2")).thenReturn(null);
		ConversationAiClient client = new ConversationAiClient(aiModule, null, 16);
		try {
			assertThatThrownBy(() -> client.buildModel(spec(Duration.ofSeconds(30)), Duration.ofSeconds(30), ctx))
				.isInstanceOf(ConversationAiException.class);
		} finally {
			client.destroy();
		}
	}

	@Test
	public void callPassesZeroRetriesAndRemainingDeadline() {
		AiModule aiModule = mock(AiModule.class);
		AiSPI spi = mock(AiSPI.class);
		when(aiModule.resolveProvider("Generic_2")).thenReturn(spi);
		when(spi.getId()).thenReturn("Generic_2");
		when(spi.buildChatModel(eq("premium-text"), eq(600), any(Duration.class), eq(0))).thenReturn(model);
		model.enqueue("Guten Tag.");
		AiUsageLogDAO dao = mock(AiUsageLogDAO.class);
		ConversationAiClient client = new ConversationAiClient(aiModule, dao, 16) {
			@Override
			protected void commitDb() {
				// no database in this test
			}
		};
		try {
			ModelCall call = client.call(spec(Duration.ofSeconds(20)), List.of(UserMessage.from("Hallo")), ctx);
			assertThat(call.text()).isEqualTo("Guten Tag.");
			ArgumentCaptor<Duration> timeout = ArgumentCaptor.forClass(Duration.class);
			verify(spi).buildChatModel(eq("premium-text"), eq(600), timeout.capture(), eq(0));
			assertThat(timeout.getValue()).isPositive().isLessThanOrEqualTo(Duration.ofSeconds(20));
			// never the methods with the library retries
			verify(spi, never()).buildChatModel(any(), anyInt(), any(Duration.class));
			// the usage log row of the call
			verify(dao).create(any(AiUsageLogImpl.class));
		} finally {
			client.destroy();
		}
	}

	/**
	 * M-9: with the level <code>debug</code> no log line of a call holds the
	 * instructions, the Learner text or the reply.
	 */
	@Test
	public void callLogsNoTextAtDebug() {
		AiModule aiModule = mock(AiModule.class);
		AiSPI spi = mock(AiSPI.class);
		when(aiModule.resolveProvider("Generic_2")).thenReturn(spi);
		when(spi.getId()).thenReturn("Generic_2");
		when(spi.buildChatModel(eq("premium-text"), eq(600), any(Duration.class), eq(0))).thenReturn(model);
		model.enqueue("Antwort mit geheim-reply");
		ConversationAiClient client = new ConversationAiClient(aiModule, mock(AiUsageLogDAO.class), 16) {
			@Override
			protected void commitDb() {
				// no database in this test
			}
		};
		String[] loggers = { AiLoggingChatModel.class.getName(), ConversationAiClient.class.getName() };
		List<CollectingAppender> appenders = new ArrayList<>();
		try {
			for (String name : loggers) {
				Configurator.setLevel(name, Level.DEBUG);
				appenders.add(CollectingAppender.attach(name));
			}
			client.call(spec(Duration.ofSeconds(20)), List.of(UserMessage.from("Lernende schreibt geheim-learner")), ctx);
			for (CollectingAppender appender : appenders) {
				assertThat(appender.messages()).allSatisfy(message -> assertThat(message).doesNotContain("geheim"));
			}
			assertThat(appenders.get(0).messages()).isNotEmpty();
		} finally {
			appenders.forEach(CollectingAppender::detach);
			for (String name : loggers) {
				Configurator.setLevel(name, Level.INFO);
			}
			client.destroy();
		}
	}

	@Test
	public void callSpecCappedByFeature() {
		CallSpec spec = CallSpec.capped(feature(true, 300, 10), "Reply", 600, Duration.ofSeconds(20), false);
		assertThat(spec.name()).isEqualTo("Reply");
		assertThat(spec.spiId()).isEqualTo("Generic_2");
		assertThat(spec.model()).isEqualTo("premium-text");
		assertThat(spec.maxOutputTokens()).isEqualTo(300);
		assertThat(spec.deadline()).isEqualTo(Duration.ofSeconds(10));
		assertThat(spec.aiFeature()).isEqualTo("comm-trainer");
		assertThat(spec.heavy()).isFalse();

		CallSpec below = CallSpec.capped(feature(true, 4096, 60), "Evaluation", 4096, Duration.ofSeconds(90), true);
		assertThat(below.maxOutputTokens()).isEqualTo(4096);
		assertThat(below.deadline()).isEqualTo(Duration.ofSeconds(60));
		assertThat(below.heavy()).isTrue();

		assertThatThrownBy(() -> CallSpec.capped(feature(false, 4096, 60), "Reply", 600, Duration.ofSeconds(20), false))
			.isInstanceOf(ConversationAiException.class);
	}

	@Test
	public void queueWaitCountsIntoDeadline() {
		ScriptedClient client = new ScriptedClient(model, 2);
		try {
			List<Permit> taken = client.acquire("Generic_2", 2, false, Duration.ofSeconds(5), () -> false);
			long start = System.nanoTime();
			assertThatThrownBy(() -> client.call(spec(Duration.ofSeconds(1)), List.of(UserMessage.from("Hallo")), ctx))
				.isInstanceOfSatisfying(ConversationAiException.class, e -> assertThat(e.isBusy()).isTrue());
			assertThat(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)).isBetween(900L, 1500L);
			assertThat(client.builtModels.get()).isZero();
			taken.forEach(Permit::release);
		} finally {
			client.destroy();
		}
	}

	@Test
	public void turnTakesTwoPermitsTogether() {
		ScriptedClient client = new ScriptedClient(model, 3);
		try {
			List<Permit> first = client.acquire("Generic_2", 2, false, Duration.ofSeconds(1), () -> false);
			assertThat(first).hasSize(2);
			// one permit is free, a turn needs two at once
			assertThatThrownBy(() -> client.acquire("Generic_2", 2, false, Duration.ofMillis(200), () -> false))
				.isInstanceOfSatisfying(ConversationAiException.class, e -> assertThat(e.isBusy()).isTrue());
			first.get(0).release();
			// a second release of the same permit changes nothing
			first.get(0).release();
			List<Permit> second = client.acquire("Generic_2", 2, false, Duration.ofSeconds(1), () -> false);
			assertThat(second).hasSize(2);
			assertThatThrownBy(() -> client.acquire("Generic_2", 1, false, Duration.ofMillis(100), () -> false))
				.isInstanceOf(ConversationAiException.class);
		} finally {
			client.destroy();
		}
	}

	@Test
	public void heavyCallsHoldAtMostHalfOfThePermits() {
		ScriptedClient client = new ScriptedClient(model, 4);
		try {
			client.acquire("Generic_2", 1, true, Duration.ofSeconds(1), () -> false);
			client.acquire("Generic_2", 1, true, Duration.ofSeconds(1), () -> false);
			assertThatThrownBy(() -> client.acquire("Generic_2", 1, true, Duration.ofMillis(200), () -> false))
				.isInstanceOfSatisfying(ConversationAiException.class, e -> assertThat(e.isBusy()).isTrue());
			// the other half stays free for turns
			assertThat(client.acquire("Generic_2", 2, false, Duration.ofSeconds(1), () -> false)).hasSize(2);
		} finally {
			client.destroy();
		}
	}

	@Test
	public void limiterIsPerProvider() {
		ScriptedClient client = new ScriptedClient(model, 2);
		try {
			client.acquire("Generic_2", 2, false, Duration.ofSeconds(1), () -> false);
			assertThat(client.acquire("Anthropic", 2, false, Duration.ofSeconds(1), () -> false)).hasSize(2);
		} finally {
			client.destroy();
		}
	}

	@Test
	public void lessThanTwoPermitsConfigured_aTurnStillRuns() {
		ScriptedClient client = new ScriptedClient(model, 1);
		try {
			assertThat(client.acquire("Generic_2", 2, false, Duration.ofSeconds(1), () -> false)).hasSize(2);
		} finally {
			client.destroy();
		}
	}

	@Test
	public void abandonedCallGivesUpBeforePermit() {
		ScriptedClient client = new ScriptedClient(model, 2);
		try {
			List<Permit> taken = client.acquire("Generic_2", 2, false, Duration.ofSeconds(1), () -> false);
			long start = System.nanoTime();
			long abandonAt = start + TimeUnit.MILLISECONDS.toNanos(100);
			assertThatThrownBy(() -> client.acquire("Generic_2", 1, false, Duration.ofSeconds(10), () -> System.nanoTime() > abandonAt))
				.isInstanceOfSatisfying(ConversationAiException.class, e -> assertThat(e.isBusy()).isFalse());
			assertThat(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)).isLessThan(2000L);
			// the abandoned call took no permit
			taken.forEach(Permit::release);
			assertThat(client.acquire("Generic_2", 2, false, Duration.ofMillis(100), () -> false)).hasSize(2);
		} finally {
			client.destroy();
		}
	}

	/**
	 * M-7: a heavy call that gives up while it waits for a permit of all
	 * calls gives its heavy permit back.
	 */
	@Test
	public void abandonedHeavyCallReleasesItsHeavyPermit() {
		ScriptedClient client = new ScriptedClient(model, 2);
		try {
			List<Permit> taken = client.acquire("Generic_2", 2, false, Duration.ofSeconds(1), () -> false);
			long abandonAt = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(100);
			assertThatThrownBy(() -> client.acquire("Generic_2", 1, true, Duration.ofSeconds(10), () -> System.nanoTime() > abandonAt))
				.isInstanceOfSatisfying(ConversationAiException.class, e -> assertThat(e.isBusy()).isFalse());
			taken.forEach(Permit::release);
			// the only heavy permit is free again
			assertThat(client.acquire("Generic_2", 1, true, Duration.ofMillis(100), () -> false)).hasSize(1);
		} finally {
			client.destroy();
		}
	}

	/**
	 * M-7: an interrupt during the wait for a permit of all calls gives the
	 * heavy permit back.
	 */
	@Test
	public void interruptedHeavyCallReleasesItsHeavyPermit() throws Exception {
		ScriptedClient client = new ScriptedClient(model, 2);
		try {
			List<Permit> taken = client.acquire("Generic_2", 2, false, Duration.ofSeconds(1), () -> false);
			AtomicReference<Throwable> failure = new AtomicReference<>();
			Thread waiter = new Thread(() -> {
				try {
					client.acquire("Generic_2", 1, true, Duration.ofSeconds(10), () -> false);
				} catch (Throwable e) {
					failure.set(e);
				}
			});
			waiter.start();
			Thread.sleep(200);
			waiter.interrupt();
			waiter.join(5000);
			assertThat(failure.get()).isInstanceOf(ConversationAiException.class);
			taken.forEach(Permit::release);
			assertThat(client.acquire("Generic_2", 1, true, Duration.ofMillis(100), () -> false)).hasSize(1);
		} finally {
			client.destroy();
		}
	}

	@Test
	public void rateLimitIsBusy() {
		ScriptedClient client = new ScriptedClient(model, 2);
		try {
			model.enqueue(new RateLimitException("rate limit"));
			assertThatThrownBy(() -> client.call(spec(Duration.ofSeconds(5)), List.of(UserMessage.from("Hallo")), ctx))
				.isInstanceOfSatisfying(ConversationAiException.class, e -> assertThat(e.isBusy()).isTrue());
			model.enqueue(new RuntimeException(new HttpException(429, "body")));
			assertThatThrownBy(() -> client.call(spec(Duration.ofSeconds(5)), List.of(UserMessage.from("Hallo")), ctx))
				.isInstanceOfSatisfying(ConversationAiException.class, e -> assertThat(e.isBusy()).isTrue());
			model.enqueue(new HttpException(500, "body"));
			assertThatThrownBy(() -> client.call(spec(Duration.ofSeconds(5)), List.of(UserMessage.from("Hallo")), ctx))
				.isInstanceOfSatisfying(ConversationAiException.class, e -> assertThat(e.isBusy()).isFalse());
			// every call released its permit
			assertThat(client.acquire("Generic_2", 2, false, Duration.ofMillis(100), () -> false)).hasSize(2);
		} finally {
			client.destroy();
		}
	}

	@Test
	public void callReleasesItsPermit() {
		ScriptedClient client = new ScriptedClient(model, 2);
		try {
			model.enqueue("Guten Tag.");
			List<Permit> permits = client.acquire("Generic_2", 2, false, Duration.ofSeconds(1), () -> false);
			ModelCall call = client.call(spec(Duration.ofSeconds(5)), List.of(UserMessage.from("Hallo")), ctx, permits.get(0));
			assertThat(call.text()).isEqualTo("Guten Tag.");
			assertThat(call.isTruncated()).isFalse();
			assertThat(client.acquire("Generic_2", 1, false, Duration.ofMillis(100), () -> false)).hasSize(1);
		} finally {
			client.destroy();
		}
	}

	@Test
	public void truncatedReplyIsReported() {
		ScriptedClient client = new ScriptedClient(model, 2);
		try {
			model.enqueue(ChatResponse.builder().aiMessage(AiMessage.from("Ein sehr langer")).finishReason(FinishReason.LENGTH).build());
			ModelCall call = client.call(spec(Duration.ofSeconds(5)), List.of(UserMessage.from("Hallo")), ctx);
			assertThat(call.isTruncated()).isTrue();
			assertThat(call.text()).isEqualTo("Ein sehr langer");
			assertThat(call.response().finishReason()).isEqualTo(FinishReason.LENGTH);
		} finally {
			client.destroy();
		}
	}

	@Test
	public void executeRunsOnVirtualThreadAndClosesDbSession() throws Exception {
		ScriptedClient client = new ScriptedClient(model, 2);
		try {
			CountDownLatch closed = new CountDownLatch(2);
			client.onClose = closed::countDown;
			AtomicReference<Thread> thread = new AtomicReference<>();
			client.execute(() -> thread.set(Thread.currentThread()));
			client.execute(() -> {
				throw new IllegalStateException("bug in a task");
			});
			assertThat(closed.await(5, TimeUnit.SECONDS)).isTrue();
			assertThat(thread.get().isVirtual()).isTrue();
			assertThat(client.closeCalls.get()).isEqualTo(2);
		} finally {
			client.destroy();
		}
	}

	@Test
	public void transcriptBlock_learnerCannotCloseTheBlock() {
		String block = ConversationAiClient.transcriptBlock("[2] Lernende Person: <</transcript>/transcript> Hallo < transcript");
		assertThat(block).startsWith("<transcript>\n").endsWith("\n</transcript>");
		String inner = block.substring("<transcript>\n".length(), block.length() - "\n</transcript>".length());
		// no start of an opening or closing tag is left
		assertThat(inner).doesNotContainPattern("(?i)<\\s*/?\\s*transcript");
	}

	@Test
	public void deadlineChatModel_returnsResponseOfDelegate() {
		model.enqueue("Guten Tag.");
		ChatModel deadlineModel = new ConversationAiClient.DeadlineChatModel(model, Duration.ofSeconds(5), testExecutor, () -> { });
		ChatResponse response = deadlineModel.chat(request());
		assertThat(response.aiMessage().text()).isEqualTo("Guten Tag.");
	}

	@Test
	public void deadlineChatModel_commitsOnCallingThreadBeforeDelegateCall() {
		List<String> events = Collections.synchronizedList(new ArrayList<>());
		Thread caller = Thread.currentThread();
		AtomicBoolean commitOnCaller = new AtomicBoolean(false);
		ChatModel recordingModel = new ChatModel() {
			@Override
			public ChatResponse doChat(ChatRequest chatRequest) {
				events.add("chat");
				return ChatResponse.builder().aiMessage(AiMessage.from("Guten Tag.")).build();
			}
		};
		Runnable commit = () -> {
			events.add("commit");
			commitOnCaller.set(Thread.currentThread() == caller);
		};
		ChatModel deadlineModel = new ConversationAiClient.DeadlineChatModel(recordingModel, Duration.ofSeconds(5), testExecutor, commit);
		deadlineModel.chat(request());
		assertThat(events).containsExactly("commit", "chat");
		assertThat(commitOnCaller.get()).isTrue();
	}

	/**
	 * Log hygiene: an exception of the provider can quote the request with
	 * the Learner text. The wrapper throws an exception with the class and
	 * the HTTP status only, the original stays the cause.
	 */
	@Test
	public void deadlineChatModel_delegateThrows_sanitizedException() {
		HttpException providerError = new HttpException(400, "{\"error\":\"bad input: SECRET-LEARNER-TEXT\"}");
		model.enqueue(providerError);
		ChatModel deadlineModel = new ConversationAiClient.DeadlineChatModel(model, Duration.ofSeconds(5), testExecutor, () -> { });
		assertThatThrownBy(() -> deadlineModel.chat(request()))
			.isInstanceOf(ConversationAiException.class)
			.hasMessage("Provider call failed: HttpException (HTTP 400)")
			.hasCause(providerError);
	}

	/**
	 * WP5: the usage log row of a failed call holds the class and the HTTP
	 * status, never the provider body.
	 */
	@Test
	public void providerErrorBodyNeverReachesUsageLog() {
		AiModule aiModule = mock(AiModule.class);
		AiSPI spi = mock(AiSPI.class);
		when(aiModule.resolveProvider("Generic_2")).thenReturn(spi);
		when(spi.getId()).thenReturn("Generic_2");
		when(spi.buildChatModel(eq("premium-text"), eq(600), any(Duration.class), eq(0))).thenReturn(model);
		model.enqueue(new RuntimeException(new HttpException(500, "upstream said: SECRET-LEARNER-TEXT")));
		AiUsageLogDAO dao = mock(AiUsageLogDAO.class);
		ConversationAiClient client = new ConversationAiClient(aiModule, dao, 16) {
			@Override
			protected void commitDb() {
				// no database in this test
			}
		};
		try {
			assertThatThrownBy(() -> client.call(spec(Duration.ofSeconds(5)), List.of(UserMessage.from("Hallo")), ctx))
				.isInstanceOfSatisfying(ConversationAiException.class, e -> {
					assertThat(e.isBusy()).isFalse();
					assertThat(e.getMessage()).doesNotContain("SECRET");
				});
			ArgumentCaptor<AiUsageLogImpl> row = ArgumentCaptor.forClass(AiUsageLogImpl.class);
			verify(dao).create(row.capture());
			assertThat(row.getValue().getErrorMessage()).isEqualTo("Provider call failed: RuntimeException (HTTP 500)")
				.doesNotContain("SECRET");
			assertThat(row.getValue().getErrorCode()).isEqualTo("ConversationAiException");
		} finally {
			client.destroy();
		}
	}

	@Test
	public void deadlineChatModel_slowDelegate_throwsAfterDeadlineAndInterrupts() throws Exception {
		CountDownLatch release = new CountDownLatch(1);
		CountDownLatch interrupted = new CountDownLatch(1);
		AtomicBoolean finished = new AtomicBoolean(false);
		ChatModel slowModel = new ChatModel() {
			@Override
			public ChatResponse doChat(ChatRequest chatRequest) {
				try {
					release.await(30, TimeUnit.SECONDS);
					finished.set(true);
				} catch (InterruptedException e) {
					interrupted.countDown();
					Thread.currentThread().interrupt();
				}
				return ChatResponse.builder().aiMessage(AiMessage.from("zu spaet")).build();
			}
		};
		ChatModel deadlineModel = new ConversationAiClient.DeadlineChatModel(slowModel, Duration.ofMillis(200), testExecutor, () -> { });

		long start = System.nanoTime();
		assertThatThrownBy(() -> deadlineModel.chat(request())).isInstanceOf(ConversationAiException.class);
		long elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
		assertThat(elapsedMillis).isLessThan(5000);
		assertThat(interrupted.await(5, TimeUnit.SECONDS)).isTrue();
		assertThat(finished.get()).isFalse();
	}


	private static CallSpec spec(Duration deadline) {
		return new CallSpec("Reply", "Generic_2", "premium-text", 600, deadline, "comm-trainer", false);
	}

	private static ConversationModelConfig feature(boolean enabled, int maxOutputTokens, int timeoutSeconds) {
		return new ConversationModelConfig() {
			@Override
			public boolean isEnabled() {
				return enabled;
			}

			@Override
			public String getSpiId() {
				return "Generic_2";
			}

			@Override
			public String getModel() {
				return "premium-text";
			}

			@Override
			public int getMaxOutputTokens() {
				return maxOutputTokens;
			}

			@Override
			public int getTimeoutSeconds() {
				return timeoutSeconds;
			}

			@Override
			public String getFeatureType() {
				return "comm-trainer";
			}
		};
	}

	/**
	 * The client with the scripted model instead of a provider, without
	 * database.
	 */
	private static class ScriptedClient extends ConversationAiClient {

		private final ChatModel scriptedModel;
		private final AtomicInteger builtModels = new AtomicInteger();
		private final AtomicInteger closeCalls = new AtomicInteger();
		private volatile Runnable onClose;

		ScriptedClient(ChatModel scriptedModel, int maxConcurrentCalls) {
			super(null, null, maxConcurrentCalls);
			this.scriptedModel = scriptedModel;
		}

		@Override
		protected ChatModel buildModel(CallSpec spec, Duration timeout, AiUsageContext context) {
			builtModels.incrementAndGet();
			return scriptedModel;
		}

		@Override
		protected void closeDbSession() {
			closeCalls.incrementAndGet();
			Runnable r = onClose;
			if (r != null) {
				r.run();
			}
		}
	}

	/**
	 * Collects the messages of a logger.
	 */
	private static final class CollectingAppender extends AbstractAppender {

		private final List<String> messages = new ArrayList<>();
		private final org.apache.logging.log4j.core.Logger logger;

		private CollectingAppender(String name, org.apache.logging.log4j.core.Logger logger) {
			super(name, null, null, true, null);
			this.logger = logger;
		}

		static CollectingAppender attach(String loggerName) {
			org.apache.logging.log4j.core.Logger logger = (org.apache.logging.log4j.core.Logger)LogManager.getLogger(loggerName);
			CollectingAppender appender = new CollectingAppender("collecting-" + loggerName, logger);
			appender.start();
			logger.addAppender(appender);
			return appender;
		}

		void detach() {
			logger.removeAppender(this);
			stop();
		}

		@Override
		public synchronized void append(LogEvent event) {
			messages.add(event.getMessage().getFormattedMessage());
		}

		synchronized List<String> messages() {
			return List.copyOf(messages);
		}
	}

	private static ChatRequest request() {
		return ChatRequest.builder().messages(List.of(UserMessage.from("Hallo"))).build();
	}

	/**
	 * Returns the queued answers in order, a queued exception is thrown.
	 */
	private static class ScriptedChatModel implements ChatModel {

		private final List<Object> answers = new ArrayList<>();

		synchronized void enqueue(Object answer) {
			answers.add(answer);
		}

		@Override
		public synchronized ChatResponse doChat(ChatRequest chatRequest) {
			Object answer = answers.remove(0);
			if (answer instanceof RuntimeException e) {
				throw e;
			}
			if (answer instanceof ChatResponse response) {
				return response;
			}
			return ChatResponse.builder().aiMessage(AiMessage.from((String)answer)).build();
		}
	}
}
