package com.training.employee_management.service;

import com.training.employee_management.dto.EmployeeRequest;
import com.training.employee_management.dto.EmployeeResponse;
import com.training.employee_management.exception.DuplicateEmployeeException;
import com.training.employee_management.exception.ResourceNotFoundException;
import com.training.employee_management.model.Employee;
import com.training.employee_management.repository.EmployeeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmployeeServiceTest {

    @Mock
    private EmployeeRepository employees;

    @Mock
    private MongoCounterService counterService;

    private EmployeeService employeeService;

    @BeforeEach
    void setUp() {
        employeeService = new EmployeeService(employees, counterService);
    }

    @Test
    void addEmployeeSavesWithMongoAllocatedId() {
        EmployeeRequest request = employeeRequest("person@example.com");
        when(employees.findByEmailIgnoreCase("person@example.com")).thenReturn(Optional.empty());
        when(counterService.nextId("employees")).thenReturn(1);
        when(employees.save(any(Employee.class))).thenAnswer(invocation -> invocation.getArgument(0));

        EmployeeResponse response = employeeService.addEmployee(request);

        assertEquals(1, response.getEmployeeId());
        assertEquals("person@example.com", response.getEmail());
        verify(employees).save(any(Employee.class));
    }

    @Test
    void crudOperationsReadAndPersistThroughRepository() {
        Employee employee = employee(7, "old@example.com");
        when(employees.findAll(Sort.by(Sort.Direction.ASC, "employeeId")))
                .thenReturn(List.of(employee));
        when(employees.findById(7)).thenReturn(Optional.of(employee));
        when(employees.findByEmailIgnoreCase("new@example.com")).thenReturn(Optional.empty());
        when(employees.save(employee)).thenReturn(employee);

        assertEquals(1, employeeService.getAllEmployees().size());
        assertEquals(7, employeeService.getEmployeeById(7).getEmployeeId());

        employeeService.updateEmployee(7, employeeRequest("new@example.com"));
        assertEquals("new@example.com", employee.getEmail());

        employeeService.deleteEmployee(7);
        verify(employees).delete(employee);
    }

    @Test
    void addEmployeeRejectsAnExistingEmail() {
        when(employees.findByEmailIgnoreCase("person@example.com"))
                .thenReturn(Optional.of(employee(1, "person@example.com")));

        assertThrows(DuplicateEmployeeException.class,
                () -> employeeService.addEmployee(employeeRequest("person@example.com")));
    }

    @Test
    void getEmployeeByIdRejectsAnUnknownEmployee() {
        when(employees.findById(99)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> employeeService.getEmployeeById(99));
    }

    private EmployeeRequest employeeRequest(String email) {
        EmployeeRequest request = new EmployeeRequest();
        request.setFirstName("Person");
        request.setLastName("Example");
        request.setEmail(email);
        request.setMobileNumber("1234567890");
        request.setDateOfBirth(LocalDate.of(1990, 1, 1));
        request.setGender("Other");
        request.setDepartment("Engineering");
        request.setDesignation("Developer");
        request.setSalary(50000.0);
        request.setJoiningDate(LocalDate.of(2020, 1, 1));
        request.setEmploymentType("Full-time");
        request.setExperience(5);
        request.setPinCode("123456");
        request.setAddress("Sample Address");
        return request;
    }

    private Employee employee(Integer id, String email) {
        return new Employee(id, "Person", "Example", email, "1234567890",
                LocalDate.of(1990, 1, 1), "Other", "Engineering", "Developer",
                50000.0, LocalDate.of(2020, 1, 1), "Full-time", 5,
                List.of("Java"), "123456", "Sample Address");
    }
}
