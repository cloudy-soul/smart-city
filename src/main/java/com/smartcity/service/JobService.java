package com.smartcity.service;

import com.smartcity.dto.JobDto;
import com.smartcity.entity.Company;
import com.smartcity.entity.Job;
import com.smartcity.exception.NotFoundException;
import com.smartcity.repository.CompanyRepository;
import com.smartcity.repository.JobRepository;
import com.smartcity.repository.UsersRepository;
import com.smartcity.enums.Role;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class JobService {

    private final JobRepository repository;
    private final CompanyRepository companyRepository;
    private final CurrentResident resident;
    private final UsersRepository users;

    public JobService(JobRepository repository, CompanyRepository companyRepository,
                      CurrentResident resident, UsersRepository users) {
        this.repository = repository;
        this.companyRepository = companyRepository;
        this.resident = resident;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public List<JobDto> findAll() {
        return repository.findAll().stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public JobDto findById(Long id) {
        return toDto(load(id));
    }

    public JobDto create(JobDto dto) {
        var actor = resident.require();
        if (!actor.isAdministrator() && !actor.hasRole(Role.ROLE_EMPLOYER)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Employer or administrator access required.");
        }
        Job e = toEntity(dto);
        if (actor.isAdministrator() && dto.employerId() != null) {
            assign(e, dto.employerId());
        } else if (actor.hasRole(Role.ROLE_EMPLOYER)
                && (dto.employerId() == null || actor.getId().equals(dto.employerId()))) {
            e.assignEmployer(actor);
        } else {
            throw new IllegalArgumentException("Choose an employer for the new listing.");
        }
        applyCompany(e, dto.companyId());
        return toDto(repository.save(e));
    }

    @Transactional(readOnly = true)
    public List<Long> manageableIds() {
        var actor = resident.requireJobReviewer();
        return repository.findManageableIds(actor.getId(), actor.hasRole(Role.ROLE_SUPER_ADMIN));
    }

    public JobDto update(Long id, JobDto dto) {
        var actor = resident.requireJobReviewer();
        Job e = repository.lockById(id).orElseThrow(() -> new NotFoundException("Job not found."));
        resident.requireJobAccess(actor, e);
        if (dto.employerId() != null) {
            resident.requireSuperAdmin();
            assign(e, dto.employerId());
        }
        apply(e, dto, true);
        applyCompany(e, dto.companyId());
        return toDto(repository.save(e));
    }

    public void delete(Long id) {
        var actor = resident.requireJobReviewer();
        Job job = repository.lockById(id).orElseThrow(() -> new NotFoundException("Job not found."));
        resident.requireJobAccess(actor, job);
        repository.delete(job);
    }

    public JobDto close(Long id) {
        var actor = resident.requireJobReviewer();
        Job job = repository.lockById(id).orElseThrow(() -> new NotFoundException("Job not found."));
        resident.requireJobAccess(actor, job);
        job.close();
        return toDto(job);
    }

    private void assign(Job job, Long employerId) {
        var employer = users.findById(employerId)
                .filter(user -> user.getAccount() != null && user.getAccount().getPasswordHash() != null)
                .orElseThrow(() -> new IllegalArgumentException("Choose a registered employer."));
        job.assignEmployer(employer);
    }

    private Job load(Long id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("Job " + id + " not found"));
    }

    private Company findCompany(Long id) {
        return companyRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("Company " + id + " does not exist"));
    }

    private Job toEntity(JobDto dto) {
        Job e = new Job(dto.title(), dto.description(), dto.industry(), dto.employmentType(), dto.salary());
        apply(e, dto, false);
        return e;
    }

    private void apply(Job e, JobDto dto, boolean includeConstructorFields) {
        if (includeConstructorFields) { e.setTitle(dto.title()); }
        if (includeConstructorFields) { e.setDescription(dto.description()); }
        if (includeConstructorFields) { e.setIndustry(dto.industry()); }
        if (includeConstructorFields) { e.setEmploymentType(dto.employmentType()); }
        if (includeConstructorFields) { e.setSalary(dto.salary()); }
        e.setApplicationDeadline(dto.applicationDeadline());
        e.setRequirements(dto.requirements() == null ? "" : dto.requirements());
    }

    private void applyCompany(Job job, Long companyId) {
        var employerCompany = job.getEmployer() == null ? null : job.getEmployer().getEmployerCompany();
        if (employerCompany != null && companyId != null && !employerCompany.getId().equals(companyId)) {
            throw new IllegalArgumentException("Choose the company associated with this employer.");
        }
        job.setCompany(employerCompany != null ? employerCompany : companyId == null ? null : findCompany(companyId));
    }

    private JobDto toDto(Job e) {
        return new JobDto(e.getId(),
                e.getTitle(),
                e.getDescription(),
                e.getIndustry(),
                e.getEmploymentType(),
                e.getSalary(),
                e.getCompany() == null ? null : e.getCompany().getId(),
                e.getApplicationDeadline(), e.getRequirements(), null, e.isClosed());
    }
}
