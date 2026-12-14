package io.jahiduls.store.app;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppTest {

    @Test
    void simpleEntityGetIdMatchesToString() {
        SimpleEntity entity = new SimpleEntity();

        assertNotNull(entity.getId());
        assertFalse(entity.getId().isBlank());
        assertEquals(entity.toString(), entity.getId());
    }

    @Test
    void mainExecutesEndToEndWithInMemoryBinding() {
        PrintStream originalOut = System.out;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try {
            System.setOut(new PrintStream(buffer));
            App.main(new String[0]);
        } finally {
            System.setOut(originalOut);
        }

        String output = buffer.toString();
        assertTrue(output.contains("INFO: found binding io.jahiduls.store.inmemory.InMemoryStoreProvider"));
        assertTrue(output.contains("inmemory: persisting entity to store"));
        assertTrue(output.contains("inmemory: retrieving entity from store"));
        assertTrue(output.contains("inmemory: deleting entity from store"));
    }
}
