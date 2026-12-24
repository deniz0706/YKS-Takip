# Idempotency Ledger Migration Design

Status: design proposal only. No application code or user data is changed by this document.

Related: #137, PR #121, #116–#119.

## 1. Goal and non-negotiable guarantees

Replace unbounded SharedPreferences JSON operation-ID arrays with durable, queryable idempotency records. A retry after process death, app restart, date rollover, or a failed downstream stage must not duplicate a business effect.

The migration must:
- Preserve every existing operation ID and every pending outbox payload.
- Keep partial-stage retry semantics, especially questions committed on one date while minutes remain pending and are applied on a later date.
- Never delete legacy keys until migration and post-migration verification are complete.
- Block destructive writes when legacy data is malformed or incomplete.
- Avoid changing ranking, OBP, net calculation, or TYT/AYT duration rules.

## 2. Current state confirmed on the PR #121 branch

Six unbounded SharedPreferences idempotency ledgers were found:

| Key | Repository | Protected effect |
|---|---|---|
| `completed_exam_save_ids_v1` | `ExamSessionRepository` | Prevents a completed exam save from replaying. |
| `attention_applied_operations` | `ExamSessionRepository` | Prevents duplicate attention-error counter increments. |
| `applied_session_operations` | `StudyRepository` | Tracks question/minute stages for a focus/exam save. |
| `applied_operations` | `StudySessionLogRepository` | Prevents duplicate subject/topic segment appends. |
| `applied_session_ids` | `ProductivityLogRepository` | Prevents duplicate productivity session rows after pause/retry. |
| `applied_wrong_operations` | `LearningRepository` | Prevents duplicate learning-outcome wrong-count updates. |

The visible subject log is capped at 300 entries and productivity history at 1,000 entries. Those display limits do not bound the separate idempotency sets.

The pending exam-save payload is stored separately as `pending_exam_save_v1`. It must remain durable and resumable until every stage is complete.

### Replay-source map and candidate retirement points

| Ledger | Known replay source | Earliest candidate retirement point | Remaining proof needed |
|---|---|---|---|
| `completed_exam_save_ids_v1` | A later `saveExamAndJournal()` call with the same exam ID; this check is not limited to an active outbox. | Only after the exam's durable business record itself can prove its journal was completed, or a documented replay horizon expires. | Verify exam deletion, re-import, backup/restore and downgrade behavior. Do not prune based only on the pending outbox being empty. |
| `attention_applied_operations` | Replaying `pending_exam_save_v1` and its `wrongReasons`. | After every downstream stage for that pending exam save is complete and the outbox is durably cleared. | Confirm there is no other caller/replay source and that backup restore cannot resurrect an older outbox without matching dedupe state. |
| `applied_session_operations` | The active `save_operation_id` in FocusSessionRepository, plus the operation ID retained in the pending exam-save payload. | For a standalone focus save, after timer cleanup is durably committed; for an exam save, only after the exam outbox and all later stages complete. | Verify every caller and the order of timer cleanup versus outbox completion. Preserve partial question/minute stages until then. |
| `applied_operations` | Replaying subject/topic segments from `pending_exam_save_v1`. | After all segments are committed and the exam outbox is durably cleared. | Confirm no import/restore path can replay those segments independently. |
| `applied_session_ids` | The pending productivity segment fields in FocusSessionRepository (`pending_productivity_segment_id` and its payload). | After the productivity row+ID commit succeeds and the pending segment payload is durably cleared. | Check backup/restore consistency and all pause/retry paths before deleting the ID. |
| `applied_wrong_operations` | Replaying wrong outcomes from `pending_exam_save_v1`. | After all learning updates complete and the exam outbox is durably cleared. | Confirm no other caller/replay source and backup/restore consistency. |

These are candidate lifecycle boundaries, not authorization to prune. The current code does not yet perform this coordinated retirement. In particular, exam completion is replayable by exam ID even when no pending outbox exists, so it needs a durable completion marker on the exam/business record or another explicit policy.

