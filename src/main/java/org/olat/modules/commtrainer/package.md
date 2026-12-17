# Communication Trainer (`commtrainer`) Package Documentation

**New in 21.3.0**

> **Package:** `org.olat.modules.commtrainer`
> **Source root:** `src/main/java/org/olat/modules/commtrainer/`
> **Purpose:** A Learner practises a conversation with an AI counterpart, the Simulated person. A second AI role, the Facilitator, watches every turn and can give a hint or end the conversation. At the end the Facilitator evaluates the conversation along the criteria of a communication model, with the rubric of a form. The medium is a chat or an e-mail exchange; a chat can also run with speech.

---

## Table of Contents

1. [Overview and Purpose](#1-overview-and-purpose)
2. [Domain Model](#2-domain-model)
3. [Persistence and File Storage](#3-persistence-and-file-storage)
4. [Conversation Runtime](#4-conversation-runtime)
5. [Speech](#5-speech)
6. [Evaluation and Scoring](#6-evaluation-and-scoring)
7. [Scenario Authoring](#7-scenario-authoring)
8. [Host Seams](#8-host-seams)
9. [Deletion and Data Life Cycle](#9-deletion-and-data-life-cycle)
10. [Security](#10-security)
11. [Configuration](#11-configuration)
12. [UI Reference](#12-ui-reference)
13. [Tests](#13-tests)

---

## 1. Overview and Purpose

The Communication Trainer is a conversation simulation. The UI name of the course element is "Communication Trainer" (`title_commtrainer`). Three roles take part in a conversation (`CommTrainerSpeaker`):

| Role | Enum value | Who | Task |
|------|-----------|-----|------|
| Learner | `LEARNER` | The person who practises | Writes or speaks the turns |
| Simulated person | `SIMULATED_PERSON` | AI | Plays the other person of the scenario |
| Facilitator | `FACILITATOR` | AI | Judges each Learner turn (monitor) and writes the evaluation at the end |

The scenario sets the situation, the Simulated person, the goal, the frame and the criteria. The criteria come from a communication model (`CommunicationModel`) and are rows of a rubric in a form learning resource.

### Key design principles

- **The model judges, Java decides.** The Facilitator monitor returns a verdict. `FacilitatorPolicy` applies the intervention level and decides what the Learner sees.
- **A running conversation lives in the user session.** `UserSessionConversationStore` keeps one `ConversationRuntime` per person and place. Nothing reaches the database before the outcome of the conversation is final.
- **A stored run is a snapshot.** A run keeps the JSON of the scenario that it was played and scored with. A later change of the scenario or of the form does not change a stored run.
- **Model output is untrusted.** Every model text is parsed, cleaned, screened and escaped before a person sees it. See [chapter 10](#10-security).
- **No course import.** The module imports nothing from `org.olat.course`. The course element uses the seams of the root package. See [chapter 8](#8-host-seams).

### Package structure

| Package / folder | Content |
|------------------|---------|
| root | Seams and configuration: `CommTrainerModule`, `CommTrainerConfig`, `CommTrainerRunService`, `CommTrainerRunContext`, `CommTrainerRunListener`, `CommTrainerCoachRights` |
| `communicationmodel/` | The communication models (`CommunicationModel`, `AbstractCommunicationModel`, the four built-in models, `CustomCommunicationModel`), the registry `CommunicationModels` and `CommunicationModelTexts` |
| `communicationmodel/_i18n/` | Names, descriptions and criteria texts of the models |
| `model/` | Scenario, session state, turns, run entities, enums, evaluation, verdicts |
| `manager/` | Services, DAOs, turn runner, model calls, parsers, validators, audio stores, scenario tools |
| `manager/_resources/` | The four example scenarios of the release (Markdown, German) |
| `ui/` | Run view, stored run views, scenario editor parts, wizard "Create scenario", administration |
| `ui/_content/`, `ui/_i18n/` | Velocity templates and i18n bundle of the UI |
| `_spring/commTrainerContext.xml` | Administration extension and the nightly audio cleanup job |

Two scripts belong to the module: `src/main/webapp/static/js/openolat/commtrainervoice.js` and `commtrainerreplay.js`. See [chapter 5](#5-speech).

### Dependency rule

```mermaid
flowchart LR
    COURSE["org.olat.course.nodes<br/>CommTrainerCourseNode<br/>course.nodes.commtrainer"] -->|uses seams, manager, ui| MOD["org.olat.modules.commtrainer<br/>root seams, model, manager, ui"]
    MOD --> CONV["ai.conversation<br/>ConversationAiClient, MarkupFilter,<br/>QuoteVerifier, HiddenTextFilter"]
    MOD --> AI["core.commons.services.ai<br/>AiModule, AiSpeechService,<br/>AiUserPreferenceService, AiConsentController"]
    MOD --> FORMS["org.olat.modules.forms<br/>form with rubric"]
    MOD --> REPO["org.olat.repository<br/>RepositoryEntry"]
    MOD -. "no import" .-> COURSE
    CONV -. "no import" .-> MOD
```

*Figure 1: Package dependencies. Dotted arrows show the imports that `PackageDependencyTest` forbids.*

`PackageDependencyTest` (in `src/test/java/org/olat/core/commons/services/ai/conversation/`) reads the source tree and enforces these rules:

- The conversation engine `org.olat.core.commons.services.ai.conversation` imports nothing of `org.olat.course` and nothing of `org.olat.modules.commtrainer`.
- The module `org.olat.modules.commtrainer` imports nothing of `org.olat.course`.
- A `model` package imports no `manager` package and no `ui` package.

The rule applies in one direction only. The course package imports the root seams and also classes of `manager` and `ui`, for example the editor controllers. See [chapter 8](#8-host-seams).

---

## 2. Domain Model

### Scenario

`CommTrainerScenario` is an immutable record. A host stores it as canonical JSON (`ScenarioJson`). A scenario has no id: the place that stores it is its identity.

| Component | Type | Content |
|-----------|------|---------|
| `modelKey`, `communicationModel` | String | The key of the communication model and its name in the instructions |
| `language`, `title`, `setting`, `learnerBriefing`, `conversationGoal`, `successConditions` | | Frame for the Learner |
| `simulatedPerson` | `SimulatedPerson` | Name, role, situation, persona, register, opening line, hidden interests, response rules, instruction parts, `voice`, `voiceMood` |
| `facilitatorBriefing` | `FacilitatorBriefing` | Observation focus, abort criteria, instruction parts, `debriefing` (`Debriefing`) |
| `frame` | `Frame` | `topicLimits`, `maxLearnerTurns`, `interventionLevel` (0 to 3, default 2) |
| `criteria` | `List<Criterion>` | The rows of the rubric: id, name, description, focus, level texts, `spelling`, `reaction`, `minFindings`, scale, weight |
| `medium` | `CommTrainerMedium` | `CHAT` (default) or `EMAIL` |
| `email` | `Email` | Subject, addresses, signature, Learner name. Only for an e-mail scenario |

`Debriefing` switches the three fixed blocks of the evaluation: summary, view of the Simulated person and next task. `Debriefing.ALL` is the default.

A criterion with `spelling` gets its level from the number of verified findings (`Criterion.levelForFindings(int)`, default `[7, 4, 1, 0]`). A criterion with `reaction` needs a verified quote from a Learner turn after the event turn for any level above the lowest.

### Communication models

`CommunicationModels` is the registry. The administrator enables models in `CommTrainerModule` (`ai.comm.trainer.models`).

| Key | Class | Criteria |
|-----|-------|----------|
| `ActiveListening` | `ActiveListeningModel` | Six criteria, two with focus |
| `MotivationalInterviewing` | `MotivationalInterviewingModel` | Six criteria, two with focus |
| `NonviolentCommunication` | `NonviolentCommunicationModel` | Six criteria, two with focus |
| `FiveSentenceArgumentation` | `FiveSentenceArgumentationModel` | Eight criteria, four of them for an e-mail, one reaction criterion, one spelling criterion |
| `Custom` | `CustomCommunicationModel` | None. The Author sets the name and selects the form |

A built-in model reads its texts from `communicationmodel/_i18n` (`<key>.name`, `<key>.description`, `<key>.instruction`, `<key>.<criterion id>.name`, `.description`, `.level0` to `.level3`). A language has criteria only if every text exists. The form of a model in a language has the external reference `CommModel.<key>.<language>.v<version>` (`CommunicationModel.formReference(...)`).

### Session, turn and phase

`CommTrainerSession` is the state of one conversation. It holds no runtime object. Only its `ConversationRuntime` reads and changes it, inside the lock of the runtime. `CommTrainerTurn` is one turn: number, speaker, text, category, subject and time.

`CommTrainerPhase` controls what the Learner can do:

```mermaid
stateDiagram-v2
    [*] --> CONVERSATION: start
    CONVERSATION --> WAITING: Learner turn
    WAITING --> CONVERSATION: reply applied
    WAITING --> TURN_FAILED: model call failed
    TURN_FAILED --> WAITING: retry
    WAITING --> EVALUATING: goal, abort, last turn
    CONVERSATION --> EVALUATING: Learner ends
    EVALUATING --> DONE: evaluation or failure
    WAITING --> DONE: too short
    CONVERSATION --> DONE: too short
    DONE --> [*]
```

*Figure 2: Phases of a conversation (`CommTrainerPhase`).*

An end with fewer than 2 Learner turns (`CommTrainerSession.MIN_LEARNER_TURNS_FOR_EVALUATION`) goes to `DONE` with the flag "too short" and gets no evaluation.

`CommTrainerEndReason` says why a conversation ended: `GOAL`, `ABORT`, `LEARNER` or `MAX_TURNS`.

### Run

`CommTrainerRun` is one stored conversation of a Learner in one place (repository entry and sub ident). `CommTrainerRunTurn` is one stored turn.

`CommTrainerRunState`:

| State | Attempt | Meaning |
|-------|---------|---------|
| `EVALUATED` | yes | The Facilitator evaluated the conversation. The run has the evaluation and the points |
| `TOO_SHORT` | yes | The conversation ended with too few Learner turns for an evaluation |
| `DISCARDED` | yes | The Learner started a new conversation before the end, after at least one Learner turn |
| `FAILED` | no | A technical failure, for example an evaluation that failed after the last retry |

### Coach access

`CommTrainerCoachAccess` sets what coaches see of a run. The host setting gives the value at the start of the conversation. A later change of the setting never changes a stored run. The Learner can only widen it (`includes(...)`).

| Value | UI label | Coaches see |
|-------|----------|-------------|
| `PRIVATE` | "Private" | Only the number of the private runs |
| `EVALUATION` | "Evaluation only" | The evaluation with its quotes |
| `CONVERSATION` | "Conversation and evaluation" | The evaluation, the conversation and the recordings |

With a score, the access is at least `EVALUATION` (`CommTrainerScoring.coachAccess(ModuleConfiguration)`).

### Evaluation and verdict

| Type | Content |
|------|---------|
| `CommTrainerEvaluation` | One `CriterionFeedback` per criterion, in the order of the scenario, plus `summary`, `nextTask`, `simulatedPersonView`. No global grade |
| `FacilitatorVerdict` | The proposal of the monitor: `verdict`, `reason`, `criterionId`, `explanation`, `hint` |
| `FacilitatorAction` | What the Learner sees after `FacilitatorPolicy`: `NONE`, `SHOW_HINT`, `END_ABORT`, `END_GOAL`, `NOT_COUNTED` |
| `RubricScale` | The scale of one rubric row: slider type, steps, scale type |
| `CommTrainerErrors` | The i18n keys of turn and evaluation errors. The view shows only these keys |

---

## 3. Persistence and File Storage

### Tables

The scripts are `setupDatabase.sql` and `alter_21_2_x_to_21_3_0.sql` for PostgreSQL and Oracle. Both entities are registered in `META-INF/persistence.xml`.

**`o_ctr_run`** (entity `CommTrainerRunImpl`, JPQL name `commtrainerrun`)

| Column | Type | Content |
|--------|------|---------|
| `fk_identity` | int8, not null | The Learner |
| `fk_entry` | int8, not null | The repository entry of the host (the course) |
| `c_subident` | varchar(64), not null | The place in the host (the course element ident) |
| `c_conversation_id` | varchar(64), not null, unique | The id of the conversation |
| `c_start`, `c_end` | timestamp | Start and end of the conversation |
| `c_end_reason`, `c_state`, `c_medium` | varchar(16) | `CommTrainerEndReason`, `CommTrainerRunState`, `CommTrainerMedium` |
| `c_attempt` | bool | The run counts as an attempt |
| `c_learner_turns` | int4 | The counted Learner turns |
| `c_coach_access`, `c_access_widened_date`, `fk_access_widened_by` | | Coach access and who widened it when |
| `c_points`, `c_max_points` | decimal | The points of the evaluation and the most points of the rubric |
| `c_corrected_points`, `c_corrected_date`, `fk_corrected_by` | | The correction of a coach |
| `c_scenario_title`, `c_scenario_hash`, `c_template_version` | varchar | Title, SHA-256 of the scenario JSON, `CommTrainerInstructionCompiler.TEMPLATE_VERSION` |
| `c_evaluation` | text | The evaluation as JSON (`CommTrainerEvaluation`) |
| `c_scenario` | text, not null | The played scenario as JSON, with the criteria the run was scored with |

**`o_ctr_run_turn`** (entity `CommTrainerRunTurnImpl`, JPQL name `commtrainerrunturn`)

| Column | Content |
|--------|---------|
| `fk_run` | The run |
| `c_position` | The order in the conversation, from 0 |
| `c_number` | The turn number of the transcript. A Facilitator hint has the number of the turn before it |
| `c_speaker`, `c_category`, `c_uncounted` | Speaker, category (`hint`, `hint-generic`, `abort`, `goal`, `uncounted`), uncounted flag |
| `c_subject`, `c_text`, `c_time` | E-mail subject, text, time |
| `c_audio_file` | The name of the audio file in the folder of the run, `null` without audio |

Lists and queries use the columns, never the JSON.

### DAOs

| Class | Methods |
|-------|---------|
| `CommTrainerRunDAO` | `createRun`, `updateRun`, `loadByKey`, `loadByConversationId`, `loadRuns`, `countRunsByIdentity`, `countAttempts`, `loadRunKeys`, `deleteRuns` (turns first, chunks of 500 keys), `removeActor` |
| `CommTrainerRunTurnDAO` | `createTurn`, `loadTurns` |

### Audio folder of a run

`CommTrainerRunStorage` is the one owner of the folder of a run. It creates, resolves and deletes the folder. The path depends on the run key only:

```
bcroot/commtrainer/runs/<bucket>/<run key>/
    001-learner.webm
    002-person.mp3
    ...
```

- The bucket is the run key modulo 1000, with three digits (`bucket(Long)`).
- No column stores the path.
- The folder exists only if the run has audio.
- The file name is the turn number (three digits or more), `learner` or `person`, and the extension of the type.
- `storeAudio(...)` copies the parts of the temporary store with `StoredConversationAudioStore.copy(...)`. A folder that exists already belongs to no run: the method empties it first.
- `deleteRunFolders(...)` deletes the folders and removes an empty bucket folder. A folder that cannot be deleted is logged with its path.
- The files are written with `java.nio`, not with the VFS. They get no VFS metadata.

The examples of the administration live next to the runs in `bcroot/commtrainer/examples` (`ScenarioExamples`).

### Temporary audio

`TempConversationAudioStore` keeps the audio of a running conversation in `{java.io.tmpdir}/commtrainer/<random UUID>/` (`WebappHelper.getTmpDir()`).

- One part per turn number. The file name holds the turn number, the speaker and the extension only.
- Accepted types: `audio/webm`, `audio/ogg`, `audio/mp4`, `audio/mpeg`, `audio/wav`, `audio/aac`, `audio/flac`.
- At most 48 MB per conversation (`MAX_TOTAL_BYTES`). A part over the limit or a failed write closes the store. The conversation goes on without further audio.
- `discard()` (new start) and `dispose()` (end of the user session) of `ConversationRuntime` delete the folder.
- `deleteLeftovers(Path, Duration)` deletes folders older than one day (`LEFTOVER_AGE`). `CommTrainerModule.init()` calls it at the start. `CommTrainerAudioCleanupJob` calls it every night at 3:17 on every node (`commTrainerContext.xml`), because the temporary folder belongs to the node.

---

## 4. Conversation Runtime

### Start of a conversation

`CommTrainerRunController.doStart(...)` runs these checks in this order:

1. The consent to the AI (see [Consent](#consent)).
2. The read-only flag of the host and the AI feature (`actionRefusalKey(...)`).
3. A conversation that another browser tab started: the view takes it over and starts no new one.
4. A playable scenario (`ScenarioResolver.playable(ModuleConfiguration)`).
5. The maximum of attempts (`CommTrainerScoring.isAttemptsExhausted(...)`).
6. The input guard on the stored scenario (`InstructionGeneration.isStartAllowed(...)`).
7. The daily limits (`CommTrainerLimits.checkAndRecordStart(...)`).

`ConversationRuntime.start(...)` creates the conversation with the level of the slider, the most Learner turns of the administration and the most retries. The most Learner turns of a conversation is the smaller value of the scenario and of the administration. For a participant of the host the view sets a `CommTrainerRunTarget` with the coach access of this moment.

`CommTrainerLimits` counts conversations in the AI usage log. An accepted start writes the first usage log row of the conversation without a model call. A refusal writes one guard row with the context type `commtrainer-refusal`, at most one per person, limit and day.

### Turn flow

One Learner turn starts one turn task on a virtual thread of the engine (`ConversationAiClient.execute(Runnable)`). No task uses a pool of the task executor, so a slow provider never blocks the other AI features.

```mermaid
sequenceDiagram
    participant V as CommTrainerRunController
    participant R as ConversationRuntime
    participant T as CommTrainerTurnRunner
    participant C as CommTrainerTurnCalls
    participant S as CommTrainerRunService
    V->>R: addLearnerTurn(...)
    V->>T: submitTurn(...)
    T->>R: applyLateEndVerdict()
    T->>T: turn task on a virtual thread
    T->>C: acquireTurnPermits() (2 permits)
    par chat
        T->>C: monitor() in its own task
    and
        T->>C: reply()
    end
    T->>T: wait at most 5 s for the verdict
    T->>R: applyTurnResult(reply, verdict)
    R-->>V: fireChanged(), onSessionChanged()
    opt the turn ended the conversation
        T->>C: evaluate(), spelling check in parallel
        T->>R: applyEvaluation(...)
        T->>S: storeRun(conversation, false)
    end
```

*Figure 3: Turn flow of a chat turn.*

| Step | Chat | E-mail |
|------|------|--------|
| Permits | Two permits of the limiter, taken together | Two permits, taken together |
| Monitor | Runs in its own task, at the same time as the reply | Runs after the reply, on the transcript with the reply |
| Wait for the verdict | At most `FACILITATOR_GRACE_SECONDS` (5 s), then the fallback verdict | No wait: reply and verdict are applied together |
| Late verdict | Kept for the next turn. A late abort or goal ends the conversation before the next reply. A late hint is dropped | None |

The model calls of `CommTrainerTurnCalls`, all with the AI feature `AiFeature.CommTrainer`:

| Call | Output token cap | Deadline | Heavy |
|------|------------------|----------|-------|
| `REPLY` (Simulated person) | 2000 | 20 s | no |
| `MONITOR` (Facilitator verdict) | 400 | 20 s | no |
| `MONITOR_AFTER_REPLY` (e-mail) | 400 | 40 s, from the permit request | no |
| `EVALUATION` | 16384 | 120 s | yes |
| `SPELLING_CHECK` | 2048 | 60 s | yes |

The values of the AI feature cap these values (`ai.comm.trainer.max.output.tokens`, `ai.comm.trainer.timeout.seconds`). A reply that stopped at the token cap is never used. The reply and the monitor see the turns without the uncounted turns (`ConversationRuntime.getModelTurns()`).

The turn task commits after the reply call and before a chained evaluation. When the outcome is final, the task stores the run on its own thread (`storeRun(ConversationRuntime, boolean)`). The engine commits and closes the database session at the end of each task.

### Errors and retries

- Before a turn and before an evaluation the runner checks the AI feature. A switched-off feature fails with `CommTrainerErrors.DISABLED` and starts no call.
- No permit within the deadline, or HTTP 429, fails with `CommTrainerErrors.BUSY`.
- A busy failure and a disabled failure cost no retry.
- The Learner retries a failed turn (`doRetry`) and a failed evaluation (`doRetryEvaluation`) up to `ai.comm.trainer.max.retries` times.
- No exception leaves a task. Every task leaves the conversation in a phase the Learner can act from.

### Facilitator policy

`FacilitatorPolicy` applies the intervention level (slider "Facilitator interventions", 0 to 3) to each verdict:

| Level | UI text (`level.n`) | Hints |
|-------|---------------------|-------|
| 0 | "Level 0: no hints, abort only" | None. An abort that the policy turns into a hint never ends the conversation |
| 1 | "Level 1: hint when you are stuck" | Lost Learner, frame break |
| 2 | "Level 2: also at clear deviations from the model" | Adds deviations |
| 3 | "Level 3: also at each missed opportunity" | Adds the focus. Hints on two Learner turns in a row |

Fixed rules of the policy:

- A goal ends a chat not before the third Learner turn and an e-mail exchange not before the second (`MIN_LEARNER_TURNS_FOR_GOAL`, `MIN_LEARNER_TURNS_FOR_GOAL_EMAIL`). The view shows a fixed end text.
- An abort for a frame break is a hint.
- An abort without an earlier hint is a hint, unless its reason stops at once (`stopsAtOnce(Reason)`).
- A verdict `UNINTELLIGIBLE` leaves a spoken turn uncounted, at most `MAX_UNCOUNTED_TURNS` (5) times per conversation. A typed turn is never uncounted.

The start level is `frame.interventionLevel` of the scenario. The Learner changes it during the conversation.

### Input validation

`CommTrainerInputValidator` checks and cleans a Learner turn before any model call. It does not check the content: injection text goes to the model as a normal Learner turn.

| Medium | Limit |
|--------|-------|
| Chat | `ai.comm.trainer.max.chars.chat` characters (default 2000), no subject |
| E-mail | `ai.comm.trainer.max.chars.email` characters of own text (default 3000), at most 10000 characters with the quote lines (`EMAIL_MAX_TOTAL_LENGTH`), a subject of at most 150 characters on one line |

`CommTrainerEmailQuote` separates the own text of the Learner from the quote of the earlier e-mail. A quote line that is not a line of the answered e-mail counts as text of the Learner. For the model calls such a line gets `UNVERIFIED_QUOTE_MARKER`.

### Use of the AI services

| Service | Use |
|---------|-----|
| `ConversationAiClient` | Every model call, the limiter, the virtual threads, the transcript block, the usage log |
| `AiModule` | Switch, provider, model, token cap and timeout of `AiFeature.CommTrainer` |
| `AiSpeechService` | Speech to text and text to speech, see [chapter 5](#5-speech) |
| `AiUserPreferenceService` | The stored choice of the person for `AiFeature.CommTrainer` |
| `AiUsageLogDAO` | The daily counts of `CommTrainerLimits` and `ScenarioAiHelp` |

Usage log contexts (`AiUsageContext`):

| Context type | Context id | Resource |
|--------------|-----------|----------|
| `commtrainer-session` (`CommTrainerTurnCalls.USAGE_CONTEXT_TYPE`) | The conversation id | `RepositoryEntry`, course key, course element ident as sub id |
| `commtrainer-scenario-help` (`ScenarioAiHelp.USAGE_CONTEXT_TYPE`) | | Calls of the AI help for a new scenario |
| `commtrainer-refusal` (`CommTrainerLimits.REFUSAL_CONTEXT_TYPE`) | | Guard row of a refused start |

The engine and its rules are described in the package documentation of [`org.olat.core.commons.services.ai.conversation`](../../core/commons/services/ai/conversation/package.md). The AI module, the features and the usage log are described in [`org.olat.core.commons.services.ai`](../../core/commons/services/ai/package.md).

### Consent

The AI feature `AiFeature.CommTrainer` is user controlled. The run view asks for consent before every action that starts a model call: start, turn, retry, end with evaluation, e-mail, voice upload and reply audio.

`CommTrainerRunController.aiConsent(AiUserPreference, Boolean)` decides:

1. The answer of the dialog in this view, if there is one.
2. The stored choice in the personal AI settings: `ON` grants, `OFF` refuses.
3. Without a stored choice the dialog `AiConsentController` opens.

The system default (`ai.feature.comm-trainer.user.default`) does not decide. It only selects the primary button of the dialog. "Always allow" stores `ON` with `AiUserPreferenceService.set(...)`. "Allow once" and "Not now" hold for this view until a new conversation. After "Not now" or with a stored `OFF` the view shows the consent box (`comm_trainer_ai_consent.html`). A request without a person (`SyntheticUserRequest`) opens no dialog and fails closed.

### Run view and threads

The model calls change the conversation on a virtual thread. `ConversationRuntime.fireChanged()` calls `onSessionChanged()` of the view. The view updates inside the window lock and asks for a redraw over the WebSocket. While a call runs, a poll fetches the form as a safety net: every 2000 ms with a WebSocket, every 1500 ms without. Both paths render from `snapshot()` only.

A new entry with a running conversation that has a Learner turn asks first: continue or start a new conversation (`isResumeQuestion(...)`).

---

## 5. Speech

### Availability

`CommTrainerVoice.isAvailable()` is true when both speech features of the AI administration are switched on and configured. The voice mode runs in a chat only (`CommTrainerMedium.voiceAllowed()`). Without voice the run view registers no mapper and loads no script.

### Speech to text

1. `commtrainervoice.js` records one Learner turn with `MediaRecorder`.
2. The script posts the recording to `POST {mapper}/upload` of `CommTrainerVoiceMapper`.
3. `CommTrainerRunController.doVoiceUpload(...)` checks the consent and the transcription budget (`ConversationRuntime.beginTranscription(...)`).
4. `CommTrainerVoice.transcribe(...)` calls `AiSpeechService` with the language of the scenario.
5. The view cleans the transcript and validates it with the chat limit.
6. `addSpokenLearnerTurn(...)` adds the turn and keeps the recording in the audio store. `submitTurn(...)` starts the turn task.

Limits of the voice mode:

| Limit | Value | Where |
|-------|-------|-------|
| Upload types | `audio/webm`, `audio/ogg`, `audio/mp4` | `CommTrainerVoiceMapper` |
| Upload size | 2 MB (`MAX_UPLOAD_BYTES`) | `CommTrainerVoiceMapper` |
| Recording length in the browser | 60 s (`MAX_RECORDING_SECONDS`) | `CommTrainerVoiceMapper` |
| Audio length by the provider duration | 65 s (`MAX_TRANSCRIPTION_SECONDS`) | `CommTrainerVoice` |
| Transcriptions per Learner turn | 3 | `CommTrainerSession` |
| Transcriptions per conversation | 40 | `CommTrainerSession` |
| Syntheses per conversation | 31, one per reply | `CommTrainerSession` |
| Time between two uploads | 2000 ms | `CommTrainerSession` |

Each speech call takes one permit of the limiter key `"speech:" + spiId` (`CommTrainerVoice.limiterKey(String)`) and waits at most 2 s. Speech load never makes a chat call busy.

### Text to speech

- `GET {mapper}/reply/{sessionId}/{turnNumber}` returns the audio of the newest reply of the Simulated person.
- `CommTrainerVoiceState` synthesises a reply once and keeps the audio in memory for that reply only.
- When a reply is stored and the conversation uses voice, the view starts the synthesis early on a virtual thread. The request of the browser joins it.
- `CommTrainerVoiceStyle` maps `simulatedPerson.voice` (`female`, `male`) to `ai.comm.trainer.voice.female` and `.male`. It adds a mood tag such as `[emotion=angry]` only for a Voxtral TTS 3 model and with `ai.comm.trainer.voice.mood.tags=true`.

The switch "Audio" turns speech off for the conversation (`ConversationRuntime.setAudioOn(boolean)`). The user session keeps the choice as default for the next conversation (`commtrainer.audio`).

### The two scripts

| Script | Task |
|--------|------|
| `commtrainervoice.js` | Recording, upload, reply playback. Manual mode ("Record") and automatic mode ("Auto", level detection with a Web Audio `AnalyserNode`). Reports the end of the last reply for the end hold. Console helpers `o_commTrainerVoice.levels()` and `o_commTrainerVoice.tune({...})` |
| `commtrainerreplay.js` | Replay of the ended conversation and the WAV download |

### Replay and WAV download

At the end of a conversation with a counted spoken Learner turn, the view offers "Replay the conversation" and "Download audio (WAV)". `ConversationAudioPlaylist` lists the stored parts of the counted turns in the order of the conversation.

- `GET {mapper}/audio/conversation.m3u` returns the playlist (extended M3U).
- `GET {mapper}/audio/part/{index}` returns one part by its index, never by a name or a path.
- The replay plays the parts with one audio element and highlights the spoken row.
- The download decodes the parts with Web Audio, mixes them to mono at 16 kHz, puts a pause of 0.4 s between them and writes one 16 bit PCM WAV file. More than 30 minutes of audio is refused.

`CommTrainerStoredRunController` uses the same mapper class with the audio of a stored run (`StoredRunAudio`). The mapper checks `canView(..., CONVERSATION, ...)` on every request.

---

## 6. Evaluation and Scoring

### Evaluation call

`CommTrainerTurnCalls.evaluate(...)` builds the system message with `CommTrainerInstructionCompiler.compileFacilitatorEvaluation(...)` and the canary token. The user message holds the end reason and the transcript block. For a scenario with a spelling criterion the separate spelling check runs in parallel on its own virtual thread. A failure of the spelling check never fails the evaluation.

### Parser and verification

`CommTrainerEvaluationParser.parse(...)` reads the JSON of the model. `value` is a value on the scale of the criterion; the parser turns it into a level (`RubricScale.levelOf(double)`). `verify(...)` then checks the evaluation against the Learner turns:

| Criterion | Rule |
|-----------|------|
| Normal | A level above the lowest without a verified quote is withdrawn (`checkEvidence`) |
| Reaction | A level above the lowest needs a verified quote from a Learner turn after the event turn (`checkReaction`) |
| Spelling | The findings of the evaluation and of the spelling check are verified against the Learner text and merged. The level comes from the number of verified findings. The text of the model is removed |

`QuoteVerifier` of the engine compares the quotes in lower case with the Swiss spelling. A withdrawn criterion has no level and counts no points.

### Points

`CommTrainerPoints` uses the arithmetic of the forms module:

- `sum(...)`: the sum of the values of the rated criteria, each multiplied by the weight of its row.
- `maxSum(...)`: the sum of the highest values, each multiplied by its weight.
- `maxAverage(...)`: the average of the highest values.

The run stores `c_points` and `c_max_points`. A coach correction (`c_corrected_points`) replaces the points (`CommTrainerScoring.effectivePoints(CommTrainerRun)`).

### Score

`CommTrainerScoring` reads the score keys of `CommTrainerConfig`. These are the keys of the course element "Assessment" with the same values.

| Setting | Key | Default |
|---------|-----|---------|
| Score on | `hasScoreField` | off |
| Sum or average | `score.evaluation` | sum |
| Scaling factor | `evaluation.form.scale` | 1.0 |
| Minimum, maximum | `scoreMin`, `scoreMax` | Computed from the rubric (`updateMinMax(ModuleConfiguration)`) |
| Passed | `hasPassedField`, `passedCutValue` | off |
| Maximum attempts | `maxAttempts` | 0, no limit |

The score of a run:

- **Sum:** the points times the scaling factor.
- **Average:** the points times the average of the highest values, divided by the weighted sum of the highest values, times the scaling factor.

The score stays within the minimum and the maximum.

### Best run

`CommTrainerRunService.getBestRun(...)` returns the evaluated run with the highest score. Of two runs with the same score it takes the earlier one. A run without evaluation has no score.

---

## 7. Scenario Authoring

### Storage of the scenario

`ScenarioResolver` is the one place that reads and writes the scenario of a module configuration.

- `store(ModuleConfiguration, CommTrainerScenario)` is the only writer. It writes the canonical JSON (`scenario`), raises `scenarioVersion`, sets `scenarioHash` and generates the instructions.
- `resolve(...)` returns the scenario with its origin: `STORED`, `MISSING` or `UNREADABLE`.
- `playable(...)` returns the stored scenario only if it passes `ScenarioValidator.validate(...)`.

### Instruction generation

`InstructionGeneration.generate(ModuleConfiguration)` checks the scenario with `ScenarioValidator.check(...)` and `InstructionInputGuard.check(...)`. Then `CommTrainerInstructionCompiler` compiles the instructions of the roles. The module configuration stores only a `GenerationRecord` (`instructionsGeneration`): template version, scenario hash, SHA-256 and length of each instruction, time. The texts are not stored. A conversation compiles its instructions from the scenario at the start.

The roles of the compiler: Simulated person, Facilitator monitor, Facilitator evaluation and, with a spelling criterion, the spelling check. Each role gets only its fields. `TEMPLATE_VERSION` is `proto-19`. A record is current while its hash is the stored hash and its template version is the current one (`isCurrent(ModuleConfiguration)`).

### Rubric and form

The criteria come from the rubric of a form learning resource. `ScenarioRubric.read(Form)` reads every rubric row of the form as one criterion. `storeSnapshot(...)` copies the criteria into the stored scenario and stores `formSoftkey`, `rubricSoftkey` and `rubricHash`. A conversation never reads the form.

`RubricFormBuilder` builds a new form from the criteria of a scenario: one discrete rubric, one step per level, the level texts as step labels. `CommunicationModelForms` finds and creates the forms of a model in a language.

### Wizard "Create scenario"

`ScenarioCreateStep` and `ScenarioCreateContext` build the wizard. The ways (`ScenarioCreateContext.Way`):

| Way | UI label | Steps |
|-----|----------|-------|
| `IMPORT` | "Import a file" | Start, File, then Evaluation form or the AI steps, Review |
| `EXAMPLE` | "Example" | Start, Example, Evaluation form, Review |
| `EMPTY` | "Empty scenario" | Start, Model, language, medium, Evaluation form, Review |
| `AI` | "Describe the scenario (AI help)" | Start, Model, language, medium, Scenario, Evaluation form, Review |

The import of a file has three choices (`ImportChoice`): `AS_IS`, `COMPLETE_AI` (the AI help asks only about the missing fields) and `TEXT_AI` (the AI help writes the scenario from the text of the file). The card of the AI help shows only with the AI feature. `ScenarioCreation` builds the result. "Finish" in the step "Review" creates the form if the Author chose so. The host stores the scenario.

### AI help

`ScenarioAiHelp` is an adaptive guide. After the description and after each answer the AI decides the next step: one question with a proposed answer, or done. The code stops after 8 questions (`MAX_QUESTIONS`).

| Call | Output token cap | Deadline |
|------|------------------|----------|
| `NEXT` | 800 | 30 s |
| `SUGGEST` ("Another proposal", "Proposal from my answer") | 600 | 30 s |
| `CREATE` ("Create scenario with AI") | 16384 | 90 s |

Every call counts against `ai.comm.trainer.max.scenario.help.per.day`. One call at a time runs per person on a node. `ScenarioAiPrompt` builds the prompts. The texts of the Author and the earlier AI replies go only into the user message, between tags with a random id. `ScenarioAiReply` parses the reply as JSON only. `ScenarioImportMerge` keeps every field of an imported file verbatim that has content and passes the check of the editor. The AI writes only the missing fields.

### Scenario form

`CommTrainerScenarioFormController` shows the stored scenario as a form. `CommTrainerScenarioView` arranges the fields in sections:

| Section key | UI label |
|-------------|----------|
| `model` | "Learning objective and communication model" |
| `scenario` | "Scenario and frame" |
| `medium` | "Mode and medium" |
| `person` | "Simulated person" |
| `goal` | "Goal and abort" |
| `facilitation` | "Facilitation during the conversation" |
| `evaluation` | "Evaluation and feedback" (shown by `CommTrainerEvaluationSettingsController`) |

The field keys and the editor limits are in `ScenarioFields`. A scenario takes its criteria from the rubric of its form: 1 to 20 rows (`MAX_CRITERIA`). There is no higher minimum, because the author owns the form and the module does not control it. The built-in communication models have at least 3 criteria (`MIN_CRITERIA`); with fewer than 3 rated criteria the evaluation shows no radar chart. `ScenarioLines` maps the list fields to one entry per line. `ScenarioValidator.check(...)` returns `ScenarioFinding`s with a field and an i18n key.

### Markdown format

`ScenarioMarkdown` reads and writes a scenario as a Markdown file, format 1. The button "Export as Markdown" writes it. The import reads it back. No Markdown library is used and the file is never rendered as HTML.

| Rule | Value |
|------|-------|
| Encoding | UTF-8, LF. The import accepts CRLF, CR and a byte order mark |
| Limits | 200 KB, 2000 lines, 5000 characters per line |
| Title | `# <title>` on the first line |
| Format marker | `> OpenOlat Communication Trainer scenario, format 1` |
| Field | `### <label> (<key>)`, optional token `hidden` |
| List entry | `- <entry>` |
| Criterion | `### <name> (criterion)` with the flags `focus`, `reaction`, `spelling` or `spelling 7/4/1/0`, then the description and the levels `0.` to `3.` |
| Escaping | A text line that starts with `#`, `>`, `\`, `- ` or `<number>. ` gets a backslash in front |

### Examples

`ScenarioExamples` keeps the examples of the instance in `bcroot/commtrainer/examples`. The first start copies the four examples of the release (`RELEASE_EXAMPLES` in `manager/_resources/`) and sets the marker `ai.comm.trainer.examples.installed`. An example that the administrator deletes stays deleted. `restoreReleaseExamples()` writes them again. `add(String, byte[])` accepts a file name of `[a-z0-9][a-z0-9-]{0,59}\.md` and at most 100 files (`MAX_FILES`). `CommTrainerExamplesAdminController` lists, uploads, downloads, deletes and restores the examples.

---

## 8. Host Seams

The module knows its host only through the types of the root package and through `CommTrainerFormSelection`.

| Seam | Type | Direction | Purpose |
|------|------|-----------|---------|
| `CommTrainerConfig` | Constants | Host stores | The keys of the module configuration. The values must never change |
| `CommTrainerRunContext` | Record | Host to view | What the run view needs to know of its host |
| `CommTrainerRunListener` | Interface, Spring beans | Service to host | Changes of the runs |
| `CommTrainerCoachRights` | Functional interface | Host to service | The assessment rights of a viewer |
| `CommTrainerFormSelection` | Interface (`ui`) | Host to wizard | The form selection of the host |
| `CommTrainerRunService` | Interface | Host to module | Runs, access checks, deletion |

### `CommTrainerRunContext`

| Component | Meaning |
|-----------|---------|
| `entry`, `subIdent` | The repository entry and the place of the trainer. Not `null` |
| `shortTitle`, `longTitle` | The titles of the trainer |
| `config` | The `ModuleConfiguration`. Not `null` |
| `participant`, `guest`, `readOnly` | The role and the state of the host |
| `coachPreview` | The segment "Preview" of the coach view |
| `hostPreview` | The preview of the host |
| `coachOrAdmin` | The view explains a missing configuration |
| `attempts` | A supplier of the attempts, or `null` |
| `assessmentSummary` | A `ControllerCreator` of the assessment summary on the start view, or `null` |

A finished conversation counts as an attempt and gets a run target only if `participant` is true and `guest`, `readOnly`, `coachPreview` and `hostPreview` are false (`CommTrainerRunController.countsAttempts(...)`). A guest gets the message "The Communication Trainer is not available for guests."

### `CommTrainerRunListener`

The service calls every Spring bean that implements the interface. It calls them on the thread of the change, after the commit. A listener handles its own transaction and its own failures.

| Method | Called by | When |
|--------|-----------|------|
| `onRunEnded(conversationId, target, state, run)` | `storeRun(...)` | Once per conversation, after the end is claimed. Also if the run cannot be stored (`run` is `null`) |
| `onRunDeleted(learner, entry, subIdent)` | `deleteRun(...)` | After the deletion of one run, rows and folder |
| `onRunCorrected(run)` | `setCorrection(...)` | After a correction is set or removed |
| `onCoachAccessWidened(run)` | `widenCoachAccess(...)` | After the Learner widened the access |

`deleteOwnRun(...)` and the bulk `deleteRuns(...)` methods call no listener.

### `CommTrainerCoachRights` and the access check

`CommTrainerRunService.canView(viewer, run, part, rights)` is the one check of every list, detail and audio request of a stored run:

1. The Learner of the run sees everything.
2. Any other person needs an access of the run that includes the part (`EVALUATION` or `CONVERSATION`). `PRIVATE` is never a part.
3. The person also needs assessment rights for the Learner: `rights.isAssessedBy(viewer, learner, entry, subIdent)`.

`canCorrect(...)` needs an evaluated run with points, an access of at least `EVALUATION` and the assessment rights. `canDelete(...)` allows the Learner to delete an own run only if it is `PRIVATE` and, with the score on, not the best run.

### How to embed the trainer in another host

The course element is the only host. A new host provides what the course part provides:

1. **A repository entry.** `o_ctr_run.fk_entry` references `o_repositoryentry`. The run, the deletion and the usage log use the entry key.
2. **A module configuration** with the keys of `CommTrainerConfig`. The host writes the scenario only with `ScenarioResolver.store(...)`.
3. **The editor.** The course embeds `CommTrainerScenarioFormController`, `CommTrainerEvaluationSettingsController`, `CommTrainerInstructionsController` and the wizard `ScenarioCreateStep` with a `ScenarioCreateContext`. The host implements `CommTrainerFormSelection` for the form selection.
4. **A publish check.** The course blocks the publish with `InstructionGeneration.isCurrent(...)`, `ScenarioValidator.check(...)` and `ScenarioRubric.isSnapshotCurrent(...)`.
5. **The run view.** The host builds a `CommTrainerRunContext` and opens `CommTrainerRunController`.
6. **Coach views.** The host implements `CommTrainerCoachRights` and opens `CommTrainerRunListController` with it.
7. **A run listener** if the host records attempts or scores.
8. **Deletion calls.** The host calls `deleteRuns(entry, subIdent)` when the place is deleted and `deleteRuns(identity, entry, subIdent)` for a reset. The service deletes the runs on user deletion and on the permanent deletion of the repository entry by itself.
9. **The archive.** The host writes the runs into its archives with `CommTrainerRunArchive`, with the person who gets the archive and `CommTrainerCoachRights` for the Learners of the archive. See [chapter 9](#archive).

---

## 9. Deletion and Data Life Cycle

```mermaid
flowchart TD
    A[Start: ConversationRuntime.start] --> B[UserSessionConversationStore<br/>key commtrainer:resourceKey:subIdent]
    B --> C[TempConversationAudioStore<br/>tmp/commtrainer/UUID/]
    B --> D{Outcome final?<br/>claimEnd}
    D -->|yes, with run target| E[storeRun]
    E --> F[(o_ctr_run<br/>o_ctr_run_turn)]
    E --> G[bcroot/commtrainer/runs/bucket/key/]
    E --> H[CommTrainerRunListener.onRunEnded]
    B -->|discard, end of session| I[delete temporary folder]
    C -->|older than 1 day| J[CommTrainerAudioCleanupJob<br/>every night 3:17]
    F --> K[deleteRuns: rows first, then folders]
    G --> K
```

*Figure 4: Run life cycle with database rows and folders.*

### When a run is stored

`ConversationRuntime.claimEnd(boolean)` claims the end once. The first thread that sees a final outcome stores the run: the evaluation task, a redraw, a second browser tab or a new start. No run is stored without a run target or for a conversation without a Learner turn.

`storeRun(...)` writes the run, copies the audio, writes the turns and commits. On a failure it rolls back, deletes the folder of the run and marks the conversation (`setRunStoreFailed(true)`). It never throws.

### Deletion paths

| Trigger | Method | Transaction | Listener |
|---------|--------|-------------|----------|
| The Learner deletes an own run | `deleteOwnRun(...)` | Service commits, then deletes the folder | none |
| One run | `deleteRun(...)` | Service commits, then deletes the folder | `onRunDeleted` |
| The host deletes the place | `deleteRuns(entry, subIdent)` | Host owns it. The folders are deleted in the same call | none |
| Reset of a participant | `deleteRuns(identity, entry, subIdent)` | Host owns it | none |
| User deletion | `deleteUserData(Identity, String)` (`UserDataDeletable`) | Service commits, then deletes the folders | none |
| Permanent deletion of the repository entry | `deleteRepositoryEntryData(RepositoryEntry)` (`RepositoryEntryDataDeletable`) | Host owns it | none |

The order is always: the rows first, then the folders. A rollback after a host-owned deletion leaves a run without audio. The view shows such a run as a run without recordings.

The user deletion also removes the person from the runs of other persons (`removeActor`): `fk_access_widened_by` and `fk_corrected_by` become `null`. The corrected points stay. A running conversation of a deleted person and its temporary audio end with the sign off that the user deletion does first.

A repository entry in the trash keeps its runs. Only the permanent deletion calls `deleteRepositoryEntryData`.

### Archive

`ui/CommTrainerRunArchive` writes the runs of one place (repository entry and sub ident) for a list of Learners into a zip. The host calls it: the course element for the course archive, the archive of a reset and the archive of a deleted course element (course documentation, chapter 8).

| File | Content |
|------|---------|
| `conversations.xlsx` | One row per run: the user properties of the host, number of the run, start, end, counted Learner turns, state, score, passed, "Visible to coaches", the coach of the correction, "In the archive" |
| `<Learner folder>/run_<nn>_transcript.html` | Each turn with the role, the time, the mark "spoken" for a turn with audio, the note of a turn that does not count, the subject of an e-mail and the text. The fixed text of a blank Facilitator hint as in the run view |
| `<Learner folder>/run_<nn>_evaluation.html` | Score and passed, the points of the AI, the correction of a coach, the summary, per criterion the value on the scale, the assessment, the quotes, the findings, the suggestion and the better wording, the view of the Simulated person and the next task. For a run without evaluation the note of the stored run view |

- `<nn>` counts the runs of the Learner from the oldest, `01` for the first.
- The Learner folder is `<last name>_<first name>_<nick name>`, safe for the file system (`learnerFolderName(...)`), as the course element "Task" names it. Without Learner folders (the archive of one Learner) the files are next to the table.
- The access check is `CommTrainerRunService.canView(...)` per run and part, the check of the stored run view. A transcript needs `CONVERSATION`, an evaluation `EVALUATION` or more. A private run is a row of the table without files ("Nothing, the conversation is private"). The Learner of a run gets all of it.
- Score, passed and the coach of the correction rest on the evaluation: a row without the evaluation part leaves them empty.
- `UNKNOWN_VIEWER` stands for a person whom the host does not know. It is none of the Learners and sees what the coaches see.
- The archive contains no audio.
- Every text of a person, of the scenario and of the AI is escaped with `StringHelper.escapeHtml(...)`. The evaluation uses the view model of the stored run view (`CommTrainerChatView`) and its note (`CommTrainerStoredRunController.reason(...)`).

### What is not kept

- Export and copy of a host never take a run. The folder of a run is outside of the course.
- An archive never takes the audio of a run.
- A running conversation is never stored in the database. It ends with the user session.

---

## 10. Security

### Input of the Learner

- `CommTrainerInputValidator` limits the length and cleans the text (`CommTrainerTurnText`).
- Learner text reaches a model as data in the transcript block of `ConversationAiClient`.
- An unverified quote line of an e-mail is marked for the model (`CommTrainerEmailQuote.UNVERIFIED_QUOTE_MARKER`).
- The flag `mode=auto` of a voice upload is untrusted. It only adds a hint to the instruction of the Simulated person.

### Input of the Author

`InstructionInputGuard` checks every text that can reach an instruction. It compares in the normalisation form NFKC.

| Rule | Finds |
|------|-------|
| `CHARACTER` | Control characters except LF, CR, tab; format, private use and invisible characters |
| `STRUCTURE` | Headings and labels of the instructions and the transcript, chat template tokens, role labels, HTML and XML tags, Markdown links and images, code fences, JSON objects |
| `PLACEHOLDER` | A placeholder in braces. Only the fields of `NAME_PLACEHOLDER_FIELDS` accept `{name}` |
| `LINK` | URLs and e-mail addresses, except in the address fields |
| `OVERRIDE` | Phrases that try to cancel the frame of the instructions |

The guard runs at the instruction generation, on the import of a course (`storeImportedScenario`) and at the start of every conversation (`InstructionGeneration.isStartAllowed(...)`).

### Prompt injection guard on model output

- Each conversation has a canary token (`CommTrainerSession.CANARY_LENGTH` 12). `CommTrainerTurnCalls.withCanary(...)` puts it at the start and the end of the instructions as an unexplained reference id.
- `ConversationRuntime` screens every model text before it enters the state. A reply with the canary or with the structure of the instructions fails the turn with `CommTrainerErrors.REPLY_HIDDEN`.
- A Facilitator text that repeats a hidden interest or a response rule, or holds the canary, is replaced by the generic hint (`FacilitatorPolicy.screen(...)`, `HiddenTextFilter`).
- An evaluation with the canary fails with `CommTrainerErrors.EVALUATION_HIDDEN`.

### Output cleaning

- `AiReplyCleaner.clean(...)` cleans the reply of the Simulated person.
- The parsers (`FacilitatorVerdictParser`, `CommTrainerEvaluationParser`, `ScenarioAiReply`) read JSON only and remove HTML markup with `MarkupFilter.removeMarkup(...)`.
- The templates escape every text with `$r.escapeHtml(...)`. `CommTrainerChatView` holds plain text only.
- The view shows only the error keys of `CommTrainerErrors`. No exception message and no provider text reaches the page.
- The log of the hidden-text filter names the count of the hits only. The messages of a refused Markdown file put no text of the file into the log.

### Mapper access checks

`CommTrainerVoiceMapper` serves only the identity that owns the controller. Every request must come from a page of this server: `Sec-Fetch-Site: same-origin`, or without fetch metadata an `Origin` or `Referer` of the server domain. Any other request gets 403. An upload is checked for owner, origin, type, size, phase and budget before the body is read. The first bytes of the body must match the declared type. The audio answers carry `Cache-Control: no-store` and `nosniff`.

The mapper of a stored run checks `canView(..., CONVERSATION, ...)` on every request and serves only the parts of the playlist of the run.

---

## 11. Configuration

### Module properties (`CommTrainerModule`)

The defaults are in `olat.properties`. A value saved in the administration applies at once on all nodes.

| Property | Default | UI label |
|----------|---------|----------|
| `ai.comm.trainer.max.chars.chat` | 2000 | "Characters per chat turn" |
| `ai.comm.trainer.max.chars.email` | 3000 | "Characters per e-mail without quote" |
| `ai.comm.trainer.max.learner.turns` | 15 | "Turns per conversation" |
| `ai.comm.trainer.max.conversations.per.day` | 50 | "New conversations per person and day" |
| `ai.comm.trainer.max.conversations.per.day.instance` | 5000 | "New conversations per day in the whole instance" |
| `ai.comm.trainer.max.retries` | 3 | "Retries per turn and per evaluation" |
| `ai.comm.trainer.max.scenario.help.per.day` | 300 | "AI help for new scenarios per person and day" |
| `ai.comm.trainer.languages` | `de` | "Languages of the scenarios" (at most 20) |
| `ai.comm.trainer.models` | all five keys | "Switched-on communication models" |
| `ai.comm.trainer.examples.installed` | not set | Marker of `ScenarioExamples` |

A daily limit of 0 switches the limit off. A change of the turns and of the retries applies to conversations that start after the change.

### Voice properties (read by `CommTrainerVoiceStyle`)

| Property | Default |
|----------|---------|
| `ai.comm.trainer.voice.female` | `voice_481` |
| `ai.comm.trainer.voice.male` | `voice_3150` |
| `ai.comm.trainer.voice.mood.tags` | `true` |

### AI feature settings (`AiModule`)

| Property | Default |
|----------|---------|
| `ai.feature.comm-trainer.enabled` | `false` |
| `ai.feature.comm-trainer.spi`, `.model` | empty |
| `ai.feature.comm-trainer.user.default` | `true` |
| `ai.comm.trainer.max.output.tokens` | 16384 |
| `ai.comm.trainer.timeout.seconds` | 90 |
| `ai.conversation.max.concurrent.calls` | 16 (conversation engine) |
| `ai.feature.speech-to-text.*`, `ai.feature.text-to-speech.*` | off (speech service) |

### Administration

`commTrainerContext.xml` registers `CommTrainerAdminController` in the system administration, below the parent `modulesParent`, with the navigation key `commtrainer` and the menu title "Communication Trainer". The page title is "Limits of the Communication Trainer". The page holds the limits, the languages, the communication models and the examples (`CommTrainerExamplesAdminController`). The switch, the provider and the model of the feature are in the AI administration.

---

## 12. UI Reference

### Controllers

| Class | Purpose |
|-------|---------|
| `CommTrainerRunController` | Run view: briefing, conversation, hints, slider, end, evaluation, voice, consent, downloads |
| `CommTrainerChatView` | Immutable view model of the run view, built from one snapshot |
| `CommTrainerEmailComposeController` | Dialog for the next e-mail of the Learner |
| `CommTrainerPrintController` | Print view of an ended conversation, source of the PDF |
| `CommTrainerInfoCardController` | Context card of the print view |
| `CommTrainerRunListController` | The runs of one Learner: own list with share and delete, or coach list with the number of private runs |
| `CommTrainerRunTableModel`, `CommTrainerRunRow` | Table model and row of the run list |
| `CommTrainerStoredRunController` | Read-only detail of a stored run, with replay and correction |
| `CommTrainerRunArchive` | Archive of the runs: overview table, transcript and evaluation per run, without audio. See [chapter 9](#archive) |
| `CommTrainerCorrectionController` | Correction of the points of an evaluated run by a coach |
| `CommTrainerShareController` | "Make available to coaches" |
| `CommTrainerScoreView` | Score block at the top of an evaluation |
| `CommTrainerVoiceMapper`, `CommTrainerVoiceState` | Voice endpoints and reply audio cache |
| `CommTrainerScenarioFormController`, `CommTrainerScenarioView` | Tab "Scenario" of the editor |
| `CommTrainerEvaluationSettingsController` | Section "Evaluation and feedback" |
| `CommTrainerInstructionsController` | Tab "AI prompts" |
| `CommTrainerScenarioUpload` | Upload and read of a scenario Markdown file |
| `ScenarioCreateStep`, `ScenarioCreateContext` | Wizard "Create scenario" |
| `CommTrainerCreateStartController`, `CommTrainerCreateFileController`, `CommTrainerCreateExampleController`, `CommTrainerCreateSettingsController`, `CommTrainerCreateScenarioController`, `CommTrainerCreateFormController`, `CommTrainerCreateReviewController` | The steps of the wizard |
| `CommTrainerScenarioAiController`, `ScenarioAiGuide` | Guide of the AI help |
| `CommTrainerFormSelection` | Form selection of the host |
| `CommTrainerAdminController`, `CommTrainerExamplesAdminController`, `CommTrainerExamplesTableModel`, `CommTrainerExampleUploadController` | Administration |

### Templates (`ui/_content/`)

| Template | Used by |
|----------|---------|
| `comm_trainer_run.html` | `CommTrainerRunController` |
| `comm_trainer_briefing.html`, `comm_trainer_turns.html`, `comm_trainer_evaluation.html`, `comm_trainer_conclusion.html`, `comm_trainer_learner_bubble.html`, `comm_trainer_ai_consent.html` | Parts that `comm_trainer_run.html`, `comm_trainer_print.html` and `comm_trainer_stored_run.html` include with `#parse` |
| `comm_trainer_print.html` | `CommTrainerPrintController` |
| `comm_trainer_stored_run.html` | `CommTrainerStoredRunController` |
| `comm_trainer_run_list.html` | `CommTrainerRunListController` |
| `comm_trainer_email_compose.html` | `CommTrainerEmailComposeController` |
| `comm_trainer_scenario_ai.html` | `CommTrainerScenarioAiController` |
| `comm_trainer_scenario_review.html` | `CommTrainerCreateReviewController` |
| `comm_trainer_instructions.html` | `CommTrainerInstructionsController` |
| `comm_trainer_rubric.html` | `CommTrainerEvaluationSettingsController` |

### i18n

- `ui/_i18n/LocalStrings_de.properties` and `_en.properties`: all texts of the UI, the error keys, the finding messages. The course element uses this bundle through `Util.createPackageTranslator(CommTrainerRunController.class, ...)`.
- `communicationmodel/_i18n/`: the texts of the models. The criteria texts have no fallback to another language (`CommunicationModelTexts.text(...)`).
- The view translates i18n keys with plain text arguments only. The template escapes the result.

### Selenium hooks

All hooks start with `o_sel_commtrainer_`. Main groups:

| Area | Hooks |
|------|-------|
| Run view | `start`, `input`, `send`, `end`, `retry`, `evaluation_retry`, `restart`, `resume_continue`, `resume_fresh`, `level`, `audio`, `input_mode`, `voice_record`, `voice_auto`, `voice_input`, `replay`, `download`, `download_audio`, `evaluation`, `ai_consent`, `blocked`, `attempts`, `attempts_exhausted`, `access_notice`, `share`, `store_failed` |
| Run list | `runs`, `run_share`, `run_delete`, `share_access`, `private_runs`, `conversation_not_shared`, `correction_points` |
| Editor | `configuration`, `evaluation_config`, `score`, `prompts`, `scenario_create`, `scenario_new`, `markdown_export`, `markdown_file`, `section_*`, `rubric_create`, `rubric_update`, `instructions_*`, `coach_access`, `max_attempts`, `scale`, `cut`, `passed` |
| Wizard | `create_wizard`, `create_way`, `create_model`, `create_language`, `create_medium`, `create_example`, `create_form`, `create_review`, `import_choice`, `ai_*` |
| Coach view | `overview`, `participants`, `preview` |
| Administration | `admin_languages`, `admin_models`, `admin_examples`, `admin_example_upload`, `admin_example_restore` |

---

## 13. Tests

| Location | Content |
|----------|---------|
| `src/test/java/org/olat/modules/commtrainer/` | `CommTrainerModuleTest` |
| `.../commtrainer/communicationmodel/` | Models and their texts |
| `.../commtrainer/manager/` | Parsers, validators, guard, compiler, policy, runtime end, turn runner, turn calls, limits, scoring, points, run service, run access, run storage, audio stores, scenario tools, AI help, examples |
| `.../commtrainer/model/` | `CommTrainerSessionTest`, `RubricScaleTest` |
| `.../commtrainer/ui/` | Controllers, view models, templates, voice mapper, wizard context |
| `src/test/java/org/olat/course/nodes/commtrainer/` | `CommTrainerDeletionTest`, `CommTrainerAssessmentTest`, `CommTrainerArchiveTest` |
| `src/test/java/org/olat/course/nodes/CommTrainerCourseNodeTest.java` | Publish checks, import, coach view |
| `src/test/java/org/olat/core/commons/services/ai/conversation/PackageDependencyTest.java` | The dependency rules of [chapter 1](#dependency-rule) |
| `src/test/java/org/olat/selenium/CommTrainerTest.java`, page object `selenium/page/course/CommTrainerPage.java` | Browser tests: an owner adds the course element and creates a scenario, a participant sees the AI notice before the start. The tests switch the AI feature on with a dummy generic provider and never start a conversation |

`CommTrainerDeletionTest` covers every deletion direction: one run, the reset of a participant, the course element, the course in the trash and permanently deleted, the person, and the form of the evaluation.
