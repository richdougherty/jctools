/*
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.jctools.maps;

import static org.jctools.util.UnsafeAccess.UNSAFE;
import static org.jctools.util.UnsafeAccess.fieldOffset;

import java.io.IOException;
import java.io.Serializable;
import java.lang.reflect.Field;
import java.util.AbstractSet;
import java.util.Iterator;
import java.util.NoSuchElementException;
import org.jctools.util.RangeUtil;

/**
 * A multi-threaded bit-vector set, implemented as an array of primitive
 * {@code longs}.  All operations are non-blocking and multi-threaded safe.
 * {@link #contains(int)} calls are roughly the same speed as a {load, mask}
 * sequence.  {@link #add(int)} and {@link #remove(int)} calls are a tad more
 * expensive than a {load, mask, store} sequence because they must use a CAS.
 * The bit-vector is auto-sizing.
 *
 * <p><em>General note of caution:</em> The Set API allows the use of {@link Integer}
 * with silent autoboxing - which can be very expensive if many calls are
 * being made.  Since autoboxing is silent you may not be aware that this is
 * going on.  The built-in API takes lower-case {@code ints} and is much more
 * efficient.
 *
 * <p>Space: space is used in proportion to the largest element, as opposed to
 * the number of elements (as is the case with hash-table based Set
 * implementations).  Space is approximately (largest_element/8 + 64) bytes.
 *
 * The implementation is a simple bit-vector using CAS for update.
 *
 * @since 1.5
 * @author Cliff Click
 */
public class NonBlockingSetInt extends AbstractSet<Integer> implements Serializable
{
    private static final long serialVersionUID = 1234123412341234123L;

    // --- Bits to allow atomic update of the NBSI
    private static final long _nbsi_offset = fieldOffset(NonBlockingSetInt.class, "_nbsi");

    private final boolean CAS_nbsi(NBSI old, NBSI nnn)
    {
        return UNSAFE.compareAndSwapObject(this, _nbsi_offset, old, nnn);
    }

    // The actual Set of Joy, which changes during a resize event.  The
    // Only Field for this class, so I can atomically change the entire
    // set implementation with a single CAS.
    private transient NBSI _nbsi;

    /** Create a new empty bit-vector */
    public NonBlockingSetInt()
    {
        _nbsi = new NBSI(63, new ConcurrentAutoTable(), this); // The initial 1-word set
    }

    /**
     * Add {@code i} to the set.  Uppercase {@link Integer} version of add,
     * requires auto-unboxing.  When possible use the {@code int} version of
     * {@link #add(int)} for efficiency.
     * @throws IllegalArgumentException if i is negative.
     * @return <tt>true</tt> if i was added to the set.
     */
    public boolean add(final Integer i)
    {
        return add(i.intValue());
    }

    /**
     * Test if {@code o} is in the set.  This is the uppercase {@link Integer}
     * version of contains, requires a type-check and auto-unboxing.  When
     * possible use the {@code int} version of {@link #contains(int)} for
     * efficiency.
     * @return <tt>true</tt> if i was in the set.
     */
    public boolean contains(final Object o)
    {
        return o instanceof Integer && contains(((Integer) o).intValue());
    }

    /**
     * Remove {@code o} from the set.  This is the uppercase {@link Integer}
     * version of remove, requires a type-check and auto-unboxing.  When
     * possible use the {@code int} version of {@link #remove(int)} for
     * efficiency.
     * @return <tt>true</tt> if i was removed to the set.
     */
    public boolean remove(final Object o)
    {
        return o instanceof Integer && remove(((Integer) o).intValue());
    }

    /**
     * Add {@code i} to the set.  This is the lower-case '{@code int}' version
     * of {@link #add} - no autoboxing.  Negative values throw
     * IllegalArgumentException.
     * @throws IllegalArgumentException if i is negative.
     * @return <tt>true</tt> if i was added to the set.
     */
    public boolean add(final int i)
    {
        RangeUtil.checkPositiveOrZero(i, "i");
        return _nbsi.add(i);
    }

    /**
     * Test if {@code i} is in the set.  This is the lower-case '{@code int}'
     * version of {@link #contains} - no autoboxing.
     * @return <tt>true</tt> if i was int the set.
     */
    public boolean contains(final int i)
    {
        return i >= 0 && _nbsi.contains(i);
    }

    /**
     * Remove {@code i} from the set.  This is the fast lower-case '{@code int}'
     * version of {@link #remove} - no autoboxing.
     * @return <tt>true</tt> if i was added to the set.
     */
    public boolean remove(final int i)
    {
        return i >= 0 && _nbsi.remove(i);
    }

