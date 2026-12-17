# Course Element Communication Trainer (`course.nodes.commtrainer`) Package Documentation

**New in 21.3.0**

> **Package:** `org.olat.course.nodes.commtrainer`, with `org.olat.course.nodes.CommTrainerCourseNode`
> **Source root:** `src/main/java/org/olat/course/nodes/commtrainer/`
> **Purpose:** The course element "Communication Trainer". It connects the module `org.olat.modules.commtrainer` with the course: the course editor, the publish check, the run view of the participants, the assessment, the learning path, the coach views, the archive and the deletion of the course data.

The conversation, the AI calls, the runs and the scenario tools are in the module. See the [module documentation](../../../modules/commtrainer/package.md). The AI services are described in the [AI package documentation](../../../core/commons/services/ai/package.md).

---

## Table of Contents

1. [What Stays in the Course and Why](#1-what-stays-in-the-course-and-why)
2. [The Course Element](#2-the-course-element)
3. [Run Context](#3-run-context)
4. [Assessment and the Bridge](#4-assessment-and-the-bridge)
5. [Learning Path](#5-learning-path)
6. [Coach Access and Coach Views](#6-coach-access-and-coach-views)
7. [The Form of the Evaluation](#7-the-form-of-the-evaluation)
8. [Deletion, Copy, Export, Import and Archive](#8-deletion-copy-export-import-and-archive)
9. [Tests](#9-tests)

---

## 1. What Stays in the Course and Why

The module imports nothing of `org.olat.course` (`PackageDependencyTest.noClassInTrainerModuleImportsCourse`). Everything that needs a course class stays in the course package:

| Class | Why it is in the course |
|-------|-------------------------|
| `CommTrainerCourseNode` (in `org.olat.course.nodes`) | Extends `AbstractAccessableCourseNode`. Publish check, editor, run view, export, import, archive, deletion |
| `CommTrainerCourseNodeConfiguration` | Registers the course element in the course editor |
| `CommTrainerCourseAssessmentService` | The bridge. Implements `CommTrainerRunListener` and writes attempts, status, score and passed with `CourseAssessmentService` |
| `CommTrainerAssessmentConfig` | `ModuleAssessmentConfig` of the course element |
| `CommTrainerAssessmentHandler` | `AssessmentHandler` of the course element. Extends `LearningPathOnlyAssessmentHandler` |
| `CommTrainerLearningPathNodeHandler` | `LearningPathNodeHandler` of the course element |
| `ui/CommTrainerEditController` | The tabs of the course editor |
| `ui/CommTrainerEvaluationConfigController` | Tab "Evaluation": the form with `RepositoryEntryReferenceController` |
| `ui/CommTrainerScoreConfigController` | Tab "Grading": score, access of the coaches, attempts |
| `ui/CommTrainerCoachRunController` | The coach view with the segments "Overview", "Participants" and "Preview" |
| `ui/CommTrainerIdentityListController` | The participant list of the assessment tool with the column "Conversations" |

The course package uses the module through its seams (`CommTrainerRunContext`, `CommTrainerRunListener`, `CommTrainerCoachRights`, `CommTrainerRunService`, `CommTrainerConfig`) and through the editor parts of the module (`CommTrainerScenarioFormController`, `CommTrainerEvaluationSettingsController`, `CommTrainerInstructionsController`, `ScenarioCreateStep`). The archives use `CommTrainerRunArchive`. The course package has no i18n bundle of its own. Its controllers use the bundle of `org.olat.modules.commtrainer.ui`, with the bundles of the course elements "Task" and "Assessment" as fallback in the tab "Grading".

```mermaid
flowchart LR
    subgraph course["org.olat.course"]
        NODE["CommTrainerCourseNode"]
        CFG["CommTrainerCourseNodeConfiguration"]
        EDIT["CommTrainerEditController<br/>EvaluationConfig, ScoreConfig"]
        COACH["CommTrainerCoachRunController<br/>CommTrainerIdentityListController"]
        BRIDGE["CommTrainerCourseAssessmentService"]
        AH["CommTrainerAssessmentHandler<br/>CommTrainerAssessmentConfig"]
        LP["CommTrainerLearningPathNodeHandler"]
        CAS["CourseAssessmentService"]
    end
    subgraph module["org.olat.modules.commtrainer"]
        RUNVIEW["CommTrainerRunController"]
        LIST["CommTrainerRunListController"]
        SVC["CommTrainerRunService"]
        EDITPARTS["Scenario form, wizard,<br/>AI prompts"]
    end
    NODE -->|createRunContext| BRIDGE
    NODE -->|CommTrainerRunContext| RUNVIEW
    NODE --> COACH
    NODE -->|deleteRuns| SVC
    NODE -->|recalculateScores on publish| BRIDGE
    EDIT --> EDITPARTS
    AH -->|details| LIST
    SVC -->|CommTrainerRunListener| BRIDGE
    BRIDGE -->|attempts, status, score| CAS
    BRIDGE -->|getBestRun, CommTrainerCoachRights| SVC
```

*Figure 1: Course integration. The module calls the course only through the listener seam.*

---

## 2. The Course Element

### Type and registration

| Item | Value |
|------|-------|
| Type | `commtrainer` (`CommTrainerCourseNode.TYPE` = `CommTrainerConfig.TYPE`) |
| UI name | "Communication Trainer" (`title_commtrainer`) |
| Bean | `commtrainer` in `course/nodes/_spring/buildingblockContext.xml`, order 167 |
| Group | `CourseNodeGroup.assessment` |
| Icon | `o_icon_chats` |
| Available | Only when the AI feature "Communication Trainer" is switched on and configured (`CommTrainerCourseNodeConfiguration.isEnabled()` calls `CommTrainerTurnCalls.isEnabled()`) |

`CommTrainerAssessmentHandler`, `CommTrainerLearningPathNodeHandler` and `CommTrainerCourseAssessmentService` are Spring `@Service` beans.

### Configuration keys

The keys are the constants of `CommTrainerConfig`. Their values must never change, because stored courses use them.

| Key | Content | Written by |
|-----|---------|------------|
| `scenario` | The scenario as canonical JSON | `ScenarioResolver.store(...)` only |
| `scenarioVersion`, `scenarioHash` | Version counter and SHA-256 of the JSON | `ScenarioResolver.store(...)` |
| `instructionsGeneration` | The record of the instruction generation (hashes, lengths, template version, time). No instruction text | `InstructionGeneration.generate(...)` |
| `formSoftkey` | The soft key of the form of the evaluation | `ScenarioRubric` |
| `rubricSoftkey`, `rubricHash` | The rubric and the hash of the snapshot in the scenario | `ScenarioRubric.storeSnapshot(...)` |
| `coachAccess` | `PRIVATE` (default), `EVALUATION` or `CONVERSATION` | Tab "Grading" |
| `maxAttempts` | Maximum of attempts, 0 for no limit | Tab "Grading" |
| `hasScoreField`, `scoreMin`, `scoreMax`, `hasPassedField`, `passedCutValue`, `score.evaluation`, `evaluation.form.scale` | The score. The same keys and values as the course element "Assessment" | Tab "Grading" |

### Editor tabs

`CommTrainerCourseNode.createEditController(...)` wraps `CommTrainerEditController` in a `NodeEditController`.

| Tab | i18n key | UI label | Selenium hook | Content |
|-----|----------|----------|---------------|---------|
| Scenario | `pane.tab.config` | "Scenario" | `o_sel_commtrainer_configuration` | `CommTrainerScenarioFormController`. Without a readable scenario: an empty state with "Create scenario" (wizard `ScenarioCreateStep`) |
| Evaluation | `pane.tab.evaluation` | "Evaluation" | `o_sel_commtrainer_evaluation` | `CommTrainerEvaluationConfigController` (the form) and, with a usable form, the section "Evaluation and feedback" (`CommTrainerEvaluationSettingsController`) |
| Grading | `pane.tab.score` | "Grading" | `o_sel_commtrainer_score` | `CommTrainerScoreConfigController` |
| AI prompts | `pane.tab.prompts` | "AI prompts" | `o_sel_commtrainer_prompts` | `CommTrainerInstructionsController`: state, findings, "Regenerate", the instructions |

On "Finish" the wizard stores the scenario with `ScenarioResolver.store(...)` and selects its form through `CommTrainerEvaluationConfigController.selectForm(...)`. A change in a tab fires `Event.CHANGED_EVENT`. `CommTrainerEditController` then fires `NodeEditController.NODECONFIG_CHANGED_EVENT`, which saves the course editor tree.

The tab "Grading" has these fields:

| Field | UI label |
|-------|----------|
| `form.score` | "Score granted" |
| `score.evaluation.scoring` | "Score calculation" (sum or average) |
| `form.score.type.scoring.scale` | "Scaling factor for rubric assessment" |
| `form.min`, `form.max` | Minimum and maximum, computed from the rubric |
| `form.passed`, `form.cut` | "Display passed / not passed", "Passed cut value" |
| `coach.access` | "Coaches see" |
| `attempts.limit`, `attempts.max` | "Limit number of attempts", "Max. number of attempts" |

When the score is switched on, the form raises the access of the coaches to at least "Evaluation only" (`CommTrainerScoring.coachAccess(...)`).

### Publish check

`CommTrainerCourseNode.configErrors()` returns the errors that block the publish. Each error is `StatusDescription.ERROR` and opens one tab of the editor.

| Order | Check | i18n key | Tab |
|-------|-------|----------|-----|
| 1 | No stored scenario. The check stops here | `config.scenario.missing` | Scenario |
| 2 | `ScenarioValidator.check(...)` has findings, or the scenario cannot be read | `config.scenario.invalid` | Scenario |
| 2 | Only fields of the section "Evaluation and feedback" have findings | `config.scenario.invalid.evaluation` | Evaluation |
| 3 | No form | `config.form.missing` | Evaluation |
| 3 | The form is unknown, deleted or in the trash | `config.form.deleted` | Evaluation |
| 3 | The rubric of the form does not fit (`Reading.isUsable()`) | `config.form.unusable` | Evaluation |
| 3 | The snapshot of the rubric is not current (`ScenarioRubric.isSnapshotCurrent(...)`) | `config.form.changed` | Evaluation |
| 4 | Only if nothing failed before: no generation record | `config.instructions.missing` or `config.instructions.missing.evaluation` | AI prompts or Evaluation |
| 4 | Only if nothing failed before: the record is not current (`InstructionGeneration.isCurrent(...)`) | `config.instructions.outdated` | AI prompts |

`isConfigValid()` returns the first error. `isConfigValid(CourseEditorEnv)` returns all of them. The status descriptions use the bundle of `CommTrainerRunController`.

### Publish

`updateOnPublish(...)` calls `super` and then `CommTrainerCourseAssessmentService.recalculateScores(...)`. A change of sum or average, of the scaling factor or of the cut value thus applies to the runs played before. See [chapter 4](#4-assessment-and-the-bridge).

### Run view

`createNodeRunConstructionResult(...)` selects the view:

| Person | View |
|--------|------|
| Not a participant, but coach, owner or administrator (`isCoachView(participant, coach, admin)`) | `CommTrainerCoachRunController` |
| Everybody else, also a guest | `CommTrainerRunController` with `createRunContext(userCourseEnv, this, false)`. A guest gets the message "The Communication Trainer is not available for guests." |

`TitledWrapperHelper` wraps the view with the icon `o_icon_chats`.

---

## 3. Run Context

`CommTrainerCourseAssessmentService.createRunContext(UserCourseEnvironment, CourseNode, boolean coachPreview)` fills `CommTrainerRunContext` from the course environment:

| Component | Source |
|-----------|--------|
| `entry` | The course entry (`CourseGroupManager.getCourseEntry()`) |
| `subIdent` | The ident of the course element |
| `shortTitle`, `longTitle` | The titles of the course element |
| `config` | The module configuration of the course element |
| `participant` | `userCourseEnv.isParticipant()` |
| `guest` | `userCourseEnv.isGuestOnly()` |
| `readOnly` | `userCourseEnv.isCourseReadOnly()` |
| `coachPreview` | The argument. `true` only from the segment "Preview" of the coach view |
| `hostPreview` | `CourseEnvironment.isPreview()` |
| `coachOrAdmin` | `isAdmin()` or `isCoach()` |
| `attempts` | `CourseAssessmentService.getAttempts(courseNode, userCourseEnv)` |
| `assessmentSummary` | An `AssessmentParticipantViewController` with score, passed and attempts. `null` when the course element is not assessable and no comment of the coach is visible to the participant |

A conversation counts as an attempt only for a participant outside of the preview, not a guest and in a course that is not read-only. See the module documentation, chapter 8.

---

## 4. Assessment and the Bridge

### Assessment configuration

`CommTrainerAssessmentConfig` extends `ModuleAssessmentConfig`:

| Method | Value |
|--------|-------|
| `isAssessable()` | Score on, or a maximum of attempts |
| `ignoreInCourseAssessment()` | `true` when not assessable |
| `getScoreMode()` | `setByNode` with the score on, else `none` |
| `getPassedMode()` | `setByNode` with a cut value, else `none` |
| `getCompletionMode()` | `setByNode` |
| `hasAttempts()`, `hasStatus()` | `true` |
| `hasMaxAttempts()`, `getMaxAttempts()` | From `maxAttempts` |
| `getInitialUserVisibility(...)` | `true`: the participant sees the score of the AI at once |
| `isEditable()` | `true`: the coach always has the assessment form, with the attempts and the comment, also without a score |
| `isBulkEditable()` | `false` |
| `hasEditableDetails()` | `true`: the assessment of a participant shows the runs |

### The bridge

`CommTrainerCourseAssessmentService` implements `CommTrainerRunListener`. The run service calls it after each commit, on the thread of the change.

```mermaid
sequenceDiagram
    participant T as Turn task (module)
    participant S as CommTrainerRunService
    participant B as CommTrainerCourseAssessmentService
    participant C as CourseAssessmentService
    T->>S: storeRun(conversation, false)
    S->>S: create run, copy audio, commit
    S->>B: onRunEnded(id, target, state, run)
    alt course element missing
        B->>S: deleteRun(run), if published since the start
    else state counts as an attempt
        B->>C: incrementAttempts(Role.user)
        B->>C: updateCompletion(1.0, done, Role.user)
        opt state EVALUATED
            B->>S: getBestRun(...), getScore(...)
            B->>C: updateScoreEvaluation(Role.auto)
        end
        B->>B: commit
    end
```

*Figure 2: The end of a conversation in the course.*

| Listener method | What the bridge does |
|-----------------|----------------------|
| `onRunEnded` | Returns at once when the state is no attempt and no run exists. When the course element is missing from the published course: deletes the run if the course was published after the start of the conversation, else only logs. For an attempt: `incrementAttempts`, `updateCompletion` with 1.0 and status done, the score for an evaluated run, then commit. A failure is logged and rolled back |
| `onRunDeleted` | `updateScore(...)` |
| `onRunCorrected` | `updateScore(...)` |
| `onCoachAccessWidened` | Not overridden: no action |

The bridge loads the course and builds a `UserCourseEnvironment` of the Learner in the role of a participant. It needs no request.

### Score

`updateScore(...)` writes the score of the best run into the assessment entry:

- Without the score on, nothing changes.
- Without a run with points, the score and passed of the assessment entry stay.
- The score comes from `CommTrainerRunService.getBestRun(...)` and `getScore(...)`. Passed comes from `CommTrainerScoring.passed(...)`.
- Nothing is written if score and passed are the same already.
- The `ScoreEvaluation` carries the key of the best run as assessment id. A user visibility that a coach set stays.
- The role is `Role.auto`. A worse run never lowers the score of the best run. A correction can.

`recalculateScores(ICourse, CourseNode, Identity)` runs on publish when the score is on. It writes the score of the best run for every person with an assessment entry, with the role `Role.coach` and the publisher as doer. A score that a coach entered in the assessment form changes to the score of the best run.

---

## 5. Learning Path

`CommTrainerLearningPathNodeHandler`:

| Item | Value |
|------|-------|
| Supported | `isSupported()` is `true` |
| Default trigger | `FullyAssessedTrigger.statusDone` for a new course element |
| Criteria | Visited, confirmed, status done with the label "Training done" (`fully.assessed.trigger.status.done`) |
| With the score on | Adds the score |
| With the score on and a cut value | Adds passed |

The status done comes from the bridge after the first finished conversation that counts as an attempt.

---

## 6. Coach Access and Coach Views

### Coach rights

`CommTrainerCourseAssessmentService.coachRights(...)` returns a `CommTrainerCoachRights` from the `AssessmentToolSecurityCallback` of the viewer. The check runs the same search as the participant list of the assessment tool (`AssessmentToolManager.getAssessedIdentities(...)` with `SearchAssessedIdentityParams`). It then looks for the Learner in the result. The search is not narrowed to the key of the Learner: for a coach, the search adds identity keys with "or", and every coach would pass.

The module checks every access to a stored run with these rights (`CommTrainerRunService.canView(...)`, `canCorrect(...)`). The access of a run comes from the setting "Coaches see" at the start of the conversation:

| Value | UI label |
|-------|----------|
| `PRIVATE` | "Private" |
| `EVALUATION` | "Evaluation only" |
| `CONVERSATION` | "Conversation and evaluation" |

The participant can widen the access of an own run with "Make available to coaches" (`CommTrainerShareController`).

### Coach view

`CommTrainerCoachRunController` shows three segments:

| Segment | Selenium hook | Content |
|---------|---------------|---------|
| "Overview" | `o_sel_commtrainer_overview` | `AssessmentCourseNodeOverviewController`: the statistics of the course assessment |
| "Participants" | `o_sel_commtrainer_participants` | The participant list of the course assessment (`CommTrainerIdentityListController`) |
| "Preview" | `o_sel_commtrainer_preview` | `CommTrainerRunController` with `coachPreview` set. A conversation there counts no attempt and changes no status |

`CommTrainerIdentityListController` adds the column "Conversations" (`table.header.runs`). The column counts the runs with the access `EVALUATION` or `CONVERSATION` (`CommTrainerRunService.countCoachRuns(...)`). It counts no private run.

### Details of a participant

`CommTrainerAssessmentHandler.getDetailsEditController(...)` returns `CommTrainerRunListController` of the module, with the run context of the coach and the coach rights. The list shows the runs that the coach may see and the number of the private runs. `CommTrainerStoredRunController` shows one run. A coach with the rights corrects the points there (`CommTrainerCorrectionController`). The participant sees the own runs in the same list on the start view of the run view.

---

## 7. The Form of the Evaluation

The criteria of the evaluation come from the rubric of a form learning resource, as in the course element "Form".

### As a learning resource

The tab "Evaluation" (`CommTrainerEvaluationConfigController`) uses `RepositoryEntryReferenceController`. The Author selects, creates, imports, edits and previews the form there. The controller enforces the access rights of the Author.

- A selected form is stored at once (`formSoftkey`).
- If its rubric fits, `ScenarioRubric` copies the criteria into the stored scenario.
- If the rubric does not fit, the tab lists what to change in the form (`CommTrainerFormSelection.unusableWarning(...)`).
- "Update from form" copies a changed rubric again.
- Without a form, the Author creates one from the criteria of the scenario with one click (`RubricFormBuilder`).
- The wizard "Create scenario" uses the form selection of this tab through `CommTrainerFormSelection`.

A conversation never reads the form. A stored run keeps the criteria that it was scored with.

### As a reference

| Method | Behaviour |
|--------|-----------|
| `getReferencedRepositoryEntry()` | Looks up the form by `formSoftkey`. `null` without a form or with an unknown soft key |
| `needsReferenceToARepositoryEntry()` | `true` when a form is set. The publish adds the reference that keeps the form from being deleted |

`CommTrainerDeletionTest.deleteForm_refusedWhileReferenced` verifies it. A form cannot be deleted while a published course element references it. After the course element is deleted and the course is published, the form can be deleted.

---

## 8. Deletion, Copy, Export, Import and Archive

### Deletion

| Trigger | Method | Effect |
|---------|--------|--------|
| The course element is deleted and the course is published | `cleanupOnDelete(ICourse)` calls `CommTrainerRunService.deleteRuns(courseEntry, ident)` | All runs of the course element, with turns and folders |
| A conversation ends after such a publish | `onRunEnded(...)` of the bridge calls `deleteRun(run)` | The run that was just stored |
| Reset of the data of a participant | `resetUserData(...)` calls `deleteRuns(identity, courseEntry, ident)` before `super` | All runs of the participant in the course element |
| The course goes into the trash | none | The runs stay. A restore shows them again |
| The course is deleted permanently | `CommTrainerRunServiceImpl.deleteRepositoryEntryData(...)` | All runs of the course |
| The person is deleted | `CommTrainerRunServiceImpl.deleteUserData(...)` | All runs of the person. The person is removed from the corrections and the widened access of other runs. The points stay |

### Copy

`CommTrainerCourseNode` overrides no copy method. The copy of a course contains no run: the runs are rows and folders outside of the course.

### Export

`exportNode(...)` exports the form with `RepositoryEntryImportExport` into the folder of the course element ident, for `WITH_REFERENCE` and `WITH_SOFT_KEY`. The export contains no run.

### Import

`importNode(...)`:

1. With `WITH_REFERENCE` and an exported form, it imports the form as a new learning resource and sets the new soft key (`ScenarioRubric.replaceFormReference(...)`).
2. With `WITH_SOFT_KEY` it keeps the soft key.
3. In every other case it removes the form reference (`ScenarioRubric.removeFormReference(...)`). The scenario keeps its criteria and the editor asks for a form.
4. Then `storeImportedScenario(...)` stores a readable scenario again with `ScenarioResolver.store(...)`. This computes the hash and generates the record of the instructions with the checks of the editor and the input guard. A scenario that cannot be read loses its record.

An imported course can bring any record and any hash. Step 4 makes sure that the publish trusts only a record that this instance computed.

### Archive

`CommTrainerCourseNode` writes the runs into three archives with `CommTrainerRunArchive` of the module. See the [module documentation](../../../modules/commtrainer/package.md#archive), chapter 9, for the files and their content. No archive contains audio.

| Archive | Method | Learners | Person who gets the archive |
|---------|--------|----------|-----------------------------|
| Course archive (`CourseArchiveExportTask`) | `archiveNodeData(...)` | The identities of the `ArchiveOptions`, else `ScoreAccountingHelper.loadUsers(...)`, as the course element "Task" | `ArchiveOptions.getDoer()` |
| Course element deleted and course published (`PublishProcess.archiveDeletedNode`), course before its permanent deletion (`CourseFactory.archiveCourseToDelete`) | `archiveNodeData(...)` without options | `ScoreAccountingHelper.loadUsers(...)` | Not known: `CommTrainerRunArchive.UNKNOWN_VIEWER` |
| Reset of the data of a participant (`ResetCourseDataHelper`) | `archiveForResetUserData(...)`, before `resetUserData(...)` deletes the runs | The participant | The person who resets |

`CourseArchiveContext.acceptCourseElement(...)` accepts the course element, thus the wizard of the course archive lists it.

The zip under the path of the course element. A course element without a path (the archive of a deletion) gets the folder `commtrainer_<short title>_<date>`:

```
<path>/conversations.xlsx
<path>/<last name>_<first name>_<nick name>/run_01_transcript.html
<path>/<last name>_<first name>_<nick name>/run_01_evaluation.html
```

The archive of a reset has no folder per participant: the files of the runs are next to `conversations.xlsx`. The archive of a reset is in the language of the participant, as the course element "Form" does it. The user properties of the table are the ones of `ScoreAccountingHelper`.

The access check is the one of the stored run view: `CommTrainerRunService.canView(...)` per run, with the person who gets the archive. The `CommTrainerCoachRights` of the archive accept the Learners of the archive: the course decides who may create an archive and for which participants.

| Access of the run | Row in `conversations.xlsx` | Evaluation | Transcript |
|-------------------|-----------------------------|------------|------------|
| `PRIVATE` | yes, without score, passed and correction | no | no |
| `EVALUATION` | yes | yes | no |
| `CONVERSATION` | yes | yes | yes |
| Own run of the person who gets the archive | yes | yes | yes |

---

## 9. Tests

| Test | Content |
|------|---------|
| `src/test/java/org/olat/course/nodes/CommTrainerCourseNodeTest.java` | The publish check (`isConfigValid_*`, 16 tests), the import (`importNode_*`, 5 tests), `isCoachView_coachOwnerAdminWithoutParticipation` |
| `src/test/java/org/olat/course/nodes/commtrainer/CommTrainerAssessmentTest.java` | Assessment configuration with and without score and attempts, learning path criteria and default trigger |
| `src/test/java/org/olat/selenium/CommTrainerTest.java` | Browser tests of the course element: `ownerAddsElementAndCreatesScenario`, `participantSeesAiNoticeBeforeStart` |
| `src/test/java/org/olat/course/nodes/commtrainer/CommTrainerDeletionTest.java` | Folder of a stored run, own deletion, one run, reset, deletion of the course element (also during a conversation), trash and permanent deletion of the course, deletion of a person and of a correcting coach, deletion of a referenced form |
| `src/test/java/org/olat/course/nodes/commtrainer/CommTrainerArchiveTest.java` | Course archive with a run "Conversation and evaluation", a run "Evaluation only" and a private run, archive of a reset for a coach and for the participant, archive of a deleted course element |
