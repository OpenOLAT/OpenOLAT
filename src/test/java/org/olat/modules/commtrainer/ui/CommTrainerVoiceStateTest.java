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
 * frentix GmbH, http://www.frentix.com
 * <p>
 */
package org.olat.modules.commtrainer.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.Test;
import org.olat.core.commons.services.ai.speech.AiSpeechAudio;
import org.olat.core.commons.services.ai.speech.AiSpeechException;
import org.olat.modules.commtrainer.model.CommTrainerSpeaker;
import org.olat.modules.commtrainer.model.CommTrainerTurn;

/**
 * The reply audio cache of a view. The upload budget moved to the
 * conversation, see <code>CommTrainerSessionTest</code>.
 *
 * Initial date: 2026-11-19<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerVoiceStateTest {

	private static final AiSpeechAudio AUDIO = new AiSpeechAudio("mp3".getBytes(StandardCharsets.US_ASCII), "audio/mpeg");
	private static final String S1 = "7b0c2f1e-1d4a-4c55-9a36-0c1f7f0e2a11";
	private static final String S2 = "0f4e2c1a-9b8d-4e7f-a6b5-c4d3e2f1a0b9";

	private static final List<CommTrainerTurn> TURNS = List.of(
			new CommTrainerTurn(1, CommTrainerSpeaker.SIMULATED_PERSON, "Guten Tag.", null),
			new CommTrainerTurn(2, CommTrainerSpeaker.LEARNER, "Hallo", null),
			new CommTrainerTurn(3, CommTrainerSpeaker.SIMULATED_PERSON, "Das ist eine Frechheit.", null),
			new CommTrainerTurn(3, CommTrainerSpeaker.FACILITATOR, "Hinweis", CommTrainerTurn.CATEGORY_HINT),
			new CommTrainerTurn(4, CommTrainerSpeaker.LEARNER, "Ich verstehe", null));

	@Test
	public void replyAudio_synthesisedOncePerReply() {
		CommTrainerVoiceState state = new CommTrainerVoiceState();
		AtomicInteger calls = new AtomicInteger();

		AiSpeechAudio first = state.replyAudio("s1/2", () -> {
			calls.incrementAndGet();
			return AUDIO;
		});
		AiSpeechAudio second = state.replyAudio("s1/2", () -> {
			calls.incrementAndGet();
			return AUDIO;
		});

		assertThat(first).isSameAs(AUDIO);
		assertThat(second).isSameAs(AUDIO);
		assertThat(calls).hasValue(1);
	}

	/**
	 * A failed synthesis (deadline of the provider): the cache keeps the
	 * failure, the view shows the note instead of the button, and a request
	 * of the browser makes no second call.
	 */
	@Test
	public void isFailed_afterFailedSynthesisOnly() {
		CommTrainerVoiceState state = new CommTrainerVoiceState();
		AtomicInteger calls = new AtomicInteger();
		assertThat(state.isFailed("s1/3")).isFalse();

		state.replyAudio("s1/3", () -> {
			calls.incrementAndGet();
			throw new IllegalStateException("deadline");
		});

		assertThat(state.isFailed("s1/3")).isTrue();
		assertThat(state.isFailed("s1/5")).isFalse();
		assertThat(state.isFailed(null)).isFalse();
		assertThat(state.replyAudio("s1/3", () -> {
			calls.incrementAndGet();
			return AUDIO;
		})).isNull();
		assertThat(calls).hasValue(1);

		state.replyAudio("s1/5", () -> AUDIO);
		assertThat(state.isFailed("s1/5")).isFalse();
		state.clearAudio();
		assertThat(state.isFailed("s1/5")).isFalse();
	}

	@Test
	public void replyAudio_parallelRequestsWaitForOneSynthesis() throws Exception {
		CommTrainerVoiceState state = new CommTrainerVoiceState();
		AtomicInteger calls = new AtomicInteger();
		CountDownLatch started = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);

		CompletableFuture<AiSpeechAudio> first = CompletableFuture.supplyAsync(() -> state.replyAudio("s1/2", () -> {
			calls.incrementAndGet();
			started.countDown();
			await(release);
			return AUDIO;
		}));
		assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
		CompletableFuture<AiSpeechAudio> second = CompletableFuture.supplyAsync(() -> state.replyAudio("s1/2", () -> {
			calls.incrementAndGet();
			return null;
		}));
		release.countDown();

		assertThat(first.get(5, TimeUnit.SECONDS)).isSameAs(AUDIO);
		assertThat(second.get(5, TimeUnit.SECONDS)).isSameAs(AUDIO);
		assertThat(calls).hasValue(1);
	}

	@Test
	public void clearAudio_doesNotWaitForSynthesis() throws Exception {
		CommTrainerVoiceState state = new CommTrainerVoiceState();
		CountDownLatch started = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);

		CompletableFuture<AiSpeechAudio> request = CompletableFuture.supplyAsync(() -> state.replyAudio("s1/2", () -> {
			started.countDown();
			await(release);
			return AUDIO;
		}));
		assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();

		long t0 = System.nanoTime();
		state.clearAudio();
		long millis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - t0);
		release.countDown();

		assertThat(millis).isLessThan(1000L);
		// the cleared request gets no audio
		assertThat(request.get(5, TimeUnit.SECONDS)).isNull();
	}

	@Test
	public void replyAudio_newReplyReplacesCache() {
		CommTrainerVoiceState state = new CommTrainerVoiceState();
		AtomicInteger calls = new AtomicInteger();

		state.replyAudio("s1/2", () -> {
			calls.incrementAndGet();
			return AUDIO;
		});
		state.replyAudio("s1/4", () -> {
			calls.incrementAndGet();
			return AUDIO;
		});
		// the old reply is not cached anymore: one entry only
		state.replyAudio("s1/2", () -> {
			calls.incrementAndGet();
			return AUDIO;
		});

		assertThat(calls).hasValue(3);
	}

	@Test
	public void replyAudio_failureIsCached() {
		CommTrainerVoiceState state = new CommTrainerVoiceState();
		AtomicInteger calls = new AtomicInteger();

		AiSpeechAudio first = state.replyAudio("s1/2", () -> {
			calls.incrementAndGet();
			throw new AiSpeechException("Text to speech failed with HTTP 500");
		});
		AiSpeechAudio second = state.replyAudio("s1/2", () -> {
			calls.incrementAndGet();
			return AUDIO;
		});

		assertThat(first).isNull();
		assertThat(second).isNull();
		assertThat(calls).hasValue(1);
	}

	@Test
	public void clearAudio() {
		CommTrainerVoiceState state = new CommTrainerVoiceState();
		AtomicInteger calls = new AtomicInteger();

		state.replyAudio("s1/2", () -> {
			calls.incrementAndGet();
			return AUDIO;
		});
		state.clearAudio();
		state.replyAudio("s1/2", () -> {
			calls.incrementAndGet();
			return AUDIO;
		});

		assertThat(calls).hasValue(2);
	}

	@Test
	public void replyKey() {
		assertThat(CommTrainerVoiceState.replyKey(S1, 5)).isEqualTo(S1 + "/5");
	}

	@Test
	public void currentReplyText_newestReplyOfCurrentSession() {
		assertThat(CommTrainerVoiceState.currentReplyText(S1, TURNS, S1, 3)).isEqualTo("Das ist eine Frechheit.");
	}

	@Test
	public void currentReplyText_olderTurn_isBlocked() {
		assertThat(CommTrainerVoiceState.currentReplyText(S1, TURNS, S1, 1)).isNull();
	}

	@Test
	public void currentReplyText_learnerTurnOrUnknownTurn_isBlocked() {
		assertThat(CommTrainerVoiceState.currentReplyText(S1, TURNS, S1, 4)).isNull();
		assertThat(CommTrainerVoiceState.currentReplyText(S1, TURNS, S1, 2)).isNull();
		assertThat(CommTrainerVoiceState.currentReplyText(S1, TURNS, S1, 99)).isNull();
	}

	@Test
	public void currentReplyText_otherSession_isBlocked() {
		assertThat(CommTrainerVoiceState.currentReplyText(S1, TURNS, S2, 3)).isNull();
		assertThat(CommTrainerVoiceState.currentReplyText(S1, TURNS, null, 3)).isNull();
		assertThat(CommTrainerVoiceState.currentReplyText(null, TURNS, S1, 3)).isNull();
	}

	@Test
	public void currentReplyText_noReply() {
		assertThat(CommTrainerVoiceState.currentReplyText(S1, List.of(), S1, 1)).isNull();
		assertThat(CommTrainerVoiceState.currentReplyText(S1, null, S1, 1)).isNull();
	}

	@Test
	public void lastSimulatedPersonTurn() {
		assertThat(CommTrainerVoiceState.lastSimulatedPersonTurn(TURNS).number()).isEqualTo(3);
	}

	@Test
	public void lastSimulatedPersonTurn_skipsBlank() {
		List<CommTrainerTurn> turns = List.of(
				new CommTrainerTurn(1, CommTrainerSpeaker.SIMULATED_PERSON, "Guten Tag.", null),
				new CommTrainerTurn(2, CommTrainerSpeaker.LEARNER, "Hallo", null),
				new CommTrainerTurn(3, CommTrainerSpeaker.SIMULATED_PERSON, " ", null));

		assertThat(CommTrainerVoiceState.lastSimulatedPersonTurn(turns).number()).isEqualTo(1);
		assertThat(CommTrainerVoiceState.currentReplyText(S1, turns, S1, 3)).isNull();
		assertThat(CommTrainerVoiceState.lastSimulatedPersonTurn(List.of())).isNull();
		assertThat(CommTrainerVoiceState.lastSimulatedPersonTurn(null)).isNull();
	}

	/**
	 * The early synthesis: started on the executor, the later request of the
	 * browser joins it and calls no synthesiser of its own.
	 */
	@Test
	public void startReplyAudio_requestJoinsTheRunningSynthesis() throws Exception {
		CommTrainerVoiceState state = new CommTrainerVoiceState();
		AtomicInteger calls = new AtomicInteger();
		CountDownLatch release = new CountDownLatch(1);
		ExecutorService executor = Executors.newSingleThreadExecutor();
		try {
			state.startReplyAudio("s1/3", () -> {
				calls.incrementAndGet();
				await(release);
				return AUDIO;
			}, executor);
			// a second start for the same reply: nothing new
			state.startReplyAudio("s1/3", () -> {
				calls.incrementAndGet();
				return null;
			}, executor);
			CompletableFuture<AiSpeechAudio> request = CompletableFuture.supplyAsync(() -> state.replyAudio("s1/3", () -> {
				calls.incrementAndGet();
				return null;
			}));
			release.countDown();

			assertThat(request.get(5, TimeUnit.SECONDS)).isSameAs(AUDIO);
			assertThat(calls).hasValue(1);
		} finally {
			executor.shutdownNow();
		}
	}

	@Test
	public void startReplyAudio_finishedSynthesisServesTheRequest() {
		CommTrainerVoiceState state = new CommTrainerVoiceState();
		AtomicInteger calls = new AtomicInteger();

		state.startReplyAudio("s1/3", () -> {
			calls.incrementAndGet();
			return AUDIO;
		}, Runnable::run);
		AiSpeechAudio audio = state.replyAudio("s1/3", () -> {
			calls.incrementAndGet();
			return null;
		});

		assertThat(audio).isSameAs(AUDIO);
		assertThat(calls).hasValue(1);
	}

	/**
	 * An executor that refuses the task: the key is dropped, the request of
	 * the browser synthesises on its own thread.
	 */
	@Test
	public void startReplyAudio_refusedExecutor_requestSynthesises() {
		CommTrainerVoiceState state = new CommTrainerVoiceState();
		AtomicInteger calls = new AtomicInteger();

		state.startReplyAudio("s1/3", () -> {
			calls.incrementAndGet();
			return AUDIO;
		}, task -> {
			throw new RejectedExecutionException("shut down");
		});
		AiSpeechAudio audio = state.replyAudio("s1/3", () -> {
			calls.incrementAndGet();
			return AUDIO;
		});

		assertThat(audio).isSameAs(AUDIO);
		assertThat(calls).hasValue(1);
	}

	private static void await(CountDownLatch latch) {
		try {
			latch.await(5, TimeUnit.SECONDS);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
}
