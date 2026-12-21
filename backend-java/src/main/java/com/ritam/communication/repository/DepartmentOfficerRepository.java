package com.ritam.communication.repository;

import com.ritam.communication.entity.DepartmentOfficer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface DepartmentOfficerRepository extends JpaRepository<DepartmentOfficer, UUID> {
    List<DepartmentOfficer> findByDepartmentIdOrderByFullNameAsc(UUID departmentId);
}
