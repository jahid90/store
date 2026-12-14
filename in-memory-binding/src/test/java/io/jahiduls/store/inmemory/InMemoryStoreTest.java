package io.jahiduls.store.inmemory;

import io.jahiduls.store.api.Entity;
import io.jahiduls.store.api.Store;
import io.jahiduls.store.api.StoreFactory;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InMemoryStoreTest {

    @Test
    void providerReturnsInMemoryStoreInstance() {
        InMemoryStoreProvider provider = new InMemoryStoreProvider();
        Store<Entity> store = provider.get();

        assertInstanceOf(InMemoryStore.class, store);
    }

    @Test
    void storeFactoryResolvesInMemoryBinding() {
        Store<Entity> store = StoreFactory.createStore();

        assertInstanceOf(InMemoryStore.class, store);
    }

    @Test
    void putGetAndDeleteEmitExpectedLogAndReturnEmptyOptional() {
        Store<Entity> store = new InMemoryStoreProvider().get();
        Entity entity = () -> "mem-1";

        PrintStream originalOut = System.out;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try {
            System.setOut(new PrintStream(buffer));
            store.put(entity);
            Optional<Entity> fetched = store.get(entity);
            store.delete(entity);
            assertTrue(fetched.isEmpty());
        } finally {
            System.setOut(originalOut);
        }

        String output = buffer.toString();
        assertTrue(output.contains("inmemory: persisting entity to store"));
        assertTrue(output.contains("inmemory: retrieving entity from store"));
        assertTrue(output.contains("inmemory: deleting entity from store"));
    }
}
