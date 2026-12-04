# Android library database migrations

**Applies to:** Android app, library database in `files/bible.db`
(or `getExternalFilesDir()/bible.db` when one exists).

Personal data is **not** in this database. Notes, highlights, bookmarks, plans,
settings and history live in `user.json` and are never rewritten by a library
migration.

## Version

- The version is stored in the library's `meta` table: `schema` = integer.
- `DatabaseSchema.CURRENT` in `DatabaseSchema.kt` is the version this build
  understands. **It must equal `meta.schema` of the bundled `assets/bible.db`.**
- A database with no `schema` row (older than 1.4.0) is treated as baseline `1`.
- Pack databases carry their own `meta.schema` (`1` today) and are versioned
  separately; this document covers the core library only.

## Startup flow

`BibleDb.openDatabase()`:

1. If an external copy exists, prepare it; if it is unreadable, delete it and fall
   back to the internal copy.
2. If no internal copy exists, unpack the asset to `bible.db.tmp`, `fsync`, and
   rename (space-checked, progress-reported).
3. Read the installed `meta.schema` (read-only probe).
4. If **installed > CURRENT**: throw `UnsupportedSchemaException`. The app shows
   “This Bible library uses schema N… update the app” and keeps the file. Nothing
   is overwritten or deleted.
5. If **installed < CURRENT**: open read-write and run `DatabaseSchema.migrate`
   inside one transaction; each step runs in order and writes its version.
6. Open read-only only after the version equals `CURRENT` and a
   `SELECT COUNT(*) FROM translations` sanity check passes.
7. Unreadable/corrupt files (no version can be read) are replaced from the asset.
   That is the only case where an existing file is overwritten.

## Migration semantics

```kotlin
object DatabaseSchema {
    const val CURRENT = 1
    val MIGRATIONS: Map<Int, (SQLiteDatabase) -> Unit> = emptyMap()
}
```

- Migrations are keyed by **target** version and run from `installed + 1` to
  `CURRENT`.
- `BEGIN` … `COMMIT` wraps the whole set. A missing migration, an SQL error or an
  exception rolls everything back. SQLite DDL is transactional, so a killed
  process leaves the old schema intact.
- The version is written after each step, but the transaction means either all
  steps land or none do.
- A failed migration is reported through `prepare()`; the app shows the error and
  a retry. The old database remains usable by the previous app.

## Adding a schema change

1. Change the import pipeline and regenerate `Resources/bible.db` so its
   `meta.schema` becomes `N`.
2. Set `DatabaseSchema.CURRENT = N`.
3. Add `N to { db -> … }` in `MIGRATIONS`. Use `ALTER TABLE`/`CREATE TABLE`;
   never drop a column in place. Keep each migration deterministic and fast.
4. Never edit a migration that has shipped. Add `N+1` instead.
5. Test the upgrade from `N-1` and from every supported historical version.
6. Regenerate the pack files if the pack schema changes; packs are versioned
   independently.
7. Update this document and `docs/TECHNICAL_AUDIT.md`.

**Do not** bump `CURRENT` without a migration. If the asset is newer than the
code, fresh installs fail loudly (`installed > CURRENT`) rather than silently
overwriting data.

## Tests

`androidTest/.../DatabaseMigrationTest.kt` covers, on a real device:

- fresh database at the current version, unchanged by a no-op migration;
- ordered upgrade with an injected version 2 step;
- missing migration → failure, version unchanged, data intact;
- a migration that throws after DDL → rollback, no partial table, data intact,
  and the same state after closing/reopening the file (interrupted-migration
  recovery);
- newer installed schema rejected without touching data;
- missing `schema` row reads as `null` (treated as baseline by the caller);
- `user.json` is byte-for-byte unchanged across a library migration.

Run:

```bash
cd android
./gradlew :app:testDebugUnitTest :app:connectedDebugAndroidTest
```

Current results on API 36: **38 JVM tests, 14 instrumented tests, 0 failures**.

Manual verification:

- A synthetic database with `meta.schema = 2` produced the
  “schema 2 … supports 1” screen with **Try again**; the file remained on disk.
- A fresh install unpacked the 475 MB asset and opened onboarding normally.

## Limitations

- Migrations run on first open after an update; a slow migration delays the
  first screen. The copy progress UI does not cover migration time.
- No pre-migration backup is kept (a 475 MB copy is too expensive). The
  transaction protects consistency, not disk failure.
- Downgrades are refused; there is no “open the old app” path once a migration
  has committed.
- A database whose `meta` table is missing is treated as schema 1. A deliberately
  malformed file with no metadata is also treated as corrupt and replaced.
- Pack migrations are not implemented yet; packs remain schema 1.