    /**
     * Current count of elements in the set.  Due to concurrent racing updates,
     * the size is only ever approximate.  Updates due to the calling thread are
     * immediately visible to calling thread.
     * @return count of elements.
     */
    public int size()
    {
        return _nbsi.size();
    }

    /** Approx largest element in set; at least as big (but max might be smaller).  */
    public int length()
    {
        return _nbsi._bits.length << 6;
    }

    /** Empty the bitvector. */
    public void clear()
    {
        NBSI cleared = new NBSI(63, new ConcurrentAutoTable(), this); // An empty initial NBSI
        while (!CAS_nbsi(_nbsi, cleared)) // Spin until clear works
            ;
    }

    /** Verbose printout of internal structure for debugging. */
    public void print()
    {
        _nbsi.print(0);
    }

    /**
     * Standard Java {@link Iterator}.  Not very efficient because it
     * auto-boxes the returned values.
     */
    public Iterator<Integer> iterator()
    {
        return new iter();
    }

    private class iter implements Iterator<Integer>
    {
        NBSI _nbsi2;
        int _idx = -1;
        int _prev = -1;

        iter()
        {
            _nbsi2 = _nbsi;
            advance();
        }

        public boolean hasNext()
        {
            return _idx != -2;
        }

        private void advance()
        {
            while (true)
            {
                _idx++;                 // Next index
                while ((_idx >> 6) >= _nbsi2._bits.length)
                { // Index out of range?
                    if (_nbsi2._new == null)
                    { // New table?
                        _idx = -2;          // No, so must be all done
                        return;             //
                    }
                    _nbsi2 = _nbsi2._new; // Carry on, in the new table
                }
                if (_nbsi2.contains(_idx)) return;
            }
        }

        public Integer next()
        {
            if (!hasNext()) throw new NoSuchElementException();
            _prev = _idx;
            advance();
            return _prev;
        }

        public void remove()
        {
            if (_prev == -1) throw new IllegalStateException();
            _nbsi2.remove(_prev);
            _prev = -1;
        }
    }

    // --- writeObject -------------------------------------------------------
    // Write a NBSI to a stream
    private void writeObject(java.io.ObjectOutputStream s) throws IOException
    {
        s.defaultWriteObject();     // Nothing to write
        final NBSI nbsi = _nbsi;    // The One Field is transient
        final int len = _nbsi._bits.length << 6;
        s.writeInt(len);            // Write max element
        for (int i = 0; i < len; i++)
            s.writeBoolean(_nbsi.contains(i));
    }

    // --- readObject --------------------------------------------------------
    // Read a NBSI from a stream
    private void readObject(java.io.ObjectInputStream s) throws IOException, ClassNotFoundException
    {
        s.defaultReadObject();      // Read nothing
        final int len = s.readInt(); // Read max element
        _nbsi = new NBSI(len, new ConcurrentAutoTable(), this);
        for (int i = 0; i < len; i++)  // Read all bits
            if (s.readBoolean())
                _nbsi.add(i);
    }

    // --- NBSI ----------------------------------------------------------------
    private static final class NBSI
    {
        // Back pointer to the parent wrapper; sorta like make the class non-static
        private transient final NonBlockingSetInt _non_blocking_set_int;

        // Used to count elements: a high-performance counter.
        private transient final ConcurrentAutoTable _size;

        // The Bits
        private final long _bits[];
        // --- Bits to allow Unsafe access to arrays
        private static final int _Lbase = UNSAFE.arrayBaseOffset(long[].class);
        private static final int _Lscale = UNSAFE.arrayIndexScale(long[].class);

        private static long rawIndex(final long[] ary, final int idx)
        {
            assert idx >= 0 && idx < ary.length;
            return _Lbase + (idx * (long) _Lscale);
        }

        private final boolean CAS(int idx, long old, long nnn)
        {
            return UNSAFE.compareAndSwapLong(_bits, rawIndex(_bits, idx), old, nnn);
        }

        // --- Resize
        // The New Table, only set once to non-null during a resize.  It is set,
        // by CAS, to a complete copy of this table, built after every word of
        // this table has been made immutable.  So the new table never needs words
        // copied into it once it is shared, and a thread that falls behind cannot
        // write old bits into it.
        private NBSI _new;
        private static final long _new_offset = fieldOffset(NBSI.class, "_new");

        private final boolean CAS_new(NBSI nnn)
        {
            return UNSAFE.compareAndSwapObject(this, _new_offset, null, nnn);
        }

        private NBSI getNewVolatile()
        {
            return (NBSI) UNSAFE.getObjectVolatile(this, _new_offset);
        }

