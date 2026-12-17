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
package org.olat.core.commons.services.ai.ui;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.apache.logging.log4j.Logger;
import org.olat.core.commons.services.ai.AiFeature;
import org.olat.core.commons.services.ai.AiModule;
import org.olat.core.commons.services.ai.AiSPI;
import org.olat.core.commons.services.ai.AiSpeechService;
import org.olat.core.commons.services.ai.conversation.manager.AiReplyCleaner;
import org.olat.core.commons.services.ai.conversation.manager.CallSpec;
import org.olat.core.commons.services.ai.conversation.manager.ConversationAiClient;
import org.olat.core.commons.services.ai.conversation.manager.ConversationAiClient.ModelCall;
import org.olat.core.commons.services.ai.conversation.manager.ConversationAiException;
import org.olat.core.commons.services.ai.speech.AiSpeechAudio;
import org.olat.core.commons.services.ai.speech.AiSpeechException;
import org.olat.core.commons.services.ai.speech.AiTranscription;
import org.olat.core.dispatcher.mapper.Mapper;
import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.Component;
import org.olat.core.gui.components.link.Link;
import org.olat.core.gui.components.link.LinkFactory;
import org.olat.core.gui.components.velocity.VelocityContainer;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.control.controller.BasicController;
import org.olat.core.gui.media.DefaultMediaResource;
import org.olat.core.gui.media.MediaResource;
import org.olat.core.logging.Tracing;
import org.olat.core.util.Formatter;
import org.olat.core.util.StringHelper;
import org.springframework.beans.factory.annotation.Autowired;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.exception.HttpException;

