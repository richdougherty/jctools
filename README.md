# SpscGrowableArrayQueue loses an element when the consumer reaches the max size buffer

**Problem.** In normal single-producer, single-consumer use, `SpscGrowableArrayQueue` can lose one element. The consumer then stalls (`poll()` returns `null` while `size()` is not 0) or receives later elements out of order. All six generated forms are affected (Unsafe, `unpadded`, `atomic`, `atomic.unpadded`, `varhandle`, `varhandle.unpadded`).

**When.** At most once per queue: the first time the producer finds the consumer inside the max size buffer, if the producer reads the consumer index between the consumer's two stores in `poll()`. On a real JVM, about 1 in 500 to 2,500 queues that grow to their maximum while in use.

**Affected versions.** jctools-core and jctools-core-jdk11 4.0.7 (run) and `master` at 8b7fb37 (run).

**Fix.** Branch [`fix/spsc-growable-lost-element`](https://github.com/richdougherty/jctools/tree/fix/spsc-growable-lost-element), two commits on `master` 8b7fb37:

- `BaseSpscLinkedArrayQueue.poll()` and `newBufferPoll()` null the slot before they publish the consumer index, and the generated copies are regenerated.
- New test `QueueSanityTestSpscGrowableExtended.testNoElementLostWhenConsumerEntersMaxBuffer` (a stress test).
- Second commit: a jcstress test, `SpscGrowableArrayQueueMaxBufferTest` in `jctools-concurrency-test`. It fails in every configuration on `master` and passes with the fix ([CHECKS.md](CHECKS.md)).

## Files

| File | What |
|---|---|
| [issue.md](issue.md) | the issue text: symptom, reproducer, cause, suggested fix |
| [prs.md](prs.md) | the PR title, description and commit message |
| [CHECKS.md](CHECKS.md) | what was run, with commits and results |
| [repro/](repro/) | `SpscGrowStress.java`, a standalone stress program (JCTools only), `run.sh`, `fix.diff`, `test.diff`, and the output on 4.0.7 and with the fix |

## Reproduce

```bash
git fetch https://github.com/richdougherty/jctools finding/0293 && git checkout FETCH_HEAD
```

```bash
repro/run.sh                     # 4.0.7 from Maven Central: "out of order" and "stalled" rounds
```

```bash
repro/run.sh ~/src/jctools       # a checkout after `mvn install -DskipTests`, e.g. the fix branch: 0 and 0
```

`PROBE_CLASS` picks another form (e.g. `org.jctools.queues.atomic.SpscGrowableAtomicArrayQueue`), and `ROUNDS` the number of queues (default 30,000, about 90 s).
