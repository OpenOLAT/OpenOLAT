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
package org.olat.modules.commtrainer.manager;

import java.text.Normalizer;
import java.time.Duration;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.logging.log4j.Logger;
import org.olat.core.commons.persistence.DB;
import org.olat.core.commons.services.ai.AiFeature;
import org.olat.core.commons.services.ai.content.AiContentHardener;
import org.olat.core.commons.services.ai.conversation.manager.CallSpec;
import org.olat.core.commons.services.ai.conversation.manager.ConversationAiClient;
import org.olat.core.commons.services.ai.conversation.manager.ConversationAiClient.ModelCall;
import org.olat.core.commons.services.ai.conversation.manager.ConversationAiException;
import org.olat.core.commons.services.ai.conversation.MarkupFilter;
import org.olat.core.commons.services.ai.conversation.manager.ModelTextLog;
import org.olat.core.commons.services.ai.model.AiUsageContext;
import org.olat.core.id.Identity;
import org.olat.core.logging.Tracing;
import org.olat.core.util.DateUtils;
import org.olat.core.util.StringHelper;
import org.olat.modules.commtrainer.CommTrainerModule;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModel;
import org.olat.modules.commtrainer.manager.CommTrainerTurnCalls.TrainerCall;
import org.olat.modules.commtrainer.manager.ScenarioAiReply.Draft;
import org.olat.modules.commtrainer.manager.ScenarioAiReply.RefusedReplyException;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.repository.RepositoryEntry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;

