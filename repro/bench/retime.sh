#!/usr/bin/env bash
# Interleaved: for each JVM run, each thread count, each variant in rotating order.
# Run from a directory holding v-<variant>/ (each a compiled NonBlockingSetInt.class of that version), cls/ (Thru, Lat) and B=<jctools-core/target/classes>.
B=${B:?set B to jctools-core/target/classes}
J="java -Xms3g -Xmx3g -XX:+AlwaysPreTouch"
V=(master blocking lf1 lf2)
for run in $(seq 1 12); do
  for t in 1 2 4 8; do
    for k in 0 1 2 3; do v=${V[$(( (k + run) % 4 ))]}
      echo "thru $v $t $($J -cp v-$v:$B:cls Thru $t 20000000 10 2>/dev/null)"
    done
  done
done > thru.txt
for run in $(seq 1 6); do
  for t in 1 4 8; do
    for k in 0 1 2 3; do v=${V[$(( (k + run) % 4 ))]}
      echo "lat $v $t $($J -cp v-$v:$B:cls Lat $t 20000000 10 2>/dev/null)"
    done
  done
done > lat.txt
echo done
