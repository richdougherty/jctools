# PR: Copy each word once in NonBlockingSetInt resizes

This is the first of two alternative fixes for the same bug; [prs-lock-free.md](prs-lock-free.md) is the other.

Branch: [`fix/nbsi-stale-copy-resurrects`](https://github.com/richdougherty/jctools/tree/fix/nbsi-stale-copy-resurrects) in richdougherty/jctools, based on JCTools `master` at 8b7fb37. Target: `JCTools/JCTools` `master`.

## Title

Copy each word once in NonBlockingSetInt resizes

## Description

During a resize, a helper that was delayed in `help_copy_impl` can write a word's old bits into the new bit vector after the copy finished and a `remove()` cleared them. The removed elements come back, and `size()` disagrees with iteration. See <issue link>.

**Change.**
- In `NBSI.help_copy_impl`, the thread whose CAS freezes an old word copies it, alone: it ORs the bits into the new word, then marks the old word "immutable, empty" with a volatile store.
- Threads that find the word already frozen wait, yielding, until it reads "immutable, empty".
- The state machine comment and the class Javadoc ("non-blocking") are updated to match.
- Add `nbsi_tester.testRemovedStaysRemovedDuringResize`. For up to 10 s, one thread adds an out-of-range element (a resize) while another removes one element from each of 64 words. It checks that every element whose `remove()` returned `true` is absent.

Trade-off: resizing is no longer lock-free. If the copying thread is descheduled between freezing a word and marking it copied, threads that need that word wait until it runs again. <other PR link> is a lock-free alternative: it freezes the whole old table, builds a complete copy and CASes it in, at the cost of more work per resize. Please pick whichever you prefer.

**Choosing between this PR and <other PR link>.** Timings (median of 12 JVM runs; JDK 21, 4 cores; adding 0..19,999,999 to a new set; details and raw results in CHECKS.md on `finding/0322`):

| threads | master | per-word fix | lock-free (1st commit) | lock-free (both commits) |
|---|---|---|---|---|
| 1 | 372 ms | 374 ms | 358 ms | 361 ms |
| 4 | 387 ms | 175 ms | 117 ms | 114 ms |
| 8 (twice the cores) | 173 ms | 215 ms | 127 ms | 132 ms (3 of 12 runs 246–274 ms) |
| `add`s over 1 ms, 4 threads | 15 | 7 | 51 | 45 |

The per-word fix keeps resizes incremental (fewer slow `add`s) but can block on a stalled copier; the lock-free one is faster with 4 or more threads and never blocks, with more `add`s over 1 ms. The lock-free PR's second commit removes dropped copies (2.5 to 1.00 per resize with 4 to 8 threads) but can wait for a descheduled builder when there are more threads than cores; it can be dropped if you prefer.

**Testing.**
- The new test fails on `master` in 10 of 10 runs (for example `round 42562: 961 is back after remove() returned true`), and passes in 20 of 20 runs with the fix.
- The existing `testConcurrentSimple` failed once in those 10 runs on `master` ("concurrent size=0") and never in the 20 with the fix. It is likely the same bug.
- The standalone reproducer: 6 resurrections in 13,148 rounds on 4.0.7, and 0 in 38,448 (a 90 s run) with the fix.
- `mvn test -pl jctools-build,jctools-core,jctools-core-jdk11`: see CHECKS.md on `finding/0322`.

Fixes #<issue>

## Commit message (as on the branch)

```
Copy each word once in NonBlockingSetInt resizes

While the bit vector grows, any thread that helps the copy could copy a
word: it froze the old word, read its bits, and CASed them into the new
word if the new word was still 0. But 0 also means "copied, then emptied
by remove()". A helper that froze the word and was delayed before its
CAS could write the stale bits back after another helper had finished
the copy and a remove had cleared the new word. The removed elements
came back: contains(i) was true after remove(i) returned true and no add,
and size() disagreed with iteration.

Let only the thread whose CAS froze the word copy it: it ORs the bits
into the new word and then marks the old word as copied. Other threads
that meet a frozen word wait until it is marked copied.

This is no longer lock-free: if the copying thread is descheduled
between freezing the word and marking it copied, threads that need that
word wait for it. The class Javadoc now says so.
```
