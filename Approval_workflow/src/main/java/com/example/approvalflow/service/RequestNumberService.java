package com.example.approvalflow.service;

import com.example.approvalflow.repository.RequestRepository;
import org.springframework.stereotype.Service;

import java.time.Year;
import java.time.ZoneOffset;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class RequestNumberService {

    private final RequestRepository requestRepository;
    private final ConcurrentHashMap<Integer, AtomicLong> yearCounters = new ConcurrentHashMap<>();

    public RequestNumberService(RequestRepository requestRepository) {
        this.requestRepository = requestRepository;
    }

    /**
     * Generates a concurrency-safe unique request number formatted as REQ-YYYY-NNNNNN
     * without requiring a separate counters collection.
     */
    public String next() {
        int year = Year.now(ZoneOffset.UTC).getValue();
        String prefix = "REQ-" + year + "-";
        AtomicLong counter = yearCounters.computeIfAbsent(year, y -> new AtomicLong(resolveInitialSequence(prefix)));

        while (true) {
            long seq = counter.incrementAndGet();
            String candidate = String.format("%s%06d", prefix, seq);
            if (!requestRepository.existsByRequestNo(candidate)) {
                return candidate;
            }
        }
    }

    private long resolveInitialSequence(String prefix) {
        return requestRepository.findTopByRequestNoStartingWithOrderByRequestNoDesc(prefix)
                .map(req -> parseSuffix(req.getRequestNo(), prefix))
                .orElse(0L);
    }

    private long parseSuffix(String requestNo, String prefix) {
        if (requestNo == null || !requestNo.startsWith(prefix)) {
            return 0L;
        }
        try {
            return Long.parseLong(requestNo.substring(prefix.length()));
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }
}
