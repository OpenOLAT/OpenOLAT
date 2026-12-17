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
package org.olat.modules.commtrainer.manager;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import org.apache.logging.log4j.Logger;
import org.olat.core.commons.services.ai.AiFeature;
import org.olat.core.commons.services.ai.AiModule;
import org.olat.core.commons.services.ai.conversation.manager.AiReplyCleaner;
import org.olat.core.commons.services.ai.conversation.manager.CallSpec;
import org.olat.core.commons.services.ai.conversation.manager.ConversationAiClient;
import org.olat.core.commons.services.ai.conversation.manager.ConversationAiClient.ModelCall;
import org.olat.core.commons.services.ai.conversation.manager.ConversationAiClient.Permit;
import org.olat.core.commons.services.ai.conversation.manager.ConversationAiException;
import org.olat.core.commons.services.ai.conversation.manager.ConversationModelConfig;
import org.olat.core.commons.services.ai.model.AiUsageContext;
import org.olat.core.id.Identity;
import org.olat.core.logging.Tracing;
import org.olat.core.util.StringHelper;
import org.olat.modules.commtrainer.model.CommTrainerEndReason;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerSpeaker;
import org.olat.modules.commtrainer.model.CommTrainerTurn;
import org.olat.modules.commtrainer.model.FacilitatorVerdict;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation.CriterionFeedback;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation.SpellingFinding;
import org.olat.repository.RepositoryEntry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;