/**
 * The AI help for a new scenario in the course editor, an adaptive guide:
 * after the description and after each answer of the Author,
 * {@link #next(Identity, Request, AiUsageContext)} lets the AI decide the
 * next step from the description and all questions with their answers so
 * far: the next most useful question with a proposed answer, or "done". An
 * answer can correct the AI; the next call takes it into account. The code
 * stops after {@link #MAX_QUESTIONS} questions without a further call.
 * "Another proposal" and "Proposal from my answer"
 * ({@link #suggest(Identity, Request, String, String, String, AiUsageContext)})
 * let the AI propose a different answer to the same question, the second
 * one built on the text of the Author; "Create
 * scenario with AI" ({@link #create(Identity, Request, AiUsageContext)})
 * lets the AI write all fields of a scenario except the criteria from the
 * description and the questions with their answers. The instructions of
 * the AI roles of a conversation are still compiled from the scenario
 * without an AI call;
 * this help only drafts the fields, as an Author would type them, and the
 * course editor checks them as Author input.
 * <p>
 * The calls use the AI feature {@link AiFeature#CommTrainer}: its provider,
 * model and AI usage log, its output token cap and timeout as upper bounds
 * ({@link CommTrainerTurnCalls#spec(TrainerCall)}). One attempt per click,
 * no retry loop. The prompts are in {@link ScenarioAiPrompt}, the parsing of
 * the replies in {@link ScenarioAiReply}.
 * <p>
 * Cost protection: a person has at most
 * {@link CommTrainerModule#getMaxScenarioHelpPerDay()} calls per day, counted
 * in the AI usage log (context type {@link #USAGE_CONTEXT_TYPE}, on all
 * nodes), and one call at a time on this node. Every call counts: a guided
 * run takes one call per question, one per other proposal and one creation.
 * <p>
 * Trust boundary: the description and the answers of the Author go to the
 * AI provider, the reply of the AI is untrusted. The questions come from an
 * earlier reply of the AI: they are untrusted too and go, as the texts of
 * the Author, only into the user message. No text reaches a log line: the
 * log names the call, lengths and exception classes only.
 * <p>
 * An imported file ({@link FileInput}) can take the place of the
 * description: the text of a file that is not in the scenario format, or
 * the known fields of a file in the format with missing fields. Both are
 * untrusted texts of the Author in the user message. The guide asks only
 * about the missing fields, and the code keeps every known field of the
 * file verbatim ({@link #withKnownFields(Draft, FileInput)}).
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
@Service
public class ScenarioAiHelp {

	private static final Logger log = Tracing.createLoggerFor(ScenarioAiHelp.class);

	/** The context type of the AI usage log rows of the help */
	public static final String USAGE_CONTEXT_TYPE = "commtrainer-scenario-help";
	/** The most characters of the description of the Author */
	public static final int MAX_DESCRIPTION_LENGTH = 4000;
	/**
	 * The most characters of the text of an imported file that takes the
	 * place of the description: three times the description. With the 8
	 * answers of at most 1,000 characters the user message stays below
	 * 21,000 characters, about 6,000 tokens. A longer text is refused, never
	 * cut.
	 */
	public static final int MAX_SOURCE_LENGTH = 12000;
	/** The most characters of the answer of the Author to one question */
	public static final int MAX_ANSWER_LENGTH = 1000;
	/** The most characters of an answer that the AI proposes */
	public static final int MAX_SUGGESTION_LENGTH = 600;
	/** The most characters of the name of an own model */
	public static final int MAX_MODEL_NAME_LENGTH = 255;
	/** The most questions of one guided run, a hard cap of the code */
	public static final int MAX_QUESTIONS = 8;
	/** The most characters of one question */
	public static final int MAX_QUESTION_LENGTH = 300;

	/** An HTML comment, also one without its end: the comment runs to the end of the text */
	private static final Pattern HTML_COMMENT = Pattern.compile("<!--.*?(?:-->|\\z)", Pattern.DOTALL);
	/**
	 * The next step: a question of up to 300 and a proposal of up to 600
	 * characters in a JSON object are about 350 tokens
	 */
	static final TrainerCall NEXT = new TrainerCall("Scenario help next", 800, Duration.ofSeconds(30), false);
	/** Another proposal: up to 600 characters in a JSON object are about 250 tokens */
	static final TrainerCall SUGGEST = new TrainerCall("Scenario help suggest", 600, Duration.ofSeconds(30), false);
	/**
	 * The scenario. The longest example of the release without criteria has
	 * about 13,500 characters of JSON, about 4,000 tokens: the call asks for
	 * 16,384 tokens and 90 s, so that a model with reasoning has room to
	 * think. The token cap of the feature
	 * (<code>ai.comm.trainer.max.output.tokens</code>, default 16384) and its
	 * timeout (<code>ai.comm.trainer.timeout.seconds</code>, default 90)
	 * stay the upper bounds. A heavy call: it leaves permits for the turns of
	 * the conversations.
	 */
	static final TrainerCall CREATE = new TrainerCall("Scenario help create", 16384, Duration.ofSeconds(90), true);

	/** Why a call of the help gives no result */
	public enum Failure {
		/** The AI feature of the trainer is off or not configured */
		DISABLED,
		/** The person has reached the most calls of the day */
		LIMIT,
		/** A call of the same person is still running */
		RUNNING,
		/** No free permit in time or HTTP 429 */
		BUSY,
		/** The call took longer than its deadline */
		TIMEOUT,
		/** The provider failed or the call could not run */
		FAILED,
		/** The reply cannot be used */
		REFUSED,
		/** The reply stopped at the output token cap */
		TOO_LONG
	}

	/**
	 * A call of the help gives no result. The message never holds a text of
	 * the Author or of the AI.
	 */
	public static class HelpException extends RuntimeException {

		private static final long serialVersionUID = -2961436092733711830L;

		private final Failure failure;

		public HelpException(Failure failure, String message, Throwable cause) {
			super(message, cause);
			this.failure = failure;
		}

		public Failure getFailure() {
			return failure;
		}
	}

	/**
	 * The next step of the guide that the AI decided.
	 *
	 * @param done true if the AI has no further question
	 * @param question The next question to the Author, plain text,
	 *        <code>null</code> if done
	 * @param proposal The proposed answer to the question, plain text,
	 *        <code>null</code> if done
	 */
	public record NextStep(boolean done, String question, String proposal) {

		/** No further question */
		public static final NextStep DONE = new NextStep(true, null, null);
	}

	/**
	 * A question of the AI with the answer of the Author.
	 *
	 * @param question The question of the AI, plain text
	 * @param answer The answer of the Author, plain text, <code>null</code>
	 *        or blank if the AI decides
	 */
	public record QuestionAnswer(String question, String answer) {

		/**
		 * @return true if the Author answered the question
		 */
		public boolean isAnswered() {
			return StringHelper.containsNonWhitespace(answer);
		}
	}

	/**
	 * The input of the Author.
	 *
	 * @param model The communication model, not <code>null</code>
	 * @param modelName The name of the own model (<code>Custom</code>),
	 *        <code>null</code> for a model of OpenOlat
	 * @param language The language code of the scenario
	 * @param medium The medium of the scenario
	 * @param description The description of the Author, plain text
	 * @param answers The questions of the AI with the answers of the
	 *        Author, in the order of the questions, can be empty
	 * @param questionLanguage The language code of the questions to the
	 *        Author, the language of the user interface of the Author
	 * @param country The country code of the locale of the Author, for the
	 *        wording of the scenario, <code>null</code> or empty if unknown
	 * @param file The imported file that the guide completes,
	 *        <code>null</code> for a description of the Author
	 */
	public record Request(CommunicationModel model, String modelName, String language, CommTrainerMedium medium,
			String description, List<QuestionAnswer> answers, String questionLanguage, String country, FileInput file) {

		public Request {
			answers = answers == null ? List.of() : List.copyOf(answers);
		}

		/**
		 * A request with a description of the Author, without a file.
		 */
		public Request(CommunicationModel model, String modelName, String language, CommTrainerMedium medium,
				String description, List<QuestionAnswer> answers, String questionLanguage, String country) {
			this(model, modelName, language, medium, description, answers, questionLanguage, country, null);
		}

		/**
		 * @param pairs Other questions with their answers
		 * @return The same input with these questions and answers
		 */
		public Request withAnswers(List<QuestionAnswer> pairs) {
			return new Request(model, modelName, language, medium, description, pairs, questionLanguage, country, file);
		}
	}

	/**
	 * An imported file that the guide completes, untrusted content of the
	 * Author: a file that is not in the scenario format gives its text
	 * ({@link #ofText(String)}), a file in the format with missing or invalid
	 * fields its known fields ({@link #ofFields(CommTrainerScenario, List, List)}).
	 *
	 * @param sourceText The text of the file in place of the description,
	 *        <code>null</code> for a file in the format
	 * @param known The scenario of the file in the format, <code>null</code>
	 *        for a text
	 * @param knownFields The keys of the known fields of the file: the code
	 *        keeps them ({@link ScenarioImportMerge#merge})
	 * @param missingFields The keys of the fields that the AI writes
	 * @param knownText The known fields as JSON, the data for the AI,
	 *        <code>null</code> for a text
	 */
	public record FileInput(String sourceText, CommTrainerScenario known, List<String> knownFields,
			List<String> missingFields, String knownText) {

		public FileInput {
			knownFields = knownFields == null ? List.of() : List.copyOf(knownFields);
			missingFields = missingFields == null ? List.of() : List.copyOf(missingFields);
		}

		/**
		 * @param text The text of a file that is not in the scenario format
		 */
		public static FileInput ofText(String text) {
			return new FileInput(text, null, List.of(), List.of(), null);
		}

		/**
		 * @param file The scenario of a file in the format
		 * @param knownFields Its known fields
		 * @param missingFields The fields that the AI writes
		 */
		public static FileInput ofFields(CommTrainerScenario file, List<String> knownFields, List<String> missingFields) {
			return new FileInput(null, file, knownFields, missingFields,
					ScenarioAiPrompt.knownFieldsJson(ScenarioImportMerge.knownOnly(file, knownFields)));
		}

		/**
		 * @return true for the text of a file that is not in the format
		 */
		public boolean isText() {
			return sourceText != null;
		}
	}

	private final CommTrainerTurnCalls turnCalls;
	private final ConversationAiClient aiClient;
	private final CommTrainerModule trainerModule;
	private final AiContentHardener contentHardener;
	private final DB dbInstance;
	/** The persons with a running call on this node */
	private final Set<Long> running = ConcurrentHashMap.newKeySet();

	@Autowired
	public ScenarioAiHelp(CommTrainerTurnCalls turnCalls, ConversationAiClient aiClient, CommTrainerModule trainerModule,
			AiContentHardener contentHardener, DB dbInstance) {
		this.turnCalls = turnCalls;
		this.aiClient = aiClient;
		this.trainerModule = trainerModule;
		this.contentHardener = contentHardener;
		this.dbInstance = dbInstance;
	}

	/**
	 * @return true if the AI feature of the trainer is on and configured
	 */
	public boolean isAvailable() {
		return turnCalls.isEnabled();
	}

	/**
	 * @param identity The Author
	 * @return true if the AI feature is available and the person has calls
	 *         left today: the dialog offers the AI help for an import
	 */
	public boolean hasCallsLeft(Identity identity) {
		if (!isAvailable()) {
			return false;
		}
		int limit = getMaxCallsPerDay();
		return limit <= 0 || countCallsSince(identity.getKey(), DateUtils.getStartOfDay(new Date())) < limit;
	}

	/**
	 * @return The most calls of one person per day, 0 for no limit
	 */
	public int getMaxCallsPerDay() {
		return trainerModule.getMaxScenarioHelpPerDay();
	}

	/**
	 * @param identity The Author
	 * @param courseEntry The course
	 * @param nodeIdent The ident of the course element
	 * @param locale The locale of the Author
	 * @return The usage context of one call, with its own id
	 */
	public static AiUsageContext usageContext(Identity identity, RepositoryEntry courseEntry, String nodeIdent,
			Locale locale) {
		return AiUsageContext.builder()
				.usageContextType(USAGE_CONTEXT_TYPE)
				.usageContextId(AiUsageContext.createContextId())
				.identity(identity)
				.resourceType(courseEntry == null ? null : "RepositoryEntry")
				.resourceId(courseEntry == null ? null : courseEntry.getKey())
				.resourceSubId(nodeIdent)
				.locale(locale)
				.build();
	}

	/**
	 * The next step of the guide in the calling thread. With
	 * {@link #MAX_QUESTIONS} answered questions the guide is done without a
	 * call.
	 *
	 * @param request The input of the Author with all questions and answers
	 *        so far
	 * @return The next question with its proposal, or done
	 * @throws HelpException With the reason of the failure
	 */
	public NextStep next(Identity identity, Request request, AiUsageContext ctx) {
		if (isLastQuestionAnswered(request)) {
			return NextStep.DONE;
		}
		begin(identity, request);
		try {
			return callNext(request, ctx);
		} finally {
			end(identity);
		}
	}

	/**
	 * "Create scenario with AI" in the calling thread.
	 *
	 * @return The scenario of the AI and the refused fields
	 * @throws HelpException With the reason of the failure
	 */
	public Draft create(Identity identity, Request request, AiUsageContext ctx) {
		begin(identity, request);
		try {
			return callCreate(request, ctx);
		} finally {
			end(identity);
		}
	}

	/**
	 * "Another proposal" or "Proposal from my answer" in the calling thread:
	 * the AI proposes another answer to one question that fits the
	 * description and the answers of the earlier questions. With a draft of
	 * the Author the proposal completes and phrases the draft.
	 *
	 * @param request The input of the Author with the earlier questions and
	 *        their answers
	 * @param question The question to answer, a question of the AI
	 * @param earlierProposal The proposal that the Author does not want, the
	 *        new one differs from it, can be <code>null</code>
	 * @param authorDraft The text of the Author that the proposal builds on,
	 *        binding, can be <code>null</code>
	 * @return The proposed answer, plain text of at most
	 *         {@link #MAX_SUGGESTION_LENGTH} characters
	 * @throws HelpException With the reason of the failure
	 */
	public String suggest(Identity identity, Request request, String question, String earlierProposal,
			String authorDraft, AiUsageContext ctx) {
		checkSuggestion(question, earlierProposal, authorDraft);
		begin(identity, request);
		try {
			return callSuggest(request, question, earlierProposal, authorDraft, ctx);
		} finally {
			end(identity);
		}
	}

	/**
	 * Checks the input, the running call and the daily limit in the calling
	 * thread, then runs the call on a virtual thread of the engine.
	 *
	 * @return The next step; completes exceptionally with a
	 *         {@link HelpException}
	 * @throws HelpException If the call cannot start
	 * @see #next(Identity, Request, AiUsageContext)
	 */
	public CompletableFuture<NextStep> startNext(Identity identity, Request request, AiUsageContext ctx) {
		if (isLastQuestionAnswered(request)) {
			return CompletableFuture.completedFuture(NextStep.DONE);
		}
		return start(identity, request, r -> callNext(r, ctx));
	}

	private static boolean isLastQuestionAnswered(Request request) {
		return request != null && request.answers().size() >= MAX_QUESTIONS;
	}

	/**
	 * @return The scenario; completes exceptionally with a
	 *         {@link HelpException}
	 * @throws HelpException If the call cannot start
	 * @see #startNext(Identity, Request, AiUsageContext)
	 */
	public CompletableFuture<Draft> startCreate(Identity identity, Request request, AiUsageContext ctx) {
		return start(identity, request, r -> callCreate(r, ctx));
	}

	/**
	 * @return The proposed answer; completes exceptionally with a
	 *         {@link HelpException}
	 * @throws HelpException If the call cannot start
	 * @see #suggest(Identity, Request, String, String, String, AiUsageContext)
	 */
	public CompletableFuture<String> startSuggest(Identity identity, Request request, String question,
			String earlierProposal, String authorDraft, AiUsageContext ctx) {
		checkSuggestion(question, earlierProposal, authorDraft);
		return start(identity, request, r -> callSuggest(r, question, earlierProposal, authorDraft, ctx));
	}

	private <T> CompletableFuture<T> start(Identity identity, Request request, Function<Request, T> call) {
		begin(identity, request);
		CompletableFuture<T> future = new CompletableFuture<>();
		try {
			aiClient.execute(() -> {
				try {
					future.complete(call.apply(request));
				} catch (HelpException e) {
					future.completeExceptionally(e);
				} catch (Exception e) {
					log.warn("Communication Trainer scenario help failed: {}", e.getClass().getSimpleName());
					future.completeExceptionally(new HelpException(Failure.FAILED, "Scenario help failed", e));
				} finally {
					end(identity);
				}
			});
		} catch (RuntimeException e) {
			end(identity);
			throw new HelpException(Failure.FAILED, "Scenario help cannot start", e);
		}
		return future;
	}

	/**
	 * Checks the feature, the input, the running call of the person and the
	 * daily limit. Takes the place of the person in the running calls.
	 */
	private void begin(Identity identity, Request request) {
		if (!isAvailable()) {
			throw new HelpException(Failure.DISABLED, "AI feature of the Communication Trainer is off", null);
		}
		checkRequest(request);
		if (!running.add(identity.getKey())) {
			throw new HelpException(Failure.RUNNING, "Scenario help of the person is still running", null);
		}
		try {
			int limit = getMaxCallsPerDay();
			if (limit > 0 && countCallsSince(identity.getKey(), DateUtils.getStartOfDay(new Date())) >= limit) {
				log.info("Communication Trainer scenario help refused by the daily limit");
				throw new HelpException(Failure.LIMIT, "Daily limit of the scenario help reached", null);
			}
		} catch (RuntimeException e) {
			end(identity);
			throw e;
		}
	}

	private void end(Identity identity) {
		running.remove(identity.getKey());
	}

	private static void checkRequest(Request request) {
		if (request == null || request.model() == null || !CommunicationModel.isLanguage(request.language())
				|| !isValidInput(request.description(), request.file())
				|| request.answers().size() > MAX_QUESTIONS
				|| !request.answers().stream().allMatch(ScenarioAiHelp::isValid)
				|| (request.model().isCustom() && (!StringHelper.containsNonWhitespace(request.modelName())
						|| request.modelName().length() > MAX_MODEL_NAME_LENGTH))) {
			throw new IllegalArgumentException("Invalid input of the scenario help");
		}
	}

	/**
	 * A description of the Author, or a file: the text of the file within
	 * its limit, or the scenario of the file with the fields to write.
	 */
	private static boolean isValidInput(String description, FileInput file) {
		if (description != null && (description.length() > MAX_DESCRIPTION_LENGTH
				|| InstructionInputGuard.checkAuthorText(description) != null)) {
			return false;
		}
		if (file == null) {
			return StringHelper.containsNonWhitespace(description);
		}
		if (file.isText()) {
			return StringHelper.containsNonWhitespace(file.sourceText()) && file.sourceText().length() <= MAX_SOURCE_LENGTH;
		}
		return file.known() != null && file.knownText() != null && !file.missingFields().isEmpty();
	}

	private static boolean isValid(QuestionAnswer pair) {
		return pair != null && isValidQuestion(pair.question())
				&& (pair.answer() == null || pair.answer().length() <= MAX_ANSWER_LENGTH);
	}

	private static boolean isValidQuestion(String question) {
		return StringHelper.containsNonWhitespace(question) && question.length() <= MAX_QUESTION_LENGTH;
	}

	private static void checkSuggestion(String question, String earlierProposal, String authorDraft) {
		if (!isValidQuestion(question) || (earlierProposal != null && earlierProposal.length() > MAX_ANSWER_LENGTH)
				|| (authorDraft != null && authorDraft.length() > MAX_ANSWER_LENGTH)) {
			throw new IllegalArgumentException("Invalid input of the scenario help");
		}
	}

	/**
	 * @param identityKey The person
	 * @param since The start of the period
	 * @return The number of calls of the help of the person since the date
	 */
	protected int countCallsSince(Long identityKey, Date since) {
		Long count = dbInstance.getCurrentEntityManager()
				.createQuery("select count(log.key) from aiusagelog log where log.aiFeature=:aiFeature"
						+ " and log.usageContextType=:contextType and log.identity.key=:identityKey and log.creationDate>=:since", Long.class)
				.setParameter("aiFeature", AiFeature.CommTrainer.getType())
				.setParameter("contextType", USAGE_CONTEXT_TYPE)
				.setParameter("identityKey", identityKey)
				.setParameter("since", since)
				.getSingleResult();
		return count == null ? 0 : count.intValue();
	}

	private NextStep callNext(Request request, AiUsageContext ctx) {
		String boundary = boundary();
		List<ChatMessage> messages = List.of(
				SystemMessage.from(ScenarioAiPrompt.nextSystem(request.model(), request.language(), request.medium(),
						request.questionLanguage(), request.country(), request.answers().size(), missingFields(request), boundary)),
				UserMessage.from(ScenarioAiPrompt.userMessage(harden(request), boundary)));
		ModelCall call = call(NEXT, messages, ctx);
		try {
			return ScenarioAiReply.parseNextStep(call.text());
		} catch (RefusedReplyException e) {
			throw refused(call, e);
		}
	}

	private String callSuggest(Request request, String question, String earlierProposal, String authorDraft,
			AiUsageContext ctx) {
		String boundary = boundary();
		// the earlier questions only with an answer: an open one says nothing about the scene
		Request answered = request.withAnswers(request.answers().stream()
				.filter(QuestionAnswer::isAnswered)
				.toList());
		List<ChatMessage> messages = List.of(
				SystemMessage.from(ScenarioAiPrompt.suggestSystem(request.model(), request.language(), request.medium(),
						request.country(), boundary)),
				UserMessage.from(ScenarioAiPrompt.suggestUserMessage(harden(answered), harden(question),
						harden(earlierProposal), harden(authorDraft), boundary)));
		ModelCall call = call(SUGGEST, messages, ctx);
		try {
			return ScenarioAiReply.parseSuggestion(call.text());
		} catch (RefusedReplyException e) {
			throw refused(call, e);
		}
	}

	private Draft callCreate(Request request, AiUsageContext ctx) {
		String boundary = boundary();
		int maxLearnerTurns = trainerModule.getMaxLearnerTurns();
		List<ChatMessage> messages = List.of(
				SystemMessage.from(ScenarioAiPrompt.createSystem(request.model(), request.language(), request.medium(),
						request.country(), maxLearnerTurns, missingFields(request), boundary)),
				UserMessage.from(ScenarioAiPrompt.userMessage(harden(request), boundary)));
		ModelCall call = call(CREATE, messages, ctx);
		try {
			Draft draft = withKnownFields(ScenarioAiReply.parseScenario(call.text(), request, maxLearnerTurns), request.file());
			log.info("Communication Trainer scenario help created a scenario ({} characters, {} refused fields)",
					call.text().length(), draft.refusedFields().size());
			return draft;
		} catch (RefusedReplyException e) {
			throw refused(call, e);
		}
	}

	private static List<String> missingFields(Request request) {
		return request.file() == null ? List.of() : request.file().missingFields();
	}

	/**
	 * The code keeps the known fields of a file: the scenario of the AI
	 * fills only the other fields, whatever it wrote in the known ones.
	 *
	 * @param draft The scenario of the AI
	 * @param file The imported file, can be <code>null</code>
	 * @return The draft with the known fields of the file
	 */
	static Draft withKnownFields(Draft draft, FileInput file) {
		if (file == null || file.known() == null) {
			return draft;
		}
		CommTrainerScenario merged = ScenarioImportMerge.merge(file.known(), file.knownFields(), draft.scenario());
		List<String> refused = draft.refusedFields().stream()
				.filter(field -> !file.knownFields().contains(field))
				.toList();
		return new Draft(merged, refused);
	}

	/**
	 * One model call. A reply that stopped at the token cap is refused.
	 */
	private ModelCall call(TrainerCall trainerCall, List<ChatMessage> messages, AiUsageContext ctx) {
		ModelCall call;
		try {
			CallSpec spec = turnCalls.spec(trainerCall);
			call = aiClient.call(spec, messages, ctx);
		} catch (ConversationAiException e) {
			// logged by the client, without text
			Failure failure;
			if (e.isBusy()) {
				failure = Failure.BUSY;
			} else if (hasTimeout(e)) {
				failure = Failure.TIMEOUT;
			} else if (!isAvailable()) {
				failure = Failure.DISABLED;
			} else {
				failure = Failure.FAILED;
			}
			throw new HelpException(failure, trainerCall.name() + " call failed", e);
		}
		if (call.isTruncated()) {
			HelpException e = new HelpException(Failure.TOO_LONG, trainerCall.name() + " reply stopped at the token cap", null);
			aiClient.markFailed(call, e);
			log.warn("Communication Trainer {} reply stopped at the output token cap {}", trainerCall.name(),
					ModelTextLog.toLogText(call.text()));
			throw e;
		}
		return call;
	}

	private HelpException refused(ModelCall call, RefusedReplyException cause) {
		HelpException e = new HelpException(Failure.REFUSED, cause.getMessage(), null);
		aiClient.markFailed(call, e);
		ModelTextLog.logParseFailure(log, "Communication Trainer scenario help reply refused: " + cause.getMessage(),
				call.text(), null);
		return e;
	}

	private static boolean hasTimeout(Throwable e) {
		Throwable current = e;
		for (int depth = 0; current != null && depth < 10; depth++) {
			if (current instanceof TimeoutException) {
				return true;
			}
			current = current.getCause();
		}
		return false;
	}

	/**
	 * @return The request with the texts of the Author scrubbed of known
	 *         injection patterns
	 */
	private Request harden(Request request) {
		List<QuestionAnswer> answers = request.answers().stream()
				.map(pair -> new QuestionAnswer(harden(pair.question()), harden(pair.answer())))
				.toList();
		FileInput file = request.file();
		if (file != null) {
			String sourceText = file.sourceText() == null ? null : cleanSourceText(file.sourceText()).text();
			file = new FileInput(harden(sourceText), file.known(), file.knownFields(), file.missingFields(),
					harden(file.knownText()));
		}
		return new Request(request.model(), harden(request.modelName()), request.language(), request.medium(),
				harden(request.description()), answers, request.questionLanguage(), request.country(), file);
	}

	private String harden(String text) {
		return text == null ? null : contentHardener.harden(text).text();
	}

	/**
	 * The text of a file for the AI help, cleaned.
	 *
	 * @param text The text
	 * @param removedPassages The number of removed comments and redacted
	 *        phrases, for the notice to the Author
	 */
	public record SourceText(String text, int removedPassages) {
		//
	}

	/**
	 * Cleans the text of a file that is not in the scenario format before
	 * the AI help gets it: removes the characters that the character rule of
	 * the guard refuses (invisible and control characters), normalises the
	 * text (NFKC), removes HTML comments and other HTML markup, and replaces
	 * each phrase of the override rule of the guard by the marker of the
	 * content hardener. The file is not refused: the AI help reads it as data.
	 *
	 * @param text The text of the file
	 * @return The cleaned text and the number of removed comments and
	 *         redacted phrases
	 */
	public static SourceText cleanSourceText(String text) {
		if (text == null) {
			return new SourceText(null, 0);
		}
		String cleaned = Normalizer.normalize(InstructionInputGuard.removeRejectedCharacters(text), Normalizer.Form.NFKC);
		int removed = 0;
		Matcher comments = HTML_COMMENT.matcher(cleaned);
		StringBuilder sb = new StringBuilder(cleaned.length());
		while (comments.find()) {
			removed++;
			comments.appendReplacement(sb, "");
		}
		comments.appendTail(sb);
		cleaned = MarkupFilter.removeMarkup(sb.toString());
		for (Pattern pattern : InstructionInputGuard.OVERRIDE_PATTERNS) {
			Matcher m = pattern.matcher(cleaned);
			sb = new StringBuilder(cleaned.length());
			boolean found = false;
			while (m.find()) {
				removed++;
				found = true;
				m.appendReplacement(sb, Matcher.quoteReplacement(AiContentHardener.REDACTION_MARKER));
			}
			if (found) {
				m.appendTail(sb);
				cleaned = sb.toString();
			}
		}
		return new SourceText(cleaned, removed);
	}

	/**
	 * @return A random id for the tags of the user message
	 */
	static String boundary() {
		return UUID.randomUUID().toString().replace("-", "").substring(0, 16);
	}
}