### Backup, restore and downgrade findings (PR #121 source audit)

There are two different backup systems, and they must not be conflated:

1. **Android Auto Backup / device transfer:** the app manifest has `allowBackup=true`; both legacy `backup_rules.xml` and Android 12+ `data_extraction_rules.xml` exclude only `ai_secret_store.xml`. Thus app SharedPreferences (including the operation ledgers and pending outboxes) are eligible for platform backup/restore, alongside app database/files subject to Android's backup behavior. This preserves same-device app-state relationships when the platform restores a consistent app-data snapshot, but it is not a portable guarantee across every OEM/Android version or an explicit app-level transaction snapshot.
2. **User-created FullBackupManager ZIP (schema v3):** it exports selected business data/configuration, not the complete SharedPreferences files. The import is merge-only and leaves many target-local keys untouched.

Exact v3 coverage observed:
- `yks_productivity_sessions` is in `FeaturePrefsBackupManager.PREFERENCE_FILES`; its whole allow-listed preference file is exported/imported, so `sessions` and `applied_session_ids` travel together in that feature section.
- `yks_takip_study` exports only the `study_days` business rows through `StudyBackupManager`; `applied_session_operations` and pending import rollback snapshots are not in the ZIP. Restore merges study days and does not replace the local stage ledger.
- `yks_learning_journal` exports learning outcomes/questions/photos through `LearningArchiveManager`; `applied_wrong_operations` is not in the ZIP.
- `yks_exam_session_v1` exports exam type, duration, migration flag and splits only; it does not export `pending_exam_save_v1`, `completed_exam_save_ids_v1`, `attention_error_counts`, or `attention_applied_operations`.
- `yks_focus_session` exports timer duration/accumulated/running-start/carry fields only; it does not export `save_operation_id`, `save_operation_date`, question/minute carry-stage fields, or the pending productivity segment payload.

This means a user-created ZIP is **not a complete replay-state backup**. That is acceptable only if the product explicitly treats pending operations as device-local and ensures the exported business snapshot cannot be combined with a conflicting target-local pending operation. The merge is not uniformly target-local-preserving. `FocusSessionBackupManager.importJson()` writes the imported timer fields without clearing target-local pending segment/save-operation fields. Separately, `FeaturePrefsBackupManager.importJson()` writes every allow-listed key present in the archive into the destination preference file, overwriting same-named destination keys without clearing absent keys. Since `yks_productivity_sessions` includes both `sessions` and `applied_session_ids`, an imported archive can replace the destination's productivity rows/ledger while a destination-local pending productivity payload remains in `yks_focus_session`. That cross-file combination can make a still-pending local segment appear unapplied and allow it to append again. This is a concrete unresolved conflict, not merely a hypothetical target-local-key concern. Define the intended import policy (reject, defer, or safely reconcile conflicting pending operations) and test it before changing this contract.

The restore rollback snapshot in `FullBackupManager` captures several preference files including `yks_takip_study`, `yks_focus_session` and `yks_exam_session_v1`, but that is an in-memory rollback safety net for the import operation, not an exported backup of all keys. `LearningArchiveManager` owns its own learning/photo rollback.

Required new tests before ledger retirement:
- Export/restore a device with pending exam save, pending focus save, pending productivity segment and partial question/minute stage; document which are intentionally omitted from the ZIP and prove no loss or duplicate effect on either source or destination.
- Import a ZIP into a destination that already has a pending local operation and active timer; verify no conflicting state is silently combined.
- Confirm feature-data export/import keeps productivity rows and their applied IDs paired, including old v1/v2 ZIP compatibility.
- Verify Android backup/restore behavior with a populated app-data snapshot on supported Android API levels; do not treat XML configuration alone as a physical restore test.
- Verify app downgrade/upgrade behavior with pending outboxes and old app versions. Do not prune an ID merely because a user ZIP omits it.

## 3. Database selection

