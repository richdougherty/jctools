# PR: Finish a pending table copy in NonBlockingHashMapLong.clear(boolean)

Branch: [`fix/nbhml-clear-large-during-resize`](https://github.com/richdougherty/jctools/tree/fix/nbhml-clear-large-during-resize) in richdougherty/jctools, based on JCTools `master` at 8b7fb37. Target: `JCTools/JCTools` `master`.

## Title

Finish a pending table copy in NonBlockingHashMapLong.clear(boolean)

## Description

`clear(true)` called while a table copy is pending clears the old table in place. The next operation that helps the copy promotes the new table, and every cleared key comes back. A copy is pending right after any put that doubles the table, so a single thread hits this. See <issue link>.

**Change.**
- In `clear(boolean)`, help any pending copy to completion first (as the snapshot iterator does), then clear the table that is current afterwards.
- Add `NBHML_Tester2.testClearLargeDuringResize`: put 2048 (then 4096) keys, `clear(true)`, iterate `keySetLong()`, and check that nothing is iterated and that `size()` and `get` still show an empty map.

**Testing.**
- Without the change in `src/main`, the new test fails. With it, it passes.
- The standalone reproducer shows 2048 and 4096 keys back on 4.0.7 and `master`, and 0 with the fix.
- `mvn test -pl jctools-build,jctools-core,jctools-core-jdk11`: see CHECKS.md on `finding/0292`.

Fixes #<issue>

## Commit message (as on the branch)

```
Finish a pending table copy in NonBlockingHashMapLong.clear(boolean)

clear(true) empties the current table's arrays in place. When a put has
just doubled the table, the copy to the new table is usually still
pending, and the new table already holds copies of the old keys. The
next operation that helps the copy (an iterator, keySetLong(), values(),
a later resize) promotes the new table, and every cleared key comes back
with its old value. No concurrency is needed: one thread puts 2048 keys
and calls clear(true); size() is 0, but after an iteration size() is
2048 again and get(1) returns the old value.

Help the copy to completion first, as the snapshot iterator does, then
clear the table that is current afterwards.
```
