import java.util.*;
import org.jctools.queues.MpscArrayQueue;
import org.jctools.queues.MpscBlockingConsumerArrayQueue;
import org.jctools.queues.atomic.MpscAtomicArrayQueue;
import org.jctools.queues.unpadded.MpscUnpaddedArrayQueue;
import org.jctools.queues.atomic.unpadded.MpscAtomicUnpaddedArrayQueue;

/**
 * MpscArrayQueue.offerIfBelowThreshold(e, threshold) with a threshold above the queue's capacity: once the queue is
 * full it keeps returning true, writing over elements the consumer has not taken (lost) and leaving the indices
 * further apart than the capacity. Single-threaded, plain JVM. MpscBlockingConsumerArrayQueue (which checks
 * producerLimit <= pIndex as well) is the control.
 *
 *   java -cp "libs/*:cls" ThresholdProbe
 */
public class ThresholdProbe {
    interface Offer { boolean offer(Integer e, int threshold); }
    static void run(String name, Queue<Integer> q, Offer o, int capacity) {
        List<Boolean> results = new ArrayList<>();
        for (int i = 1; i <= capacity + 3; i++) results.add(o.offer(i, capacity + 4));
        List<Integer> out = drain(q);
        System.out.println(name + " capacity " + capacity + ", offered 1.." + (capacity + 3) + " with threshold " + (capacity + 4)
            + ": offer results " + results + "; relaxedPoll got " + out + "; then poll() " + pollWithin(q, 1000));
    }
    public static void main(String[] a) {
        MpscArrayQueue<Integer> q1 = new MpscArrayQueue<>(4);
        run("MpscArrayQueue", q1, q1::offerIfBelowThreshold, q1.capacity());
        MpscAtomicArrayQueue<Integer> q2 = new MpscAtomicArrayQueue<>(4);
        run("MpscAtomicArrayQueue", q2, q2::offerIfBelowThreshold, q2.capacity());
        MpscUnpaddedArrayQueue<Integer> q3 = new MpscUnpaddedArrayQueue<>(4);
        run("MpscUnpaddedArrayQueue", q3, q3::offerIfBelowThreshold, q3.capacity());
        MpscAtomicUnpaddedArrayQueue<Integer> q4 = new MpscAtomicUnpaddedArrayQueue<>(4);
        run("MpscAtomicUnpaddedArrayQueue", q4, q4::offerIfBelowThreshold, q4.capacity());
        org.jctools.queues.varhandle.MpscVarHandleArrayQueue<Integer> q6 = new org.jctools.queues.varhandle.MpscVarHandleArrayQueue<>(4);
        run("varhandle.MpscVarHandleArrayQueue (jctools-core-jdk11)", q6, q6::offerIfBelowThreshold, q6.capacity());
        MpscBlockingConsumerArrayQueue<Integer> c = new MpscBlockingConsumerArrayQueue<>(4);
        run("control MpscBlockingConsumerArrayQueue", c, c::offerIfBelowThreshold, c.capacity());
        // capacity is rounded up to a power of two: new MpscArrayQueue(100) holds 128, so a threshold derived from
        // the requested size is safe; one derived from anything larger (or Integer.MAX_VALUE for "no threshold") is not.
        MpscArrayQueue<Integer> q5 = new MpscArrayQueue<>(4);
        int ok = 0;
        for (int i = 0; i < 10; i++) if (q5.offerIfBelowThreshold(i, Integer.MAX_VALUE)) ok++;
        for (int th : new int[]{100, 1 << 30, Integer.MAX_VALUE}) {
            MpscBlockingConsumerArrayQueue<Integer> b = new MpscBlockingConsumerArrayQueue<>(4);
            int n = 0; for (int i = 0; i < 6; i++) if (b.offerIfBelowThreshold(i, th)) n++;
            System.out.println("MpscBlockingConsumerArrayQueue(4), 6 x offerIfBelowThreshold(e, " + th + "): " + n + " accepted");
        }
        System.out.println("MpscArrayQueue(4), 10 x offerIfBelowThreshold(e, MAX_VALUE): " + ok + " accepted, size() " + q5.size() + ", relaxedPoll got " + drain(q5) + "; then poll() " + pollWithin(q5, 1000));
    }
    // Lower severity, same method on MpscBlockingConsumerArrayQueue: threshold << 1 overflows for thresholds >= 2^30,
    // so offerIfBelowThreshold(e, Integer.MAX_VALUE) ("no threshold") refuses everything, even on an empty queue.
    static List<Integer> drain(Queue<Integer> q) {
        List<Integer> l = new ArrayList<>(); Integer x;
        while ((x = ((org.jctools.queues.MessagePassingQueue<Integer>) q).relaxedPoll()) != null) l.add(x);
        return l;
    }
    /** poll() on a daemon thread: "returned X", or "still spinning" (the indices say non-empty, the slot is null). */
    static String pollWithin(Queue<Integer> q, long ms) {
        Object[] r = {"still spinning after " + ms + " ms"};
        Thread t = new Thread(() -> { Integer v = q.poll(); synchronized (r) { r[0] = "returned " + v; } });
        t.setDaemon(true); t.start();
        try { t.join(ms); } catch (InterruptedException e) { }
        synchronized (r) { return (String) r[0]; }
    }
}
