# SpscGrowableArrayQueue loses an element when the consumer reaches the max size buffer, then stalls or reorders

## Summary

`SpscGrowableArrayQueue` can lose an element in normal single-producer, single-consumer use with plain `offer` and `poll`. Afterwards the consumer either stalls for good (`poll()` returns `null` while `size()` is not 0) or gets later elements out of order. It happens at most once per queue, the first time the producer finds the consumer inside the max size buffer. On a real JVM it hit about 1 in 500 to 2,500 queues that grow to their maximum while in use. All generated forms are affected: `unpadded`, `atomic`, `atomic.unpadded`, and the `varhandle` and `varhandle.unpadded` queues in `jctools-core-jdk11`.

## Versions

- jctools-core and jctools-core-jdk11 4.0.7 (run).
- `master` at 8b7fb37 (run).

## Reproducer

One producer offers 0..99 into a fresh `SpscGrowableArrayQueue<>(8, 16)` and one consumer polls, for 30,000 queues. The full program is `repro/SpscGrowStress.java` on the `finding/0293` branch of richdougherty/jctools. Run it with `./run.sh` (4.0.7 from Maven Central) or `./run.sh <checkout>`. It takes about 90 seconds on 4 cores.

```
round 395: in order up to 23, then [39, 24, 25, 26, 27, 28, 29, 30, 31, 32, 33, 34, 35, 52, 53, 38] - OUT OF ORDER
round 4176: in order up to 23, then [39, 24, 25, 26, ...] - OUT OF ORDER
org.jctools.queues.SpscGrowableArrayQueue (8, 16), 30000 rounds of 100: stalled 1, out of order 22
```

Earlier runs on JDK 21, x86-64, 4.0.7: 12 of 30,000 queues (Unsafe), 12 of 15,000 (`atomic`), and 30 of 15,000 (`varhandle`, one of them a permanent stall). `SpscChunkedArrayQueue` has the same consumer code but a producer that checks slots, and showed 0 of 10,000.

## Cause

In `BaseSpscLinkedArrayQueue.poll()`, the consumer publishes its new index and only then nulls the slot it read ([lines 337-338](https://github.com/JCTools/JCTools/blob/8b7fb37eb41d36dcc2f66155a4344fe1c045fa40/jctools-core/src/main/java/org/jctools/queues/BaseSpscLinkedArrayQueue.java#L337-L338); `newBufferPoll` does the same at [418-419](https://github.com/JCTools/JCTools/blob/8b7fb37eb41d36dcc2f66155a4344fe1c045fa40/jctools-core/src/main/java/org/jctools/queues/BaseSpscLinkedArrayQueue.java#L418-L419)):

```java
soConsumerIndex(index + 1);// this ensures correctness on 32bit platforms
soRefElement(buffer, offset, null);
```

The other queues (`SpscArrayQueue`, the MPSC queues) null the slot first.

`SpscGrowableArrayQueue.offerColdPath` is the one producer that trusts the consumer index without looking at slots:

- After it allocates the max size buffer, the consumer is still in an older buffer for a while.
- In that phase, each time the producer reaches its limit it reads the consumer index `c` and sets `producerBufferLimit = c + maxCapacity` ([line 155](https://github.com/JCTools/JCTools/blob/8b7fb37eb41d36dcc2f66155a4344fe1c045fa40/jctools-core/src/main/java/org/jctools/queues/SpscGrowableArrayQueue.java#L155)).
- When it first finds the consumer inside the max size buffer, it settles. From then on the fast path writes every index below `c + maxCapacity` without checking slots.
- Index `c + maxCapacity - 1` maps to the slot of index `c - 1`: the element the consumer has just taken.

So if the producer reads `c` between the consumer's two stores:

1. The producer can write element `c + maxCapacity - 1` into that slot before the consumer nulls it.
2. The consumer's late null erases the new element.
3. When the consumer reaches that index it finds `null`. `poll()` returns `null` although `size()` is not 0. If the producer has stopped, the consumer is stuck.
4. If the producer goes on, it sees the hole as free space (it checks slots again once it has wrapped) and writes a later element into it. The consumer then receives that element in place of the lost one: `... 23, 39, 24, 25 ...`.

## Suggested fix

Null the slot before publishing the index in `poll()` and `newBufferPoll()`, as the other queues do. Then "index published" implies "slot free", which is what the producer's `consumerIndex + maxCapacity` limit assumes. With this change the reproducer shows 0 of 30,000.

An alternative confined to the producer is `producerBufferLimit = currConsumerIndex + maxCapacity - 1` when it settles, at the cost of one slot until the next cold path. I prefer the consumer-side change because it gives the SPSC linked queues the same order as the rest.

Branch with the fix and a test: [`fix/spsc-growable-lost-element`](https://github.com/richdougherty/jctools/tree/fix/spsc-growable-lost-element). I'm happy to open a PR.

I found this with a deterministic concurrency testing tool I'm building, and I used an AI assistant for the analysis and the write-up. I reproduced it on a real JVM with the stock jars.
