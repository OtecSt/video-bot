package ru.mephi.videobot.bot;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BotMessagesTest {

    @Test
    void formatNumber_inserts_thin_spaces_for_thousands() {
        assertEquals("0", BotMessages.formatNumber(0));
        assertEquals("123", BotMessages.formatNumber(123));
        assertEquals("1 234", BotMessages.formatNumber(1234));
        assertEquals("12 345 678", BotMessages.formatNumber(12_345_678));
        assertEquals("1 000 000 000", BotMessages.formatNumber(1_000_000_000));
    }
}
