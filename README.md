# NonBlockingSetInt: removed elements come back after a resize

**Problem.** A `NonBlockingSetInt` element removed while the set is growing can come back: `remove(i)` returns `true`, and later `contains(i)` is `true` with no `add(i)`. `size()` then disagrees with iteration.

**When.** A thread that helps a resize copy a word is delayed between reading the old word and writing the new one, while another thread finishes that word's copy and a remove clears it. This happens in normal concurrent use with adds and removes. On a plain JVM, about 1 in 1,000 to 12,000 rounds of the reproducer.

**Affected versions.** jctools-core 4.0.7 (run), and `master` at 8b7fb37 (run).

**Fix.** Two alternative branches, each one commit on `master` 8b7fb37 with the same new test (`nbsi_tester.testRemovedStaysRemovedDuringResize`):

- [`fix/nbsi-stale-copy-resurrects`](https://github.com/richdougherty/jctools/tree/fix/nbsi-stale-copy-resurrects): only the thread that freezes a word copies it, and other threads wait for that copy (not lock-free). PR text: [prs.md](prs.md).
- [`fix/nbsi-resize-lock-free`](https://github.com/richdougherty/jctools/tree/fix/nbsi-resize-lock-free): freeze the whole old table, build a complete copy, CAS it in (lock-free; more work per resize). PR text: [prs-lock-free.md](prs-lock-free.md).

## Files

| File | What |
|---|---|
| [issue.md](issue.md) | the issue text |
| [prs.md](prs.md) | the PR for the per-word fix: title, description and commit message |
| [prs-lock-free.md](prs-lock-free.md) | the PR for the lock-free fix |
| [repro/bench/](repro/bench/) | the timing programs used to compare the fixes (`Thru`, `Lat`, `retime.sh`) and their raw results |
| [CHECKS.md](CHECKS.md) | what was run, with commits and results |
| [repro/](repro/) | `NbsiResurrectStress.java` (JCTools only), `run.sh`, `fix.diff`, `test.diff`, and the output on 4.0.7 and with the fix |

## Reproduce

```bash
git fetch https://github.com/richdougherty/jctools finding/0322 && git checkout FETCH_HEAD
```

```bash
repro/run.sh                     # 4.0.7 from Maven Central, 20 s: "roundsWithResurrection=6"
```

```bash
repro/run.sh ~/src/jctools       # a checkout after `mvn install -DskipTests`, e.g. the fix branch: 0
```

`SECONDS_TO_RUN` sets the duration (default 20).