/**
 * The test of the administration for the Communication Trainer, speech to
 * text and text to speech, with the provider, the model and the voice that
 * the form shows, saved or not:
 * <ul>
 * <li><b>Communication Trainer.</b> A short conversation of
 * {@link #COMM_TRAINER_LEARNER_TURNS} fixed turns with a fixed instruction,
 * through the conversation engine ({@link ConversationAiClient}): the same
 * limiter, deadline and AI usage log as the feature. Each call gets the
 * whole conversation so far.</li>
 * <li><b>Speech to text.</b> Transcribes a bundled recording of a synthetic
 * voice ({@link #SPEECH_SAMPLE}) and shows the transcript next to the
 * spoken text.</li>
 * <li><b>Text to speech.</b> Speaks one fixed sentence and offers the audio
 * for playback.</li>
 * </ul>
 * The test runs on a virtual thread of the conversation engine. While it
 * runs, the dialog shows the AI pulse animation and a hidden link polls the
 * result every {@link #POLL_DELAY_MS} ms. The usage log rows have no usage
 * context, as the other tests of the administration. The texts of the model
 * are untrusted and escaped; an error names fixed words, an exception class
 * or an HTTP status, never a body of the provider. The audio reaches the
 * browser through a mapper of this controller: the content security policy
 * allows no <code>data:</code> URL for media.
 *
 * Initial date: 2026-12-17<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class AiLiveTestController extends BasicController {

	private static final Logger log = Tracing.createLoggerFor(AiLiveTestController.class);

	/** The delay of the poll while the test runs */
	static final int POLL_DELAY_MS = 1500;

	static final String COMM_TRAINER_INSTRUCTION = "You play Alex, a friendly employee of the IT help desk of a university. "
			+ "A person calls because they cannot log in to the learning platform. Stay in your role. "
			+ "Answer in one or two short sentences, in plain text without markup.";
	static final List<String> COMM_TRAINER_LEARNER_TURNS = List.of(
			"Hello, I cannot log in to the learning platform since this morning.",
			"It says that my password is wrong, but I did not change it.",
			"Thank you. How long does it take until I can log in again?");
	/** The output token cap of one reply, at most the value of the form */
	static final int COMM_TRAINER_MAX_OUTPUT_TOKENS = 1000;
	/** The deadline of one reply, at most the timeout of the form */
	static final Duration COMM_TRAINER_MAX_DEADLINE = Duration.ofSeconds(20);
	static final String COMM_TRAINER_CALL_NAME = "Administration test";

	/** A recording of a synthetic voice, on the class path of this package */
	static final String SPEECH_SAMPLE = "_resources/speech_test_sample_en.mp3";
	static final String SPEECH_SAMPLE_TYPE = "audio/mpeg";
	static final String SPEECH_SAMPLE_LANGUAGE = "en";
	static final String SPEECH_SAMPLE_TEXT = "Good morning, I would like to talk with you about the planning for next week. "
			+ "I have noticed that the deadlines were moved several times recently, and I would like to understand "
			+ "what the reason is.";

	enum Kind { COMM_TRAINER, SPEECH_TO_TEXT, TEXT_TO_SPEECH }

	private final Kind kind;
	private final VelocityContainer mainVC;
	private final Link pollLink;
	private final Result result = new Result();
	private final long startedMillis;
	private final long maxWaitMillis;
	private boolean finished;

	@Autowired
	private AiModule aiModule;
	@Autowired
	private ConversationAiClient conversationAiClient;
	@Autowired
	private AiSpeechService aiSpeechService;

	private AiLiveTestController(UserRequest ureq, WindowControl wControl, Kind kind, String spiId, String model,
			long maxWaitMillis) {
		super(ureq, wControl);
		this.kind = kind;
		this.maxWaitMillis = maxWaitMillis;
		startedMillis = System.currentTimeMillis();

		mainVC = createVelocityContainer("ai_live_test");
		mainVC.contextPut("kind", kind.name());
		AiSPI spi = aiModule.resolveProvider(spiId);
		mainVC.contextPut("provider", spi == null ? spiId : spi.getName());
		mainVC.contextPut("model", model);
		mainVC.contextPut("pollDelayMs", Integer.valueOf(POLL_DELAY_MS));
		pollLink = LinkFactory.createCustomLink("ai_test_poll", "poll", "", Link.NONTRANSLATED | Link.LINK_CUSTOM_CSS, mainVC, this);
		pollLink.setCustomEnabledLinkCSS("o_sel_ai_test_poll");
		pollLink.setSuppressDirtyFormWarning(true);
		putInitialPanel(mainVC);
	}

	/**
	 * @param spiId The provider of the form
	 * @param model The model of the form
	 * @param maxOutputTokens The output token cap of the form
	 * @param timeoutSeconds The timeout of the form
	 */
	public static AiLiveTestController commTrainer(UserRequest ureq, WindowControl wControl, String spiId, String model,
			int maxOutputTokens, int timeoutSeconds) {
		Duration timeout = Duration.ofSeconds(Math.max(1, timeoutSeconds));
		Duration deadline = timeout.compareTo(COMM_TRAINER_MAX_DEADLINE) < 0 ? timeout : COMM_TRAINER_MAX_DEADLINE;
		int tokens = maxOutputTokens > 0 ? Math.min(maxOutputTokens, COMM_TRAINER_MAX_OUTPUT_TOKENS) : COMM_TRAINER_MAX_OUTPUT_TOKENS;
		CallSpec spec = new CallSpec(COMM_TRAINER_CALL_NAME, spiId, model, tokens, deadline,
				AiFeature.CommTrainer.getType(), false);
		long maxWait = COMM_TRAINER_LEARNER_TURNS.size() * deadline.toMillis() + 10_000l;
		AiLiveTestController ctrl = new AiLiveTestController(ureq, wControl, Kind.COMM_TRAINER, spiId, model, maxWait);
		ctrl.mainVC.contextPut("instruction", COMM_TRAINER_INSTRUCTION);
		ctrl.start(() -> ctrl.runCommTrainer(spec));
		ctrl.updateUI(ureq);
		return ctrl;
	}

	/**
	 * @param spiId The provider of the form
	 * @param model The model of the form
	 */
	public static AiLiveTestController speechToText(UserRequest ureq, WindowControl wControl, String spiId, String model) {
		long maxWait = AiSpeechService.TRANSCRIPTION_DEADLINE.toMillis() + 10_000l;
		AiLiveTestController ctrl = new AiLiveTestController(ureq, wControl, Kind.SPEECH_TO_TEXT, spiId, model, maxWait);
		ctrl.mainVC.contextPut("expectedText", SPEECH_SAMPLE_TEXT);
		byte[] sample = loadSample();
		if (sample == null) {
			ctrl.result.fail("ai.live.test.error.sample", null);
			ctrl.result.done = true;
		} else {
			ctrl.mainVC.contextPut("sampleUrl", ctrl.registerAudio(ureq, sample, SPEECH_SAMPLE_TYPE));
			ctrl.start(() -> ctrl.runSpeechToText(sample, spiId, model));
		}
		ctrl.updateUI(ureq);
		return ctrl;
	}

	/**
	 * @param spiId The provider of the form
	 * @param model The model of the form
	 * @param voice The voice of the form
	 */
	public static AiLiveTestController textToSpeech(UserRequest ureq, WindowControl wControl, String spiId, String model,
			String voice) {
		long maxWait = AiSpeechService.SYNTHESIS_DEADLINE.toMillis() + 10_000l;
		AiLiveTestController ctrl = new AiLiveTestController(ureq, wControl, Kind.TEXT_TO_SPEECH, spiId, model, maxWait);
		String sentence = ctrl.translate("ai.live.test.tts.sentence");
		ctrl.mainVC.contextPut("voice", voice);
		ctrl.mainVC.contextPut("sentence", sentence);
		ctrl.start(() -> ctrl.runTextToSpeech(sentence, spiId, model, voice));
		ctrl.updateUI(ureq);
		return ctrl;
	}

	private void start(Runnable test) {
		try {
			conversationAiClient.execute(() -> {
				try {
					test.run();
				} catch (Exception e) {
					log.warn("AI administration test of {} failed: {}", kind, e.getClass().getSimpleName());
					result.fail("ai.live.test.error.failed", e.getClass().getSimpleName());
				} finally {
					result.totalMillis = System.currentTimeMillis() - startedMillis;
					result.done = true;
				}
			});
		} catch (RuntimeException e) {
			result.fail("ai.live.test.error.failed", e.getClass().getSimpleName());
			result.done = true;
		}
	}

	// ------ The tests, on the virtual thread ------

	private void runCommTrainer(CallSpec spec) {
		List<ChatMessage> messages = new ArrayList<>();
		messages.add(SystemMessage.from(COMM_TRAINER_INSTRUCTION));
		for (String learnerTurn : COMM_TRAINER_LEARNER_TURNS) {
			if (result.cancelled) {
				return;
			}
			messages.add(UserMessage.from(learnerTurn));
			long start = System.nanoTime();
			ModelCall call;
			try {
				call = conversationAiClient.call(spec, messages, null);
			} catch (ConversationAiException e) {
				result.fail(e.isBusy() ? "ai.live.test.error.busy" : "ai.live.test.error.failed", describe(e));
				return;
			}
			long millis = elapsedMillis(start);
			String reply = AiReplyCleaner.clean(call.text());
			if (!StringHelper.containsNonWhitespace(reply)) {
				String finishReason = call.response() == null || call.response().finishReason() == null
						? "-" : call.response().finishReason().name();
				result.turns.add(new Turn(learnerTurn, "", millis));
				result.fail("ai.live.test.error.empty.reply", finishReason);
				return;
			}
			reply = reply.trim();
			result.turns.add(new Turn(learnerTurn, reply, millis));
			messages.add(AiMessage.from(reply));
		}
	}

	private void runSpeechToText(byte[] sample, String spiId, String model) {
		long start = System.nanoTime();
		try {
			AiTranscription transcription = aiSpeechService.transcribe(sample, SPEECH_SAMPLE_TYPE, SPEECH_SAMPLE_LANGUAGE,
					spiId, model, null);
			result.callMillis = elapsedMillis(start);
			result.transcript = transcription.text();
		} catch (AiSpeechException e) {
			result.callMillis = elapsedMillis(start);
			// fixed words, an exception class or the HTTP status, see AiSpeechException
			result.fail("ai.live.test.error.failed", e.getMessage());
		}
	}

	private void runTextToSpeech(String sentence, String spiId, String model, String voice) {
		long start = System.nanoTime();
		try {
			AiSpeechAudio audio = aiSpeechService.synthesize(sentence, spiId, model, voice, null);
			result.callMillis = elapsedMillis(start);
			result.audio = audio;
		} catch (AiSpeechException e) {
			result.callMillis = elapsedMillis(start);
			// fixed words, an exception class or the HTTP status, see AiSpeechException
			result.fail("ai.live.test.error.failed", e.getMessage());
		}
	}

	/**
	 * @return The exception class, the class of its cause and the HTTP status
	 *         of the provider, never a message of the provider
	 */
	static String describe(ConversationAiException e) {
		StringBuilder sb = new StringBuilder(e.getClass().getSimpleName());
		Throwable cause = e.getCause();
		if (cause != null) {
			sb.append(", ").append(cause.getClass().getSimpleName());
		}
		Throwable current = cause;
		for (int depth = 0; current != null && depth < 10; depth++) {
			if (current instanceof HttpException httpException) {
				sb.append(", HTTP ").append(httpException.statusCode());
				break;
			}
			current = current.getCause();
		}
		return sb.toString();
	}

	private static long elapsedMillis(long startNanos) {
		return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
	}

	static byte[] loadSample() {
		try (InputStream in = AiLiveTestController.class.getResourceAsStream(SPEECH_SAMPLE)) {
			return in == null ? null : in.readAllBytes();
		} catch (IOException e) {
			log.warn("Cannot read the speech sample of the AI administration test: {}", e.getClass().getSimpleName());
			return null;
		}
	}

	// ------ The dialog ------

	@Override
	protected void event(UserRequest ureq, Component source, Event event) {
		if (source == pollLink) {
			doPoll(ureq);
		}
	}

	private void doPoll(UserRequest ureq) {
		if (!finished && !result.done && System.currentTimeMillis() - startedMillis > maxWaitMillis) {
			result.cancelled = true;
			result.fail("ai.live.test.error.timeout", null);
			result.done = true;
		}
		updateUI(ureq);
	}

	private void updateUI(UserRequest ureq) {
		boolean done = result.done;
		mainVC.contextPut("running", Boolean.valueOf(!done));
		mainVC.contextPut("turns", List.copyOf(result.turns));
		if (done && !finished) {
			finished = true;
			mainVC.contextPut("totalTime", formatMillis(result.totalMillis));
			if (result.callMillis > 0) {
				mainVC.contextPut("callTime", formatMillis(result.callMillis));
			}
			mainVC.contextPut("transcript", result.transcript);
			AiSpeechAudio audio = result.audio;
			if (audio != null) {
				mainVC.contextPut("audioUrl", registerAudio(ureq, audio.data(), audio.contentType()));
				mainVC.contextPut("audioType", audio.contentType());
				mainVC.contextPut("audioSize", Formatter.formatBytes(audio.data().length));
			}
			if (result.errorKey != null) {
				String arg = result.errorArg == null ? "" : result.errorArg;
				mainVC.contextPut("error", translate(result.errorKey, arg));
			}
		}
		mainVC.setDirty(true);
	}

	private String formatMillis(long millis) {
		return translate("ai.live.test.millis", Long.toString(millis));
	}

	private String registerAudio(UserRequest ureq, byte[] data, String contentType) {
		return registerMapper(ureq, new AudioMapper(data, contentType));
	}

	@Override
	protected void doDispose() {
		// the thread stops before its next call
		result.cancelled = true;
		super.doDispose();
	}

	/**
	 * The state of the test, written by the virtual thread and read by the
	 * poll.
	 */
	private static final class Result {

		private volatile boolean done;
		private volatile boolean cancelled;
		private final List<Turn> turns = new CopyOnWriteArrayList<>();
		private volatile long totalMillis;
		private volatile long callMillis;
		private volatile String transcript;
		private volatile AiSpeechAudio audio;
		private volatile String errorKey;
		private volatile String errorArg;

		private void fail(String key, String arg) {
			if (errorKey == null) {
				errorArg = arg;
				errorKey = key;
			}
		}
	}

	/**
	 * One turn of the conversation test.
	 *
	 * @param learner The fixed turn of the learner
	 * @param reply The reply of the model, cleaned, empty if there was none
	 * @param millis The duration of the call
	 */
	public record Turn(String learner, String reply, long millis) {
		//
	}

	/**
	 * Serves one audio of the test, with byte ranges for the player of the
	 * browser.
	 */
	private static class AudioMapper implements Mapper {

		private final byte[] data;
		private final String contentType;

		AudioMapper(byte[] data, String contentType) {
			this.data = data;
			this.contentType = contentType;
		}

		@Override
		public MediaResource handle(String relPath, HttpServletRequest request) {
			return new AudioResource(data, contentType);
		}
	}

	private static class AudioResource extends DefaultMediaResource {

		private final byte[] data;

		AudioResource(byte[] data, String contentType) {
			this.data = data;
			setContentType(contentType);
			setSize(Long.valueOf(data.length));
		}

		@Override
		public boolean acceptRanges() {
			return true;
		}

		@Override
		public InputStream getInputStream() {
			return new ByteArrayInputStream(data);
		}

		@Override
		public void prepare(HttpServletResponse hres) {
			hres.setHeader("Cache-Control", "private, no-store");
			hres.setHeader("X-Content-Type-Options", "nosniff");
		}
	}
}