        // Set to 1, once, by the first thread to start building the copy for
        // _new.  Other threads then wait for that copy, while it makes
        // progress, rather than build their own straight away.
        private volatile int _building;
        private static final long _building_offset = fieldOffset(NBSI.class, "_building");
        // Words of this table copied so far by the claiming builder, updated
        // every COPY_PROGRESS_STEP words.  Waiting threads watch it.
        private volatile int _copyProgress;
        private static final int COPY_PROGRESS_STEP = 1024;
        // How many times a waiting thread sees no progress before it builds its
        // own copy: a few milliseconds, yielding every 64 checks.
        private static final int COPY_PATIENCE = 1 << 20;

        private boolean claimBuild()
        {
            return _building == 0 && UNSAFE.compareAndSwapInt(this, _building_offset, 0, 1);
        }

        private static final long mask(int i)
        {
            return 1L << (i & 63);
        }

        // I need 1 free bit out of 64 to allow for resize.  I do this by stealing
        // the high order bit - but then I need to do something with adding element
        // number 63 (and friends).  I could use a mod63 function but it's more
        // efficient to handle the mod-64 case as an exception.
        //
        // Every 64th bit is put in it's own recursive bitvector.  If the low 6 bits
        // are all set, we shift them off and recursively operate on the _nbsi64 set.
        private final NBSI _nbsi64;

        private NBSI(int max_elem, ConcurrentAutoTable ctr, NonBlockingSetInt nonb)
        {
            super();
            _non_blocking_set_int = nonb;
            _size = ctr;
            // The main array of bits
            _bits = new long[(int) (((long) max_elem + 63) >>> 6)];
            // Every 64th bit is moved off to it's own subarray, so that the
            // sign-bit is free for other purposes
            _nbsi64 = ((max_elem + 1) >>> 6) == 0 ? null : new NBSI((max_elem + 1) >>> 6, null, null);
        }

        // A table twice the size of 'old', holding a copy of its bits.  Every
        // word of 'old', at every nesting level, must be immutable already.
        // The copy is made in the constructor, so any thread that sees the new
        // table also sees the copied bits.
        private NBSI(NBSI old, boolean reportProgress)
        {
            this((old._bits.length << 6) << 1, old._size, old._non_blocking_set_int);
            if (reportProgress)
                old._copyProgress = -1; // The new arrays are allocated
            NBSI src = old;
            NBSI dst = this;
            int copied = 0;
            while (src != null)
            {
                for (int w = 0; w < src._bits.length; w++)
                {
                    long bits = UNSAFE.getLongVolatile(src._bits, rawIndex(src._bits, w));
                    assert bits < 0;
                    dst._bits[w] = bits & ~mask(63);
                    if (reportProgress && (++copied % COPY_PROGRESS_STEP) == 0)
                        old._copyProgress = copied;
                }
                src = src._nbsi64;
                dst = dst._nbsi64;
            }
        }

        // Wait for the claiming builder's copy while it makes progress.  Returns
        // the copy, or null if the builder stopped making progress for a while
        // (it may be descheduled), so the caller builds its own instead.
        private NBSI awaitBuilder()
        {
            NBSI nnn;
            int seen = _copyProgress;
            int idle = 0;
            while ((nnn = getNewVolatile()) == null)
            {
                int progress = _copyProgress;
                if (progress != seen)
                {
                    seen = progress;
                    idle = 0;
                }
                else if (++idle >= COPY_PATIENCE)
                {
                    return null;
                }
                else if ((idle & 63) == 0)
                {
                    Thread.yield(); // Let the builder run if it is waiting for a CPU
                }
            }
            return nnn;
        }

        // Lower-case 'int' versions - no autoboxing, very fast.
        // 'i' is known positive.
        public boolean add(final int i)
        {
            // Check for out-of-range for the current size bit vector.
            // If so we need to grow the bit vector.
            if ((i >> 6) >= _bits.length)
                return resize().add(i); // Grow, then add to the new table

            // Handle every 64th bit via using a nested array
            NBSI nbsi = this;         // The bit array being added into
            int j = i;                // The bit index being added
            while ((j & 63) == 63)
            {   // Bit 64? (low 6 bits are all set)
                nbsi = nbsi._nbsi64;    // Recurse
                j = j >> 6;               // Strip off low 6 bits (all set)
            }

            final long mask = mask(j);
            long old;
            do
            {
                old = nbsi._bits[j >> 6]; // Read old bits
                if (old < 0)           // Not mutable?
                    // Not mutable: a resize is under way; finish it and retry in the new table
                    return resize().add(i);
                if ((old & mask) != 0) return false; // Bit is already set?
            }
            while (!nbsi.CAS(j >> 6, old, old | mask));
            _size.add(1);
            return true;
        }

