package com.beentteum.home.service;

import com.beentteum.home.dto.HomeSummaryResponse;
import com.beentteum.home.repository.HomeSummaryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HomeSummaryService {

    private final HomeSummaryRepository repository;

    public HomeSummaryService(HomeSummaryRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public HomeSummaryResponse getSummary() {
        return repository.findSummary();
    }
}
