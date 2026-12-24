package org.jctools.queues.varhandle;

import org.jctools.queues.MessagePassingQueue;
import org.jctools.queues.QueueSanityTestMpscArrayExtended;
import org.jctools.queues.varhandle.unpadded.MpscVarHandleUnpaddedArrayQueue;
import org.junit.runners.Parameterized;

import java.util.ArrayList;
import java.util.Collection;
import java.util.function.IntFunction;

public class QueueSanityTestMpscVarHandleArrayExtended extends QueueSanityTestMpscArrayExtended
{
    public QueueSanityTestMpscVarHandleArrayExtended(IntFunction<MessagePassingQueue<Integer>> factory)
    {
        super(factory);
    }

    @Parameterized.Parameters
    public static Collection<IntFunction<MessagePassingQueue<Integer>>> parameters()
    {
        ArrayList<IntFunction<MessagePassingQueue<Integer>>> list = new ArrayList<>();
        list.add(MpscVarHandleArrayQueue::new);
        list.add(MpscVarHandleUnpaddedArrayQueue::new);
        return list;
    }
}
