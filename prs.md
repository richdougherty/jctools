# PR: Limit offerIfBelowThreshold to the capacity in MpscArrayQueue

Branch: [`fix/mpsc-offer-below-threshold-capacity`](https://github.com/richdougherty/jctools/tree/fix/mpsc-offer-below-threshold-capacity) in richdougherty/jctools, based on JCTools `master` at 8b7fb37. Target: `JCTools/JCTools` `master`. Opened as JCTools/JCTools#440 (2026-11-30).

## Title

Limit offerIfBelowThreshold to the capacity in MpscArrayQueue

## Description

`MpscArrayQueue.offerIfBelowThreshold(e, threshold)` with a threshold above the capacity accepts elements into a full queue. Each one overwrites an element the consumer has not taken yet, and `poll()` later spins for ever. See #442.

**Change.**
- Use `Math.min(threshold, capacity)` as the limit in `MpscArrayQueue.offerIfBelowThreshold`. With a limit no larger than the capacity, the existing size checks never let the producer claim an occupied slot.
- Regenerate the `unpadded`, `atomic`, `atomic.unpadded`, `varhandle` and `varhandle.unpadded` copies (`mvn install`).
- Add `testOfferWithThresholdAboveCapacity` to `QueueSanityTestMpscArrayExtended` and `MpscAtomicArrayQueueOfferWithThresholdTest`, and a new `MpscVarHandleArrayQueueOfferWithThresholdTest` (padded and unpadded). Each fills a capacity 4 queue, checks that thresholds 8 and `Integer.MAX_VALUE` refuse a fifth element, and drains 0..3 in order.

**Testing.**
- Without the change in `src/main`, the four new test methods fail. With it they pass. The unpadded Unsafe and atomic forms are covered by the reproducer, not by a test.
- The standalone reproducer drains `[5, 6, 7, 4]` and then spins on 4.0.7. With the fix, all five forms refuse the fifth element and drain `[1, 2, 3, 4]`.
- `mvn test -pl jctools-build,jctools-core,jctools-core-jdk11`: see CHECKS.md on `finding/0291`.

Fixes #442.

## Commit message (as on the branch)

```
Limit offerIfBelowThreshold to the capacity in MpscArrayQueue

offerIfBelowThreshold only compared the queue size with the threshold.
offer() also refuses when the producer index is a full capacity ahead of
the consumer, but this method never did. With a threshold above the
capacity and a full queue, it claimed the next index and wrote into a
slot whose element the consumer had not taken yet. That element was lost,
the consumer read later elements out of order, and poll() then spun for
ever on a slot that would never be filled. The capacity is the requested
one rounded up to a power of two, so callers cannot easily keep the
threshold below it.

Use the smaller of the threshold and the capacity as the limit. The
generated atomic, unpadded and varhandle queues are regenerated.
```
