package com.smartcity.entity;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class StudentsTest {

    private static Students sample() {
        return new Students(1L, new CV("sample", "sample", null, "sample", "sample", "sample", "sample", "sample"));
    }

    @Test
    void constructsValidInstance() {
        Students o = sample();
        assertNotNull(o);
    }

    @Test
    void studentIDIsStoredByConstructor() {
        Students o = sample();
        assertEquals(1L, o.getStudentID());
    }

    @Test
    void setStudentIDUpdatesValue() {
        Students o = sample();
        o.setStudentID(2L);
        assertEquals(2L, o.getStudentID());
    }

    @Test
    void updatesProfileWithoutChangingCvAssociations() {
        Students student = sample();
        CV primary = student.getCV();
        CV additional = sample().getCV();
        student.addCv(additional);
        EducationalInstitution institution = org.mockito.Mockito.mock(EducationalInstitution.class);

        student.updateStudentProfile(2L, institution);

        assertEquals(2L, student.getStudentID());
        assertSame(institution, student.getEducationalInstitution());
        assertSame(primary, student.getCV());
        assertEquals(java.util.List.of(additional), student.getCvs());
    }
}
