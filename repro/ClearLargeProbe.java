import java.lang.reflect.Field;
import org.jctools.maps.NonBlockingHashMapLong;

/**
 * NonBlockingHashMapLong.clear(true) ("non-atomic clear, preserving existing large arrays") while a table copy
 * started by an earlier put is still pending: the copy's new table already holds keys from the table being
 * cleared, and the next operation that helps the copy (an iterator, a later resize, any put that reaches it)
 * promotes it: every cleared key comes back. Single-threaded, plain JVM.
 *
 *   java -cp "libs/*:cls" ClearLargeProbe
 */
public class ClearLargeProbe {
    public static void main(String[] a) throws Exception {
        for (int n : new int[]{2000, 2048, 4096}) {
            NonBlockingHashMapLong<String> m = new NonBlockingHashMapLong<>();
            for (long k = 1; k <= n; k++) m.put(k, "v" + k);
            boolean pending = copyPending(m);
            m.clear(true);
            String after = "size " + m.size() + ", isEmpty " + m.isEmpty() + ", get(1) " + m.get(1L);
            int it = 0;
            for (long k : m.keySetLong()) it++;
            System.out.println(n + " puts (copy pending: " + pending + "), clear(true): " + after
                + "; then keySetLong() iterates " + it + "; afterwards size " + m.size() + ", get(1) " + m.get(1L) + ", get(" + n + ") " + m.get((long) n));
        }
        // How often a copy is pending: after which of 1..1,000,000 sequential puts would clear(true) go wrong?
        NonBlockingHashMapLong<String> m = new NonBlockingHashMapLong<>();
        int pending = 0;
        for (long k = 1; k <= 1_000_000; k++) { m.put(k, "v"); if (copyPending(m)) pending++; }
        System.out.println("sequential puts 1..1000000: a copy is pending after " + pending + " of them (right after each doubling, 2048 4096-4098 8192-8198 ...)");
    }

    static boolean copyPending(NonBlockingHashMapLong<?> m) throws Exception {
        Field chmF = NonBlockingHashMapLong.class.getDeclaredField("_chm");
        chmF.setAccessible(true);
        Object chm = chmF.get(m);
        Field nf = chm.getClass().getDeclaredField("_newchm");
        nf.setAccessible(true);
        return nf.get(chm) != null;
    }
}
