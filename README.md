# NonBlockingHashMapLong.clear(true) right after the table grows: every cleared key comes back

**Problem.** `NonBlockingHashMapLong.clear(true)` called while a table copy is pending clears only the old table. The next operation that helps the copy promotes the new table, and every cleared key comes back with its old value.

**When.** A copy is pending right after any put that doubles the table (after 2048, 4096-4098, 8192-8198, ... sequential puts). Single-threaded and deterministic. Only the `clear(true)` variant; `clear()` is not affected.

**Affected versions.** jctools-core 4.0.7 (run), and `master` at 8b7fb37 (run).

**Fix.** Branch [`fix/nbhml-clear-large-during-resize`](https://github.com/richdougherty/jctools/tree/fix/nbhml-clear-large-during-resize), one commit on `master` 8b7fb37:

- Finish any pending copy before clearing.
- New test `NBHML_Tester2.testClearLargeDuringResize`.

## Files

| File | What |
|---|---|
| [issue.md](issue.md) | the issue text |
| [prs.md](prs.md) | the PR title, description and commit message |
| [CHECKS.md](CHECKS.md) | what was run, with commits and results |
| [repro/](repro/) | `ClearLargeProbe.java` (JCTools only), `run.sh`, `fix.diff`, `test.diff`, and the output on 4.0.7, `master` and the fix |

## Reproduce

```bash
git fetch https://github.com/richdougherty/jctools finding/0292 && git checkout FETCH_HEAD
```

```bash
repro/run.sh                     # 4.0.7 from Maven Central: "afterwards size 2048, get(1) v1"
```

```bash
repro/run.sh ~/src/jctools       # a checkout after `mvn install -DskipTests`, e.g. the fix branch: "afterwards size 0, get(1) null"
```
