# Checks

Run 2026-11-30 on OpenJDK 21.0.13, Maven 3.9.11, 4 cores, x86-64 Linux. `mvn` was run with `-o` once the dependencies were in `~/.m2`.

## Fix branch

`fix/spsc-growable-lost-element`: `fd09a6b` (the fix and a JUnit stress test, on `master` `8b7fb37`), then `94dfd8f` (a jcstress test, below).

| | result |
|---|---|
| `mvn install -DskipTests` (regenerates the generated forms) | pass; the regenerated files match the commit |
| `mvn spotless:check` | only `NonBlockingHashMapLongZeroKeyTest.java` is flagged, the same as on `master` `8b7fb37` (it came in with JCTools/JCTools#435). Builds below use `-Dspotless.check.skip=true` for that reason. |
| `QueueSanityTestSpscGrowableExtended`, with the fix | 2 run, all pass |
| `QueueSanityTestSpscGrowableExtended`, main-code change reverted | only the new test fails: `SpscGrowableUnpaddedArrayQueue round 257 expected:<23> but was:<39>` |
| `QueueSanityTestSpscGrowableExtended` x20, with the fix | 20 of 20 pass |
| `QueueSanityTestSpscGrowableExtended` x10, main-code change reverted | 10 of 10 fail on the new test |
| `*Spsc*` in `jctools-core` and `jctools-core-jdk11`, with the fix | core 2,397 run, 0 failures, 228 skipped; jdk11 696 run, 0 failures, 86 skipped |

The new test is a stress test: 2 s per queue form, with one reused producer thread.

## jcstress test (second commit, `94dfd8f`), run 2026-12-01

`SpscGrowableArrayQueueMaxBufferTest` in `jctools-concurrency-test` (Unsafe and `atomic` forms): a full `(8, 16)` queue with the consumer 8 behind; one actor polls once, the other offers 9; then every accepted element must drain in order. Built with `mvn package -pl jctools-concurrency-test -am -DskipTests` and run with `java -jar jctools-concurrency-test/target/concurrency-test.jar -t SpscGrowableArrayQueueMaxBufferTest` (`jcstress.yml` runs the whole jar).

| | Unsafe | atomic |
|---|---|---|
| `master` `8b7fb37` + the test, `-m quick` | **FAILED** in 14 of 14 configurations: 4,088 forbidden `9, 0` (element lost) of 47.3 M | **FAILED** in 14 of 14: 1,703 forbidden of 42.7 M |
| fix branch, `-m quick` (35 s) | OK in 14 of 14 | OK in 14 of 14 |
| fix branch, default mode (3.5 min) | OK in 34 of 34, 667 M samples | OK in 34 of 34, 572 M samples |

`mvn spotless:check -pl jctools-concurrency-test`: pass. The `varhandle` forms are not covered: `jctools-concurrency-test` depends on `jctools-core` only.

## Whole suite

`mvn test -pl jctools-build,jctools-core,jctools-core-jdk11` (the CI test command):

| | build-tools | core | core-jdk11 |
|---|---|---|---|
| `master` `8b7fb37` | 57 run, 0 failures | 11,790 run, 0 failures, 1,025 skipped | 3,342 run, 0 failures, 412 skipped |
| all four JCTools fix branches merged (`a1d7718`) | 57 run, 0 failures | 11,795 run, 0 failures, 1,025 skipped | 3,344 run, 0 failures, 412 skipped |

The 5 extra core tests and 2 extra jdk11 tests are the new ones from the four branches. 46 min on `master`, 46 min merged.

## Standalone reproducer (`repro/run.sh`, 30,000 queues of 100 elements, `SpscGrowableArrayQueue(8, 16)`)

| | stalled | out of order |
|---|---|---|
| jctools 4.0.7 (Maven Central) | 1 | 22 |
| `master` `8b7fb37` | 2 | 54 |
| the fix branch (`fd09a6b`) | 0 | 0 |

Earlier runs on 4.0.7: 12 of 30,000 queues (Unsafe), 12 of 15,000 (`atomic`), 30 of 15,000 (`varhandle`). `SpscChunkedArrayQueue`: 0 of 10,000.

## Not run

- The whole suite on this branch alone: it was run on the four branches merged, and the tests near the change were run on this branch.
- JDK 8 or 11 (the build targets Java 8; only JDK 21 was used).
- jcstress on any other machine or architecture (x86-64 only).
