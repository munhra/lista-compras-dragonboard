package br.com.dragonboard.listacompras.service;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public final class PendingAssociationServiceTest {
    @Test public void defaultsPurchasedItemsScopeToAvailable() {
        assertEquals(PendingAssociationService.SCOPE_AVAILABLE,
                PendingAssociationService.normalizeScope(null));
        assertEquals(PendingAssociationService.SCOPE_AVAILABLE,
                PendingAssociationService.normalizeScope(""));
    }

    @Test public void acceptsAllPurchasedItemsScope() {
        assertEquals(PendingAssociationService.SCOPE_ALL,
                PendingAssociationService.normalizeScope("all"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsUnknownPurchasedItemsScope() {
        PendingAssociationService.normalizeScope("archived");
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsSearchWithLessThanTwoCharacters() {
        new PendingAssociationService(null, null).searchProducts("a", 10);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsUnassignedSearchWithLessThanTwoCharacters() {
        new PendingAssociationService(null, null).searchUnassignedProducts("a", 10);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsReceiptCandidateSearchWithLessThanTwoCharacters() {
        new PendingAssociationService(null, null).searchPendingCandidates("a", 10);
    }
}
