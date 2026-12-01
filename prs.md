# PR: Free the slot before publishing the consumer index in SPSC linked queues

Branch: [`fix/spsc-growable-lost-element`](https://github.com/richdougherty/jctools/tree/fix/spsc-growable-lost-element) in richdougherty/jctools, based on JCTools `master` at 8b7fb37. Target: `JCTools/JCTools` `master`.

## Title

Free the slot before publishing the consumer index in SPSC linked queues

## Description

`SpscGrowableArrayQueue` can lose an element in normal `offer`/`poll` use. Afterwards the consumer stalls (`poll()` returns `null` while `size()` is not 0) or receives later elements out of order. See <issue link>.

**Cause.** `BaseSpscLinkedArrayQueue.poll()` and `newBufferPoll()` store the new consumer index before they null the slot they read. Once `SpscGrowableArrayQueue`'s producer settles in the max size buffer, it writes up to `consumerIndex + maxCapacity - 1` without checking slots, and that index maps to the slot the consumer has just read. A producer that reads the index between the consumer's two stores can write a new element there before the consumer nulls it.

**Change.**
- Null the slot before storing the consumer index, in `poll()` and `newBufferPoll()`. `SpscArrayQueue` and the MPSC queues already use this order.
- Regenerate the `unpadded`, `atomic`, `atomic.unpadded`, `varhandle` and `varhandle.unpadded` copies (`mvn install`).
- Add `QueueSanityTestSpscGrowableExtended.testNoElementLostWhenConsumerEntersMaxBuffer`. It runs many short-lived `(8, 16)` queues with a producer and a consumer (up to 2 s per class, 4 classes) and checks every element arrives in order.
- Add a jcstress test, `SpscGrowableArrayQueueMaxBufferTest` (second commit), for the Unsafe and `atomic` forms. It sets up a full queue with the consumer 8 behind, then one actor polls once while the other offers 9, so the producer settles in the max size buffer during the consumer's `poll()`.

**Testing.**
- The new test fails on `master` in 10 of 10 runs (for example `SpscGrowableArrayQueue round 258 expected:<21> but was:<37>`), and passes in 20 of 20 runs with the fix.
- The jcstress test fails in all 14 `-m quick` configurations on `master` (an element lost, for both forms) and passes in all 34 default-mode configurations with the fix.
- A standalone stress program (30,000 queues of 100 elements) shows 23 broken queues on 4.0.7 and 0 with the fix.
- `mvn test -pl jctools-build,jctools-core,jctools-core-jdk11`: see CHECKS.md on `finding/0293`.

Fixes #<issue>

## Commit messages (as on the branch)

```
Free the slot before publishing the consumer index in SPSC linked queues

BaseSpscLinkedArrayQueue.poll() and newBufferPoll() published the new
consumer index and only then nulled the slot they had read.
SpscArrayQueue and the MPSC queues free the slot first.

SpscGrowableArrayQueue depends on that order. Once its producer settles
in the max size buffer, it sets its limit to consumerIndex + maxCapacity
and writes up to there without checking slots. The last of those
indices maps to the slot the consumer has just taken. If the producer
read the index between the consumer's two stores, it could write a new
element into that slot before the consumer nulled it, and the late null
erased the element. The consumer then found null at that index: poll()
returned null for good while size() was not 0, or, if the producer went
on and refilled the hole, later elements came out of order. On a real
JVM this happened in about 1 in 500 to 2,500 queues that grow to their
maximum while in use.

Null the slot before storing the consumer index, in both places. The
generated atomic, unpadded and varhandle queues are regenerated.
```

```
Add a jcstress test for SpscGrowableArrayQueue entering its max buffer

The queue starts full at its maximum size with the consumer eight
elements behind. One actor polls once while the other offers nine
elements, so the producer settles in the max size buffer while the
consumer is taking an element. Afterwards every accepted element must
drain in order. Covers the Unsafe and atomic forms.

Without the previous commit every configuration fails (an element is
lost); with it all pass.
```
