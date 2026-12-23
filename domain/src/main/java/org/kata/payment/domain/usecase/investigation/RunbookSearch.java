package org.kata.payment.domain.usecase.investigation;

import java.util.List;

public interface RunbookSearch {
    List<RunbookPassage> search(String query);
}