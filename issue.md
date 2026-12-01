<!-- Filed as JCTools/JCTools#442 (2026-12-01). -->

# MpscArrayQueue.offerIfBelowThreshold with a threshold above the capacity overwrites elements, then poll() spins for ever

## Summary

`MpscArrayQueue.offerIfBelowThreshold(e, threshold)` with a threshold above the queue's capacity keeps accepting elements when the queue is full. Each one overwrites an element the consumer has not taken yet. The consumer then gets the newer elements out of order, and `poll()` spins for ever on a slot that will never be filled. `size()` still reports the capacity. All generated forms are affected: `unpadded.MpscUnpaddedArrayQueue`, `atomic.MpscAtomicArrayQueue`, `atomic.unpadded.MpscAtomicUnpaddedArrayQueue`, and `MpscVarHandleArrayQueue` and `MpscVarHandleUnpaddedArrayQueue` in `jctools-core-jdk11`.

Nothing limits the threshold to the capacity, and the capacity is the requested one rounded up to a power of two, so a caller cannot easily know it. A caller that passes `Integer.MAX_VALUE` to mean "no limit" is affected too.

## Versions

- jctools-core and jctools-core-jdk11 4.0.7 (run).
- `master` at 8b7fb37 (run).

## Reproducer

Single-threaded and deterministic:

```java
MpscArrayQueue<Integer> q = new MpscArrayQueue<>(4);
for (int i = 1; i <= 7; i++) {
    System.out.println(q.offerIfBelowThreshold(i, 8));   // true 7 times; offer() would refuse 5, 6 and 7
}
// q.relaxedPoll() now returns 5, 6, 7, 4 (1, 2 and 3 are gone), then q.poll() spins for ever
```

The full program, `repro/ThresholdProbe.java` on the `finding/0291` branch of richdougherty/jctools, covers every form, with `MpscBlockingConsumerArrayQueue` as a control:

```
MpscArrayQueue capacity 4, offered 1..7 with threshold 8: offer results [true, true, true, true, true, true, true]; relaxedPoll got [5, 6, 7, 4]; then poll() still spinning after 1000 ms
...
control MpscBlockingConsumerArrayQueue capacity 4, offered 1..7 with threshold 8: offer results [true, true, true, true, false, false, false]; relaxedPoll got [1, 2, 3, 4]; then poll() returned null
MpscArrayQueue(4), 10 x offerIfBelowThreshold(e, MAX_VALUE): 10 accepted, size() 4, relaxedPoll got [8, 9, 6, 7]; then poll() still spinning after 1000 ms
```

## Cause

[`MpscArrayQueue.offerIfBelowThreshold`](https://github.com/JCTools/JCTools/blob/8b7fb37eb41d36dcc2f66155a4344fe1c045fa40/jctools-core/src/main/java/org/jctools/queues/MpscArrayQueue.java#L222-L267) compares the size with the threshold only:

- `offer()` refuses when the producer index is a full capacity ahead of the consumer index.
- This method only refuses when the size reaches the threshold. With `threshold > capacity` and a full queue, it claims the next index and writes into slot `pIndex & mask`, which still holds the element at `pIndex - capacity`.
- The consumer later reads the newer element in place of the lost one. When it reaches indices whose slots it has already emptied, `poll()` sees a producer index ahead and a `null` slot, and waits for an element that will never be written.

`MpscBlockingConsumerArrayQueue.offerIfBelowThreshold` (JCTools/JCTools#314) has an explicit check for this ("allows for threshold >= capacity"). The `MpscArrayQueue` method did not get one.

## Suggested fix

Use `Math.min(threshold, capacity)` as the limit. With a limit no larger than the capacity, the existing logic never claims an occupied slot: the size estimate is never below the real size, and the exact check runs whenever the estimate reaches the limit. With this change every form refuses the fifth element and drains 1, 2, 3, 4.

Branch with the fix and tests: [`fix/mpsc-offer-below-threshold-capacity`](https://github.com/richdougherty/jctools/tree/fix/mpsc-offer-below-threshold-capacity). I'm happy to open a PR.

Separately: `MpscBlockingConsumerArrayQueue.offerIfBelowThreshold` computes `threshold << 1`, which overflows for thresholds of 2^30 and above. So `Integer.MAX_VALUE` refuses every offer, even into an empty queue (0 of 6 accepted; 100 accepts 4 of 6). It refuses rather than corrupts. I have not written a fix for it.

I found this with a deterministic concurrency testing tool I'm building, and I used an AI assistant for the analysis and the write-up. I reproduced it on a real JVM with the stock jars.
