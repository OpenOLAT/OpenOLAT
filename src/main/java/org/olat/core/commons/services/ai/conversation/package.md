# Conversation engine (thin)

**New in 21.3.0**

## 1. Purpose

The package holds what every module with a multi-turn AI conversation needs, and nothing of a
single use case. The first user is the [Communication Trainer](../../../../../modules/commtrainer/package.md)
(`org.olat.modules.commtrainer`, in the course `org.olat.course.nodes.commtrainer`).
Possible later users are an AI tutor, Sophia and an authoring assistant.

Rule: a type moves into this package when its second user exists. The state of a conversation,
its roles, phases, evaluation, store and turn runner stay in the module that uses them.

## 2. Content

| Class | Purpose |
|---|---|
| `manager/ConversationAiClient` | One model call of a `CallSpec`; returns the full `ChatResponse` (tool calls, finish reason, token usage) with the key of its usage-log row (`ModelCall`). Hard deadline per call (`DeadlineChatModel`, virtual thread), no library retries, AI usage log (`AiLoggingChatModel`), `markFailed` for a reply that is not usable. Limiter per provider and node, executor for the tasks of the caller. Builds the transcript block. |
| `manager/CallSpec` | One call, built by the caller: provider, model, output token cap, deadline (the wait for a permit included), feature of the usage log, heavy flag. `CallSpec.capped` caps token cap and deadline with the values of the feature. |
| `manager/ConversationModelConfig` | The AI feature of the caller: switch, provider, model, output token cap, timeout, feature type of the usage log. |
| `manager/ConversationAiException` | A model call failed. The message holds no Learner text and no model text. `isBusy()`: no permit in time, or HTTP 429. |
| `manager/AiReplyCleaner` | Removes reasoning blocks, applies the Swiss spelling, removes dashes and the HTML markup of a text that a person sees (`clean`), finds the JSON object in a reply (the markup stays, the caller cleans each value). |
| `MarkupFilter` | The one rule for HTML markup: a tag or the start of a tag (`<` before a letter, `!`, `?` or `/letter`) in the text after NFKC, so the full-width form counts. A lone `<` as in "3 < 5" passes. `find` for the checks of the author, `removeMarkup` for Learner text and model output (no entity is decoded). |
| `manager/QuoteVerifier` | Checks a quote of a model against the texts that a person wrote (`Passage`). Compares in lower case, umlauts folded to ae, oe, ue, dashes and commas before a space as space. |
| `manager/HiddenTextFilter` | Checks a model text before a person sees it: a 4-word sequence or 60 % of the content words of a hidden text, or the canary token of the conversation (`containsCanary`). A free paraphrase passes. |
| `manager/ModelTextLog` | Log lines about a model text: reason, length and exception class at `warn`, never the text, at no level. |

## 3. Calls, limiter and threads

- The caller builds a `CallSpec` per call. Its own call types (for example reply, monitor,
  evaluation) are constants of the caller, capped by the values of its AI feature
  (`CallSpec.capped`). Core holds no call type of a caller.
- The provider model has no LangChain4j retry (`AiSPI.buildChatModel(..., maxRetries)` with 0)
  and its Apache HttpClient does not repeat a request on HTTP 429 and 503
  (`LangChain4jHttpClientBuilder.automaticRetries(false)`, only for this method). The retry is
  the button of the user.
- One fair semaphore per provider (`spiId`) and node, `ai.conversation.max.concurrent.calls`
  (default 16, at least 2), shared by every user of the engine. A heavy call holds at most half
  of the permits. `acquire` takes several permits together (a turn with two calls). The wait
  for a permit counts into the deadline. No permit in time or HTTP 429: a busy failure. A
  caller whose conversation was discarded gives up before it takes a permit. A failed wait
  (deadline, abandoned caller, interrupt) gives back every permit it took. The key of the
  limiter is the provider by default; a caller can use its own key for another load, for
  example `"speech:" + spiId` for speech calls, so that they never make a chat call busy.
- `execute` runs a task of the caller on a virtual thread and closes the database session of
  the thread at the end. No task uses the pools `aiInteractive` or `aiBatch`.
- A reply that stops at the token cap (`ModelCall.isTruncated()`) is a decision of the caller.
  The Communication Trainer never uses it.

## 4. Data rules

- Learner text reaches a model as data. Text of other people goes into the transcript block
  (`ConversationAiClient.transcriptBlock`), which the text cannot close.
- No Learner text, no model text, no instruction and no provider body in a log line, at any
  level including `debug`, and in the AI usage log (`AiLoggingChatModel` without texts,
  `ModelTextLog` with lengths only). `DeadlineChatModel` turns every exception of the provider
  into a `ConversationAiException` with the class and the HTTP status as message, before
  `AiLoggingChatModel` stores the message in the usage log; the original stays the cause.
- Model output is untrusted. `AiReplyCleaner.extractJsonObject` parses no text over 65536
  characters; the caller fails closed (fallback verdict, no evaluation). Every model text is
  escaped where it is rendered.
- A model that gets hidden data (for example the hidden interests of a scenario) gets a canary
  token of the conversation in its instructions, as an unexplained reference id without a rule
  (a rule "never write it" would also hold in a dump of the instructions).
  `HiddenTextFilter.containsCanary` finds it also split by spaces, punctuation or invisible
  characters. A model text that goes into a later prompt goes inside the transcript block,
  never into the instruction part. The caller blocks every model text with the
  token and every Facilitator-like text that repeats a hidden text, shows a fixed text and logs
  a count only.
- The caller builds its prompts, parses the replies and owns its i18n keys.

## 5. Tool use

The engine has no tool calls in 2026. These rules apply to the first user that adds them:

1. A tool runs as the acting user of the turn. The caller passes the identity and the roles from
   the `UserSession` of the request. They are never a parameter that the model sets. No system
   identity.
2. Every tool checks its own authorisation with the same security callbacks as the UI or REST
   path.
3. The caller passes an allow list of tools per conversation type. The Communication Trainer
   passes none: its prompts hold hidden data and untrusted Learner text, and any tool would be a
   channel to send them out.
4. A tool result goes back to the model as data in a delimited block, like the transcript block.
5. A turn has a fixed maximum of tool calls. Each call counts in the AI usage log and in the
   limits of the caller.
6. A tool that writes data needs a confirmation of the person in the UI.