The Android app has a SQLDelight 1.5.5 database, opened by `DatabaseHolder` as `yks_takip.db`, and its schema includes `study_days`. However, **the #121 timer/session write path does not currently use that table**:

- `ExamSessionRepository.applyPendingSave()` calls `FocusSessionRepository.saveToToday()`.
- That path calls the legacy `StudyRepository`, which stores both `KEY_STUDY_DAYS` and `KEY_SESSION_OPERATIONS` in the `yks_takip_study` SharedPreferences file and commits those two values together.
- `SqlStudyRepository` is a separate SQLDelight-backed path used by other study-history operations. Its existence does not make it the storage owner for the timer/session stages.
- The newer KMP `:core:database` module uses SQLDelight 2.4.1 and a separate schema/driver setup.

Therefore, the database choice is **not yet settled for an end-to-end transactional migration**. Simply adding operation tables to `yks_takip.db` would split the timer's daily-study effect from its stage ledger and would not satisfy atomicity.

**Required architecture decision before Phase A schema work:** either (a) explicitly migrate the timer's daily-study effect and all required replay state into the same SQLDelight database transaction, including a lossless bridge with the separate `SqlStudyRepository` path, or (b) retain the current SharedPreferences effect+ledger pair together until a complete storage consolidation can move both. Do not move only the dedupe marker.

Do not move these repositories to `:core:database` or upgrade SQLDelight as part of this work. A later KMP consolidation can be a separate project after parity and migration strategy are proven. Verify the generated schema version and migration files on the exact integration base before any schema change.

## 4. Proposed durable model

Use a single operation record plus per-stage records. Names below are conceptual and may be adjusted to match the repository's SQLDelight naming conventions.

### operation_records

- `operation_id TEXT PRIMARY KEY`
- `operation_type TEXT NOT NULL`
- `created_at_epoch_ms INTEGER NOT NULL`
- `completed_at_epoch_ms INTEGER NULL`
- `status TEXT NOT NULL` (pending / partially_applied / completed)
- `source_exam_id INTEGER NULL UNIQUE` (for one-shot exam-save identity where applicable)

### operation_stages

- `operation_id TEXT NOT NULL`
- `stage_key TEXT NOT NULL`
- `status TEXT NOT NULL`
- `applied_date TEXT NULL`
- `PRIMARY KEY(operation_id, stage_key)`
- Foreign key to `operation_records`

Keep stage state explicit. Do not store an opaque JSON blob as the only source of truth for stage completion.

### Business effects

The current implementation already commits several effect+ledger pairs together, but in SharedPreferences rather than SQLite:

- Daily study JSON + question/minute stage JSON are committed by one `StudyRepository` preferences edit.
- Subject/topic entries + `applied_operations` are written through one `StudySessionLogRepository` preferences edit.
- Productivity session rows + `applied_session_ids` are committed together.
- Learning outcomes + `applied_wrong_operations` are committed together.
- Attention error counts + `attention_applied_operations` are committed together.
- Exam parent/subject rows are written through SQLDelight, while the pending exam outbox and completed-save IDs are in SharedPreferences. This is a cross-store orchestration boundary; retry safety depends on re-upserting the same exam identity and replaying each downstream stage idempotently.

These existing same-store pairs should not be described as currently having a per-write crash window between effect and ledger. The immediate issue is unbounded ledger growth and fragmented storage. A future SQLite cutover must move each business effect and its dedupe state together in one transaction. Moving only the ledger is prohibited.

## 5. Critical daily-limit behavior

The current flow intentionally allows:
1. Questions to be committed on the original day.
2. Minutes to remain pending if adding them would exceed the daily cap.
3. The same operation ID to be retried on a later date.
4. Minutes to be committed on the later date without adding questions again.

The SQL transaction must preserve these independent stages. A later-date retry must:
- Observe the question stage as already applied.
- Add zero questions.
- Apply the pending minutes to the retry date only if the existing daily-limit rule allows it.
- Record the actual minutes date.
- Mark the minute stage complete in the same transaction as the daily row update.

