package com.ppquang06.uniclassapp.utils;

import org.junit.Test;

import static org.junit.Assert.*;

public class NotificationReadStateTest {
    @Test public void acknowledgementInvalidatesOlderFeedsAndLetsTheNextServerValueWin() {
        var writes = new NotificationReadState.Writes();
        long staleFeed = writes.revision();
        writes.choose("evt-1", false);
        assertEquals(Boolean.FALSE, writes.take("evt-1"));
        assertEquals(Boolean.FALSE, writes.overlay("evt-1"));
        writes.finish("evt-1", false, true);
        assertFalse(writes.accepts(staleFeed));
        assertTrue(writes.accepts(writes.revision()));
        assertNull(writes.overlay("evt-1"));
    }

    @Test public void anOlderAcknowledgementKeepsTheNewChoiceAndSerializesWrites() {
        var writes = new NotificationReadState.Writes();
        writes.choose("evt-1", false);
        assertEquals(Boolean.FALSE, writes.take("evt-1"));
        writes.choose("evt-1", true);
        assertNull(writes.take("evt-1"));
        assertFalse(writes.finish("evt-1", false, true));
        assertEquals(Boolean.TRUE, writes.take("evt-1"));
        assertEquals(Boolean.TRUE, writes.overlay("evt-1"));
        assertTrue(writes.finish("evt-1", true, false));
        assertNull(writes.overlay("evt-1"));
    }

    @Test public void aNewAuthenticatedSessionStartsWithNoPendingWrites() {
        var sessions = new NotificationReadState.Sessions();
        var first = new Object();
        var oldWrites = sessions.forSession(first);
        oldWrites.choose("evt-1", false);
        var newWrites = sessions.forSession(new Object());
        assertNotSame(oldWrites, newWrites);
        assertNull(newWrites.overlay("evt-1"));
        assertEquals(Boolean.FALSE, oldWrites.overlay("evt-1"));
    }
}
