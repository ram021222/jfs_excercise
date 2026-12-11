package com.example.approvalflow.service;

import org.springframework.stereotype.Service;

import java.time.Year;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class RequestNumberService {
    private final AtomicInteger sequence;

    public RequestNumberService() {
        this.sequence = new AtomicInteger(0);
    }

    public synchronized String next() {
        int number = sequence.incrementAndGet();
        return "REQ-" + Year.now().getValue() + "-" + String.format("%06d", number);
    }
}
