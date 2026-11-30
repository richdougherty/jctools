import java.util.concurrent.ConcurrentMap;
import org.jctools.maps.NonBlockingHashMap;
import org.jctools.maps.NonBlockingHashMapLong;

/**
 * NonBlockingHashMapLong.remove(long, Object) and replace(long, V, V) apply the change when the current value
 * equals() the expected one, but report success only when it is the same instance (==). Single-threaded, plain JVM.
 * NonBlockingHashMap (fixed in 2017, fe6d72a) is the control.
 *
 *   java -cp "libs/*:cls" NbhmLongEqualsProbe
 */
public class NbhmLongEqualsProbe {
    public static void main(String[] a) {
        for (long key : new long[]{5L, 0L}) {   // a table key and the special zero key
            NonBlockingHashMapLong<String> m = new NonBlockingHashMapLong<>();
            m.put(key, new String("v1"));
            boolean replaced = m.replace(key, new String("v1"), "v2");
            System.out.println("NBHMLong key " + key + ": replace(k, equal-but-not-same \"v1\", \"v2\") returned " + replaced + ", map now " + m.get(key));
            boolean removed = m.remove(key, new String("v2"));
            System.out.println("NBHMLong key " + key + ": remove(k, equal-but-not-same \"v2\") returned " + removed + ", containsKey now " + m.containsKey(key));
            ConcurrentMap<Long, Integer> c = new NonBlockingHashMapLong<>();
            c.put(key, 1000);
            boolean viaCm = c.replace(key, 1000, 1001);   // autoboxed Integers > 127 are distinct instances
            System.out.println("NBHMLong key " + key + " as ConcurrentMap<Long,Integer>: replace(k, 1000, 1001) returned " + viaCm + ", map now " + c.get(key));
        }
        NonBlockingHashMapLong<String> es = new NonBlockingHashMapLong<>();
        es.put(5L, new String("v"));
        System.out.println("NBHMLong entrySet().remove(Map.entry(5L, \"v\")) returned " + es.entrySet().remove(java.util.Map.entry(5L, "v")) + ", containsKey(5) now " + es.containsKey(5L));
        NonBlockingHashMap<Long, String> n = new NonBlockingHashMap<>();
        n.put(5L, new String("v1"));
        System.out.println("NBHM control: replace returned " + n.replace(5L, new String("v1"), "v2") + ", remove returned " + n.remove(5L, new String("v2")));
        // A typical counter loop: retry until replace reports success. With NBHMLong it increments more than once.
        ConcurrentMap<Long, Integer> counts = new NonBlockingHashMapLong<>();
        counts.put(7L, 1000);
        int attempts = 0;
        while (attempts < 5) {
            attempts++;
            Integer old = counts.get(7L);
            Integer expected = Integer.valueOf(old.intValue()); // e.g. a value re-read from elsewhere / deserialized
            if (counts.replace(7L, expected, old + 1)) break;
        }
        System.out.println("counter loop: one increment intended, value went 1000 -> " + counts.get(7L) + " in " + attempts + " attempts");
    }
}
