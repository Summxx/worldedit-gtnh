package com.sk89q.worldedit.forge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import com.sk89q.worldedit.LocalSession;

public class PatternMenuTest {

    @Test
    public void theMenuAnswerIsWeightedBlocksByNumber() {
        assertTrue(PatternMenu.isAnswer("50%98:0"));
        assertTrue(PatternMenu.isAnswer("60%98:2,40%4,1%2000:15"));
        assertTrue("one block, as it is saved", PatternMenu.isAnswer("98:2"));

        assertFalse(PatternMenu.isAnswer(""));
        assertFalse(PatternMenu.isAnswer("stone"));
        assertFalse("a block of the world", PatternMenu.isAnswer("50%pos1"));
        assertFalse("another saved pattern", PatternMenu.isAnswer("50%#pattern"));
        assertFalse(PatternMenu.isAnswer("50%98:0,"));
        assertFalse(PatternMenu.isAnswer("50%98:0 50%4"));
    }

    @Test
    public void theQuestionMarkBecomesTheSavedPattern() {
        assertEquals("/cyl #pattern 5 3", PatternMenu.withSavedPattern("/cyl ? 5 3"));
        assertEquals("/replace stone #pattern", PatternMenu.withSavedPattern(" /replace stone ? "));
        assertEquals("/set what?", PatternMenu.withSavedPattern("/set what?"));
    }

    @Test
    public void aWaitingCommandOnlyRunsForItsOwnAnswer() {
        LocalSession session = new LocalSession();

        int first = session.askForPattern("/set #pattern");
        int second = session.askForPattern(null);
        assertNull("the menu was opened again since", session.takePatternCommand(first));
        assertNull("nothing waits for a menu that only saves", session.takePatternCommand(second));

        int third = session.askForPattern("/walls #pattern");
        assertEquals("/walls #pattern", session.takePatternCommand(third));
        assertNull("only once", session.takePatternCommand(third));
    }
}
