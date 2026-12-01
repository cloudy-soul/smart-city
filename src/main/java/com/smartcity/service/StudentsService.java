package com.smartcity.service;

import com.smartcity.dto.StudentsDto;
import com.smartcity.entity.CV;
import com.smartcity.entity.EducationalInstitution;
import com.smartcity.entity.Students;
import com.smartcity.exception.NotFoundException;
import com.smartcity.repository.CVRepository;
import com.smartcity.repository.EducationalInstitutionRepository;
import com.smartcity.repository.StudentsRepository;
import com.smartcity.repository.UsersRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class StudentsService {

    private final StudentsRepository repository;
    private final UsersRepository users;
    private final CVRepository cVRepository;
    private final EducationalInstitutionRepository educationalInstitutionRepository;

    public StudentsService(StudentsRepository repository, CVRepository cVRepository, EducationalInstitutionRepository educationalInstitutionRepository, UsersRepository users) {
        this.users = users;
        this.repository = repository;
        this.cVRepository = cVRepository;
        this.educationalInstitutionRepository = educationalInstitutionRepository;
    }

    @Transactional(readOnly = true)
    public List<StudentsDto> findAll() {
        return repository.findAll().stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public StudentsDto findById(Long id) {
        return toDto(load(id));
    }

    public StudentsDto create(StudentsDto dto) {
        Students e = toEntity(dto);
        return toDto(repository.save(e));
    }

    public StudentsDto update(Long id, StudentsDto dto) {
        Students e = load(id);
        apply(e, dto, true);
        return toDto(repository.save(e));
    }

    public void delete(Long id) {
        Students student = load(id);
        if (users.existsByStudentsId(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This student record is linked to a user account.");
        }
        try {
            repository.delete(student);
            repository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Other records still reference this student.", ex);
        }
    }

    private Students load(Long id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("Students " + id + " not found"));
    }

    private CV findCV(Long id) {
        return cVRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("CV " + id + " does not exist"));
    }

    private EducationalInstitution findEducationalInstitution(Long id) {
        return educationalInstitutionRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("EducationalInstitution " + id + " does not exist"));
    }

    private Students toEntity(StudentsDto dto) {
        if (dto.CVId() == null) {
            throw new IllegalArgumentException("CVId is required when creating a student profile.");
        }
        Students e = new Students(dto.studentID(), findCV(dto.CVId()));
        apply(e, dto, false);
        return e;
    }

    private void apply(Students e, StudentsDto dto, boolean includeConstructorFields) {
        var institution = dto.educationalInstitutionId() == null ? null : findEducationalInstitution(dto.educationalInstitutionId());
        e.updateStudentProfile(dto.studentID(), institution);
        if (includeConstructorFields && dto.CVId() != null) {
            e.setCV(findCV(dto.CVId()));
        }
        if (dto.cvsIds() != null) {
            var cvs = dto.cvsIds().stream().map(this::findCV).toList();
            new ArrayList<>(e.getCvs()).forEach(e::removeCv);
            cvs.forEach(e::addCv);
        }
    }

    private StudentsDto toDto(Students e) {
        return new StudentsDto(e.getId(),
                e.getStudentID(),
                e.getCV() == null ? null : e.getCV().getId(),
                e.getEducationalInstitution() == null ? null : e.getEducationalInstitution().getId(),
                e.getCvs().stream().map(CV::getId).toList());
    }
}
