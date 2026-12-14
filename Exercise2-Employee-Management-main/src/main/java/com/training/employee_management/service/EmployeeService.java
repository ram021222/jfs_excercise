
package com.training.employee_management.service;

import java.util.ArrayList;
import java.util.List;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.training.employee_management.model.Employee;
import com.training.employee_management.dto.EmployeeRequest;
import com.training.employee_management.dto.EmployeeResponse;
import com.training.employee_management.exception.ResourceNotFoundException;
import com.training.employee_management.exception.DuplicateEmployeeException;
import com.training.employee_management.repository.EmployeeRepository;

@Service
public class EmployeeService {

    private final EmployeeRepository employees;
    private final MongoCounterService counterService;

    public EmployeeService(EmployeeRepository employees, MongoCounterService counterService) {
        this.employees = employees;
        this.counterService = counterService;
    }

    // Get all employees
    public List<EmployeeResponse> getAllEmployees() {
        List<EmployeeResponse> responses = new ArrayList<>();

        for (Employee employee : employees.findAll(Sort.by(Sort.Direction.ASC, "employeeId"))) {
            responses.add(convertToResponse(employee));
        }

        return responses;
    }

    // Get employee by ID
    public EmployeeResponse getEmployeeById(Integer id) {
        Employee employee = findEmployee(id);
        return convertToResponse(employee);
    }

    // Add employee
    public EmployeeResponse addEmployee(EmployeeRequest request) {

        if (employees.findByEmailIgnoreCase(request.getEmail()).isPresent()) {
            throw new DuplicateEmployeeException("Employee with this email already exists");
        }

        Employee employee = new Employee();

        employee.setEmployeeId(counterService.nextId("employees"));
        copyRequestToEmployee(request, employee);

        try {
            return convertToResponse(employees.save(employee));
        } catch (DuplicateKeyException ex) {
            throw new DuplicateEmployeeException("Employee with this email already exists");
        }
    }

    // Update employee
    public EmployeeResponse updateEmployee(
            Integer id, EmployeeRequest request) {

        Employee employee = findEmployee(id);
        boolean emailUsedByAnotherEmployee = employees.findByEmailIgnoreCase(request.getEmail())
                .filter(existing -> !existing.getEmployeeId().equals(id))
                .isPresent();
        if (emailUsedByAnotherEmployee) {
            throw new DuplicateEmployeeException("Employee with this email already exists");
        }

        copyRequestToEmployee(request, employee);

        try {
            return convertToResponse(employees.save(employee));
        } catch (DuplicateKeyException ex) {
            throw new DuplicateEmployeeException("Employee with this email already exists");
        }
    }

    // Delete employee
    public void deleteEmployee(Integer id) {
        Employee employee = findEmployee(id);
        employees.delete(employee);
    }

    // Find employee
    private Employee findEmployee(Integer id) {

        return employees.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Employee not found with ID: " + id));
    }

    // Copy request data into Employee
    private void copyRequestToEmployee(
            EmployeeRequest request, Employee employee) {

        employee.setFirstName(request.getFirstName());
        employee.setLastName(request.getLastName());
        employee.setEmail(request.getEmail());
        employee.setMobileNumber(request.getMobileNumber());
        employee.setDateOfBirth(request.getDateOfBirth());
        employee.setGender(request.getGender());
        employee.setDepartment(request.getDepartment());
        employee.setDesignation(request.getDesignation());
        employee.setSalary(request.getSalary());
        employee.setJoiningDate(request.getJoiningDate());
        employee.setEmploymentType(request.getEmploymentType());
        employee.setExperience(request.getExperience());
        employee.setSkills(request.getSkills());
        employee.setPinCode(request.getPinCode());
        employee.setAddress(request.getAddress());
    }

    // Convert Employee to EmployeeResponse
    private EmployeeResponse convertToResponse(Employee employee) {

        EmployeeResponse response = new EmployeeResponse();

        response.setEmployeeId(employee.getEmployeeId());
        response.setFirstName(employee.getFirstName());
        response.setLastName(employee.getLastName());
        response.setEmail(employee.getEmail());
        response.setMobileNumber(employee.getMobileNumber());
        response.setDateOfBirth(employee.getDateOfBirth());
        response.setGender(employee.getGender());
        response.setDepartment(employee.getDepartment());
        response.setDesignation(employee.getDesignation());
        response.setSalary(employee.getSalary());
        response.setJoiningDate(employee.getJoiningDate());
        response.setEmploymentType(employee.getEmploymentType());
        response.setExperience(employee.getExperience());
        response.setSkills(employee.getSkills());
        response.setPinCode(employee.getPinCode());
        response.setAddress(employee.getAddress());

        return response;
    }
}
