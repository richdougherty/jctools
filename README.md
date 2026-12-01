# MpscArrayQueue.offerIfBelowThreshold with a threshold above the capacity overwrites elements

**Problem.** `MpscArrayQueue.offerIfBelowThreshold(e, threshold)` with `threshold` above the capacity accepts elements into a full queue. Each one overwrites an element the consumer has not taken yet. The consumer then reads elements out of order, and `poll()` spins for ever. All six generated forms are affected.

**When.** Whenever the threshold is larger than the capacity and the queue fills. The capacity is the requested one rounded up to a power of two. `Integer.MAX_VALUE` as "no limit" is affected. Single-threaded and deterministic.

**Upstream.** Issue [JCTools/JCTools#442](https://github.com/JCTools/JCTools/issues/442); PR [JCTools/JCTools#440](https://github.com/JCTools/JCTools/pull/440), from the fix branch below.

**Affected versions.** jctools-core and jctools-core-jdk11 4.0.7 (run), and `master` at 8b7fb37 (run).

**Fix.** Branch [`fix/mpsc-offer-below-threshold-capacity`](https://github.com/richdougherty/jctools/tree/fix/mpsc-offer-below-threshold-capacity), one commit on `master` 8b7fb37:

- Clamp the threshold to the capacity, and regenerate the generated copies.
- New tests for the Unsafe, `atomic` and `varhandle` forms.

## Files

| File | What |
|---|---|
| [issue.md](issue.md) | the issue text |
| [prs.md](prs.md) | the PR title, description and commit message |
| [CHECKS.md](CHECKS.md) | what was run, with commits and results |
| [repro/](repro/) | `ThresholdProbe.java` (JCTools only), `run.sh`, `fix.diff`, `test.diff`, and the output on 4.0.7, `master` and the fix |

## Reproduce

```bash
git fetch https://github.com/richdougherty/jctools finding/0291 && git checkout FETCH_HEAD
```

```bash
repro/run.sh                     # 4.0.7 from Maven Central: "relaxedPoll got [5, 6, 7, 4]; then poll() still spinning"
```

```bash
repro/run.sh ~/src/jctools       # a checkout after `mvn install -DskipTests`, e.g. the fix branch: "[1, 2, 3, 4]; then poll() returned null"
```
