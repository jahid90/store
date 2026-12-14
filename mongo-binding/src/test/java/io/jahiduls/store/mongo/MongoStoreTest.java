package io.jahiduls.store.mongo;

import io.jahiduls.store.api.Entity;
import io.jahiduls.store.api.Store;
import io.jahiduls.store.api.StoreFactory;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MongoStoreTest {

    @Test
    void providerReturnsMongoStoreInstance() {
        MongoStoreProvider provider = new MongoStoreProvider();
        Store<Entity> store = provider.get();

        assertInstanceOf(MongoStore.class, store);
    }

    @Test
    void storeFactoryResolvesMongoBinding() {
        Store<Entity> store = StoreFactory.createStore();

        assertInstanceOf(MongoStore.class, store);
    }

    @Test
    void putGetAndDeleteEmitExpectedLogAndReturnEmptyOptional() {
        Store<Entity> store = new MongoStoreProvider().get();
        Entity entity = () -> "mongo-1";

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
        assertTrue(output.contains("mongo: persisting into store"));
        assertTrue(output.contains("mongo: retrieving from store"));
        assertTrue(output.contains("mongo: deleting from store"));
    }
}
