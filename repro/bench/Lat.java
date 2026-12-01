import org.jctools.maps.NonBlockingSetInt;
import java.util.*; import java.util.concurrent.*;
// Per-add latency: as Thru, timing each add; prints max, and the count of adds over 100us and over 1ms, over the last R/2 rounds.
public class Lat {
  public static void main(String[] a) throws Exception {
    int threads = Integer.parseInt(a[0]), n = Integer.parseInt(a[1]), reps = Integer.parseInt(a[2]);
    ExecutorService ex = Executors.newFixedThreadPool(threads); long max = 0, over100us = 0, over1ms = 0;
    for (int r = 0; r < reps; r++) {
      NonBlockingSetInt s = new NonBlockingSetInt(); CountDownLatch go = new CountDownLatch(1); List<Future<long[]>> f = new ArrayList<>();
      for (int t = 0; t < threads; t++) { final int tt = t; f.add(ex.submit(() -> { go.await(); long m = 0, c1 = 0, c2 = 0;
        for (int i = tt; i < n; i += threads) { long t0 = System.nanoTime(); s.add(i); long d = System.nanoTime() - t0; if (d > m) m = d; if (d > 100_000) c1++; if (d > 1_000_000) c2++; }
        return new long[]{m, c1, c2}; })); }
      go.countDown();
      for (Future<long[]> x : f) { long[] v = x.get(); if (r >= reps / 2) { max = Math.max(max, v[0]); over100us += v[1]; over1ms += v[2]; } }
    }
    ex.shutdown(); System.out.printf("%.2f %d %d%n", max / 1e6, over100us, over1ms);
  }
}
