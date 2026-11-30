# NonBlockingHashMapLong conditional remove/replace make the change, then return false

**Problem.** `NonBlockingHashMapLong.remove(long, Object)` and `replace(long, V, V)` match the expected value with `equals`, apply the change, and then return `false` unless the argument is the same object as the stored value. The boxed `ConcurrentMap` overloads and `entrySet().remove` call these methods, so they behave the same. A retry loop written to the `ConcurrentMap` contract applies its update again: one intended increment became five in the reproducer. `NonBlockingHashMap` and `NonBlockingIdentityHashMap` were fixed for this in 2017 (JCTools/JCTools commit fe6d72a). The long-keyed map was missed.

**When.** Whenever the expected value is `equals` to, but not the same object as, the stored one: a boxed number above 127, a string built at run time, any value object that was re-created, copied or deserialized. Single-threaded and deterministic, for table keys and for key 0.

**Affected versions.** jctools-core 4.0.7 (run), and `master` at 8b7fb37 (run).

**Fix.** Already proposed upstream in JCTools/JCTools#439 ("Return remove and replace results based on equals in NonBlockingHashMapLong", opened 2026-11-27). It makes the same change we had written (`objectsEquals`, as in `NonBlockingHashMap`) and adds tests. We have no separate fix branch. Our reproducer passes with #439 (run).

## Files

| File | What |
|---|---|
| [comment.md](comment.md) | a short comment for JCTools/JCTools#439: an independent reproduction and the retry-loop consequence |
| [CHECKS.md](CHECKS.md) | what was run, with commits and results |
| [repro/](repro/) | `NbhmLongEqualsProbe.java` (JCTools only), `run.sh`, `fix-pr439.diff` (the main-code change in #439), and the output on 4.0.7, `master` and #439 |

## Reproduce

```bash
git fetch https://github.com/richdougherty/jctools finding/0290 && git checkout FETCH_HEAD
```

```bash
repro/run.sh                     # 4.0.7 from Maven Central: "returned false", "1000 -> 1005 in 5 attempts"
```

```bash
repro/run.sh ~/src/jctools       # a checkout of #439 after `mvn install -DskipTests`: "returned true", "1000 -> 1001 in 1 attempts"
```