Do not collapse this into a single completed boolean.

## 6. Lossless migration protocol

Use a versioned, restartable migration state machine:

1. **Preflight:** read every legacy key strictly. Validate JSON shape, IDs, stage flags, dates, and payloads. If any source is malformed, preserve all source keys and block migration writes with a visible diagnostic. Never coerce corrupt data to an empty collection.
2. **Snapshot:** capture the exact raw legacy values and a migration version marker. Do not clear or rewrite the source keys.
3. **Import:** insert all operation records and stage rows transactionally using conflict handling that verifies an existing row matches the imported identity/state. Conflicting content is a hard error, not an overwrite.
4. **Verify:** compare source and destination counts and identities, including partially applied stages and pending outbox IDs. Verify each pending payload still resolves to the same operation ID.
5. **Dual-read / single-write transition:** after verification, repositories read the SQL ledger and write business effects + stage state in one DB transaction. Keep legacy keys untouched as a recovery snapshot.
6. **Soak and rollback window:** collect diagnostics and test upgrade/restart paths. Do not delete legacy keys in the first release.
7. **Retirement:** remove legacy keys only in a later, explicitly reviewed migration after the supported rollback window and proof that no old app version can resume using them.

Migration must be idempotent: rerunning any step after process death must not duplicate rows or advance a stage twice.

## 7. Phased implementation plan

### Phase A: storage ownership and migration tests
- Map every read/write path for daily study history and confirm how `StudyRepository` and `SqlStudyRepository` are reconciled in the shipped app.
- Confirm schema/migration version and current app DB creation path.
- Decide whether the first production cutover can safely unify the timer's daily-study effect and stage ledger in the existing Android database. If not, keep that pair together in SharedPreferences for this release.
- Add schema only after the ownership decision; test duplicate insert, conflicting import, corrupt source, interrupted import, restart and re-run.
- No production repository cutover yet.

### Phase B: daily study + session stages
- If SQL cutover is selected, move both the timer's daily-study effect and `applied_session_operations` into one SQLite transaction, and reconcile the separate `SqlStudyRepository` path without overwriting or losing existing study days.
- Otherwise retain the existing same-SharedPreferences atomic pair and define a separate safe retention strategy; do not pretend the SQLite table owns this path.
- Preserve separate question/minute stages and actual minutes date.
- Add tests for same-day cap, next-day retry, process recreation, concurrent repository instances and exactly-once questions.

### Phase C: exam save + subject segments
- Commit exam parent/subjects and exam-save operation status transactionally.
- Move subject/topic log rows and their operation stage into the same database.
- Preserve pending exam payload until every downstream effect is complete.
- Verify that an interrupted save resumes from the first incomplete stage.

### Phase D: learning + attention + productivity
- Move the learning outcome and attention counter effects into SQL tables before moving their dedupe records.
- Move productivity session rows with their operation stage.
- Keep independent feature migrations isolated and reversible.

### Phase E: retention and compaction
- **A SQL table or a compact tombstone per operation is still unbounded** if one identity is retained for every operation forever. Database migration alone does not satisfy the bounded-storage goal.
- The current code does not establish a maximum replay age for all six operation types. Do not invent a TTL or prune by count/date.
- For each operation type, prove whether its identity can be represented by an existing durable business key (for example, a stable exam identity) without allowing replay to reapply a side effect. If not, retain the dedupe identity until a separately reviewed replay-horizon policy exists.
- Any TTL/compaction proposal must cover pending outboxes, old backups/imports, app downgrade/rollback, and supported old app versions. If any of those can replay an old operation, its identity cannot expire.
- Until those proofs exist, report storage as queryable but not bounded, and keep #137 open.
- Benchmark large histories and indexed lookups. Avoid loading/parsing the full ledger for every write.

## 8. Required acceptance tests