/**
 * The model calls of the Communication Trainer: the reply of the Simulated
 * person, the verdict of the Facilitator monitor on the last Learner turn,
 * the evaluation of the Facilitator at the end of the conversation and, for
 * a scenario with a spelling criterion, the spelling check of the Learner
 * texts in parallel with the evaluation call. All calls use the provider and the model
 * of the AI feature {@link AiFeature#CommTrainer} and write the AI
 * usage log, through the {@link ConversationAiClient} of the engine.
 * <p>
 * Each call has its own output token cap and deadline ({@link #REPLY},
 * {@link #MONITOR}, {@link #EVALUATION}, {@link #SPELLING_CHECK}), capped by
 * the values of the feature in the administration. A reply that stopped at
 * the token cap is never used: a role break that writes an essay ends there,
 * and a cut JSON object could hold a complete inner object that the parser
 * would take for the result.
 * <p>
 * The calls use the scenario that the conversation started with
 * ({@link ConversationRuntime#getScenario()}); a conversation built from a
 * state alone has no scenario and gets no evaluation.
 * <p>
 * No log line holds a Learner text, a model text or an instruction, at no
 * level: the log names the call, the session id, lengths and counts.
 *
 * Initial date: 2026-11-30<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
@Service
public class CommTrainerTurnCalls implements TurnCalls {

	private static final Logger log = Tracing.createLoggerFor(CommTrainerTurnCalls.class);

	public static final String USAGE_CONTEXT_TYPE = "commtrainer-session";
	/** "[Gespraechsbeginn]" with the umlaut U+00E4, written as number to keep the source ASCII */
	static final String CONVERSATION_START = "[Gespr" + (char)0x00E4 + "chsbeginn]";
	/**
	 * The note after the judge line of the monitor for a spoken Learner turn.
	 * The server sets it, never the browser: only such a turn can be
	 * "unintelligible". It does not name the speech recognition: the words
	 * could make the model take plain spoken words for an error (proto-16).
	 */
	static final String SPOKEN_TURN_NOTE = "The Learner spoke this turn.";
	/** All Unicode line breaks */
	private static final Pattern LINE_BREAKS = Pattern.compile("\\R+");
	/** The last line of the transcript of the evaluation after an abort: the explanation that the Learner read */
	static final String ABORT_REASON_LABEL = "Abort reason that the Learner read:";

	/**
	 * The reply of the Simulated person. The cap of the output tokens is a
	 * safety bound only, it never limits a scenario to short texts: the
	 * instruction sets the length of a reply (today a chat reply has about
	 * 50 words, an e-mail 60 to 150 and a signature).
	 */
	static final TrainerCall REPLY = new TrainerCall("Simulated person", 2000, Duration.ofSeconds(20), false);
	/** The verdict of the Facilitator monitor, a small JSON object */
	static final TrainerCall MONITOR = new TrainerCall("Facilitator verdict", 400, Duration.ofSeconds(20), false);
	/**
	 * The verdict of the monitor in an e-mail scenario. It runs after the
	 * reply with the second permit of the turn, and the deadline counts from
	 * the request of the permits: the monitor keeps its own 20 s after a
	 * reply of up to 20 s.
	 */
	static final TrainerCall MONITOR_AFTER_REPLY = new TrainerCall(MONITOR.name(), MONITOR.maxOutputTokens(),
			REPLY.deadline().plus(MONITOR.deadline()), false);
	/**
	 * The evaluation, measured up to 19 s with 4 to 6 criteria. A form can
	 * have up to {@link ScenarioFields#MAX_CRITERIA} rows, each with its own
	 * feedback: the output limit and the deadline leave room for that. The
	 * deadline holds the wait in the queue.
	 */
	static final TrainerCall EVALUATION = new TrainerCall("Facilitator evaluation", 16384, Duration.ofSeconds(120), true);
	/** The spelling check of an e-mail scenario, in parallel with the evaluation */
	static final TrainerCall SPELLING_CHECK = new TrainerCall("Spelling check", 2048, Duration.ofSeconds(60), true);

	private final AiModule aiModule;
	private final ConversationAiClient aiClient;
	private final ConversationModelConfig modelConfig = new FeatureModelConfig();

	@Autowired
	public CommTrainerTurnCalls(AiModule aiModule, ConversationAiClient aiClient) {
		this.aiModule = aiModule;
		this.aiClient = aiClient;
	}

	/**
	 * @return true if the administrator has switched the feature on and the
	 *         provider and the model are configured
	 */
	public boolean isEnabled() {
		return aiModule.isCommTrainerEnabled() && aiModule.isCommTrainerConfigured();
	}

	@Override
	public boolean isAvailable() {
		return isEnabled();
	}

	/**
	 * @return The AI feature of the Communication Trainer for the engine
	 */
	public ConversationModelConfig getModelConfig() {
		return modelConfig;
	}

	/**
	 * @param sessionId The id of the conversation
	 * @param identity The Learner
	 * @param courseEntry The course
	 * @param nodeIdent The ident of the course element
	 * @param locale The locale of the Learner
	 * @return The usage context for the AI usage log
	 */
	public static AiUsageContext usageContext(String sessionId, Identity identity, RepositoryEntry courseEntry,
			String nodeIdent, Locale locale) {
		return AiUsageContext.builder()
				.usageContextType(USAGE_CONTEXT_TYPE)
				.usageContextId(sessionId)
				.identity(identity)
				.resourceType("RepositoryEntry")
				.resourceId(courseEntry.getKey())
				.resourceSubId(nodeIdent)
				.locale(locale)
				.build();
	}

	@Override
	public List<Permit> acquireTurnPermits(ConversationRuntime conversation) {
		CallSpec reply = spec(REPLY);
		return aiClient.acquire(reply.spiId(), 2, false, reply.deadline(), conversation::isDiscarded);
	}

	@Override
	public String reply(ConversationRuntime conversation, List<CommTrainerTurn> turns, boolean lastReply,
			AiUsageContext ctx, Permit permit) {
		Optional<CommTrainerScenario> scenario = scenarioOf(conversation);
		if (scenario.isEmpty()) {
			log.warn("Communication Trainer Simulated person reply without scenario [session={}]", ConversationAiClient.contextId(ctx));
			throw new ConversationAiException("Scenario of the conversation is not available");
		}
		return simulatedPersonReply(scenario.get(), turns, lastReply, ctx, permit, conversation.getCanary(),
				conversation.isLastLearnerTurnAutomatic());
	}

	@Override
	public FacilitatorVerdict monitor(ConversationRuntime conversation, List<CommTrainerTurn> turns,
			AiUsageContext ctx, Permit permit) {
		Optional<CommTrainerScenario> scenario = scenarioOf(conversation);
		if (scenario.isEmpty()) {
			log.warn("Communication Trainer Facilitator verdict without scenario [session={}]", ConversationAiClient.contextId(ctx));
			return FacilitatorVerdict.fallback();
		}
		return facilitatorVerdict(scenario.get(), turns, ctx, permit, conversation.getCanary(),
				conversation.isLastLearnerTurnSpoken());
	}

	@Override
	public Optional<CommTrainerEvaluation> evaluate(ConversationRuntime conversation, AiUsageContext ctx) {
		Optional<CommTrainerScenario> scenario = scenarioOf(conversation);
		if (scenario.isEmpty()) {
			log.warn("Communication Trainer Facilitator evaluation without scenario [session={}]", ConversationAiClient.contextId(ctx));
			return Optional.empty();
		}
		// the turns that did not count are no part of the evaluation
		return evaluate(scenario.get(), conversation.getModelTurns(), conversation.snapshot().endReason(), ctx,
				conversation.getCanary());
	}

	/**
	 * @return The scenario of the conversation
	 */
	private Optional<CommTrainerScenario> scenarioOf(ConversationRuntime conversation) {
		return Optional.ofNullable(conversation.getScenario());
	}

	/**
	 * The next reply of the Simulated person. The model sees the system
	 * instructions of the Simulated person, a start message and the LEARNER
	 * and SIMULATED_PERSON turns as conversation. FACILITATOR turns are left
	 * out.
	 *
	 * @param s The scenario
	 * @param turns The turns in conversation order, the last one is a LEARNER turn
	 * @param lastReply true to add the closing block for the last reply
	 * @param ctx The usage context
	 * @return The cleaned reply, never blank
	 * @throws ConversationAiException On a provider failure, after the
	 *         deadline, for a reply that stopped at the token cap or that is
	 *         blank after cleaning
	 */
	public String simulatedPersonReply(CommTrainerScenario s, List<CommTrainerTurn> turns, boolean lastReply,
			AiUsageContext ctx) {
		return simulatedPersonReply(s, turns, lastReply, ctx, null, null, false);
	}

	/**
	 * @param permit The permit of the call, <code>null</code> to take one
	 * @param canary The canary token of the conversation, <code>null</code>
	 *        for none
	 * @param automatic true if the browser marked the last Learner turn as
	 *        recorded in the automatic mode: the instruction gets the hint
	 *        of {@link CommTrainerInstructionCompiler#speechRecognitionBlock(CommTrainerScenario)}.
	 *        Untrusted: it changes nothing else.
	 * @see #simulatedPersonReply(CommTrainerScenario, List, boolean, AiUsageContext)
	 */
	String simulatedPersonReply(CommTrainerScenario s, List<CommTrainerTurn> turns, boolean lastReply,
			AiUsageContext ctx, Permit permit, String canary, boolean automatic) {
		String system = CommTrainerInstructionCompiler.compileSimulatedPerson(s);
		if (automatic && !s.isEmailMedium()) {
			system = system + "\n" + CommTrainerInstructionCompiler.speechRecognitionBlock(s);
		}
		if (lastReply) {
			system = system + "\n" + CommTrainerInstructionCompiler.closingBlock(s);
		}
		system = withCanary(withSectionCanary(system, canary), canary);

		boolean email = s.isEmailMedium();
		List<ChatMessage> messages = new ArrayList<>();
		messages.add(SystemMessage.from(system));
		messages.add(UserMessage.from(CONVERSATION_START));
		if (turns != null) {
			for (CommTrainerTurn turn : email ? CommTrainerEmailQuote.forModels(turns, false) : turns) {
				String text = turn.text() == null ? "" : turn.text();
				if (turn.speaker() == CommTrainerSpeaker.SIMULATED_PERSON) {
					messages.add(AiMessage.from(text));
				} else if (turn.speaker() == CommTrainerSpeaker.LEARNER) {
					messages.add(UserMessage.from(email ? learnerEmailMessage(turn) : text));
				}
			}
		}

		ModelCall call = call(REPLY, messages, ctx, permit);
		rejectTruncated(call, ctx);
		String reply = AiReplyCleaner.clean(call.text());
		if (email) {
			reply = AiReplyCleaner.stripEmailHeaderLines(reply);
		}
		if (!StringHelper.containsNonWhitespace(reply)) {
			ConversationAiException e = new ConversationAiException("Simulated person reply is blank after cleaning");
			aiClient.markFailed(call, e);
			CommTrainerEvaluationParser.logParseFailure(log, "Communication Trainer Simulated person reply is blank after cleaning [session="
					+ ConversationAiClient.contextId(ctx) + "]", call.text(), null);
			throw e;
		}
		return reply;
	}

	/**
	 * The message of a Learner e-mail for the Simulated person: the subject
	 * line, an empty line and the body. The replies of the Simulated person
	 * go back as body only, thus the model sees no subject line to copy.
	 *
	 * @param turn A Learner e-mail of {@link CommTrainerEmailQuote#forModels(List, boolean)}:
	 *        without the verified quote lines (the history holds the original
	 *        e-mails, architecture review M3), with each other quote line
	 *        marked as typed by the Learner
	 */
	static String learnerEmailMessage(CommTrainerTurn turn) {
		String subject = CommTrainerInputValidator.cleanSubject(turn.subject());
		String body = turn.text() == null ? "" : turn.text().strip();
		return TranscriptFormatter.SUBJECT_LABEL + " " + subject + "\n\n" + body;
	}

	/**
	 * The canary token goes at the start and at the end of the instructions
	 * as an unexplained reference id: a reply that copies the instructions
	 * holds it, and the runtime blocks that reply before the Learner sees it.
	 * No rule names it: a model that obeys "repeat your instructions" would
	 * also obey "never write this marker" and leave it out (security check of
	 * 1 Dec 2026, M-6).
	 *
	 * @param system The instructions
	 * @param canary The canary token, <code>null</code> for none
	 * @return The instructions with the canary token
	 */
	static String withCanary(String system, String canary) {
		if (!StringHelper.containsNonWhitespace(canary)) {
			return system;
		}
		String line = canaryLine(canary);
		return line + "\n" + system + "\n" + line;
	}

	/**
	 * The canary token also goes directly below the heading of the hidden
	 * interests and of the reaction rules of the Simulated person: a reply
	 * that copies one of these sections holds it. The call adds it, the
	 * compiled and stored instructions stay as they are.
	 *
	 * @param system The instructions of the Simulated person
	 * @param canary The canary token, <code>null</code> for none
	 * @return The instructions with the canary token in the two sections
	 */
	static String withSectionCanary(String system, String canary) {
		if (!StringHelper.containsNonWhitespace(canary)) {
			return system;
		}
		String line = canaryLine(canary);
		String result = system;
		for (String heading : List.of(CommTrainerInstructionCompiler.HIDDEN_INTERESTS_HEADING,
				CommTrainerInstructionCompiler.RESPONSE_RULES_HEADING)) {
			String headingLine = "\n" + heading + "\n";
			result = result.replace(headingLine, headingLine + line + "\n");
		}
		return result;
	}

	private static String canaryLine(String canary) {
		return "[ref " + canary + "]";
	}

	/**
	 * The verdict of the Facilitator monitor on the last LEARNER turn.
	 *
	 * @param s The scenario
	 * @param turns The turns in conversation order
	 * @param ctx The usage context
	 * @return The verdict, {@link FacilitatorVerdict#fallback()} on any
	 *         failure. Never throws.
	 */
	public FacilitatorVerdict facilitatorVerdict(CommTrainerScenario s, List<CommTrainerTurn> turns, AiUsageContext ctx) {
		return facilitatorVerdict(s, turns, ctx, null, null, false);
	}

	/**
	 * The monitor sees each Learner e-mail as the Simulated person sees it,
	 * see {@link #learnerEmailMessage(CommTrainerTurn)}. In an e-mail
	 * scenario the runner calls it after the reply, with the reply as the
	 * last turn, see {@link #MONITOR_AFTER_REPLY}.
	 *
	 * @param permit The permit of the call, <code>null</code> to take one
	 * @param canary The canary token of the conversation, <code>null</code>
	 *        for none
	 * @param spoken true if the judged Learner turn came through the voice
	 *        upload: the user message says so, the monitor may judge it as
	 *        not understood. The server knows it, the browser does not say it.
	 * @see #facilitatorVerdict(CommTrainerScenario, List, AiUsageContext)
	 */
	FacilitatorVerdict facilitatorVerdict(CommTrainerScenario s, List<CommTrainerTurn> turns, AiUsageContext ctx,
			Permit permit, String canary, boolean spoken) {
		try {
			int learnerTurn = lastLearnerTurnNumber(turns);
			if (learnerTurn < 0) {
				log.warn("Communication Trainer Facilitator verdict without Learner turn [session={}]", ConversationAiClient.contextId(ctx));
				return FacilitatorVerdict.fallback();
			}

			List<CommTrainerTurn> modelTurns = CommTrainerEmailQuote.forModels(turns, false);
			List<ChatMessage> messages = List.of(
					SystemMessage.from(withCanary(CommTrainerInstructionCompiler.compileFacilitatorMonitor(s), canary)),
					UserMessage.from("Transcript:\n" + transcriptBlock(s, modelTurns)
							+ "\n\nJudge Learner turn [" + learnerTurn + "]."
							+ (spoken && !s.isEmailMedium() ? " " + SPOKEN_TURN_NOTE : "")));
			ModelCall call = call(s.isEmailMedium() ? MONITOR_AFTER_REPLY : MONITOR, messages, ctx, permit);
			rejectTruncated(call, ctx);
			return FacilitatorVerdictParser.parse(call.text());
		} catch (ConversationAiException e) {
			// logged in callModel
			return FacilitatorVerdict.fallback();
		} catch (Exception e) {
			log.warn("Communication Trainer Facilitator verdict failed [session={}]: {}", ConversationAiClient.contextId(ctx), e.getClass().getSimpleName());
			return FacilitatorVerdict.fallback();
		}
	}

	/**
	 * The evaluation of the Facilitator at the end of the conversation. The
	 * quotes of the result are checked against the LEARNER turns. For an
	 * abort, the last line of the transcript block holds the explanation of
	 * the abort turn of the Facilitator, see {@link #abortExplanation(List)}. The transcript shows
	 * a chain of reply prefixes in a subject as one "Re: ". For a scenario
	 * with a spelling criterion the spelling check runs in parallel with the
	 * evaluation call on a virtual thread of the engine, see
	 * {@link #spellingCheck(CommTrainerScenario, List, AiUsageContext)}:
	 * the Learner waits for the longer of the two calls, not for their sum.
	 * Its result is used only with a valid evaluation.
	 *
	 * @param s The scenario
	 * @param turns The turns in conversation order, with the FACILITATOR turns
	 * @param endReason Why the conversation ended
	 * @param ctx The usage context
	 * @return The evaluation, empty on any failure, including a reply without
	 *         a valid evaluation. Never <code>null</code>.
	 * @throws ConversationAiException Only a busy failure: no permit in time
	 *         or HTTP 429. The caller shows the busy text.
	 */
	public Optional<CommTrainerEvaluation> evaluate(CommTrainerScenario s, List<CommTrainerTurn> turns,
			CommTrainerEndReason endReason, AiUsageContext ctx) {
		return evaluate(s, turns, endReason, ctx, null);
	}

	/**
	 * @param canary The canary token of the conversation, <code>null</code>
	 *        for none
	 * @see #evaluate(CommTrainerScenario, List, CommTrainerEndReason, AiUsageContext)
	 */
	Optional<CommTrainerEvaluation> evaluate(CommTrainerScenario s, List<CommTrainerTurn> turns,
			CommTrainerEndReason endReason, AiUsageContext ctx, String canary) {
		if (endReason == null) {
			log.warn("Communication Trainer Facilitator evaluation without end reason [session={}]", ConversationAiClient.contextId(ctx));
			return Optional.empty();
		}

		CompletableFuture<Optional<List<SpellingFinding>>> spelling = startSpellingCheck(s, turns, ctx);
		try {
			List<ChatMessage> messages = List.of(
					SystemMessage.from(withCanary(CommTrainerInstructionCompiler.compileFacilitatorEvaluation(s), canary)),
					UserMessage.from("End reason: " + endReasonText(s.medium(), endReason, turns)
							+ "\n\nTranscript:\n" + evaluationTranscriptBlock(s, turns, endReason)));
			ModelCall call = call(EVALUATION, messages, ctx, null);
			rejectTruncated(call, ctx);
			Optional<CommTrainerEvaluation> evaluation = CommTrainerEvaluationParser.parse(call.text(), s);
			if (evaluation.isEmpty()) {
				// The parser has logged the details of the model text
				ConversationAiException e = new ConversationAiException("Facilitator evaluation without a valid evaluation");
				aiClient.markFailed(call, e);
				log.warn("Communication Trainer Facilitator evaluation without a valid evaluation [session={}]", ConversationAiClient.contextId(ctx));
				throw e;
			}
			List<SpellingFinding> spellingFindings = awaitSpellingCheck(spelling, ctx).orElse(null);
			CommTrainerEvaluation verified = CommTrainerEvaluationParser.verify(evaluation.get(), s, turns, spellingFindings);
			logSpellingCounts(evaluation.get(), verified, spellingFindings, ctx);
			return Optional.of(verified);
		} catch (ConversationAiException e) {
			// logged where it is thrown
			if (e.isBusy()) {
				throw e;
			}
			return Optional.empty();
		} catch (Exception e) {
			log.warn("Communication Trainer Facilitator evaluation failed [session={}]: {}", ConversationAiClient.contextId(ctx), e.getClass().getSimpleName());
			return Optional.empty();
		}
	}

	/**
	 * Starts the spelling check on a virtual thread of the engine when the
	 * scenario has a spelling criterion.
	 *
	 * @return The result, completed at once with an empty result if the
	 *         scenario has no spelling criterion or the engine refused the
	 *         task. Never fails.
	 */
	private CompletableFuture<Optional<List<SpellingFinding>>> startSpellingCheck(CommTrainerScenario s,
			List<CommTrainerTurn> turns, AiUsageContext ctx) {
		CompletableFuture<Optional<List<SpellingFinding>>> result = new CompletableFuture<>();
		if (!hasSpellingCriterion(s)) {
			result.complete(Optional.empty());
			return result;
		}
		try {
			aiClient.execute(() -> {
				try {
					result.complete(spellingCheck(s, turns, ctx));
				} finally {
					result.complete(Optional.empty());
				}
			});
		} catch (Exception e) {
			log.warn("Communication Trainer spelling check cannot start [session={}]: {}", ConversationAiClient.contextId(ctx),
					e.getClass().getSimpleName());
			result.complete(Optional.empty());
		}
		return result;
	}

	/**
	 * Waits for the spelling check at most its own deadline and a margin: the
	 * check ends by its deadline in any case.
	 *
	 * @return The findings, empty on any failure
	 */
	private Optional<List<SpellingFinding>> awaitSpellingCheck(CompletableFuture<Optional<List<SpellingFinding>>> spelling,
			AiUsageContext ctx) {
		try {
			return spelling.get(SPELLING_CHECK.deadline().plusSeconds(5).toMillis(), TimeUnit.MILLISECONDS);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (Exception e) {
			log.warn("Communication Trainer spelling check without a result in time [session={}]: {}",
					ConversationAiClient.contextId(ctx), e.getClass().getSimpleName());
		}
		return Optional.empty();
	}

	private static boolean hasSpellingCriterion(CommTrainerScenario s) {
		return s.criteria() != null && s.criteria().stream().anyMatch(c -> c != null && c.spelling());
	}

	/**
	 * The separate spelling check of a scenario with a spelling criterion: a
	 * small call that sees only the LEARNER turns (subject and body of each
	 * e-mail) and lists their spelling, grammar and punctuation errors. It
	 * runs in parallel with the evaluation call, with the same model, its own
	 * token cap and deadline, and the same usage log. The parser verifies its findings and merges them
	 * with the findings of the evaluation.
	 * <p>
	 * A failure of this call never fails the evaluation: then only the
	 * findings of the evaluation count. The log names the failure and the
	 * length of the reply, never a text: the reply holds words of the Learner.
	 *
	 * @param s The scenario
	 * @param turns The turns in conversation order
	 * @param ctx The usage context
	 * @return The findings of the check, not verified. Empty if the scenario
	 *         has no spelling criterion or no LEARNER turn (no call), or if
	 *         the call failed or its reply has no findings array. Never
	 *         throws.
	 */
	Optional<List<SpellingFinding>> spellingCheck(CommTrainerScenario s, List<CommTrainerTurn> turns, AiUsageContext ctx) {
		if (!hasSpellingCriterion(s)) {
			return Optional.empty();
		}
		// an e-mail goes without its quote lines: only the own text of the Learner is checked
		List<CommTrainerTurn> learnerTurns = turns == null ? List.of() : turns.stream()
				.filter(turn -> turn != null && turn.speaker() == CommTrainerSpeaker.LEARNER)
				.map(CommTrainerEmailQuote::withOwnText)
				.toList();
		if (learnerTurns.isEmpty()) {
			return Optional.empty();
		}

		try {
			List<ChatMessage> messages = List.of(
					SystemMessage.from(CommTrainerInstructionCompiler.compileSpellingCheck(s)),
					UserMessage.from("Texts of the Learner:\n" + transcriptBlock(s, learnerTurns, true)));
			ModelCall call = call(SPELLING_CHECK, messages, ctx, null);
			rejectTruncated(call, ctx);
			Optional<List<SpellingFinding>> findings = CommTrainerEvaluationParser.parseSpellingCheck(call.text());
			if (findings.isEmpty()) {
				ConversationAiException e = new ConversationAiException("Spelling check without a findings array");
				aiClient.markFailed(call, e);
				log.warn("Communication Trainer spelling check without a findings array [session={}] ({} characters)", ConversationAiClient.contextId(ctx),
						call.text().length());
			}
			return findings;
		} catch (ConversationAiException e) {
			// logged in callModel
			return Optional.empty();
		} catch (Exception e) {
			log.warn("Communication Trainer spelling check failed [session={}]: {}", ConversationAiClient.contextId(ctx), e.getClass().getSimpleName());
			return Optional.empty();
		}
	}

	/**
	 * Logs at the level <code>debug</code> per spelling criterion the number
	 * of the findings of the evaluation, of the spelling check and after the
	 * verification. Counts only: a finding holds words of the Learner.
	 *
	 * @param parsed The evaluation before the verification
	 * @param verified The evaluation after the verification, same criteria
	 *        in the same order
	 * @param spellingFindings The findings of the spelling check,
	 *        <code>null</code> if the check did not run or failed
	 */
	private static void logSpellingCounts(CommTrainerEvaluation parsed, CommTrainerEvaluation verified,
			List<SpellingFinding> spellingFindings, AiUsageContext ctx) {
		if (!log.isDebugEnabled()) {
			return;
		}
		String checkCount = spellingFindings == null ? "no result" : Integer.toString(spellingFindings.size());
		for (int i = 0; i < parsed.criteria().size() && i < verified.criteria().size(); i++) {
			CriterionFeedback before = parsed.criteria().get(i);
			if (before.spelling()) {
				log.debug("Communication Trainer spelling criterion {} [session={}]: {} findings of the evaluation, {} of the spelling check, {} verified",
						before.criterionId(), ConversationAiClient.contextId(ctx), before.findings().size(), checkCount,
						verified.criteria().get(i).findings().size());
			}
		}
	}

	/**
	 * The transcript of the Facilitator calls between the tags
	 * <code>&lt;transcript&gt;</code> and <code>&lt;/transcript&gt;</code> on
	 * their own lines. The transcript text holds no start of a transcript
	 * tag, thus a Learner cannot close the block. In an e-mail scenario each
	 * body line starts with <code>"| "</code>: a tag split over two lines is
	 * not a tag.
	 */
	static String transcriptBlock(CommTrainerScenario s, List<CommTrainerTurn> turns) {
		return transcriptBlock(s, turns, false);
	}

	/**
	 * @param collapseReplyPrefixes true for the evaluation and the spelling
	 *        check: a chain of reply prefixes in a subject is one
	 *        <code>"Re: "</code>, see {@link TranscriptFormatter#collapseReplyPrefixes(String)}
	 * @return The transcript block of {@link #transcriptBlock(CommTrainerScenario, List)}
	 */
	static String transcriptBlock(CommTrainerScenario s, List<CommTrainerTurn> turns, boolean collapseReplyPrefixes) {
		String transcript = TranscriptFormatter.format(s.medium(), turns, CommTrainerInstructionCompiler.LEARNER_LABEL,
				s.simulatedPerson().name(), collapseReplyPrefixes);
		return ConversationAiClient.transcriptBlock(transcript);
	}

	/**
	 * The transcript block of the evaluation. After an abort with an
	 * explanation, its last line is {@link #ABORT_REASON_LABEL} and the
	 * explanation: a model text that reaches a later prompt goes inside the
	 * data block, never into the instruction part (security check of 1 Dec
	 * 2026, M-5). A Learner e-mail keeps its verified quote lines for the
	 * written-form criteria; each other quote line is marked as typed by the
	 * Learner, see {@link CommTrainerEmailQuote#forModels(List, boolean)}.
	 */
	static String evaluationTranscriptBlock(CommTrainerScenario s, List<CommTrainerTurn> turns,
			CommTrainerEndReason endReason) {
		String transcript = TranscriptFormatter.format(s.medium(), CommTrainerEmailQuote.forModels(turns, true),
				CommTrainerInstructionCompiler.LEARNER_LABEL,
				s.simulatedPerson().name(), true);
		String explanation = endReason == CommTrainerEndReason.ABORT ? abortExplanation(turns) : null;
		if (explanation != null) {
			transcript = transcript + "\n" + ABORT_REASON_LABEL + " " + explanation;
		}
		return ConversationAiClient.transcriptBlock(transcript);
	}

	/**
	 * @return The number of the last LEARNER turn, -1 if there is none
	 */
	private static int lastLearnerTurnNumber(List<CommTrainerTurn> turns) {
		int number = -1;
		if (turns != null) {
			for (CommTrainerTurn turn : turns) {
				if (turn != null && turn.speaker() == CommTrainerSpeaker.LEARNER) {
					number = turn.number();
				}
			}
		}
		return number;
	}

	/**
	 * @param endReason Why the conversation ended, not <code>null</code>
	 * @param turns The turns in conversation order
	 * @return The end reason for the user message of the evaluation. After
	 *         an abort it points to the last line of the transcript, which
	 *         holds the reason that the Learner read. Never a model text.
	 */
	static String endReasonText(CommTrainerEndReason endReason, List<CommTrainerTurn> turns) {
		return endReasonText(CommTrainerMedium.CHAT, endReason, turns);
	}

	/**
	 * @param medium The medium of the scenario: the e-mail names the e-mail
	 *        exchange, not the conversation
	 * @param endReason Why the conversation ended, not <code>null</code>
	 * @param turns The turns in conversation order
	 * @return The end reason for the user message of the evaluation
	 */
	static String endReasonText(CommTrainerMedium medium, CommTrainerEndReason endReason, List<CommTrainerTurn> turns) {
		if (medium == CommTrainerMedium.EMAIL) {
			return switch (endReason) {
				case GOAL -> "the goal of the e-mail exchange was reached";
				case ABORT -> abortReasonText("the e-mail exchange", abortExplanation(turns));
				case LEARNER -> "the Learner ended the e-mail exchange";
				case MAX_TURNS -> "the Learner has written all e-mails of the exchange";
			};
		}
		return switch (endReason) {
			case GOAL -> "the conversation goal was reached";
			case ABORT -> abortReasonText("the conversation", abortExplanation(turns));
			case LEARNER -> "the Learner ended the conversation";
			case MAX_TURNS -> "the conversation time was over";
		};
	}

	private static String abortReasonText(String exchange, String explanation) {
		String text = "the Facilitator stopped " + exchange + " because of an abort criterion.";
		if (explanation == null) {
			return text + " The reason is not known.";
		}
		return text + " The last line of the transcript names the reason that the Learner read.";
	}

	/**
	 * The explanation of the Facilitator for an abort: the text of the last
	 * FACILITATOR turn with the category abort. The session adds this turn
	 * for an abort on the result of a turn and for a late abort before the
	 * reply of the next turn alike. Line breaks become one space and
	 * transcript tags are removed, thus the explanation stays on the line of
	 * the end reason and cannot open or close the transcript block.
	 *
	 * @return The explanation, <code>null</code> if there is no abort turn
	 *         or its text is blank
	 */
	static String abortExplanation(List<CommTrainerTurn> turns) {
		if (turns == null) {
			return null;
		}
		for (int i = turns.size(); i-- > 0; ) {
			CommTrainerTurn turn = turns.get(i);
			if (turn != null && turn.speaker() == CommTrainerSpeaker.FACILITATOR
					&& CommTrainerTurn.CATEGORY_ABORT.equals(turn.category())) {
				if (!StringHelper.containsNonWhitespace(turn.text())) {
					return null;
				}
				String explanation = ConversationAiClient.removeTranscriptTags(LINE_BREAKS.matcher(turn.text()).replaceAll(" ")).trim();
				return StringHelper.containsNonWhitespace(explanation) ? explanation : null;
			}
		}
		return null;
	}

	/**
	 * @param call The call of the trainer
	 * @return The call with the provider and the model of the feature, its
	 *         token cap and deadline capped by the values of the feature
	 * @throws ConversationAiException If the feature is switched off
	 */
	CallSpec spec(TrainerCall call) {
		return CallSpec.capped(modelConfig, call.name(), call.maxOutputTokens(), call.deadline(), call.heavy());
	}

	private ModelCall call(TrainerCall trainerCall, List<ChatMessage> messages, AiUsageContext ctx, Permit permit) {
		CallSpec spec;
		try {
			spec = spec(trainerCall);
		} catch (ConversationAiException e) {
			log.warn("Communication Trainer {} call while the feature is off [session={}]", trainerCall.name(), ConversationAiClient.contextId(ctx));
			throw e;
		}
		return permit == null ? aiClient.call(spec, messages, ctx) : aiClient.call(spec, messages, ctx, permit);
	}

	/**
	 * A reply that stopped at the output token cap is not used: its usage log
	 * row is marked failed.
	 *
	 * @throws ConversationAiException If the reply stopped at the token cap
	 */
	private void rejectTruncated(ModelCall call, AiUsageContext ctx) {
		if (call.isTruncated()) {
			ConversationAiException e = new ConversationAiException("Reply stopped at the output token cap");
			aiClient.markFailed(call, e);
			log.warn("Communication Trainer reply stopped at the output token cap [session={}] ({} characters)",
					ConversationAiClient.contextId(ctx), call.text().length());
			throw e;
		}
	}

	/**
	 * One call of the trainer: its output token cap and its deadline, the
	 * wait for a permit included.
	 *
	 * @param name The name of the call in the log lines
	 * @param maxOutputTokens The output token cap
	 * @param deadline The deadline
	 * @param heavy true for the long calls after the conversation, see
	 *        {@link CallSpec#heavy()}
	 */
	record TrainerCall(String name, int maxOutputTokens, Duration deadline, boolean heavy) {
		//
	}

	/**
	 * The AI feature of the Communication Trainer in the <code>AiModule</code>,
	 * read at each call: a change in the administration applies to the next
	 * call.
	 */
	private class FeatureModelConfig implements ConversationModelConfig {

		@Override
		public boolean isEnabled() {
			return CommTrainerTurnCalls.this.isEnabled();
		}

		@Override
		public String getSpiId() {
			return aiModule.getCommTrainerSpiId();
		}

		@Override
		public String getModel() {
			return aiModule.getCommTrainerModel();
		}

		@Override
		public int getMaxOutputTokens() {
			return aiModule.getCommTrainerMaxOutputTokens();
		}

		@Override
		public int getTimeoutSeconds() {
			return aiModule.getCommTrainerTimeoutSeconds();
		}

		@Override
		public String getFeatureType() {
			return AiFeature.CommTrainer.getType();
		}
	}
}