        public boolean remove(final int i)
        {
            if ((i >> 6) >= _bits.length) // Out of bounds?  Not in this array!
                return _new != null && resize().remove(i);

            // Handle every 64th bit via using a nested array
            NBSI nbsi = this;         // The bit array being added into
            int j = i;                // The bit index being added
            while ((j & 63) == 63)
            {   // Bit 64? (low 6 bits are all set)
                nbsi = nbsi._nbsi64;    // Recurse
                j = j >> 6;               // Strip off low 6 bits (all set)
            }

            final long mask = mask(j);
            long old;
            do
            {
                old = nbsi._bits[j >> 6]; // Read old bits
                if (old < 0)           // Not mutable?
                    // Not mutable: a resize is under way; finish it and retry in the new table
                    return resize().remove(i);
                if ((old & mask) == 0) return false; // Bit is already clear?
            }
            while (!nbsi.CAS(j >> 6, old, old & ~mask));
            _size.add(-1);
            return true;
        }

        public boolean contains(final int i)
        {
            if ((i >> 6) >= _bits.length) // Out of bounds?  Not in this array!
                return _new != null && resize().contains(i);

            // Handle every 64th bit via using a nested array
            NBSI nbsi = this;         // The bit array being added into
            int j = i;                // The bit index being added
            while ((j & 63) == 63)
            {   // Bit 64? (low 6 bits are all set)
                nbsi = nbsi._nbsi64;    // Recurse
                j = j >> 6;               // Strip off low 6 bits (all set)
            }

            final long mask = mask(j);
            long old = nbsi._bits[j >> 6]; // Read old bits
            if (old < 0)             // Not mutable?
                // Not mutable: a resize is under way; finish it and retry in the new table
                return resize().contains(i);
            // Yes mutable: test & return bit
            return (old & mask) != 0;
        }

        public int size()
        {
            return (int) _size.get();
        }

        // Grow this table, or help another thread grow it, and return the larger
        // table.  Lock-free: no step waits for another thread.
        // (1) Make every word of this table immutable (set the sign bit), so no
        //     add or remove can change it any more.
        // (2) Unless another thread has done so already, build a complete copy
        //     in a new, larger table, and CAS it into _new.  Every copy is the
        //     same, so it does not matter whose CAS wins; the copies that lose
        //     are dropped.  To avoid building copies that will be dropped, the
        //     first thread claims the build and reports its progress, and the
        //     others wait for its copy while that progress advances.  If it
        //     stops advancing for a while (the builder is stalled), they build
        //     their own, so no thread waits on a stalled one for long.
        // (3) Promote the new table to the top level.
        // Each thread that meets the resize does (1) for the whole table, so a
        // resize costs work in proportion to the table size in each thread that
        // takes part; usually only one of them does (2).
        private NBSI resize()
        {
            NBSI nnn = getNewVolatile();
            if (nnn == null)
            {
                freeze();
                nnn = getNewVolatile();
                boolean builder = false;
                if (nnn == null)
                {
                    builder = claimBuild();
                    if (!builder)
                        nnn = awaitBuilder(); // Another thread is building the copy
                }
                if (nnn == null)
                {
                    CAS_new(new NBSI(this, builder));
                    nnn = getNewVolatile();
                }
            }
            // Promote, one step at a time, while the top-level table has a
            // complete new table.  A failed CAS means another thread promoted
            // (or cleared the set) first.
            NBSI top;
            while ((top = _non_blocking_set_int._nbsi)._new != null)
                _non_blocking_set_int.CAS_nbsi(top, top._new);
            return nnn;
        }

        // Make every word, at every nesting level, immutable: set the sign bit.
        private void freeze()
        {
            for (NBSI x = this; x != null; x = x._nbsi64)
            {
                for (int w = 0; w < x._bits.length; w++)
                {
                    long bits = x._bits[w];
                    while (bits >= 0 && !x.CAS(w, bits, bits | mask(63)))
                        bits = x._bits[w];
                }
            }
        }

        private void print(int d, String msg)
        {
            for (int i = 0; i < d; i++)
                System.out.print("  ");
            System.out.println(msg);
        }

        private void print(int d)
        {
            StringBuilder buf = new StringBuilder();
            buf.append("NBSI - _bits.len=");
            NBSI x = this;
            while (x != null)
            {
                buf.append(" " + x._bits.length);
                x = x._nbsi64;
            }
            print(d, buf.toString());

            x = this;
            while (x != null)
            {
                for (int i = 0; i < x._bits.length; i++)
                    System.out.print(Long.toHexString(x._bits[i]) + " ");
                x = x._nbsi64;
                System.out.println();
            }

            if (_new != null)
            {
                print(d, "__has_new - ");
                _new.print(d + 1);
            }
        }
    }
}
