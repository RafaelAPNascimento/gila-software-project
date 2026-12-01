package com.gilasoftware.commerce.application.service;

import com.gilasoftware.commerce.domain.repository.InventoryRepository;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class InventoryServiceTest {

    private final InventoryRepository repository = mock(InventoryRepository.class);
    private final InventoryService inventory = new InventoryService(repository);

    @Test
    void rejectsInvalidQuantitiesBeforeTouchingTheRepository() {
        assertThatIllegalArgumentException().isThrownBy(() -> inventory.initializeStock(1, -1));
        assertThatIllegalArgumentException().isThrownBy(() -> inventory.increaseStock(1, -1));
        assertThatIllegalArgumentException().isThrownBy(() -> inventory.reserveStock(1, 0));
        assertThatIllegalArgumentException().isThrownBy(() -> inventory.reserveStock(1, -1));
        verifyNoInteractions(repository);
    }

    @Test
    void insufficientStockReturnsFalseWhenTheInventoryRecordExists() {
        when(repository.reserveStock(1, 2)).thenReturn(0);
        when(repository.availableStock(Set.of(1L))).thenReturn(Map.of(1L, 1));

        assertThat(inventory.reserveStock(1, 2)).isFalse();
    }

    @Test
    void missingInventoryIsAnIntegrityFailure() {
        when(repository.reserveStock(1, 2)).thenReturn(0);
        when(repository.availableStock(Set.of(1L))).thenReturn(Map.of());

        assertThatIllegalStateException().isThrownBy(() -> inventory.reserveStock(1, 2))
                .withMessage("A product is missing inventory");
    }
}
