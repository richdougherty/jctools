# NonBlockingHashMapLong.clear(true) right after the table grows: every cleared key comes back

## Summary

`NonBlockingHashMapLong.clear(true)` ("non-atomic clear, preserving existing large arrays") called while a table copy is pending looks like it worked: `size()` is 0 and `get` returns `null`. But the next operation that helps the copy (an iterator, `keySetLong()`, `values()`, a later resize) brings back every cleared key with its old value. A copy is pending right after any put that doubles the table, so one thread is enough: put 2048 keys and call `clear(true)`. After the next iteration, which itself returns nothing, `size()` is 2048 again and `get` returns the old values.

## Versions

- jctools-core 4.0.7 (run).
- `master` at 8b7fb37 (run).

`clear()` without an argument is not affected: it installs a new table.

## Reproducer

Single-threaded and deterministic:

```java
NonBlockingHashMapLong<String> m = new NonBlockingHashMapLong<>();
for (long k = 1; k <= 2048; k++) m.put(k, "v" + k);
m.clear(true);
System.out.println(m.size());                  // 0
for (long k : m.keySetLong()) { }              // iterates nothing...
System.out.println(m.size() + " " + m.get(1L)); // ...but now: 2048 v1
```

The full program, `repro/ClearLargeProbe.java` on the `finding/0292` branch of richdougherty/jctools, also counts how often a copy is pending:

```
2000 puts (copy pending: false), clear(true): size 0, ...; afterwards size 0, get(1) null, get(2000) null
2048 puts (copy pending: true), clear(true): size 0, isEmpty true, get(1) null; then keySetLong() iterates 0; afterwards size 2048, get(1) v1, get(2048) v2048
4096 puts (copy pending: true), clear(true): size 0, isEmpty true, get(1) null; then keySetLong() iterates 0; afterwards size 4096, get(1) v1, get(4096) v4096
sequential puts 1..1000000: a copy is pending after 1013 of them (right after each doubling, 2048 4096-4098 8192-8198 ...)
```

## Cause

[`clear(boolean)`](https://github.com/JCTools/JCTools/blob/8b7fb37eb41d36dcc2f66155a4344fe1c045fa40/jctools-core/src/main/java/org/jctools/maps/NonBlockingHashMapLong.java#L420-L425) calls `_chm.clear()`, which empties the current table's arrays in place:

- The map grows by copying the old table into a new one (`_chm._newchm`) a few slots at a time. Later operations help the copy along. The new table is promoted to `_chm` only once every slot is copied.
- After a put that doubles the table, the copy is usually still pending, and the new table already holds copies of the old keys.
- `clear(true)` empties the old table but leaves `_newchm` as it is.
- The next operation that helps the copy copies the now-empty remaining slots and promotes the new table, with the old keys in it.

"Non-atomic" in the comment covers racing writers. A single-threaded caller should still get an empty map.

## Suggested fix

Finish the pending copy before clearing, as the snapshot iterator does before it iterates:

```java
CHM topchm;
while ((topchm = _chm)._newchm != null)
    topchm.help_copy_impl(true);
topchm.clear();
```

An alternative is to fall back to the atomic `clear()` when `_newchm != null`. With the fix, the 2048 and 4096 cases stay empty.

Branch with the fix and a test: [`fix/nbhml-clear-large-during-resize`](https://github.com/richdougherty/jctools/tree/fix/nbhml-clear-large-during-resize). I'm happy to open a PR.

I found this with a deterministic concurrency testing tool I'm building, and I used an AI assistant for the analysis and the write-up. I reproduced it on a real JVM with the stock jar.
