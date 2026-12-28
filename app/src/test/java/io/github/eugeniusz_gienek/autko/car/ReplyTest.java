package io.github.eugeniusz_gienek.autko.car;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

/** Answers as they really come, among others the ones from the ELM327's own manual. */
public class ReplyTest {
    @Test
    public void shortAnswerOnCan() {
        List<Reply> replies = Reply.parse("SEARCHING...\r7E8064100BE3FA813\r\r>", true);
        assertEquals(1, replies.size());
        assertEquals("7E8", replies.get(0).from);
        assertArrayEquals(new int[] {0x41, 0x00, 0xBE, 0x3F, 0xA8, 0x13}, replies.get(0).data);
    }

    @Test
    public void spacesDontMatter() {
        assertArrayEquals(new int[] {0x41, 0x0C, 0x1A, 0xF8}, Reply.parse("7E8 04 41 0C 1A F8 \r\r>", true).get(0).data);
    }

    @Test
    public void longAddresses() {
        List<Reply> replies = Reply.parse("18DAF110064100BE3FA813\r18DAF11806410080000001\r\r>", true);
        assertEquals("18DAF110", replies.get(0).from);
        assertEquals("18DAF118", replies.get(1).from);
        assertEquals(6, replies.get(1).data.length);
    }

    @Test
    public void severalComputersMixed() {
        List<Reply> replies = Reply.parse("7E81014490201314434\r7E91014490201414243\r7E82147503030523535\r7E92144454647484950\r7E82242313233343536\r7E92251525354555657\r>", true);
        assertEquals(2, replies.size());
        assertEquals(20, replies.get(0).data.length);
        assertEquals('6', replies.get(0).data[19]);
        assertEquals('W', replies.get(1).data[19]);
    }

    @Test
    public void aLostPieceMakesNoWrongAnswer() {
        assertTrue(Reply.parse("7E81014490201314434\r7E82242313233343536\r>", true).isEmpty());
    }

    @Test
    public void olderBus() {
        List<Reply> replies = Reply.parse("486B104100BE3EB811FA\r\r>", false);
        assertEquals("10", replies.get(0).from);
        assertArrayEquals(new int[] {0x41, 0x00, 0xBE, 0x3E, 0xB8, 0x11}, replies.get(0).data);
    }

    @Test
    public void messagesOfTheAdapterAreNoAnswer() {
        for (String text : new String[] {"NO DATA\r\r>", "UNABLE TO CONNECT\r\r>", "?\r\r>", "CAN ERROR\r\r>", "BUS INIT: ...ERROR\r>", ""}) {
            assertTrue(text, Reply.parse(text, true).isEmpty());
        }
    }
}
