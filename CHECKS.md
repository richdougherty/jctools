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

## Lock-free branch, run 2026-12-01

`fix/nbsi-resize-lock-free`: `d494965` (complete copies, CAS install; the same new test as above), then `72427d9` (one builder, others wait while it makes progress).

| | result |
|---|---|
| `mvn install -DskipTests` | pass |
| `mvn spotless:check` | only `NonBlockingHashMapLongZeroKeyTest.java` is flagged, as on `master` |
| `nbsi_tester` | 8 run, all pass, on each commit |
| `NonBlockingSetIntLinearizabilityTest` (Lincheck) | 2 run, both pass, on `d494965` (in the suite below) and on `72427d9` (300 s) |
| `org.jctools.maps.**` in `jctools-core`, `d494965` | 2,600 run, 0 failures, 10 skipped (72 min), the same as `master` |
| standalone reproducer, 20 s runs | 0 in 25,484, 37,816 and 25,106 rounds (before the volatile-read change), 0 in 28,523 (`d494965`); 0 in 9,700, 20,454 and 10,176 (`72427d9`) |

Copies built per resize (`Dup`: adding 0..20,000,000 to a new set 10 times, 190 resizes; instrumented copies of each version):

| threads | `d494965` | `72427d9` |
|---|---|---|
| 2 | 1.63 (82 MB dropped) | 1.00 (0) |
| 4 | 2.56 (248 MB dropped) | 1.00 (0) |
| 8 | 2.48 (383 MB dropped) | 1.00 (0) |

`COPY_PATIENCE` was chosen from 2^16 (1.07 to 1.09 copies per resize, run while the machine was busy), 2^18 (1.03) and 2^20 (1.00 to 1.01). 2^20 idle checks with a yield every 64 took 7 to 14 ms on this machine.

Timings (`Grow`, best of the last 5 of 10 rounds; `MaxLat`, slowest single `add`, 1 thread), JDK 21, 4 cores, machine idle:

| | master | `fix/nbsi-stale-copy-resurrects` | `d494965` | `72427d9` |
|---|---|---|---|---|
| 1 thread | 372 ms | 373 ms | 356 ms | 366 ms |
| 4 threads | 376 ms | 151 ms | 117 ms | 114 to 117 ms, but 340 ms in some JVM runs |
| slowest single `add` | 2.8 ms | 2.6 ms | 5.3 ms | 6.3 ms |

The timings are bimodal for every version: five JVM runs each (2 and 4 threads) gave, for `d494965`, 183 to 195 ms and once 404 ms with 2 threads; for `72427d9`, 186 to 225 ms and once 485 ms with 2 threads, and 101 to 117 ms or 340 to 347 ms with 4 threads. These runs don't show whether waiting makes the slow runs more frequent.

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
