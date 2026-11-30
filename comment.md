# Comment for JCTools/JCTools#439

I ran into the same bug independently and can confirm this fixes it. A standalone reproducer against 4.0.7 (single-threaded; key 5 is stored in the table, key 0 separately):

```
NBHMLong key 5: replace(k, equal-but-not-same "v1", "v2") returned false, map now v2
NBHMLong key 5: remove(k, equal-but-not-same "v2") returned false, containsKey now false
NBHMLong key 0 as ConcurrentMap<Long,Integer>: replace(k, 1000, 1001) returned false, map now 1001
NBHMLong entrySet().remove(Map.entry(5L, "v")) returned false, containsKey(5) now false
counter loop: one increment intended, value went 1000 -> 1005 in 5 attempts
```

The last line is an optimistic update loop over `ConcurrentMap<Long, Integer>` whose expected value is equal to the stored one but not the same object (as when it was re-read from elsewhere or deserialized). The reproducer stops it after 5 attempts:

```java
for (int attempts = 0; attempts < 5; attempts++) {
    Integer old = counts.get(7L);
    Integer expected = Integer.valueOf(old.intValue());
    if (counts.replace(7L, expected, old + 1)) break;
}
```

Each `replace` applies the increment and then reports failure, so every retry increments again.

With this PR's change every line reports `true`, and the loop goes `1000 -> 1001 in 1 attempts`. The reproducer is `NbhmLongEqualsProbe.java` on the `finding/0290` branch of https://github.com/richdougherty/jctools, if it is useful.
