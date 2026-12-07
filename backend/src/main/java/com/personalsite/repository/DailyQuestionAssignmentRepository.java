package com.personalsite.repository;

import com.personalsite.entity.DailyQuestionAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.time.LocalDate;
import java.util.List;

public interface DailyQuestionAssignmentRepository extends JpaRepository<DailyQuestionAssignment, LocalDate> {
    @Query("SELECT DISTINCT a.questionId FROM DailyQuestionAssignment a")
    List<Long> findShownQuestionIds();
}
