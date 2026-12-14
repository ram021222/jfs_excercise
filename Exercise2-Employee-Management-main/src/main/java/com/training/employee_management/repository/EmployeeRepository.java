package com.training.employee_management.repository;

import com.training.employee_management.model.Employee;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface EmployeeRepository extends MongoRepository<Employee, Integer> {

    Optional<Employee> findByEmailIgnoreCase(String email);
}
