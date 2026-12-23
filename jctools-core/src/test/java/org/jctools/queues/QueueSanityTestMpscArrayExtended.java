package org.jctools.queues;

import org.jctools.queues.atomic.MpscAtomicArrayQueue;
import org.jctools.queues.atomic.unpadded.MpscAtomicUnpaddedArrayQueue;
import org.jctools.queues.unpadded.MpscUnpaddedArrayQueue;
import org.jctools.util.TestUtil.Val;
import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;

import java.util.ArrayList;
import java.util.Collection;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.IntFunction;

import static org.junit.Assert.assertEquals;

@RunWith(Parameterized.class)
public class QueueSanityTestMpscArrayExtended
{
    final IntFunction<MessagePassingQueue<Integer>> factory;

    public QueueSanityTestMpscArrayExtended(IntFunction<MessagePassingQueue<Integer>> factory)
    {
        this.factory = factory;
    }

    @Parameterized.Parameters
    public static Collection<IntFunction<MessagePassingQueue<Integer>>> parameters()
    {
        ArrayList<IntFunction<MessagePassingQueue<Integer>>> list = new ArrayList<>();
        list.add(MpscArrayQueue::new);
        list.add(MpscUnpaddedArrayQueue::new);
        list.add(MpscAtomicArrayQueue::new);
        list.add(MpscAtomicUnpaddedArrayQueue::new);
        return list;
    }

    @Test
    public void testOfferWithThreshold()
    {
        OfferIfBelowThreshold<Integer> queue = (OfferIfBelowThreshold<Integer>) factory.apply(16);
        int i;
        for (i = 0; i < 8; ++i)
        {
            //Offers succeed because current size is below the HWM.
            Assert.assertTrue(queue.offerIfBelowThreshold(i, 8));
        }
        //Not anymore, our offer got rejected.
        Assert.assertFalse(queue.offerIfBelowThreshold(i, 8));
        Assert.assertFalse(queue.offerIfBelowThreshold(i, 7));
        Assert.assertFalse(queue.offerIfBelowThreshold(i, 1));
        Assert.assertFalse(queue.offerIfBelowThreshold(i, 0));

        //Also, the threshold is dynamic and different levels can be set for
        //different task priorities.
        Assert.assertTrue(queue.offerIfBelowThreshold(i, 9));
        Assert.assertTrue(queue.offerIfBelowThreshold(i, 16));
    }

    @Test
    public void testOfferWithThresholdEqualToCapacity()
    {
        MessagePassingQueue<Integer> queue = factory.apply(4);
        OfferIfBelowThreshold<Integer> q = (OfferIfBelowThreshold<Integer>) queue;
        for (int i = 0; i < 4; ++i)
        {
            Assert.assertTrue(q.offerIfBelowThreshold(i, 4));
        }
        Assert.assertFalse(q.offerIfBelowThreshold(4, 4));
        assertDrains0To3(queue);
    }

    @Test
    public void testOfferWithThresholdAboveCapacityThrows()
    {
        MessagePassingQueue<Integer> queue = factory.apply(4);
        assertThresholdRejected(queue, 5);
        assertThresholdRejected(queue, Integer.MAX_VALUE);
        Assert.assertTrue(queue.isEmpty());

        for (int i = 0; i < 4; ++i)
        {
            Assert.assertTrue(queue.offer(i));
        }
        assertThresholdRejected(queue, 5);
        assertThresholdRejected(queue, Integer.MAX_VALUE);
        assertDrains0To3(queue);
    }

    private static void assertThresholdRejected(MessagePassingQueue<Integer> queue, int threshold)
    {
        try
        {
            ((OfferIfBelowThreshold<Integer>) queue).offerIfBelowThreshold(42, threshold);
        }
        catch (IllegalArgumentException expected)
        {
            return;
        }
        Assert.fail("Expected IllegalArgumentException for threshold " + threshold);
    }

    private static void assertDrains0To3(MessagePassingQueue<Integer> queue)
    {
        assertEquals(4, queue.size());
        for (int i = 0; i < 4; ++i)
        {
            assertEquals(Integer.valueOf(i), queue.poll());
        }
        Assert.assertNull(queue.poll());
    }

    @Test
    public void testOfferPollSemantics() throws Exception
    {
        final AtomicBoolean stop = new AtomicBoolean();
        final AtomicBoolean consumerLock = new AtomicBoolean(true);
        final MessagePassingQueue<Integer> q = factory.apply(2);
        // fill up the queue
        while (q.offer(1))
        {
            ;
        }
        // queue has 2 empty slots
        q.poll();
        q.poll();

        final Val fail = new Val();
        final Runnable runnable = new Runnable()
        {
            @Override
            public void run()
            {
                while (!stop.get())
                {
                    if (!q.offer(1))
                    {
                        fail.value++;
                    }

                    while (!consumerLock.compareAndSet(true, false))
                    {
                        ;
                    }
                    if (q.poll() == null)
                    {
                        fail.value++;
                    }
                    consumerLock.lazySet(true);
                }
            }
        };
        Thread t1 = new Thread(runnable);
        Thread t2 = new Thread(runnable);

        t1.start();
        t2.start();
        Thread.sleep(1000);
        stop.set(true);
        t1.join();
        t2.join();
        assertEquals("Unexpected offer/poll observed", 0, fail.value);
    }
}
