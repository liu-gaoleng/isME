package com.personalsite.entity;

import jakarta.persistence.*;
import lombok.Data;

/**
 * 每日一问题库中的一题。归档旧题仍保留供历史回答回显。
 */
@Data
@Entity
@Table(name = "daily_questions")
public class DailyQuestion {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "question_text", nullable = false, length = 500)
    private String text;

    @Column(name = "order_index", nullable = false)
    private Integer orderIndex;

    @Column(name = "active", nullable = false)
    private boolean active = true;
}
