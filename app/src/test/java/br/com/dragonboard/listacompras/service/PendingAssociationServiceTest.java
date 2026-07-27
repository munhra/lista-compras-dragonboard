package br.com.dragonboard.listacompras.service;

import org.junit.Test;

public final class PendingAssociationServiceTest {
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
