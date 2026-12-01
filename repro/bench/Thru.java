import org.jctools.maps.NonBlockingSetInt;
import java.util.*; import java.util.concurrent.*;
// Throughput: T threads add 0..N-1 (striped) to a new set; R rounds; prints the median of the last R/2 rounds, in ms.
public class Thru {
  public static void main(String[] a) throws Exception {
    int threads = Integer.parseInt(a[0]), n = Integer.parseInt(a[1]), reps = Integer.parseInt(a[2]);
    ExecutorService ex = Executors.newFixedThreadPool(threads); List<Double> ms = new ArrayList<>();
    for (int r = 0; r < reps; r++) {
      NonBlockingSetInt s = new NonBlockingSetInt(); CountDownLatch go = new CountDownLatch(1); Future<?>[] f = new Future[threads];
      for (int t = 0; t < threads; t++) { final int tt = t; f[t] = ex.submit(() -> { go.await(); for (int i = tt; i < n; i += threads) s.add(i); return null; }); }
      long t0 = System.nanoTime(); go.countDown(); for (Future<?> x : f) x.get(); double d = (System.nanoTime() - t0) / 1e6;
      if (s.size() != n) throw new AssertionError(); if (r >= reps / 2) ms.add(d);
    }
    ex.shutdown(); Collections.sort(ms); System.out.printf("%.1f%n", ms.get(ms.size() / 2));
  }
}
