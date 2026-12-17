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

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;

import jakarta.annotation.PreDestroy;

import org.apache.logging.log4j.Logger;
import org.olat.core.commons.persistence.DBFactory;
import org.olat.core.commons.services.ai.AiModule;
import org.olat.core.commons.services.ai.AiSPI;
import org.olat.core.commons.services.ai.manager.AiLoggingChatModel;
import org.olat.core.commons.services.ai.manager.AiUsageLogDAO;
import org.olat.core.commons.services.ai.manager.AiUsageLoggedException;
import org.olat.core.commons.services.ai.model.AiUsageContext;
import org.olat.core.logging.Tracing;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.exception.HttpException;
import dev.langchain4j.exception.RateLimitException;
import dev.langchain4j.model.ModelProvider;
import dev.langchain4j.model.chat.Capability;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.ChatRequestParameters;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.output.FinishReason;

/**
 * The model calls of a conversation and the threads that run them.
 * <ul>
 * <li><b>Call.</b> {@link #call(CallSpec, List, AiUsageContext)} runs one
 * synchronous call with the provider, the model, the token cap and the
 * deadline of the {@link CallSpec} that the caller built, and writes the AI
 * usage log. It returns the full <code>ChatResponse</code> (tool calls,
 * finish reason, token usage).</li>
 * <li><b>Limiter.</b> One fair semaphore per provider (<code>spiId</code>)
 * on this node, shared by every user of the engine, bounds the calls that
 * run at the same time (<code>ai.conversation.max.concurrent.calls</code>,
 * at least 2). A heavy call holds at most half of the permits. A caller can
 * take several permits together ({@link #acquire(String, int, boolean, Duration, BooleanSupplier)}),
 * for example the two calls of one turn. The wait for a permit counts into
 * the deadline of the call. No permit in time: a busy failure. A caller
 * whose conversation was discarded gives up before it takes a permit.</li>
 * <li><b>Executor.</b> {@link #execute(Runnable)} runs a task of the caller
 * on a virtual thread and closes the database session of the thread at the
 * end. No task uses the shared AI pools of the task executor.</li>
 * </ul>
 * <p>
 * The provider model has no retry of the LangChain4j retry policy
 * (<code>maxRetries</code> 0): the retry is the button of the user. With the
 * library default, LangChain4j retries a call twice, also on HTTP 429, after
 * a wait of 1 s and 1.5 s plus up to 20 % jitter, and logs each retry at the
 * level <code>warn</code> with the provider body. The timeout of the
 * provider model is a socket inactivity timeout, not a total time, thus the
 * client runs the HTTP call on a virtual thread and stops waiting when the
 * deadline is over, see {@link DeadlineChatModel}. With 0 retries the
 * Apache HttpClient of the call does not repeat a request on HTTP 429 and
 * 503 either: one logical call is one request to the provider.
 * <p>
 * The client also builds the transcript block of the monitor and the
 * evaluation calls: the Learner text reaches the model as data between two
 * tags that the text cannot close.
 * <p>
 * No log line holds a Learner text, a model text, an instruction or a
 * provider body, at no level.
 *
 * Initial date: 2026-11-30<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
@Service
public class ConversationAiClient {

	private static final Logger log = Tracing.createLoggerFor(ConversationAiClient.class);

	/** A turn takes two permits together */
	public static final int MIN_PERMITS = 2;
	/** The wait for a permit checks the abandoned flag of the caller this often */
	private static final long ABANDON_CHECK_NANOS = TimeUnit.MILLISECONDS.toNanos(200);

	private static final String TRANSCRIPT_OPEN = "<transcript>";
	private static final String TRANSCRIPT_CLOSE = "</transcript>";
	/** The start of an opening or closing transcript tag, also with whitespace, without the end of the tag */
	private static final Pattern TRANSCRIPT_TAG = Pattern.compile("<\\s*/?\\s*transcript", Pattern.CASE_INSENSITIVE);

	private final AiModule aiModule;
	private final AiUsageLogDAO aiUsageLogDAO;
	private final int maxConcurrentCalls;
	private final Map<String,Limiter> limiters = new ConcurrentHashMap<>();
	private final ExecutorService callExecutor = Executors.newThreadPerTaskExecutor(
			Thread.ofVirtual().name("conversation-ai-call-", 0).factory());

	/**
	 * @param aiModule The AI module
	 * @param aiUsageLogDAO The AI usage log
	 * @param maxConcurrentCalls The most calls per provider on this node that
	 *        run at the same time, at least {@link #MIN_PERMITS}
	 */
	@Autowired
	public ConversationAiClient(AiModule aiModule, AiUsageLogDAO aiUsageLogDAO,
			@Value("${ai.conversation.max.concurrent.calls:16}") int maxConcurrentCalls) {
		this.aiModule = aiModule;
		this.aiUsageLogDAO = aiUsageLogDAO;
		this.maxConcurrentCalls = Math.max(MIN_PERMITS, maxConcurrentCalls);
	}

	@PreDestroy
	public void destroy() {
		callExecutor.shutdownNow();
	}

	/**
	 * Runs the task on a new virtual thread. The task runs outside the
	 * request: it must not throw, an exception is logged. The database
	 * session of the thread is closed at the end.
	 *
	 * @param task The task
	 * @throws RejectedExecutionException After the shutdown of the client
	 */
	public void execute(Runnable task) {
		callExecutor.execute(() -> {
			try {
				task.run();
			} catch (Throwable e) {
				log.error("Conversation task failed", e);
			} finally {
				try {
					closeDbSession();
				} catch (Exception e) {
					log.warn("Cannot close the database session of a conversation task", e);
				}
			}
		});
	}

	/**
	 * Test seam. Commits and closes the database session of the thread.
	 */
	protected void closeDbSession() {
		DBFactory.getInstance().commitAndCloseSession();
	}

	/**
	 * Test seam. Commits the transaction of the thread before a model call,
	 * thus the thread holds no JDBC connection during the call.
	 */
	protected void commitDb() {
		DBFactory.getInstance().commit();
	}

	/**
	 * Takes several permits of the limiter of the provider together, for
	 * example the two calls of one turn that run at the same time. Each
	 * permit goes to one call; {@link Permit#release()} gives it back, a
	 * second release does nothing.
	 *
	 * @param spiId The provider
	 * @param count The number of permits, 1 or more
	 * @param heavy true for heavy calls, see {@link CallSpec#heavy()}
	 * @param wait The most time to wait
	 * @param abandoned true if the caller does not need the calls any more,
	 *        checked while waiting
	 * @return The permits
	 * @throws ConversationAiException A busy failure if the permits are not
	 *         free in time; a failure that is not busy if the caller
	 *         abandoned the calls or the thread was interrupted
	 */
	public List<Permit> acquire(String spiId, int count, boolean heavy, Duration wait, BooleanSupplier abandoned) {
		Limiter limiter = limiters.computeIfAbsent(spiId == null ? "" : spiId, id -> new Limiter(maxConcurrentCalls));
		long start = System.nanoTime();
		long end = start + wait.toNanos();
		if (heavy && !tryAcquire(limiter.heavy, count, end, abandoned)) {
			throw ConversationAiException.busy("No free permit of the heavy calls of the provider " + spiId, null);
		}
		boolean acquired = false;
		try {
			acquired = tryAcquire(limiter.all, count, end, abandoned);
		} finally {
			// on the deadline, an abandoned call and an interrupt alike
			if (!acquired && heavy) {
				limiter.heavy.release(count);
			}
		}
		if (!acquired) {
			throw ConversationAiException.busy("No free permit of the provider " + spiId, null);
		}
		List<Permit> permits = new ArrayList<>(count);
		for (int i = 0; i < count; i++) {
			permits.add(new Permit(limiter, heavy, start));
		}
		return permits;
	}

	/**
	 * @return true if the permits were taken in time, false on the deadline
	 * @throws ConversationAiException If the caller abandoned the call or the
	 *         thread was interrupted
	 */
	private static boolean tryAcquire(Semaphore semaphore, int count, long endNanos, BooleanSupplier abandoned) {
		try {
			while (true) {
				if (abandoned != null && abandoned.getAsBoolean()) {
					throw new ConversationAiException("Call abandoned before it got a permit");
				}
				long left = endNanos - System.nanoTime();
				if (left <= 0) {
					return false;
				}
				if (semaphore.tryAcquire(count, Math.min(left, ABANDON_CHECK_NANOS), TimeUnit.NANOSECONDS)) {
					return true;
				}
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new ConversationAiException("Interrupted while waiting for a permit", e);
		}
	}

	/**
	 * One call with its own permit: waits for the permit at most the
	 * deadline of the call.
	 *
	 * @param spec The call
	 * @param messages The messages of the call
	 * @param ctx The usage context
	 * @return The response and the key of its usage log row
	 * @throws ConversationAiException On any failure, logged at the level
	 *         <code>warn</code>; busy if no permit was free in time or the
	 *         provider answered HTTP 429
	 */
	public ModelCall call(CallSpec spec, List<ChatMessage> messages, AiUsageContext ctx) {
		Permit permit;
		try {
			permit = acquire(spec.spiId(), 1, spec.heavy(), spec.deadline(), null).get(0);
		} catch (ConversationAiException e) {
			log.warn("Conversation {} call without a permit [session={}]: busy", spec.name(), contextId(ctx));
			throw e;
		}
		return call(spec, messages, ctx, permit);
	}

	/**
	 * One call with a permit that the caller took before. The deadline of
	 * the call counts from the request of the permit. The permit is released
	 * at the end of the call.
	 *
	 * @param spec The call
	 * @param messages The messages of the call
	 * @param ctx The usage context
	 * @param permit The permit of the call
	 * @return The response and the key of its usage log row
	 * @throws ConversationAiException On any failure, logged at the level
	 *         <code>warn</code>; busy if the deadline was over before the
	 *         call or the provider answered HTTP 429
	 */
	public ModelCall call(CallSpec spec, List<ChatMessage> messages, AiUsageContext ctx, Permit permit) {
		try {
			Duration remaining = spec.deadline().minusNanos(permit.elapsedNanos());
			if (remaining.isNegative() || remaining.isZero()) {
				throw ConversationAiException.busy("The deadline was over in the queue", null);
			}
			ChatModel model = buildModel(spec, remaining, ctx);
			ChatResponse response = model.chat(ChatRequest.builder().messages(messages).build());
			Long logKey = model instanceof AiLoggingChatModel loggingModel ? loggingModel.getLogKey() : null;
			return new ModelCall(response, logKey);
		} catch (ConversationAiException e) {
			log.warn("Conversation {} call failed [session={}]: {}", spec.name(), contextId(ctx), e.getMessage());
			throw e;
		} catch (Exception e) {
			Throwable cause = e instanceof AiUsageLoggedException && e.getCause() != null ? e.getCause() : e;
			// class and HTTP status only, at every level: the message of a
			// provider exception can quote the request
			log.warn("Conversation {} call failed [session={}]: {}", spec.name(), contextId(ctx), describe(cause));
			if (isRateLimit(cause)) {
				throw ConversationAiException.busy(spec.name() + " call refused by the provider (rate limit)", cause);
			}
			throw new ConversationAiException(spec.name() + " call failed", cause);
		} finally {
			permit.release();
		}
	}

	/**
	 * Test seam.
	 *
	 * @param spec The call
	 * @param timeout The time left for the call
	 * @param ctx The usage context
	 * @return The model of the call without library retries, with the
	 *         deadline and the AI usage log
	 * @throws ConversationAiException If the provider is not configured or
	 *         not available
	 */
	protected ChatModel buildModel(CallSpec spec, Duration timeout, AiUsageContext ctx) {
		AiSPI spi = aiModule.resolveProvider(spec.spiId());
		if (spi == null) {
			throw new ConversationAiException("AI provider of the feature " + spec.aiFeature() + " is not configured or not available");
		}
		ChatModel model = spi.buildChatModel(spec.model(), spec.maxOutputTokens(), timeout, 0);
		ChatModel deadlineModel = new DeadlineChatModel(model, timeout, callExecutor, this::commitDb);
		// no prompt, no Learner text and no reply in a log line, also at the level debug
		return new AiLoggingChatModel(deadlineModel, aiUsageLogDAO, spi.getId(), spec.aiFeature(), ctx, false);
	}

	/**
	 * The call returned, but the reply is not usable: the usage log row
	 * changes from SUCCESS to FAILED, like the post-call failures of the
	 * essay grading.
	 *
	 * @param call The call
	 * @param cause Why the reply is not usable
	 */
	public void markFailed(ModelCall call, Exception cause) {
		if (aiUsageLogDAO != null && call != null && call.usageLogKey() != null) {
			try {
				aiUsageLogDAO.updateAsFailed(call.usageLogKey(), cause);
			} catch (Exception e) {
				log.warn("Cannot mark the AI usage log of a conversation call as failed", e);
			}
		}
	}

	/**
	 * The transcript between the tags <code>&lt;transcript&gt;</code> and
	 * <code>&lt;/transcript&gt;</code> on their own lines. The transcript text
	 * holds no start of a transcript tag, thus a Learner cannot close the
	 * block.
	 *
	 * @param transcript The formatted transcript, see {@code TranscriptFormatter} of the course element
	 * @return The transcript block
	 */
	public static String transcriptBlock(String transcript) {
		return TRANSCRIPT_OPEN + "\n" + removeTranscriptTags(transcript) + "\n" + TRANSCRIPT_CLOSE;
	}

	/**
	 * Removes <code>&lt;transcript</code> and <code>&lt;/transcript</code>,
	 * case insensitive, until none is left: a removal can join two parts to
	 * a new tag.
	 *
	 * @param text The text
	 * @return The text without the start of a transcript tag
	 */
	public static String removeTranscriptTags(String text) {
		String cleaned = text;
		String previous;
		do {
			previous = cleaned;
			cleaned = TRANSCRIPT_TAG.matcher(cleaned).replaceAll("");
		} while (!cleaned.equals(previous));
		return cleaned;
	}

	/**
	 * @param ctx The usage context, can be <code>null</code>
	 * @return The id of the usage context for a log line
	 */
	public static String contextId(AiUsageContext ctx) {
		return ctx == null ? "-" : ctx.usageContextId();
	}

	/**
	 * The exception class and the HTTP status of the provider, if any. The
	 * message is not logged here: the response body of a provider error can
	 * quote the request with the Learner text.
	 */
	private static String describe(Throwable cause) {
		StringBuilder sb = new StringBuilder(cause.getClass().getSimpleName());
		Throwable current = cause;
		for (int depth = 0; current != null && depth < 10; depth++) {
			if (current instanceof HttpException httpException) {
				sb.append(" (HTTP ").append(httpException.statusCode()).append(')');
				break;
			}
			current = current.getCause();
		}
		return sb.toString();
	}

	/**
	 * @return true if the provider refused the call with HTTP 429
	 */
	private static boolean isRateLimit(Throwable cause) {
		Throwable current = cause;
		for (int depth = 0; current != null && depth < 10; depth++) {
			if (current instanceof RateLimitException
					|| (current instanceof HttpException httpException && httpException.statusCode() == 429)) {
				return true;
			}
			current = current.getCause();
		}
		return false;
	}

	/**
	 * @param response The response of the provider
	 * @param usageLogKey The key of the usage log row of the call, can be
	 *        <code>null</code>
	 */
	public record ModelCall(ChatResponse response, Long usageLogKey) {

		/**
		 * @return The text of the reply, an empty string for a reply without
		 *         text, never <code>null</code>
		 */
		public String text() {
			AiMessage aiMessage = response == null ? null : response.aiMessage();
			return aiMessage == null || aiMessage.text() == null ? "" : aiMessage.text();
		}

		/**
		 * @return true if the reply stopped at the output token cap
		 */
		public boolean isTruncated() {
			return response != null && response.finishReason() == FinishReason.LENGTH;
		}
	}

	/**
	 * The two semaphores of one provider: all calls, and the heavy calls
	 * with half of the permits.
	 */
	private static final class Limiter {

		private final Semaphore all;
		private final Semaphore heavy;

		private Limiter(int permits) {
			all = new Semaphore(permits, true);
			heavy = new Semaphore(Math.max(1, permits / 2), true);
		}
	}

	/**
	 * One permit of the limiter of a provider. The first release gives it
	 * back, a later release does nothing.
	 */
	public static final class Permit {

		private final Limiter limiter;
		private final boolean heavy;
		private final long requestNanos;
		private final AtomicBoolean released = new AtomicBoolean();

		private Permit(Limiter limiter, boolean heavy, long requestNanos) {
			this.limiter = limiter;
			this.heavy = heavy;
			this.requestNanos = requestNanos;
		}

		/**
		 * @return The time since the request of the permit, the wait in the
		 *         queue included
		 */
		long elapsedNanos() {
			return System.nanoTime() - requestNanos;
		}

		public void release() {
			if (released.compareAndSet(false, true)) {
				limiter.all.release();
				if (heavy) {
					limiter.heavy.release();
				}
			}
		}
	}

	/**
	 * Runs the call of the delegate on the executor and waits at most the
	 * deadline. After the deadline, the call is cancelled with an interrupt
	 * and a {@link ConversationAiException} is thrown. An exception of the
	 * delegate becomes a {@link ConversationAiException} with the class and
	 * the HTTP status as message and the exception as cause: the message of a
	 * provider exception can hold the provider body with the Learner text,
	 * and {@link AiLoggingChatModel} stores the message of the exception it
	 * sees in the usage log. An <code>Error</code> is thrown unchanged. The
	 * usage log stays on the calling
	 * thread: wrap this model with {@link AiLoggingChatModel}, not the
	 * other way round.
	 * <p>
	 * <code>beforeCall</code> runs on the calling thread before the
	 * delegate call. The client commits the DB transaction there, thus the
	 * calling thread frees its JDBC connection during the model call.
	 */
	public static class DeadlineChatModel implements ChatModel {

		private final ChatModel delegate;
		private final Duration deadline;
		private final ExecutorService executor;
		private final Runnable beforeCall;

		public DeadlineChatModel(ChatModel delegate, Duration deadline, ExecutorService executor, Runnable beforeCall) {
			this.delegate = delegate;
			this.deadline = deadline;
			this.executor = executor;
			this.beforeCall = beforeCall;
		}

		@Override
		public ChatResponse chat(ChatRequest request) {
			if (beforeCall != null) {
				beforeCall.run();
			}

			Future<ChatResponse> future;
			try {
				future = executor.submit(() -> delegate.chat(request));
			} catch (RejectedExecutionException e) {
				throw new ConversationAiException("Model call rejected", e);
			}

			try {
				return future.get(deadline.toMillis(), TimeUnit.MILLISECONDS);
			} catch (TimeoutException e) {
				future.cancel(true);
				throw new ConversationAiException("Model call exceeded the deadline of " + deadline.toMillis() + " ms", e);
			} catch (InterruptedException e) {
				future.cancel(true);
				Thread.currentThread().interrupt();
				throw new ConversationAiException("Model call interrupted", e);
			} catch (ExecutionException e) {
				Throwable cause = e.getCause();
				if (cause instanceof ConversationAiException conversationException) {
					throw conversationException;
				}
				if (cause instanceof Error error) {
					throw error;
				}
				// the message of a provider exception can quote the request: the
				// usage log and the log lines get the class and the HTTP status only
				throw new ConversationAiException("Provider call failed: " + describe(cause), cause);
			}
		}

		@Override
		public Set<Capability> supportedCapabilities() {
			return delegate.supportedCapabilities();
		}

		@Override
		public ChatRequestParameters defaultRequestParameters() {
			return delegate.defaultRequestParameters();
		}

		@Override
		public ModelProvider provider() {
			return delegate.provider();
		}
	}
}
