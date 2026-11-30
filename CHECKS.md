# Checks

Run 2026-11-30 on OpenJDK 21.0.13, Maven 3.9.11, 4 cores, x86-64 Linux. `mvn` was run with `-o` once the dependencies were in `~/.m2`.

## Fix branch

`fix/mpsc-offer-below-threshold-capacity` (`a255b88`, one commit on `master` `8b7fb37`).

| | result |
|---|---|
| `mvn install -DskipTests` (regenerates the generated forms) | pass; the regenerated files match the commit |
| `mvn spotless:check` | only `NonBlockingHashMapLongZeroKeyTest.java` is flagged, the same as on `master` `8b7fb37` (it came in with JCTools/JCTools#435). Builds below use `-Dspotless.check.skip=true` for that reason. |
| new tests, with the fix | `QueueSanityTestMpscArrayExtended` and `MpscAtomicArrayQueueOfferWithThresholdTest`: 5 run, all pass; `MpscVarHandleArrayQueueOfferWithThresholdTest` (jdk11): 2 run, all pass |
| new tests, main-code change reverted | only the new tests fail: `testOfferWithThresholdAboveCapacity` in all three classes (4 failures: Unsafe, `atomic`, `varhandle`, `varhandle` unpadded) |
| `*Mpsc*` and `*MpscArray*` in `jctools-core` and `jctools-core-jdk11`, with the fix | core 4,398 run, 0 failures, 517 skipped; jdk11 1,588 run, 0 failures, 220 skipped |

The bug is single-threaded and deterministic, so the tests were not repeated.

## Whole suite

`mvn test -pl jctools-build,jctools-core,jctools-core-jdk11` (the CI test command):

| | build-tools | core | core-jdk11 |
|---|---|---|---|
| `master` `8b7fb37` | 57 run, 0 failures | 11,790 run, 0 failures, 1,025 skipped | 3,342 run, 0 failures, 412 skipped |
| all four JCTools fix branches merged (`a1d7718`) | 57 run, 0 failures | 11,795 run, 0 failures, 1,025 skipped | 3,344 run, 0 failures, 412 skipped |

The 5 extra core tests and 2 extra jdk11 tests are the new ones from the four branches. 46 min on `master`, 46 min merged.

## Standalone reproducer (`repro/run.sh`)

Capacity 4, offer 1..7 with threshold 8:

| | Unsafe, `unpadded`, `atomic`, `atomic.unpadded`, `varhandle` |
|---|---|
| jctools 4.0.7 (Maven Central) | all 7 accepted; `relaxedPoll` gets `[5, 6, 7, 4]`; then `poll()` spins |
| `master` `8b7fb37` | the same |
| the fix branch (`a255b88`) | 4 accepted; `[1, 2, 3, 4]`; then `poll()` returns `null` |

`MpscBlockingConsumerArrayQueue` (control) gives `[1, 2, 3, 4]` on all three.

## Not run

- The whole suite on this branch alone: it was run on the four branches merged, and the tests near the change were run on this branch.
- JDK 8 or 11 (the build targets Java 8; only JDK 21 was used).
- jcstress, and any other machine or architecture.
