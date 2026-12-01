# NonBlockingSetInt: removed elements come back after a resize

## Summary

When a `NonBlockingSetInt` grows while other threads remove elements, a removed element can reappear. `remove(i)` returns `true`, nobody adds `i` again, and later `contains(i)` is `true`. `size()` then disagrees with iteration (for example `size()` 1, two elements iterated). Any operation that helps a resize copy can cause it, so normal use is enough: one thread adding beyond the current range while others remove.

## Versions

- jctools-core 4.0.7 (run).
- `master` at 8b7fb37 (run). The code is the same, only reformatted.

## Reproducer

Plain JVM, stock jar, no hooks. Each round: a fresh set with one element in each of 64 words. Then, released together, one thread adds an element far out of range (forcing a resize), and three threads remove every element. After the round, every element whose `remove()` returned `true` must be absent.

The program is `repro/NbsiResurrectStress.java` on the `finding/0322` branch of richdougherty/jctools. On 4 cores, 20 s:

```
round 6370: 1 removed elements present again; size()=1 iterated=2
rounds=13148 roundsWithResurrection=6 resurrectedElements=6 sizeMismatchRounds=6
```

Earlier runs: 21 in 23,382 rounds, 3 in 7,022, and 1 in 12,199. The existing test `nbsi_tester.testConcurrentSimple` can fail on `master` the same way ("concurrent size=0"): once in 10 runs here.

## Cause

While the bit vector grows, each 64-bit word is copied from the old array to the new one by any thread that helps, in [`NBSI.help_copy_impl`](https://github.com/JCTools/JCTools/blob/8b7fb37eb41d36dcc2f66155a4344fe1c045fa40/jctools-core/src/main/java/org/jctools/maps/NonBlockingSetInt.java#L477-L530):

1. Freeze the old word (set its sign bit) and read its bits.
2. If the new word is 0, CAS it from 0 to the old bits.
3. CAS the old word to "immutable, empty".

Step 2 takes "new word is 0" to mean "not copied yet". But 0 is also what the new word holds after it was copied and a `remove()` emptied it. For example:

1. The set holds `{1}`. Thread G calls `add(100)` (out of range). It installs the larger vector, starts helping copy word 0, reads the frozen bits `0b10`, and is delayed before step 2.
2. Thread H calls `add(70)`. It helps too, copies word 0 (the new word is now `0b10`), marks the old word done, and the new vector is promoted.
3. Thread R calls `remove(1)`. The new word goes from `0b10` to 0, and `remove` returns `true`.
4. G resumes. It reads the new word, sees 0, and CASes it from 0 to the stale `0b10`.

Element 1 is back. `size()` is a separate counter, so it no longer matches the bits.

## Suggested fix

Let only the thread whose CAS froze the word copy it:

- That thread ORs the old bits into the new word, then marks the old word "immutable, empty" with a volatile store.
- Any other thread that finds the word frozen waits until the old word reads "immutable, empty".

Then no second writer can mistake an emptied new word for an uncopied one. The cost is that resizing is no longer lock-free: if the copying thread is descheduled between freezing a word and marking it copied, threads that need that word wait (yielding) until it runs again. The class Javadoc says so. A per-word "uncopied" marker can't make it lock-free: a word holds 63 element bits plus the sign bit, so every value is one the word can also hold later, and a late helper's CAS from the marker could still succeed.

A lock-free alternative: freeze the whole old table, then build the larger table with every bit already copied and CAS it into `_new`. Any thread can do both steps and every copy is the same, so nobody waits, and nothing is written into a shared table late. The cost is that each thread that takes part in a resize does work in proportion to the table size, rather than 8 words per operation.

With the fix: 0 in 38,448 rounds of the reproducer (90 s), and 0 in 8,313 in a 20 s run.

Two branches, each with the same new test, so you can compare: [`fix/nbsi-stale-copy-resurrects`](https://github.com/richdougherty/jctools/tree/fix/nbsi-stale-copy-resurrects) (copy each word once; others wait) and [`fix/nbsi-resize-lock-free`](https://github.com/richdougherty/jctools/tree/fix/nbsi-resize-lock-free) (complete copies; lock-free). I've opened a PR for each: <PR links>.

I found this with a deterministic concurrency testing tool I'm building, and I used an AI assistant for the analysis and the write-up. I reproduced it on a real JVM with the stock jar.
