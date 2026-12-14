package com.training.employee_management.service;

import com.training.employee_management.model.MongoSequence;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

@Service
public class MongoCounterService {

    private final MongoTemplate mongoTemplate;

    public MongoCounterService(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    public int nextId(String sequenceName) {
        Query query = Query.query(Criteria.where("_id").is(sequenceName));
        Update update = new Update().inc("value", 1);
        FindAndModifyOptions options = FindAndModifyOptions.options()
                .upsert(true)
                .returnNew(true);

        MongoSequence sequence = mongoTemplate.findAndModify(
                query, update, options, MongoSequence.class);
        if (sequence == null) {
            throw new IllegalStateException("Could not allocate the next MongoDB sequence value");
        }
        return Math.toIntExact(sequence.getValue());
    }
}