- Existing install with all six legacy keys migrates without losing any ID.
- Each migration step can be interrupted and rerun.
- Malformed JSON or conflicting destination records preserve legacy data and block destructive writes.
- Replaying a completed operation changes no business row.
- Process death after each individual stage resumes from the first incomplete stage.
- Daily-limit partial operation adds questions once and minutes on the later eligible date once.
- Concurrent repository instances cannot both apply the same operation.
- Subject log truncation and productivity history retention do not remove dedupe protection.
- Exam save can resume after the exam SQL transaction but before journal stages finish.
- Learning and attention effects cannot be committed twice.
- Performance remains acceptable with a large historical operation set.
- Existing backup/import behavior remains compatible and protected user data is unchanged.

## 9. Out of scope

- Ranking engine or calibration changes.
- OBP behavior.
- Net calculation.
- TYT/AYT exam durations.
- Dependency/toolchain upgrades.
- KMP database consolidation.
- Deleting user data or automatically clearing legacy SharedPreferences keys.
- Declaring physical process-death or device acceptance complete based only on Robolectric tests.

## 10. Release gate

Do not merge a production cutover until:
- All phases that are included in the release have their business effects and idempotency state in the same transaction boundary.
- Upgrade tests cover an existing installation with populated legacy data.
- Instrumented device tests cover app restart/process death and retry.
- Rollback behavior is documented.
- The user-facing data export/backup path is checked against the new storage.

### Existing test coverage audit (PR #138 branch)

The current backup tests do not yet prove the required full-archive behaviors:

- `FullBackupV1MigrationTest` does not construct/import a real v1 or v2 archive for its compatibility assertions. Its version tests assert hard-coded set membership and boolean expressions; the `makeV1Zip()` helper is empty. The one real archive test checks that a malformed nested learning ZIP is rejected before settings are applied.
- `FocusSessionBackupManagerTest` and `ExamSessionBackupManagerTest` exercise their section serializers directly against the same preference context. They do not exercise a full ZIP merge into a destination that already has pending local outboxes.
- The feature-preference test checks one `review_xp_ledger` round trip. It does not test `yks_productivity_sessions` with `sessions` + `applied_session_ids`, nor a destination-local pending productivity segment.
- `StudyBackupManagerTest` covers section parsing and validation, not full import/rollback behavior with a pending `StudyRepository` stage ledger.
- No `FullBackupManagerTest` is present in the inspected test tree. In particular, there is no end-to-end test of export → prepareImport → merge, duplicate ZIP import, merge rollback, or import interruption.

### Recommended restore conflict policy (proposal, not implemented)

Use a **destination preflight rejection** for any in-flight study/exam timer operation, rather than trying to union or selectively preserve individual ledgers. Run this check at the very start of `FullBackupManager.merge()`, before `LegacyDataMigrator.ensureMigrationReadyForWrites()` and before any preference/DB write. If the destination has an active or unsaved timer, a pending productivity outbox, a pending daily-save operation, or a pending exam-save outbox, reject the import with a clear Turkish message asking the user to finish/retry/save the local session first, then retry the restore.

At minimum, the preflight must treat the destination as busy if any of these are present:

- `yks_exam_session_v1`: `pending_exam_save_v1` exists, even if its JSON is malformed. Presence is enough to avoid destroying/replaying an uncertain operation.
- `yks_focus_session`: `save_operation_id` exists; `pending_productivity_segment_id` exists; `started_at` is positive; `accumulated` is positive; or an active `segment_id` exists. These cover an unfinished daily save, paused productivity outbox, and an active/paused-but-unsaved focus timer that the imported timer fields could overwrite or mismatch with local segment metadata.

This is intentionally conservative: a configured but unused timer (duration/stopwatch preference only, zero elapsed, no started/segment/outbox keys) does not block restore. A source archive may still be created while the source device has in-flight work, but that in-flight outbox is not transferred; it remains on the source device and must be completed there. The archive transfers completed business data, not an in-flight transaction.

