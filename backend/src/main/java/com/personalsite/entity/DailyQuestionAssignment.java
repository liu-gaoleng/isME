package com.personalsite.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDate;

/** 当天首次展示即保存，未回答的题目也会被排除。 */
@Data
@Entity
@Table(name = "daily_question_assignments")
public class DailyQuestionAssignment {
    @Id
    @Column(name = "shown_on", nullable = false)
    private LocalDate shownOn;

    @Column(name = "question_id", nullable = false)
    private Long questionId;
}
