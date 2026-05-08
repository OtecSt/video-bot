package ru.mephi.videobot.bot;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BotAccessControlTest {

    @Test
    void empty_csv_means_open_mode() {
        BotAccessControl c = new BotAccessControl("");
        assertTrue(c.isOpen());
        assertTrue(c.isAllowed(123L));
        assertTrue(c.isAllowed(0L));
    }

    @Test
    void null_csv_means_open_mode() {
        BotAccessControl c = new BotAccessControl(null);
        assertTrue(c.isOpen());
    }

    @Test
    void allows_only_listed() {
        BotAccessControl c = new BotAccessControl("100,200,300");
        assertFalse(c.isOpen());
        assertTrue(c.isAllowed(100L));
        assertTrue(c.isAllowed(200L));
        assertFalse(c.isAllowed(999L));
    }

    @Test
    void trims_whitespace() {
        BotAccessControl c = new BotAccessControl(" 100 ,  200 ");
        assertTrue(c.isAllowed(100L));
        assertTrue(c.isAllowed(200L));
    }
}
