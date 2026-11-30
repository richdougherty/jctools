import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Plain JVM, unmodified jars: one producer offers 0..n-1 into a fresh SpscGrowable*ArrayQueue(chunk, max) per round,
 * one consumer polls; each round crosses into the max-size buffer once. Reports rounds where an element went
 * missing: "stalled" (poll() returns null for good while size() > 0) or "out of order" (the producer later wrote
 * into the hole and the consumer read a newer element in its place).
 *
 *   java -cp "libs/*:cls" SpscGrowStress <class> <rounds> [n=100] [chunk=8] [max=16]
 */
public class SpscGrowStress {
    public static void main(String[] a) throws Exception {
        String cls = a[0];
        int rounds = Integer.parseInt(a[1]);
        int n = a.length > 2 ? Integer.parseInt(a[2]) : 100;
        int chunk = a.length > 3 ? Integer.parseInt(a[3]) : 8, cap = a.length > 4 ? Integer.parseInt(a[4]) : 16;
        int stalled = 0, disordered = 0;
        for (int r = 0; r < rounds; r++) {
            @SuppressWarnings("unchecked")
            Queue<Integer> q = (Queue<Integer>) Class.forName(cls).getConstructor(int.class, int.class).newInstance(chunk, cap);
            AtomicBoolean stop = new AtomicBoolean();
            Thread p = new Thread(() -> { for (int i = 0; i < n && !stop.get(); ) { if (q.offer(i)) i++; else Thread.onSpinWait(); } });
            p.start();
            List<Integer> got = new ArrayList<>();
            boolean disorder = false, stall = false;
            long idleSince = 0;
            while (got.size() < n) {
                Integer v = q.poll();
                if (v == null) {
                    if (!p.isAlive()) {
                        if (idleSince == 0) idleSince = System.nanoTime();
                        else if (System.nanoTime() - idleSince > 200_000_000L) { stall = true; break; }
                    }
                    Thread.onSpinWait();
                    continue;
                }
                idleSince = 0;
                if (v != got.size()) disorder = true;
                got.add(v);
                if (disorder && got.size() > 60) break;
            }
            stop.set(true);
            p.join();
            if (disorder || stall) {
                if (disorder) disordered++; else stalled++;
                if (disordered + stalled <= 3) {
                    int k = 0;
                    while (k < got.size() && got.get(k) == k) k++;
                    System.out.println("round " + r + ": in order up to " + k + ", then " + got.subList(k, Math.min(got.size(), k + 16))
                        + (stall ? " - STALLED: poll() null while size() " + q.size() : " - OUT OF ORDER"));
                }
            }
        }
        System.out.println(cls + " (" + chunk + ", " + cap + "), " + rounds + " rounds of " + n + ": stalled " + stalled + ", out of order " + disordered);
    }
}
