# Checks

Run 2026-11-30 on OpenJDK 21.0.13, Maven 3.9.11, 4 cores, x86-64 Linux. `mvn` was run with `-o` once the dependencies were in `~/.m2`.

## Fix branch

`fix/nbsi-stale-copy-resurrects` (`8d3a651`, one commit on `master` `8b7fb37`).

| | result |
|---|---|
| `mvn install -DskipTests` | pass |
| `mvn spotless:check` | only `NonBlockingHashMapLongZeroKeyTest.java` is flagged, the same as on `master` `8b7fb37` (it came in with JCTools/JCTools#435). Builds below use `-Dspotless.check.skip=true` for that reason. |
| `nbsi_tester`, with the fix | 8 run, all pass |
| `nbsi_tester`, main-code change reverted | only the new test fails: `testRemovedStaysRemovedDuringResize: round 42562: 961 is back after remove() returned true` |
| `nbsi_tester` x20, with the fix | 20 of 20 pass |
| `nbsi_tester` x10, main-code change reverted | 10 of 10 fail, each on the new test (`... is back after remove() returned true`) |
| `org.jctools.maps.**` in `jctools-core`, with the fix | 2,600 run, 0 failures, 10 skipped (75 min; the linearizability tests take most of it) |

In an earlier run of `nbsi_tester` x10 on stock code, the existing `testConcurrentSimple` also failed once ("concurrent size=0"). That is probably the same bug.

## Whole suite

`mvn test -pl jctools-build,jctools-core,jctools-core-jdk11` (the CI test command):

| | build-tools | core | core-jdk11 |
|---|---|---|---|
| `master` `8b7fb37` | 57 run, 0 failures | 11,790 run, 0 failures, 1,025 skipped | 3,342 run, 0 failures, 412 skipped |
| all four JCTools fix branches merged (`a1d7718`) | 57 run, 0 failures | 11,795 run, 0 failures, 1,025 skipped | 3,344 run, 0 failures, 412 skipped |

The 5 extra core tests and 2 extra jdk11 tests are the new ones from the four branches. 46 min on `master`, 46 min merged.

## Standalone reproducer (`repro/run.sh`, 20 s unless noted)

| | rounds | rounds with a removed element back |
|---|---|---|
| jctools 4.0.7 (Maven Central) | 13,148 | 6 |
| `master` `8b7fb37` | 8,571 | 2 |
| the fix branch (`8d3a651`), 90 s | 38,448 | 0 |
| the fix branch (`8d3a651`), 20 s | 8,313 | 0 |

The fixed runs ran while other tests were using the machine, so they did fewer rounds per second.

## Not run

- The whole suite on this branch alone: it was run on the four branches merged, and the tests near the change were run on this branch.
- JDK 8 or 11 (the build targets Java 8; only JDK 21 was used).
- jcstress, and any other machine or architecture.
