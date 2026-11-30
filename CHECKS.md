# Checks

Run 2026-11-30 on OpenJDK 21.0.13, Maven 3.9.11, 4 cores, x86-64 Linux. `mvn` was run with `-o` once the dependencies were in `~/.m2`.

## Fix branch

`fix/nbhml-clear-large-during-resize` (`dedb39c`, one commit on `master` `8b7fb37`).

| | result |
|---|---|
| `mvn install -DskipTests` | pass |
| `mvn spotless:check` | only `NonBlockingHashMapLongZeroKeyTest.java` is flagged, the same as on `master` `8b7fb37` (it came in with JCTools/JCTools#435). Builds below use `-Dspotless.check.skip=true` for that reason. |
| `NBHML_Tester2`, with the fix | 11 run, all pass |
| `NBHML_Tester2`, main-code change reverted | only the new test fails: `testClearLargeDuringResize: size after clear(true) and an iteration` |
| `org.jctools.maps.**` in `jctools-core`, with the fix | 2,600 run, 0 failures, 10 skipped (63 min; the linearizability tests take most of it) |

The bug is single-threaded and deterministic, so the test was not repeated.

## Whole suite

`mvn test -pl jctools-build,jctools-core,jctools-core-jdk11` (the CI test command):

| | build-tools | core | core-jdk11 |
|---|---|---|---|
| `master` `8b7fb37` | 57 run, 0 failures | 11,790 run, 0 failures, 1,025 skipped | 3,342 run, 0 failures, 412 skipped |
| all four JCTools fix branches merged (`a1d7718`) | 57 run, 0 failures | 11,795 run, 0 failures, 1,025 skipped | 3,344 run, 0 failures, 412 skipped |

The 5 extra core tests and 2 extra jdk11 tests are the new ones from the four branches. 46 min on `master`, 46 min merged.

## Standalone reproducer (`repro/run.sh`)

| | 2048 puts, `clear(true)`, iterate | 4096 puts, `clear(true)`, iterate |
|---|---|---|
| jctools 4.0.7 (Maven Central) | afterwards size 2048, `get(1)` v1 | afterwards size 4096 |
| `master` `8b7fb37` | the same | the same |
| the fix branch (`dedb39c`) | afterwards size 0, `get(1)` null | afterwards size 0 |

## Not run

- The whole suite on this branch alone: it was run on the four branches merged, and the tests near the change were run on this branch.
- JDK 8 or 11 (the build targets Java 8; only JDK 21 was used).
- jcstress, and any other machine or architecture.
