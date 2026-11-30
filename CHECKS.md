# Checks

Run 2026-11-30 on OpenJDK 21.0.13, Maven 3.9.11, 4 cores, x86-64 Linux. `mvn` was run with `-o` once the dependencies were in `~/.m2`.

There is no fix branch for this finding: JCTools/JCTools#439 already makes the fix. Checked against its head, `7f00092` (one commit on `master` `8b7fb37`).

## Standalone reproducer (`repro/run.sh`)

| | `replace` / `remove` with an equal, not same, value (table key and key 0, raw and boxed, `entrySet().remove`) | retry loop, one increment intended |
|---|---|---|
| jctools 4.0.7 (Maven Central) | change made, returns `false` | 1000 -> 1005 in 5 attempts |
| `master` `8b7fb37` | the same | the same |
| JCTools/JCTools#439 (`7f00092`) | change made, returns `true` | 1000 -> 1001 in 1 attempt |

`NonBlockingHashMap` (control) returns `true` on all three.

## Not run

- The JCTools test suite on #439: its own CI covers that.
