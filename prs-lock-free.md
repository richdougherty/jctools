# PR (alternative, lock-free): Install complete copies in NonBlockingSetInt resizes

Branch: [`fix/nbsi-resize-lock-free`](https://github.com/richdougherty/jctools/tree/fix/nbsi-resize-lock-free) in richdougherty/jctools, based on JCTools `master` at 8b7fb37, two commits. Target: `JCTools/JCTools` `master`.

This is the second of two alternative fixes for the same bug; [prs.md](prs.md) is the first (`fix/nbsi-stale-copy-resurrects`, copy each word once, not lock-free). Open both and let the maintainers choose; each PR says so.

## Title

Install complete copies in NonBlockingSetInt resizes (lock-free alternative)

## Description

During a resize, a helper that was delayed in `help_copy_impl` can write a word's old bits into the new bit vector after the copy finished and a `remove()` cleared them. The removed elements come back, and `size()` disagrees with iteration. See <issue link>.

This is an alternative to <other PR link>, which keeps the per-word copy but lets only the thread that froze a word copy it (others wait, so resizing is no longer lock-free). This PR stays lock-free. Please pick whichever you prefer.

**Why not an "uncopied" marker in the new words.** A word holds 63 element bits plus the sign bit, so every value is reachable: there is no value that can mean "not copied yet" without also being a value the word can hold later (for example, frozen during the next resize). A late helper's CAS from the marker could then succeed in a later resize.

**Change.**
- A resize first makes every word of the old table immutable (sets the sign bit), at every nesting level. Then it builds the larger table with all the bits already copied (in the `NBSI` constructor, so the copy is visible to any thread that sees the table) and CASes it into `_new`. Last, it promotes the top-level table while it has a complete `_new`.
- Every thread that meets the resize (an immutable word, or an add beyond the table) can do all of these steps. Every copy is the same, so it doesn't matter whose CAS wins. No thread waits for another, and nothing is ever written into a table that is already shared, so a late thread has nothing to overwrite.
- `help_copy`, `help_copy_impl`, `install_larger_new_bits`, `_copyIdx`, `_copyDone` and `_sum_bits_length` go away.
- Second commit: so that threads don't all build copies that get dropped, the first thread claims the build and reports its progress every 1024 words. The others wait while the progress advances. If it stops for about 2^20 checks (a few milliseconds, yielding every 64), they build their own copy, so a stalled builder (descheduled, or one that threw) holds nobody up for long.
- The same new test as the other PR: `nbsi_tester.testRemovedStaysRemovedDuringResize`.

**Trade-off.** The cost of a resize moves. Before, it was spread over later operations, 8 words per call. Now the thread that builds the copy does the whole table at once, and every thread that meets the resize makes one pass to freeze it. The other PR keeps the incremental copy but can make a thread wait, without limit, for one that was descheduled (or for good, if that thread died) while copying a word.

**Choosing between this PR and <other PR link>.** Timings (median of 12 JVM runs; JDK 21, 4 cores; adding 0..19,999,999 to a new set; details and raw results in CHECKS.md on `finding/0322`):

| threads | master | per-word fix | lock-free (1st commit) | lock-free (both commits) |
|---|---|---|---|---|
| 1 | 372 ms | 374 ms | 358 ms | 361 ms |
| 4 | 387 ms | 175 ms | 117 ms | 114 ms |
| 8 (twice the cores) | 173 ms | 215 ms | 127 ms | 132 ms (3 of 12 runs 246–274 ms) |
| `add`s over 1 ms, 4 threads | 15 | 7 | 51 | 45 |

The per-word fix keeps resizes incremental (fewer slow `add`s) but can block on a stalled copier; the lock-free one is faster with 4 or more threads and never blocks, with more `add`s over 1 ms. The lock-free PR's second commit removes dropped copies (2.5 to 1.00 per resize with 4 to 8 threads) but can wait for a descheduled builder when there are more threads than cores; it can be dropped if you prefer.

**Testing.**
- The new test fails on `master` (see the other PR) and passes with this change: `nbsi_tester` 8 of 8, on each commit.
- `NonBlockingSetIntLinearizabilityTest` (Lincheck): 2 of 2 pass, on each commit.
- `org.jctools.maps.**` on the first commit: 2,600 run, 0 failures, 10 skipped (the same as `master`).
- The standalone reproducer: 6 resurrections in 13,148 rounds on 4.0.7; 0 in 116,929 rounds on the first commit and 0 in 40,330 on the second.

Fixes #<issue>

## Commit messages (as on the branch)

```
Install complete copies in NonBlockingSetInt resizes

While the bit vector grows, any thread that helps the copy could copy a
word: it froze the old word, read its bits, and CASed them into the new
word if the new word was still 0. But 0 also means "copied, then emptied
by remove()". A helper that froze the word and was delayed before its
CAS could write the stale bits back after another helper had finished
the copy and a remove had cleared the new word. The removed elements
came back: contains(i) was true after remove(i) returned true and no add,
and size() disagreed with iteration.

A word holds 63 element bits and the sign bit, so no value of a word
can mean "not copied yet" without also meaning something else. Instead,
make every word of the old table immutable first, then build the larger
table with all the bits already copied, and CAS it into _new. Every
thread that meets the resize can do both steps, and every copy is the
same, so no thread waits for another and none can write into a table
that is already shared. Operations that meet an immutable word or an
index beyond the table finish the resize and retry in the new table.

The cost moves: a resize is no longer spread over later operations, 8
words at a time. Each thread that takes part freezes and may copy the
whole table, and copies that lose the CAS are garbage.
```

```
Let one thread build the NonBlockingSetInt resize copy while others wait

Every thread that met a resize built its own complete copy of the
table, and all but one were dropped. With 4 or 8 threads adding to a
growing set, 1.7 copies were built per resize on average.

The first thread to claim the build now reports its progress every 1024
words, and the others wait while that progress advances. If it stops
advancing for a while (about 2^20 checks, a few milliseconds, yielding
as they go), they build their own copy as before, so a stalled builder
cannot hold them up for long. In the same test this builds 1.00 to 1.01
copies per resize.
```
