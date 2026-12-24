package us.hebi.mobile.platform.internal;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Splitting a long message into pieces for the log of the OS
 *
 * @author Florian Enner
 * @since 18 Oct 2026
 */
public class MobileLoggerTest {

    @Test
    public void aShortTextIsOnePiece() {
        byte[] chars = utf8("one\ntwo");
        assertEquals(chars.length, MobileLogger.findPieceEnd(chars, 0, 7));
        assertEquals(chars.length, MobileLogger.findPieceEnd(chars, 4, 3));
    }

    @Test
    public void aLongTextEndsAtItsLastLineBreak() {
        byte[] chars = utf8("one\ntwo\nthree");
        assertEquals(7, MobileLogger.findPieceEnd(chars, 0, 10));
        assertEquals(7, MobileLogger.findPieceEnd(chars, 0, 7));
        assertEquals(3, MobileLogger.findPieceEnd(chars, 0, 6));
    }

    @Test
    public void aLineLongerThanThePieceEndsBeforeACharacter() {
        byte[] chars = utf8("aaäöü");
        assertEquals(4, MobileLogger.findPieceEnd(chars, 0, 4));
        assertEquals(4, MobileLogger.findPieceEnd(chars, 0, 5));
        assertEquals(6, MobileLogger.findPieceEnd(chars, 2, 4));
    }

    private static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

}
