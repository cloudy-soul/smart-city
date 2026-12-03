package com.smartcity.repository;

import com.smartcity.entity.Job;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface JobRepository extends JpaRepository<Job, Long> {

    @Query("select j.id from Job j where :superAdmin = true or j.employer.id = :employerId")
    List<Long> findManageableIds(Long employerId, boolean superAdmin);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select entity from Job entity where entity.id = :id")
    Optional<Job> lockById(Long id);

}
