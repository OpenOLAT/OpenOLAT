/**
 * <a href="https://www.openolat.org">
 * OpenOlat - Online Learning and Training</a><br>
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
package org.olat.core.commons.services.ai.spi.generic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.olat.core.commons.services.ai.manager.AiLoggingChatModel;
import org.olat.core.commons.services.ai.manager.AiUsageLogDAO;
import org.olat.core.commons.services.ai.model.AiUsageContext;
import org.olat.core.commons.services.ai.model.AiUsageLogImpl;
import org.olat.test.OlatTestCase;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import dev.langchain4j.model.chat.ChatModel;

/**
 * The retries of LangChain4j against a local stub of an OpenAI-compatible
 * provider that answers every request with an error status. The Spring
 * context is needed for the HTTP client of the AI module.
 * <p>
 * Two retry layers exist: the LangChain4j retry policy (2 retries on every
 * retriable exception, switched off with <code>maxRetries</code> 0) and the
 * default retry strategy of the Apache HttpClient 5 of
 * <code>HttpClientService</code>, which repeats a request once on HTTP 429
 * and 503. With <code>maxRetries</code> 0 the SPI switches off both layers
 * for this model only (security check M-2); the other methods keep both.
 * <p>
 * The output token cap of a call reaches the request body of the provider
 * and the AI usage log.
 *
 * Initial date: 2026-12-01<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class GenericAiSpiInstanceRetryTest extends OlatTestCase {

	private HttpServer stub;
	private final AtomicInteger requests = new AtomicInteger();
	private volatile int status = 500;
	private volatile String lastBody;

	@Before
	public void startStub() throws IOException {
		stub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		stub.createContext("/v1/chat/completions", this::error);
		stub.start();
	}

	@After
	public void stopStub() {
		if (stub != null) {
			stub.stop(0);
		}
	}

	@Test
	public void zeroRetriesSendsOneRequestOnServerError() {
		ChatModel model = instance().buildChatModel("stub-model", 100, Duration.ofSeconds(5), 0);

		assertThatThrownBy(() -> model.chat("Hallo")).isInstanceOf(RuntimeException.class);
		assertThat(requests.get()).isEqualTo(1);
	}

	/**
	 * Log hygiene: without a retry LangChain4j writes no warn line (its
	 * retry line holds the exception with the provider body). With the
	 * library default it does.
	 */
	@Test
	public void zeroRetriesWritesNoRetryWarnLine() {
		CollectingAppender appender = CollectingAppender.attach("dev.langchain4j.internal.RetryUtils");
		try {
			ChatModel model = instance().buildChatModel("stub-model", 100, Duration.ofSeconds(5), 0);
			assertThatThrownBy(() -> model.chat("Hallo")).isInstanceOf(RuntimeException.class);
			assertThat(appender.levels()).doesNotContain(Level.WARN, Level.ERROR);

			ChatModel withLibraryRetries = instance().buildChatModel("stub-model", 100, Duration.ofSeconds(5));
			assertThatThrownBy(() -> withLibraryRetries.chat("Hallo")).isInstanceOf(RuntimeException.class);
			assertThat(appender.levels()).contains(Level.WARN);
		} finally {
			appender.detach();
		}
	}

	/**
	 * Browser check 1.12.2026: the usage log showed no output token cap for
	 * a call of a generic provider. The generic provider sends the cap as
	 * <code>max_completion_tokens</code>; the usage log takes it from there.
	 */
	@Test
	public void tokenCapReachesTheRequestBodyAndTheUsageLog() {
		status = 200;
		ChatModel model = instance().buildChatModel("stub-model", 600, Duration.ofSeconds(5), 0);
		AiUsageLogDAO dao = mock(AiUsageLogDAO.class);
		AiUsageContext ctx = AiUsageContext.builder().usageContextType("test").usageContextId("ctx-1").build();
		ChatModel logging = new AiLoggingChatModel(model, dao, "Generic_99", "comm-trainer", ctx);

		assertThat(logging.chat("Hallo")).isEqualTo("Guten Tag.");

		assertThat(requests.get()).isEqualTo(1);
		assertThat(lastBody).containsPattern("\"max_completion_tokens\"\\s*:\\s*600\\b").doesNotContain("\"max_tokens\"");
		ArgumentCaptor<AiUsageLogImpl> row = ArgumentCaptor.forClass(AiUsageLogImpl.class);
		verify(dao).create(row.capture());
		assertThat(row.getValue().getRequestMaxOutputTokens()).isEqualTo(600L);
	}

	/**
	 * Security check M-2: with 0 retries the Apache HttpClient of the call
	 * does not repeat a 429 or a 503 either: one logical call is one request.
	 */
	@Test
	public void zeroRetriesOn429SendsOneRequest() {
		status = 429;
		ChatModel model = instance().buildChatModel("stub-model", 100, Duration.ofSeconds(5), 0);

		assertThatThrownBy(() -> model.chat("Hallo")).isInstanceOf(RuntimeException.class);
		assertThat(requests.get()).isEqualTo(1);
	}

	@Test
	public void zeroRetriesOn503SendsOneRequest() {
		status = 503;
		ChatModel model = instance().buildChatModel("stub-model", 100, Duration.ofSeconds(5), 0);

		assertThatThrownBy(() -> model.chat("Hallo")).isInstanceOf(RuntimeException.class);
		assertThat(requests.get()).isEqualTo(1);
	}

	/**
	 * The other AI features keep both retry layers: the 3-argument method
	 * still repeats a 503 in the Apache HttpClient.
	 */
	@Test
	public void threeArgumentMethodKeepsTheHttpClientRetry() {
		status = 503;
		ChatModel model = instance().buildChatModel("stub-model", 100, Duration.ofSeconds(5));

		assertThatThrownBy(() -> model.chat("Hallo")).isInstanceOf(RuntimeException.class);
		// 3 calls of LangChain4j, each repeated once by the Apache HttpClient
		assertThat(requests.get()).isEqualTo(6);
	}

	@Test
	public void threeArgumentMethodKeepsLibraryRetries() {
		ChatModel model = instance().buildChatModel("stub-model", 100, Duration.ofSeconds(5));

		assertThatThrownBy(() -> model.chat("Hallo")).isInstanceOf(RuntimeException.class);
		// the LangChain4j default: 2 retries
		assertThat(requests.get()).isEqualTo(3);
	}

	private GenericAiSpiInstance instance() {
		GenericAiSpiInstance instance = new GenericAiSpiInstance(99, null);
		instance.load("Stub", "http://127.0.0.1:" + stub.getAddress().getPort() + "/v1", "stub-key", "stub-model", true);
		return instance;
	}

	private void error(HttpExchange exchange) throws IOException {
		requests.incrementAndGet();
		lastBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
		byte[] body = status == 200
				? ("{\"id\":\"c1\",\"object\":\"chat.completion\",\"model\":\"stub-model\",\"choices\":[{\"index\":0,"
						+ "\"message\":{\"role\":\"assistant\",\"content\":\"Guten Tag.\"},\"finish_reason\":\"stop\"}],"
						+ "\"usage\":{\"prompt_tokens\":5,\"completion_tokens\":3,\"total_tokens\":8}}").getBytes(StandardCharsets.UTF_8)
				: "{\"error\":{\"message\":\"stub error\",\"type\":\"server_error\"}}".getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().add("Content-Type", "application/json");
		exchange.sendResponseHeaders(status, body.length);
		try (OutputStream out = exchange.getResponseBody()) {
			out.write(body);
		}
	}

	/**
	 * Collects the events of a logger.
	 */
	private static final class CollectingAppender extends AbstractAppender {

		private final List<LogEvent> events = new ArrayList<>();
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
			events.add(event.toImmutable());
		}

		synchronized List<Level> levels() {
			return events.stream().map(LogEvent::getLevel).toList();
		}
	}
}