Do not try to fix the conflict by independently unioning `sessions` and `applied_session_ids`: the visible productivity list is capped at 1,000 while the ID ledger is not, and the current data model does not retain a one-to-one mapping from every historical ID to a visible row. A naive union cannot prove the paired state. Rejecting a busy destination is the smallest safe import-contract change. If a future product requirement demands importing into a busy destination, design a separately scoped, restartable reconciliation transaction with explicit operation ownership and tests.

Preflight rejection must be side-effect free: assert no preferences, SQL exam rows, study days, learning outcomes, or photo files change when it rejects. The check itself must not call repository constructors or methods that can flush/replay pending work. It should inspect the relevant destination SharedPreferences state read-only.

Add the following concrete fixtures/assertions before any ledger-retirement or backup-contract change:

| Scenario | Fixture | Required assertion |
|---|---|---|
| Source pending exam save | Source has `pending_exam_save_v1`, completed IDs and attention ledger; export ZIP | ZIP omission is explicit; source outbox/ledgers remain unchanged; destination never fabricates completion from the imported exam rows alone. |
| Source partial daily stage | Source has question stage applied, minute stage pending, plus matching study day | ZIP imports only study-day business rows; it does not claim to transfer the pending stage. A later source retry adds no questions twice; destination behavior remains governed by its own local stage ledger. |
| Source pending focus save | Source has `save_operation_id`, save date and partial question/minute carry fields | These fields are absent from the ZIP; source retry after export remains exactly-once. |
| Source pending productivity segment | Source has pending segment ID/payload in focus prefs and matching productivity session ledger | ZIP section coverage is explicit; source retry remains exactly-once. |
| Destination pending productivity + imported source feature data | Destination has pending productivity segment in `yks_focus_session`; source ZIP has `yks_productivity_sessions` with different `sessions` and `applied_session_ids` | Import must not silently combine imported rows/IDs with the destination pending payload. Assert the chosen conflict policy and prove no duplicate or lost segment after retry. |
| Destination pending focus/exam operation + imported active timer/session config | Destination has pending operation fields; source ZIP has active timer config | Either reject/defer the conflicting section or prove the resulting state is coherent; never silently pair source timer values with destination operation payload. |
| Duplicate import | Import the same v1, v2 and v3 ZIP twice | Business rows are not duplicated; existing local progress wins according to documented merge rules; pending local outboxes remain safe. |
| Rollback after late failure | Force learning merge to fail after settings, focus, exam, feature prefs, study and exam writes | All captured preference files, study rows, exams and photo files return to the exact pre-import state; verify commit failures are surfaced. |
| Process interruption during merge | Terminate between each ordered merge stage, then relaunch | Document current non-atomic behavior or add a restartable import journal; no partially imported archive may be reported as fully restored. |
| Real v1/v2 compatibility | Build representative historical ZIP fixtures with only the sections actually present in each version | `prepareImport` and `merge` accept the real archives and preserve missing optional destination data. Do not substitute constant-only version assertions. |
| Android platform restore | Populated app data with pending outboxes and all six ledgers, backed up/restored on supported API/OEM combinations | Compare paired business effects, pending payloads and dedupe IDs after restore; XML allow-list review alone is insufficient. |

The full-archive import currently snapshots preference files for exception rollback, but this is not a process-death transaction: a crash between merge stages bypasses the catch/restore block. The release gate must either test/document this limitation and prohibit conflicting pending-state imports, or introduce a separate restartable import transaction design. Do not fold that broader import transaction redesign into the idempotency-ledger schema migration without a separately scoped decision.


## Follow-up: Full ZIP restore conflict tracked separately

The concrete destination-side pending-operation conflict in the selective, merge-only FullBackupManager ZIP is tracked as [#139](https://github.com/deniz0706/YKS-Takip/issues/139). That issue owns the read-only preflight at the start of `FullBackupManager.merge()` and real ZIP/no-write regression tests. Keep this design PR documentation-only: do not implement the restore guard or change application code here. The ledger migration must still account for backup/restore and downgrade replay sources before any retention or retirement policy is approved.
