import java.util.concurrent.CyclicBarrier;
import org.jctools.maps.NonBlockingSetInt;

/**
 * Plain JVM, unforced: NonBlockingSetInt removed elements come back after a resize (see NbsiResurrect for the
 * mechanism). No hooks, no subclassing: just the public API on stock jctools-core.
 *
 * Each round: a fresh set holding one element per 64-bit word (w*64+1, w < K). Then, released together:
 * "grow" adds K*64*2 (forcing a resize and helping copy), and R "removers" remove every element (split by word
 * parity, so each word is emptied by exactly one remover while helpers are still copying). After the round every
 * element whose remove() returned true must be absent; a present one is counted as resurrected.
 *
 *   java -cp jctools-core-4.0.7.jar:. NbsiResurrectStress <seconds> [K=64] [R=3]
 */
public class NbsiResurrectStress {
    public static void main(String[] args) throws Exception {
        long until = System.nanoTime() + Long.parseLong(args[0]) * 1_000_000_000L;
        int k = args.length > 1 ? Integer.parseInt(args[1]) : 64;
        int r = args.length > 2 ? Integer.parseInt(args[2]) : 3;
        long rounds = 0, badRounds = 0, resurrected = 0, sizeMismatch = 0;
        while (System.nanoTime() < until) {
            rounds++;
            NonBlockingSetInt set = new NonBlockingSetInt();
            for (int w = 0; w < k; w++) set.add(w * 64 + 1);
            int big = k * 64 * 2;
            boolean[] removed = new boolean[k];
            CyclicBarrier go = new CyclicBarrier(r + 1);
            Thread[] ts = new Thread[r + 1];
            ts[0] = new Thread(() -> { await(go); set.add(big); });
            for (int t = 0; t < r; t++) {
                int me = t;
                ts[t + 1] = new Thread(() -> {
                    await(go);
                    for (int w = me; w < k; w += r) removed[w] = set.remove(w * 64 + 1);
                });
            }
            for (Thread t : ts) t.start();
            for (Thread t : ts) t.join();
            int bad = 0;
            for (int w = 0; w < k; w++) if (removed[w] && set.contains(w * 64 + 1)) bad++;
            int iterated = 0;
            for (Integer i : set) iterated++;
            if (iterated != set.size()) sizeMismatch++;
            if (bad > 0) {
                badRounds++;
                resurrected += bad;
                if (badRounds <= 3) System.out.println("round " + rounds + ": " + bad + " removed elements present again; size()="
                        + set.size() + " iterated=" + iterated);
            }
        }
        System.out.println("rounds=" + rounds + " roundsWithResurrection=" + badRounds + " resurrectedElements=" + resurrected
                + " sizeMismatchRounds=" + sizeMismatch);
    }

    static void await(CyclicBarrier b) {
        try { b.await(); } catch (Exception e) { throw new RuntimeException(e); }
    }
}
