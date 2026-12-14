package io.jahiduls.store.api;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class StoreFactoryTest {

    @Test
    void createStoreThrowsWhenNoBindingsOnClasspath() {
        RuntimeException exception = assertThrows(
                RuntimeException.class,
                StoreFactory::createStore
        );

        assertEquals("No bindings found on classpath.", exception.getMessage());
    }

    @Test
    void entityContractExposesNonNullIdentifier() {
        Entity entity = () -> "entity-123";

        assertNotNull(entity.getId());
        assertEquals("entity-123", entity.getId());
    }

    @Test
    void entityContractAllowsDynamicIdentifiers() {
        Entity first = () -> "id-1";
        Entity second = () -> "id-2";

        assertEquals("id-1", first.getId());
        assertEquals("id-2", second.getId());
    }
}
