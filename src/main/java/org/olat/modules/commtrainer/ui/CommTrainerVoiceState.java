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

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

import org.apache.logging.log4j.Logger;
import org.olat.core.commons.services.ai.speech.AiSpeechAudio;
import org.olat.core.logging.Tracing;
import org.olat.core.util.StringHelper;
import org.olat.modules.commtrainer.model.CommTrainerSpeaker;
import org.olat.modules.commtrainer.model.CommTrainerTurn;

/**
 * The audio of the newest reply of the Simulated person in one run
 * controller: synthesised once, kept in memory for that reply only. A new
 * reply replaces it. The synthesis runs outside the lock; requests for the
 * same reply wait for the same result. The run controller can start the
 * synthesis of a new reply on an executor before the browser asks for it
 * ({@link #startReplyAudio(String, Supplier, Executor)}); the request of
 * the browser then joins it. The budget of the voice calls is not
 * here: it belongs to the conversation, see
 * <code>CommTrainerSession</code> (security check of 1 Dec 2026,
 * I-1).
 * <p>
 * Thread safe: the audio request runs on servlet threads of the mapper,
 * <code>clearAudio()</code> on the UI thread.
 *
 * Initial date: 2026-11-19<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerVoiceState {

	private static final Logger log = Tracing.createLoggerFor(CommTrainerVoiceState.class);

	/** Longer than the 20 s deadline of the synthesis call */
	static final long AUDIO_WAIT_SECONDS = 25L;

	private final Object audioLock = new Object();
	/** The key of the cached reply, <code>null</code> if none */
	private String audioKey;
	/** The audio of the cached reply; completes with <code>null</code> if the synthesis failed */
	private CompletableFuture<AiSpeechAudio> audioFuture;

	/**
	 * @param sessionId The id of the Communication Trainer session
	 * @param turnNumber The number of the turn
	 * @return The key of the reply audio, used in the URL of the mapper
	 */
	public static String replyKey(String sessionId, int turnNumber) {
		return sessionId + "/" + turnNumber;
	}

	/**
	 * @param turns The turns of the session
	 * @return The newest turn of the Simulated person with a text, or
	 *         <code>null</code>
	 */
	public static CommTrainerTurn lastSimulatedPersonTurn(List<CommTrainerTurn> turns) {
		if (turns == null) {
			return null;
		}
		for (int i = turns.size(); i-- > 0; ) {
			CommTrainerTurn turn = turns.get(i);
			if (turn != null && turn.speaker() == CommTrainerSpeaker.SIMULATED_PERSON
					&& StringHelper.containsNonWhitespace(turn.text())) {
				return turn;
			}
		}
		return null;
	}

	/**
	 * The access check of the audio request: only the newest reply of the
	 * Simulated person of the current session can be synthesised. An older
	 * turn, a Learner or Facilitator turn and another session give
	 * <code>null</code>.
	 *
	 * @param currentSessionId The id of the session of the controller
	 * @param turns The turns of that session
	 * @param requestedSessionId The session id of the request
	 * @param turnNumber The turn number of the request
	 * @return The text of the reply, or <code>null</code> if the request is
	 *         not for the newest reply of the current session
	 */
	public static String currentReplyText(String currentSessionId, List<CommTrainerTurn> turns, String requestedSessionId,
			int turnNumber) {
		if (currentSessionId == null || !currentSessionId.equals(requestedSessionId)) {
			return null;
		}
		CommTrainerTurn reply = lastSimulatedPersonTurn(turns);
		if (reply == null || reply.number() != turnNumber) {
			return null;
		}
		return reply.text();
	}

	/**
	 * Returns the audio of a reply. The first request synthesises it outside
	 * the lock; parallel and later requests for the same reply get the same
	 * result. A failed synthesis is kept as well: the reply stays without
	 * audio, and the provider gets no second call for it. A request for
	 * another reply replaces the cached one, thus the cache holds at most one
	 * reply.
	 *
	 * @param key The key of the reply, see {@link #replyKey(String, int)}
	 * @param synthesiser Synthesises the audio, may throw
	 * @return The audio, or <code>null</code> if the synthesis failed, the
	 *         cache was cleared meanwhile, or the wait took too long
	 */
	public AiSpeechAudio replyAudio(String key, Supplier<AiSpeechAudio> synthesiser) {
		CompletableFuture<AiSpeechAudio> future = future(key, synthesiser, Runnable::run);
		try {
			return future.get(AUDIO_WAIT_SECONDS, TimeUnit.SECONDS);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (TimeoutException | ExecutionException | CancellationException e) {
			// no audio
		}
		return null;
	}

	/**
	 * Starts the synthesis of a reply on the executor and returns at once.
	 * Nothing happens if the cache holds this reply already. A later
	 * {@link #replyAudio(String, Supplier)} for the same key waits for this
	 * synthesis and calls no synthesiser of its own: the reply is counted
	 * and synthesised once.
	 *
	 * @param key The key of the reply
	 * @param synthesiser Synthesises the audio, may throw
	 * @param executor Runs the synthesis
	 */
	public void startReplyAudio(String key, Supplier<AiSpeechAudio> synthesiser, Executor executor) {
		future(key, synthesiser, executor);
	}

	/**
	 * @return The future of the reply: the cached one for the same key, else
	 *         a new one whose synthesis runs on the executor. If the executor
	 *         refuses the task, the key is dropped again: a later request
	 *         synthesises on its own thread.
	 */
	private CompletableFuture<AiSpeechAudio> future(String key, Supplier<AiSpeechAudio> synthesiser, Executor executor) {
		Objects.requireNonNull(key, "key");
		CompletableFuture<AiSpeechAudio> future;
		synchronized (audioLock) {
			if (key.equals(audioKey) && audioFuture != null) {
				return audioFuture;
			}
			if (audioFuture != null) {
				audioFuture.cancel(false);
			}
			future = new CompletableFuture<>();
			audioKey = key;
			audioFuture = future;
		}

		try {
			executor.execute(() -> complete(key, future, synthesiser));
		} catch (RuntimeException e) {
			log.info("Communication Trainer voice: cannot start the synthesis of the reply {}", key);
			synchronized (audioLock) {
				if (audioFuture == future) {
					audioKey = null;
					audioFuture = null;
				}
			}
			future.complete(null);
		}
		return future;
	}

	private static void complete(String key, CompletableFuture<AiSpeechAudio> future, Supplier<AiSpeechAudio> synthesiser) {
		AiSpeechAudio result;
		try {
			result = synthesiser.get();
		} catch (Exception e) {
			// the client has logged the cause, without the text
			log.debug("Communication Trainer voice: no audio for the reply {}", key, e);
			result = null;
		}
		// no effect if the cache was cleared meanwhile
		future.complete(result);
	}

	/**
	 * @param key The key of a reply
	 * @return true if the synthesis of this reply has ended without audio:
	 *         the cache keeps the failure, the reply gets no second call
	 */
	public boolean isFailed(String key) {
		synchronized (audioLock) {
			return key != null && key.equals(audioKey) && audioFuture != null && audioFuture.isDone()
					&& !audioFuture.isCancelled() && audioFuture.getNow(null) == null;
		}
	}

	/**
	 * Drops the cached audio. Never waits for a running synthesis.
	 */
	public void clearAudio() {
		synchronized (audioLock) {
			if (audioFuture != null) {
				audioFuture.cancel(false);
			}
			audioKey = null;
			audioFuture = null;
		}
	}
}
