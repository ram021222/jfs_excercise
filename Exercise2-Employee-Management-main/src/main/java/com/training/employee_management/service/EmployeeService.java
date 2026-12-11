
package com.training.employee_management.service;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;

import com.training.employee_management.model.Employee;
import com.training.employee_management.dto.EmployeeRequest;
import com.training.employee_management.dto.EmployeeResponse;
import com.training.employee_management.exception.ResourceNotFoundException;
import com.training.employee_management.exception.DuplicateEmployeeException;

@Service
public class EmployeeService {

    private final List<Employee> employees = new ArrayList<>();
    private int nextEmployeeId = 1;

    // Get all employees
    public List<EmployeeResponse> getAllEmployees() {
        List<EmployeeResponse> responses = new ArrayList<>();

        for (Employee employee : employees) {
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

        for (Employee employee : employees) {
            if (employee.getEmail().equalsIgnoreCase(request.getEmail())) {
                throw new DuplicateEmployeeException(
                    "Employee with this email already exists"
                );
            }
        }

        Employee employee = new Employee();

        employee.setEmployeeId(nextEmployeeId++);
        copyRequestToEmployee(request, employee);

        employees.add(employee);

        return convertToResponse(employee);
    }

    // Update employee
    public EmployeeResponse updateEmployee(
            Integer id, EmployeeRequest request) {

        Employee employee = findEmployee(id);

        copyRequestToEmployee(request, employee);

        return convertToResponse(employee);
    }

    // Delete employee
    public void deleteEmployee(Integer id) {
        Employee employee = findEmployee(id);
        employees.remove(employee);
    }

    // Find employee
    private Employee findEmployee(Integer id) {

        for (Employee employee : employees) {
            if (employee.getEmployeeId().equals(id)) {
                return employee;
            }
        }

        throw new ResourceNotFoundException(
            "Employee not found with ID: " + id
        );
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
